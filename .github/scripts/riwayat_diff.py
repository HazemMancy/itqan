"""Word-by-word comparison of a King Fahd Complex riwaya Mushaf with the Complex's Hafs Mushaf (both Unicode texts kept
in our repository, branch "resources", folder sources/kfgqpc/qpc-fonts). Used by riwayat.py to fill each pack's diff
table, so the app can colour the words that are read differently from Hafs and show the Hafs word on a tap.

Nothing here judges a reading: a word is marked only where the two texts of the Complex differ, after taking away the
differences that are only in how the two Mushafs write the same reading (their dabt). Each rule below says why it is
only writing. See RIWAYAT-DIFF.md in the repository for the list with examples.

Kinds of difference, for a riwaya word and the Hafs word at the same place:
  L  the letters differ (a letter added, dropped or changed, hamza included), or the words do not pair one to one
  V  the letters are the same, the vowels, shadda or tanween differ
  M  the letters and vowels are the same, a reading sign differs (madd, sila, imala, tasheel, ishmam and the like)
"""
import collections, difflib, re, unicodedata as U

WASLA = 'ٱ'
# Signs that do not change the reading of the word: the pause signs (06D6-06DC), the hizb sign 06DE, the sajda sign
# 06E9, the sajda-word overline 06E4 (all 26 uses in the Hafs text are on the sajda words), tatweel, the app's own
# space mark "~", and the joiner and direction controls.
DROP = set('ۤۖۗۘۙۚۛۜ۞۩ـ~‍‏')
VOW = {'َ': 'a', 'ُ': 'u', 'ِ': 'i', 'ْ': '', 'ۡ': ''}
# tanween, in its ordinary and its "open" (ikhfa) forms
TAN = {'ً': 'AN', 'ٞ': 'AN', 'ٌ': 'UN', 'ٗ': 'UN', 'ٍ': 'IN', 'ٖ': 'IN'}
# letters that are the same letter of the written word whichever form the Mushaf prints
LETMAP = {WASLA: 'ا', 'ٰ': 'ا', 'ے': 'ي', 'ى': 'ي', 'ٔ': 'ء', 'ٕ': 'ء'}
SIGNS = set('ٜٓ۟۠ۢۥۦ۪ۭۧۨ۬')
IQLAB = {'ۢ', 'ۭ'}
SHADDA = 'ّ'


class Let:
    __slots__ = ('c', 'v', 'sh', 'm')

    def __init__(s, c):
        s.c, s.v, s.sh, s.m = c, '', False, set()


def feat(w):
    """The word's letters (each with its vowel, shadda and other signs) and its tanween."""
    w = ''.join(c for c in U.normalize('NFD', w) if c not in DROP)
    let, tan = [], set()
    for c in w:
        if c in VOW:
            if let:
                let[-1].v = VOW[c]
        elif c in TAN:
            tan.add(TAN[c])
        elif c == SHADDA:
            if let:
                let[-1].sh = True
        elif c in SIGNS:
            if not let:
                let.append(Let(''))
            let[-1].m.add(c)
        else:
            let.append(Let(c))
    return let, tan


def skel(let):
    return ''.join(LETMAP.get(x.c, x.c) for x in let)


def skeleton(w):
    return skel(feat(w)[0])


def nun_end(prev):
    if not prev:
        return False
    pl, pt = feat(prev)
    if pt:
        return True
    return bool(pl) and pl[-1].c == 'ن' and pl[-1].v == '' and not pl[-1].sh


def level(hw, xw, hprev, xprev, norms):
    """None, 'V' or 'M' for a Hafs word and a riwaya word with the same letters."""
    (a, ta), (b, tb) = feat(hw), feat(xw)
    for p, q in zip(a, b):
        # Hamzat al-wasl: its vowel, and the sign some Mushafs print on it, are not read when the word is joined to the
        # one before; the Hafs Mushaf prints the wasla sign, the others the start vowel.
        if p.c == WASLA or q.c == WASLA:
            p.v = q.v = ''
            p.m, q.m = set(), set()
    # Tanween read with iqlab: the Hafs Mushaf prints a vowel and a small meem (06E2 high, 06ED low) where the other
    # Mushafs print the tanween with the meem; both are the same tanween.
    for z, t in ((a, ta), (b, tb)):
        for x in z:
            q = x.m & IQLAB
            if q and x.v:
                t.add(x.v.upper() + 'N')
                x.v = ''
                x.m -= q
                norms['iqlab-tanween'] += 1
            elif q and t:
                x.m -= q
                norms['iqlab-mark'] += 1
    # The high and the low small meem are both the sign of iqlab.
    for p, q in zip(a, b):
        if p.m & IQLAB and q.m & IQLAB and p.m & IQLAB != q.m & IQLAB:
            p.m -= IQLAB
            q.m -= IQLAB
            norms['iqlab-high-low'] += 1
    sk = skel(a)
    # The doubled lam of the Name (الله) and of الذي، التي، الذين: the Maghribi dabt (Warsh, Qalun) leaves it bare where
    # the Hafs Mushaf prints shadda and fatha; it is read the same.
    m = re.match('^[وف]?[بكل]?ا?ل', sk)
    if m:
        for i in (m.end() - 1, m.end()):
            if i < len(a) and i < len(b) and a[i].c == 'ل':
                for p, q in ((a[i], b[i]), (b[i], a[i])):
                    if p.v == '' and not p.sh and not p.m and q.sh and q.v == 'a':
                        p.v, p.sh = q.v, True
                        norms['article-lam'] += 1
    # The small rectangular zero (06E0: a letter not read in wasl) is printed in some Mushafs only; alone it is no
    # difference in reading.
    for p, q in zip(a, b):
        if ('۠' in p.m) != ('۠' in q.m) and not ((p.m | q.m) - {'۠'}):
            p.m.discard('۠')
            q.m.discard('۠')
            norms['rect-zero'] += 1
    # Idgham of nun sakina and tanween into ي ر م ل و ن is read alike in all seven riwayat; the Madinah dabt prints no
    # shadda on the second letter after tanween, the Maghribi dabt does.
    if a and b and a[0].c in 'يرملون' and (nun_end(hprev) or nun_end(xprev)) \
            and a[0].sh != b[0].sh and a[0].v == b[0].v and a[0].m == b[0].m:
        a[0].sh = b[0].sh = False
        norms['idgham-yrmlwn'] += 1
    if [(x.v, x.sh) for x in a] != [(x.v, x.sh) for x in b] or ta != tb:
        return 'V'
    if [x.m for x in a] != [x.m for x in b]:
        return 'M'
    return None


# The opening letters of surahs (الم، حم، كهيعص...) as the Hafs Mushaf places them: (surah, aya, word).
MUQATTAAT = {(s, 1, 1) for s in (2, 3, 7, 10, 11, 12, 13, 14, 15, 19, 20, 26, 27, 28, 29, 30, 31, 32, 36, 38, 40, 41, 42,
                                 43, 44, 45, 46, 50, 68)} | {(42, 2, 1)}
IMALA = {'\u065C', '\u06EA', '\u06ED'}


def muqattaat_level(hw, xw):
    """The opening letters are read by their names in every riwaya; the Maghribi dabt (Warsh, Qalun) prints vowels,
    hamza and shadda on them that the Hafs Mushaf leaves out, for the same reading. Only an imala or taqlil sign is a
    difference in reading here."""
    a, b = feat(hw)[0], feat(xw)[0]
    ia = [sorted(x.m & IMALA) for x in a if x.m & IMALA]
    ib = [sorted(x.m & IMALA) for x in b if x.m & IMALA]
    return 'M' if ia != ib else None


def compare(hafs, riwaya):
    """hafs, riwaya: [(surah, ayah, word, text)] in Mushaf order, word counted from 1 in each ayah.
    Returns ({(surah, ayah, word): (kind, hafs text, 'surah:ayah' of the Hafs word)} keyed by the riwaya word, and the
    count of each writing rule used)."""
    norms = collections.Counter()
    H, X = collections.defaultdict(list), collections.defaultdict(list)
    for t in hafs:
        H[t[0]].append(t)
    for t in riwaya:
        X[t[0]].append(t)
    out = {}

    def put(x, kind, htoks, ref):
        k = x[:3]
        if k in out:  # already given the Hafs words this riwaya drops before it, with its own Hafs word
            return
        out[k] = (kind, ' '.join(t[3] for t in htoks), ref)

    for s in sorted(set(H) | set(X)):
        hs, xs = H[s], X[s]
        sm = difflib.SequenceMatcher(None, [skeleton(t[3]) for t in hs], [skeleton(t[3]) for t in xs], autojunk=False)
        for op, i1, i2, j1, j2 in sm.get_opcodes():
            ref = lambda i: '%d:%d' % hs[i][:2] if i < len(hs) else '%d:%d' % hs[-1][:2]
            if op == 'equal' or (op == 'replace' and i2 - i1 == j2 - j1):
                for k in range(i2 - i1):
                    i, j = i1 + k, j1 + k
                    if hs[i][:3] in MUQATTAAT:
                        if muqattaat_level(hs[i][3], xs[j][3]):
                            put(xs[j], 'M', [hs[i]], ref(i))
                        else:
                            norms['opening-letters'] += 1
                        continue
                    if op == 'replace' and skeleton(hs[i][3]) != skeleton(xs[j][3]):
                        put(xs[j], 'L', [hs[i]], ref(i))
                        continue
                    lv = level(hs[i][3], xs[j][3], hs[i - 1][3] if i else None, xs[j - 1][3] if j else None, norms)
                    if lv:
                        put(xs[j], lv, [hs[i]], ref(i))
            elif op == 'delete':
                if s == 1 and all(t[1] == 1 for t in hs[i1:i2]) and i1 == 0:
                    # Al-Fatiha: Hafs counts the basmala as its first aya, the other six riwayat read it but do not
                    # count it; it is above the surah in their Mushafs.
                    norms['fatiha-basmala'] += 1
                    continue
                if j1 < len(xs):  # words of Hafs this riwaya does not read: shown on the riwaya word that follows
                    nxt = xs[j1]
                    put(nxt, 'L', hs[i1:i2] + [hs[i2]] if i2 < len(hs) else hs[i1:i2], ref(i1))
                else:
                    put(xs[j1 - 1], 'L', hs[i1:i2], ref(i1))
            else:  # insert, or a replace of unequal length: every riwaya word gets the Hafs words of that place
                for j in range(j1, j2):
                    put(xs[j], 'L', hs[i1:i2], ref(i1))
    return out, norms
