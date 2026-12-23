"""Real recordings of ordinary people for itqan-aio (runs on Kaggle, where Hugging Face is open; about an hour of GPU).

For training, only sets whose licence allows it and whose readings can be checked:
  greentech  user_recited_verses_full     CC BY 4.0  real phone users, ayah known, no speaker ids, mistakes unmarked
  events     quran-recitation-events      CC BY 4.0  reciter R1 only; word-level mistakes; R2 is kept for the test
  ikhlas     Surah_Ikhlas-Labeled_Dataset CC BY 4.0  one surah, so at most IKHLAS_MAX clips; every fifth person for the test
For the test only:
  bench      obadx/qdat_bench             Apache-2.0 one clip of nearly every qdat reader, sounds written by experts. That
                                          is why obadx/qdat is not trained on: its readers are the same people.
Tried and left out: sobolev210/quran-recitation-errors (MIT). Its pieces often hold another ayah's words than the row says
(a quarter of its unmarked words read as something else), and only 54 Hafs words carry a mark.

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
            ikhlas="MuazAhmad7/Surah_Ikhlas-Labeled_Dataset", bench="obadx/qdat_bench")
IKHLAS_MAX, LONGEST, EVENTS_OFF = 300, 24.0, .15
BARE = re.compile("[^ء-ي]")


# ---------------------------------------------------------------------------------------------------------- the files
FILES = dict(greentech="data/*.parquet", bench="data/*.parquet", ikhlas="metadata.csv")
_CARD = {}


def card(name):
    """(revision, licence) after checking the licence on the set's card."""
    if name not in _CARD:
        from huggingface_hub import HfApi
        info = HfApi().dataset_info(SETS[name])
        lic = (info.card_data.get("license") if info.card_data else None) or ""
        lic = lic if isinstance(lic, list) else [lic]
        if any(x not in OPEN for x in lic):
            raise ValueError("%s: licence is %r, not one we may use" % (name, lic))
        _CARD[name] = (info.sha, lic[0])
    return _CARD[name]


def files(name, pattern):
    """The set's files of this pattern, at the revision whose card was read."""
    import glob
    from huggingface_hub import snapshot_download
    for k in range(4):
        try:
            d = snapshot_download(SETS[name], repo_type="dataset", revision=card(name)[0], allow_patterns=pattern, max_workers=8)
            return sorted(glob.glob(os.path.join(d, pattern), recursive=True)), d
        except Exception as e:  # noqa: BLE001 - e.g. too many requests: waits and goes on where it stopped
            if k == 3:
                raise
            D.log("waiting:", repr(e)[:200])
            time.sleep(60 * (k + 1))


def rows(name, pattern=None):
    """The rows of a set, one by one: parquet files, or a table beside sound files."""
    if name == "ikhlas":
        import csv
        paths, d = files(name, FILES[name])
        text = open(paths[0], encoding="utf-8-sig")
        table = list(csv.DictReader(text))
        files(name, "**/*.wav")
        for r in table:
            yield dict(r, audio=dict(path=os.path.join(d, r["file_name"])))
        return
    import pyarrow.parquet as pq
    for p in files(name, pattern or FILES[name])[0]:
        for batch in pq.ParquetFile(p).iter_batches(batch_size=16):
            yield from batch.to_pylist()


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


def bones(s):
    """The letters that both a plain transcript and a reading show: no alif, waw, yaa or hamza, no lam (it joins the sun
    letters), nothing doubled."""
    s = re.sub("[ںۨ]", "ن", s).replace("۾", "ن")
    return re.sub(r"(.)\1+", r"\1", re.sub("[ويئؤل]", "", bare(s)))


def judge(lp, words, chars):
    """For each word: "wrong" (a letter or haraka was heard differently), "ok" or "?", by the known text."""
    out, _ = K.score(lp.astype(np.float64), words, chars)
    by = {}
    for w, v, q, no in out:
        if v < 0:                                           # a letter: [the written one, another], missing
            bad, ok = max(q[1], no) >= .8, q[0] >= .6
        else:
            # a vowel left out counts too, except at a permitted stop (there [no] is negative)
            bad, ok = max(no, *(q[k] for k in range(3) if k != v)) >= .8, q[v] + max(0, -no) >= .6
        b, o = by.get(w, (False, True))
        by[w] = (b or bad, o and ok)
    return ["wrong" if by.get(w, (0, 1))[0] else "ok" if by.get(w, (0, 1))[1] else "?" for w in range(len(words))]


def ikhlas_marks(r):
    """What the teacher of the Ikhlas set marked: (words with a letter or haraka mistake, words with the qalqalah missing)."""
    place = [bare(w) for w in str(r["error_location"] or "").replace("،", ",").split(",")]
    why = [w for w in str(r["error_explanation"] or "").split(",")]
    said, echo = set(), set()
    for k, w in enumerate(why):
        w0 = place[k] if len(why) == len(place) else None
        for piece in w.split(" وخطأ"):
            for x in ([w0] if w0 else place):
                if x:
                    (echo if "قلقلة" in piece else said).add(x)
    return said, echo


def echoed(ids, vocab):
    """Whether the reading ends with a qalqalah."""
    return any(vocab[i] == "ڇ" for i in ids[-2:])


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
        rev, lic = card("greentech")
        self.src.append((SETS["greentech"], rev, lic, "clips whose reading matches the ayah"))
        for n, r in enumerate(rows("greentech")):
            if n >= limit:
                break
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
        cases, (rev, lic) = {}, card("events")
        for p in files("events", "data/t*.jsonl")[0]:
            cases.update({r["case_id"]: r for r in (json.loads(x) for x in open(p, encoding="utf-8"))})
        self.src.append((SETS["events"], rev, lic, "reciter R1, cut in the pauses"))
        for r in rows("events", "audio/*.parquet"):
            if r["reciter"] != "R1":
                continue
            c, x = cases.get(r["case_id"]), sound(r["audio"])
            said = bones(c["transcript"])
            for piece, plp in [p for y in range(0, len(x), 40 * D.SR) for p in
                               split_long(x[y: y + 40 * D.SR], self.hear(x[y: y + 40 * D.SR]), self.blank)]:
                heard = bones("".join(self.vocab[i] for i in D.greedy(plp.argmax(-1).tolist(), self.blank)))
                if len(heard) < 6 or inside(heard, said) > EVENTS_OFF * len(heard):
                    self.note("events", "reading and transcript differ")
                    continue
                self.note("events", "kept")
                self.train.append(entry(piece, plp, "events-R1", r["case_id"]))

    def ikhlas(self):
        rev, lic = card("ikhlas")
        self.src.append((SETS["ikhlas"], rev, lic, "at most %d clips; every fifth person kept for the test" % IKHLAS_MAX))
        table = list(rows("ikhlas"))
        for k in np.random.default_rng(5).permutation(len(table)):
            r = table[k]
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
            said, echo = ikhlas_marks(r)
            if wrong != said or echoed(D.greedy(lp.argmax(-1).tolist(), self.blank), self.vocab) == (bare(words[-1]) in echo):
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
        for r in rows("bench"):
            yield "bench", sound(r["audio"]), dict(seq=r["phonetic_transcript"], echo=int(r["qalqalah"]), madd=dict(separate=int(r["separate_madd"]), stop=int(r["madd_aared_len"])))

    def ikhlas():
        for r in rows("ikhlas"):
            who = person(r["audio"].get("path"))
            if who is not None and who % 5 == 0:
                said, echo = ikhlas_marks(r)
                yield "ikhlas", sound(r["audio"]), dict(words=q[112, int(r["verse_number"])], said=said, echo=echo)

    for f in (bench, ikhlas):
        try:
            n = len(out)
            out += [r for r in f() if .5 * D.SR < len(r[1]) < 28 * D.SR]
            D.log("test", f.__name__, len(out) - n, "clips", str(out[n][2])[:300] if len(out) > n else "")
        except Exception as e:  # noqa: BLE001 - one set must not stop the others
            D.log("TEST SET LEFT OUT", f.__name__, repr(e)[:300])
    return out


def paces(lp, vocab, blank):
    """How long the reader held the two long sounds of the qdat ayah (lanaa innaka, al-ghuyoob), measured by the times at
    which the letters around them are heard, in paces of that reader (a letter with a short vowel is one pace)."""
    from aio_exp2 import timed
    q = timed(torch.as_tensor(lp), blank)
    v = [vocab[i] for i, _, _ in q]
    short = [q[j + 1][1] - q[j - 1][1] for j in range(1, len(q) - 1) if v[j] in "\u064e\u064f\u0650" and "ء" <= v[j + 1] <= "ي"]
    out = {}
    for name, around in dict(separate=["ن", "\u064e", "ا", "ء"], stop=["ي", "\u064f", "ۥ", "ب"]).items():
        j = next((j for j in range(len(v) - 3) if v[j: j + 4] == around), None)
        if j is not None and short:
            out[name] = (q[j + 3][1] - q[j + 1][2]) / max(1.0, float(np.median(short)))
    return out


def marks(logp, data, vocab, blank):
    """The marks on real people of a model given as logp(audio) -> [frames, symbols]."""
    from aio_exp1 import letters
    from collections import Counter
    c, chars = Counter(), [""] + list(vocab[1:])
    held = dict(separate=([], []), stop=([], []))
    ix = {s: i for i, s in enumerate(vocab)}
    for kind, x, k in data:
        lp = logp(x)
        if kind == "bench":
            want = [ix[s] for s in k["seq"] if s in ix]
            got = D.greedy(lp.argmax(-1).tolist(), blank)
            c["bench sounds"] += len(want)
            c["bench sounds wrong"] += D.edits(got, want)
            for name, t in paces(lp, vocab, blank).items():
                if k["madd"][name] <= 2 or k["madd"][name] >= 4:
                    held[name][k["madd"][name] >= 4].append(t)
            c["bench letters"] += len(letters(want))
            c["bench letters wrong"] += D.edits(letters(got), letters(want))
            c["bench qalqalah %s" % ("said" if k["echo"] else "missing")] += 1
            c["bench qalqalah %s, seen" % ("said" if k["echo"] else "missing")] += echoed(got, vocab) == bool(k["echo"])
            continue
        j = judge(np.asarray(lp, np.float64), k["words"], chars)
        e = bare(k["words"][-1]) in k["echo"]
        c["ikhlas qalqalah %s" % ("missing" if e else "said")] += 1
        c["ikhlas qalqalah %s, seen" % ("missing" if e else "said")] += echoed(D.greedy(lp.argmax(-1).tolist(), blank), vocab) != e
        for w, s in zip(k["words"], j):
            t = "letter or haraka mistake" if bare(w) in k["said"] else "right"
            c["%s: %s words" % (kind, t)] += 1
            c["%s: %s words flagged" % (kind, t)] += s == "wrong"
            c["%s: %s words confirmed" % (kind, t)] += s == "ok"
    # A short and a long madd of two readers: how often the long one is measured longer (%).
    for name, (a, b) in held.items():
        if a and b:
            c["bench %s madd, long over short" % name] = round(100 * float(np.mean([(y > x) + .5 * (y == x) for x in a for y in b])), 1)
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
