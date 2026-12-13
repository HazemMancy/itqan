"""Why the accurate (Muaalem) check misses or clears some tashkeel mistakes in the latency test.

The latency test changes one haraka in the expected text (word 3 or 6 of 67:2, 67:3, 67:5) and the reciter reads it
right, so the check should report that word. This replays the app's comparison (a port of Harakat.kt) on Husary's
audio: on the whole ayah, and on short slices around the word like the app's check of a flagged word, and prints what
the model heard on the word's letters.

    python diag.py --model m.onnx --vocab vocab.json --quran quran-uthmani.txt --audio dir_with_67_N.f32 --out diag.txt
"""
import argparse, json, os
import numpy as np
import onnxruntime as ort

FATHA, DAMMA, KASRA = "َ", "ُ", "ِ"
SHADDA, SUKUN, SMALL_SUKUN = "ّ", "ْ", "ۡ"
HAMZA_ABOVE, HAMZA_BELOW, HAMZA = "ٔ", "ٕ", "ء"
CONSONANTS = "ءبتثجحخدذرزسشصضطظعغفقكلمنهوي"
HAMZA_SEATS = "أإؤئء"
CARRIERS = "اوىيـ"
VOWEL_OF = {"َ": FATHA, "ً": FATHA, "ࣰ": FATHA, "ُ": DAMMA, "ٌ": DAMMA, "ࣱ": DAMMA,
            "ِ": KASRA, "ٍ": KASRA, "ࣲ": KASRA}
VI = {FATHA: 0, DAMMA: 1, KASRA: 2}
MIN_PROB, MARGIN, MIN_OPEN_PAIRS, CUT_MS = 0.5, 0.3, 4, 220
FRAME_MS = 40  # measured from the output length below (vocab.json's frame_ms of 20 is wrong)


def is_mark(ch):
    o = ord(ch)
    return 0x64B <= o <= 0x65F or o == 0x670 or 0x6D6 <= o <= 0x6ED or 0x610 <= o <= 0x61A or 0x8F0 <= o <= 0x8FF


def expected(words):
    out = []
    for w, word in enumerate(words):
        i = 0
        while i < len(word):
            base = word[i]
            j = i + 1
            while j < len(word) and is_mark(word[j]):
                j += 1
            marks = word[i + 1:j]
            i = j
            hamza = base in HAMZA_SEATS or (base in CARRIERS and (HAMZA_ABOVE in marks or HAMZA_BELOW in marks))
            if hamza:
                c = HAMZA
            elif base == "ة":
                c = "ت"
            elif base in CONSONANTS:
                c = base
            else:
                continue
            vowel = next((VOWEL_OF[m] for m in marks if m in VOWEL_OF), None)
            if vowel is not None or SHADDA in marks or SUKUN in marks or SMALL_SUKUN in marks:
                out.append(dict(c=c, v=vowel, w=w))
    return out


def ctc(lp, chars, blank, vowel_ids):
    syms = []
    prev = -1
    for f, frame in enumerate(lp):
        best = int(np.argmax(frame))
        ch = chars[best] if best < len(chars) else None
        if best == blank or ch is None:
            prev = best
            continue
        p = float(np.exp(frame[best]))
        vp = None
        if best in vowel_ids:
            e = np.exp(frame[vowel_ids])
            vp = e / e.sum()
        if best != prev:
            syms.append(dict(s=ch, p=p, t=f, vp=vp, raw=chars[best]))
        elif syms and p > syms[-1]["p"]:
            syms[-1].update(p=p, t=f, vp=vp if vp is not None else syms[-1]["vp"])
        prev = best
    return syms


def heard(syms):
    out = []
    for k in syms:
        s = k["s"]
        if s in CONSONANTS:
            if out and out[-1]["c"] == s and out[-1]["v"] is None:
                out[-1] = dict(out[-1], p=min(out[-1]["p"], k["p"]), t=max(out[-1]["t"], k["t"]))
            else:
                out.append(dict(c=s, v=None, p=k["p"], t=k["t"], vp=None))
        elif s in (FATHA, DAMMA, KASRA):
            if out and out[-1]["v"] is None:
                out[-1] = dict(out[-1], v=s, p=k["p"], t=max(out[-1]["t"], k["t"]), vp=k["vp"])
    return out


def align_open(ref, hd):
    n, m = len(ref), len(hd)
    s = np.zeros((n + 1, m + 1), dtype=int)
    for i in range(1, n + 1):
        s[i][0] = -i
    bi = bj = 0
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            diag = s[i - 1][j - 1] + (2 if ref[i - 1]["c"] == hd[j - 1]["c"] else -1)
            s[i][j] = max(diag, s[i - 1][j] - 1, s[i][j - 1] - 1)
            if s[i][j] > s[bi][bj]:
                bi, bj = i, j
    i, j, pairs = bi, bj, []
    while i > 0 and j > 0:
        same = ref[i - 1]["c"] == hd[j - 1]["c"]
        if s[i][j] == s[i - 1][j - 1] + (2 if same else -1):
            if same:
                pairs.append((i - 1, j - 1))
            i -= 1
            j -= 1
        elif s[i][j] == s[i - 1][j] - 1:
            i -= 1
        else:
            j -= 1
    return pairs[::-1]


def differs(e, got):
    ev, gv = e["v"], got["v"]
    if ev is None or gv is None or ev == gv:
        return False
    vp = got["vp"]
    if vp is None:
        return got["p"] >= max(MIN_PROB, 0.7)
    hp = vp[VI[gv]]
    return hp >= MIN_PROB and hp - vp[VI[ev]] >= MARGIN


SPAN = False  # coverage counted from the first letter found (True) or from the first word's first letter (the app until 1.2.5)


def agrees(e, got):
    if e["v"] is None:
        return True
    if got["vp"] is None:
        return got["v"] == e["v"] and got["p"] >= MIN_PROB
    return got["v"] is not None and got["vp"][VI[e["v"]]] >= MIN_PROB


def compare_open(words, hd, cutoff, last_is_end, skip_first, limit=3):
    ref = expected(words)
    RIGHT.clear()
    if not ref or not hd:
        return [], -1, [], ref
    pairs = [(r, h) for r, h in align_open(ref, hd) if 0 <= hd[h]["t"] <= cutoff]
    if len(pairs) < MIN_OPEN_PAIRS:
        return [], -1, pairs, ref
    last_ref = max(r for r, _ in pairs)
    first_ref = min(r for r, _ in pairs) if SPAN else 0
    if len(pairs) < (last_ref - first_ref + 1) * 0.6:
        return [], -1, pairs, ref
    last_word = len(words) - 1
    out = []
    for r, h in pairs:
        e = ref[r]
        if e["w"] == 0 and (skip_first or r == 0):
            continue
        if not differs(e, hd[h]):
            continue
        if last_is_end and e["w"] == last_word and not any(x["w"] == last_word and x["v"] for x in ref[r + 1:]):
            continue
        if not any(o[0] == e["w"] for o in out):
            out.append((e["w"], e["v"], hd[h]["v"]))
        if len(out) >= limit:
            break
    w = ref[last_ref]["w"]
    done = w if not any(x["w"] == w for x in ref[last_ref + 1:]) else w - 1
    heard_at = dict(pairs)
    right = set()
    for word in range(0, done + 1):
        if word == 0 and skip_first:
            continue
        letters = [r for r in range(len(ref)) if ref[r]["w"] == word and ref[r]["v"]]
        if not letters or any(o[0] == word for o in out):
            continue
        ok = all((word == 0 and r == 0) or
                 (last_is_end and word == last_word and not any(x["w"] == last_word and x["v"] for x in ref[r + 1:])) or
                 (r in heard_at and agrees(ref[r], hd[heard_at[r]])) for r in letters)
        if ok:
            right.add(word)
    RIGHT.clear()
    RIGHT.update(right)
    return out, done, pairs, ref


RIGHT = set()


def change_haraka(words, k):
    out = list(words)
    w = out[k - 1]
    at = next((i for i, ch in enumerate(w) if ch in (FATHA, KASRA, DAMMA)), -1)
    if at >= 0:
        out[k - 1] = w[:at] + (KASRA if w[at] == FATHA else FATHA) + w[at + 1:]
    return out


def name(v):
    return {FATHA: "fatha", DAMMA: "damma", KASRA: "kasra", None: "-"}[v]


def show_word(words, k, hd, pairs, ref):
    """The expected letters of word k (1-based) and what was heard on each."""
    by_ref = dict(pairs)
    parts = []
    for r, e in enumerate(ref):
        if e["w"] != k - 1:
            continue
        h = by_ref.get(r)
        if h is None:
            parts.append(f"{e['c']}{name(e['v'])}->(not heard)")
        else:
            g = hd[h]
            vp = "" if g["vp"] is None else " vp f%.2f d%.2f k%.2f" % tuple(g["vp"])
            parts.append(f"{e['c']}{name(e['v'])}->{g['c']}{name(g['v'])} p{g['p']:.2f}{vp} @{g['t'] * FRAME_MS}ms")
    return "; ".join(parts)


ap = argparse.ArgumentParser()
ap.add_argument("--model", required=True)
ap.add_argument("--vocab", required=True)
ap.add_argument("--quran", required=True)
ap.add_argument("--audio", required=True)
ap.add_argument("--out", default="diag.txt")
a = ap.parse_args()

voc = json.load(open(a.vocab))
chars = [c if len(c) == 1 else None for c in voc["vocab"]]
blank = voc.get("blank", 0)
vowel_ids = [chars.index(v) for v in (FATHA, DAMMA, KASRA)]
text = {}
for line in open(a.quran, encoding="utf-8"):
    p = line.rstrip("\n").split("|")
    if len(p) == 3:
        text[(int(p[0]), int(p[1]))] = p[2].split(" ")

so = ort.SessionOptions()
so.intra_op_num_threads = 4
sess = ort.InferenceSession(a.model, so, providers=["CPUExecutionProvider"])
inp = sess.get_inputs()[0].name


def decode(x):
    global FRAME_MS
    lp = sess.run(None, {inp: x.astype(np.float32)})[0]
    if lp.ndim == 3:
        lp = lp[0]
    FRAME_MS = len(x) / 16.0 / lp.shape[0]
    return ctc(lp, chars, blank, vowel_ids)


lines = []
WORDS = {}


def log(s):
    print(s, flush=True)
    lines.append(s)


import time

for ayah in (2, 3, 5):
    words = text[(67, ayah)]
    x = np.fromfile(os.path.join(a.audio, f"67_{ayah}.f32"), dtype=np.float32)
    syms = decode(x)
    hd = heard(syms)
    log(f"== 67:{ayah} ({len(x) / 16000:.1f} s, {FRAME_MS:.1f} ms per model frame)")
    log("heard: " + "".join(k["raw"] for k in syms))
    clean, _, cpairs, cref = compare_open(words, hd, 10 ** 9, True, False)
    log(f"clean whole ayah: found {[(w + 1, name(e), name(h)) for w, e, h in clean]}")
    tw = {}
    for r, h in cpairs:
        tw.setdefault(cref[r]["w"], []).append(hd[h]["t"] * FRAME_MS / 1000.0)
    WORDS[ayah] = (words, x, tw)

# The app's check of a flagged word: LEAD words before it as a lead-in (not judged), the word and the next, on the
# audio from the start of the lead-in (less 0.4 s) to "now", at most CAP seconds. It is tried when the fast check flags
# the word (about 0.3 s after the word ends) and again every 0.7 s while the flag waits: the first try that decides
# (caught or heard right) counts.
SPAN = True
TRIES = (0.3, 1.0, 1.7)
for lead in (1, 2):
    for cap in (3.0, 3.5, 4.0):
        st = dict(caught=0, cases=0, false=0, right=0, n=0, wrong_right=0, ms=[], tries=[0, 0, 0], ctries=[0, 0, 0], miss=[])
        for ayah, (words, x, tw) in WORDS.items():
            for k in range(lead + 2, len(words)):
                if (k - 1) not in tw or (k - 1 - lead) not in tw:
                    continue
                start0 = min(tw[k - 1 - lead]) - 0.4
                last = k + 1 >= len(words)
                wk = change_haraka(words, k)
                st["n"] += 1
                changed = wk != words
                st["cases"] += changed
                clean_done = bad_done = False
                for ti, after in enumerate(TRIES):
                    end = min(len(x) / 16000, max(tw[k - 1]) + after)
                    start = max(0.0, start0, end - cap)
                    clip = x[int(start * 16000):int(end * 16000)]
                    t0 = time.time()
                    hs = heard(decode(clip))
                    st["ms"].append((time.time() - t0) * 1000)
                    cut = int((len(clip) * 1000 / 16000 - CUT_MS) / FRAME_MS)
                    if not clean_done:
                        f, d, pr, _ = compare_open(words[k - 1 - lead:min(len(words), k + 1)], hs, cut, last, True)
                        if any(w == lead for w, _, _ in f):
                            st["false"] += 1
                            clean_done = True
                        elif lead in RIGHT:
                            st["right"] += 1
                            st["tries"][ti] += 1
                            clean_done = True
                        elif ti == len(TRIES) - 1:
                            st["miss"].append(f"67:{ayah} w{k} clean: done {d}, {len(pr)} pairs")
                    if changed and not bad_done:
                        f, d, pr, _ = compare_open(wk[k - 1 - lead:min(len(wk), k + 1)], hs, cut, last, True)
                        if any(w == lead for w, _, _ in f):
                            st["caught"] += 1
                            st["ctries"][ti] += 1
                            bad_done = True
                        elif lead in RIGHT:
                            st["wrong_right"] += 1
                            bad_done = True
                        elif ti == len(TRIES) - 1:
                            st["miss"].append(f"67:{ayah} w{k} changed: done {d}, {len(pr)} pairs")
                    if clean_done and (bad_done or not changed):
                        break
        ms = sorted(st["ms"])
        log(f"lead {lead} cap {cap}s: changed caught {st['caught']}/{st['cases']} (tries {st['ctries']}), CALLED RIGHT {st['wrong_right']}; "
            f"clean right {st['right']}/{st['n']} (tries {st['tries']}), FALSE {st['false']}; model {ms[len(ms) // 2]:.0f} ms median, "
            f"{ms[int(len(ms) * 0.9)]:.0f} ms p90")
        for m in st["miss"]:
            log("   undecided " + m)

open(a.out, "w").write("\n".join(lines) + "\n")
