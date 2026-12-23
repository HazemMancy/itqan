"""Downloads the evaluation ayahs from cdn.islamic.network for eval.py and writes them as 16 kHz float32, in three
versions: as recorded (clean), with white noise at 15 dB SNR (noise), and as a phone might hear another voice (phone:
pitch raised about two semitones, slightly faster, 300-3400 Hz, light noise).

    python fetch.py --quran quran-uthmani.txt --variant clean --out clips   # writes clips/*.f32 and clips/list.txt
"""
import argparse
import os
import subprocess
import time
import urllib.request

import numpy as np

RECITERS = ["husary", "alafasy", "minshawi", "abdulbasitmurattal", "mahermuaiqly", "hudhaify"]
AYAHS = ["1:2", "1:5", "1:7", "2:2", "2:5", "3:8", "18:10", "20:25", "20:26", "20:27", "20:28", "36:3", "36:4", "36:5",
         "55:3", "55:4", "67:1", "67:2", "67:3", "67:5", "78:6", "78:7", "112:1", "112:4"]

ap = argparse.ArgumentParser()
ap.add_argument("--quran", required=True)
ap.add_argument("--variant", choices=["clean", "noise", "phone"], default="clean")
ap.add_argument("--out", required=True)
a = ap.parse_args()

order = {}
for i, line in enumerate(open(a.quran, encoding="utf-8")):
    s, ay, _ = line.split("|", 2)
    order[(int(s), int(ay))] = i + 1

os.makedirs(a.out, exist_ok=True)
rng = np.random.default_rng(7)
listing = []
for who in RECITERS:
    for sa in AYAHS:
        s, ay = map(int, sa.split(":"))
        n = order[(s, ay)]
        mp3 = f"/tmp/{who}-{n}.mp3"
        if not os.path.isfile(mp3):
            for kbps in (128, 192, 64):
                try:
                    urllib.request.urlretrieve(f"https://cdn.islamic.network/quran/audio/{kbps}/ar.{who}/{n}.mp3", mp3)
                    break
                except Exception:
                    time.sleep(1)
            else:
                print(f"no audio for {who} {sa}")
                continue
        filt = []
        if a.variant == "phone":
            filt = ["-af", "aresample=44100,asetrate=44100*1.12,aresample=44100,atempo=0.95,highpass=f=300,lowpass=f=3400"]
        raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", mp3, *filt, "-ac", "1", "-ar", "16000", "-f", "f32le", "-"],
                             check=True, capture_output=True).stdout
        x = np.frombuffer(raw, dtype=np.float32).copy()
        if a.variant != "clean":
            snr = 15.0 if a.variant == "noise" else 25.0
            p = float(np.mean(x ** 2)) or 1e-9
            x = x + rng.normal(0, np.sqrt(p / 10 ** (snr / 10)), len(x)).astype(np.float32)
        name = f"{who}-{s}_{ay}.f32"
        x.astype(np.float32).tofile(os.path.join(a.out, name))
        listing.append(f"{name} {s} {ay}")
open(os.path.join(a.out, "list.txt"), "w").write("\n".join(listing) + "\n")
print(len(listing), "clips")
