#!/usr/bin/env python3
"""Mushaf audit v5 (Dec 23 2026, before 1.14.0): what users get, letter by letter, against the KFGQPC Word files and
developer data. Independent of the build scripts: reads the packs (sqlite) and the app's Hafs assets, and the Complex's
files straight from word/document.xml and the JSON.

  audit.py PACKDIR SRCDIR APPDIR FIXES OUT.json
"""
import glob, hashlib, os, sys, json, sqlite3, difflib, re, unicodedata, collections
sys.path.insert(0, __file__.rsplit('/', 1)[0])
import docx

PACKDIR, SRCDIR, APPDIR, FIXES, OUT = sys.argv[1:6]
# The Complex's files by name, anywhere under SRCDIR (the resources branch's sources/kfgqpc, or a flat copy of it).
_SRC = {}
for _f in sorted(glob.glob(f'{SRCDIR}/**/*', recursive=True)):
    if os.path.isfile(_f):
        _SRC.setdefault(os.path.basename(_f), _f)
def SRC(name):
    return _SRC[name]
NB = '\xa0'
RIW = {  # id: (pack file, Word file, data file, ayahs)
    'shuba': ('riwayat-shuba-v4.db', 'UthmanicShuba V20.docx', 'ShoubaData08.json'),
    'warsh': ('riwayat-warsh-v4.db', 'UthmanicWarsh V21.docx', 'warshData_v10.json'),
    'qalun': ('riwayat-qalun-v4.db', 'UthmanicQaloun V21.docx', 'QaloonData_v10.json'),
    'bazzi': ('riwayat-bazzi-v2.db', 'UthmanicBazzi V20.docx', 'BazziData_v07.json'),
    'qunbul': ('riwayat-qunbul-v2.db', 'UthmanicQunbul V20.docx', 'QumbulData_v07.json'),
    'duri': ('riwayat-duri-v4.db', 'UthmanicDouri V20.docx', 'DooriData_v09.json'),
    'susi': ('riwayat-susi-v5.db', 'UthmanicSousi V20.docx', 'SoosiData09.json'),
}

def layout_pages(text_by_page):
    """[(page, [(kind, rest)] * 15)] from the app's layout text (P n, S, B, C/T, E lines)."""
    out = {}
    for n, layout in text_by_page:
        lines = layout.split('\n')
        assert lines[0] == f'P{n}', (n, lines[0])
        out[n] = [(l[0], l[2:] if len(l) > 1 else '') for l in lines[1:]]
    return out

TOKRE = re.compile(r'(\d+):(\d+):([wm]):(.*)')

def tokens(rest):
    out = []
    for t in rest.split(' '):
        m = TOKRE.fullmatch(t)
        assert m, t
        out.append((int(m[1]), int(m[2]), m[3], m[4]))
    return out

def line_text(kind, rest, hafs=False):
    if kind in 'CT':
        s = []
        for su, a, k, x in tokens(rest):
            s.append((NB if k == 'm' else ' ') + x)
        return ''.join(s)[1:]
    if kind == 'S':
        return rest.split(' ', 1)[1] if ' ' in rest else rest
    return rest

def word_ids(kind, rest):
    """surah:ayah:n for each token of a text line, n counted per ayah from 1 for words, 'm' for the number."""
    return [(su, a, k, x) for su, a, k, x in tokens(rest)] if kind in 'CT' else []

WS = re.compile(r'[ \xa0~]+')

def norm_space(x):
    """Spacing only: the pack's "~" (the rub' sign's joiner), NBSP before an ayah number and runs of spaces become one space."""
    return re.sub(r' ?([٠-٩]+)', r' \1', WS.sub(' ', x)).strip()

def classify(a, b):
    """'same', 'spacing' (only the width or kind of space differs), 'mark-order' (the same marks on each letter, stored in
    another order: canonically equivalent), or 'text' (a letter, haraka, mark or word division differs)."""
    if a == b:
        return 'same'
    a2, b2 = norm_space(a), norm_space(b)
    if a2 == b2:
        return 'spacing'
    if unicodedata.normalize('NFD', a2) == unicodedata.normalize('NFD', b2):
        return 'mark-order'
    return 'text'

def word_diffs(a, b):
    """The words that differ between two lines or ayahs (after spacing), with what differs in them."""
    at, bt = norm_space(a).split(' '), norm_space(b).split(' ')
    out = []
    for op, i1, i2, j1, j2 in difflib.SequenceMatcher(None, at, bt, autojunk=False).get_opcodes():
        if op == 'equal':
            continue
        x, y = ' '.join(at[i1:i2]), ' '.join(bt[j1:j2])
        c = classify(x, y)
        if c == 'mark-order':
            continue
        out.append({'at_word': i1 + 1, 'a': x, 'b': y, 'kinds': char_kinds(x, y)})
    return out

def char_kinds(a, b):
    """What differs between two strings, char by char: letters, harakat, waqf/dabt marks, other."""
    kinds = collections.Counter()
    for op, i1, i2, j1, j2 in difflib.SequenceMatcher(None, a, b, autojunk=False).get_opcodes():
        if op == 'equal':
            continue
        for ch in a[i1:i2] + b[j1:j2]:
            cat = unicodedata.category(ch)
            o = ord(ch)
            if 0x6D6 <= o <= 0x6DC or 0x6DE <= o <= 0x6ED or o in (0x8F0, 0x8F1, 0x8F2) or 0x8D3 <= o <= 0x8FF:
                kinds['mark'] += 1
            elif 0x64B <= o <= 0x65F or o == 0x670:
                kinds['haraka'] += 1
            elif cat.startswith('L'):
                kinds['letter'] += 1
            elif ch in ' ' + NB:
                kinds['space'] += 1
            else:
                kinds['other:%04X' % o] += 1
    return dict(kinds)

SRC_FONTS = {hashlib.sha256(open(f, 'rb').read()).hexdigest(): os.path.basename(f) for f in _SRC.values() if f.endswith('.ttf')}
HAFS_TEXT = {}
for _l in open(f'{APPDIR}/assets/quran/quran-kfgqpc.txt', encoding='utf-8'):
    if _l.strip() and not _l.startswith('#'):
        _s, _a, _t = _l.rstrip('\n').split('|', 2); HAFS_TEXT[f'{_s}:{_a}'] = _t.replace('~', ' ')

def new_counts():
    return {'same': 0, 'spacing': 0, 'mark-order': 0, 'text': 0}

def read_pack_pages(pages):
    """Ayah words, numbers and places (start page and line, end page and line; lines 1..15 over all lines) of a layout."""
    ayah_words = collections.defaultdict(list); ayah_num = {}; ayah_pos = {}; ayah_ids = collections.defaultdict(list)
    for n in range(1, 605):
        for li, (k, r) in enumerate(pages[n], 1):
            for su, a, t, x in word_ids(k, r):
                key = (su, a)
                if key not in ayah_pos:
                    ayah_pos[key] = [n, li, n, li]
                ayah_pos[key][2:] = [n, li]
                if t == 'w':
                    ayah_words[key].append(x)
                else:
                    ayah_num[key] = x
    return ayah_words, ayah_num, ayah_pos

def against_word(pages, word, res, hafs=False):
    """Every line of every page against the Word file's line."""
    c = new_counts(); diffs = []
    for n in range(1, 605):
        mine = [(k, r) for k, r in pages[n] if k != 'E']
        theirs = [l for l in word[n - 1] if l != '']
        if len(mine) != len(theirs):
            diffs.append({'page': n, 'what': f'{len(mine)} lines vs {len(theirs)} in the Word file'})
        for i, ((k, r), t) in enumerate(zip(mine, theirs), 1):
            if hafs and k == 'S':
                ok = t.startswith('سُورَةُ'); c['same' if ok else 'text'] += 1
                if not ok: diffs.append({'page': n, 'line': i, 'a': 'surah title', 'b': t})
                continue
            if hafs and k == 'B':
                c['same'] += 1; res.setdefault('basmala_lines', []).append((n, i, t)); continue
            m = line_text(k, r)
            res['chars'] += len(m)
            cl = classify(m, t); c[cl] += 1
            if cl == 'text':
                ids = word_ids(k, r)
                for d in word_diffs(m, t):
                    w = d['at_word'] - 1
                    words = [x for x in ids]
                    d['ayah'] = '%d:%d' % words[min(w, len(words) - 1)][:2] if words else k
                    d.update(page=n, line=i); diffs.append(d)
    res['lines_vs_word'] = c; res['diffs_vs_word'] = diffs

def against_data(ayah_words, ayah_num, ayah_pos, data, res, sura='sura_no', hafs=False):
    c = new_counts(); diffs = []; pos = []; seen = set()
    for d in data:
        key = (d[sura], d['aya_no']); seen.add(key)
        if key not in ayah_words:
            diffs.append({'ayah': '%d:%d' % key, 'what': 'not in the app'}); continue
        mine = ' '.join(ayah_words[key]) + NB + ayah_num[key]
        theirs = d['aya_text']
        cl = classify(mine, theirs); c[cl] += 1
        if cl == 'text':
            for x in word_diffs(mine, theirs):
                x['ayah'] = '%d:%d' % key; diffs.append(x)
        p1, l1, p2, l2 = ayah_pos[key]
        pg = str(d['page']).split('-')
        want = (int(pg[0]), int(d['line_start']), int(pg[-1]), int(d['line_end']))
        got = (p1, l1, p2, l2)
        if (got if not hafs else got[:1]) != (want if not hafs else want[:1]):
            pos.append({'ayah': '%d:%d' % key, 'app': got, 'data': want})
    for key in ayah_words:
        if key not in seen:
            diffs.append({'ayah': '%d:%d' % key, 'what': 'not in the data'})
    res['ayahs_vs_data'] = c; res['diffs_vs_data'] = diffs; res['pos_vs_data'] = pos

def audit_riwaya(rid, packf, docf, dataf, fixes):
    db = sqlite3.connect(f'{PACKDIR}/{packf}')
    pages = layout_pages(db.execute('select n, layout from page order by n'))
    assert sorted(pages) == list(range(1, 605)) and all(len(pages[n]) == 15 for n in pages), rid
    res = {'riwaya': rid, 'pack': packf, 'pages': len(pages), 'chars': 0}
    against_word(pages, docx.pages(SRC(docf)), res)
    aw, an, ap = read_pack_pages(pages)
    res['ayahs'] = len(aw); res['words'] = sum(len(v) for v in aw.values())
    against_data(aw, an, ap, json.load(open(SRC(dataf), encoding='utf-8')), res)
    # The fonts the pack carries must be the Complex's own files, byte for byte.
    res['fonts'] = {name: SRC_FONTS.get(hashlib.sha256(data).hexdigest(), 'NOT A KFGQPC FILE') for name, data in db.execute('select name, data from font')}
    # The Hafs reading shown on a word's card must stand in the Hafs ayah it names.
    bad = []
    for su, a, w, k, h, ref in db.execute('select surah, ayah, word, kind, hafs, hafs_ref from diff'):
        if h and not any(h.replace('~', ' ') in HAFS_TEXT.get(r.strip(), '') for r in (ref or '').split(',')):
            bad.append({'word': f'{su}:{a}:{w}', 'hafs': h, 'ref': ref})
    res['diff_rows'] = db.execute('select count(*) from diff').fetchone()[0]; res['diff_hafs_not_found'] = bad
    # The printed words (v4): every row is written as printed; every text difference from the Word file is one of them.
    res['fixes'] = []
    unexplained = []
    for d in res['diffs_vs_word']:
        if 'what' in d:
            unexplained.append(d); continue
        hit = [f for f in fixes if '%s:%s' % (f['surah'], f['ayah']) == d['ayah'] and norm_space(f['corrected_text']) == d['a'] and norm_space(f['complex_text']) == d['b']]
        (res['fixes'].append({**d, 'proof': hit[0]['proof']}) if hit else unexplained.append(d))
    res['unexplained_vs_word'] = unexplained
    res['fixes_not_found'] = [f for f in fixes if not any(x['ayah'] == '%s:%s' % (f['surah'], f['ayah']) and x['a'] == norm_space(f['corrected_text']) for x in res['fixes'])]
    return res

def audit_hafs():
    lay = open(f'{APPDIR}/assets/mushaf/layout.txt', encoding='utf-8').read().strip('\n').split('\n')
    pages, cur = {}, None
    for l in lay:
        if l.startswith('P'):
            cur = int(l[1:]); pages[cur] = []
        else:
            pages[cur].append((l[0], l[2:] if len(l) > 1 else ''))
    assert sorted(pages) == list(range(1, 605)) and all(len(pages[n]) == 15 for n in pages)
    res = {'riwaya': 'hafs', 'pack': 'assets/mushaf/layout.txt', 'pages': len(pages), 'chars': 0}
    against_word(pages, docx.pages(SRC('UthmanicHafs v22.docx')), res, hafs=True)
    aw, an, ap = read_pack_pages(pages)
    res['ayahs'] = len(aw); res['words'] = sum(len(v) for v in aw.values())
    # The written text (search, tasmee', ayah of the day) must be the Mushaf's own words.
    tf = []
    for l in open(f'{APPDIR}/assets/quran/quran-kfgqpc.txt', encoding='utf-8'):
        if not l.strip() or l.startswith('#'):
            continue
        su, a, t = l.rstrip('\n').split('|', 2)
        if ' '.join(aw[(int(su), int(a))]) != t:
            tf.append({'ayah': f'{su}:{a}', 'text_file': t, 'mushaf': ' '.join(aw[(int(su), int(a))])})
    res['text_file_diffs'] = tf
    against_data(aw, an, ap, json.load(open(SRC('hafsData_v18.json'), encoding='utf-8')), res, sura='sora', hafs=True)
    res['unexplained_vs_word'] = res['diffs_vs_word']; res['fixes'] = []; res['fixes_not_found'] = []
    import hashlib as _h
    res['fonts'] = {'uthmanic_hafs_v22': SRC_FONTS.get(_h.sha256(open(f'{APPDIR}/res/font/uthmanic_hafs_v22.ttf', 'rb').read()).hexdigest(), 'NOT A KFGQPC FILE')}
    return res

if __name__ == '__main__':
    fixes = collections.defaultdict(list)
    for l in open(FIXES, encoding='utf-8'):
        if l.startswith('#') or l.startswith('riwaya\t'):
            continue
        r, s, a, w, c, t, p = l.rstrip('\n').split('\t')
        fixes[r].append({'surah': s, 'ayah': a, 'word': w, 'complex_text': c, 'corrected_text': t, 'proof': p})
    out = [audit_hafs()] + [audit_riwaya(r, *RIW[r], fixes.get(r, [])) for r in RIW]
    json.dump(out, open(OUT, 'w'), ensure_ascii=False, indent=1)
    for r in out:
        print(r['riwaya'], 'pages', r['pages'], 'ayahs', r['ayahs'], 'words', r['words'], 'chars', r['chars'],
              '| lines vs Word', r['lines_vs_word'], 'unexplained', len(r['unexplained_vs_word']), 'printed', len(r['fixes']), 'not found', len(r['fixes_not_found']),
              '| ayahs vs data', r['ayahs_vs_data'], 'word diffs', len(r['diffs_vs_data']), 'places', len(r['pos_vs_data']),
              '| text file', len(r.get('text_file_diffs', [])), '| fonts', r['fonts'], '| card rows', r.get('diff_rows'), 'Hafs word not found', len(r.get('diff_hafs_not_found', [])))
