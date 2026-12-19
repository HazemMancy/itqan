"""Compares Itqan's tashkeel models on real recitation, the way the app judges harakat.

Models (any subset, by name=path):
  hisn     HisnLabs Tajweed v2 int8 (the current fast check): Whisper log-mel with 0.4 s of silence on each side
  muaalem  Quran Muaalem int4 (the current accurate check, 372 MB): raw 16 kHz audio
  student  the distilled student (int8 or fp32): Whisper log-mel, 10 s pieces each padded with silence to 30 s
  hisnpad  HisnLabs fed the same way as the student
  mix      hisnpad and student together (path "hisn.onnx+student.onnx"): their probabilities averaged

All four give the same 42 phoneme symbols (Muaalem's script; index 0 is the CTC blank). For every ayah clip the script
replays the app's whole-ayah comparison (a port of Harakat.kt, as in tools/muaalem/diag.py):
  false   words of a correctly read ayah that the model would mark as a tashkeel mistake (fewer is better)
  right   words the model confirms as read with the written harakat (more is better)
  caught  for each word in turn, one haraka of the expected text is changed (the reader still reads it right, so the
          reading now differs from the "text"): how often the model marks that word (more is better)
  missed  ... how often it confirms that word as right although the reading differs (fewer is better)
  diff    phoneme edit distance from Muaalem's reading (for the other models)
  speed   seconds of model time per second of audio

    python eval.py --models hisn=h.onnx muaalem=m.onnx student-int8=s8.onnx --vocab vocab.json \
        --quran quran-uthmani.txt --clips dir --list clips.txt --out report.txt
    python eval.py --speed --models ... --clips dir --out speed.txt
"""
import argparse
import json
import os
import platform
import sys
import time
import traceback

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
MIN_PROB, MARGIN, MIN_OPEN_PAIRS = 0.5, 0.3, 4


# ------------------------------------------------------------------------------------------- Whisper log-mel (LogMel.kt)
RATE, N_FFT, HOP, N_MELS = 16000, 400, 160, 80


def _hz_to_mel(f):
    fsp, min_log_hz = 200.0 / 3, 1000.0
    min_log_mel, step = min_log_hz / fsp, np.log(6.4) / 27.0
    return np.where(f >= min_log_hz, min_log_mel + np.log(np.maximum(f, 1e-9) / min_log_hz) / step, f / fsp)


def _mel_to_hz(m):
    fsp, min_log_hz = 200.0 / 3, 1000.0
    min_log_mel, step = min_log_hz / fsp, np.log(6.4) / 27.0
    return np.where(m >= min_log_mel, min_log_hz * np.exp(step * (m - min_log_mel)), fsp * m)


def _filters():
    bins = N_FFT // 2 + 1
    fft = np.arange(bins) * (RATE / 2.0) / (bins - 1)
    lo, hi = _hz_to_mel(np.array(0.0)), _hz_to_mel(np.array(RATE / 2.0))
    mel_f = _mel_to_hz(lo + (hi - lo) * np.arange(N_MELS + 2) / (N_MELS + 1))
    out = np.zeros((N_MELS, bins))
    for i in range(N_MELS):
        lower = (fft - mel_f[i]) / (mel_f[i + 1] - mel_f[i])
        upper = (mel_f[i + 2] - fft) / (mel_f[i + 2] - mel_f[i + 1])
        out[i] = np.maximum(0, np.minimum(lower, upper)) * 2.0 / (mel_f[i + 2] - mel_f[i])
    return out


FILTERS = _filters()
WINDOW = 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(N_FFT) / N_FFT)


def logmel(audio):
    """[80, len // 160] as LogMel.compute: centred reflect padding, power, Slaney mels, log10, floor top - 8, (x + 4) / 4."""
    n = len(audio) // HOP
    x = np.pad(audio.astype(np.float64), N_FFT // 2, mode="reflect")
    idx = np.arange(N_FFT)[None, :] + HOP * np.arange(n)[:, None]
    spec = np.abs(np.fft.rfft(x[idx] * WINDOW, axis=1)) ** 2
    m = np.log10(np.maximum(FILTERS @ spec.T, 1e-10))
    m = np.maximum(m, m.max() - 8.0)
    return ((m + 4.0) / 4.0).astype(np.float32)


# ------------------------------------------------------------------------------------------------------------- models
VOCAB = None  # the --vocab symbols, in output order (set by main before the models are made)


def torch_teacher(name, path):
    """A function audio -> log-probabilities [frames, len(VOCAB)] in VOCAB's order, for "w2vbert=FOLDER[:way]" (way
    processor or card, see training/teacher_w2vbert.py) or "muaalemfp=FOLDER" (Quran Muaalem in float32 as
    training/distill.py runs it as the teacher)."""
    import torch
    sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "training"))
    device = "cuda" if torch.cuda.is_available() else "cpu"
    if name.startswith("w2vbert"):
        import teacher_w2vbert as W
        folder, _, way = path.partition(":")
        t = W.Teacher(folder, VOCAB, device, way or "processor")
        return lambda audio: t.logp(audio).numpy()
    import distill as D
    enc, head, fe, vocab, _ = D.load_teacher(device, path)
    index = torch.tensor([vocab.index(v) for v in VOCAB])

    def run(audio):
        with torch.no_grad():
            return torch.log_softmax(D.teacher_logp(enc, head, fe, audio, device)[:, index], -1).cpu().numpy()
    return run


class Model:
    def __init__(self, name, path, threads):
        self.name, self.path = name, path
        if name.startswith("mix"):  # "mix=hisn.onnx+student.onnx": the two small models' probabilities averaged
            a, b = path.split("+", 1)
            self.parts = [Model("hisnpad", a, threads), Model("student", b, threads)]
            self.kind, self.size_mb = "mix", sum(m.size_mb for m in self.parts)
            return
        if name.startswith(("w2vbert", "muaalemfp")):  # full-size teachers, run with torch (on Kaggle): path is a folder
            self.kind, self.size_mb = "torch", sum(os.path.getsize(os.path.join(dp, f)) for dp, _, fs in os.walk(path.partition(":")[0])
                                                    for f in fs if f.endswith((".safetensors", ".bin"))) / 1e6
            self.torch_logp = torch_teacher(name, path)
            return
        so = ort.SessionOptions()
        so.intra_op_num_threads = threads
        so.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        self.sess = ort.InferenceSession(path, so, providers=["CPUExecutionProvider"])
        self.kind = "hisnpad" if name.startswith("hisnpad") else "hisn" if name.startswith(("hisn", "app")) else "muaalem" if name.startswith("muaalem") else "student"
        self.inputs = {i.name: i for i in self.sess.get_inputs()}
        self.size_mb = os.path.getsize(path) / 1e6

    def logp(self, audio):
        """Log-probabilities [frames, 43] and the audio time (ms) of output frame 0."""
        if self.kind == "muaalem":
            name = next(iter(self.inputs))
            lp = self.sess.run(None, {name: audio.astype(np.float32)})[0]
            return (lp[0] if lp.ndim == 3 else lp), 0.0
        if self.kind == "torch":
            return self.torch_logp(audio), 0.0
        if self.kind in ("student", "hisnpad"):
            return self.student_logp(audio), 0.0
        if self.kind == "mix":
            a, b = (m.logp(audio)[0] for m in self.parts)
            n = min(len(a), len(b))
            return np.logaddexp(a[:n], b[:n]) - np.log(2.0), 0.0
        lead = 6400 if self.kind == "hisn" else 0
        x = np.concatenate([np.zeros(lead, np.float32), audio, np.zeros(lead, np.float32)]) if lead else audio
        mel = logmel(x)
        t = mel.shape[1] // 2 * 2
        if self.kind == "hisn":
            t = min(t, 3000)
        feeds = {}
        for name, info in self.inputs.items():
            if "float" in info.type:
                feeds[name] = mel[None, :, :t]
            elif "int64" in info.type:
                feeds[name] = np.zeros(1, np.int64)
            elif "int32" in info.type:
                feeds[name] = np.zeros(1, np.int32)
        lp = self.sess.run(None, feeds)[0][0]
        return lp, -lead * 1000.0 / RATE


    PIECE = 10 * RATE

    def student_logp(self, audio):
        """The student is a Whisper encoder trained on 30 s inputs: each piece of audio is padded with silence to 30 s,
        as Whisper's feature extractor does, and only the output frames that cover real audio are kept. Without that
        padding, or on pieces longer than about 10 s, its output falls apart after a few seconds (checked on
        al-Fatiha by Husary), so audio goes in 10 s pieces."""
        out = []
        for start in range(0, max(len(audio), 1), self.PIECE):
            piece = audio[start:start + self.PIECE]
            x = np.concatenate([piece, np.zeros(30 * RATE - len(piece), np.float32)])
            mel = logmel(x)[:, :3000]
            feeds = {}
            for name, info in self.inputs.items():
                if "float" in info.type:
                    feeds[name] = mel[None]
                elif "int64" in info.type:
                    feeds[name] = np.zeros(1, np.int64)
                elif "int32" in info.type:
                    feeds[name] = np.zeros(1, np.int32)
            lp = self.sess.run(None, feeds)[0][0]
            out.append(lp[: len(piece) // (2 * HOP)])
        return np.concatenate(out, 0)


# ----------------------------------------------------------------------------------- the app's comparison (Harakat.kt)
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
    syms, prev = [], -1
    best_all = lp.argmax(-1)
    for f, best in enumerate(best_all):
        best = int(best)
        ch = chars[best] if best < len(chars) else None
        if best == blank or ch is None:
            prev = best
            continue
        p = float(np.exp(lp[f, best]))
        vp = None
        if best in vowel_ids:
            e = np.exp(lp[f, vowel_ids])
            vp = e / e.sum()
        if best != prev:
            syms.append(dict(s=ch, p=p, t=f, vp=vp, id=best))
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


def align(ref, hd):
    n, m = len(ref), len(hd)
    s = np.zeros((n + 1, m + 1), dtype=np.int32)
    s[1:, 0] = -np.arange(1, n + 1)
    bi = bj = 0
    for i in range(1, n + 1):
        rc = ref[i - 1]["c"]
        for j in range(1, m + 1):
            v = max(s[i - 1][j - 1] + (2 if rc == hd[j - 1]["c"] else -1), s[i - 1][j] - 1, s[i][j - 1] - 1)
            s[i][j] = v
            if v > s[bi][bj]:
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


def agrees(e, got):
    if e["v"] is None:
        return True
    if got["vp"] is None:
        return got["v"] == e["v"] and got["p"] >= MIN_PROB
    return got["v"] is not None and got["vp"][VI[e["v"]]] >= MIN_PROB


def judge(words, hd):
    """The whole-ayah check: (words marked as read with another haraka, words confirmed right)."""
    ref = expected(words)
    if not ref or not hd:
        return set(), set()
    pairs = align(ref, hd)
    if len(pairs) < MIN_OPEN_PAIRS or len(pairs) < len(ref) * 0.6:
        return set(), set()
    last_word = len(words) - 1
    marked = set()
    for r, h in pairs:
        e = ref[r]
        if e["w"] == 0 and r == 0:
            continue
        if not differs(e, hd[h]):
            continue
        if e["w"] == last_word and not any(x["w"] == last_word and x["v"] for x in ref[r + 1:]):
            continue  # the vowel of an ayah's last letter is dropped at the stop
        marked.add(e["w"])
    at = dict(pairs)
    right = set()
    for word in range(len(words)):
        letters = [r for r in range(len(ref)) if ref[r]["w"] == word and ref[r]["v"]]
        if not letters or word in marked:
            continue
        if all((word == 0 and r == 0) or
               (word == last_word and not any(x["w"] == last_word and x["v"] for x in ref[r + 1:])) or
               (r in at and agrees(ref[r], hd[at[r]])) for r in letters):
            right.add(word)
    return marked, right


def change_haraka(words, k):
    out = list(words)
    w = out[k]
    at = next((i for i, ch in enumerate(w) if ch in (FATHA, KASRA, DAMMA)), -1)
    if at < 0:
        return None
    out[k] = w[:at] + (KASRA if w[at] == FATHA else FATHA) + w[at + 1:]
    return out


def edits(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


# ------------------------------------------------------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--models", nargs="+", required=True, help="name=path; names start with hisn, hisnpad, app (a model fed as the app feeds HisnLabs), muaalem, student or mix")
    ap.add_argument("--vocab")
    ap.add_argument("--quran")
    ap.add_argument("--clips", required=True)
    ap.add_argument("--list", help="lines: file surah ayah")
    ap.add_argument("--threads", type=int, default=2)
    ap.add_argument("--speed", action="store_true")
    ap.add_argument("--title", default="")
    ap.add_argument("--out", required=True)
    a = ap.parse_args()

    lines = []

    def out(s):
        print(s, flush=True)
        lines.append(s)

    out(f"{a.title} machine {platform.machine()}, {os.cpu_count()} cores, onnxruntime {ort.__version__}")

    if a.speed:
        clips = sorted(f for f in os.listdir(a.clips) if f.endswith(".f32"))
        audio = np.concatenate([np.fromfile(os.path.join(a.clips, f), dtype=np.float32) for f in clips[:6]])
        for spec in a.models:
            name, path = spec.split("=", 1)
            for th in (2, 3):
                t0 = time.time()
                m = Model(name, path, th)
                load = time.time() - t0
                m.logp(np.zeros(RATE, np.float32))
                parts = []
                for w in (3, 4, 8, 16):
                    n = int(w * RATE)
                    ts = []
                    for start in (0, n, 2 * n):
                        x = audio[start:start + n]
                        if len(x) < n:
                            x = np.pad(x, (0, n - len(x)))
                        t0 = time.time()
                        m.logp(x)
                        ts.append(time.time() - t0)
                    ts.sort()
                    parts.append(f"{w:g} s: {ts[1]:.2f} s")
                out(f"{name} ({m.size_mb:.0f} MB) threads {th}: " + ", ".join(parts) + f" (load {load:.1f} s)")
        open(a.out, "w").write("\n".join(lines) + "\n")
        return

    voc = json.load(open(a.vocab, encoding="utf-8"))
    global VOCAB
    VOCAB = voc["vocab"]
    chars = [c if isinstance(c, str) and len(c) == 1 else None for c in voc["vocab"]]
    blank = voc.get("blank", 0)
    vowel_ids = [chars.index(v) for v in (FATHA, DAMMA, KASRA)]
    text = {}
    for line in open(a.quran, encoding="utf-8"):
        p = line.rstrip("\n").split("|")
        if len(p) == 3:
            text[(int(p[0]), int(p[1]))] = p[2].split(" ")
    items = []
    for line in open(a.list, encoding="utf-8"):
        p = line.split()
        f = os.path.join(a.clips, p[0])
        if len(p) == 3 and os.path.isfile(f):
            items.append((p[0], text[(int(p[1]), int(p[2]))], np.fromfile(f, dtype=np.float32)))
    secs = sum(len(x) for _, _, x in items) / RATE
    out(f"{len(items)} clips, {secs / 60:.1f} minutes of recitation")

    models = [Model(*s.split("=", 1), a.threads) for s in a.models]
    teacher_seq = {}
    rows = []
    for m in models:
        st = dict(errors=0, words=0, false=0, right=0, cases=0, caught=0, missed=0, undecided=0, e=0, n=0, t=0.0, bad=[])
        m.logp(np.zeros(RATE, np.float32))
        for fname, words, x in items:
          try:
            t0 = time.time()
            lp, _ = m.logp(x)
            st["t"] += time.time() - t0
            syms = ctc(lp, chars, blank, vowel_ids)
            seq = [k["id"] for k in syms]
            if m.kind == "muaalem" or m.name.startswith("muaalemfp"):
                teacher_seq[fname] = seq
            elif fname in teacher_seq:
                st["e"] += edits(seq, teacher_seq[fname])
                st["n"] += max(1, len(teacher_seq[fname]))
            hd = heard(syms)
            marked, right = judge(words, hd)
            voweled = [w for w in range(len(words)) if any(r["w"] == w and r["v"] for r in expected(words))]
            st["words"] += len(voweled)
            st["false"] += len(marked)
            st["right"] += len(right)
            if marked:
                st["bad"].append(f"{fname}: words {sorted(w + 1 for w in marked)}")
            for k in voweled:
                if k == 0:
                    continue
                wk = change_haraka(words, k)
                if wk is None:
                    continue
                st["cases"] += 1
                mk, rk = judge(wk, hd)
                if k in mk:
                    st["caught"] += 1
                elif k in rk:
                    st["missed"] += 1
                else:
                    st["undecided"] += 1
          except Exception as e:
            st["errors"] += 1
            out(f"   {m.name} error on {fname} ({len(x) / RATE:.1f} s): {type(e).__name__}: {e}")
            if st["errors"] == 1:
                out(traceback.format_exc())
        w = max(1, st["words"])
        c = max(1, st["cases"])
        diff = f"{100.0 * st['e'] / st['n']:.1f}%" if st["n"] else "-"
        rows.append(f"{m.name:14s} {m.size_mb:5.0f} MB | false {100.0 * st['false'] / w:5.1f}% | right {100.0 * st['right'] / w:5.1f}% | "
                    f"caught {100.0 * st['caught'] / c:5.1f}% | missed {100.0 * st['missed'] / c:5.1f}% | "
                    f"diff from Muaalem {diff:>6s} | {st['t'] / secs:.3f} s per s of audio | errors {st['errors']}")
        out(rows[-1])
        for b in st["bad"][:12]:
            out(f"   {m.name} false: {b}")
        open(a.out, "w").write("\n".join(lines) + "\n")
    out("SUMMARY")
    for r in rows:
        out(r)
    open(a.out, "w").write("\n".join(lines) + "\n")


if __name__ == "__main__":
    main()
