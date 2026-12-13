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


def compare_open(words, hd, cutoff, last_is_end, skip_first, limit=3):
    ref = expected(words)
    if not ref or not hd:
        return [], -1, [], ref
    pairs = [(r, h) for r, h in align_open(ref, hd) if 0 <= hd[h]["t"] <= cutoff]
    if len(pairs) < MIN_OPEN_PAIRS:
        return [], -1, pairs, ref
    last_ref = max(r for r, _ in pairs)
    if len(pairs) < (last_ref + 1) * 0.6:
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
    return out, done, pairs, ref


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


def log(s):
    print(s, flush=True)
    lines.append(s)


for ayah in (2, 3, 5):
    words = text[(67, ayah)]
    x = np.fromfile(os.path.join(a.audio, f"67_{ayah}.f32"), dtype=np.float32)
    syms = decode(x)
    hd = heard(syms)
    log(f"== 67:{ayah} ({len(x) / 16000:.1f} s, {FRAME_MS:.1f} ms per model frame)")
    log("heard: " + "".join(k["raw"] for k in syms))
    # Clean: nothing should be found.
    clean, _, cpairs, cref = compare_open(words, hd, 10 ** 9, True, False)
    log(f"clean whole ayah: found {[(w + 1, name(e), name(h)) for w, e, h in clean]}")
    for k in (3, 6):
        wk = change_haraka(words, k)
        found, done, pairs, ref = compare_open(wk, hd, 10 ** 9, True, False)
        hit = any(w == k - 1 for w, _, _ in found)
        log(f"word {k} {words[k - 1]} -> {wk[k - 1]}: whole ayah {'CAUGHT' if hit else 'missed'}; found {[(w + 1, name(e), name(h)) for w, e, h in found]}")
        log("   heard on it: " + show_word(wk, k, hd, pairs, ref))
        # Word timing from the clean alignment: first letter of word k-1, last letter of word k.
        tw = {}
        for r, h in cpairs:
            tw.setdefault(cref[r]["w"], []).append(hd[h]["t"] * FRAME_MS)
        if (k - 1) not in tw or (k - 2) not in tw:
            log("   (no timing for the word)")
            continue
        prev_start = min(tw[k - 2]) / 1000.0
        word_end = max(tw[k - 1]) / 1000.0
        for after in (0.3, 0.6, 1.0):
            for cap in (1.5, 2.0, 2.5, 3.5):
                end = min(len(x) / 16000, word_end + after)
                start = max(0.0, prev_start - 0.4, end - cap)
                clip = x[int(start * 16000):int(end * 16000)]
                hs = heard(decode(clip))
                cut = int((len(clip) * 1000 / 16000 - CUT_MS) / FRAME_MS)
                sub = wk[k - 2:min(len(wk), k + 1)]
                f2, d2, p2, r2 = compare_open(sub, hs, cut, k + 1 >= len(wk), True)
                hit2 = any(w == 1 for w, _, _ in f2)
                log(f"   slice word end +{after}s cap {cap}s ({start:.2f}-{end:.2f}): {'CAUGHT' if hit2 else 'missed'}, done word {d2}, heard on it: {show_word(sub, 2, hs, p2, r2)}")

open(a.out, "w").write("\n".join(lines) + "\n")
