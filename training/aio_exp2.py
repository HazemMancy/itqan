"""itqan-aio, runs 2 and 3: more kinds of mistakes, and a live reading that learns from the model's own careful reading.

Goes on from run 1 (training/aio_exp1.py). What is new, each switchable so that small runs can test it alone:

1. Kinds. Run 1 changed short vowels only. Here a recitation can also have a letter swapped for a near one, a stretch left
   out or said twice, or a shadda dropped. Every piece is cut from the same
   reciter, and the target is what is heard. Training audio only, never Quran in the app. Each kind has its own mark.
2. Twin (off unless asked for: small runs showed no gain). Every step reads the same clip twice, live (small blocks) and
   careful (everything heard), and the live reading also learns from the careful one, allowing it to come a little later.
3. Averaged weights: the marks and the saved model use a running average of the weights; the best one is kept as well.
4. Real people. If the prerelease real-work-v1 is there (training/aio_real.py), a share of the clips are ordinary people's
   own recordings, each source capped, and the model is also marked on people it never heard.
5. Madd lengths are marked apart from letters and harakat, and by time: small runs showed that the model writes the usual
   number of counts whatever was held (22% of shortened and 2% of lengthened sounds written as held), while the times at
   which it hears the letters around the madd give the change right in 96% or more. So lengths are measured, not written.

    python aio_exp2.py --work /tmp/aio2 --hours 5          # on Kaggle, needs GITHUB_TOKEN to upload the report
    python aio_exp2.py --work /tmp/aio2 --smoke            # a few steps on a CPU
"""
import argparse
import copy
import json
import os
import random
import sys
import time

import numpy as np
import torch
import torch.nn.functional as F

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import aio_exp1 as A  # noqa: E402
import distill as D  # noqa: E402

VERSION = "itqan-aio run 3 (goes on from run 2's best, more exchanged letters and every pair of them, clips made faster, Hafs)"
KIND_WEIGHT = {"letter": 2.0}                              # run 2's one failing kind is asked for twice as often as the others
KINDS = ("vowel", "letter", "left out", "said twice", "shadda")
LENGTHS = ("shorter", "longer")                            # a held sound: marked by time, see by_time()
LIMITS = dict(full=0.3, letters=0.3, live=dict(clean=94.0, phone=88.0), kind=dict(clean=90.0, phone=80.0))
NEAR = {}
for _p in "صس ضد ضظ طت ظذ ذز ثس ثت قك حه عء غخ حخ دت سز سش كت فث".split():
    NEAR.setdefault(_p[0], set()).add(_p[1])
    NEAR.setdefault(_p[1], set()).add(_p[0])
REAL = dict(greentech=.7, events=.2, ikhlas=.1)             # few voices or one surah: a small share, so nothing is learned by heart
LONG, NASAL, SHORT = set("اۦۥ"), set("نمں۾"), set(A.SHORT)


# ------------------------------------------------------------------------------------------------------------ mistakes
class Cutter:
    """Makes mistakes in the clips of one shard with pieces of the same reciter."""

    def __init__(self, items, vocab, even=False):
        self.v, self.even = vocab, even                    # even: exchanged letters by pair (training); the marks keep run 2's draw
        self.items = [it for it in items if len(it["seq"]) >= 8]
        self.vowels = A.vowels(self.items, vocab)
        self.pairs = {}                                    # exchanged letters so far: (written, said) -> times
        self.near = {}                                     # letters each reciter says between two short vowels
        for it in self.items:
            for k in self._letters(it):
                q = it["seq"]
                self.near.setdefault((it["who"], q[k - 1][0], q[k + 1][0]), {}).setdefault(vocab[q[k][0]], []).append((it, k))

    def _letters(self, it):
        q, v = it["seq"], self.v
        return [k for k in range(1, len(q) - 1) if v[q[k][0]] in A.LETTERS and v[q[k - 1][0]] in A.SHORT
                and v[q[k + 1][0]] in A.SHORT and q[k + 1][1] - q[k - 1][1] <= 16]

    @staticmethod
    def _at(it, t):
        return int(t * len(it["x"]) / it["lp"].shape[0])

    def _mid(self, it, k):
        return self._at(it, it["seq"][k][1] + .5)

    def _onset(self, it, k):                               # between sound k-1 and sound k
        return self._at(it, (it["seq"][k - 1][1] + it["seq"][k][1] + 1) / 2)

    def _runs(self, it):
        q, out, k = it["seq"], [], 0
        while k < len(q):
            j = k
            while j + 1 < len(q) and q[j + 1][0] == q[k][0]:
                j += 1
            out.append((k, j + 1))
            k = j + 1
        return out

    def options(self, it, kind, rng):
        """One mistake of this kind: (first sound, sound after the last, new symbols, from sample, to sample, pieces)."""
        q, v = it["seq"], self.v
        ids = [i for i, _ in q]

        def one(c):
            return c[int(rng.integers(len(c)))] if c else None
        if kind in ("vowel", "letter"):
            table = self.vowels if kind == "vowel" else self.near
            c = []
            for k in (A.slots(it, v) if kind == "vowel" else self._letters(it)):
                t = table.get((it["who"], ids[k - 1], ids[k + 1]), {})
                o = [w for w in t if w != ids[k]] if kind == "vowel" else [w for w in t if w in NEAR.get(v[ids[k]], ())]
                if o:
                    c.append((k, t, o))
            if not c:
                return None
            if kind == "vowel" or not self.even:
                k, t, o = one(c)
                w = one(o)
            else:                                          # the pairs met less often first: hamza and ayn alone were a quarter
                c = [(k, t, w) for k, t, o in c for w in o]
                p = np.array([1.0 / (1 + self.pairs.get((v[ids[k]], w), 0)) for k, _, w in c])
                k, t, w = c[int(rng.choice(len(c), p=p / p.sum()))]
                self.pairs[v[ids[k]], w] = self.pairs.get((v[ids[k]], w), 0) + 1
            d, j = one(t[w])
            a, b, piece = self._mid(it, k - 1), self._mid(it, k + 1), d["x"][self._mid(d, j - 1): self._mid(d, j + 1)]
            piece = piece * (D._rms(it["x"][a:b]) / max(1e-4, D._rms(piece)))
            return k, k + 1, [d["seq"][j][0]], a, b, [piece]
        if kind in ("left out", "said twice"):             # whole syllables: from one letter's start to another's
            s = [k for k in range(2, len(q) - 2) if v[ids[k]] in A.LETTERS and v[ids[k - 1]] in SHORT | LONG
                 and ids[k] != ids[k + 1]]
            c = [(i, j) for i in s for j in s if 4 <= j - i <= 12]
            if not c:
                return None
            i, j = one(c)
            a, b = self._onset(it, i), self._onset(it, j)
            return (i, j, [], a, b, []) if kind == "left out" else (j, j, ids[i:j], b, b, [it["x"][a:b]])
        c = []
        for k, e in self._runs(it):
            n, s = e - k, v[ids[k]]
            if k < 2 or e > len(q) - 2:
                continue
            if kind == "shadda" and n == 2 and s in A.LETTERS - NASAL:
                c.append((k, e, 1))
            elif kind == "shorter" and s in LONG | NASAL and n >= 3:
                c.append((k, e, int(rng.integers(1, n - 1)) if n > 3 else 1))
            elif kind == "longer" and s in LONG and 2 <= n <= 4:
                c.append((k, e, int(rng.integers(2, 4))))
        if not c:
            return None
        k, e, r = one(c)
        if kind != "longer":                               # the sound is held for r counts less
            return k, e, ids[k: e - r], self._mid(it, k), self._mid(it, k + r), []
        a, b = self._mid(it, k), self._mid(it, k + 1)      # one count of the sound, said r times more
        return k, e, ids[k:e] + [ids[k]] * r, b, b, [it["x"][a:b]] * r

    def make(self, it, rng, kinds, most):
        """The clip with up to [most] mistakes: (audio, symbols, [(kind, place in the symbols, new, usual)]) or None."""
        got, want = [], int(rng.integers(1, most + 1))
        p = np.array([KIND_WEIGHT.get(k, 1.0) for k in kinds])
        for _ in range(want * 3):
            if len(got) >= want:
                break
            kind = kinds[int(rng.choice(len(kinds), p=p / p.sum()) if self.even else rng.integers(len(kinds)))]
            o = self.options(it, kind, rng)
            if o and all(o[0] > g[2] + 4 or o[1] < g[1] - 4 for g in got):
                got.append((kind,) + o)
        if not got:
            return None
        x, ids = it["x"], [i for i, _ in it["seq"]]
        out, seq, did, at, k0 = np.zeros(0, np.float32), [], [], 0, 0

        def join(a, b):                                    # 5 ms crossfade
            n = min(80, len(a), len(b))
            w = np.linspace(0, 1, n, dtype=np.float32)
            return np.concatenate([a[: len(a) - n], a[len(a) - n:] * (1 - w) + b[:n] * w, b[n:]])
        for kind, k, e, new, a, b, pieces in sorted(got, key=lambda g: g[1]):
            out, seq = join(out, x[at:a]), seq + ids[k0:k]
            for p in pieces:
                out = join(out, p)
            did.append((kind, len(seq), list(new), ids[k:e]))
            seq, at, k0 = seq + list(new), b, e
        out, seq = np.clip(join(out, x[at:]), -1, 1).astype(np.float32), seq + ids[k0:]
        return (out, seq, did) if len(out) <= D.MAX_AUDIO else None


def labels():
    """training/real_labels.json: which of real-work-v1's clips may be used, and with which target (see real_labels.py)."""
    p = os.path.join(os.path.dirname(os.path.abspath(__file__)), "real_labels.json")
    return json.load(open(p, encoding="utf-8")) if os.path.exists(p) else None


def real_items(path, blank):
    """The clips of one file of real people. Of a prepared shard, only the clips that both ears heard alike."""
    name = os.path.basename(path)
    if name.startswith("ikhlas"):                          # built by people_files() with people's own marks as the judge
        return torch.load(path, weights_only=False)
    keep = set(labels()["keep"].get(name, []))
    return [it for k, it in enumerate(A.items_of(path, blank, set())) if k in keep]


def stop(why):
    print(">>> وقفت قبل التدريب: %s. ابعت السجل." % why, flush=True)
    sys.exit(1)


def label_check(info, paths, vocab):
    """Stops the run when the targets of real people's clips hide known mistakes, or are not the clips that were checked."""
    import hashlib
    import aio_real as R
    for p in paths:
        if hashlib.sha256(open(p, "rb").read()).hexdigest() != info["sha256"][os.path.basename(p)]:
            stop("ملف تسجيلات مختلف عن اللي اتراجع (%s)" % os.path.basename(p))
    against = [c["file"] for c in info["ikhlas"] if R.echoed(c["seq"], vocab) == c["echo_missing"]]
    missing, h = sum(c["echo_missing"] for c in info["ikhlas"]), info["hidden"]
    n = sum(len(v) for v in info["keep"].values())
    D.log("real people's labels: %d clips both ears heard alike; %d with people's marks (%d a missing qalqalah), %d against the marks;"
          " on people kept for the test %d of %d mistaken clips would pass as right" % (n, len(info["ikhlas"]), missing, len(against), h["passed"], h["mistaken"]))
    if against or n < 1000 or missing < 50 or h["mistaken"] < 100 or h["passed"] > info["hidden_most"] * h["mistaken"]:
        stop("علامات تسجيلات الناس بتخفي غلط معروف أو ناقصة")


class Clips(A.Clips):
    """Run 1's clips, with [kinds] of mistakes in a share [changed] of them."""

    def __init__(self, *a, kinds=KINDS, real=(), real_share=0.0, **k):
        super().__init__(*a, **k)
        self.kinds, self.real, self.real_share = kinds, list(real), real_share if real else 0.0

    def _real(self, rng):
        """Real people's clips, by the source weights REAL whatever each source's size, as heard (no pieces moved)."""
        marked = [f for f in self.real if os.path.basename(f).startswith("ikhlas")]
        while True:
            for f in rng.permutation([f for f in self.real if f not in marked]):
                by = {}
                for it in real_items(f, self.blank) + (real_items(marked[0], self.blank) if marked else []):
                    by.setdefault(it["who"].split("-")[0], []).append(it)
                src = [k for k in REAL if k in by]
                w = np.array([REAL[k] for k in src]) / sum(REAL[k] for k in src)
                for _ in range(sum(len(v) for v in by.values())):
                    v = by[src[int(rng.choice(len(src), p=w))]]
                    yield v[int(rng.integers(len(v)))]

    def _sources(self, wid, nw, rng):
        files = self.files[wid::nw] or self.files
        while True:
            for f in rng.permutation(files):
                items = A.items_of(f, self.blank, self.skip)
                yield items, A.mates(items), Cutter(items, self.vocab, even=True)

    def __iter__(self):
        info = torch.utils.data.get_worker_info()
        wid, nw = (info.id, info.num_workers) if info else (0, 1)
        rng = np.random.default_rng(self.seed * 1000 + wid)
        voices, pool, real = [], [], self._real(rng) if self.real_share else None
        for items, who, cutter in self._sources(wid, nw, rng):
            for k in rng.permutation(len(items)):
                it, mine = items[k], real is not None and rng.random() < self.real_share
                if mine:
                    it = next(real)
                x, seq = it["x"], [i for i, _ in it["seq"]]
                new = cutter.make(it, rng, self.kinds, 4) if not mine and rng.random() < self.changed and len(seq) >= 8 else None
                if new:
                    x, seq = new[:2]
                elif not mine and rng.random() < self.mixed and len(who[it["who"]]) > 1:
                    m = A.mix(it, who[it["who"]][int(rng.integers(len(who[it["who"]])))], self.blank, rng)
                    if m:
                        x, seq = m
                elif it.get("lp") is not None and it.get("whole") is None and rng.random() < self.cut:              # the recitation stops here: only the sounds that were heard
                    t = int(rng.integers(it["lp"].shape[0] // 4, it["lp"].shape[0]))
                    s = [i for i, u in it["seq"] if u <= t - A.EDGE]
                    if len(s) >= 8:
                        x, seq = x[: int(t * len(x) / it["lp"].shape[0])], s
                y, _ = D.augment(x, it["lp"], rng, voices, self.phone)
                voices.append(x)
                del voices[:-24]
                mel = D.app_mel(self.fe, y)
                if seq and len(seq) < mel.shape[1] // 2:
                    pool.append((mel, seq))
                if len(pool) >= self.batch * 8:
                    pool.sort(key=lambda p: p[0].shape[1])
                    groups = [pool[i: i + self.batch] for i in range(0, len(pool), self.batch)]
                    for g in rng.permutation(len(groups)):
                        yield A.collate(groups[g])
                    pool = []


# ---------------------------------------------------------------------------------------------------------------- loss
def follow(live, full, lens, tlen, delays=(0, 4, 8)):
    """How far the live reading is from the careful one, which it may follow a little later (the best of [delays], in
    20 ms frames, for each clip): KL per sound."""
    full = full.detach()
    n, best = live.shape[1], []
    for d in delays:
        kl = (full[:, : n - d].exp() * (full[:, : n - d] - live[:, d:])).sum(-1)
        ok = torch.arange(n - d, device=live.device)[None, :] < (lens.to(live.device) - d)[:, None]
        best.append((kl * ok).sum(1))
    return (torch.stack(best).min(0).values / tlen.to(live.device).clamp(min=1)).mean()


def loss_of(model, batch, blank, rnd, device, twin, kd):
    mel, lens, tgt, tlen = batch
    mel = mel.to(device)

    def ctc(lp):
        return F.ctc_loss(lp.float().transpose(0, 1), tgt.to(device), lens.to(device), tlen.to(device), blank=blank, zero_infinity=True)
    if not twin:
        return ctc(model(mel, lens, block=rnd.choice(A.BLOCKS)))
    full, live = model(mel, lens), model(mel, lens, block=rnd.choice([b for b in A.BLOCKS if b != A.FULL]))
    loss = (ctc(full) + ctc(live)) / 2
    return loss + kd * follow(live.float(), full.float(), lens, tlen) if kd else loss


class Average:
    """The running average of the weights."""

    def __init__(self, model, decay):
        self.m, self.decay, self.n = copy.deepcopy(model).eval(), decay, 0

    @torch.no_grad()
    def add(self, model):
        self.n += 1
        d = min(self.decay, self.n / (self.n + 10.0))
        for a, b in zip(self.m.state_dict().values(), model.state_dict().values()):
            a.lerp_(b.to(a.dtype), 1 - d) if a.is_floating_point() else a.copy_(b)


# --------------------------------------------------------------------------------------------------------------- marks
@torch.no_grad()
def kinds_heard(model, fe, items, vocab, blank, device, each, block=A.FULL, noisy=(False, True)):
    """Each kind of mistake (%), once per clip: written as said ("heard"), or put back to the usual ("corrected")."""
    cutter, out = Cutter(items, vocab), {}
    for kind in KINDS:
        rng = np.random.default_rng(41)
        cases = []
        for it in cutter.items:
            c = cutter.make(it, rng, (kind,), 1) if len(cases) < each else None
            if c:
                cases.append(c)
        for name in ("clean", "phone")[noisy[0]: 1 + noisy[-1]]:
            heard = fixed = 0
            for x, seq, did in cases:
                _, k, new, old = did[0]
                y = D.phone_view(x, torch.zeros(len(x) // 640 + 1, 2), rng)[0] if name == "phone" else x
                got = D.greedy(model(D.app_mel(fe, y)[None].to(device), block=block)[0].argmax(-1).tolist(), blank)
                a, e = max(0, k - 2), k + len(new)
                said, usual = seq[a:e] + seq[e: e + 2], seq[a:k] + old + seq[e: e + 2]
                near = got[max(0, a - 8): e + max(0, len(old) - len(new)) + 10]
                has = lambda w: any(near[j: j + len(w)] == w for j in range(len(near) - len(w) + 1))
                h = has(said)
                heard, fixed = heard + h, fixed + (not h and has(usual))
            out["%s/%s heard" % (kind, name)] = round(100.0 * heard / max(1, len(cases)), 1)
            out["%s/%s corrected" % (kind, name)] = round(100.0 * fixed / max(1, len(cases)), 1)
        out["%s clips" % kind] = len(cases)
    return out


def timed(lp, blank):
    """The reading as runs: [symbol, first frame, last frame] (20 ms frames)."""
    out, prev = [], blank
    for t, i in enumerate(lp.argmax(-1).tolist()):
        if i != blank and i != prev:
            if out and out[-1][0] == i:
                out[-1][2] = t
            else:
                out.append([i, t, t])
        prev = i
    return out


def held(runs, k, sym):
    """Seconds from the sound before the [k]-th run to the sound after it, or None when it isn't found near there."""
    for d in (0, -1, 1, -2, 2, -3, 3):
        j = k + d
        if 0 < j < len(runs) - 1 and runs[j][0] == sym:
            return (runs[j + 1][1] - runs[j - 1][2]) * .02
    return None


@torch.no_grad()
def by_time(model, fe, items, vocab, blank, device, each):
    """Held sounds cut short or held longer: how often the measured time changes the right way by over 0.06 s (%), and
    within 0.06 s of the real change (%). The usual and the changed clip are compared, both clean and phone."""
    cutter, out = Cutter(items, vocab), {}
    for kind in LENGTHS:
        rng, cases = np.random.default_rng(41), []
        for it in cutter.items:
            c = cutter.make(it, rng, (kind,), 1) if len(cases) < each else None
            if c:
                cases.append((it["x"], c))
        for name in ("clean", "phone"):
            way = near = 0
            for x0, (x1, seq, did) in cases:
                _, k, new, _ = did[0]
                run, true, h = len(A.letters(seq[: k + 1])) - 1, (len(x1) - len(x0)) / D.SR, []
                for x in (x0, x1):
                    n = len(x)
                    if name == "phone":                    # the same voice change, band and codec for both
                        x = D.phone_view(x, torch.zeros(n // 640 + 1, 2), np.random.default_rng(len(x0)))[0]
                    s = held(timed(model(D.app_mel(fe, x)[None].to(device))[0], blank), run, new[0])
                    h.append(None if s is None else s * n / len(x))
                if None not in h:
                    way += (h[1] - h[0]) * np.sign(true) > .06
                    near += abs(h[1] - h[0] - true) <= .06
            out["%s/%s right way" % (kind, name)] = round(100.0 * way / max(1, len(cases)), 1)
            out["%s/%s within 0.06 s" % (kind, name)] = round(100.0 * near / max(1, len(cases)), 1)
    return out


def marks(model, fe, hold, vocab, blank, device, lim, each):
    model.eval()
    out = dict(A.check(model, fe, hold, blank, device, lim), **A.in_time(model, fe, hold, blank, device, lim))
    model.eval()
    items = A.items_of(hold, blank, set())
    out.update(kinds_heard(model, fe, items, vocab, blank, device, each))
    out.update(by_time(model, fe, items, vocab, blank, device, each))
    return out


def rows(b):
    d = "/+%.2fs" % A.PASS["delay"]
    return {(n, s): max(b["%s/%s%s%s" % (n, w, d, s)] for w in ("0.16s", "0.32s", "all")) for n in ("clean", "phone") for s in ("", " letters")}


def score(b):
    """One number to pick the best weights by: careful letters, live letters and the kinds, clean and phone."""
    r = rows(b)
    return (sum(r[n, " letters"] for n in ("clean", "phone")) / 2 + np.mean([b["%s/%s heard" % (k, n)] for k in KINDS for n in ("clean", "phone")])
            - 5 * (b["clean/full letters"] + b["phone/full letters"]))


def people_verdict(a, b):
    """Real people: the marks before run 1 (a) against the best weights (b)."""
    if not a or not b:
        return ["FAIL  real people: not marked"]
    share = lambda c, x, y: 100.0 * c.get(x, 0) / max(1, c.get(y, 0))
    q = []
    for t, x, y, up in (("letter and haraka mistakes caught", "ikhlas: letter or haraka mistake words flagged", "ikhlas: letter or haraka mistake words", True),
                        ("right words flagged", "ikhlas: right words flagged", "ikhlas: right words", False),
                        ("missing qalqalah seen", "bench qalqalah missing, seen", "bench qalqalah missing", True),
                        ("letters read differently from the experts", "bench letters wrong", "bench letters", False)):
        v, w = share(a, x, y), share(b, x, y)
        q.append("%s  real people: %s %.1f%% (before %.1f%%)" % ("PASS" if (w >= v if up else w <= v) else "FAIL", t, w, v))
    return q


def verdict(a, b):
    r, q = rows(b), []
    for s, t in (("", "with madd lengths"), (" letters", "letters and harakat")):
        for n in ("clean", "phone"):
            v = b["%s/full%s" % (n, s)] - a["%s/full%s" % (n, s)]
            if s:
                q.append(("%s: careful reading, %s, not worse than before by over %.1f" % (n, t, LIMITS["full"]), v, v <= LIMITS["full"]))
        for n in ("clean", "phone"):
            q.append(("%s: heard within %.2f s, %s, at least %.0f%%" % (n, A.PASS["delay"], t, LIMITS["live"][n]), r[n, s], r[n, s] >= LIMITS["live"][n]))
    for k in KINDS:
        for n in ("clean", "phone"):
            v = b["%s/%s heard" % (k, n)]
            q.append(("%s: '%s' heard as said, at least %.0f%% (before %.1f)" % (n, k, LIMITS["kind"][n], a["%s/%s heard" % (k, n)]), v, v >= LIMITS["kind"][n]))
    for k in LENGTHS:
        for n in ("clean", "phone"):
            v = b["%s/%s right way" % (k, n)]
            q.append(("%s: a held sound made %s, seen by time, at least %.0f%%" % (n, k, LIMITS["kind"][n]), v, v >= LIMITS["kind"][n]))
    return ["%s  %s: %.2f" % ("PASS" if ok else "FAIL", t, v) for t, v, ok in q]


# ---------------------------------------------------------------------------------------------------------------- main
def ikhlas_files(info, real):
    """Adds the Ikhlas clips whose target follows people's own marks."""
    import aio_real as R
    want = {c["file"]: c for c in info["ikhlas"]}
    items = []
    for r in R.rows("ikhlas"):
        c = want.get(r["file_name"])
        if c:
            x = R.sound(r["audio"])
            n = max(1, len(x) // 640)                      # no teacher frames: the clip is always used whole
            items.append(dict(x=x, lp=torch.zeros(n, 2), seq=[(i, 0) for i in c["seq"]], who="ikhlas-%d" % c["who"], whole=1))
    if len(items) != len(want):
        raise ValueError("%d of %d marked clips found" % (len(items), len(want)))
    p = os.path.join(os.path.dirname(real[0]), "ikhlas.pt")
    torch.save(items, p)
    D.log("marked clips of real people: %d" % len(items))
    return real + [p]


def people_files(get, smoke, vocab):
    """(files of real people's clips to train on, the test people's recordings)."""
    if smoke:
        return [], []
    import urllib.request
    import aio_real as R
    real = []
    try:
        with urllib.request.urlopen("https://api.github.com/repos/%s/releases/tags/%s" % (D.REPO, R.TAG), timeout=60) as r:
            files = json.load(r)["assets"]
        info = labels()
        real = [get(x["browser_download_url"], x["name"]) for x in files if info["keep"].get(x["name"])]
        label_check(info, real, vocab)
        real = ikhlas_files(info, real)
    except Exception as e:  # noqa: BLE001 - without them this run has no point
        stop("تسجيلات الناس ما اتحمّلتش (%r)" % e)
    D.log("real people's files: %d" % len(real))
    return real, R.tests()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    ap.add_argument("--hours", type=float, default=5)
    ap.add_argument("--shards", type=int, default=150)
    ap.add_argument("--batch", type=int, default=12)
    ap.add_argument("--lr", type=float, default=1.5e-5)
    ap.add_argument("--mixed", type=float, default=0.25)
    ap.add_argument("--changed", type=float, default=0.45)
    ap.add_argument("--phone", type=float, default=0.5)
    ap.add_argument("--twin", type=int, default=0)
    ap.add_argument("--kd", type=float, default=0.3)
    ap.add_argument("--real", type=float, default=0.15, help="share of real people's clips")
    ap.add_argument("--ema", type=float, default=0.999)
    ap.add_argument("--start", default="aio-run2/aio-run2-best.pt", help="release/file of the weights the training goes on from")
    ap.add_argument("--start-share", type=float, default=1.0, help="their share in the first weights; the rest is run 1's own start")
    ap.add_argument("--tag", default="aio-run3")
    ap.add_argument("--smoke", action="store_true")
    a = ap.parse_args()
    D.log(VERSION)
    if a.smoke:
        a.shards, a.batch = 1, 2
    start, w = time.time(), a.work
    os.makedirs(os.path.join(w, "shards"), exist_ok=True)
    device = "cuda" if torch.cuda.is_available() else "cpu"

    def get(url, name):
        p = os.path.join(w, name)
        if not os.path.exists(p):
            D._get(url, p)
        return p

    def weights(p):
        # run 2 saved its marks as numpy numbers, which the safe reader refuses unless they are named
        with torch.serialization.safe_globals([np.dtype, type(np.dtype("float64")), np.float64(0).__reduce__()[0]]):
            d = torch.load(p, map_location="cpu", weights_only=True)
        return {k: v.float() for k, v in d.get("model", d).items()}
    voc = json.load(open(get(A.BASE + "distill-work-v8/teacher-vocab.json", "vocab.json"), encoding="utf-8"))
    vocab, blank = voc["vocab"], voc["blank"]
    r5b, hisn = weights(get(A.BASE + "distill-work-v8/ckpt-best.pt", "init.pt")), weights(get(A.BASE + "hisn-src-v1/hisn-init.pt", "hisn-init.pt"))
    first = {k: (1 - A.INIT_5B) * hisn[k] + A.INIT_5B * v for k, v in r5b.items()}
    go_on = weights(get(A.BASE + a.start, "go-on.pt"))
    names = ["shard-%05d.pt" % i for i in ([0] if a.smoke else np.linspace(0, 198, a.shards).astype(int))]
    for k, n in enumerate(names + ["shard-00199.pt"]):     # 199 was never trained on: the held-out check
        get(A.BASE + "distill-work-v5/" + n, os.path.join("shards", n))
        if k % 10 == 0:
            D.log("recitations: %d of %d files" % (k + 1, len(names) + 1))
    real, data = people_files(get, a.smoke, vocab)

    def people(m):
        """The marks on real people the model never heard."""
        if not data:
            return {}
        m.eval()
        with torch.no_grad():
            import aio_real as R
            return R.marks(lambda x: m(D.app_mel(fe, x)[None].to(device))[0].float().cpu().numpy(), data, vocab, blank)
    files, hold = [os.path.join(w, "shards", n) for n in names], os.path.join(w, "shards", "shard-00199.pt")
    model, fe = A.net(len(vocab))
    lim, each = (2, 1) if a.smoke else (120, 100)
    model.load_state_dict(first)
    model.to(device)
    before = marks(model, fe, hold, vocab, blank, device, lim, each)
    D.log("before run 1:", json.dumps(before))
    seen = {"before run 1": people(model)}
    model.load_state_dict({k: (1 - a.start_share) * first[k] + a.start_share * go_on[k] for k in first})
    now = json.loads(json.dumps(marks(model, fe, hold, vocab, blank, device, lim, each), default=float))
    D.log("start of this run:", json.dumps(now))
    seen["start of this run"] = people(model)
    D.log("real people:", json.dumps(seen, ensure_ascii=False))
    begin, look = now, time.time() - start
    avg, best = Average(model, a.ema), (score(now), 0, now, {k: v.cpu().clone() for k, v in model.state_dict().items()})
    opt = torch.optim.AdamW(model.parameters(), lr=a.lr, weight_decay=0.01)
    scaler = torch.amp.GradScaler("cuda", enabled=device == "cuda")
    dl = torch.utils.data.DataLoader(Clips(files, fe, vocab, blank, a.batch, 7, a.mixed, a.changed, a.phone, real=real, real_share=a.real), batch_size=None,
                                     num_workers=4 if device == "cuda" else 0)
    # The schedule goes by the clock, so the rate always ends low whatever the speed of the machine.
    t0, end = time.time(), start + a.hours * 3600
    looks, step, rnd = [t0 + (end - t0) * f for f in (.2, .4, .6, .8)], 0, random.Random(3)
    model.train()
    wait, t1 = 0.0, time.time()
    for batch in dl:
        wait += time.time() - t1                           # time spent waiting for clips: the machine's slow side
        done = (time.time() - t0) / max(1.0, end - t0) if not a.smoke else step / 4
        for g in opt.param_groups:
            g["lr"] = a.lr * min(1.0, (step + 1) / 300) * max(0.05, 0.5 * (1 + np.cos(np.pi * min(1.0, done))))
        with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=device == "cuda"):
            loss = loss_of(model, batch, blank, rnd, device, a.twin, a.kd)
        opt.zero_grad(set_to_none=True)
        scaler.scale(loss).backward()
        scaler.unscale_(opt)
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        scaler.step(opt)
        scaler.update()
        avg.add(model)
        step += 1
        if step % 100 == 0 or a.smoke:
            D.log("step %d  loss %.3f  %.2f s/step  %.0f%% of the time, %.0f%% waiting for clips" % (
                step, loss.item(), (time.time() - t0) / step, 100 * done, 100 * wait / (time.time() - t0)))
        over = step >= 4 if a.smoke else time.time() >= end
        if over or (looks and time.time() >= looks[0]):
            looks = looks[1:]
            now = marks(avg.m, fe, hold, vocab, blank, device, lim, each)
            D.log("step %d (score %.2f):" % (step, score(now)), json.dumps(now))
            now = json.loads(json.dumps(now, default=float))   # plain numbers, so the saved file opens in the safe reader
            state = {k: v.cpu().clone() for k, v in avg.m.state_dict().items()}
            if score(now) > best[0]:
                best = (score(now), step, now, state)
            torch.save({"model": state, "step": step, "held_out": now}, os.path.join(w, a.tag + "-last.pt"))
            torch.save({"model": best[3], "step": best[1], "held_out": best[2]}, os.path.join(w, a.tag + "-best.pt"))
        if over:
            break
        t1 = time.time()
    model.load_state_dict(best[3])
    seen["best"] = people(model)
    lines = [VERSION + ", %d steps, best at step %d" % (step, best[1]), "before run 1 " + json.dumps(before), "start of this run " + json.dumps(begin),
             "best " + json.dumps(best[2]), "last " + json.dumps(now),
             "real people " + json.dumps(seen, ensure_ascii=False)] + verdict(before, best[2]) + people_verdict(seen["before run 1"], seen["best"])
    rep = os.path.join(w, a.tag + "-report.txt")
    open(rep, "w").write("\n".join(lines) + "\n")
    print("\n" + "\n".join(lines) + "\n", flush=True)
    model.cpu().eval()
    out = [rep, os.path.join(w, a.tag + "-best.pt"), os.path.join(w, a.tag + "-last.pt")]
    for b in (16, A.FULL):
        p = os.path.join(w, "%s-%s.onnx" % (a.tag, "live" if b else "full"))
        torch.onnx.export(A.Net(model, b), (torch.zeros(1, 80, 800),), p, input_names=["mel"], output_names=["logp"],
                          dynamic_axes={"mel": {2: "frames"}, "logp": {1: "steps"}}, opset_version=17, dynamo=False)
        out.append(p)
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if tok and not a.smoke:
        A.upload(out, a.tag, tok)
    good = sum(x.startswith("PASS") for x in lines[6:])
    print(">>> انتهت التجربة. عدّى %d شرط من %d. التقرير %s." % (good, len(lines) - 6, "اترفع للريبو" if tok and not a.smoke else "في السجل فوق"))


if __name__ == "__main__":
    main()
