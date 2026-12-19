"""Tilawa v3's listening model (the one the app uses to follow the reciter), run in Python the way a streaming
Zipformer runs: 80 Kaldi filterbanks, 45 frames in, 32 frames on, the model's memory carried from piece to piece.
Model and settings from our copy on the "resources" branch (tilawa/v3/models/<id>/1/, CC BY 4.0).

    lp = Listener("model.onnx", "manifest.json").logp(audio)   # [frames of 40 ms, 38], log-probabilities
"""
import json

import numpy as np
import onnxruntime as ort


class Listener:
    def __init__(self, model, manifest, threads=2, scale=1.0):
        self.m = json.load(open(manifest, encoding="utf-8"))
        so = ort.SessionOptions()
        so.intra_op_num_threads = threads
        self.sess = ort.InferenceSession(model, so, providers=["CPUExecutionProvider"])
        self.inputs = self.sess.get_inputs()
        self.out_names = [o.name for o in self.sess.get_outputs()]
        self.symbols = self.m["symbols"]
        self.scale = scale

    def fbank(self, audio):
        import kaldi_native_fbank as knf
        f = self.m["fbank"]
        o = knf.FbankOptions()
        o.frame_opts.samp_freq = 16000
        o.frame_opts.dither = 0.0
        o.frame_opts.snip_edges = bool(f.get("snipEdges", True))
        o.frame_opts.frame_length_ms = float(f.get("frameLengthMs", 25))
        o.frame_opts.frame_shift_ms = float(f.get("frameShiftMs", 10))
        o.mel_opts.num_bins = int(f.get("mels", 80))
        o.mel_opts.high_freq = float(f.get("highFreq", -400))
        fb = knf.OnlineFbank(o)
        fb.accept_waveform(16000, (np.asarray(audio, np.float32) * self.scale).tolist())
        fb.input_finished()
        return np.array([fb.get_frame(i) for i in range(fb.num_frames_ready)], np.float32).reshape(-1, o.mel_opts.num_bins)

    def logp(self, audio, head="log_probs"):
        feats = self.fbank(audio)
        win, shift = int(self.m["window"]), int(self.m["shift"])
        pad = float(self.m["fbank"].get("padValue", -23.0259))
        n = max(1, int(np.ceil(max(0, len(feats) - win + shift) / shift)) + 1)
        need = (n - 1) * shift + win
        feats = np.concatenate([feats, np.full((max(0, need - len(feats)), feats.shape[1]), pad, np.float32)])
        state = {}
        for i in self.inputs[1:]:
            shape = [d if isinstance(d, int) else 1 for d in i.shape]
            state[i.name] = np.zeros(shape, np.int64 if "int64" in i.type else np.float32)
        k = self.out_names.index(head)
        out = []
        for c in range(n):
            feeds = {"x": feats[None, c * shift: c * shift + win]}
            feeds.update(state)
            res = self.sess.run(None, feeds)
            out.append(res[k][0])
            for name, val in zip(self.out_names, res):
                if name.startswith("new_"):
                    state[name[4:]] = val
        return np.concatenate(out, 0)
