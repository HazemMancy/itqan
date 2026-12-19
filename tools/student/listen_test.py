"""Does better listening change the harakat check? A test of the app's listener (Tilawa v3) against perfect listening,
and against a stronger listener where one is given.

The harakat check hears each ayah from 1.5 s before the listener placed the reader at its start to 0.3 s after its
end (ReciteViewModel.checkHarakat). Here whole passages are recited without a break (the ayahs of a reciter one after
another, from cdn.islamic.network), each listener follows them, and each ayah's harakat are checked on the audio its
timing gives, with HisnLabs' model and our v3 as the app feeds them (eval.py). "perfect" uses the true ayah boundaries
(where one recording ends and the next starts), so it is what any listener, however strong, could at best give; the gap
between it and Tilawa is all that better listening could add to the harakat check. "isolated" is each ayah's own
recording, as in the 144-clip test.

The report also gives each listener's own errors on the single ayahs: symbols (phonemes) and whole words it got wrong,
against Tilawa's Quran reference (ref-v3.json), and how far its ayah timing is from the truth.

    python listen_test.py --variant clean --ref ref-v3.json --quran quran-uthmani.txt --vocab teacher-vocab.json \
        --app hisn=hisn.onnx --app v3=v3.onnx --listener tilawa-full=model.onnx:manifest.json --work w --out report.txt
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
import urllib.request

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
RATE = 16000
RECITERS = ["husary", "alafasy", "minshawi", "abdulbasitmurattal", "mahermuaiqly", "hudhaify"]
PASSAGES = [(1, 1, 7), (20, 25, 28), (36, 1, 5), (55, 1, 4), (67, 1, 5), (78, 6, 7), (112, 1, 4)]
LEAD_MS, TAIL_MS = 1500, 300  # ReciteViewModel.HARAKAT_LEAD_MS and HARAKAT_TAIL_MS
FRAME_MS = 40
LONG = {"aa": "A", "ii": "I", "uu": "U"}
ROW = re.compile(r"^(\S+)\s+\d+ MB \| false\s+([\d.]+)% \| right\s+([\d.]+)% \| caught\s+([\d.]+)%")


# ------------------------------------------------------------------------------------------------------------ audio
def ayah_audio(who, n, variant, rng):
    """One ayah as fetch.py makes it (same filters and noise)."""
    mp3 = "/tmp/%s-%d.mp3" % (who, n)
    if not os.path.isfile(mp3):
        for kbps in (128, 192, 64):
            try:
                urllib.request.urlretrieve("https://cdn.islamic.network/quran/audio/%d/ar.%s/%d.mp3" % (kbps, who, n), mp3)
                break
            except Exception:  # noqa: BLE001 - next bitrate
                time.sleep(1)
        else:
            return None
    filt = ["-af", "asetrate=44100*1.12,aresample=44100,atempo=0.95,highpass=f=300,lowpass=f=3400"] if variant == "phone" else []
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", mp3, *filt, "-ac", "1", "-ar", "16000", "-f", "f32le", "-"],
                         check=True, capture_output=True).stdout
    x = np.frombuffer(raw, dtype=np.float32).copy()
    if variant != "clean":
        snr = 15.0 if variant == "noise" else 25.0
        p = float(np.mean(x ** 2)) or 1e-9
        x = x + rng.normal(0, np.sqrt(p / 10 ** (snr / 10)), len(x)).astype(np.float32)
    return x


# --------------------------------------------------------------------------------------------------------- listeners
def tilawa(spec, threads):
    import tilawa_listener as T
    model, manifest = spec.split(":", 1)
    lis = T.Listener(model, manifest, threads)

    def run(audio):
        ids = lis.logp(audio).argmax(1)
        out, prev = [], 0
        for f, i in enumerate(ids):
            if i != prev and i != 0:
                s = lis.symbols[i]
                s = LONG.get(s, s)
                if s != "foreign":
                    out.append((s, f * FRAME_MS))
            prev = i
        return out
    return run


def w2vbert(spec, vocab):
    """The w2v-bert teacher as a listener: its symbols turned into Tilawa's (letters as they are, short vowels a i u,
    a madd letter after its vowel the long vowel A I U); used only to time the ayahs."""
    import torch
    sys.path.insert(0, os.path.join(HERE, "..", "..", "training"))
    import teacher_w2vbert as W
    folder, _, way = spec.partition(":")
    t = W.Teacher(folder, vocab, "cuda" if torch.cuda.is_available() else "cpu", way or "processor")
    short = {"\u064e": "a", "\u064f": "u", "\u0650": "i"}
    madd = {"\u0627": "A", "\u06e6": "I", "\u06e5": "U"}

    def run(audio):
        ids = t.logp(audio).argmax(-1).tolist()
        out, prev = [], 0
        for f, i in enumerate(ids):
            if i != prev and i != 0:
                c = vocab[i]
                if c in short:
                    out.append((short[c], f * FRAME_MS))
                elif c in madd:
                    if out and out[-1][0] in ("a", "i", "u", "A", "I", "U"):
                        if out[-1][0] in "aiu":
                            out[-1] = (madd[c], out[-1][1])
                    else:
                        out.append((madd[c], f * FRAME_MS))
                elif "\u0621" <= c <= "\u064a" or c == "\u06ba":
                    out.append((c, f * FRAME_MS))
            prev = i
        return out
    return run


# ---------------------------------------------------------------------------------------------------------- scoring
def align(h, r):
    """Edit-distance alignment of h (heard symbols) to r (reference symbols): for each h index the r index it matched
    or replaced (None when inserted), and the distance."""
    n, m = len(h), len(r)
    d = np.zeros((n + 1, m + 1), np.int32)
    d[:, 0] = np.arange(n + 1)
    d[0, :] = np.arange(m + 1)
    for i in range(1, n + 1):
        hi = h[i - 1]
        row, prev = d[i], d[i - 1]
        for j in range(1, m + 1):
            row[j] = min(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + (hi != r[j - 1]))
    at, i, j = [None] * n, n, m
    while i > 0 and j > 0:
        if d[i, j] == d[i - 1, j - 1] + (h[i - 1] != r[j - 1]):
            at[i - 1] = j - 1
            i, j = i - 1, j - 1
        elif d[i, j] == d[i - 1, j] + 1:
            i -= 1
        else:
            j -= 1
    return at, int(d[n, m])


def words_of(seq):
    return [w for w in "".join(seq).split("|") if w]


def word_edits(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


def eval_set(apps, vocab, quran, clips, items, title, threads):
    """Runs eval.py on the clips in [clips] ([items]: file, surah, ayah) and returns {app: right %}."""
    with open(os.path.join(clips, "list.txt"), "w") as f:
        for name, s, a in items:
            f.write("%s %d %d\n" % (name, s, a))
    rep = os.path.join(clips, "eval.txt")
    subprocess.run([sys.executable, os.path.join(HERE, "eval.py"), "--title", title, "--models", *apps, "--vocab", vocab,
                    "--quran", quran, "--clips", clips, "--list", os.path.join(clips, "list.txt"), "--threads", str(threads),
                    "--out", rep], check=True, stdout=subprocess.DEVNULL)
    out, on = {}, False
    for line in open(rep, encoding="utf-8"):
        if line.startswith("SUMMARY"):
            on = True
        m = ROW.match(line) if on else None
        if m:
            out[m.group(1)] = (float(m.group(3)), float(m.group(2)))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--variant", choices=["clean", "noise", "phone"], default="clean")
    ap.add_argument("--ref", required=True)
    ap.add_argument("--quran", required=True)
    ap.add_argument("--vocab", required=True)
    ap.add_argument("--app", action="append", required=True, help="name=model.onnx, fed as the app feeds HisnLabs")
    ap.add_argument("--listener", action="append", required=True, help="tilawa-NAME=model.onnx:manifest.json or w2vbert=FOLDER[:way]")
    ap.add_argument("--work", required=True)
    ap.add_argument("--threads", type=int, default=4)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    lines = []

    def out(s):
        print(s, flush=True)
        lines.append(s)
        open(a.out, "w", encoding="utf-8").write("\n".join(lines) + "\n")

    ref = {(x["s"], x["a"]): x["p"] for x in json.load(open(a.ref, encoding="utf-8"))["ayahs"]}
    vocab = json.load(open(a.vocab, encoding="utf-8"))["vocab"]
    order, n = {}, 0
    for line in open(a.quran, encoding="utf-8"):
        p = line.split("|", 2)
        if len(p) == 3:
            n += 1
            order[(int(p[0]), int(p[1]))] = n
    os.makedirs(a.work, exist_ok=True)
    rng = np.random.default_rng(7)
    # Passages: the ayahs of each reciter one after another, with the true boundaries
    passages = []
    for who in RECITERS:
        for s, first, last in PASSAGES:
            parts = []
            for ay in range(first, last + 1):
                x = ayah_audio(who, order[(s, ay)], a.variant, rng)
                if x is None:
                    parts = None
                    break
                parts.append(((s, ay), x))
            if parts:
                passages.append((who, parts))
    n_ayahs = sum(len(p) for _, p in passages)
    out("%s: %d passages, %d ayahs, %.1f minutes, 6 reciters" % (a.variant, len(passages), n_ayahs,
                                                                sum(len(x) for _, p in passages for _, x in p) / RATE / 60))
    listeners = {}
    for spec in a.listener:
        name, path = spec.split("=", 1)
        listeners[name] = w2vbert(path, vocab) if name.startswith("w2vbert") else tilawa(path, a.threads)
    windows = {"perfect": {}}
    iso_dir = os.path.join(a.work, "isolated")
    os.makedirs(iso_dir, exist_ok=True)
    iso_items = []
    for who, parts in passages:
        pos = 0
        for (s, ay), x in parts:
            windows["perfect"][(who, s, ay)] = (pos * 1000 // RATE, (pos + len(x)) * 1000 // RATE)
            pos += len(x)
            name = "%s-%d_%d.f32" % (who, s, ay)
            x.tofile(os.path.join(iso_dir, name))
            iso_items.append((name, s, ay))
    for lname, run in listeners.items():
        # Its own errors on the single ayahs (Tilawa only: other listeners write other symbols)
        se = sn = we = wn = 0
        if not lname.startswith("tilawa"):
            passages_own = []
        else:
            passages_own = passages
        t0 = time.time()
        for who, parts in passages_own:
            for (s, ay), x in parts:
                h = [c for c, _ in run(x)]
                r = [c for c in ref[(s, ay)] if c != "|"]
                se += align([c for c in h if c != "|"], r)[1]
                sn += len(r)
                hw, rw = words_of(h), words_of(list(ref[(s, ay)]))
                we += word_edits(hw, rw)
                wn += len(rw)
        speed = (time.time() - t0) / (sum(len(x) for _, p in passages for _, x in p) / RATE)
        if lname.startswith("tilawa"):
            out("%-14s single ayahs: %.1f%% of symbols wrong, %.1f%% of words wrong (%.3f s per s of audio)"
                % (lname, 100 * se / max(1, sn), 100 * we / max(1, wn), speed))
        # Its timing of the ayahs in the passages
        found = {}
        for who, parts in passages:
            audio = np.concatenate([x for _, x in parts])
            heard = [(c, t) for c, t in run(audio) if c != "|"]
            r, owner = [], []
            for (s, ay), _ in parts:
                syms = [c for c in ref[(s, ay)] if c != "|"]
                r += syms
                owner += [(s, ay)] * len(syms)
            at, _ = align([c for c, _ in heard], r)
            for k, j in enumerate(at):
                if j is None:
                    continue
                key = (who,) + owner[j]
                t = heard[k][1]
                lo, hi = found.get(key, (t, t))
                found[key] = (min(lo, t), max(hi, t + FRAME_MS))
        windows[lname] = found
        errs_s = [found[k][0] - v[0] for k, v in windows["perfect"].items() if k in found]
        errs_e = [found[k][1] - v[1] for k, v in windows["perfect"].items() if k in found]
        cover = sum(1 for k, v in windows["perfect"].items() if k in found and found[k][0] - LEAD_MS <= v[0]
                    and found[k][1] + TAIL_MS >= v[1])
        out("%-14s ayah timing: %d of %d ayahs found; start off by %d ms (median), %d ms (9 in 10); end off by %d ms "
            "(median), %d ms (9 in 10); the check's audio holds the whole ayah for %d of %d"
            % (lname, len(found), n_ayahs, np.median(np.abs(errs_s)) if errs_s else -1,
               np.percentile(np.abs(errs_s), 90) if errs_s else -1, np.median(np.abs(errs_e)) if errs_e else -1,
               np.percentile(np.abs(errs_e), 90) if errs_e else -1, cover, n_ayahs))
    # The harakat check on each listener's windows
    res = {"isolated": eval_set(a.app, a.vocab, a.quran, iso_dir, iso_items, a.variant + " isolated:", a.threads)}
    for lname, found in windows.items():
        d = os.path.join(a.work, "win-" + lname)
        os.makedirs(d, exist_ok=True)
        items = []
        for who, parts in passages:
            audio = np.concatenate([x for _, x in parts])
            for (s, ay), _ in parts:
                if (who, s, ay) not in found:
                    continue
                st, en = found[(who, s, ay)]
                lo = max(0, (st - LEAD_MS) * RATE // 1000)
                hi = min(len(audio), (en + TAIL_MS) * RATE // 1000)
                name = "%s-%d_%d.f32" % (who, s, ay)
                audio[lo:hi].tofile(os.path.join(d, name))
                items.append((name, s, ay))
        res[lname] = eval_set(a.app, a.vocab, a.quran, d, items, "%s %s:" % (a.variant, lname), a.threads)
        res[lname]["_found"] = len(items)
    out("")
    out("HARAKAT %s: words confirmed correct (right %%) and correct words wrongly flagged (false %%), by whose timing" % a.variant)
    apps = [s.split("=", 1)[0] for s in a.app]
    for key, r in res.items():
        found = r.get("_found", n_ayahs)
        out("%-14s %s | ayahs checked %d of %d" % (key, " | ".join("%s right %5.1f%% false %4.1f%%" % (ap_, *r.get(ap_, (0, 0)))
                                                                   for ap_ in apps), found, n_ayahs))


if __name__ == "__main__":
    main()
