"""Holds the Quran in the adhkar (quran-passages.tsv) against the app's own Hafs text, letter by letter and mark by mark.

The adhkar are in ordinary spelling and the Mushaf in the Uthmani rasm, so each word is first read into what is said:
its consonants, each with its haraka, tanween or sukun and its shadda. Spelling alone (السماوات and ٱلسَّمَٰوَٰتِ, the pause
marks, the madd sign, the two writings of tanween) then falls away, and what is left is a difference in a letter or a mark.
A sukun written where the Mushaf leaves the letter bare for idgham or ikhfa («مِنْ شَرِّ» and «مِن شَرِّ»), and the shadda the
Mushaf puts on the next word's first letter for idgham, are ways of writing too, not differences.

    python3 tools/adhkar/quran.py            lists every difference; fails when there is one
"""
import json
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets")
FATHA, DAMMA, KASRA, SHADDA, SUKUN = "\u064e", "\u064f", "\u0650", "\u0651", "\u0652"
SAID = {FATHA: "a", DAMMA: "u", KASRA: "i", SUKUN: "-", "\u06e1": "-",
        "\u064b": "an", "\u064c": "un", "\u064d": "in", "\u0657": "an", "\u065e": "un", "\u0656": "in"}
LETTER = re.compile("[\u0621-\u063a\u0641-\u064a\u0671]")
WORD = re.compile("[\u0621-\u065f\u0670\u0671\u06d6-\u06ed]+")


def words(text):
    """The words of a text, each with its place. The vocative «يا أيها» is one word, as the Mushaf writes it."""
    joined = re.sub("(ي\u064eا) (?=أ\u064eي[\u0651\u064f]+ه)", "\\1\u0640", text)
    return [(m.group(), m.start(), m.end()) for m in WORD.finditer(joined) if LETTER.search(m.group())]


def said(word):
    """[consonant, haraka or None, shadda] for each consonant of a word."""
    w = re.sub("[\u0640~]([\u064b-\u0653]*)\u0654", "ء\\1", word)                       # a hamza on the line
    w = w.replace("\u0640", "")
    w = w.replace("أ\u0653", "آ").replace("\u0653", "")
    w = re.sub("\u064eآ(?=[ءأإئؤ]|$)", "\u064eا", w)                                      # the madd sign: «وَمَآ», «شَعَآئِرِ»
    w = re.sub("ٱل(?=\u0651?\u064e\u0651?ي\u06e1ل)", "ٱلل", w)                           # ٱلَّيۡل, one lam in the Mushaf
    w = re.sub("^أُو[\u0652\u06e1](?=ل)", "أُو", w)                                       # the silent waw of أولئك
    w = re.sub("^((?:[وفب]|ل[\u0651]?)[\u064b-\u0652]*)أُو[\u0652\u06e1](?=ل)", "\\1أُو", w)
    w = re.sub("وا[\u0652]?$", "و", w) if re.search("وا[\u0652]?$", w) else w               # the silent alif after waw
    # A mark typed on a long alif belongs to the letter it lengthens: «لاَ», «كُفُواً», «إِلاَّ».
    w = re.sub("([\u0621-\u064a])([اى])([\u064b-\u064e\u0651]+)", "\\1\\3\\2", w)
    units = []
    for ch in w:
        if LETTER.match(ch):
            units.append([ch, None, False, False])
        elif units:
            u = units[-1]
            if ch in SAID:
                u[1] = SAID[ch] if u[1] is None else u[1] + "+" + SAID[ch]
            elif ch == SHADDA:
                u[2] = True
            elif ch == "\u0670":
                u[3] = True
            elif ch == "\u06e2" and u[1] in ("a", "u", "i"):
                u[1] += "n"                                                                # tanween before ba
    out = []
    for c, v, s, dagger in units:
        before = out[-1] if out else None
        if c in "أإؤئء":
            out.append(["ء", v, s])
        elif c == "آ":
            out.append(["ء", "a", s])
        elif c in "اٱى":
            if v and v != "-":                      # a second mark on the letter before it: «حَنِيفَاً», «عَلَىَ»
                if before:
                    before[1] = f"{before[1]}+{v}"
                else:
                    out.append([c, v, s])
            elif before and s:
                before[2] = True
        elif c in "وي" and v is None and not s and before and (dagger or before[1] in (None, "u" if c == "و" else "i")):
            pass                                                                           # a long vowel, or الصلوٰة
        else:
            out.append(["ه" if c == "ة" else c, v, s])
    return out


def letters(word):
    return "".join(c for c, _, _ in said(word))


def differences(ours, mushaf):
    a, q = said(ours), said(mushaf)
    if [x[0] for x in a] != [x[0] for x in q]:
        return ["letters"]
    out = []
    for i, (x, y) in enumerate(zip(a, q)):
        if x[1] != y[1] and not (y[1] is None and x[1] == "-"):
            out.append(f"{x[0]}: {x[1]} for {y[1]}")
        if x[2] != y[2] and i > 0 and not (y[2] and q[i - 1][1] is None and a[i - 1][1] == "-"):
            out.append(f"{x[0]}: shadda {x[2]} for {y[2]}")
    return out


def mushaf():
    ayahs = {}
    for line in open(os.path.join(ASSETS, "quran", "quran-kfgqpc.txt"), encoding="utf-8"):
        if line.strip():
            s, a, text = line.rstrip("\n").split("|", 2)
            ayahs[(int(s), int(a))] = [w for w in text.split() if LETTER.search(w)]
    return ayahs


def passages():
    for line in open(os.path.join(HERE, "quran-passages.tsv"), encoding="utf-8"):
        if line.strip() and not line.startswith("#"):
            chapter, item, ayahs, n = line.rstrip("\n").split("\t")
            s, a = ayahs.split(":")
            first, _, last = a.partition("-")
            yield chapter, int(item), int(s), range(int(first), int(last or first) + 1), int(n or 0)


def compare(data):
    """(chapter, item, words found, [(our word, place, ayah, the Mushaf's word, differences)]) for each passage."""
    texts = {(c["id"], i): x["text"] for g in data["groups"] for c in g["categories"] for i, x in enumerate(c["items"])}
    quran, after = mushaf(), {}
    for chapter, item, surah, ayahs, n in passages():
        ours = words(texts[(chapter, item)])
        theirs = [(f"{surah}:{a}", w) for a in ayahs for w in quran[(surah, a)]]
        n = n or len(theirs)
        la, lq = [letters(w[0]) for w in ours], [letters(w) for _, w in theirs]
        places = [(h, k) for h in range(len(lq) - n + 1) for k in range(after.get((chapter, item), 0), len(la) - n + 1)
                  if la[k:k + n] == lq[h:h + n]]
        if not places:
            yield chapter, item, surah, ayahs, 0, []
            continue
        h, k = min(places, key=lambda p: (-p[0], p[1]))
        after[(chapter, item)] = k + n
        found = [(ours[k + i][0], ours[k + i][1], *theirs[h + i], differences(ours[k + i][0], theirs[h + i][1])) for i in range(n)]
        yield chapter, item, surah, ayahs, n, found


if __name__ == "__main__":
    total = bad = 0
    for chapter, item, surah, ayahs, n, found in compare(json.load(open(sys.argv[1] if len(sys.argv) > 1 else os.path.join(ASSETS, "adhkar", "adhkar.json"), encoding="utf-8"))):
        if not n:
            bad += 1
            print(f"{chapter} {item}: {surah}:{ayahs[0]}-{ayahs[-1]} not found with the Mushaf's letters")
        total += n
        for ours, _, ayah, theirs, d in found:
            if d:
                bad += 1
                print(f"{chapter} {item}\t{ayah}\t{ours}\t{theirs}\t{'; '.join(d)}")
    print(f"{total} words of the Quran compared, {bad} differences")
    sys.exit(1 if bad else 0)
