"""Distil Quran Muaalem (the teacher, ~600M weights) into a phone-sized student for Itqan.

Teacher: the phoneme level of obadx/muaalem-model-v3_2 (Wav2Vec2-BERT encoder + Linear head), loaded the same way as
tools/muaalem/export.py. Student: the encoder of tarteel-ai/whisper-base-ar-quran (Whisper base, ~20M weights, already
tuned on Quran recitation, Apache 2.0) with a new Linear head over the teacher's phoneme vocabulary. Both give one frame
every 20 ms, so the student learns the teacher's full per-frame distribution (KL divergence) plus a CTC loss on the
teacher's best reading.

Two stages, each resumable after a disconnect (everything is saved under --work, e.g. a Google Drive folder):
  label   stream recitations from the Hugging Face dataset tarteel-ai/everyayah, run the teacher, save shards of
          (audio, teacher log-probabilities) to --work/shards/shard-00000.pt ...
  train   train the student on the shards, saving --work/ckpt/last.pt every --save-every steps
  export  write --work/export/student-int8.onnx (+ fp32) and student-vocab.json for the app
  all     label, then train, then export

The student takes Whisper log-mel features [1, 80, frames] (the same front end as Itqan's fast check, LogMel.kt) and
returns log-probabilities [1, frames/2, vocab].

python distill.py all --work /content/drive/MyDrive/itqan-distill --clips 20000
python distill.py all --work /tmp/smoke --smoke        # a few clips and steps, to check the code runs
"""
import argparse
import glob
import json
import math
import os
import random
import sys
import time

import numpy as np
import torch
import torch.nn.functional as F
from torch import nn

TEACHER_ID = "obadx/muaalem-model-v3_2"
TEACHER_REV = "5e1a7220bb4ff2f2db9072f4053cf2894c4255d3"
STUDENT_ID = "tarteel-ai/whisper-base-ar-quran"
DATASET_ID = "tarteel-ai/everyayah"
SR = 16000
MAX_S = 20.0


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


# ------------------------------------------------------------------------------------------------------------- teacher
def load_teacher(device):
    from huggingface_hub import snapshot_download
    from safetensors.torch import load_file
    from transformers import AutoFeatureExtractor, Wav2Vec2BertConfig, Wav2Vec2BertModel

    src = snapshot_download(TEACHER_ID, revision=TEACHER_REV)
    cfg = json.load(open(os.path.join(src, "config.json")))
    known = Wav2Vec2BertConfig().to_dict()
    config = Wav2Vec2BertConfig(**{k: v for k, v in cfg.items() if k in known})
    state = load_file(os.path.join(src, "model.safetensors"))
    enc = Wav2Vec2BertModel(config)
    enc.load_state_dict({k[len("wav2vec2_bert."):]: v for k, v in state.items() if k.startswith("wav2vec2_bert.")}, strict=False)
    w, b = state["level_to_lm_head.phonemes.weight"], state["level_to_lm_head.phonemes.bias"]
    head = nn.Linear(w.shape[1], w.shape[0])
    head.weight.data, head.bias.data = w.float(), b.float()
    dtype = torch.float16 if device == "cuda" else torch.float32
    enc = enc.to(device, dtype).eval()
    head = head.to(device, dtype).eval()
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
    return enc, head, fe, vocab, blank, dtype


@torch.no_grad()
def teacher_logp(enc, head, fe, audio, device, dtype):
    x = fe(audio, sampling_rate=SR, return_tensors="pt")
    feats = x["input_features"].to(device, dtype)
    mask = x.get("attention_mask")
    mask = mask.to(device) if mask is not None else None
    h = enc(input_features=feats, attention_mask=mask).last_hidden_state
    return torch.log_softmax(head(h).float(), -1)[0].cpu()


# ------------------------------------------------------------------------------------------------------------- student
class Student(nn.Module):
    """Whisper encoder of any length up to 30 s (the position table is cut to the input), plus a phoneme head."""

    def __init__(self, whisper_encoder, vocab_size):
        super().__init__()
        self.enc = whisper_encoder
        self.head = nn.Linear(whisper_encoder.config.d_model, vocab_size)

    def forward(self, mel):                                  # mel: [B, 80, T]
        e = self.enc
        x = F.gelu(e.conv1(mel))
        x = F.gelu(e.conv2(x)).transpose(1, 2)               # [B, T/2, d]
        x = x + e.embed_positions.weight[: x.shape[1]]
        for layer in e.layers:
            out = layer(x, attention_mask=None, layer_head_mask=None) if _takes_head_mask(layer) else layer(x, attention_mask=None)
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


def whisper_mel(fe, audio):
    """Whisper log-mel of [audio] at its own length (no padding to 30 s), even number of frames: [80, T]."""
    m = fe(audio, sampling_rate=SR, return_tensors="np", padding="do_not_pad", truncation=False)["input_features"][0]
    return torch.from_numpy(m[:, : m.shape[1] // 2 * 2].copy())


# ---------------------------------------------------------------------------------------------------------------- data
def stream_clips(n, seed, skip=0):
    from datasets import Audio, load_dataset
    ds = load_dataset(DATASET_ID, split="train", streaming=True)
    ds = ds.cast_column("audio", Audio(sampling_rate=SR))
    ds = ds.shuffle(seed=seed, buffer_size=2000)
    k = 0
    for row in ds:
        a = np.asarray(row["audio"]["array"], dtype=np.float32)
        if len(a) < SR or len(a) > MAX_S * SR:
            continue
        if k >= skip:
            yield k, a, row.get("reciter", ""), row.get("text", "")
        k += 1
        if k >= n:
            return


def label(a):
    device = "cuda" if torch.cuda.is_available() else "cpu"
    out = os.path.join(a.work, "shards")
    os.makedirs(out, exist_ok=True)
    done = sorted(glob.glob(os.path.join(out, "shard-*.pt")))
    start = len(done) * a.shard_size
    if start >= a.clips:
        log("labels already done:", len(done), "shards")
        return
    enc, head, fe, vocab, blank, dtype = load_teacher(device)
    json.dump({"vocab": vocab, "blank": blank}, open(os.path.join(a.work, "teacher-vocab.json"), "w", encoding="utf-8"), ensure_ascii=False)
    log("teacher on", device, "vocab", len(vocab), "blank", blank, "- starting at clip", start)
    buf, t0 = [], time.time()
    for k, audio, reciter, text in stream_clips(a.clips, a.seed, skip=start):
        lp = teacher_logp(enc, head, fe, audio, device, dtype)
        buf.append({"audio": torch.from_numpy((np.clip(audio, -1, 1) * 32767).astype(np.int16)),
                    "logp": lp.half(), "reciter": reciter, "text": text})
        if len(buf) == a.shard_size:
            idx = (k + 1) // a.shard_size - 1
            torch.save(buf, os.path.join(out, "shard-%05d.pt.tmp" % idx))
            os.replace(os.path.join(out, "shard-%05d.pt.tmp" % idx), os.path.join(out, "shard-%05d.pt" % idx))
            log("shard", idx, "saved; %.2f s per clip" % ((time.time() - t0) / a.shard_size))
            buf, t0 = [], time.time()
    if buf:
        idx = len(glob.glob(os.path.join(out, "shard-*.pt")))
        torch.save(buf, os.path.join(out, "shard-%05d.pt" % idx))
        log("last shard", idx, "saved with", len(buf), "clips")


class Shards(torch.utils.data.IterableDataset):
    def __init__(self, files, fe, seed):
        self.files, self.fe, self.seed = files, fe, seed

    def __iter__(self):
        rng = random.Random(self.seed + int(time.time()))
        files = self.files[:]
        rng.shuffle(files)
        for f in files:
            items = torch.load(f)
            rng.shuffle(items)
            for it in items:
                audio = it["audio"].float().numpy() / 32767
                mel = whisper_mel(self.fe, audio)
                yield mel, it["logp"].float()


def collate(batch):
    T = max(m.shape[1] for m, _ in batch)
    F_ = max(l.shape[0] for _, l in batch)
    mels = torch.stack([torch.full((80, T), float(m.min())) for m, _ in batch])  # pad with each clip's quietest value
    tl = torch.zeros(len(batch), F_, batch[0][1].shape[1])
    lens = torch.zeros(len(batch), dtype=torch.long)
    mlen = torch.zeros(len(batch), dtype=torch.long)
    for i, (m, l) in enumerate(batch):
        mels[i, :, : m.shape[1]] = m
        tl[i, : l.shape[0]] = l
        lens[i] = l.shape[0]
        mlen[i] = m.shape[1] // 2
    return mels, tl, lens, mlen


def train(a):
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
    sched = lambda st: min(1.0, (st + 1) / a.warmup) * max(0.05, 0.5 * (1 + math.cos(math.pi * min(1.0, st / a.steps))))
    scaler = torch.cuda.amp.GradScaler(enabled=device == "cuda")
    dl = torch.utils.data.DataLoader(Shards(train_files, fe, a.seed), batch_size=a.batch, collate_fn=collate, num_workers=2 if device == "cuda" else 0)
    model.train()
    t0 = time.time()
    while step < a.steps:
        for mels, tl, lens, mlen in dl:
            if step >= a.steps:
                break
            for g, base in zip(opt.param_groups, (a.lr, a.lr * 10)):
                g["lr"] = base * sched(step)
            mels, tl = mels.to(device), tl.to(device)
            with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=device == "cuda"):
                lp = model(mels).float()                      # [B, T', V]
            n = min(lp.shape[1], tl.shape[1])
            frames = torch.minimum(torch.minimum(lens, mlen), torch.tensor(n)).to(device)
            mask = (torch.arange(n, device=device)[None, :] < frames[:, None]).float()
            # Soft targets: the teacher's whole distribution at each frame.
            kl = (tl[:, :n].exp() * (tl[:, :n] - lp[:, :n])).sum(-1)
            kl = (kl * mask).sum() / mask.sum()
            # Hard targets: CTC on the teacher's best reading.
            targets, tlen = [], []
            for i in range(lp.shape[0]):
                ids = tl[i, : frames[i]].argmax(-1).tolist()
                seq = [x for j, x in enumerate(ids) if x != blank and (j == 0 or x != ids[j - 1])]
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
            if step % a.save_every == 0 or step == a.steps:
                torch.save({"model": model.state_dict(), "opt": opt.state_dict(), "step": step}, last + ".tmp")
                os.replace(last + ".tmp", last)
                log("checkpoint saved at step", step)
    if hold:
        evaluate(model, fe, hold, vocab, blank, device)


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
def evaluate(model, fe, files, vocab, blank, device):
    model.eval()
    e = n = 0
    for f in files:
        for it in torch.load(f)[:200]:
            mel = whisper_mel(fe, it["audio"].float().numpy() / 32767)[None].to(device)
            s = greedy(model(mel)[0].argmax(-1).tolist(), blank)
            t = greedy(it["logp"].float().argmax(-1).tolist(), blank)
            e += edits(s, t)
            n += max(1, len(t))
    log("held-out phoneme difference from the teacher: %.2f%% (%d edits in %d phonemes)" % (100.0 * e / n, e, n))
    model.train()
    return e / n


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
    json.dump({"vocab": tv["vocab"], "blank": tv["blank"], "input": "whisper log-mel [1, 80, frames] at 100 frames/s",
               "frame_ms": 20, "step": s["step"]}, open(os.path.join(out, "student-vocab.json"), "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)
    import onnxruntime as ort
    sess = ort.InferenceSession(int8, providers=["CPUExecutionProvider"])
    y = sess.run(None, {"mel": np.zeros((1, 80, 500), np.float32)})[0]
    log("exported: int8 %.1f MB, fp32 %.1f MB, test output %s" % (os.path.getsize(int8) / 1e6, os.path.getsize(fp32) / 1e6, y.shape))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("stage", choices=["label", "train", "export", "all"])
    ap.add_argument("--work", required=True)
    ap.add_argument("--clips", type=int, default=20000)
    ap.add_argument("--shard-size", type=int, default=250)
    ap.add_argument("--steps", type=int, default=12000)
    ap.add_argument("--batch", type=int, default=16)
    ap.add_argument("--lr", type=float, default=1e-4)
    ap.add_argument("--warmup", type=int, default=500)
    ap.add_argument("--ctc-weight", type=float, default=0.3)
    ap.add_argument("--save-every", type=int, default=250)
    ap.add_argument("--seed", type=int, default=7)
    ap.add_argument("--smoke", action="store_true", help="a few clips and steps, to check the code")
    a = ap.parse_args()
    if a.smoke:
        a.clips, a.shard_size, a.steps, a.batch, a.save_every, a.warmup = 6, 3, 2, 2, 1, 1
    os.makedirs(a.work, exist_ok=True)
    if a.stage in ("label", "all"):
        label(a)
    if a.stage in ("train", "all"):
        train(a)
    if a.stage in ("export", "all"):
        export(a)


if __name__ == "__main__":
    main()
