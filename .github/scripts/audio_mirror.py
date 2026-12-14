#!/usr/bin/env python3
"""Packs one reciter's per-ayah MP3 files into this repository's own copy.

Input: a folder holding one file per ayah, named SSSAAA.mp3 (surah and ayah, three digits each), all 6236 ayahs.
Output, in the out folder:
  SSS.mp3        for each surah, its ayah files joined end to end, unchanged (the app reads one ayah with a byte range)
  index-v1.txt   one line per ayah in Mushaf order: "surah ayah length sha256" (the app ships a copy of it, so every
                 ayah it downloads is checked against the SHA-256 of the file we copied)
Usage: audio_mirror.py IN_DIR OUT_DIR
"""
import hashlib, os, sys

# Ayahs per surah (Hafs, 6236 in all).
COUNTS = [7,286,200,176,120,165,206,75,129,109,123,111,43,52,99,128,111,110,98,135,112,78,118,64,77,227,93,88,69,60,34,
          30,73,54,45,83,182,88,75,85,54,53,89,59,37,35,38,29,18,45,60,49,62,55,78,96,29,22,24,13,14,11,11,18,12,12,30,52,
          52,44,28,28,20,56,40,31,50,40,46,42,29,19,36,25,22,17,19,26,30,20,15,21,11,8,8,19,5,8,8,11,11,8,3,9,5,4,7,3,6,3,
          5,4,5,6]
assert len(COUNTS) == 114 and sum(COUNTS) == 6236

def main(src, out):
    os.makedirs(out, exist_ok=True)
    lines, total = [], 0
    for s, n in enumerate(COUNTS, 1):
        with open(os.path.join(out, "%03d.mp3" % s), "wb") as joined:
            for a in range(1, n + 1):
                with open(os.path.join(src, "%03d%03d.mp3" % (s, a)), "rb") as f:
                    b = f.read()
                if len(b) < 1000 or not (b[:3] == b"ID3" or (b[0] == 0xFF and b[1] & 0xE0 == 0xE0)):
                    sys.exit("not an MP3: %03d%03d (%d bytes)" % (s, a, len(b)))
                joined.write(b)
                lines.append("%d %d %d %s" % (s, a, len(b), hashlib.sha256(b).hexdigest()))
                total += len(b)
    with open(os.path.join(out, "index-v1.txt"), "w") as f:
        f.write("\n".join(lines) + "\n")
    print("ayahs", len(lines), "bytes", total)

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
