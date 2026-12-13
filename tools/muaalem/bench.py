"""How long the Muaalem ONNX models take on windows of real recitation, per thread count.

Used to choose between the 8-bit and 4-bit files for the live accurate check: the app runs one check at a time on the
last few seconds of audio, so what matters is the time per window, on an ARM processor like a phone's.

    python bench.py --models m1.onnx m2.onnx --audio clip.f32 [clip2.f32 ...]
"""
import argparse, os, platform, time
import numpy as np
import onnxruntime as ort

ap = argparse.ArgumentParser()
ap.add_argument("--models", nargs="+", required=True)
ap.add_argument("--audio", nargs="+", required=True)
ap.add_argument("--windows", nargs="+", type=float, default=[2, 2.5, 3])
ap.add_argument("--threads", nargs="+", type=int, default=[3, 4])
ap.add_argument("--arena", nargs="+", default=["on", "off"], help="onnxruntime memory arena (the app turns it off)")
ap.add_argument("--repeat", type=int, default=3)
ap.add_argument("--out", default="bench.txt")
a = ap.parse_args()

clips = [np.fromfile(p, dtype=np.float32) for p in a.audio]
lines = [f"machine: {platform.machine()}, {os.cpu_count()} cores, onnxruntime {ort.__version__}"]
try:
    lines.append("cpu: " + next(l.split(":", 1)[1].strip() for l in open("/proc/cpuinfo") if l.lower().startswith(("model name", "cpu part"))))
except Exception:
    pass
print(lines[-1])
for m in a.models:
    size = os.path.getsize(m) / 1e6
    for th, arena in [(t, ar) for t in a.threads for ar in a.arena]:
        so = ort.SessionOptions()
        so.intra_op_num_threads = th
        so.enable_cpu_mem_arena = arena == "on"
        so.enable_mem_pattern = arena == "on"
        so.graph_optimization_level = ort.GraphOptimizationLevel.ORT_ENABLE_ALL
        t0 = time.time()
        s = ort.InferenceSession(m, so, providers=["CPUExecutionProvider"])
        load = time.time() - t0
        name = s.get_inputs()[0].name
        s.run(None, {name: np.zeros(16000, dtype=np.float32)})
        for w in a.windows:
            n = int(w * 16000)
            ts = []
            for c in clips:
                x = c[:n] if len(c) >= n else np.pad(c, (0, n - len(c)))
                for _ in range(a.repeat):
                    t0 = time.time()
                    s.run(None, {name: x})
                    ts.append(time.time() - t0)
            ts.sort()
            line = f"{os.path.basename(m)} ({size:.0f} MB) threads={th} arena {arena} window {w:.1f} s: median {ts[len(ts)//2]:.2f} s, worst {ts[-1]:.2f} s (load {load:.1f} s)"
            print(line, flush=True)
            lines.append(line)
        del s
open(a.out, "w").write("\n".join(lines) + "\n")
