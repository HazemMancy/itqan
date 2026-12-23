"""Builds the riwayat Mushaf packs (riwayat-<id>-v5.db) from the King Fahd Complex files kept in our repository
(branch "resources", folder sources/kfgqpc).

Usage: riwayat.py KFGQPC_DIR OUT_DIR [riwaya ids]

Version 4 is version 2 (riwayat/v2, built from the same files; rebuilt here byte for byte without corrections) with
the corrections of riwayat_fixes.tsv: the words where the Complex's Word file and its developer data differ and the
Complex's printed Mushaf of the riwaya writes the developer data's form (chosen by the reader on 23 Dec 2026: "follow
the print"). Each correction names the word by riwaya, surah, aya and place in the aya in the Word file, the text the
Word file gives (checked before it is changed: the build stops if it differs; two words separated by a space when the
print joins them) and the text written instead (two words separated by a space when the print splits it), and the
printed page it was checked on. See RIWAYAT-PRINT.md. A split or join renumbers the later words of the aya in the
pack, as the app counts them.

For each riwaya the Word file of the Complex gives every page and line of the printed Mushaf (604 pages, 15 lines; the
first two 8). Each line becomes a line of the app's Mushaf layout format (see MushafLayout.kt):
  P<n>                 a page
  S <surah> <title>    the surah title as the Complex writes it for this riwaya
  B <basmala>          the basmala as written for this riwaya
  T|C <words>          a justified or centered line; words "surah:ayah:w|m:text", m = the aya-end number, "~" = space
  E                    an empty line (the first two pages)
Checks: the page and line where every aya starts must equal the Complex's developer data (sources/kfgqpc/
developer-data), every aya must end with its own number, and every surah must have the aya count of that data.
A line is centered where the Word file centres it (the first two pages), and where it is the short last line of a surah
(see below); anything else is justified.
The pack is a SQLite file: meta(key, value), font(name, data), page(n, layout), diff(surah, ayah, word, kind, hafs,
hafs_ref). font "page" is the riwaya's own font, font "hafs" the Complex's Hafs font for showing a Hafs word.
diff holds every word of the riwaya that its Mushaf writes differently from the Complex's Hafs Mushaf in a way that is
read differently (see riwayat_diff.py): the riwaya word by its aya and its place in the aya (from 1), the kind of
difference (L letters, V vowels, M other reading signs), the Hafs word(s) at that place and the Hafs aya they are in."""
import riwayat_diff
import hashlib, html, json, os, re, sqlite3, sys, zipfile
from PIL import ImageFont

DIG = '٠١٢٣٤٥٦٧٨٩'
NUM = re.compile('^[' + DIG + ']+$')
BARE = re.compile('[^ء-غف-ي ]')
RIWAYAT = [
    # id, folder and file stem in qpc-fonts, developer-data folder, Arabic name, English name
    ('shuba', 'UthmanicShuba_V20', 'UthmanicShuba V20', 'shouba', 'شعبة عن عاصم', "Shu'ba from 'Asim"),
    ('warsh', 'UthmanicWarsh_V21', 'UthmanicWarsh V21', 'warsh', 'ورش عن نافع', "Warsh from Nafi'"),
    ('qalun', 'UthmanicQaloun_V21', 'UthmanicQaloun V21', 'qaloon', 'قالون عن نافع', "Qalun from Nafi'"),
    ('bazzi', 'UthmanicBazzi_V20', 'UthmanicBazzi V20', 'bazzi', 'البزي عن ابن كثير', 'al-Bazzi from Ibn Kathir'),
    ('qunbul', 'UthmanicQunbul_V20', 'UthmanicQunbul V20', 'qumbul', 'قنبل عن ابن كثير', 'Qunbul from Ibn Kathir'),
    ('duri', 'UthmanicDouri_V20', 'UthmanicDouri V20', 'doori', 'الدوري عن أبي عمرو', "al-Duri from Abu 'Amr"),
    ('susi', 'UthmanicSousi_V20', 'UthmanicSousi V20', 'soosi', 'السوسي عن أبي عمرو', "al-Susi from Abu 'Amr"),
]


def bare(s):
    return BARE.sub('', s)


def num(s):
    return int(''.join(str(DIG.index(c)) for c in s))


def docx_pages(path):
    """The Word file's pages as lists of (text, centered), in order."""
    x = zipfile.ZipFile(path).read('word/document.xml').decode()
    body = x[x.index('<w:body>'):]
    tok = re.compile(r'<w:jc w:val="([a-z]+)"/>|<w:pPr>|<w:p[ >]|</w:p>|<w:br [^>]*w:type="page"[^>]*/>|<w:br/>|'
                     r'<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:tab/>')
    pages = [[]]
    line = []
    jc = ['']

    def end():
        s = html.unescape(''.join(line)).strip()
        if s:
            pages[-1].append((s, jc[0] == 'center'))
        line.clear()

    for m in tok.finditer(body):
        t = m.group(0)
        if t.startswith('<w:jc'):
            jc[0] = m.group(1)
        elif t.startswith('<w:pPr'):
            pass
        elif t.startswith('<w:p'):
            jc[0] = ''
        elif t.startswith('<w:t'):
            line.append(m.group(2))
        elif t == '<w:tab/>':
            line.append(' ')
        elif 'page' in t:
            end()
            pages.append([])
        else:  # <w:br/> or </w:p>
            end()
    end()
    return pages


FIXES = {}
for _l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'riwayat_fixes.tsv'), encoding='utf-8'):
    if _l.startswith('#') or not _l.strip():
        continue
    _r = _l.rstrip('\n').split('\t')
    if _r[0] == 'riwaya':
        continue
    FIXES[(_r[0], int(_r[1]), int(_r[2]), int(_r[3]))] = (_r[4], _r[5])


def build(rid, qpc, folder, stem, dev, out, hafs=None):
    """Checks and parses one Mushaf; with [hafs] (its words, from build('hafs', ...)) writes the pack. Returns the
    Mushaf's words [(surah, ayah, word, text)]."""
    pages = docx_pages(os.path.join(qpc, 'qpc-fonts', folder, stem + '.docx'))
    assert len(pages) == 604, (rid, len(pages))
    font_path = [os.path.join(qpc, 'qpc-fonts', folder, f) for f in sorted(os.listdir(os.path.join(qpc, 'qpc-fonts', folder))) if f.endswith('.ttf')][0]
    font = ImageFont.truetype(font_path, 100, layout_engine=ImageFont.Layout.RAQM)
    width = lambda s: font.getlength(s, direction='rtl', language='ar')

    sura, aya = 0, 1
    open_aya = False  # an aya has started and not yet ended
    starts = {}
    counts = {}
    out_pages = []
    words_out = []
    fixed = []
    for pi, p in enumerate(pages, 1):
        assert len(p) == (8 if pi <= 2 else 15), (rid, pi, len(p))
        rows = []
        for li, (text, centered) in enumerate(p, 1):
            b = bare(text)
            if centered and b.startswith('سورة '):
                if sura:
                    counts[sura] = aya - 1
                assert not open_aya, (rid, pi, li)
                sura += 1
                aya = 1
                rows.append(('S', '%d %s' % (sura, text)))
                continue
            words = re.sub('([^ ' + DIG + '])([' + DIG + ']+)(?= |$)', r'\1 \2', text).split()
            if not open_aya and aya == 1 and b.startswith('بسم') and 'رحيم' in b and not any(NUM.match(w) for w in words):
                rows.append(('B', text))
                continue
            toks = []
            pend = ''
            skip = 0
            for w in words:
                if skip:
                    # The second Word-file word of a correction that joins two words into one (checked below).
                    assert w == skip_want, (rid, sura, aya, widx, w, skip_want)
                    skip = 0
                    widx += 1
                    continue
                if NUM.match(w):
                    assert open_aya and num(w) == aya, (rid, pi, li, w, aya)
                    toks.append('%d:%d:m:%s' % (sura, aya, w))
                    counts[sura] = aya
                    aya += 1
                    open_aya = False
                    continue
                if w == '۞':
                    pend = w + '~'
                    continue
                if not open_aya:
                    starts[(sura, aya)] = (pi, li)
                    open_aya = True
                    widx = 0  # the word's place in the Word file
                    oidx = 0  # its place in the pack, after the corrections that split or join words
                widx += 1
                fx = FIXES.get((rid, sura, aya, widx))
                outs = [w]
                if fx:
                    have = fx[0].split(' ')
                    assert w == have[0], (rid, sura, aya, widx, w, fx[0])
                    if len(have) == 2:  # the correction joins this word and the next
                        skip, skip_want = 1, have[1]
                    else:
                        assert len(have) == 1, fx
                    outs = fx[1].split(' ')  # a correction that splits the word gives two words
                    fixed.append((sura, aya, widx))
                for k, o in enumerate(outs):
                    oidx += 1
                    words_out.append((sura, aya, oidx, (pend if k == 0 else '') + o))
                    toks.append('%d:%d:w:%s' % (sura, aya, (pend if k == 0 else '') + o))
                pend = ''
            assert not pend and not skip, (rid, pi, li)
            rows.append(('C' if centered else 'T', ' '.join(toks), text))
        out_pages.append(rows)
    assert not open_aya
    counts[sura] = aya - 1
    want = sorted(k[1:] for k in FIXES if k[0] == rid)
    assert sorted(fixed) == want, (rid, sorted(fixed), want)
    # The last line of a surah, when short, is centered, as printed: shorter than 68% of its page's widest line in
    # the riwaya's own font (measured with libraqm). This rule gives the printed Hafs page's centered lines but three (and no other).
    flat = [(pi, li) for pi, rows in enumerate(out_pages) for li in range(len(rows))]
    for k, (pi, li) in enumerate(flat):
        r = out_pages[pi][li]
        if r[0] != 'T':
            continue
        nxt = out_pages[flat[k + 1][0]][flat[k + 1][1]] if k + 1 < len(flat) else ('S',)
        if nxt[0] != 'S':
            continue
        widest = max(width(x[2]) for x in out_pages[pi] if x[0] in 'TC')
        if width(r[2]) < 0.68 * widest:
            out_pages[pi][li] = ('C',) + r[1:]
    out_pages = ['P%d\n' % (pi + 1) + '\n'.join([r[0] + ' ' + r[1] for r in rows] + ['E'] * (15 - len(rows)))
                 for pi, rows in enumerate(out_pages)]
    assert sura == 114, (rid, sura)

    # The Complex's developer data: aya starts and counts.
    data = json.load(open([os.path.join(qpc, 'developer-data', dev, f) for f in os.listdir(os.path.join(qpc, 'developer-data', dev)) if f.endswith('.json')][0]))
    g = lambda x, *n: next(x[m] for m in n if m in x)
    ref = {(int(g(x, 'sura_no', 'sora')), int(x['aya_no'])): (int(str(x['page']).split('-')[0]), int(x['line_start'])) for x in data}
    assert len(ref) == len(starts), (rid, len(ref), len(starts))
    diff = [(k, ref[k], starts.get(k)) for k in ref if starts.get(k) != ref[k]]
    assert not diff, (rid, diff[:5])
    per = {}
    for s, a in ref:
        per[s] = max(per.get(s, 0), a)
    assert per == counts, rid
    if hafs is None:
        return words_out
    diff, norms = riwayat_diff.compare(hafs, words_out)
    # A correction that splits or joins words changes how the Mushaf divides them, not what is read: where the joined
    # words have the very letters, vowels and signs of the Hafs word(s) at that place, they are not a difference.
    def sig(w):
        let, tan = riwayat_diff.feat(w.replace(' ', ''))
        return [(x.c, x.v, x.sh, tuple(sorted(x.m))) for x in let], sorted(tan)
    for (s_, a_, n_), (have, want) in [((k[1], k[2], k[3]), v) for k, v in FIXES.items() if k[0] == rid]:
        if (' ' in have) == (' ' in want):
            continue
        keys = [k for k in diff if k[0] == s_ and k[1] == a_ and n_ <= k[2] < n_ + 2]
        if keys and all(sig(diff[k][1]) == sig(want) for k in keys):
            for k in keys:
                del diff[k]
            norms['print-word-division'] = norms.get('print-word-division', 0) + 1
    hafs_font = os.path.join(qpc, 'qpc-fonts', 'UthmanicHafs_V22', 'uthmanic_hafs_v22.ttf')

    db = os.path.join(out, 'riwayat-%s-v5.db' % rid)
    if os.path.exists(db):
        os.remove(db)
    c = sqlite3.connect(db)
    c.execute('CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT)')
    c.execute('CREATE TABLE font(name TEXT PRIMARY KEY, data BLOB)')
    c.execute('CREATE TABLE page(n INTEGER PRIMARY KEY, layout TEXT)')
    c.execute('CREATE TABLE diff(surah INTEGER, ayah INTEGER, word INTEGER, kind TEXT, hafs TEXT, hafs_ref TEXT, '
              'PRIMARY KEY(surah, ayah, word))')
    fb = open(font_path, 'rb').read()
    hb = open(hafs_font, 'rb').read()
    c.execute('INSERT INTO font VALUES (?, ?)', ('page', fb))
    c.execute('INSERT INTO font VALUES (?, ?)', ('hafs', hb))
    c.executemany('INSERT INTO diff VALUES (?, ?, ?, ?, ?, ?)', [k + v for k, v in sorted(diff.items())])
    for i, t in enumerate(out_pages, 1):
        c.execute('INSERT INTO page VALUES (?, ?)', (i, t))
    meta = {'id': rid, 'ayahs': str(len(starts)), 'counts': ','.join(str(counts[s]) for s in range(1, 115)),
            'font_sha256': hashlib.sha256(fb).hexdigest(), 'hafs_font_sha256': hashlib.sha256(hb).hexdigest(),
            'source': 'KFGQPC ' + stem, 'diff_source': 'KFGQPC UthmanicHafs v22',
            'diff_counts': ','.join('%s=%d' % (k, sum(1 for v in diff.values() if v[0] == k)) for k in 'LVM'),
            'diff_rules': ','.join('%s=%d' % kv for kv in sorted(norms.items())),
            'fixes': ','.join('%d:%d:%d' % k for k in sorted(fixed))}
    c.executemany('INSERT INTO meta VALUES (?, ?)', meta.items())
    c.commit()
    c.execute('VACUUM')
    c.close()
    centered = sum(t.count('\nC ') for t in out_pages)
    print(rid, 'ayahs', len(starts), 'centered lines', centered, 'diff', meta['diff_counts'], 'pack', os.path.getsize(db))
    return words_out


if __name__ == '__main__':
    qpc, out = sys.argv[1], sys.argv[2]
    os.makedirs(out, exist_ok=True)
    only = sys.argv[3:] or None
    hafs = build('hafs', qpc, 'UthmanicHafs_V22', 'UthmanicHafs v22', 'hafs', out)
    for r in RIWAYAT:
        if not only or r[0] in only:
            build(r[0], qpc, r[1], r[2], r[3], out, hafs)
