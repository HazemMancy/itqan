"""itqan-aio run 4: one model that listens as it goes. The base is a streaming model of the Quran (aio4_model.py); it learns to
answer in blocks of about a quarter of a second instead of half a second, and on phone sound.

Each step: a clip as it was recorded goes to a frozen copy of the base, in its own blocks; the same clip, as over a phone, goes to
the model being trained, in small blocks. It learns what was really said (made mistakes included) and to say what the frozen copy
says, up to 0.16 s later. Clips of people with no text are used too: there the frozen copy alone teaches.

Marked at the start and at every look, on voices never trained on:
  people16   walaw-aya's user study (CC BY 4.0): 16 people, each verse right and wrong on purpose; mistakes caught where 0.5% and 1%
             of right words are flagged, and each tajweed rule left out on purpose
  ikhlas     the test people of the Ikhlas set (every fifth), mistakes marked by teachers
  retasy     RetaSy (CC BY 4.0): the 808 clips its judges called right or wrong; how well the two are told apart
  hearing    a held-out file: sounds read wrong, clean and phone; made mistakes heard as said, by kind; held sounds by time
  place      finding the ayah over the whole Quran from sound alone: how often right, and how soon
Every skill has a floor: what the base does in its own blocks, less a small allowance. The best weights are those with the fewest
skills under their floor, then the best score. The run stops by itself, in its second half, when a skill that had reached its floor falls clearly under it twice
running, or when the score has not grown in four looks. After every look all is saved to the release, and the same cell goes on from there.

    python aio4.py --work /tmp/aio4 --hours 8          # on Kaggle, needs GITHUB_TOKEN
    python aio4.py --work /tmp/aio4 --smoke            # a few steps on a CPU, every part once
"""
import argparse
import copy
import glob
import hashlib
import io
import json
import os
import random
import re
import shutil
import subprocess
import sys
import time

import numpy as np
import torch
import torch.nn.functional as F

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import aio4_judge as J  # noqa: E402
import aio4_model as M  # noqa: E402
import aio_exp1 as A  # noqa: E402
import aio_exp2 as B  # noqa: E402
import distill as D  # noqa: E402

VERSION = "itqan-aio run 5, version 1 (from half run 4 and half the base; what is said right is learnt from the base alone)"
TAG = "aio-run5"
START_SHA = "2bda46bf32bca5ffbb03cc12d66eb1e4303fb73c3b299b8f129bc33d7276150e"     # run 4's best
BASE_URL = "https://huggingface.co/obadx/muaalem-fastconformer-base-v1/resolve/71dedb9287be35dfadc8a42471a622b37f47e84c/model.safetensors"
BASE_SHA = "b1abbf1e277d1270fbcc76eb2f5489f5d8091a9dbad25d9c1f385e050e4b19a7"
SMALL = 6                                                  # frames of 40 ms: 0.24 s, what the app will use
BLOCKS, SHARE = (6, 3, 13), (.6, .15, .25)
RETASY = "https://huggingface.co/datasets/RetaSy/quranic_audio_dataset/resolve/main/data/train-0000%d-of-00003.parquet"
STUDY = "https://github.com/walaw-aya/datasets"
KINDS = dict(c=.95, v=.95, o=.3, e=.4, g=.8, d=.5)           # judge 2: where each kind of doubt starts to count
SR = 16000


def lg(x):
    return np.log((x + 1e-4) / (1 - np.minimum(x, 1) + 1e-4))


# ---------------------------------------------------------------------------------------------------------------- people
def bare(s):
    s = s.replace("ی", "ي").replace("ک", "ك").replace("ؤ", "و")
    s = re.sub("[أإآٱ]", "ا", s.replace("ٰ", "ا"))
    return re.sub(r"[^\u0621-\u063a\u0641-\u064a ]", "", s).replace("ى", "ي").replace("ا", "").replace("ء", "").replace("ئ", "").replace("ـ", "").split()


def study(work, most=None):
    """The user study's clips: [dict(x, s, a, lo, hi, bad, wrong, cat, sub, who)]."""
    import difflib
    import librosa
    import openpyxl
    d = os.path.join(work, "walaw-aya")
    if not os.path.isdir(os.path.join(d, "user-study-recordings")):
        subprocess.run(["git", "clone", "-q", "--depth", "1", STUDY, d], check=True, env=dict(os.environ, GIT_LFS_SKIP_SMUDGE="1"))
    pool, out = {}, []
    sheet = openpyxl.load_workbook(os.path.join(d, "user-study-verse-pool.xlsx"), read_only=True).worksheets[0]
    for r in list(sheet.iter_rows(values_only=True))[1:]:
        if not r[2]:
            continue
        s, a, taj = int(r[7]), int(r[8]), r[2][0] == "T"
        clean = lambda t: re.sub("⟪[^⟫]*⟫", "", t).split()
        c, w = clean(r[5] if taj else r[3]), clean(r[6] if taj else r[4])
        q = [bare(x) for x in J.REF[s, a]["w"]]
        cz = [bare(x) for x in c]
        ci, qi = [i for i, x in enumerate(cz) if x], [i for i, x in enumerate(q) if x]
        at = {}
        for i, j, n in difflib.SequenceMatcher(None, [cz[i][0] for i in ci], [q[i][0] for i in qi], autojunk=False).get_matching_blocks():
            for k in range(n):
                at[ci[i + k]] = qi[j + k]
        x, y = (r[5].split(), r[6].split()) if taj else (c, w)
        pool[r[2]] = dict(s=s, a=a, lo=0, hi=len(q), bad=[at[i] for i in range(min(len(x), len(y))) if x[i] != y[i] and i in at])
    files = sorted(glob.glob(os.path.join(d, "user-study-recordings", "*", "*.wav")))
    for p in files[:: max(1, len(files) // most)] if most else files:
        cat, sub, v, k = os.path.basename(p)[:-4].split("__")
        x, _ = librosa.load(p, sr=SR)
        out.append(dict(pool[v], x=x, cat=cat, sub=sub, wrong=k == "incorrect", who=p.split(os.sep)[-2]))
    if not most and len(out) != 544:
        raise ValueError("user study: %d clips, not 544" % len(out))
    return out


NAMES = {"Al-Faatihah": 1, "Al-Ikhlas": 112, "An-Nas": 114, "Ayat al-Kursi": 2, "Al-Kafiroon": 109, "Al-Falaq": 113, "Al-Kauthar": 108, "Al-Asr": 103,
         "Al-Masad": 111, "Al-Humazah": 104, "An-Nasr": 110, "Al-Qadr": 97, "Al-Fil": 105, "Al-Maaoon": 107, "Quraish": 106, "Al-NABAA": 78}


def place_of(s, text):
    t = bare(text)
    for a in ([255] if s == 2 else range(1, 60)):
        if (s, a) not in J.REF:
            break
        f = [(i, z) for i, w in enumerate(J.REF[s, a]["w"]) for z in bare(w)[:1]]
        for k in range(len(f) - len(t) + 1):
            if t and sum(x[1] != y for x, y in zip(f[k: k + len(t)], t)) <= len(t) // 4 and (len(t) > 1 or len(f) == 1):
                return a, f[k][0], f[k + len(t) - 1][0] + 1
    return None


def retasy(work, get, smoke):
    """(the clips its judges marked right or wrong, sounds of people none of whose clips are marked)."""
    import librosa
    import pyarrow.parquet as pq
    import soundfile as sf
    test, free, marked = [], [], set()
    paths = [get(RETASY % i, "retasy-%d.parquet" % i) for i in ((0,) if smoke else (0, 1, 2))]
    cols = ["Surah", "Aya", "final_label", "reciter_id"]
    for p in paths:
        marked |= {r["reciter_id"] for r in pq.read_table(p, columns=cols).to_pylist() if r["final_label"]}
    for p in paths:
        for g in pq.ParquetFile(p).iter_batches(64, columns=cols + ["audio"]):
            for r in g.to_pylist():
                lab = r["final_label"]
                want = lab in ("correct", "in_correct")
                if not want and (r["reciter_id"] in marked or r["Surah"] not in NAMES):
                    continue
                at = place_of(NAMES[r["Surah"]], r["Aya"]) if r["Surah"] in NAMES else None
                if want and not at:
                    continue
                try:
                    x, sr = sf.read(io.BytesIO(r["audio"]["bytes"]), dtype="float32")
                except Exception:  # noqa: BLE001 - a broken file
                    continue
                x = x.mean(1) if x.ndim > 1 else x
                x = librosa.resample(x, orig_sr=sr, target_sr=SR) if sr != SR else x
                if not .6 * SR < len(x) < 28 * SR:
                    continue
                if want:
                    test.append(dict(x=x, s=NAMES[r["Surah"]], a=at[0], lo=at[1], hi=at[2], wrong=lab == "in_correct", who=r["reciter_id"]))
                elif 1.5 * SR < len(x) < 10 * SR:
                    free.append((np.clip(x, -1, 1) * 32767).astype(np.int16))
            if smoke and len(test) >= 6 and len(free) >= 6:
                return test, free
    if not smoke and (len(test) < 700 or len(free) < 2000):
        raise ValueError("RetaSy: %d marked, %d free" % (len(test), len(free)))
    return test, free


def tlog(work, files):
    """Tarteel's open recordings of its users (CC BY 4.0), if the owner of HF_TOKEN has accepted their conditions; else nothing."""
    tok = os.environ.get("HF_TOKEN", "").strip()
    if not tok or not files:
        return []
    out = []
    try:
        import librosa
        import pyarrow.parquet as pq
        import soundfile as sf
        from huggingface_hub import hf_hub_download
        for i in np.linspace(1, 400, files).astype(int):
            p = hf_hub_download("tarteel-ai/tlog", "data/clean-%05d-of-00411.parquet" % i, repo_type="dataset", token=tok, local_dir=os.path.join(work, "tlog"))
            for g in pq.ParquetFile(p).iter_batches(64, columns=["audio"]):
                for r in g.to_pylist():
                    try:
                        x, sr = sf.read(io.BytesIO(r["audio"]["bytes"]), dtype="float32")
                    except Exception:  # noqa: BLE001 - a broken file
                        continue
                    x = x.mean(1) if x.ndim > 1 else x
                    x = librosa.resample(x, orig_sr=sr, target_sr=SR) if sr != SR else x
                    if 1.5 * SR < len(x) < 10 * SR:
                        out.append((np.clip(x, -1, 1) * 32767).astype(np.int16))
            os.remove(p)
            if sum(len(x) for x in out) > 1.2e9:            # 2.4 GB, about 20 hours
                break
    except Exception as e:  # noqa: BLE001 - the run goes on without them
        D.log("TLOG not used:", repr(e)[:200])
    return out


# ----------------------------------------------------------------------------------------------------------------- clips
class Clips(B.Clips):
    """Batches of (clean sound's features, heard sound's features, the sounds said or None, frames)."""

    def __init__(self, files, vocab, batch, seed, real, free, free_share, real_share=.2, changed=.6, phone=.6, plain=.2):
        super().__init__(files, None, vocab, 0, batch, seed, 0.0, changed, phone, real=real, real_share=real_share)
        self.plain = plain                                      # the share of right recitation whose own text is taught
        self.free, self.free_share = free, free_share if free else 0.0

    def __iter__(self):
        info = torch.utils.data.get_worker_info()
        wid, nw = (info.id, info.num_workers) if info else (0, 1)
        torch.set_num_threads(1)
        rng = np.random.default_rng(self.seed * 1000 + wid)
        voices, pool, real = [], [], self._real(rng) if self.real_share else None
        fits = lambda x: 1.2 * SR < len(x) < 12 * SR
        for items, who, cutter in self._sources(wid, nw, rng):
            for k in [j for j in rng.permutation(len(items)) if fits(items[j]["x"])]:
                it, u, kept = items[k], rng.random(), True
                if u < self.free_share:
                    x, seq = self.free[int(rng.integers(len(self.free)))].astype(np.float32) / 32767, None
                    lp = torch.zeros(max(1, len(x) // 640), 2)
                else:
                    if real is not None and u < self.free_share + self.real_share:
                        it = next(real)
                        while not fits(it["x"]):
                            it = next(real)
                    x, seq, lp = it["x"], [i for i, _ in it["seq"]], it["lp"]
                    if it is items[k] and rng.random() < self.changed and len(seq) >= 8:
                        new = cutter.make(it, rng, self.kinds, 4)
                        if new:
                            x, seq = new[:2]
                            kept = False
                if not fits(x) or (seq is not None and len(seq) < 5):
                    continue
                # Run 4 was taught the text of right recitation nearly all the time and began to mend what people say wrong. Here most
                # of it is learnt from the frozen base's hearing alone; the text itself is taught on mistakes, made ones and people's.
                if kept and not str(it.get("who", "")).startswith("ikhlas") and rng.random() > self.plain:
                    seq = None
                y, _, x = D.augment(np.asarray(x, np.float32), lp, rng, voices, self.phone, with_plain=True)
                voices.append(np.asarray(x, np.float32))
                del voices[:-24]
                a, b = M.mel(x), M.mel(y)
                if a.shape != b.shape or not (torch.isfinite(a).all() and torch.isfinite(b).all()):
                    continue
                if seq is not None and len(seq) >= a.shape[1] // 4 - 30:
                    continue
                pool.append((a, b, seq))
                if len(pool) >= self.batch * 8:
                    pool.sort(key=lambda p: p[0].shape[1])
                    groups = [pool[i: i + self.batch] for i in range(0, len(pool), self.batch)]
                    for g in rng.permutation(len(groups)):
                        yield collate(groups[g])
                    pool = []


def collate(g):
    n = max(a.shape[1] for a, _, _ in g)
    pad = lambda z: F.pad(z, (0, n - z.shape[1]), value=float(z.min()))
    return (torch.stack([pad(a) for a, _, _ in g]), torch.stack([pad(b) for _, b, _ in g]), [s for *_, s in g],
            torch.tensor([a.shape[1] // 4 for a, _, _ in g]))


def loss_of(model, base, batch, block, device, side, kd=2.0):
    """What was said, and what the frozen copy says (up to four frames, 0.16 s, later)."""
    clean, heard, seqs, l = batch
    amp = lambda d: torch.autocast(device_type="cuda", dtype=torch.float16, enabled=d != "cpu")
    with torch.no_grad(), amp(side):
        r = base(clean.to(side), l.to(side)).float().to(device)
    with amp(device):
        s = model(heard.to(device), l.to(device), block=block).float()
    l = l.to(device)
    said = [i for i, q in enumerate(seqs) if q is not None]
    c = s.sum() * 0
    if said:
        c = F.ctc_loss(s[said].transpose(0, 1), torch.tensor([v for i in said for v in seqs[i]], device=device), l[said],
                       torch.tensor([len(seqs[i]) for i in said], device=device), blank=0, zero_infinity=True)
    n = (r.argmax(-1) != 0).float()                         # the frozen copy's sounds in each clip, to share the loss out by
    t = torch.arange(r.shape[1], device=device)[None]
    n = (n * (t < l[:, None])).sum(1).clamp(min=4)
    k = []
    for d in range(5):
        m = r.shape[1] - d
        z = (r[:, :m].exp() * (r[:, :m] - s[:, d:])).sum(-1)
        k.append((z * (t[:, :m] < (l - d)[:, None])).sum(1) / n)
    k = torch.stack(k).min(0).values.mean()
    return c + kd * k, float(c.detach()), float(k.detach())


# ----------------------------------------------------------------------------------------------------------------- marks
def doubts(lp, c):
    """{word: the strongest doubt about its letters and harakat}, {(word, rule): doubt} for one clip."""
    w, t = {}, {}
    for i, k, x in J.judge(lp.astype(np.float64), c["s"], c["a"], c["lo"], c["hi"]):
        if k in KINDS:
            w[i] = max(w.get(i, -99), float(lg(x) - lg(KINDS[k])))
        elif k in "AIHQ" or k == "W":
            t[i, k] = max(t.get((i, k), 0), x)
    return w, t


def caught(right, wrong, share):
    """How many of the wrong words (%) are flagged where [share] % of the right ones are."""
    return round(100.0 * float(np.mean(np.array(wrong) > np.quantile(right, 1 - share / 100))), 1) if right and wrong else 0.0


def marks(model, data, vocab, block, device, each):
    """All the marks of the model reading live in blocks of [block]. Higher is better for all but those named 'wrong' or 'seconds'."""
    model.eval()
    rd, out = (lambda x: M.read(model, x, block, device)), {}
    # 16 people
    right, wrong, rules, place = [], [], {}, []
    for c in data["study"]:
        lp = rd(c["x"])
        w, t = doubts(lp, c)
        for i, x in w.items():
            if c["cat"] == "Tajweed":
                if c["wrong"] and any(abs(i - b) < 2 for b in c["bad"]) or (c["s"], c["a"]) == (79, 11) and i == 3:
                    continue                                # the rule left out touches its neighbours; 79:11 ends in a tanween all read out
                right.append(x)
            else:
                (wrong if c["wrong"] and i in c["bad"] else right).append(x)
        if c["cat"] == "Tajweed":
            v = max([x for (i, k), x in t.items() if i in c["bad"]] + [1 / (1 + np.exp(-w[i])) if i in w else 0 for i in c["bad"]] + [0])
            rules.setdefault(c["sub"], ([], []))[int(c["wrong"])].append(v)
        if not c["wrong"] and len(place) < data["places"]:
            s, y = J.Finder().find(lp)
            place.append((y == c["s"] * 1000 + c["a"], s))
    out["people16 caught at 0.5%"], out["people16 caught at 1%"] = caught(right, wrong, .5), caught(right, wrong, 1)
    for r in ("Ikhfa", "Iqlab", "Idgham_Ghunnah", "Idgham_NoGhunnah", "Idgham_Mutjanisain", "Idgham_Mutqaribain", "Qalqala"):
        if r in rules and all(rules[r]):
            a, b = rules[r]
            out["tajweed %s told apart" % r] = round(100.0 * float(np.mean([(y > x) + .5 * (y == x) for x in a for y in b])), 1)
    out["place found right"] = round(100.0 * float(np.mean([p for p, _ in place])), 1) if place else 0.0
    out["place seconds"] = round(float(np.median([s for p, s in place if p] or [9.])), 2)
    # the Ikhlas test people
    right, wrong = [], []
    for c in data["ikhlas"]:
        w, _ = doubts(rd(c["x"]), c)
        for i, x in w.items():
            (wrong if i in c["bad"] else right).append(x)
    out["ikhlas caught at 1%"], out["ikhlas caught at 2%"] = caught(right, wrong, 1), caught(right, wrong, 2)
    # RetaSy
    a, b = [], []
    for c in data["retasy"]:
        (b if c["wrong"] else a).append(max(doubts(rd(c["x"]), c)[0].values(), default=-99))
    out["retasy told apart"] = round(100.0 * float(np.mean([(y > x) + .5 * (y == x) for x in a for y in b])), 1) if a and b else 0.0
    # hearing, on a file never trained on
    items, rng = data["held"], np.random.default_rng(11)
    for name in ("clean", "phone"):
        bad = n = 0
        for it in items[: data["hear"]]:
            x = it["x"] if name == "clean" else D.phone_view(it["x"], torch.zeros(len(it["x"]) // 640 + 1, 2), rng)[0]
            want = [i for i, _ in it["seq"]]
            bad += D.edits(A_letters(D.greedy(rd(x).argmax(-1).tolist(), 0), vocab), A_letters(want, vocab))
            n += len(A_letters(want, vocab))
        out["hearing wrong %s" % name] = round(100.0 * bad / max(1, n), 2)
    wrap = Wrapped(model, block, device)
    keep = D.app_mel
    D.app_mel = lambda fe, x: M.mel(x)
    try:
        got = B.kinds_heard(wrap, None, items, vocab, 0, device, each)
    finally:
        D.app_mel = keep
    out.update({"made " + k: float(v) for k, v in got.items() if k.endswith(" heard")})
    out.update(held_sounds(rd, items, vocab, each))
    return json.loads(json.dumps(out, default=float))


def A_letters(seq, vocab):
    """The letters and harakat alone, nothing doubled: madd lengths are marked by time."""
    out = []
    for i in seq:
        if vocab[i] in A.LETTERS or vocab[i] in A.SHORT or vocab[i] in "وي":
            if not out or out[-1] != i:
                out.append(i)
    return out


class Wrapped:
    """The model as the older marks call it: features in, log-probabilities out, the quiet around the clip included."""

    def __init__(self, m, block, device):
        self.m, self.b, self.d = m, block, device

    def __call__(self, mel, lens=None, block=None):
        with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=self.d != "cpu"):
            return self.m(mel.to(self.d), block=self.b).float()


def held_sounds(rd, items, vocab, each):
    """Held sounds made shorter or longer: how often the measured time changes the right way by over 0.06 s (%)."""
    cutter, out = B.Cutter(items, vocab), {}
    for kind in B.LENGTHS:
        rng, cases = np.random.default_rng(41), []
        for it in cutter.items:
            c = cutter.make(it, rng, (kind,), 1) if len(cases) < each else None
            if c:
                cases.append((it["x"], c))
        ok = 0
        for x0, (x1, seq, did) in cases:
            _, k, new, _ = did[0]
            run, h = len(A.letters(seq[: k + 1])) - 1, []
            for x in (x0, x1):
                s = B.held(B.timed(torch.from_numpy(rd(x)), 0), run, new[0])
                h.append(None if s is None else 2 * s)      # held() counts frames of 20 ms, ours are 40
            ok += None not in h and (h[1] - h[0]) * np.sign(len(x1) - len(x0)) > .06
        out["held sound made %s, seen by time" % kind] = round(100.0 * ok / max(1, len(cases)), 1)
    return out


SKILLS = {                                                  # what is watched: how far under the base's own blocks it may be
    "people16 caught at 0.5%": 4, "people16 caught at 1%": 3, "ikhlas caught at 1%": 5, "ikhlas caught at 2%": 5, "retasy told apart": 2,
    "place found right": 3, "hearing wrong clean": -.4, "hearing wrong phone": -.4,
    "held sound made shorter, seen by time": 5, "held sound made longer, seen by time": 5}


def floors(b):
    """The floor of each skill from the base's marks in its own blocks. Negative allowances: lower is better."""
    f = {k: b[k] - v for k, v in SKILLS.items() if k in b}
    f.update({k: v - (2 if "phone" in k else 6) for k, v in b.items() if k.startswith("made ")})     # phone sound is the weak side: hardly any less
    f.update({k: v - 8 for k, v in b.items() if k.startswith("tajweed ")})
    return f


def under(m, f):
    """The skills under their floor."""
    return [k for k, v in f.items() if (m[k] > v if "wrong" in k else m[k] < v)]


def score(m):
    made = [v for k, v in m.items() if k.startswith("made ")]
    taj = [v for k, v in m.items() if k.startswith("tajweed ")]
    return round(float(2 * m["people16 caught at 0.5%"] + m["people16 caught at 1%"] + m["ikhlas caught at 1%"] + m["ikhlas caught at 2%"] + 2 * m["retasy told apart"]
                       + np.mean(made or [0]) + np.mean(taj or [0]) + m["place found right"] - 10 * m["hearing wrong clean"] - 5 * m["hearing wrong phone"]), 2)


# ------------------------------------------------------------------------------------------------------------------ main
def stop(why):
    print(">>> وقفت: %s. ابعت آخر السجل." % why, flush=True)
    sys.exit(1)


def ikhlas_test(smoke):
    import aio_real as R
    out, text = [], R.K.text()
    for r in R.rows("ikhlas"):
        who = R.person(r["audio"].get("path"))
        if who is None or who % 5:
            continue
        x, v = R.sound(r["audio"]), int(r["verse_number"])
        if not .5 * SR < len(x) < 28 * SR:
            continue
        said, _ = R.ikhlas_marks(r)
        words = text[112, v]
        out.append(dict(x=x, s=112, a=v, lo=0, hi=len(words), bad=[i for i, w in enumerate(words) if R.bare(w) in said], who=who))
        if smoke and len(out) >= 8:
            break
    if not smoke and len(out) < 200:
        raise ValueError("Ikhlas test: %d clips" % len(out))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    ap.add_argument("--hours", type=float, default=8)
    ap.add_argument("--shards", type=int, default=120)
    ap.add_argument("--batch", type=int, default=12)
    ap.add_argument("--lr", type=float, default=2e-5)
    ap.add_argument("--start", default="", help="a local copy of run 4's best")
    ap.add_argument("--tlog", type=int, default=24, help="files of Tarteel's open recordings, if their conditions were accepted")
    ap.add_argument("--smoke", action="store_true")
    ap.add_argument("--resume", default="", help="rehearsal only: a folder that stands for the releases")
    ap.add_argument("--base", default="", help="a local copy of the base's weights")
    a = ap.parse_args()
    D.log(VERSION)
    if a.smoke:
        a.shards, a.batch, a.tlog = 1, 2, 0
    begin, w = time.time(), a.work
    os.makedirs(os.path.join(w, "shards"), exist_ok=True)
    device = "cuda:0" if torch.cuda.is_available() else "cpu"
    side = "cuda:1" if torch.cuda.device_count() > 1 else device
    tok = os.environ.get("GITHUB_TOKEN", "").strip()

    def get(url, name):
        p = os.path.join(w, name)
        if not os.path.exists(p):
            D._get(url, p)
        return p
    base_path = a.base or get(BASE_URL, "base.safetensors")
    if hashlib.sha256(open(base_path, "rb").read()).hexdigest() != BASE_SHA:
        stop("ملف الموديل الأساسي مختلف عن اللي اتراجع")
    voc = json.load(open(get(A.BASE + "distill-work-v8/teacher-vocab.json", "vocab.json"), encoding="utf-8"))["vocab"]
    if voc != J.V:
        stop("قائمة الحروف مختلفة")
    names = ["shard-%05d.pt" % i for i in ([0] if a.smoke else np.linspace(0, 198, a.shards).astype(int))]
    for k, n in enumerate(names + ["shard-00199.pt"]):
        get(A.BASE + "distill-work-v5/" + n, os.path.join("shards", n))
        if k % 20 == 0:
            D.log("recitations: %d of %d files" % (k + 1, len(names) + 1))
    files = [os.path.join(w, "shards", n) for n in names]
    try:
        marked, free = retasy(w, get, a.smoke)
        data = dict(study=study(w, 40 if a.smoke else None), ikhlas=ikhlas_test(a.smoke), retasy=marked, held=A.items_of(os.path.join(w, "shards", "shard-00199.pt"), 0, set()),
                    places=4 if a.smoke else 100, hear=4 if a.smoke else 150)
    except Exception as e:  # noqa: BLE001 - without the people the run has no judge
        stop("مجموعات الاختبار ما اتحمّلتش (%r)" % e)
    more = tlog(w, a.tlog)
    D.log("people without marks: %d clips of RetaSy, %d of TLOG; test: %d clips of the study, %d Ikhlas, %d RetaSy" % (
        len(free), len(more), len(data["study"]), len(data["ikhlas"]), len(data["retasy"])))
    real = [] if a.smoke else B.people_files(get, False, voc)[0]
    if any(os.path.basename(p).startswith("ikhlas") for p in real):
        test = {c["who"] for c in data["ikhlas"]}
        mine = {it["who"] for p in real if os.path.basename(p).startswith("ikhlas") for it in torch.load(p, weights_only=False)}
        if mine & {"ikhlas-%d" % x for x in test}:
            stop("ناس الاختبار موجودين في التدريب")
    each = 2 if a.smoke else 60
    model, base = M.load(base_path).to(device), M.load(base_path).to(side).eval()
    for p in base.parameters():
        p.requires_grad_(False)
    got = a.start or get(A.BASE + "aio-run4/aio-run4-best.pt", "run4-best.pt")
    if hashlib.sha256(open(got, "rb").read()).hexdigest() != START_SHA:
        stop("نسخة التدريب الرابع مختلفة عن اللي اتراجعت")
    four = torch.load(got, map_location="cpu", weights_only=True)["model"]
    model.load_state_dict({k: .5 * four[k].float() + .5 * v.float().cpu() for k, v in base.state_dict().items()})
    log = dict(version=VERSION, looks=[], done=0.0)
    avg = B.Average(model, .999 if not a.smoke else .5)
    opt = torch.optim.AdamW(model.parameters(), lr=a.lr, weight_decay=.01)
    if a.resume:
        A.BASE = "file://" + a.resume + "/"                      # the rehearsal of going on, from files here
    s = newest(TAG, w) if a.resume or not a.smoke else None
    if s:
        log = json.loads(s["log"])
        model.load_state_dict({k: v.float() for k, v in s["now"].items()})
        avg.m.load_state_dict({k: v.float() for k, v in s["avg"].items()})
        avg.n = 10 ** 6
        D.log("going on from %.0f%% of the run" % (100 * log["done"]))
    if "base" not in log:
        log["base"] = marks(base if side == device else model, data, voc, 13, device, each)
        D.log("the base in its own blocks:", json.dumps(log["base"], ensure_ascii=False))
        log["start"] = marks(model, data, voc, SMALL, device, each)
        D.log("the start (half run 4, half the base) in small blocks:", json.dumps(log["start"], ensure_ascii=False))
        log["best"] = [len(under(log["start"], floors(log["base"]))), -score(log["start"]), -1]
    fl = floors(log["base"])                               # and nothing that the start has already won may be lost either
    fl = {k: (min if "wrong" in k else max)(v, floors(log["start"])[k]) for k, v in fl.items()}
    log["best"] = log["best"] if log["best"][2] >= 0 else [len(under(log["start"], fl)), -score(log["start"]), -1]
    best_path = os.path.join(w, TAG + "-best.pt")
    if log["best"][2] < 0:
        torch.save({"model": {k: (.5 * four[k].float() + .5 * v.float().cpu()).half() for k, v in base.state_dict().items()}, "step": 0}, best_path)
    elif s:
        torch.save({"model": s["best"], "step": log["looks"][log["best"][2]]["step"]}, best_path)

    def report(end):
        b = log["looks"][log["best"][2]]["marks"] if log["best"][2] >= 0 else log["start"]
        lines = [VERSION, "steps %d, looks %d, best look %d%s" % (log.get("step", 0), len(log["looks"]), log["best"][2] + 1, ", " + end if end else ""),
                 "skill | base, 0.52 s blocks | start, 0.24 s blocks | best, 0.24 s blocks | floor"]
        low = under(b, fl)
        for k in sorted(b, key=lambda k: (k not in low, k)):
            lines.append("%s%s | %s | %s | %s | %s" % ("UNDER  " if k in low else "", k, log["base"].get(k), log["start"].get(k), b[k], round(fl[k], 2) if k in fl else ""))
        for i, x in enumerate(log["looks"]):
            lines.append("look %d step %d score %.2f under: %s" % (i + 1, x["step"], x["score"], ", ".join(x["under"]) or "none"))
        p = os.path.join(w, TAG + "-report.txt")
        open(p, "w").write("\n".join(lines) + "\n")
        return p, low

    def save(end="", must=False):
        """All in one file, under two names in turn, so that one whole copy is always there; the best and the report at the end."""
        log["saves"] = log.get("saves", 0) + 1
        f = os.path.join(w, "%s-state-%s.pt" % (TAG, "ab"[log["saves"] % 2]))
        torch.save({"now": half(model), "avg": half(avg.m), "best": torch.load(best_path, map_location="cpu", weights_only=True)["model"],
                    "log": json.dumps(log, ensure_ascii=False)}, f)
        p, low = report(end)
        if os.path.isdir("/kaggle/working") and not a.smoke:
            for x in (best_path, p):
                shutil.copy(x, "/kaggle/working/")
        # the report goes up last and only at the end: its being there is what says that the run is over
        for x in (f,) + ((best_path, p) if end else ()):
            for k in range(4 if tok and not a.smoke else 0):
                try:
                    A.upload([x], TAG, tok)
                    break
                except Exception as e:  # noqa: BLE001 - one failed upload must not stop the training
                    D.log("upload of %s failed (%d): %r" % (os.path.basename(x), k + 1, e))
                    if must and k == 3:
                        stop("الحفظ في الريبو مش شغال، راجع GITHUB_TOKEN")
                    time.sleep(20)
        return p, low
    save(must=True)                                        # nothing is trained unless it can be kept
    pool = more + free
    dl = torch.utils.data.DataLoader(Clips(files, voc, a.batch, 11 + int(1000 * log["done"]), real, pool, .3 if len(more) > 1000 else .15), batch_size=None,
                                     num_workers=4 if device != "cpu" else 0, prefetch_factor=4 if device != "cpu" else None)
    # The schedule goes by the clock and by the share already done, so it always ends low.
    t0, had, left = time.time(), log["done"], begin + a.hours * 3600 - time.time()
    every = 1 / 10
    first = log.get("step", 0)
    due, step, rnd, H, why, t1, wait = had + every, first, random.Random(3 + int(1000 * had)), [], "", time.time(), 0.0
    scaler = torch.amp.GradScaler("cuda", enabled=device != "cpu")
    model.train()
    bad = 0
    for batch in dl:
        wait += time.time() - t1
        done = had + (1 - had) * (time.time() - t0) / max(1.0, left) if not a.smoke else (step + 1) / 4
        for g in opt.param_groups:
            g["lr"] = a.lr * min(1.0, (step - first + 1) / 200) * max(.03, .5 * (1 + np.cos(np.pi * min(1.0, done))))
        loss, c, k = loss_of(model, base, batch, rnd.choices(BLOCKS, SHARE)[0], device, side)
        opt.zero_grad(set_to_none=True)
        if torch.isfinite(loss):
            scaler.scale(loss).backward()
            scaler.unscale_(opt)
            torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
            scaler.step(opt)
            scaler.update()
            avg.add(model)
        else:
            bad += 1
            if bad > 50 + step // 20:
                stop("الحساب بيطلع أرقام مش صالحة")
        step += 1
        H.append((c, k))
        if step % 100 == 0 or a.smoke:
            z = np.mean(H[-100:], 0)
            D.log("step %d  said %.3f  as the base %.3f  %.2f s/step  %.0f%% done, %.0f%% waiting for clips, %d skipped" % (
                step, z[0], z[1], (time.time() - t0) / max(1, step - first), 100 * done, 100 * wait / (time.time() - t0), bad))
        over = done >= 1
        if over or done >= due or a.smoke and step == 2:
            due = done + every
            m = marks(avg.m, data, voc, SMALL, device, each)
            low, sc = under(m, fl), score(m)
            log["looks"].append(dict(step=step, marks=m, under=low, score=sc))
            log["done"] = min(1.0, done)
            D.log("look %d, step %d, score %.2f, under their floor: %s" % (len(log["looks"]), step, sc, low or "none"))
            D.log(json.dumps(m, ensure_ascii=False))
            if [len(low), -sc] < log["best"][:2]:
                log["best"] = [len(low), -sc, len(log["looks"]) - 1]
                torch.save({"model": half(avg.m), "step": step}, best_path)
            why = "" if a.smoke else fallen(log["looks"], fl, log["base"], done)
            log["step"] = step
            save("ended" if over or why else "")
            model.train()
            if over or why:
                break
        t1 = time.time()
    p, low = report(why or "ended")
    print("\n" + open(p).read(), flush=True)
    if why:
        print(">>> التدريب وقف لوحده: %s. أحسن نسخة محفوظة." % why)
    print(">>> انتهى التدريب. أحسن نسخة عند النظرة %d، والمهارات اللي تحت حدّها: %d. التقرير %s." % (
        log["best"][2] + 1, len(low), "اترفع للريبو" if tok and not a.smoke else "فوق"), flush=True)


def fallen(looks, fl, base, done):
    """Why the run should stop now, or nothing. Small tests move by chance, so only a clear fall counts: a skill that had reached its
    floor and then, two looks running in the second half, is under it by as much again."""
    if done >= .5 and len(looks) >= 3:
        clear = lambda m: {k for k, v in fl.items() if (m[k] - v if "wrong" in k else v - m[k]) > max(abs(v - base[k]), .4 if "wrong" in k else 6)}
        lost = [k for k in clear(looks[-1]["marks"]) & clear(looks[-2]["marks"]) if any(k not in x["under"] for x in looks[:-2])]
        if lost:
            return "مهارة وقعت وقوع واضح مرتين ورا بعض (%s)" % ", ".join(lost)
    top = max(range(len(looks)), key=lambda i: looks[i]["score"])
    if done >= .5 and len(looks) - 1 - top >= 4:
        return "مفيش تحسن في آخر 4 نظرات"
    return ""


def half(m):
    return {k: (v.half() if v.is_floating_point() else v).cpu().clone() for k, v in m.state_dict().items()}


def newest(tag, work):
    """The newest whole state saved in the release, or None when none was ever saved there. Any other trouble stops the run."""
    import urllib.error
    import urllib.request
    found, seen = [], False
    for k in "ab":
        name = "%s-state-%s.pt" % (tag, k)
        for t in range(5):
            try:
                p = os.path.join(work, "had-" + name)
                with urllib.request.urlopen(A.BASE + tag + "/" + name, timeout=120) as r, open(p, "wb") as f:
                    shutil.copyfileobj(r, f, 1 << 20)
                s = torch.load(p, map_location="cpu", weights_only=True)
                found.append((json.loads(s["log"]).get("saves", 0), s))
                os.remove(p)
                break
            except urllib.error.HTTPError as e:
                if e.code == 404:
                    break
                seen = True
            except Exception as e:  # noqa: BLE001 - tried again
                D.log("reading %s: %r" % (name, e))
                seen = True
            time.sleep(20)
    if not found and seen:
        stop("فيه حفظ قديم في الريبو ومش عارف أقراه. شغّل الخلية تاني بعد شوية")
    return max(found, key=lambda x: x[0])[1] if found else None


if __name__ == "__main__":
    main()
