"""Builds the Hafs Mushaf of the app from the King Fahd Complex's own Hafs files, the way riwayat.py builds the seven
riwayat: the Complex's Word file "UthmanicHafs v22" gives every page and line of the printed Mushaf (604 pages of 15
lines), and the Complex's developer data (hafsData_v18) the page and line where each ayah starts; riwayat.build checks
the two agree on every ayah.

Usage: hafs_layout.py KFGQPC_DIR APP_ASSETS_DIR

Writes:
  mushaf/layout.txt        the 604 pages in the format of MushafLayout.kt, the words in the Complex's own text (drawn
                           with its Hafs font, uthmanic_hafs_v22.ttf); surah titles and the basmala as `S <surah>` and
                           `B`, drawn in the Complex's title font as before.
  quran/quran-kfgqpc.txt   the same words by ayah, `surah|ayah|words`, for every place the app writes an ayah.
And checks every word against the app's reading text (quran/quran-uthmani.txt, which the listening engine and the
tashkeel check use): the two must be the same word read the same way, written in two Unicode conventions (see
SAME below), except where the Complex writes as one word what the reading text splits in two (15:7 لَّوۡمَا,
27:20 مَالِيَ, 36:22 وَمَالِيَ). Any other difference stops the build."""
import os, re, sys, unicodedata
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import riwayat

# The two texts' conventions for the same marks, as (the Complex's, the reading text's) after both pass through
# skeleton(): the Complex's ۡ sukun, open tanween ٞ ٗ ٖ, final ي, يٕ, وٕ where the reading text has ْ or ۟, ٌۭ ًۭ ٍۢ,
# ى, ئ, ؤ; the reading text's tatweel; the tanween before iqlab, one mark in the Complex's (ُۢ) and two in the
# reading text's (ٌۢ), both taken as the vowel.
SAME = [('\u0640', ''), ('\u06E1', '\u0652'), ('\u06DF', '\u0652'), ('\u065E', '\u064C'), ('\u0657', '\u064B'),
        ('\u0656', '\u064D'), ('\u06ED', ''), ('\u06E2', ''), ('\u0649', '\u064A'),
        ('\u0626', '\u064A\u0655'), ('\u0624', '\u0648\u0655'),
        ('\u06EB', '\u06EC'), ('\u064C', '\u064F'), ('\u064B', '\u064E'), ('\u064D', '\u0650')]
# Marks of the Complex's Mushaf that are not letters or vowels: the pause signs, the sajda sign, the rub' al-hizb
# sign, the line over the words of a sajda (U+06E4 there), and the space ~ of the layout.
SIGNS = {chr(c) for c in range(0x06D6, 0x06DC)} | {'\u06E9', '\u06DE', '\u06E4', '~'}
# Reading signs that the Complex's Mushaf writes and the reading text has not, or writes otherwise; each read the same
# by the listening engine (a short pause, or a letter's alternative pronunciation it does not check):
# the sakt sign ۜ over 18:1 عِوَجَا, 36:52 مَرۡقَدِنَا, 69:28 مَالِيَهۡ, 75:27 مَنۡ, 83:14 بَلۡ; the seen over the
# saad of 52:37 ٱلۡمُصَۜيۡطِرُونَ (below it in the reading text); and two words of one reading with their hamza
# written otherwise (2:72 فَٱدَّٰرَٰءۡتُمۡ, 17:7 لِيَسُـُٔواْ).
KNOWN = {(18, 1, 11), (36, 52, 6), (69, 28, 4), (75, 27, 2), (83, 14, 2), (52, 37, 7), (2, 72, 4), (17, 7, 12)}
# One word of the Complex's text for two of the reading text: (surah, ayah) -> its place (from 1).
JOINED = {(15, 7): 1, (27, 20): 4, (36, 22): 1}


# The madda'd hamza after a vowelled or silent letter: أٓ in the Complex's, ـَٔا or ْٔ َا in the reading text.
MADDA = re.compile('([\u064E\u064F\u0650\u0652])\u0654\u064E\u0627')


def skeleton(w):
    for a, b in SAME:
        w = w.replace(a, b)
    w = MADDA.sub('\\1\u0623\u0653', w)
    w = ''.join(c for c in w if c not in SIGNS)
    # Last, the same marks in another order (هَنِيٓـًٔا, هَنِيٓـَٔا) put in one order.
    return unicodedata.normalize('NFD', w)


def main(qpc, assets):
    pages = []
    words = riwayat.build('hafs', qpc, 'UthmanicHafs_V22', 'UthmanicHafs v22', 'hafs', None, layout=pages)
    out = []
    for p in pages:
        rows = []
        for r in p.split('\n'):
            if r.startswith('S '):
                r = 'S ' + r.split(' ')[1]
            elif r.startswith('B '):
                r = 'B'
            rows.append(r)
        out.append('\n'.join(rows))
    by = {}
    for s, a, i, t in words:
        by.setdefault((s, a), []).append(t)
    reading = {}
    for line in open(os.path.join(assets, 'quran', 'quran-uthmani.txt'), encoding='utf-8'):
        line = line.rstrip('\n')
        if line:
            s, a, t = line.split('|', 2)
            reading[(int(s), int(a))] = t.split(' ')
    assert set(by) == set(reading) and len(by) == 6236
    bad = []
    for k, ws in by.items():
        rd = list(reading[k])
        j = JOINED.get(k)
        if j:
            rd[j - 1:j + 1] = [rd[j - 1] + rd[j]]
        if len(rd) != len(ws):
            bad.append((k, 'words', len(ws), len(rd)))
            continue
        for n, (x, y) in enumerate(zip(ws, rd), 1):
            if skeleton(x) != skeleton(y) and k + (n,) not in KNOWN:
                bad.append((k, n, x, y))
    for b in bad[:40]:
        print('DIFFERENT', b)
    assert not bad, '%d words differ from the reading text' % len(bad)
    with open(os.path.join(assets, 'mushaf', 'layout.txt'), 'w', encoding='utf-8') as f:
        f.write('\n'.join(out) + '\n')
    with open(os.path.join(assets, 'quran', 'quran-kfgqpc.txt'), 'w', encoding='utf-8') as f:
        for (s, a) in sorted(by):
            f.write('%d|%d|%s\n' % (s, a, ' '.join(by[(s, a)])))
    print('pages', len(out), 'ayahs', len(by), 'words', len(words), 'all words read as the reading text')


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
