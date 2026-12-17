"""Builds the riwayat Mushaf packs (riwayat-<id>-v3.db) from the King Fahd Complex files kept in our repository
(branch "resources", folder sources/kfgqpc).

Usage: riwayat.py KFGQPC_DIR OUT_DIR [riwaya ids]

Version 3 is version 2 (riwayat/v2, built from the same files; rebuilt here byte for byte) with the corrections of
riwayat_fixes.tsv: words where the Complex's riwaya files write a reading that the riwaya does not have. Each
correction names the word by riwaya, surah, aya and place in the aya (the riwaya's own numbering), the text the Complex
files give (checked before it is changed: the build stops if it differs) and the text written instead, and the proof:
the books of qira'at that state the riwaya's reading, and the Complex's other Mushafs that write it. See RIWAYAT-FIXES.md.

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
            for w in words:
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
                    widx = 0
                widx += 1
                fx = FIXES.get((rid, sura, aya, widx))
                if fx:
                    assert w == fx[0], (rid, sura, aya, widx, w, fx[0])
                    w = fx[1]
                    fixed.append((sura, aya, widx))
                words_out.append((sura, aya, widx, pend + w))
                toks.append('%d:%d:w:%s' % (sura, aya, pend + w))
                pend = ''
            assert not pend, (rid, pi, li)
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
    hafs_font = os.path.join(qpc, 'qpc-fonts', 'UthmanicHafs_V22', 'uthmanic_hafs_v22.ttf')

    db = os.path.join(out, 'riwayat-%s-v3.db' % rid)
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
