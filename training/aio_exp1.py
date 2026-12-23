"""itqan-aio, experiment 1 (version 3, instant alerts and changed harakat): can one model hear a mistake
the moment it is made?

The app now needs three models: Tilawa follows live, HisnLabs and Itqan v3 judge the harakat afterwards. itqan-aio has to
do both jobs with one encoder, at once. This short run (one Kaggle session, at most --hours) tries the riskiest parts first:

1. Instant reading. A mistake must show as soon as its word can be judged, not after the ayah. The same Whisper-base
   encoder is trained to read in small blocks (a frame sees its own block and the 5 s before it) of 0.16 s and 0.32 s,
   and to read a recitation that stops anywhere, as a live look hears it. One set of weights gives the live reading and
   the look at everything heard so far.
2. Hearing instead of remembering. The Quran is a fixed text, so a model can learn to write what the ayah should say.
   Part of the training clips are "mixed recitations": two clips of one reciter cut in a pause and joined. They exist
   only as training audio, never as Quran in the app.
3. Changed harakat. A check with tools/aio found that learning from correct recitations alone makes a model deafer to
   mistakes: of 83 words with one haraka really changed, HisnLabs' model marked 98.8%, round 5b (the same model taught
   further on correct recitations) 89.2%, the big teacher 72.3%. So in part of the clips a short vowel is replaced by
   another one that the same reciter said between the same two letters, and the model must write what is heard. Training
   audio only, as above.

The main number is "heard in time": the share of sounds read right when the model has heard only 0.16, 0.32 or 0.48 s
past the sound itself. Hafs recitations only.

Starts from three parts HisnLabs' model and one part round 5b, averaged: the average kept HisnLabs' ear for changed
harakat and read ordinary recitation better. (Both write in real time; rounds 2 to 4 write in half the time, so they
can't read live.)
Teacher readings and audio: distill-work-v5 (w2v-bert, MIT). Nothing here goes to the app.

    python aio_exp1.py --work /tmp/aio --hours 5          # on Kaggle, needs GITHUB_TOKEN to upload the report
    python aio_exp1.py --work /tmp/aio --smoke            # a few steps on a CPU
"""
import argparse
import glob
import json
import os
import random
import sys
import time

import numpy as np
import torch
import torch.nn.functional as F

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import distill as D  # noqa: E402

BASE = "https://github.com/%s/releases/download/" % D.REPO
FULL = 0                       # block size 0: the whole clip
VERSION = "itqan-aio experiment 1, run 2 (version 4: gentler training, letters and madd lengths marked apart)"
BLOCKS = (8, 16, FULL)         # 0.16 s, 0.32 s, all that was heard (20 ms frames)
DELAYS = (0.16, 0.32, 0.48)    # how much audio past a sound the model has when it must have read it
LEFT = 250                     # a block sees 5 s back
EDGE = 3                       # teacher frames (40 ms each): a sound this close to the stop is not asked for
# In-time marks: four sounds in a row, all right. The whole-clip reading before training gives about 98 and 95 that way.
PASS = dict(delay=0.32, clean=94.0, phone=88.0, full_loss=0.3, mixed_gap=0.5, changed=(95.0, 88.0))
INIT_5B = 0.25                 # round 5b's share in the starting weights


def letters(seq):
    """The reading without how long each sound was held: a madd of 2 and one of 4 become the same."""
    return [i for k, i in enumerate(seq) if k == 0 or i != seq[k - 1]]


def block_mask(n, block, device):
    """[n, n], True where frame i may not look at frame j."""
    if not block:
        return torch.zeros(n, n, dtype=torch.bool, device=device)
    i = torch.arange(n, device=device)
    end = (i // block + 1) * block
    return (i[None, :] >= end[:, None]) | (i[None, :] < (i // block * block - LEFT)[:, None])


class Aio(D.Student):
    def forward(self, mel, lengths=None, block=FULL):
        e = self.enc
        x = F.gelu(e.conv1(mel))
        x = F.gelu(e.conv2(x)).transpose(1, 2)
        n = x.shape[1]
        x = x + e.embed_positions.weight[:n]
        hide = block_mask(n, block, x.device)[None, None]
        if lengths is not None:
            pad = torch.arange(n, device=x.device)[None, :] >= lengths.to(x.device)[:, None]
            hide = hide | pad[:, None, None, :]
        mask = torch.zeros(hide.shape, device=x.device, dtype=x.dtype).masked_fill(hide, -1e4)
        for layer in e.layers:
            out = layer(x, attention_mask=mask, layer_head_mask=None) if D._takes_head_mask(layer) else layer(x, attention_mask=mask)
            x = out[0] if isinstance(out, (tuple, list)) else out
        return torch.log_softmax(self.head(e.layer_norm(x)).float(), -1)


def net(vocab):
    """The empty Whisper-base encoder and its front end, built here: every weight comes from our own checkpoint."""
    from transformers import WhisperConfig, WhisperFeatureExtractor, WhisperModel
    c = WhisperConfig(d_model=512, encoder_layers=6, decoder_layers=1, encoder_attention_heads=8, decoder_attention_heads=8,
                      encoder_ffn_dim=2048, decoder_ffn_dim=64, num_mel_bins=80, max_source_positions=1500)
    c._attn_implementation = "eager"
    return Aio(WhisperModel(c).encoder, vocab), WhisperFeatureExtractor(feature_size=80)


# ---------------------------------------------------------------------------------------------------------------- data
def reading(lp, blank):
    """The teacher's reading with the time of each symbol: [(symbol, frame)]."""
    ids, out, prev = lp.argmax(-1).tolist(), [], blank
    for t, i in enumerate(ids):
        if i != blank and i != prev:
            out.append((i, t))
        prev = i
    return out


def pause(audio, lp, blank, rng):
    """(sample, teacher frame) of a real pause in the middle of the clip, where the teacher hears nothing, or None."""
    n = lp.shape[0]
    hop = len(audio) / n
    lev = np.array([np.sqrt(np.mean(audio[int(t * hop): int((t + 1) * hop)] ** 2) + 1e-12) for t in range(n)])
    quiet = (lev < 0.12 * np.percentile(lev, 80)) & (lp.argmax(-1).numpy() == blank)
    ok = [t for t in range(int(n * .2), int(n * .8)) if quiet[max(0, t - 1): t + 2].all()]
    if not ok:
        return None
    t = ok[int(rng.integers(len(ok)))]
    return int((t + 0.5) * hop), t


def mix(a, b, blank, rng):
    """The start of clip a up to a pause, then the end of clip b from a pause (same reciter): (audio, symbols) or None."""
    pa, pb = pause(a["x"], a["lp"], blank, rng), pause(b["x"], b["lp"], blank, rng)
    if pa is None or pb is None:
        return None
    x, y = a["x"][: pa[0]].copy(), b["x"][pb[0]:].copy()
    y *= D._rms(x) / D._rms(y)
    f = min(160, len(x), len(y))
    x[-f:] *= np.linspace(1, 0, f)
    y[:f] *= np.linspace(0, 1, f)
    seq = [i for i, t in a["seq"] if t < pa[1]] + [i for i, t in b["seq"] if t > pb[1]]
    x = np.concatenate([x, y]).astype(np.float32)
    return (x, seq) if len(seq) >= 8 and len(x) <= D.MAX_AUDIO else None


LETTERS = set("ءبتثجحخدذرزسشصضطظعغفقكلمنه")     # no waw or yaa: their glides carry the vowel
SHORT = "\u064e\u064f\u0650"


def slots(it, vocab):
    """Places of the clip where a short vowel stands between two letters, close together."""
    q = it["seq"]
    return [k for k in range(1, len(q) - 1) if vocab[q[k][0]] in SHORT and vocab[q[k - 1][0]] in LETTERS
            and vocab[q[k + 1][0]] in LETTERS and q[k + 1][1] - q[k - 1][1] <= 14]


def vowels(items, vocab):
    """Short vowels each reciter says between two letters: {(reciter, letter, letter): {vowel: [(clip, place)]}}."""
    out = {}
    for it in items:
        q = it["seq"]
        for k in slots(it, vocab):
            out.setdefault((it["who"], q[k - 1][0], q[k + 1][0]), {}).setdefault(q[k][0], []).append((it, k))
    return out


def change(it, table, vocab, rng, most):
    """The clip with up to [most] short vowels really changed: (audio, symbols, [(place, new, old)]) or None. The piece from
    the middle of the letter before to the middle of the letter after comes from another place of the same reciter."""
    q = it["seq"]

    def choices(k):
        return {v: c for v, c in table.get((it["who"], q[k - 1][0], q[k + 1][0]), {}).items() if v != q[k][0]}
    can = [k for k in slots(it, vocab) if choices(k)]
    if not can:
        return None
    ks = []
    for k in rng.permutation(can):
        if len(ks) < int(rng.integers(1, most + 1)) and all(abs(k - j) > 4 for j in ks):
            ks.append(int(k))
    seq, did, out, at = [i for i, _ in q], [], np.zeros(0, np.float32), 0

    def cut(c, k):
        hop = len(c["x"]) / c["lp"].shape[0]
        return int((c["seq"][k - 1][1] + .5) * hop), int((c["seq"][k + 1][1] + .5) * hop)

    def join(a, b):                                            # 5 ms crossfade
        n = min(80, len(a), len(b))
        w = np.linspace(0, 1, n, dtype=np.float32)
        return np.concatenate([a[: len(a) - n], a[len(a) - n:] * (1 - w) + b[:n] * w, b[n:]])
    for k in sorted(ks):
        ch = choices(k)
        new = list(ch)[int(rng.integers(len(ch)))]
        d, j = ch[new][int(rng.integers(len(ch[new])))]
        (a, b), (c, e) = cut(it, k), cut(d, j)
        piece = d["x"][c:e] * (D._rms(it["x"][a:b]) / max(1e-4, D._rms(d["x"][c:e])))
        out = join(join(out, it["x"][at:a]), piece)
        at = b
        did.append((k, new, seq[k]))
        seq[k] = new
    out = np.clip(join(out, it["x"][at:]), -1, 1).astype(np.float32)
    return (out, seq, did) if len(out) <= D.MAX_AUDIO else None


def items_of(path, blank, skip):
    out = []
    for it in torch.load(path, weights_only=True):
        if D.skeleton(it.get("text") or "") in skip:
            continue
        lp = it["logp"].float()
        out.append(dict(x=it["audio"].float().numpy() / 32767, lp=lp, seq=reading(lp, blank), who=it["reciter"]))
    return out


def mates(items):
    who = {}
    for it in items:
        who.setdefault(it["who"], []).append(it)
    return who


class Clips(torch.utils.data.IterableDataset):
    def __init__(self, files, fe, vocab, blank, batch, seed, mixed, changed, phone):
        self.vocab, self.changed = vocab, changed
        self.files, self.fe, self.blank, self.batch, self.seed = files, fe, blank, batch, seed
        self.mixed, self.phone, self.cut, self.skip = mixed, phone, 0.6, D.test_skeletons()

    def __iter__(self):
        info = torch.utils.data.get_worker_info()
        wid, nw = (info.id, info.num_workers) if info else (0, 1)
        rng = np.random.default_rng(self.seed * 1000 + wid)
        files, voices, pool = self.files[wid::nw] or self.files, [], []
        while True:
            for f in rng.permutation(files):
                items = items_of(f, self.blank, self.skip)
                who, table = mates(items), vowels(items, self.vocab)
                for k in rng.permutation(len(items)):
                    it = items[k]
                    x, seq = it["x"], [i for i, _ in it["seq"]]
                    new = change(it, table, self.vocab, rng, 4) if rng.random() < self.changed else None
                    if new:
                        x, seq = new[:2]
                    elif rng.random() < self.mixed and len(who[it["who"]]) > 1:
                        m = mix(it, who[it["who"]][int(rng.integers(len(who[it["who"]])))], self.blank, rng)
                        if m:
                            x, seq = m
                    elif rng.random() < self.cut:      # the recitation stops here: only the sounds that were heard
                        t = int(rng.integers(it["lp"].shape[0] // 4, it["lp"].shape[0]))
                        k = [i for i, u in it["seq"] if u <= t - EDGE]
                        if len(k) >= 8:
                            x, seq = x[: int(t * len(x) / it["lp"].shape[0])], k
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
                            yield collate(groups[g])
                        pool = []


def collate(g):
    T = max(m.shape[1] for m, _ in g)
    mel = torch.stack([F.pad(m, (0, T - m.shape[1]), value=float(m.min())) for m, _ in g])
    return mel, torch.tensor([m.shape[1] // 2 for m, _ in g]), torch.tensor([i for _, s in g for i in s]), \
        torch.tensor([len(s) for _, s in g])


# --------------------------------------------------------------------------------------------------------------- check
@torch.no_grad()
def check(model, fe, file, blank, device, limit):
    """Symbols read differently from what is in the audio (%), per kind of clip and block size."""
    model.eval()
    items = items_of(file, blank, set())
    who, rng, sets = mates(items), np.random.default_rng(11), {"clean": [], "phone": [], "mixed": []}
    for it in items[:limit]:
        seq = [i for i, _ in it["seq"]]
        sets["clean"].append((it["x"], seq))
        sets["phone"].append((D.phone_view(it["x"], it["lp"], rng)[0], seq))
    for it in items:
        if len(sets["mixed"]) >= limit:
            break
        for other in who[it["who"]]:
            m = mix(it, other, blank, rng) if other is not it else None
            if m:
                sets["mixed"].append(m)
                break
    out = {}
    for name, clips in sets.items():
        for b in BLOCKS:
            e = n = e2 = n2 = 0
            for x, seq in clips:
                got = D.greedy(model(D.app_mel(fe, x)[None].to(device), block=b)[0].argmax(-1).tolist(), blank)
                e, n = e + D.edits(got, seq), n + len(seq)
                e2, n2 = e2 + D.edits(letters(got), letters(seq)), n2 + len(letters(seq))
            out["%s/%s" % (name, "full" if b == FULL else "%.2fs" % (b * .02))] = round(100.0 * e / max(1, n), 2)
            out["%s/%s letters" % (name, "full" if b == FULL else "%.2fs" % (b * .02))] = round(100.0 * e2 / max(1, n2), 2)
    out["mixed clips"] = len(sets["mixed"])
    model.train()
    return out


@torch.no_grad()
def in_time(model, fe, file, blank, device, limit, looks=3):
    """Heard in time (%): the sound at a random place and the three before it, read when the audio stops DELAY after it."""
    model.eval()
    out, rng = {}, np.random.default_rng(23)
    items = [it for it in items_of(file, blank, set()) if len(it["seq"]) > 16][:limit]
    for name in ("clean", "phone"):
        cases = []
        for it in items:
            x, lp = (it["x"], it["lp"]) if name == "clean" else D.phone_view(it["x"], it["lp"], rng)
            seq = reading(lp, blank)
            for k in rng.integers(6, len(seq) - 2, looks):
                cases.append((x, seq, int(k), len(x) / lp.shape[0]))
        for b in BLOCKS:
            for d in DELAYS:
                ok = ok2 = 0
                for x, seq, k, hop in cases:
                    y = x[: int((seq[k][1] + 1) * hop + d * D.SR)]
                    got = D.greedy(model(D.app_mel(fe, y)[None].to(device), block=b)[0].argmax(-1).tolist(), blank)
                    want = [i for i, _ in seq[k - 3: k + 1]]
                    ok += any(got[j: j + 4] == want for j in range(max(0, k - 9), len(got) - 3))
                    # The same without madd lengths: a madd that is still being held has no final length yet.
                    w2, g2 = letters([i for i, _ in seq[: k + 1]]), letters(got)
                    ok2 += any(g2[j: j + 4] == w2[-4:] for j in range(max(0, len(w2) - 10), len(g2) - 3))
                out["%s/%s/+%.2fs" % (name, "all" if b == FULL else "%.2fs" % (b * .02), d)] = round(100.0 * ok / max(1, len(cases)), 1)
                out["%s/%s/+%.2fs letters" % (name, "all" if b == FULL else "%.2fs" % (b * .02), d)] = round(100.0 * ok2 / max(1, len(cases)), 1)
    model.train()
    return out


@torch.no_grad()
def changed(model, fe, file, vocab, blank, device, limit):
    """Clips with one haraka really changed (%): the model wrote the new one ("heard"), or the usual one ("corrected")."""
    model.eval()
    items, rng, out = items_of(file, blank, set()), np.random.default_rng(31), {}
    table = vowels(items, vocab)
    cases = [c for c in (change(it, table, vocab, rng, 1) for it in items) if c][:limit]
    for name in ("clean", "phone"):
        heard = fixed = 0
        for x, seq, did in cases:
            k, new, old = did[0]
            y = D.phone_view(x, torch.zeros(len(x) // 640 + 1, 2), rng)[0] if name == "phone" else x
            got = D.greedy(model(D.app_mel(fe, y)[None].to(device))[0].argmax(-1).tolist(), blank)
            a = max(0, k - 2)
            near = [got[j: j + 5] for j in range(max(0, a - 6), a + 7)]
            usual = seq[a:k] + [old] + seq[k + 1: k + 3]
            h = seq[a: k + 3] in [g[: len(usual)] for g in near]
            heard, fixed = heard + h, fixed + (not h and usual in [g[: len(usual)] for g in near])
        out["changed/%s heard" % name] = round(100.0 * heard / max(1, len(cases)), 1)
        out["changed/%s corrected" % name] = round(100.0 * fixed / max(1, len(cases)), 1)
    out["changed clips"] = len(cases)
    model.train()
    return out


def verdict(a, b):
    """The questions of this experiment, answered by the numbers before (a) and after (b)."""
    mixed = b["mixed/full"] - b["clean/full"]
    d = "/+%.2fs" % PASS["delay"]
    live = {n: max(b["%s/%s%s" % (n, w, d)] for w in ("0.16s", "0.32s", "all")) for n in ("clean", "phone")}
    q = [("clean: sounds heard within %.2f s, at least %.0f%%" % (PASS["delay"], PASS["clean"]), live["clean"], live["clean"] >= PASS["clean"]),
         ("phone: sounds heard within %.2f s, at least %.0f%%" % (PASS["delay"], PASS["phone"]), live["phone"], live["phone"] >= PASS["phone"]),
         ("careful reading not worse than before by over %.1f" % PASS["full_loss"],
          max(b["clean/full"] - a["clean/full"], b["phone/full"] - a["phone/full"]),
          b["clean/full"] - a["clean/full"] <= PASS["full_loss"] and b["phone/full"] - a["phone/full"] <= PASS["full_loss"]),
         ("letters and harakat alone (no madd lengths) not worse than before by over %.1f" % PASS["full_loss"],
          max(b["%s/full letters" % n] - a["%s/full letters" % n] for n in ("clean", "phone")),
          all(b["%s/full letters" % n] - a["%s/full letters" % n] <= PASS["full_loss"] for n in ("clean", "phone"))),
         ("mixed recitations read as well as ordinary ones, within %.1f" % PASS["mixed_gap"], mixed,
          mixed <= PASS["mixed_gap"])]
    for n in ("clean", "phone"):
        v = max(b["%s/%s%s letters" % (n, w, d)] for w in ("0.16s", "0.32s", "all"))
        q.append(("%s: the same without madd lengths, at least %.0f%%" % (n, PASS[n]), v, v >= PASS[n]))
    for n, least in zip(("clean", "phone"), PASS["changed"]):
        v = b["changed/%s heard" % n]
        q.append(("%s: changed harakat heard as said, at least %.0f%%" % (n, least), v, v >= least))
    return ["%s  %s: %.2f" % ("PASS" if ok else "FAIL", t, v) for t, v, ok in q]


class Net(torch.nn.Module):
    """For the ONNX export: one block size fixed in the graph."""

    def __init__(self, m, block):
        super().__init__()
        self.m, self.block = m, block

    def forward(self, mel):
        return self.m(mel, block=self.block)


def upload(paths, tag, token):
    import urllib.error
    s = D.Sync(tag, token)
    try:
        s.rel = s._call("GET", "%s/releases/tags/%s" % (s.api, tag))
    except urllib.error.HTTPError as e:
        if e.code != 404:
            raise
        s.rel = s._call("POST", s.api + "/releases", json.dumps({
            "tag_name": tag, "target_commitish": "main", "prerelease": True, "name": "itqan-aio " + tag,
            "body": "Report and test model of training/aio_exp1.py. Not an app release."}).encode())
    have = {x["name"]: x for x in s.rel.get("assets", [])}
    up = s.rel["upload_url"].split("{")[0]
    for p in paths:
        name = os.path.basename(p)
        if name in have:
            s._call("DELETE", "%s/releases/assets/%d" % (s.api, have[name]["id"]))
        s._call("POST", "%s?name=%s" % (up, name), open(p, "rb").read(), "application/octet-stream")
        D.log("uploaded", name)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--work", required=True)
    ap.add_argument("--hours", type=float, default=5)
    ap.add_argument("--shards", type=int, default=60)
    ap.add_argument("--batch", type=int, default=12)
    ap.add_argument("--lr", type=float, default=3e-5)
    ap.add_argument("--mixed", type=float, default=0.3)
    ap.add_argument("--changed", type=float, default=0.35)
    ap.add_argument("--phone", type=float, default=0.5)
    ap.add_argument("--steps", type=int, default=12000)
    ap.add_argument("--eval-every", type=int, default=2000)
    ap.add_argument("--tag", default="aio-exp1")
    ap.add_argument("--start", default="", help="a release tag whose aio-exp1.pt the training goes on from")
    ap.add_argument("--smoke", action="store_true")
    a = ap.parse_args()
    D.log(VERSION)
    if a.smoke:
        a.shards, a.batch, a.steps, a.eval_every = 1, 2, 4, 4
    start, w = time.time(), a.work
    os.makedirs(os.path.join(w, "shards"), exist_ok=True)
    device = "cuda" if torch.cuda.is_available() else "cpu"

    def get(url, path):
        if not os.path.exists(path):
            D._get(url, path)
        return path

    voc = json.load(open(get(BASE + "distill-work-v8/teacher-vocab.json", os.path.join(w, "vocab.json")), encoding="utf-8"))
    blank = voc["blank"]
    r5b = get(BASE + "distill-work-v8/ckpt-best.pt", os.path.join(w, "init.pt"))
    hisn = get(BASE + "hisn-src-v1/hisn-init.pt", os.path.join(w, "hisn-init.pt"))
    names = ["shard-%05d.pt" % i for i in ([0] if a.smoke else np.linspace(0, 198, a.shards).astype(int))]
    for k, n in enumerate(names + ["shard-00199.pt"]):  # 199 was never trained on: the held-out check
        get(BASE + "distill-work-v5/" + n, os.path.join(w, "shards", n))
        if k % 10 == 0:
            D.log("recitations: %d of %d files" % (k + 1, len(names) + 1))
    files, hold = [os.path.join(w, "shards", n) for n in names], os.path.join(w, "shards", "shard-00199.pt")

    model, fe = net(len(voc["vocab"]))
    r5b, hisn = (torch.load(p, map_location="cpu", weights_only=True) for p in (r5b, hisn))
    r5b, hisn = r5b["model"], hisn.get("model", hisn)
    model.load_state_dict({k: (1 - INIT_5B) * hisn[k].float() + INIT_5B * v.float() for k, v in r5b.items()})
    model.to(device)
    if a.start:     # the marks "before" stay those of the first run's start, so the two runs compare
        go_on = torch.load(get(BASE + a.start + "/aio-exp1.pt", os.path.join(w, "go-on.pt")), map_location="cpu", weights_only=True)["model"]
    lim = 6 if a.smoke else 120
    look = lambda: dict(check(model, fe, hold, blank, device, lim), **in_time(model, fe, hold, blank, device, lim),
                        **changed(model, fe, hold, voc["vocab"], blank, device, lim))
    before = look()
    D.log("before:", json.dumps(before))
    if a.start:
        model.load_state_dict(go_on)
    opt = torch.optim.AdamW(model.parameters(), lr=a.lr, weight_decay=0.01)
    scaler = torch.amp.GradScaler("cuda", enabled=device == "cuda")
    dl = torch.utils.data.DataLoader(Clips(files, fe, voc["vocab"], blank, a.batch, 5, a.mixed, a.changed, a.phone), batch_size=None,
                                     num_workers=3 if device == "cuda" else 0)
    rnd, step, now, t0 = random.Random(3), 0, before, time.time()
    model.train()
    for mel, lens, tgt, tlen in dl:
        b = rnd.choice(BLOCKS)
        for g in opt.param_groups:
            g["lr"] = a.lr * D.schedule(step, a.steps, min(500, a.steps // 4 + 1))
        with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=device == "cuda"):
            lp = model(mel.to(device), lens, block=b)
        loss = F.ctc_loss(lp.float().transpose(0, 1), tgt.to(device), lens.to(device), tlen.to(device), blank=blank, zero_infinity=True)
        opt.zero_grad(set_to_none=True)
        scaler.scale(loss).backward()
        scaler.unscale_(opt)
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        scaler.step(opt)
        scaler.update()
        step += 1
        if step % 100 == 0 or a.smoke:
            D.log("step %d  loss %.3f  block %s  %.2f s/step" % (step, loss.item(), b or "full", (time.time() - t0) / step))
        late = time.time() - start > a.hours * 3600
        if step % a.eval_every == 0 or step >= a.steps or late:
            now = look()
            D.log("step %d:" % step, json.dumps(now))
            torch.save({"model": model.state_dict(), "step": step, "held_out": now}, os.path.join(w, "aio-exp1.pt"))
        if step >= a.steps or late:
            break
    lines = [VERSION + ", %d steps" % step, "before " + json.dumps(before), "after  " + json.dumps(now)] + verdict(before, now)
    rep = os.path.join(w, "aio-exp1-report.txt")
    open(rep, "w").write("\n".join(lines) + "\n")
    print("\n" + "\n".join(lines) + "\n", flush=True)
    model.cpu().eval()
    out = [rep, os.path.join(w, "aio-exp1.pt")]
    for b in (16, FULL):
        p = os.path.join(w, "aio-exp1-%s.onnx" % ("live" if b else "full"))
        torch.onnx.export(Net(model, b), (torch.zeros(1, 80, 800),), p, input_names=["mel"], output_names=["logp"],
                          dynamic_axes={"mel": {2: "frames"}, "logp": {1: "steps"}}, opset_version=17, dynamo=False)
        out.append(p)
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if tok and not a.smoke:
        upload(out, a.tag, tok)
    good = all(x.startswith("PASS") for x in lines[3:])
    print(">>> انتهت التجربة. النتيجة: %s. التقرير %s." % (
        "نجحت في كل الشروط" if good else "فيه شرط أو أكتر ما اتحققش", "اترفع للريبو" if tok and not a.smoke else "في السجل فوق"))


if __name__ == "__main__":
    main()
