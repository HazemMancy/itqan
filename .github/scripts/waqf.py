"""Finds where the Mushaf's pause marks (waqf signs such as the small jeem or qalla, and the sajda sign) stand in each
ayah, for the text Itqan copies and shares: the app's own Uthmani text (assets/quran/quran-uthmani.txt) has them taken
out, because the recognition engine tracks words without them. A Tanzil-based Uthmani text with the marks is compared
word by word with the app's; only where both have the same number of words, nearly all spelled the same (ignoring
tatweel), are its marks kept, by word position, so the app's words never change. Writes app/src/main/assets/quran/waqf.txt: one line per mark, `surah|ayah|word|mark`, the mark standing
after word `word` (1-based)."""
import json
import sys

MARKS = set("ۖۗۘۙۚۛۜ۩")
HIZB = "۞"
BISMILLAH = 4

ours = {}
for line in open(sys.argv[1], encoding="utf-8"):
    s, a, t = line.rstrip("\n").split("|")
    ours[(int(s), int(a))] = t.split(" ")
src = json.load(open(sys.argv[2], encoding="utf-8"))
out, report = [], []
same = differ = marks = 0


def norm(w):
    return w.replace("ـ", "").replace("﻿", "")


for su in src["data"]["surahs"]:
    for ay in su["ayahs"]:
        s, a = su["number"], ay["numberInSurah"]
        toks = [t for t in ay["text"].replace("﻿", "").split() if t]
        words, after = [], []
        for t in toks:
            if t == HIZB:
                continue
            if all(c in MARKS for c in t):
                if words:
                    after.append((len(words), t))
                continue
            words.append(t)
        mine = ours[(s, a)]
        # The source puts the basmala before the first ayah of each surah (but at-Tawbah): it isn't part of the ayah.
        if a == 1 and s not in (1, 9) and len(words) > len(mine):
            words = words[BISMILLAH:]
            after = [(i - BISMILLAH, m) for i, m in after if i > BISMILLAH]
        # The same words, or the same number of words with a few spelled differently (the source writes some hamza seats
        # and small letters in another form): the marks stand after the same words.
        alike = len(words) == len(mine) and sum(norm(x) == norm(y) for x, y in zip(words, mine)) >= 0.8 * len(mine)
        if alike:
            same += 1
            for i, m in after:
                out.append(f"{s}|{a}|{i}|{m}")
                marks += 1
        else:
            differ += 1
            if len(report) < 30:
                diffs = [(i + 1, x, y) for i, (x, y) in enumerate(zip(words, mine)) if norm(x) != norm(y)][:3]
                report.append(f"{s}:{a} words {len(words)} vs {len(mine)}: {diffs}")

open(sys.argv[3], "w", encoding="utf-8").write("\n".join(out) + "\n")
summary = f"ayahs with the same words: {same}, different: {differ}; marks kept: {marks}"
open(sys.argv[4], "w", encoding="utf-8").write(summary + "\n" + "\n".join(report) + "\n")
print(summary)
print("\n".join(report))
