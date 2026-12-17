"""Distil Quran Muaalem (the teacher, ~600M weights) into a phone-sized student for Itqan: round 2.

Teacher: the phoneme level of obadx/muaalem-model-v3_2 (Wav2Vec2-BERT encoder + Linear head), the original model in
full precision (float32), loaded from Itqan's own copy in the prerelease "muaalem-src-v1" (made by the workflow
"Muaalem original copy"). Student: the encoder of tarteel-ai/whisper-base-ar-quran (Whisper base, ~20M weights, already
tuned on Quran recitation, Apache 2.0) with a new Linear head over the teacher's phoneme vocabulary. Both give one frame
every 20 ms, so the student learns the teacher's full per-frame distribution (KL divergence) plus a CTC loss on the
teacher's best reading.

What changed from round 1 (student-src-v1):
  - the teacher runs in float32, not float16, and comes from our repository, not from Hugging Face;
  - the teacher always hears the clean recitation, and the student hears the same recitation made harder: background
    noise of several kinds (white, pink, brown, hum, other voices), a phone line (narrow band, 8 kHz, mu-law), a small
    room's echo, a quieter or louder voice, a higher or lower voice and a faster or slower reading, so it learns to give
    the clean reading from noisy or phone audio;
  - the student is fed exactly as the app feeds its tashkeel model (HarakatModel.kt): 0.4 s of silence on each side and
    no padding to 30 s, up to 28 s of recitation; the training batch hides the padding between clips from attention, so
    a clip alone reads the same as in a batch;
  - more recitations and steps by default.

Stages, each resumable after a disconnect (everything is saved under --work, e.g. a Google Drive folder):
  label    stream recitations from the Hugging Face dataset tarteel-ai/everyayah, run the teacher, save shards of
           (audio, teacher log-probabilities) to --work/shards/shard-00000.pt ...
  train    train the student on the shards, saving --work/ckpt/last.pt every --save-every steps
  export   write --work/export/student-int8.onnx (+ fp32) and student-vocab.json for the app
  publish  upload --work/export as itqan-student-v2.zip to the prerelease "student-src-v2" (needs GITHUB_TOKEN)
  push     upload the shards and the checkpoint in --work to the prerelease --sync (to carry a Colab run over to Kaggle)

With --sync TAG (and GITHUB_TOKEN), the work also lives in that prerelease of the repository: each stage first
downloads what is there, then uploads each new shard and every --sync-every steps' checkpoint. A run on another
machine (Kaggle, Colab) then goes on where the last one stopped. --stop-after HOURS ends a run cleanly, with the
checkpoint uploaded, before a session limit (Kaggle stops a session at 12 hours).
  all      label, then train, then export

The student takes Whisper log-mel features [1, 80, frames] (the same front end as Itqan's tashkeel check, LogMel.kt) and
returns log-probabilities [1, frames/2, vocab].

python distill.py all --work /content/drive/MyDrive/itqan-distill-v2 --clips 30000 --steps 24000
python distill.py all --work /tmp/smoke --smoke        # a few clips and steps, to check the code runs
"""
import argparse
import glob
import hashlib
import json
import math
import os
import random
import sys
import tempfile
import time
import urllib.error
import urllib.request

import numpy as np
import torch
import torch.nn.functional as F
from torch import nn

REPO = "HazemMancy/itqan"
TEACHER_TAG = "muaalem-src-v1"
TEACHER_ID = "obadx/muaalem-model-v3_2"
TEACHER_REV = "5e1a7220bb4ff2f2db9072f4053cf2894c4255d3"
STUDENT_ID = "tarteel-ai/whisper-base-ar-quran"
DATASET_ID = "tarteel-ai/everyayah"
PUBLISH_TAG = "student-src-v2"
SYNC_TAG = "distill-work-v2"
SR = 16000
HOP = 160
LEAD = 6400                      # 0.4 s of silence on each side, as HarakatModel.kt pads
LEAD_FRAMES = LEAD // (2 * HOP)  # 20 output frames of 20 ms
NOT_BLANK = -30.0                # log-probability of every other symbol in the silence frames' target
MAX_MEL = 3000                   # the Whisper encoder's 1500 positions: at most 30 s of mel, silence on both sides included
MAX_AUDIO = MAX_MEL * HOP - 2 * LEAD  # the longest recitation that fits with its 0.4 s of silence on each side


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


# ------------------------------------------------------------------------------------------------------------- teacher
def _get(url, dest, tries=5):
    for k in range(tries):
        try:
            tmp = dest + ".tmp"
            with urllib.request.urlopen(url, timeout=120) as r, open(tmp, "wb") as f:
                while True:
                    b = r.read(1 << 20)
                    if not b:
                        break
                    f.write(b)
            os.replace(tmp, dest)
            return
        except Exception as e:  # noqa: BLE001 - retried, then raised
            if k == tries - 1:
                raise
            log("download failed (%s), trying again: %s" % (e, url))
            time.sleep(5 * (k + 1))


def _sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for b in iter(lambda: f.read(1 << 22), b""):
            h.update(b)
    return h.hexdigest()


def fetch_teacher(cache):
    """The original model's files from our prerelease, joined from their parts and checked against SHA256SUMS.txt."""
    os.makedirs(cache, exist_ok=True)
    base = "https://github.com/%s/releases/download/%s/" % (REPO, TEACHER_TAG)
    _get(base + "SHA256SUMS.txt", os.path.join(cache, "SHA256SUMS.txt"))
    _get(base + "PARTS.txt", os.path.join(cache, "PARTS.txt"))
    sums = {}
    for line in open(os.path.join(cache, "SHA256SUMS.txt"), encoding="utf-8"):
        p = line.split()
        if len(p) == 2:
            sums[p[1].lstrip("*").lstrip("./")] = p[0]
    parts = {}
    for line in open(os.path.join(cache, "PARTS.txt"), encoding="utf-8"):
        p = line.split()
        if len(p) == 3:
            parts[p[0]] = int(p[1])
    for name, sha in sums.items():
        path = os.path.join(cache, name)
        ok = path + ".ok"
        if os.path.exists(path) and os.path.exists(ok) and open(ok).read().strip() == sha:
            continue
        if name in parts:
            with open(path + ".tmp", "wb") as out:
                for k in range(parts[name]):
                    piece = os.path.join(cache, "%s.part%02d" % (name, k))
                    log("downloading", os.path.basename(piece))
                    _get(base + os.path.basename(piece), piece)
                    with open(piece, "rb") as f:
                        for b in iter(lambda: f.read(1 << 22), b""):
                            out.write(b)
                    os.remove(piece)
            os.replace(path + ".tmp", path)
        else:
            log("downloading", name)
            _get(base + name, path)
        got = _sha256(path)
        if got != sha:
            os.remove(path)
            sys.exit("%s does not match its SHA-256 in %s (got %s)" % (name, TEACHER_TAG, got))
        open(ok, "w").write(sha)
    log("teacher files checked:", ", ".join(sorted(sums)))
    return cache


def load_teacher(device, src):
    from safetensors.torch import load_file
    from transformers import AutoFeatureExtractor, Wav2Vec2BertConfig, Wav2Vec2BertModel

    cfg = json.load(open(os.path.join(src, "config.json")))
    known = Wav2Vec2BertConfig().to_dict()
    config = Wav2Vec2BertConfig(**{k: v for k, v in cfg.items() if k in known})
    state = load_file(os.path.join(src, "model.safetensors"))
    enc = Wav2Vec2BertModel(config)
    missing, _ = enc.load_state_dict(
        {k[len("wav2vec2_bert."):]: v.float() for k, v in state.items() if k.startswith("wav2vec2_bert.")}, strict=False)
    if missing:
        log("teacher weights not in the file (left as initialised):", missing[:8], "..." if len(missing) > 8 else "")
    w, b = state["level_to_lm_head.phonemes.weight"], state["level_to_lm_head.phonemes.bias"]
    head = nn.Linear(w.shape[1], w.shape[0])
    head.weight.data, head.bias.data = w.float(), b.float()
    enc = enc.to(device, torch.float32).eval()
    head = head.to(device, torch.float32).eval()
    fe = AutoFeatureExtractor.from_pretrained(src)
    raw = json.load(open(os.path.join(src, "vocab.json"), encoding="utf-8"))
    if isinstance(raw, dict) and isinstance(raw.get("phonemes"), dict):
        raw = raw["phonemes"]
    vocab = [None] * w.shape[0]
    for tok, i in raw.items():
        if isinstance(i, int) and 0 <= i < len(vocab):
            vocab[i] = tok
    blank = cfg.get("pad_token_id", 0)
    for name in ("[PAD]", "<pad>"):
        if isinstance(raw.get(name), int):
            blank = raw[name]
    return enc, head, fe, vocab, blank


@torch.no_grad()
def teacher_logp(enc, head, fe, audio, device):
    x = fe(audio, sampling_rate=SR, return_tensors="pt")
    feats = x["input_features"].to(device, torch.float32)
    mask = x.get("attention_mask")
    mask = mask.to(device) if mask is not None else None
    h = enc(input_features=feats, attention_mask=mask).last_hidden_state
    return torch.log_softmax(head(h).float(), -1)[0].cpu()


# ------------------------------------------------------------------------------------------------------------- student
class Student(nn.Module):
    """Whisper encoder of any length up to 30 s (the position table is cut to the input), plus a phoneme head.
    [lengths] (output frames of each clip in a batch) hides the batch padding from attention; one clip needs none."""

    def __init__(self, whisper_encoder, vocab_size):
        super().__init__()
        self.enc = whisper_encoder
        self.head = nn.Linear(whisper_encoder.config.d_model, vocab_size)

    def forward(self, mel, lengths=None):                     # mel: [B, 80, T]
        e = self.enc
        x = F.gelu(e.conv1(mel))
        x = F.gelu(e.conv2(x)).transpose(1, 2)               # [B, T/2, d]
        x = x + e.embed_positions.weight[: x.shape[1]]
        mask = None
        if lengths is not None:
            n = x.shape[1]
            pad = torch.arange(n, device=x.device)[None, :] >= lengths.to(x.device)[:, None]
            mask = torch.zeros(x.shape[0], 1, n, n, device=x.device, dtype=x.dtype)
            mask.masked_fill_(pad[:, None, None, :], -1e4)
        for layer in e.layers:
            out = layer(x, attention_mask=mask, layer_head_mask=None) if _takes_head_mask(layer) else layer(x, attention_mask=mask)
            x = out[0] if isinstance(out, (tuple, list)) else out
        x = e.layer_norm(x)
        return torch.log_softmax(self.head(x), -1)


def _takes_head_mask(layer):
    import inspect
    return "layer_head_mask" in inspect.signature(layer.forward).parameters


def load_student(vocab_size):
    from transformers import WhisperFeatureExtractor, WhisperModel
    w = WhisperModel.from_pretrained(STUDENT_ID, attn_implementation="eager")
    fe = WhisperFeatureExtractor.from_pretrained(STUDENT_ID)
    return Student(w.encoder, vocab_size), fe


def app_mel(fe, audio):
    """What HarakatModel.kt gives the model: 0.4 s of silence on each side, Whisper log-mel at its own length (no padding
    to 30 s, as LogMel.kt), an even number of frames: [80, T]."""
    x = np.concatenate([np.zeros(LEAD, np.float32), audio.astype(np.float32), np.zeros(LEAD, np.float32)])
    m = fe(x, sampling_rate=SR, return_tensors="np", padding="do_not_pad", truncation=False)["input_features"][0]
    # Never more than the encoder's positions. Only the end is cut, and app_target is built from these frames, so the
    # teacher's frames stay on the same audio.
    return torch.from_numpy(m[:, : min(MAX_MEL, m.shape[1] // 2 * 2)].copy())


def app_target(lp, frames, blank):
    """The teacher's frames placed where the student's output sees them: silence (blank) for the 0.4 s on each side."""
    v = lp.shape[1]
    sil = torch.full((1, v), NOT_BLANK)
    sil[0, blank] = 0.0
    body = lp[: max(0, frames - LEAD_FRAMES)]
    tail = frames - LEAD_FRAMES - body.shape[0]
    return torch.cat([sil.expand(LEAD_FRAMES, v), body, sil.expand(max(0, tail), v)])[:frames]


# ---------------------------------------------------------------------------------------------------------- augmenting
def _rms(x):
    return float(np.sqrt(np.mean(np.asarray(x, np.float64) ** 2)) + 1e-9)


def _coloured(n, rng, power):
    """Noise with a 1/f^power spectrum: 0 white, 1 pink, 2 brown."""
    w = rng.standard_normal(n)
    if power == 0:
        return w
    f = np.fft.rfft(w)
    k = np.arange(len(f), dtype=np.float64)
    k[0] = 1.0
    return np.fft.irfft(f / k ** (power / 2), n)


def _band(x, lo, hi):
    """Keeps lo..hi Hz, with soft edges of 100 Hz."""
    n = len(x)
    hz = np.fft.rfftfreq(n, 1 / SR)
    g = np.clip((hz - (lo - 100)) / 100, 0, 1) * np.clip(((hi + 100) - hz) / 100, 0, 1)
    g = 0.5 - 0.5 * np.cos(np.pi * g)
    return np.fft.irfft(np.fft.rfft(x) * g, n)


def _resample(x, n):
    """Linear resampling to n samples."""
    n = max(2, int(n))
    return np.interp(np.linspace(0, len(x) - 1, n), np.arange(len(x)), x)


def augment(audio, lp, rng, voices, phone_p=0.35):
    """The recitation the student hears; [lp] (the teacher's frames on the clean audio) follows any change of speed."""
    if rng.random() < 0.25:                                    # a quarter of the clips stay clean
        return audio, lp
    x = audio.astype(np.float64)
    # A faster or slower reading with a higher or lower voice (resampling changes both, as another reciter would).
    if rng.random() < 0.35:
        r = rng.uniform(0.88, 1.12)                           # r > 1: faster and higher
        r = max(r, len(x) / MAX_AUDIO)                        # a slower reading must still fit the encoder (30 s)
        x = _resample(x, round(len(x) / r))
        n = max(1, int(round(lp.shape[0] / r)))
        lp = lp[np.clip(np.round(np.arange(n) * r).astype(int), 0, lp.shape[0] - 1)]
    elif rng.random() < 0.12:                                  # a higher or lower voice at the same speed
        try:
            import librosa
            x = librosa.effects.pitch_shift(x.astype(np.float32), sr=SR, n_steps=float(rng.uniform(-3, 3))).astype(np.float64)
        except Exception:  # noqa: BLE001 - librosa missing or failed: this change is skipped
            pass
    level = _rms(x)
    # A small room's echo.
    if rng.random() < 0.3:
        rt = rng.uniform(0.15, 0.7)
        t = np.arange(int(rt * SR)) / SR
        ir = rng.standard_normal(len(t)) * np.exp(-6.9 * t / rt)
        ir[0] = 1.0 / rng.uniform(0.05, 0.3)
        m = len(x) + len(ir)
        wet = np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m)[: len(x)]
        x = wet * (level / _rms(wet))
    # Background: noise of one kind, or other voices.
    if rng.random() < 0.6:
        kind = str(rng.choice(["white", "pink", "brown", "hum", "voices", "voices"]))
        if kind == "voices" and voices:
            noise = np.zeros(len(x))
            for _ in range(int(rng.integers(1, 4))):
                v = np.asarray(voices[int(rng.integers(len(voices)))], np.float64)
                if len(v) < len(x):
                    v = np.tile(v, len(x) // max(1, len(v)) + 1)
                s = int(rng.integers(0, len(v) - len(x) + 1))
                noise += v[s: s + len(x)] / _rms(v[s: s + len(x)])
            snr = rng.uniform(5, 20)
        elif kind == "hum":
            t = np.arange(len(x)) / SR
            f0 = float(rng.choice([50.0, 60.0]))
            noise = sum(np.sin(2 * np.pi * f0 * h * t + rng.uniform(0, 6.3)) / h for h in (1, 2, 3, 5))
            noise = noise + 0.3 * _coloured(len(x), rng, 1) * _rms(noise) / _rms(_coloured(len(x), rng, 1))
            snr = rng.uniform(5, 25)
        else:
            noise = _coloured(len(x), rng, {"white": 0, "pink": 1, "brown": 2}.get(kind, 1))
            snr = rng.uniform(0, 25)
        x = x + noise * (_rms(x) / _rms(noise)) / 10 ** (snr / 20)
    # A phone line: about 300-3400 Hz at 8 kHz, often mu-law 8-bit.
    if rng.random() < phone_p:
        x = _band(x, rng.uniform(200, 400), rng.uniform(3000, 3700))
        x = _resample(_resample(x, len(x) // 2), len(x))
        if rng.random() < 0.6:
            peak = np.max(np.abs(x)) + 1e-9
            y = np.clip(x / peak, -1, 1)
            mu = 255.0
            q = np.round(np.sign(y) * np.log1p(mu * np.abs(y)) / np.log1p(mu) * 127) / 127
            x = np.sign(q) * ((1 + mu) ** np.abs(q) - 1) / mu * peak
    elif rng.random() < 0.2:                                   # a cheap microphone: no highs
        x = _band(x, 60, rng.uniform(3500, 7000))
    # Quieter or louder.
    x = x * 10 ** (rng.uniform(-14, 6) / 20)
    return np.clip(x, -1, 1).astype(np.float32), lp


# ---------------------------------------------------------------------------------------------------------------- sync
NEW_CKPT = "ckpt-last-new.pt"  # a new checkpoint while it is being swapped in


class Sync:
    """The work folder mirrored in a prerelease: shards as shard-NNNNN.pt, the checkpoint as ckpt-last.pt."""

    def __init__(self, tag, token):
        self.tag, self.token = tag, token
        self.api = "https://api.github.com/repos/%s" % REPO
        self.rel = None

    def _call(self, method, url, data=None, ctype="application/json", tries=8):
        hdr = {"Authorization": "Bearer " + self.token, "Accept": "application/vnd.github+json",
               "X-GitHub-Api-Version": "2022-11-28", "Content-Type": ctype}
        for k in range(tries):
            try:
                req = urllib.request.Request(url, data=data, method=method, headers=hdr)
                with urllib.request.urlopen(req, timeout=1800) as r:
                    body = r.read()
                    return json.loads(body) if body else None
            except urllib.error.HTTPError as e:
                if e.code == 404 and method == "DELETE" and k > 0:
                    return None  # an earlier try that GitHub answered with an error did delete it
                if e.code in (401, 403, 404, 422) or k == tries - 1:
                    raise
                log("GitHub answered %d, trying again" % e.code)
            except Exception as e:  # noqa: BLE001 - network trouble: retried, then raised
                if k == tries - 1:
                    raise
                log("GitHub call failed (%s), trying again" % e)
            time.sleep(min(300, 15 * 2 ** k))  # 15 s, 30 s, 1 min, 2 min, 4 min, then 5 min: about 17 minutes in all

    def release(self):
        if self.rel is None:
            try:
                self.rel = self._call("GET", "%s/releases/tags/%s" % (self.api, self.tag))
            except urllib.error.HTTPError as e:
                if e.code != 404:
                    raise
                body = {"tag_name": self.tag, "target_commitish": "main", "prerelease": True,
                        "name": "Itqan student training, round 2 (working files)",
                        "body": "Working files of training/distill.py round 2, so a training run can go on from one "
                                "machine to the next: the teacher's readings of recitations from the Hugging Face set "
                                "tarteel-ai/everyayah (shard-*.pt) and the student's last checkpoint (ckpt-last.pt). "
                                "Teacher: Quran Muaalem (Quran Muaalem License 1.0). Not an app release, and not "
                                "used by the app."}
                self.rel = self._call("POST", self.api + "/releases", json.dumps(body).encode())
                log("made the prerelease", self.tag)
        return self.rel

    def assets(self):
        out, page = {}, 1
        while True:
            got = self._call("GET", "%s/releases/%d/assets?per_page=100&page=%d" % (self.api, self.release()["id"], page))
            for a in got:
                out[a["name"]] = a
            if len(got) < 100:
                return out
            page += 1

    @staticmethod
    def local(work, name):
        if name.startswith("shard-") and name.endswith(".pt"):
            return os.path.join(work, "shards", name)
        if name == "teacher-vocab.json":
            return os.path.join(work, name)
        if name == "ckpt-last.pt":
            return os.path.join(work, "ckpt", "last.pt")
        return None

    def pull(self, work):
        have = self.assets()
        if NEW_CKPT in have:  # an upload whose swap was cut off: keep whichever checkpoint GitHub got last
            if "ckpt-last.pt" not in have or have[NEW_CKPT]["created_at"] > have["ckpt-last.pt"]["created_at"]:
                have["ckpt-last.pt"] = have[NEW_CKPT]
            del have[NEW_CKPT]
            path = self.local(work, "ckpt-last.pt")
            if os.path.exists(path):
                os.remove(path)  # the two can have the same size, so size alone can't tell which one is here
        n = 0
        for name, a in sorted(have.items()):
            path = self.local(work, name)
            if path is None or (os.path.exists(path) and os.path.getsize(path) == a["size"]):
                continue
            os.makedirs(os.path.dirname(path), exist_ok=True)
            log("downloading", name, "(%.0f MB)" % (a["size"] / 1e6))
            _get(a["browser_download_url"], path)
            if os.path.getsize(path) != a["size"]:
                os.remove(path)
                sys.exit("%s came down with the wrong size; run again" % name)
            n += 1
        log("work from %s: %d files downloaded, %d there" % (self.tag, n, len(have)))

    def keep(self, path, name):
        """Uploads path under name unless the prerelease already has it (a copy kept before it is overwritten)."""
        if name in self.assets():
            return
        up = self.release()["upload_url"].split("{")[0]
        with open(path, "rb") as f:
            self._call("POST", "%s?name=%s" % (up, name), f.read(), "application/octet-stream")
        log("kept a copy of the checkpoint as", name, "in", self.tag)

    def push(self, work, force=()):
        """Uploads every work file the prerelease lacks or holds at another size, and those named in force."""
        have = self.assets()
        files = sorted(glob.glob(os.path.join(work, "shards", "shard-*.pt")))
        files += [p for p in (os.path.join(work, "teacher-vocab.json"), os.path.join(work, "ckpt", "last.pt"))
                  if os.path.exists(p)]
        up = self.release()["upload_url"].split("{")[0]
        for path in files:
            name = "ckpt-last.pt" if path.endswith(os.path.join("ckpt", "last.pt")) else os.path.basename(path)
            old = have.get(name)
            if old and old["size"] == os.path.getsize(path) and name not in force:
                continue
            # Upload the new copy first under another name, and only then take the old one away and rename, so a
            # GitHub error part way never leaves the prerelease without a copy.
            tmp = NEW_CKPT if name == "ckpt-last.pt" else name + ".new"
            if tmp in have:  # left over from a swap that was cut off; the file going up now is newer
                self._call("DELETE", "%s/releases/assets/%d" % (self.api, have[tmp]["id"]))
            if not old:
                with open(path, "rb") as f:
                    self._call("POST", "%s?name=%s" % (up, name), f.read(), "application/octet-stream")
                log("uploaded", name, "to", self.tag)
                continue
            with open(path, "rb") as f:
                new = self._call("POST", "%s?name=%s" % (up, tmp), f.read(), "application/octet-stream")
            self._call("DELETE", "%s/releases/assets/%d" % (self.api, old["id"]))
            self._call("PATCH", "%s/releases/assets/%d" % (self.api, new["id"]), json.dumps({"name": name}).encode())
            log("uploaded", name, "to", self.tag)

    def try_push(self, work, force=(), rounds=1):
        """push, but a GitHub failure is logged and returns False instead of stopping the run."""
        for r in range(rounds):
            try:
                self.push(work, force)
                return True
            except Exception as e:  # noqa: BLE001 - kept going; the next checkpoint tries again
                log("could not upload to GitHub (%s)" % e)
                if r < rounds - 1:
                    time.sleep(300)
        return False


def _sync(a):
    if not a.sync:
        return None
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if not token:
        sys.exit("--sync needs GITHUB_TOKEN")
    return Sync(a.sync, token)


def _time_up(a):
    return a.stop_after is not None and time.time() - START > a.stop_after * 3600


START = time.time()


# ---------------------------------------------------------------------------------------------------------------- data
def stream_clips(n, seed, max_s, skip=0):
    from datasets import Audio, load_dataset
    ds = load_dataset(DATASET_ID, split="train", streaming=True)
    ds = ds.cast_column("audio", Audio(sampling_rate=SR))
    ds = ds.shuffle(seed=seed, buffer_size=2000)
    k = 0
    for row in ds:
        a = np.asarray(row["audio"]["array"], dtype=np.float32)
        if len(a) < SR or len(a) > max_s * SR:
            continue
        if k >= skip:
            yield k, a, row.get("reciter", ""), row.get("text", "")
        k += 1
        if k >= n:
            return


def label(a, sync=None):
    """Returns True once every clip has its teacher reading, False when --stop-after ended it first."""
    device = "cuda" if torch.cuda.is_available() else "cpu"
    out = os.path.join(a.work, "shards")
    os.makedirs(out, exist_ok=True)
    done = sorted(glob.glob(os.path.join(out, "shard-*.pt")))
    start = len(done) * a.shard_size
    if start >= a.clips:
        log("labels already done:", len(done), "shards")
        return True
    enc, head, fe, vocab, blank = load_teacher(device, fetch_teacher(a.teacher_cache))
    json.dump({"vocab": vocab, "blank": blank, "teacher": "%s@%s float32 (from %s)" % (TEACHER_ID, TEACHER_REV, TEACHER_TAG)},
              open(os.path.join(a.work, "teacher-vocab.json"), "w", encoding="utf-8"), ensure_ascii=False)
    log("teacher on", device, "in float32, vocab", len(vocab), "blank", blank, "- starting at clip", start)
    buf, t0 = [], time.time()
    for k, audio, reciter, text in stream_clips(a.clips, a.seed, a.max_seconds, skip=start):
        lp = teacher_logp(enc, head, fe, audio, device)
        buf.append({"audio": torch.from_numpy((np.clip(audio, -1, 1) * 32767).astype(np.int16)),
                    "logp": lp.half(), "reciter": reciter, "text": text})
        if len(buf) == a.shard_size:
            idx = (k + 1) // a.shard_size - 1
            torch.save(buf, os.path.join(out, "shard-%05d.pt.tmp" % idx))
            os.replace(os.path.join(out, "shard-%05d.pt.tmp" % idx), os.path.join(out, "shard-%05d.pt" % idx))
            log("shard", idx, "saved; %.2f s per clip" % ((time.time() - t0) / a.shard_size))
            if sync:
                sync.push(a.work)
            buf, t0 = [], time.time()
            if _time_up(a):
                log("stopping before the session limit at", (idx + 1) * a.shard_size, "clips; run again to go on")
                return False
    if buf:
        idx = len(glob.glob(os.path.join(out, "shard-*.pt")))
        torch.save(buf, os.path.join(out, "shard-%05d.pt" % idx))
        log("last shard", idx, "saved with", len(buf), "clips")
    if sync:
        sync.push(a.work)
    return True


class Shards(torch.utils.data.IterableDataset):
    """Endless whole batches: clips of similar length together (less padding), each made harder by [augment]."""

    def __init__(self, files, fe, seed, blank, batch, aug=True, phone_p=0.35):
        self.files, self.fe, self.seed, self.blank, self.batch, self.aug = files, fe, seed, blank, batch, aug
        self.phone_p = phone_p

    def __iter__(self):
        info = torch.utils.data.get_worker_info()
        wid, nw = (info.id, info.num_workers) if info else (0, 1)
        rng = random.Random(self.seed * 1000 + wid + int(time.time()))
        nrng = np.random.default_rng(rng.randrange(1 << 30))
        files = self.files[wid::nw] or self.files
        voices, pool = [], []
        while True:
            files = files[:]
            rng.shuffle(files)
            for f in files:
                items = torch.load(f)
                rng.shuffle(items)
                for it in items:
                    audio = it["audio"].float().numpy() / 32767
                    lp = it["logp"].float()
                    x, lp = augment(audio, lp, nrng, voices, self.phone_p) if self.aug else (audio, lp)
                    voices.append(audio)
                    del voices[:-24]
                    mel = app_mel(self.fe, x)
                    pool.append((mel, app_target(lp, mel.shape[1] // 2, self.blank)))
                    if len(pool) >= self.batch * 8:
                        pool.sort(key=lambda p: p[0].shape[1])
                        groups = [pool[i: i + self.batch] for i in range(0, len(pool), self.batch)]
                        rng.shuffle(groups)
                        pool = []
                        for g in groups:
                            if len(g) == self.batch:
                                yield collate(g, self.blank)
                            else:
                                pool += g


def collate(batch, blank):
    T = max(m.shape[1] for m, _ in batch)
    F_ = T // 2
    V = batch[0][1].shape[1]
    mels = torch.stack([torch.full((80, T), float(m.min())) for m, _ in batch])  # each clip's own silence level
    tl = torch.full((len(batch), F_, V), NOT_BLANK)
    tl[:, :, blank] = 0.0
    lens = torch.zeros(len(batch), dtype=torch.long)
    for i, (m, l) in enumerate(batch):
        mels[i, :, : m.shape[1]] = m
        n = min(l.shape[0], F_)
        tl[i, :n] = l[:n]
        lens[i] = n
    return mels, tl, lens


def train(a, sync=None):
    """Returns True once --steps are done, False when --stop-after ended it first (with the checkpoint saved)."""
    device = "cuda" if torch.cuda.is_available() else "cpu"
    tv = json.load(open(os.path.join(a.work, "teacher-vocab.json"), encoding="utf-8"))
    vocab, blank = tv["vocab"], tv["blank"]
    files = sorted(glob.glob(os.path.join(a.work, "shards", "shard-*.pt")))
    if not files:
        sys.exit("no shards: run the label stage first")
    hold = files[-1:] if len(files) > 2 else []
    train_files = [f for f in files if f not in hold]
    model, fe = load_student(len(vocab))
    model.to(device)
    opt = torch.optim.AdamW([
        {"params": model.enc.parameters(), "lr": a.lr},
        {"params": model.head.parameters(), "lr": a.lr * 10},
    ], weight_decay=0.01)
    ck = os.path.join(a.work, "ckpt")
    os.makedirs(ck, exist_ok=True)
    step = 0
    last = os.path.join(ck, "last.pt")
    if os.path.exists(last):
        s = torch.load(last, map_location="cpu")
        model.load_state_dict(s["model"])
        opt.load_state_dict(s["opt"])
        step = s["step"]
        log("resumed at step", step)
        if sync and a.phase_start and step == a.phase_start:
            sync.keep(last, "ckpt-step%d.pt" % step)  # the finished earlier round, before this round overwrites it
    elif a.init:
        s = torch.load(a.init, map_location="cpu")
        model.load_state_dict(s.get("model", s))
        log("started from", a.init)
    if step >= a.steps:
        log("training already done:", step, "steps")
        return True
    sched = lambda st: schedule(st, a.steps, a.warmup, a.phase_start)
    scaler = torch.cuda.amp.GradScaler(enabled=device == "cuda")
    dl = torch.utils.data.DataLoader(Shards(train_files, fe, a.seed, blank, a.batch, aug=not a.no_augment,
                                            phone_p=a.phone_p),
                                     batch_size=None, num_workers=2 if device == "cuda" else 0)
    model.train()
    t0 = time.time()
    for mels, tl, lens in dl:
        if step >= a.steps:
            break
        for g, base in zip(opt.param_groups, (a.lr, a.lr * 10)):
            g["lr"] = base * sched(step)
        mels, tl = mels.to(device), tl.to(device)
        with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=device == "cuda"):
            lp = model(mels, lens).float()                    # [B, T', V]
        n = min(lp.shape[1], tl.shape[1])
        frames = torch.clamp(lens, max=n).to(device)
        mask = (torch.arange(n, device=device)[None, :] < frames[:, None]).float()
        # Soft targets: the teacher's whole distribution at each frame.
        kl = (tl[:, :n].exp() * (tl[:, :n] - lp[:, :n])).sum(-1)
        kl = (kl * mask).sum() / mask.sum()
        # Hard targets: CTC on the teacher's best reading.
        targets, tlen = [], []
        for i in range(lp.shape[0]):
            seq = greedy(tl[i, : frames[i]].argmax(-1).tolist(), blank)
            targets += seq
            tlen.append(len(seq))
        ctc = F.ctc_loss(lp[:, :n].transpose(0, 1), torch.tensor(targets, dtype=torch.long), frames.cpu(),
                         torch.tensor(tlen), blank=blank, zero_infinity=True)
        loss = kl + a.ctc_weight * ctc
        opt.zero_grad(set_to_none=True)
        scaler.scale(loss).backward()
        scaler.unscale_(opt)
        nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        scaler.step(opt)
        scaler.update()
        step += 1
        if step % 25 == 0 or step == 1:
            log("step %d  kl %.3f  ctc %.3f  %.2f s/step" % (step, kl.item(), ctc.item(), (time.time() - t0) / 25))
            t0 = time.time()
        stop = step % a.save_every == 0 and _time_up(a)
        if step % a.save_every == 0 or step == a.steps:
            torch.save({"model": model.state_dict(), "opt": opt.state_dict(), "step": step}, last + ".tmp")
            os.replace(last + ".tmp", last)
            log("checkpoint saved at step", step)
            if sync and (step % a.sync_every == 0 or step == a.steps or stop):
                last_one = stop or step == a.steps
                if not sync.try_push(a.work, force=("ckpt-last.pt",), rounds=4 if last_one else 1):
                    if last_one:
                        log(">>> لم يُرفع آخر حفظ (الخطوة %d) إلى GitHub. التشغيل القادم يكمل من آخر حفظ مرفوع." % step)
                        log(">>> The last checkpoint (step %d) did not reach GitHub; the next run goes on from the "
                            "last one that did." % step)
                        return False
                    log("training goes on; the next checkpoint tries the upload again")
        if stop:
            log("stopping before the session limit at step", step, "; run again to go on")
            return False
        if a.eval_every and step % a.eval_every == 0 and hold:
            evaluate(model, fe, hold, blank, device)
    if hold:
        evaluate(model, fe, hold, blank, device)
    return True


def schedule(st, steps, warmup, start=0):
    """The learning-rate factor at step st: a warm-up, then a cosine down to 5%. With start > 0 (a further round that
    goes on from a finished checkpoint), the warm-up and the cosine run again over the steps start..steps."""
    st, steps = st - start, steps - start
    return min(1.0, (st + 1) / warmup) * max(0.05, 0.5 * (1 + math.cos(math.pi * min(1.0, st / steps))))


def greedy(ids, blank):
    return [x for j, x in enumerate(ids) if x != blank and (j == 0 or x != ids[j - 1])]


def edits(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


@torch.no_grad()
def evaluate(model, fe, files, blank, device):
    """Phoneme difference from the teacher on clips it never trained on, clean and made harder (always the same way)."""
    model.eval()
    res = []
    for harder in (False, True):
        rng = np.random.default_rng(12345)
        e = n = 0
        voices = []
        for f in files:
            for it in torch.load(f)[:150]:
                audio = it["audio"].float().numpy() / 32767
                lp = it["logp"].float()
                x, lp = augment(audio, lp, rng, voices) if harder else (audio, lp)
                voices.append(audio)
                del voices[:-24]
                s = greedy(model(app_mel(fe, x)[None].to(device))[0].argmax(-1).tolist(), blank)
                t = greedy(lp.argmax(-1).tolist(), blank)
                e += edits(s, t)
                n += max(1, len(t))
        res.append(100.0 * e / n)
    log("held-out phoneme difference from the teacher: clean %.2f%%, harder %.2f%%" % tuple(res))
    model.train()
    return res


def export(a):
    tv = json.load(open(os.path.join(a.work, "teacher-vocab.json"), encoding="utf-8"))
    model, fe = load_student(len(tv["vocab"]))
    s = torch.load(os.path.join(a.work, "ckpt", "last.pt"), map_location="cpu")
    model.load_state_dict(s["model"])
    model.eval()
    out = os.path.join(a.work, "export")
    os.makedirs(out, exist_ok=True)
    fp32 = os.path.join(out, "student-fp32.onnx")
    torch.onnx.export(model, (torch.zeros(1, 80, 800),), fp32, input_names=["mel"], output_names=["logp"],
                      dynamic_axes={"mel": {2: "frames"}, "logp": {1: "steps"}}, opset_version=17, dynamo=False)
    from onnxruntime.quantization import QuantType, quantize_dynamic
    int8 = os.path.join(out, "student-int8.onnx")
    quantize_dynamic(fp32, int8, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul"], per_channel=True)
    json.dump({"vocab": tv["vocab"], "blank": tv["blank"], "teacher": tv.get("teacher", ""),
               "input": "whisper log-mel [1, 80, frames] at 100 frames/s of the audio with 0.4 s of silence on each side "
                        "(as HarakatModel.kt), at most 3000 frames",
               "frame_ms": 20, "lead_ms": 400, "step": s["step"], "recipe": "float32 teacher, noise and phone audio; phone share %.2f; continued from step %d" % (a.phone_p, a.phase_start)},
              open(os.path.join(out, "student-vocab.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    import onnxruntime as ort
    sess = ort.InferenceSession(int8, providers=["CPUExecutionProvider"])
    for t in (100, 3000):
        y = sess.run(None, {"mel": np.zeros((1, 80, t), np.float32)})[0]
        log("test output for %d frames: %s" % (t, y.shape))
    log("exported: int8 %.1f MB, fp32 %.1f MB" % (os.path.getsize(int8) / 1e6, os.path.getsize(fp32) / 1e6))


def publish(a):
    """Uploads the export to the prerelease [PUBLISH_TAG] with a GitHub token that can write this repository's contents."""
    import shutil
    token = os.environ.get("GITHUB_TOKEN", "").strip()
    if not token:
        sys.exit("GITHUB_TOKEN is not set")
    out = os.path.join(a.work, "export")
    if not os.path.exists(os.path.join(out, "student-int8.onnx")):
        sys.exit("no export yet: run the export stage first")
    tag, zname = a.publish_tag, "itqan-student-%s.zip" % a.publish_tag.rsplit("-", 1)[-1]
    zp = shutil.make_archive(os.path.join(tempfile.gettempdir(), zname[:-4]), "zip", out)
    sha = _sha256(zp)
    sums = os.path.join(tempfile.gettempdir(), "SHA256SUMS.txt")
    open(sums, "w").write("%s  %s\n" % (sha, zname))
    hdr = {"Authorization": "Bearer " + token, "Accept": "application/vnd.github+json", "X-GitHub-Api-Version": "2022-11-28"}

    def call(method, url, data=None, ctype="application/json"):
        req = urllib.request.Request(url, data=data, method=method, headers={**hdr, "Content-Type": ctype})
        with urllib.request.urlopen(req, timeout=900) as r:
            body = r.read()
            return json.loads(body) if body else None

    api = "https://api.github.com/repos/%s" % REPO
    try:
        rel = call("GET", "%s/releases/tags/%s" % (api, tag))
    except urllib.error.HTTPError as e:
        if e.code != 404:
            raise
        body = {"tag_name": tag, "target_commitish": "main", "prerelease": True,
                "name": "Itqan student model, %s (training output)" % tag,
                "body": "The phone-sized tashkeel model from training/distill.py (teacher: Quran Muaalem in float32 "
                        "from muaalem-src-v1; noise and phone audio). The app uses it only if it beats the current model "
                        "on the same test. A derivative of Quran Muaalem, under the Quran Muaalem License 1.0. This is "
                        "not an app release."}
        rel = call("POST", api + "/releases", json.dumps(body).encode())
    for asset in rel.get("assets", []):
        if asset["name"] in (zname, "SHA256SUMS.txt"):
            call("DELETE", "%s/releases/assets/%d" % (api, asset["id"]))
    up = rel["upload_url"].split("{")[0]
    for path, name in ((zp, zname), (sums, "SHA256SUMS.txt")):
        with open(path, "rb") as f:
            call("POST", "%s?name=%s" % (up, name), f.read(), "application/octet-stream")
        log("uploaded", name)
    log("done: https://github.com/%s/releases/tag/%s  (zip SHA-256 %s)" % (REPO, tag, sha))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("stage", choices=["label", "train", "export", "publish", "push", "all"])
    ap.add_argument("--work", required=True)
    ap.add_argument("--clips", type=int, default=30000)
    ap.add_argument("--max-seconds", type=float, default=28.0)
    ap.add_argument("--shard-size", type=int, default=250)
    ap.add_argument("--steps", type=int, default=24000)
    ap.add_argument("--batch", type=int, default=12)
    ap.add_argument("--lr", type=float, default=1e-4)
    ap.add_argument("--warmup", type=int, default=500)
    ap.add_argument("--ctc-weight", type=float, default=0.3)
    ap.add_argument("--save-every", type=int, default=250)
    ap.add_argument("--eval-every", type=int, default=4000)
    ap.add_argument("--seed", type=int, default=11)
    ap.add_argument("--init", help="a checkpoint to start the student from (when --work has none yet)")
    ap.add_argument("--no-augment", action="store_true", help="train on the clean recitation only")
    ap.add_argument("--teacher-cache", default=os.path.join(tempfile.gettempdir(), "muaalem-src"))
    ap.add_argument("--smoke", action="store_true", help="a few clips and steps, to check the code")
    ap.add_argument("--sync", help="a prerelease that keeps the work between machines, e.g. " + SYNC_TAG)
    ap.add_argument("--sync-every", type=int, default=1000, help="upload the checkpoint every this many steps")
    ap.add_argument("--stop-after", type=float, help="end cleanly after this many hours (before a session limit)")
    ap.add_argument("--phase-start", type=int, default=0,
                    help="a further round: the step of the finished checkpoint it goes on from (warm-up and cosine again)")
    ap.add_argument("--phone-p", type=float, default=0.35, help="share of training clips that pass through a phone line")
    ap.add_argument("--publish-tag", default=PUBLISH_TAG, help="the prerelease the publish stage uploads to")
    a = ap.parse_args()
    if a.smoke:
        a.clips, a.shard_size, a.steps, a.batch, a.save_every, a.warmup, a.eval_every = 6, 3, 2, 2, 1, 1, 0
    if a.smoke:
        a.sync_every = 1
    os.makedirs(a.work, exist_ok=True)
    sync = _sync(a)
    if a.stage == "push":
        if not sync:
            sys.exit("push needs --sync")
        sync.push(a.work, force=("ckpt-last.pt",) if os.path.exists(os.path.join(a.work, "ckpt", "last.pt")) else ())
        log("done: https://github.com/%s/releases/tag/%s" % (REPO, a.sync))
        return
    if sync and a.stage in ("label", "train", "export", "all"):
        sync.pull(a.work)
    if a.stage in ("label", "all") and not label(a, sync):
        return
    if a.stage in ("train", "all") and not train(a, sync):
        return
    if a.stage in ("export", "all"):
        export(a)
    if a.stage == "publish":
        publish(a)


if __name__ == "__main__":
    main()
