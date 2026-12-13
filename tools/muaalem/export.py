"""Convert obadx/muaalem-model-v3_2 (Quran Muaalem) to a phone-sized ONNX model for Itqan's optional accurate check.

Runs on GitHub Actions (see .github/workflows/muaalem-model.yml). It uses only this repository's code plus torch,
transformers (for the Wav2Vec2-BERT encoder and, as a reference, the original feature extractor), safetensors and
onnxruntime. The quran_muaalem package itself is not used: the multilevel CTC model is the encoder followed by one
Linear head per level, and only the "phonemes" head is kept.

The exported graph takes raw 16 kHz mono audio in [-1, 1] (float32, shape [samples]) and returns phoneme
log-probabilities (float32, shape [frames, vocab]) at 50 frames per second. The SeamlessM4T filter-bank front end is
built into the graph as fixed convolutions, so the app does not need its own feature code.

Usage: python export.py --src <snapshot dir> --out <dir> --audio <dir of .f32 files> [--int4]
"""
import argparse
import json
import os
import sys
import time

import numpy as np
import torch
from torch import nn


# ---------------------------------------------------------------------------------------------------------------------
# Front end: SeamlessM4TFeatureExtractor as fixed linear layers.
# Per frame (400 samples, hop 160) the extractor does: x*32768, remove the frame mean, pre-emphasis 0.97 (first sample
# times 0.03), Povey window, 512-point real FFT, power, 80 mel filters, log with a floor, then per-bin mean/variance
# normalisation over the whole clip and a stride-2 stack to 160 values. Everything up to the FFT is linear, so it folds
# into one Conv1d with 514 output channels (real and imaginary parts of 257 bins).
# ---------------------------------------------------------------------------------------------------------------------
class Fbank(nn.Module):
    def __init__(self, window: np.ndarray, mel_filters: np.ndarray, floor: float = 1.192092955078125e-07):
        super().__init__()
        n = 400
        c = np.eye(n) - np.full((n, n), 1.0 / n)            # remove the frame mean
        p = np.eye(n)
        p[np.arange(1, n), np.arange(0, n - 1)] = -0.97      # buffer[1:] -= 0.97 * buffer[:-1]
        p[0, 0] = 1 - 0.97                                   # buffer[0] *= 1 - 0.97
        w = np.diag(window.astype(np.float64))
        k = np.arange(257)[:, None]
        t = np.arange(n)[None, :]
        ang = 2 * np.pi * k * t / 512.0
        dft = np.concatenate([np.cos(ang), -np.sin(ang)], 0)  # [514, 400]
        m = dft @ w @ p @ c * 32768.0                         # fold the int16 scaling in too
        self.frames = nn.Conv1d(1, 514, 400, stride=160, bias=False)
        self.frames.weight.data = torch.tensor(m[:, None, :], dtype=torch.float32)
        self.mel = nn.Conv1d(257, 80, 1, bias=False)
        self.mel.weight.data = torch.tensor(mel_filters.T[:, :, None], dtype=torch.float32)
        self.floor = floor
        for prm in self.parameters():
            prm.requires_grad_(False)

    def forward(self, audio):                       # audio: [samples]
        z = self.frames(audio.view(1, 1, -1))       # [1, 514, T]
        re, im = z[:, :257], z[:, 257:]
        power = re * re + im * im
        mel = self.mel(power)                       # [1, 80, T]
        logmel = torch.log(torch.clamp(mel, min=self.floor))[0].transpose(0, 1)  # [T, 80]
        mean = logmel.mean(0, keepdim=True)
        n = logmel.shape[0]
        var = ((logmel - mean) ** 2).sum(0, keepdim=True) / (n - 1)
        feats = (logmel - mean) / torch.sqrt(var + 1e-7)
        n2 = n - n % 2                               # the extractor pads an odd last frame and masks it out
        return feats[:n2].reshape(1, -1, 160)        # [1, T/2, 160]


class Muaalem(nn.Module):
    def __init__(self, fbank, encoder, head):
        super().__init__()
        self.fbank, self.encoder, self.head = fbank, encoder, head

    def forward(self, audio):
        x = self.fbank(audio)
        h = self.encoder(input_features=x).last_hidden_state
        return torch.log_softmax(self.head(h), -1)[0]   # [frames, vocab]


class FromFeatures(nn.Module):
    """Same encoder and head, fed by the original feature extractor's output (the reference)."""
    def __init__(self, encoder, head):
        super().__init__()
        self.encoder, self.head = encoder, head

    def forward(self, feats, mask=None):
        h = self.encoder(input_features=feats, attention_mask=mask).last_hidden_state
        return torch.log_softmax(self.head(h), -1)[0]


class Pointwise(nn.Module):
    """A kernel-size-1 Conv1d written as a Linear, so the quantiser treats it as a MatMul (the conformer's two
    pointwise convolutions hold about an eighth of the weights)."""
    def __init__(self, conv: nn.Conv1d):
        super().__init__()
        self.lin = nn.Linear(conv.in_channels, conv.out_channels, bias=conv.bias is not None)
        self.lin.weight.data = conv.weight.data[:, :, 0].clone()
        if conv.bias is not None:
            self.lin.bias.data = conv.bias.data.clone()

    def forward(self, x):                            # [B, C, T]
        return self.lin(x.transpose(1, 2)).transpose(1, 2)


def load(src):
    from safetensors.torch import load_file
    from transformers import Wav2Vec2BertConfig, Wav2Vec2BertModel

    cfg = json.load(open(os.path.join(src, "config.json")))
    known = Wav2Vec2BertConfig().to_dict()
    config = Wav2Vec2BertConfig(**{k: v for k, v in cfg.items() if k in known})
    state = load_file(os.path.join(src, "model.safetensors"))
    enc_state = {k[len("wav2vec2_bert."):]: v for k, v in state.items() if k.startswith("wav2vec2_bert.")}
    heads = sorted({k.split(".")[1] for k in state if k.startswith("level_to_lm_head.")})
    print("levels:", heads)
    others = sorted({k.split(".")[0] for k in state} - {"wav2vec2_bert", "level_to_lm_head"})
    print("other top-level keys:", others)
    config._attn_implementation = "eager"
    encoder = Wav2Vec2BertModel(config)
    missing, unexpected = encoder.load_state_dict(enc_state, strict=False)
    print("encoder missing:", missing, "unexpected:", unexpected)
    if [k for k in missing if "masked_spec_embed" not in k] or unexpected:
        sys.exit("encoder weights do not match")
    swapped = 0
    for mod in encoder.modules():
        for name in ("pointwise_conv1", "pointwise_conv2"):
            conv = getattr(mod, name, None)
            if isinstance(conv, nn.Conv1d) and conv.kernel_size == (1,) and conv.groups == 1:
                setattr(mod, name, Pointwise(conv))
                swapped += 1
    print("pointwise convolutions turned into Linear:", swapped)
    wt, bs = state["level_to_lm_head.phonemes.weight"], state["level_to_lm_head.phonemes.bias"]
    head = nn.Linear(wt.shape[1], wt.shape[0])
    head.weight.data, head.bias.data = wt.float(), bs.float()
    encoder.eval(); head.eval()
    print("encoder params: %.1fM, phoneme vocab %d" % (sum(p.numel() for p in encoder.parameters()) / 1e6, wt.shape[0]))
    return cfg, encoder, head


def vocab_list(src, size, cfg):
    raw = json.load(open(os.path.join(src, "vocab.json"), encoding="utf-8"))
    if isinstance(raw, dict) and "phonemes" in raw and isinstance(raw["phonemes"], dict):
        raw = raw["phonemes"]
    inv = [None] * size
    for tok, idx in raw.items():
        if isinstance(idx, int) and 0 <= idx < size:
            inv[idx] = tok
    blank = cfg.get("pad_token_id", 0)
    for name in ("[PAD]", "<pad>", "<blank>"):
        if name in raw and isinstance(raw[name], int):
            blank = raw[name]
    return inv, blank


def greedy(logp, vocab, blank):
    ids = logp.argmax(-1)
    out, prev = [], -1
    for i in ids.tolist():
        if i != prev and i != blank:
            out.append(vocab[i] if vocab[i] is not None else "?")
        prev = i
    return "".join(t if len(t) == 1 else t for t in out)


def edit(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


VOWELS = set("\u064e\u064f\u0650")


def vowels_of(seq):
    return "".join(c for c in seq if c in VOWELS)


def int4_quantize(src, dst, block, keep):
    import onnx
    from onnxruntime.quantization.matmul_nbits_quantizer import MatMulNBitsQuantizer
    model = onnx.load(src)
    try:
        q = MatMulNBitsQuantizer(model, block_size=block, is_symmetric=True, accuracy_level=4, nodes_to_exclude=keep)
    except TypeError:
        q = MatMulNBitsQuantizer(model, block, True, nodes_to_exclude=keep)
    q.process()
    q.model.save_model_to_file(dst, use_external_data_format=False)


def static_quantize(src, dst, keep, calib):
    from onnxruntime.quantization import CalibrationDataReader, QuantFormat, QuantType, quantize_static

    class Reader(CalibrationDataReader):
        def __init__(self):
            self.items = iter([{"audio": x[: 16000 * 8]} for x in calib])

        def get_next(self):
            return next(self.items, None)

    quantize_static(src, dst, Reader(), quant_format=QuantFormat.QDQ, op_types_to_quantize=["MatMul"],
                    per_channel=True, activation_type=QuantType.QInt8, weight_type=QuantType.QInt8,
                    nodes_to_exclude=keep, use_external_data_format=False,
                    extra_options={"MatMulConstBOnly": True, "ActivationSymmetric": True})


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--src", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--audio", required=True)
    ap.add_argument("--int4", action="store_true")
    ap.add_argument("--static", action="store_true")
    ap.add_argument("--trim", type=int, nargs="*", default=[])
    a = ap.parse_args()
    os.makedirs(a.out, exist_ok=True)
    torch.set_num_threads(os.cpu_count())
    report = []

    def say(s):
        print(s, flush=True)
        report.append(s)

    from transformers import AutoFeatureExtractor
    fe = AutoFeatureExtractor.from_pretrained(a.src)
    say("feature extractor: %s stride=%s window=%d mel=%s" % (type(fe).__name__, getattr(fe, "stride", None),
                                                          len(fe.window), np.asarray(fe.mel_filters).shape))
    cfg, encoder, head = load(a.src)
    vocab, blank = vocab_list(a.src, head.out_features, cfg)
    say("vocab size %d, blank id %d (%r)" % (len(vocab), blank, vocab[blank]))
    json.dump({"vocab": vocab, "blank": blank, "frame_ms": 20, "sample_rate": 16000},
              open(os.path.join(a.out, "muaalem-vocab.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)

    fbank = Fbank(np.asarray(fe.window), np.asarray(fe.mel_filters)).eval()
    model = Muaalem(fbank, encoder, head).eval()
    ref = FromFeatures(encoder, head).eval()

    clips = sorted(f for f in os.listdir(a.audio) if f.endswith(".f32"))
    audio = {f[:-4]: np.fromfile(os.path.join(a.audio, f), dtype=np.float32) for f in clips}
    say("test clips: %d" % len(audio))

    # 1) front end against the original extractor
    worst = 0.0
    with torch.no_grad():
        for name, x in list(audio.items())[:4]:
            want = fe(x, sampling_rate=16000, return_tensors="np")["input_features"][0]
            got = fbank(torch.from_numpy(x)).numpy()[0]
            k = min(len(want), len(got))
            diff = float(np.abs(want[:k] - got[:k]).max())
            worst = max(worst, diff)
            say("fbank %s: frames ref %d ours %d, max diff %.2e" % (name, len(want), len(got), diff))
    if worst > 5e-2:
        sys.exit("front end differs from the extractor by %.3f" % worst)

    # 2) torch fp32 reference phonemes
    refs = {}
    with torch.no_grad():
        for n, (name, x) in enumerate((k, v) for k, v in audio.items() if not k.startswith("calib-")):
            enc = fe(x, sampling_rate=16000, return_tensors="pt")
            lp = ref(enc["input_features"], enc.get("attention_mask"))
            refs[name] = greedy(lp, vocab, blank)
            say("ref %s: %s" % (name, refs[name]))
            if n >= 6:
                continue
            ours = greedy(model(torch.from_numpy(x)), vocab, blank)
            if ours != refs[name]:
                say("  built-in front end: %s (edits %d)" % (ours, edit(ours, refs[name])))

    # 3) export
    fp32 = os.path.join(a.out, "fp32", "muaalem.onnx")
    os.makedirs(os.path.dirname(fp32), exist_ok=True)
    dummy = torch.from_numpy(audio[clips[0][:-4]][: 16000 * 6].copy())
    t = time.time()
    with torch.no_grad():
        torch.onnx.export(model, (dummy,), fp32, input_names=["audio"], output_names=["logp"],
                          dynamic_axes={"audio": {0: "samples"}, "logp": {0: "frames"}},
                          opset_version=17, do_constant_folding=True, dynamo=False)
    say("exported fp32 in %.0f s" % (time.time() - t))

    import onnx
    from onnxruntime.quantization import QuantType, quantize_dynamic
    from onnxruntime.quantization.shape_inference import quant_pre_process

    pre = os.path.join(a.out, "fp32", "muaalem-pre.onnx")
    try:
        quant_pre_process(fp32, pre, skip_symbolic_shape=True, save_as_external_data=True)
    except Exception as e:  # pre-processing is only an optimisation
        say("pre-process skipped: %s" % e)
        pre = fp32
    names = [n.name for n in onnx.load(pre, load_external_data=False).graph.node]
    keep = [n for n in names if n.startswith("/fbank")]
    say("nodes %d, front-end nodes kept in float: %d" % (len(names), len(keep)))
    int8 = os.path.join(a.out, "muaalem-int8.onnx")
    quantize_dynamic(pre, int8, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul"],
                     nodes_to_exclude=keep, per_channel=True, extra_options={"MatMulConstBOnly": True})
    say("int8 size %.1f MB" % (os.path.getsize(int8) / 1e6))

    outs = {"int8": int8}
    if a.int4:
        for block in (32, 64, 128):
            path = os.path.join(a.out, "muaalem-int4-b%d.onnx" % block)
            try:
                int4_quantize(pre, path, block, keep)
                outs["int4-b%d" % block] = path
                say("int4 block %d size %.1f MB" % (block, os.path.getsize(path) / 1e6))
            except Exception as e:
                say("int4 block %d failed: %r" % (block, e))
    if a.static:
        path = os.path.join(a.out, "muaalem-int8-static.onnx")
        try:
            static_quantize(pre, path, keep, [audio[k] for k in sorted(audio) if k.startswith("calib-")])
            outs["int8-static"] = path
            say("int8 static size %.1f MB" % (os.path.getsize(path) / 1e6))
        except Exception as e:
            say("int8 static failed: %r" % e)

    # Fewer layers: the top encoder layers dropped (no retraining), judged in float32 first.
    test = {k: v for k, v in audio.items() if not k.startswith("calib-")}
    total_ref = sum(len(refs[k]) for k in test)
    vowels_ref = sum(len(vowels_of(refs[k])) for k in test)
    trims_ok = []
    if a.trim:
        layers = list(encoder.encoder.layers)
        for drop in a.trim:
            encoder.encoder.layers = nn.ModuleList(layers[: len(layers) - drop])
            e = ev = 0
            with torch.no_grad():
                for name, x in test.items():
                    got = greedy(model(torch.from_numpy(x)), vocab, blank)
                    e += edit(got, refs[name])
                    ev += edit(vowels_of(got), vowels_of(refs[name]))
            say("drop top %d of %d layers (float32): phoneme edits %d of %d (%.2f%%), vowel edits %d of %d (%.2f%%)" %
                (drop, len(layers), e, total_ref, 100.0 * e / total_ref, ev, vowels_ref, 100.0 * ev / vowels_ref))
            if e <= total_ref * 0.005:
                trims_ok.append(drop)
        if trims_ok:
            drop = max(trims_ok)
            encoder.encoder.layers = nn.ModuleList(layers[: len(layers) - drop])
            tp = os.path.join(a.out, "trim", "muaalem-trim.onnx")
            os.makedirs(os.path.dirname(tp), exist_ok=True)
            with torch.no_grad():
                torch.onnx.export(model, (dummy,), tp, input_names=["audio"], output_names=["logp"],
                                  dynamic_axes={"audio": {0: "samples"}, "logp": {0: "frames"}},
                                  opset_version=17, do_constant_folding=True, dynamo=False)
            for block in (32, 128):
                path = os.path.join(a.out, "muaalem-trim%d-int4-b%d.onnx" % (drop, block))
                try:
                    int4_quantize(tp, path, block, keep)
                    outs["trim%d-int4-b%d" % (drop, block)] = path
                    say("trim %d int4 block %d size %.1f MB" % (drop, block, os.path.getsize(path) / 1e6))
                except Exception as e:
                    say("trim int4 failed: %r" % e)
            path = os.path.join(a.out, "muaalem-trim%d-int8.onnx" % drop)
            quantize_dynamic(tp, path, weight_type=QuantType.QInt8, op_types_to_quantize=["MatMul"],
                             nodes_to_exclude=keep, per_channel=True, extra_options={"MatMulConstBOnly": True})
            outs["trim%d-int8" % drop] = path
            say("trim %d int8 size %.1f MB" % (drop, os.path.getsize(path) / 1e6))
        encoder.encoder.layers = nn.ModuleList(layers)

    # 4) agreement and CPU time
    import onnxruntime as ort
    rows = []
    for tag, path in [("fp32", fp32)] + list(outs.items()):
        for threads in ((2, 4) if tag in ("int8",) else (2,)):
            so = ort.SessionOptions()
            so.intra_op_num_threads = threads
            try:
                s = ort.InferenceSession(path, so, providers=["CPUExecutionProvider"])
            except Exception as e:
                say("%s: cannot load: %r" % (tag, e))
                break
            edits, vedits, secs, dur = 0, 0, 0.0, 0.0
            for name, x in test.items():
                t = time.time()
                lp = s.run(None, {"audio": x})[0]
                secs += time.time() - t
                dur += len(x) / 16000
                got = greedy(torch.from_numpy(lp), vocab, blank)
                e = edit(got, refs[name])
                edits += e
                vedits += edit(vowels_of(got), vowels_of(refs[name]))
                if threads == 2 and e and tag != "fp32":
                    say("  %s %s: %s (edits %d)" % (tag, name, got, e))
            mb = os.path.getsize(path) / 1e6 if tag != "fp32" else float("nan")
            row = "%s threads=%d: size %.0f MB, phoneme edits %d of %d (%.2f%%), vowel edits %d of %d (%.2f%%), %.2f s compute per 1 s audio" % (
                tag, threads, mb, edits, total_ref, 100.0 * edits / max(1, total_ref), vedits, vowels_ref,
                100.0 * vedits / max(1, vowels_ref), secs / dur)
            say(row)
            rows.append(row)
            del s
    say("SUMMARY")
    for r in rows:
        say(r)

    open(os.path.join(a.out, "report.txt"), "w", encoding="utf-8").write("\n".join(report) + "\n")


if __name__ == "__main__":
    main()
