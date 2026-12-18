"""Makes app/src/main/res/raw/sunrise_chime.ogg, the soft sound for the sunrise alert.

Itqan's own sound, made here from two sine notes (A5 then E6, a fifth apart) with a soft attack and a slow fade, so it
needs no licence. Mono, 44.1 kHz, peak at -14 dBFS. Run: python3 tools/sounds/make_sunrise_chime.py (needs numpy, ffmpeg).
"""
import os
import subprocess
import sys
import tempfile

import numpy as np

RATE = 44100
PEAK = 10 ** (-14 / 20)


def note(freq: float, start: float, length: float, total: float) -> np.ndarray:
    t = np.arange(int(total * RATE)) / RATE
    x = t - start
    env = np.where(x < 0, 0.0, np.minimum(x / 0.02, 1.0) * np.exp(-np.clip(x, 0, None) / (length / 4)))
    tone = np.sin(2 * np.pi * freq * x) + 0.25 * np.sin(2 * np.pi * 2 * freq * x) * np.exp(-np.clip(x, 0, None) / 0.15)
    return env * tone


def main() -> None:
    total = 1.8
    s = note(880.0, 0.0, 1.0, total) + note(1318.51, 0.28, 1.4, total)
    s = s / np.abs(s).max() * PEAK
    fade = int(0.05 * RATE)
    s[-fade:] *= np.linspace(1, 0, fade)
    root = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
    out = os.path.join(root, "app", "src", "main", "res", "raw", "sunrise_chime.ogg")
    with tempfile.TemporaryDirectory() as d:
        raw = os.path.join(d, "chime.f32")
        s.astype("<f4").tofile(raw)
        subprocess.run(
            ["ffmpeg", "-v", "error", "-y", "-f", "f32le", "-ar", str(RATE), "-ac", "1", "-i", raw,
             "-map_metadata", "-1", "-c:a", "libvorbis", "-q:a", "4", out],
            check=True,
        )
    print(out, os.path.getsize(out), "bytes", file=sys.stderr)


if __name__ == "__main__":
    main()
