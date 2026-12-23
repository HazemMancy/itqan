"""Sort each word that a riwaya Mushaf writes differently from Hafs into the kinds of al-Ma'sarawi's colour key, by the
signs the Complex's riwaya Mushaf uses (its own explanation of the dabt at the end of each print)."""
import sqlite3, sys, collections, difflib, json, unicodedata as U
import os
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import riwayat_diff as D
HAMZA = {'ء', 'ٔ', 'ٕ', 'أ', 'إ', 'ؤ', 'ئ'}
SEAT = {'ا', 'و', 'ي', 'ى', 'ے', 'ٰ'}
DOTS = {'\u06EC', '\u06EA', '\u06ED', '\u065C'}       # the dot signs: imala/taqlil, tas-hil, ibdal (by place)
SILA = {'ۥ', 'ۦ'}
MADD = {'ٓ', 'ۤ'}
def tokens(db):
    c = sqlite3.connect(db); order = []
    for n, lay in c.execute('select n, layout from page order by n'):
        for line in lay.split('\n'):
            if line.startswith(('T ', 'C ')):
                for t in line[2:].split(' '):
                    p = t.split(':', 3)
                    if len(p) == 4 and p[2] == 'w': order.append((int(p[0]), int(p[1]), p[3]))
    cnt = collections.Counter(); idx = {}
    for i, (s, a, w) in enumerate(order):
        cnt[(s, a)] += 1; idx[(s, a, cnt[(s, a)])] = i
    return order, idx, c
def L(w):
    """The word's letters, with a hamza written on a seat (أ إ ؤ ئ, or ٔ after a letter) taken as one hamza letter that
    carries the seat's vowel and signs."""
    out = []
    for x in D.feat(w)[0]:
        if x.c in ('ٔ', 'ٕ') and out and out[-1].c in SEAT | {'ا', 'ـ'}:
            p = out[-1]; p.c = 'ء'; p.v = p.v or x.v; p.sh = p.sh or x.sh; p.m |= x.m
        elif x.c in ('أ', 'إ', 'ؤ', 'ئ'):
            x.c = 'ء'; out.append(x)
        else:
            out.append(x)
    return out
def ishamza(c): return c in HAMZA
def first_wasl(let, i): return i == 0 and let and let[0].c in ('ا', D.WASLA)
MAGHRIBI = False
def jarra(b):
    """The Maghribi sign of naql: the word starts with a bare alif carrying the moved vowel (or the madd alif after it),
    without the sign of hamzat al-wasl."""
    return bool(b) and b[0].c == 'ا' and not (b[0].m & DOTS) and (b[0].v != '' or (len(b) > 1 and b[1].c == 'ٰ'))
def tans(w):
    """The word's tanween, counting a vowel with the small meem of iqlab (ۢ) on the tanween letter as tanween."""
    let, t = D.feat(w)
    t = set(t)
    for j in tanween_letters(let):
        if 'ۢ' in let[j].m and let[j].v: t.add({'a': 'AN', 'u': 'UN', 'i': 'IN'}[let[j].v])
    return t
def tanween_letters(b):
    """The letter that carries the tanween: the last letter, or the one before a final bare alif or alif maqsura."""
    if not b: return []
    j = len(b) - 1
    if j > 0 and b[j].c in ('ا', 'ى') and b[j].v == '': j -= 1
    return [j]
def kinds(hw, xw, xnext, hnext, xprev=None):
    a, b = L(hw), L(xw)
    ca = [D.LETMAP.get(x.c, x.c) if not ishamza(x.c) else 'ء' for x in a]
    cb = [D.LETMAP.get(x.c, x.c) if not ishamza(x.c) else 'ء' for x in b]
    out = set(); why = []; receivers = set(); mk = []   # mk: (letter index in the riwaya word or 'W' for the whole word, kind)
    sm = difflib.SequenceMatcher(None, ca, cb, autojunk=False)
    pairs = []
    ops = sm.get_opcodes()
    if len(ca) == len(cb) and sum(x != y for x, y in zip(ca, cb)) <= 3:
        # same length: compare letter by letter, so a hamza and the letter written in its place stay paired
        ops = [('equal' if x == y else 'replace', i, i + 1, i, i + 1) for i, (x, y) in enumerate(zip(ca, cb))]
    muq = all(x.v == '' for x in a) and 'ٓ' in hw            # a muqatta'a: the letters' names, written without vowels
    for tag, i1, i2, j1, j2 in ops:
        if muq and tag == 'replace' and i1 == 0 and ca[0] == 'ا' and cb[0] == 'ء':
            pairs.append((0, 0)); continue               # the print writes the alif of «alif» with a hamza: dabt only
        if tag == 'equal':
            pairs += list(zip(range(i1, i2), range(j1, j2))); continue
        if tag == 'replace' and i2 - i1 == 1 and j2 - j1 == 1 and ca[i1] != 'ء':
            out.add('farsh'); why.append(f'letter:{ca[i1]}/{cb[j1]}'); mk.append((j1, 'farsh')); pairs.append((i1, j1)); continue
        ha, xb = ca[i1:i2], cb[j1:j2]
        if ha and all(c == 'ء' for c in ha):
            # the hamza of Hafs is not written as a hamza in the riwaya
            if MAGHRIBI and i1 == 0 and j1 == 0 and jarra(b):
                out.add('naql'); why.append('naql-jarra'); mk.append((0, 'naql')); continue
            k = i1 - 1
            if k >= 0 and a[k].v == '' and not a[k].sh:
                jk = next((j for i, j in reversed(pairs) if i == k), None)
                if jk is not None and b[jk].v != '' and all(x.v == '' for x in b[j1:j2]):
                    out.add('naql'); why.append('naql'); receivers.add(jk); mk.append((jk, 'naql')); mk += [(j, 'naql') for j in range(j1, j2)]; continue
            dot = next((x for x in b[j1:j2] if x.m & DOTS or (not MAGHRIBI and '\u06DF' in x.m)), None)
            if not MAGHRIBI and dot is None and not xb and j1 - 1 >= 0 and '\u06DF' in b[j1 - 1].m:
                # the Mashriqi prints' small dot of tas-hil, written after the letter before the dropped hamza
                out.add('tashil'); why.append('mashriqi-dot'); mk.append((j1 - 1, 'tashil')); continue
            if dot is not None:
                out.add('tashil' if dot.v == '' else 'ibdal'); why.append('dot-in-place-of-hamza' + ('+vowel' if dot.v else ''))
                mk += [(j, 'tashil' if dot.v == '' else 'ibdal') for j in range(j1, j2)]
            elif xb and all(c in SEAT for c in xb):
                out.add('ibdal'); why.append('hamza->' + ''.join(xb)); mk += [(j, 'ibdal') for j in range(j1, j2)]
            elif not xb:
                # the hamza is dropped with nothing in its place (isqat of one of two hamzas): usul
                out.add('usul'); why.append('hamza-dropped'); mk += [(j, 'usul') for j in (j1 - 1, j1) if 0 <= j < len(b)]
            else:
                out.add('farsh'); why.append('hamza->' + ''.join(xb)); mk.append(('W', 'farsh'))
        elif xb and all(c == 'ء' for c in xb) and not ha:
            out.add('farsh'); why.append('hamza-added'); mk.append(('W', 'farsh'))
        else:
            if ('ء' in ha or 'ء' in xb) and len(set(ha) | set(xb)) > 1:
                out.add('farsh'); why.append('mixed:' + tag + ':' + ''.join(ha) + '/' + ''.join(xb)); mk.append(('W', 'farsh')); continue
            out.add('farsh'); why.append(tag + ':' + ''.join(ha) + '/' + ''.join(xb)); mk.append(('W', 'farsh'))
    for i, j in pairs:
        p, q = a[i], b[j]
        if first_wasl(b, j) or p.c == D.WASLA:
            continue
        dm = (p.m ^ q.m)
        if dm & DOTS and q.m & DOTS:
            # a dot under a letter in place of its fatha: imala / taqlil; on a hamza seat: tas-hil / ibdal
            if False:
                pass
            else:
                out.add('imala'); why.append('dot:' + q.c); mk.append((j, 'imala'))
                if j + 1 < len(b) and b[j + 1].c in ('ا', 'ى', 'ي', 'ے', 'ٰ') and b[j + 1].v == '': mk.append((j + 1, 'imala'))
        if dm & SILA:
            if p.c == 'م' or q.c == 'م':
                why.append('silat-mim'); mk.append((j, 'grey'))      # not coloured in the book
            else:
                out.add('usul'); why.append('sila:' + q.c); mk.append((j, 'usul'))
        if dm & MADD:
            why.append('madd'); mk.append((j, 'grey'))           # not coloured in the book
        if (p.v, p.sh) != (q.v, q.sh) and j in receivers and p.v == '' and not p.sh:
            continue                                       # the letter that takes the hamza's vowel (naql)
        if (p.v, p.sh) != (q.v, q.sh):
            if q.c == 'م' and p.v == '' and q.v == 'u' and (q.m & SILA or True) and j == len(b) - 1:
                why.append('silat-mim'); mk.append((j, 'grey')); continue
            if q.m & DOTS and not (dm & DOTS) and False:
                pass
            if q.m & DOTS and p.v == 'a' and q.v == '':
                continue                                   # the dot stands for the fatha (taqlil), counted above
            if p.v == 'a' and q.v == '' and not q.sh and j + 1 < len(b) and b[j + 1].m & DOTS and b[j + 1].c in ('ا', 'ى', 'ي', 'ے', 'ٰ'):
                mk.append((j, 'imala')); continue          # the dot written after the alif stands for this letter's fatha
            out.add('vowel'); mk.append((j, 'vowel')); why.append(f'vowel:{q.c}:{p.v}{"ّ" if p.sh else ""}->{q.v}{"ّ" if q.sh else ""}')
    if 'tashil' in out:
        near = {j for j, k in mk if k == 'tashil'}
        near |= {j + 1 for j in near} | {j - 1 for j in near}
        mk[:] = [m for m in mk if not (m[1] == 'vowel' and m[0] in near and m[0] != 'W' and b[m[0]].c == 'ء')]
        why[:] = [w for w in why if not w.startswith('vowel:ء:')] if not any(m[1] == 'vowel' and m[0] != 'W' and b[m[0]].c == 'ء' for m in mk) else why
        if not any(w.startswith('vowel:') for w in why) and not any(w == 'tanween' for w in why): out.discard('vowel')
    for (i, j), (i2, j2) in zip(pairs, pairs[1:]):
        if i2 == i + 1 and j2 == j + 1 and b[j].v == '' and not a[i].sh and not b[j].sh and b[j2].sh and not a[i2].sh:
            out.add('idgham'); why.append('idgham-inside:' + b[j].c + b[j2].c); mk[:] = [m for m in mk if m[0] not in (j, j2)] + [(j, 'idgham'), (j2, 'idgham')]
            why[:] = [w for w in why if not (w.startswith('vowel:' + b[j].c + ':') or w.startswith('vowel:' + b[j2].c + ':'))]
            if not any(w.startswith('vowel:') for w in why): out.discard('vowel')
    # sakt: Hafs's small sin of sakt (06DC) that the riwaya doesn't have, or the other way
    if ('ۜ' in hw) != ('ۜ' in xw):
        out.add('sakt'); why.append('sakt'); mk.append(('W', 'sakt'))
        if all(not w.startswith(('replace', 'insert', 'delete')) or 'ۜ' in w for w in why): out.discard('farsh')
    # the letter that takes the vowel of the next word's hamza (naql): sukun in Hafs, a vowel in the riwaya, and the next
    # riwaya word starts with the jarra (bare alif with a vowel) where Hafs has a hamza
    if xnext and hnext and a and b:
        nb, na = L(xnext), L(hnext)
        ea = a[:-1] if len(a) > 1 and a[-1].c == 'ا' and a[-1].v == '' and a[-2].c == 'و' else a
        eb = b[:-1] if len(b) > 1 and b[-1].c == 'ا' and b[-1].v == '' and b[-2].c == 'و' else b
        if MAGHRIBI and nb and na and jarra(nb) and na[0].c in HAMZA and ea[-1].v == '' and eb[-1].v != '':
            if 'vowel' in out and all(w.startswith('vowel:' + eb[-1].c) or not w.startswith('vowel') for w in why):
                out.discard('vowel')
            out.add('naql'); why.append('naql-receiver'); mk[:] = [m for m in mk if m[0] != len(eb) - 1] + [(len(eb) - 1, 'naql')]
    if tans(hw) != tans(xw):
        out.add('vowel'); why.append('tanween'); mk += [(j, 'vowel') for j in tanween_letters(b)]
    if xprev and a and b and a[0].sh and not b[0].sh and a[0].c == 'م' and b[0].c == 'م':
        pb = L(xprev)
        if pb and pb[-1].c == 'م' and (pb[-1].m & SILA or pb[-1].v == 'u'):
            why[:] = [w for w in why if not w.startswith('vowel:م')] + ['silat-mim']; mk[:] = [m for m in mk if m[0] != 0] + [(0, 'grey')]
            if not any(w.startswith('vowel:') for w in why): out.discard('vowel')
    # idgham, the second word: a shadda on its first letter where Hafs has none, after a word whose last letter has no vowel
    if xprev and a and b and b[0].sh and not a[0].sh and b[0].c == a[0].c:
        pb = L(xprev)
        if pb and pb[-1].v == '' and not pb[-1].sh and not D.feat(xprev)[1]:
            if all(not w.startswith('vowel:') or w.startswith('vowel:' + b[0].c) for w in why):
                out.discard('vowel')
            out.add('idgham'); why.append('idgham-from-prev'); mk[:] = [m for m in mk if m[0] != 0] + [(0, 'idgham')]
    # idgham: the last letter loses its vowel/sukun and the next word starts with a shadda that Hafs doesn't have
    if xnext and hnext and a and b:
        na, nb = L(hnext), L(xnext)
        if nb and na and nb[0].sh and not na[0].sh and b[-1].v == '' :
            out.discard('vowel'); out.add('idgham'); why.append('idgham-into-next'); mk[:] = [m for m in mk if m[0] != len(b) - 1] + [(len(b) - 1, 'idgham')]
    return out, why, mk
# Words whose Hafs counterpart is not one word at the same place, settled by hand (each checked against the Hafs
# Mushaf and the reading): ('hafs', the Hafs word to compare with) or ('kind', kind for the whole word, why).
OVERRIDE = {}
for r in ('warsh',):
    OVERRIDE[(r, 4, 57, 1)] = ('hafs', 'إِنَّ'); OVERRIDE[(r, 4, 57, 2)] = ('hafs', 'ٱللَّهَ')
    OVERRIDE[(r, 4, 57, 3)] = ('hafs', 'يَأۡمُرُكُمۡ'); OVERRIDE[(r, 4, 57, 5)] = ('hafs', 'تُؤَدُّواْ')
    OVERRIDE[(r, 4, 57, 6)] = ('hafs', 'ٱلۡأَمَٰنَٰتِ')
for r in ('warsh', 'qalun', 'duri', 'susi', 'bazzi', 'qunbul'):
    OVERRIDE[(r, 40, 26, 13)] = ('kind', 'farsh', 'أو أن / وأن')
for r in ('warsh', 'qalun'):
    OVERRIDE[(r, 57, 23, 10)] = ('kind', 'farsh', 'هو الغني / الغني')
for r in ('warsh', 'qalun', 'duri', 'susi'):
    OVERRIDE[(r, 72, 16, 1)] = ('kind', 'none', 'وألو written as وأن لو: the same reading')
    OVERRIDE[(r, 72, 16, 2)] = ('kind', 'none', 'وألو written as وأن لو: the same reading')
for r in ('duri', 'susi'):
    OVERRIDE[(r, 73, 20, 21)] = ('kind', 'none', 'أن لن written as ألن: the same reading')
for r in ('bazzi', 'qunbul'):
    OVERRIDE[(r, 9, 101, 18)] = ('kind', 'farsh', 'من added: تجري من تحتها')
    OVERRIDE[(r, 75, 1, 1)] = ('kind', 'farsh', 'لا أقسم / لأقسم')
    OVERRIDE[(r, 72, 16, 5)] = ('hafs', 'لَأَسۡقَيۡنَٰهُم'); OVERRIDE[(r, 72, 16, 6)] = ('hafs', 'مَّآءً')
PRI = ['naql', 'imala', 'ibdal', 'idgham', 'tashil', 'usul', 'farsh', 'vowel']
RESULT = {}
for db in (sys.argv[1:] if __name__ == '__main__' else DBS):
    MAGHRIBI = any(r in db for r in ('warsh', 'qalun'))
    order, idx, c = tokens(db)
    rows = c.execute('select * from diff').fetchall()
    diffpos = {(s, a, w): hw for s, a, w, k, hw, ref in rows}
    pos_of = {v: k for k, v in idx.items()}
    tally = collections.Counter(); ex = collections.defaultdict(list)
    for s, a, w, k, hw, ref in rows:
        i = idx.get((s, a, w))
        if i is None: continue
        xw = order[i][2]
        xn = order[i + 1][2] if i + 1 < len(order) else None
        hn = diffpos.get(pos_of[i + 1], xn) if i + 1 < len(order) else None
        xp = order[i - 1][2] if i > 0 else None
        ov = OVERRIDE.get((db.split('riwayat-')[1].split('-')[0], s, a, w))
        if ov is not None and ov[0] == 'hafs':
            hw = ov[1]
        if ov is not None and ov[0] == 'kind':
            ks, why, mk = {ov[1]}, ['override:' + ov[2]], ([('W', ov[1])] if ov[1] != 'none' else [])
        elif not hw or ' ' in hw.strip():
            ks, why, mk = {'unsure'}, ['hafs-not-one-word'], [('W', 'unsure')]
        else:
            ks, why, mk = kinds(hw, xw, xn, hn, xp)
        key = '+'.join(sorted(ks)) or ('NONE:' + ','.join(sorted(set(x.split(':')[0] for x in why))))
        tally[key] += 1
        RESULT[(db, s, a, w)] = (k, sorted(ks), why, hw, xw, mk)
        if len(ex[key]) < 4: ex[key].append(f'{s}:{a}:{w} {hw}->{xw} [{";".join(why)}]')
    print('==', db.split('/')[-1], len(rows))
    for key, n in tally.most_common(30): print(f'{n:6} {key}\n         ' + '\n         '.join(ex[key][:3]))
