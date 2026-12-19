"""Blends two student checkpoints of the same run (weights (1 - a) * A + a * B), picks the blend on the held-out shard
that neither model trained on (training/distill.py's own held-out check: clean, made harder and through a phone, the
teacher's phonemes as the answer), and exports the chosen blend for the app as distill.py's export does.

The 144-clip test is not used to choose: it only checks the one blend chosen here (tools/student/eval.py).

  python tools/student/blend.py --a ckpt-a.pt --b ckpt-b.pt --held shard.pt --vocab teacher-vocab.json --out out
"""
import argparse
import json
import os
import sys

import numpy as np
import torch

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "training"))
import distill as D  # noqa: E402


def student(vocab_size):
    """distill.Student on Whisper base's encoder, built from its shape alone (every weight comes from the checkpoint,
    loaded strictly, so a wrong shape stops here)."""
    from transformers import WhisperConfig, WhisperFeatureExtractor
    from transformers.models.whisper.modeling_whisper import WhisperEncoder
    cfg = WhisperConfig(d_model=512, encoder_layers=6, encoder_attention_heads=8, encoder_ffn_dim=2048,
                        num_mel_bins=80, max_source_positions=1500)
    cfg._attn_implementation = "eager"
    return D.Student(WhisperEncoder(cfg), vocab_size), WhisperFeatureExtractor(feature_size=80)


class Pair(torch.nn.Module):
    """Two students run side by side, their probabilities averaged (as a phone would run both)."""

    def __init__(self, a, b):
        super().__init__()
        self.a, self.b = a, b

    def forward(self, mel, lengths=None):
        x, y = self.a(mel, lengths), self.b(mel, lengths)
        n = min(x.shape[1], y.shape[1])
        return torch.logaddexp(x[:, :n], y[:, :n]) - np.log(2.0)


def mix(a, b, w):
    return {k: (a[k].float() * (1 - w) + b[k].float() * w).to(a[k].dtype) if a[k].is_floating_point() else a[k]
            for k in a}


def export(model, out, info, vocab):
    os.makedirs(out, exist_ok=True)
    fp32 = os.path.join(out, "student-fp32.onnx")
    torch.onnx.export(model, (torch.zeros(1, 80, 800),), fp32, input_names=["mel"], output_names=["logp"],
                      dynamic_axes={"mel": {2: "frames"}, "logp": {1: "steps"}}, opset_version=17, dynamo=False)
    from onnxruntime.quantization import QuantType, quantize_dynamic
    quantize_dynamic(fp32, os.path.join(out, "student-int8.onnx"), weight_type=QuantType.QInt8,
                     op_types_to_quantize=["MatMul"], per_channel=True)
    json.dump(dict(vocab, **info), open(os.path.join(out, "student-vocab.json"), "w", encoding="utf-8"),
              ensure_ascii=False, indent=1)


def main():
    p = argparse.ArgumentParser()
    p.add_argument("--a", required=True)
    p.add_argument("--b", required=True)
    p.add_argument("--held", required=True)
    p.add_argument("--vocab", required=True)
    p.add_argument("--out", required=True)
    p.add_argument("--weights", default="0,0.2,0.35,0.5,0.65,0.8,1")
    a = p.parse_args()
    torch.set_num_threads(4)
    tv = json.load(open(a.vocab, encoding="utf-8"))
    sa, sb = torch.load(a.a, map_location="cpu"), torch.load(a.b, map_location="cpu")
    print("A: step %s, B: step %s" % (sa.get("step"), sb.get("step")), flush=True)
    model, fe = student(len(tv["vocab"]))
    model.eval()
    rows = []
    with torch.no_grad():
        for w in [float(x) for x in a.weights.split(",")]:
            model.load_state_dict(mix(sa["model"], sb["model"], w), strict=True)
            r = D.evaluate(model, fe, [a.held], tv["blank"], "cpu")
            rows.append((w, r))
            print("blend %.2f: held-out difference from the teacher clean %.2f%%, harder %.2f%%, phone %.2f%%, sum %.2f"
                  % (w, r[0], r[1], r[2], sum(r)), flush=True)
    w, r = min(rows, key=lambda t: sum(t[1]))
    print("best blend: %.2f (lowest clean + harder + phone on the held-out shard)" % w, flush=True)
    ma, mb = student(len(tv["vocab"]))[0], student(len(tv["vocab"]))[0]
    ma.load_state_dict(sa["model"], strict=True)
    mb.load_state_dict(sb["model"], strict=True)
    pair = Pair(ma, mb).eval()
    with torch.no_grad():
        rp = D.evaluate(pair, fe, [a.held], tv["blank"], "cpu")
    print("pair (both run, probabilities averaged): clean %.2f%%, harder %.2f%%, phone %.2f%%, sum %.2f"
          % (rp[0], rp[1], rp[2], sum(rp)), flush=True)
    choice = "pair" if sum(rp) < sum(r) else "blend"
    print("chosen on the held-out shard:", choice, flush=True)
    model.load_state_dict(mix(sa["model"], sb["model"], w), strict=True)
    model.eval()
    info = {"input": "whisper log-mel [1, 80, frames] at 100 frames/s of the audio with 0.4 s of silence on each side "
                     "(as HarakatModel.kt), at most 3000 frames", "frame_ms": 20, "lead_ms": 400,
            "step": "blend %.2f of step %s and step %s" % (w, sa.get("step"), sb.get("step")), "held_out": r,
            "recipe": "weights (1 - %.2f) x step %s + %.2f x step %s, chosen on the held-out shard"
                      % (w, sa.get("step"), w, sb.get("step"))}
    export(model, a.out, info, {"vocab": tv["vocab"], "blank": tv["blank"], "teacher": tv.get("teacher", "")})
    with open(os.path.join(a.out, "blend-report.txt"), "w", encoding="utf-8") as f:
        for w2, r2 in rows:
            f.write("blend %.2f: clean %.2f%% harder %.2f%% phone %.2f%% sum %.2f\n" % (w2, r2[0], r2[1], r2[2], sum(r2)))
        f.write("best blend %.2f\n" % w)
        f.write("pair: clean %.2f%% harder %.2f%% phone %.2f%% sum %.2f\n" % (rp[0], rp[1], rp[2], sum(rp)))
        f.write("chosen %s\n" % choice)


if __name__ == "__main__":
    main()
