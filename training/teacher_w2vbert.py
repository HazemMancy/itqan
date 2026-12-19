"""A possible stronger teacher for round 5: uabbas79/quran-phoneme-w2v-bert (MIT), a w2v-BERT 2.0 model (606M) whose card
reports 0.61% phoneme errors on correct recitation by professional reciters, against 2.11% for Quran Muaalem, and which
writes the same 43 phoneme symbols as Quran Muaalem. Its card says it was not checked on learners or phone recordings, so
it is used only if it beats Quran Muaalem on our own 144-clip test (tools/student/teacher_test.py), on clean, noisy and
phone-like audio.

Used on Kaggle only. Its own inference.py is copied with the model but never run: the input features are made here. Two
ways are tried on recitations whose Quran Muaalem readings we already have, and the one whose readings agree best is kept:
"processor" (the model's own feature extractor, as its card's AutoProcessor example loads it) and "card" (80 Kaldi
filterbanks of 25 ms every 10 ms, minus the clip's mean, each bin divided by its spread floored at the median bin's, two
frames stacked into one of 160, as the card describes). If neither agrees, nothing is labelled with it.

Its output has one frame per 40 ms, like Quran Muaalem's, and is stored the same way; distill.app_target stretches either
over the student's 20 ms frames.
"""
import argparse
import glob
import hashlib
import json
import os
import sys
import time

import numpy as np
import torch

REPO_ID = "uabbas79/quran-phoneme-w2v-bert"
SRC_TAG = "w2vbert-src-v1"          # our copy of the model's files (repository rule: every source kept in our repository)
PART = 1_500_000_000                # GitHub release files must be under 2 GiB


def fetch(cache, revision=None):
    """The model's files from Hugging Face (needs internet access to it, as on Kaggle). Returns (folder, revision)."""
    from huggingface_hub import HfApi, snapshot_download
    rev = revision or HfApi().model_info(REPO_ID).sha
    path = snapshot_download(REPO_ID, revision=rev, local_dir=os.path.join(cache, "w2vbert"))
    return path, rev


def card_features(audio):
    """[1, frames/2, 160] input features as the card describes them, for 16 kHz float audio in -1..1."""
    import torchaudio
    x = torch.as_tensor(np.asarray(audio, np.float32))[None] * 32768.0
    fb = torchaudio.compliance.kaldi.fbank(x, num_mel_bins=80, frame_length=25.0, frame_shift=10.0, dither=0.0,
                                           sample_frequency=16000.0, window_type="povey")
    fb = fb - fb.mean(0, keepdim=True)
    var = fb.var(0, unbiased=False)
    var = torch.maximum(var, var.median())
    fb = fb / torch.sqrt(var + 1e-7)
    if fb.shape[0] % 2:
        fb = fb[:-1]
    return fb.reshape(1, fb.shape[0] // 2, 160)


class Teacher:
    def __init__(self, folder, order, device="cpu", way="processor"):
        """[order] is the vocabulary (symbols by output index) the log-probabilities are wanted in: the student's."""
        from transformers import Wav2Vec2BertForCTC
        self.device, self.way, self.folder = device, way, folder
        self.model = Wav2Vec2BertForCTC.from_pretrained(folder).to(device).eval()
        if device == "cuda":
            self.model = self.model.half()
        self.proc = None
        if way == "processor":
            from transformers import AutoFeatureExtractor
            self.proc = AutoFeatureExtractor.from_pretrained(folder)
        raw = json.load(open(os.path.join(folder, "vocab.json"), encoding="utf-8"))
        if isinstance(raw, dict) and isinstance(raw.get("phonemes"), dict):
            raw = raw["phonemes"]
        mine = {tok: i for tok, i in raw.items() if isinstance(i, int)}
        n = self.model.config.vocab_size
        if len(mine) != n:
            print("w2v-bert: vocab.json has %d symbols, the model %d" % (len(mine), n))
        missing = [t for t in order if t not in mine]
        if missing:
            raise ValueError("w2v-bert has no symbols %s of the student's vocabulary" % missing[:8])
        self.index = torch.tensor([mine[t] for t in order])

    def features(self, audio):
        if self.proc is not None:
            x = self.proc(np.asarray(audio, np.float32), sampling_rate=16000, return_tensors="pt")
            return x["input_features"]
        return card_features(audio)

    @torch.no_grad()
    def logp(self, audio):
        """Log-probabilities [frames of 40 ms, len(order)] in the student's order, as float32 on the CPU."""
        f = self.features(audio).to(self.device)
        if self.device == "cuda":
            f = f.half()
        out = self.model(input_features=f).logits[0].float()
        return torch.log_softmax(torch.log_softmax(out, -1)[:, self.index], -1).cpu()


def greedy(ids, blank=0):
    out, prev = [], None
    for i in ids:
        if i != prev and i != blank:
            out.append(i)
        prev = i
    return out


def edits(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


def pick_way(folder, order, items, device):
    """Tries both feature ways on [items] (shard entries with Quran Muaalem's readings); returns (way, disagreement) of
    the better, or (None, ...) when neither reads like Quran Muaalem (more than 15% of symbols differ)."""
    best = (None, 1.0)
    for way in ("processor", "card"):
        try:
            t = Teacher(folder, order, device, way)
        except Exception as e:  # noqa: BLE001 - e.g. no preprocessor file: the other way is tried
            print("w2v-bert features '%s' not usable: %s" % (way, e))
            continue
        e = n = 0
        for it in items:
            audio = it["audio"].float().numpy() / 32767
            mine = greedy(t.logp(audio).argmax(-1).tolist())
            ref = greedy(it["logp"].float().argmax(-1).tolist())
            e += edits(mine, ref)
            n += max(1, len(ref))
        rate = e / max(1, n)
        print("w2v-bert features '%s': %.1f%% of symbols differ from Quran Muaalem on %d recitations" % (way, 100 * rate, len(items)))
        del t
        if device == "cuda":
            torch.cuda.empty_cache()
        if rate < best[1]:
            best = (way, rate)
    return (best[0], best[1]) if best[1] <= 0.15 else (None, best[1])


# ----------------------------------------------------------------------------------- our copy of the model's files
def keep_source(folder, rev, token):
    """Uploads the model's files to the prerelease w2vbert-src-v1 (files over 1.5 GB in parts, listed in PARTS.txt),
    with SHA256SUMS.txt and SOURCE.txt. Does nothing if SHA256SUMS.txt is already there."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import distill as D
    sync = D.Sync(SRC_TAG, token)
    try:
        sync.rel = sync._call("GET", "%s/releases/tags/%s" % (sync.api, SRC_TAG))
    except Exception:  # noqa: BLE001 - not made yet
        body = {"tag_name": SRC_TAG, "target_commitish": "main", "prerelease": True,
                "name": "w2v-BERT Quran phoneme model (our copy)",
                "body": "Our unchanged copy of %s at revision %s (MIT licence; see LICENSE and README.md), kept so the "
                        "training of Itqan's student can be repeated from our own repository. Large files are split "
                        "in parts (PARTS.txt); SHA256SUMS.txt holds the whole files' checksums. Not used by the app."
                        % (REPO_ID, rev)}
        sync.rel = sync._call("POST", sync.api + "/releases", json.dumps(body).encode())
    have = sync.assets()
    if "SHA256SUMS.txt" in have:
        print("our copy of w2v-bert is already in", SRC_TAG)
        return
    up = sync.rel["upload_url"].split("{")[0]
    files = sorted(p for p in glob.glob(os.path.join(folder, "**", "*"), recursive=True)
                   if os.path.isfile(p) and "/.cache/" not in p and not p.endswith(".lock"))
    sums, parts = [], []
    for p in files:
        name = os.path.relpath(p, folder).replace("/", "__")
        h = hashlib.sha256()
        with open(p, "rb") as f:
            for b in iter(lambda: f.read(1 << 24), b""):
                h.update(b)
        sums.append("%s  %s" % (h.hexdigest(), name))
        size = os.path.getsize(p)
        pieces = [(name, 0, size)] if size <= PART else [("%s.part%02d" % (name, k), k * PART, min(PART, size - k * PART))
                                                         for k in range((size + PART - 1) // PART)]
        if len(pieces) > 1:
            parts.append("%s %d %d" % (name, len(pieces), size))
        for pname, off, n in pieces:
            if pname in have:
                continue
            with open(p, "rb") as f:
                f.seek(off)
                sync._call("POST", "%s?name=%s" % (up, pname), f.read(n), "application/octet-stream")
            print("kept", pname, "in", SRC_TAG)
    meta = {"SHA256SUMS.txt": "\n".join(sums) + "\n", "PARTS.txt": "\n".join(parts) + "\n",
            "SOURCE.txt": "https://huggingface.co/%s at revision %s, downloaded %s, unchanged.\n"
                          % (REPO_ID, rev, time.strftime("%Y-%m-%d"))}
    for name in ("PARTS.txt", "SOURCE.txt", "SHA256SUMS.txt"):  # the checksums last: they mark the copy complete
        sync._call("POST", "%s?name=%s" % (up, name), meta[name].encode(), "application/octet-stream")
    print("our copy of w2v-bert is complete in", SRC_TAG)


# ------------------------------------------------------------------------------- the recitations labelled again
def relabel(work, src_tag, dst_tag, token, folder, rev, way, stop_at=None):
    """Gives every shard of [src_tag] the w2v-bert teacher's readings instead of Quran Muaalem's (same audio, same
    symbol order) and uploads it to [dst_tag], one shard at a time. Returns True when all are done."""
    sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
    import distill as D
    src, dst = D.Sync(src_tag, token), D.Sync(dst_tag, token)
    try:
        dst.rel = dst._call("GET", "%s/releases/tags/%s" % (dst.api, dst_tag))
    except Exception:  # noqa: BLE001 - not made yet
        body = {"tag_name": dst_tag, "target_commitish": "main", "prerelease": True,
                "name": "Itqan student training, round 5 (recitations with the w2v-BERT teacher's readings)",
                "body": "The recitations of %s (from the Hugging Face set tarteel-ai/everyayah), each with the readings "
                        "of %s at revision %s (MIT) in place of Quran Muaalem's. Working files of training/distill.py; "
                        "not used by the app." % (src_tag, REPO_ID, rev)}
        dst.rel = dst._call("POST", dst.api + "/releases", json.dumps(body).encode())
    have_src, have_dst = src.assets(), dst.assets()
    shards = sorted(n for n in have_src if n.startswith("shard-") and n.endswith(".pt"))
    os.makedirs(work, exist_ok=True)
    vpath = os.path.join(work, "teacher-vocab.json")
    D._get(have_src["teacher-vocab.json"]["browser_download_url"], vpath)
    voc = json.load(open(vpath, encoding="utf-8"))
    order = voc["vocab"]
    if "teacher-vocab.json" not in have_dst:
        mine = dict(voc, teacher="%s@%s (features: %s; from %s)" % (REPO_ID, rev, way, SRC_TAG))
        up = dst.rel["upload_url"].split("{")[0]
        dst._call("POST", "%s?name=teacher-vocab.json" % up, json.dumps(mine, ensure_ascii=False).encode(),
                  "application/octet-stream")
    todo = [n for n in shards if n not in have_dst]
    print("relabelling: %d of %d shards left" % (len(todo), len(shards)), flush=True)
    if not todo:
        return True
    device = "cuda" if torch.cuda.is_available() else "cpu"
    t = Teacher(folder, order, device, way)
    up = dst.rel["upload_url"].split("{")[0]
    for name in todo:
        if stop_at and time.time() > stop_at:
            print("time is up; %d shards left for the next run" % (len(todo) - todo.index(name)))
            return False
        path = os.path.join(work, name)
        D._get(have_src[name]["browser_download_url"], path)
        items = torch.load(path)
        t0 = time.time()
        for it in items:
            it["logp"] = t.logp(it["audio"].float().numpy() / 32767).half()
        out = path + ".w2v"
        torch.save(items, out)
        with open(out, "rb") as f:
            dst._call("POST", "%s?name=%s" % (up, name), f.read(), "application/octet-stream")
        os.remove(path)
        os.remove(out)
        print("relabelled", name, "in %.0f s" % (time.time() - t0), flush=True)
    return True


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("cmd", choices=["relabel"])
    ap.add_argument("--work", required=True)
    ap.add_argument("--src-tag", default="distill-work-v2")
    ap.add_argument("--dst-tag", default="distill-work-v5")
    ap.add_argument("--hours", type=float, default=None)
    a = ap.parse_args()
    token = os.environ["GITHUB_TOKEN"].strip()
    decision = json.load(open(os.path.join(a.work, "teacher-test.json"), encoding="utf-8"))
    folder, rev = fetch(a.work, decision["revision"])
    keep_source(folder, rev, token)
    stop = time.time() + a.hours * 3600 if a.hours else None
    done = relabel(os.path.join(a.work, "relabel"), a.src_tag, a.dst_tag, token, folder, rev, decision["features"], stop)
    sys.exit(0 if done else 3)


if __name__ == "__main__":
    main()
