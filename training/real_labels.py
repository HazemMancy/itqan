#!/usr/bin/env python3
"""Writes training/real_labels.json: which clips of the prerelease real-work-v1 run 2 may learn from, and with which target.

The teacher that read real people's clips (w2v-BERT v4.1) passes over their mistakes: of the Ikhlas set's missing qalqalahs
it wrote nearly all as said. A clip labelled that way would teach the student to pass over mistakes too. So:

1. Clips without marks (greentech, events) stay only when a second ear, run 1's model, which does see such mistakes, reads
   the same letters, harakat and final qalqalah and flags no word. The rest are left out: nothing settles them.
2. Ikhlas clips are decided by their teacher's own marks: a qalqalah marked missing is taken out of the target, a word marked
   wrong must be heard wrong, and nothing else may be flagged.
3. The same rule is measured on people kept for the test, whose mistakes are known ("hidden"): how many mistaken clips it
   would have passed as right. Training stops before it starts when that is over HIDDEN_MOST.

Input: the two ears' readings, one JSON file a shard (real-*.json) and JSON lines for the marked sets.
  python real_labels.py SHARDS_FOLDER vocab.json bench.jsonl ikhlas0.jsonl [ikhlas1.jsonl ...]"""
import glob
import hashlib
import json
import os
import sys

import aio_real as R
from aio_exp1 import letters

HIDDEN_MOST = .05
MISSING_MOST = 200                                         # Ikhlas clips with a missing qalqalah; as many right ones beside them


def alike(o, V):
    """Both ears heard the same letters, harakat and final qalqalah."""
    return letters(o["t"]) == letters(o["s"]) and R.echoed(o["t"], V) == R.echoed(o["s"], V)


def by_marks(o, V):
    """The target of a marked clip, or None when neither ear agrees with the marks."""
    miss = bool(o["echo"])
    for e in ("s", "t"):
        if sorted(set(o[e + "bad"])) != sorted(o["said"]):
            continue
        seq = list(o["t"] if e == "t" else o["s"])
        if miss and R.echoed(seq, V):
            seq = [s for i, s in enumerate(seq) if not (i >= len(seq) - 2 and V[s] == "ڇ")]
        if R.echoed(seq, V) != miss and len(seq) > 3:
            return seq
    return None


def main():
    folder, vocab, bench, ikh = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
    V = json.load(open(vocab, encoding="utf-8"))["vocab"]
    keep, sha, n, kept = {}, {}, {}, {}
    for p in sorted(glob.glob(os.path.join(folder, "real-*.pt"))):
        name = os.path.basename(p)
        ok = []
        for o in json.load(open(p[:-3] + ".json")):
            w = o["who"].split("-")[0]
            n[w] = n.get(w, 0) + 1
            if w != "ikhlas" and alike(o, V) and not o["bad"]:
                ok.append(o["i"])
                kept[w] = kept.get(w, 0) + 1
        keep[name], sha[name] = ok, hashlib.sha256(open(p, "rb").read()).hexdigest()
    rows = [json.loads(x) for p in ikh for x in open(p, encoding="utf-8")]
    names = [o["file"] for o in rows]
    rows = [o for o in rows if names.count(o["file"]) == 1]  # some files stand twice in the table: left out
    train, h = [], dict(mistaken=0, passed=0)
    for o in rows:
        if o["who"] % 5 == 0:
            if o["said"] or o["echo"]:
                h["mistaken"] += 1
                h["passed"] += alike(o, V) and not o["tbad"] and not o["sbad"] and (bool(o["said"]) or R.echoed(o["t"], V))
            continue
        seq = by_marks(o, V)
        if seq:
            train.append(dict(file=o["file"], who=o["who"], seq=seq, echo_missing=bool(o["echo"]), said=o["said"]))
    for o in (json.loads(x) for x in open(bench, encoding="utf-8")):
        if not o["echo"]:
            h["mistaken"] += 1
            h["passed"] += alike(o, V) and R.echoed(o["t"], V)
    order = sorted(train, key=lambda c: hashlib.md5(c["file"].encode()).hexdigest())
    miss = [c for c in order if c["echo_missing"]][:MISSING_MOST]
    marked = miss + [c for c in order if not c["echo_missing"]][: max(len(miss), 1)]
    info = dict(keep=keep, sha256=sha, ikhlas=marked, hidden=h, hidden_most=HIDDEN_MOST, counted=n, kept=kept)
    json.dump(info, open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "real_labels.json"), "w", encoding="utf-8"), ensure_ascii=False)
    print("heard", n, "kept", kept, "| marked:", len(marked), "missing qalqalah", len(miss), "with a wrong word", sum(bool(c["said"]) for c in marked), "| hidden", h)


if __name__ == "__main__":
    main()
