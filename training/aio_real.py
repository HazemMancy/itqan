"""Real recordings of ordinary people for itqan-aio (runs on Kaggle, where Hugging Face is open; about an hour of GPU).

For training, only sets whose licence allows it and whose readings can be checked:
  greentech  user_recited_verses_full     CC BY 4.0  real phone users, ayah known, no speaker ids, mistakes unmarked
  events     quran-recitation-events      CC BY 4.0  reciter R1 only; word-level mistakes; R2 is kept for the test
  ikhlas     Surah_Ikhlas-Labeled_Dataset CC BY 4.0  one surah, so at most IKHLAS_MAX clips; every fifth person for the test
For the test only:
  bench      obadx/qdat_bench             Apache-2.0 one clip of nearly every qdat reader, sounds written by experts. That
                                          is why obadx/qdat is not trained on: its readers are the same people.
  errors     quran-recitation-errors      MIT        Hafs rows only. Its card doesn't say where the audio comes from, so it
                                          is neither trained on nor copied to our repository.

The target of a training clip is what the teacher (w2v-bert) hears, and the clip is kept only where that agrees with the
label: a clip of a known ayah must match its text, and a clip with a marked mistake must differ from the text at the
marked word and nowhere else. The clips go to the prerelease real-work-v1 as shards like distill-work-v5, with
SOURCES.txt. The test marks of any model on the test people come from [test].

    python aio_real.py --work /tmp/real            # prepares and uploads; each set stands alone, a failure skips it
"""
import argparse
import io
import json
import os
import re
import sys
import time

import numpy as np
import torch

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(HERE, "..", "tools", "aio")]
import distill as D  # noqa: E402
import known_text as K  # noqa: E402
import teacher_w2vbert as W  # noqa: E402

TAG, OPEN = "real-work-v1", {"cc-by-4.0", "mit", "apache-2.0", "cc0-1.0"}
SETS = dict(greentech="greentechapps/user_recited_verses_full", events="nurlingo/quran-recitation-events",
            ikhlas="MuazAhmad7/Surah_Ikhlas-Labeled_Dataset", bench="obadx/qdat_bench", errors="sobolev210/quran-recitation-errors")
IKHLAS_MAX, LONGEST = 300, 24.0
BARE = re.compile("[^ء-ي]")


# ---------------------------------------------------------------------------------------------------------- the files
def rows(name, config=None, split=None):
    """(rows of the set, revision) after checking the licence on its card. Audio stays as bytes."""
    from datasets import Audio, load_dataset
    from huggingface_hub import HfApi
    info = HfApi().dataset_info(SETS[name])
    card = info.card_data
    lic = (card.get("license") if card else None) or ""
    lic = lic if isinstance(lic, list) else [lic]
    if not lic or any(x not in OPEN for x in lic):
        raise ValueError("licence is %r, not one we may use" % (lic,))
    ds = load_dataset(SETS[name], *([config] if config else []), split=split or "train", revision=info.sha)
    for c, f in ds.features.items():
        if isinstance(f, Audio):
            ds = ds.cast_column(c, Audio(decode=False))
    D.log(name, info.sha[:10], lic, len(ds), "rows", {k: str(v)[:40] for k, v in ds.features.items()})
    return ds, info.sha, lic[0]


def sound(a):
    """16 kHz mono float audio from a row's audio cell."""
    import soundfile as sf
    raw = a.get("bytes") or open(a["path"], "rb").read()
    x, sr = sf.read(io.BytesIO(raw), dtype="float32", always_2d=True)
    x = x.mean(1)
    if sr != D.SR:
        import librosa
        x = librosa.resample(x, orig_sr=sr, target_sr=D.SR)
    return x


# --------------------------------------------------------------------------------------------- text against the reading
def bare(s):
    s = re.sub("[أإآٱ]", "ا", s.replace("ٰ", "ا")).replace("ى", "ا").replace("ة", "ه")
    return BARE.sub("", s).replace("ا", "").replace("ء", "")


def judge(lp, words, chars):
    """For each word: "wrong" (a letter or haraka was heard differently), "ok" or "?", by the known text."""
    out, _ = K.score(lp.astype(np.float64), words, chars)
    by = {}
    for w, v, q, no in out:
        if v < 0:                                           # a letter: [the written one, another], missing
            bad, ok = max(q[1], no) >= .8, q[0] >= .6
        else:
            bad, ok = max(q[k] for k in range(3) if k != v) >= .8, q[v] + max(0, -no) >= .6
        b, o = by.get(w, (False, True))
        by[w] = (b or bad, o and ok)
    return ["wrong" if by.get(w, (0, 1))[0] else "ok" if by.get(w, (0, 1))[1] else "?" for w in range(len(words))]


def split_long(x, lp, blank, longest=LONGEST):
    """Pieces of a long recording cut in its pauses: [(audio, teacher frames)]."""
    hop = len(x) / lp.shape[0]
    quiet = (lp.argmax(-1) == blank).numpy()
    lev = np.array([np.sqrt(np.mean(x[int(t * hop): int((t + 1) * hop)] ** 2) + 1e-12) for t in range(lp.shape[0])])
    quiet &= lev < .15 * np.percentile(lev, 80)
    pauses, t = [], 0
    while t < len(quiet):
        e = t
        while e < len(quiet) and quiet[e]:
            e += 1
        if e - t >= 8:                                      # a third of a second
            pauses.append((t + e) // 2)
        t = max(e, t + 1)
    out, a, last = [], 0, None
    for p in pauses + [len(quiet)]:
        if (p - a) * hop > longest * D.SR and last is not None and last > a:
            out.append((a, last))
            a = last
        last = p
    if last and last > a:
        out.append((a, last))
    return [(x[int(a * hop): int(b * hop)], lp[a:b]) for a, b in out if 1.5 * D.SR < (b - a) * hop <= 28 * D.SR]


def entry(x, lp, who, text):
    return dict(audio=torch.from_numpy((np.clip(x, -1, 1) * 32767).astype(np.int16)), logp=lp.half(), reciter=who, text=text)


# ------------------------------------------------------------------------------------------------------------ the sets
class Maker:
    def __init__(self, teacher, vocab, blank):
        self.t, self.vocab, self.blank, self.q = teacher, vocab, blank, K.text()
        self.chars = [""] + list(vocab[1:])
        self.train, self.count, self.src = [], {}, []

    def hear(self, x):
        return self.t.logp(x)

    def note(self, name, what):
        self.count.setdefault(name, {}).setdefault(what, 0)
        self.count[name][what] += 1

    def greentech(self, limit=9000):
        ds, rev, lic = rows("greentech")
        self.src.append((SETS["greentech"], rev, lic, "clips whose reading matches the ayah"))
        for r in ds.select(range(min(limit, len(ds)))):
            words = self.q.get((int(r["sura"]), int(r["ayah"])))
            x = sound(r["audio"])
            if not words or not 1.5 * D.SR < len(x) < 28 * D.SR:
                self.note("greentech", "no text or length")
                continue
            lp = self.hear(x)
            j = judge(lp.numpy(), words, self.chars)
            if "wrong" in j or j.count("ok") < .8 * len(j):
                self.note("greentech", "reading and text differ")
                continue
            self.note("greentech", "kept")
            self.train.append(entry(x, lp, "greentech", "%s:%s" % (r["sura"], r["ayah"])))

    def events(self):
        cases = {}
        for split in ("train", "test"):
            ds, rev, lic = rows("events", split=split)
            cases.update({r["case_id"]: r for r in ds})
        self.src.append((SETS["events"], rev, lic, "reciter R1, cut in the pauses"))
        for split in ("train", "test"):
            for r in rows("events", "audio", split)[0]:
                if r["reciter"] != "R1":
                    continue
                c, x = cases.get(r["case_id"]), sound(r["audio"])
                units = c["units"] if isinstance(c["units"], list) else json.loads(c["units"])
                said = bare("".join(str(u.get("transcript") or "") for u in units))
                for piece, plp in [p for y in range(0, len(x), 28 * D.SR * 4) for p in
                                   split_long(x[y: y + 28 * D.SR * 4], self.hear(x[y: y + 28 * D.SR * 4]), self.blank)]:
                    heard = bare("".join(self.vocab[i] for i in D.greedy(plp.argmax(-1).tolist(), self.blank)))
                    heard = re.sub(r"(.)\1+", r"\1", heard)
                    if len(heard) < 6 or inside(heard, re.sub(r"(.)\1+", r"\1", said)) > .12 * len(heard):
                        self.note("events", "reading and transcript differ")
                        continue
                    self.note("events", "kept")
                    self.train.append(entry(piece, plp, "events-R1", r["case_id"]))

    def ikhlas(self):
        ds, rev, lic = rows("ikhlas")
        self.src.append((SETS["ikhlas"], rev, lic, "at most %d clips; every fifth person kept for the test" % IKHLAS_MAX))
        for r in ds.shuffle(seed=5):
            who = person(r["audio"].get("path"))
            if who is None or who % 5 == 0 or self.count.get("ikhlas", {}).get("kept", 0) >= IKHLAS_MAX:
                self.note("ikhlas", "test person, no person or over the cap")
                continue
            words, x = self.q[112, int(r["verse_number"])], sound(r["audio"])
            if not D.SR < len(x) < 28 * D.SR:
                self.note("ikhlas", "length")
                continue
            lp = self.hear(x)
            j = judge(lp.numpy(), words, self.chars)
            wrong = {bare(w) for w, s in zip(words, j) if s == "wrong"}
            place = {bare(w) for w in str(r["error_location"] or "").split()}
            right = r["label_name"] == "correct"
            if (right and wrong) or (not right and not (wrong and wrong <= place)):
                self.note("ikhlas", "reading and label differ")
                continue
            self.note("ikhlas", "kept")
            self.train.append(entry(x, lp, "ikhlas-%d" % who, "112:%s" % r["verse_number"]))


def inside(a, b):
    """The fewest edits that turn [a] into some piece of [b]."""
    prev = [0] * (len(b) + 1)
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return min(prev)


def person(path):
    m = re.search(r"ID0*(\d+)", os.path.basename(path or ""))
    return int(m.group(1)) if m else None


# ------------------------------------------------------------------------------------------------------------- the test
def tests():
    """The recordings of the test people, as [(kind of row, audio, what is known)]. A set that fails is left out."""
    q, out = K.text(), []

    def bench():
        for r in rows("bench")[0]:
            yield "bench", sound(r["audio"]), dict(seq=r["phonetic_transcript"])

    def ikhlas():
        for r in rows("ikhlas")[0]:
            who = person(r["audio"].get("path"))
            if who is not None and who % 5 == 0:
                yield "ikhlas", sound(r["audio"]), dict(words=q[112, int(r["verse_number"])], place=[
                    bare(w) for w in str(r["error_location"] or "").split()], right=r["label_name"] == "correct", kind=str(r["error_type"]))

    def errors():
        for r in rows("errors")[0]:
            if r["riwayah"] != "Hafs" or str(r["reviewer_id"]) == "not reviewed":
                continue
            words, e = q.get((int(r["surah"]), int(r["ayah"]))), r["errors"]
            e = json.loads(e) if isinstance(e, str) else e
            if words:
                yield "errors", sound(r["audio"]), dict(words=words, marked={bare(w): v for w, v in (e or {}).items() if v})
    for f in (bench, ikhlas, errors):
        try:
            n = len(out)
            out += [r for r in f() if .5 * D.SR < len(r[1]) < 28 * D.SR]
            D.log("test", f.__name__, len(out) - n, "clips", str(out[n][2])[:300] if len(out) > n else "")
        except Exception as e:  # noqa: BLE001 - one set must not stop the others
            D.log("TEST SET LEFT OUT", f.__name__, repr(e)[:300])
    return out


def marks(logp, data, vocab, blank):
    """The marks on real people of a model given as logp(audio) -> [frames, symbols]."""
    from aio_exp1 import letters
    from collections import Counter
    c, chars = Counter(), [""] + list(vocab[1:])
    ix = {s: i for i, s in enumerate(vocab)}
    for kind, x, k in data:
        lp = logp(x)
        if kind == "bench":
            want = [ix[s] for s in k["seq"] if s in ix]
            got = D.greedy(lp.argmax(-1).tolist(), blank)
            c["bench sounds"] += len(want)
            c["bench sounds wrong"] += D.edits(got, want)
            c["bench letters"] += len(letters(want))
            c["bench letters wrong"] += D.edits(letters(got), letters(want))
            continue
        j = judge(np.asarray(lp, np.float64), k["words"], chars)
        for w, s in zip(k["words"], j):
            if kind == "ikhlas":
                t = "right" if k["right"] else k["kind"] if bare(w) in k["place"] else None
                labels = [t] if t else []
            else:
                m = k["marked"].get(bare(w))
                labels = [str(y) for y in (m if isinstance(m, (list, tuple)) else [m])] if m else ["right"]
            for t in labels:
                c["%s: %s words" % (kind, t)] += 1
                c["%s: %s words flagged" % (kind, t)] += s == "wrong"
                c["%s: %s words confirmed" % (kind, t)] += s == "ok"
    return dict(c)


# ---------------------------------------------------------------------------------------------------------------- main
def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    ap.add_argument("--limit", type=int, default=9000)
    a = ap.parse_args()
    os.makedirs(a.work, exist_ok=True)
    tok, dev = os.environ.get("GITHUB_TOKEN", "").strip(), "cuda" if torch.cuda.is_available() else "cpu"
    vp = os.path.join(a.work, "vocab.json")
    D._get("https://github.com/%s/releases/download/distill-work-v8/teacher-vocab.json" % D.REPO, vp)
    voc = json.load(open(vp, encoding="utf-8"))
    folder, rev = W.fetch(a.work, re.search("@([0-9a-f]+)", voc["teacher"]).group(1))
    way = re.search(r"features: (\w+)", voc["teacher"]).group(1)
    mk = Maker(W.Teacher(folder, voc["vocab"], dev, way), voc["vocab"], voc["blank"])
    for f in (mk.ikhlas, mk.events, lambda: mk.greentech(a.limit)):
        t = time.time()
        try:
            f()
        except Exception as e:  # noqa: BLE001 - one set must not stop the others
            D.log("SET LEFT OUT:", repr(e)[:400])
        D.log(json.dumps(mk.count), "%.0f s" % (time.time() - t))
    data = tests()
    D.log("teacher on real people:", json.dumps(marks(lambda x: mk.hear(x).numpy(), data, voc["vocab"], voc["blank"]), ensure_ascii=False))
    paths, order = [], np.random.default_rng(1).permutation(len(mk.train))
    for n, i in enumerate(range(0, len(order), 250)):
        paths.append(os.path.join(a.work, "real-%05d.pt" % n))
        torch.save([mk.train[k] for k in order[i: i + 250]], paths[-1])
    s = os.path.join(a.work, "SOURCES.txt")
    open(s, "w", encoding="utf-8").write("".join("https://huggingface.co/datasets/%s revision %s, licence %s: %s\n" % r for r in mk.src)
                                         + "Audio resampled to 16 kHz mono and partly cut; readings by %s\n%s\n" % (voc["teacher"], json.dumps(mk.count)))
    if tok and len(mk.train) >= 1000:
        import aio_exp1 as A
        A.upload(paths + [s], TAG, tok)
    print(">>> خلص تجهيز التسجيلات الحقيقية: %d مقطع للتدريب و%d للاختبار. %s" % (
        len(mk.train), len(data), "اترفعت للريبو" if tok and len(mk.train) >= 1000 else "عددها قليل، ما اترفعتش"))


if __name__ == "__main__":
    main()
