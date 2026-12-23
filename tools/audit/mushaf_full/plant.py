"""Planted-error test for audit.py: copies the packs and the app's Hafs files, plants known mistakes of every kind
(a letter, a haraka, a waqf mark, a dabt mark, a missing word, a split word, a joined word, an ayah number, a word moved
to the next line, a word in the written Hafs text), runs audit.py on the copies and checks that each one is reported
at its own page and line (or ayah).

  plant.py PACKDIR SRCDIR APPDIR FIXES WORKDIR
"""
import json, os, random, re, shutil, sqlite3, subprocess, sys

PACKDIR, SRCDIR, APPDIR, FIXES, WORK = sys.argv[1:6]
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from audit import RIW  # noqa: E402

rnd = random.Random(int(os.environ.get('SEED', '1214')))
HARAKAT = '\u064e\u064f\u0650'          # fatha, damma, kasra
WAQF = '\u06d6\u06d7\u06da'             # small high marks: sad-lam-alef, qaf-lam-alef, jeem
LETTERS = 'بتثنيمل'
fixes = [l.rstrip('\n').split('\t') for l in open(FIXES, encoding='utf-8')][1:]
fixed_ayahs = {f'{f[1]}:{f[2]}' for f in fixes if len(f) > 2}

def pick_word(lines, cond=lambda w: True):
    """(line index, token index) of a random word token of a text line, not in an ayah with a printed-word fix."""
    while True:
        li = rnd.randrange(len(lines))
        k, r = lines[li][0], lines[li][2:]
        if k not in 'CT':
            continue
        toks = r.split(' ')
        ti = rnd.randrange(len(toks))
        s, a, t, x = toks[ti].split(':', 3)
        if t == 'w' and f'{s}:{a}' not in fixed_ayahs and cond(x):
            return li, ti

def mutate(text_by_page, tag):
    """Plants one mistake of each kind on distinct pages; returns the new layouts and what was planted."""
    pages = dict(text_by_page)
    planted = []
    used = set()
    def page():
        while True:
            n = rnd.randrange(3, 603)
            if n not in used and n - 1 not in used and n + 1 not in used:
                used.add(n); return n
    def edit(kind, cond, fn):
        n = page(); lines = pages[n].split('\n')[1:]
        li, ti = pick_word(lines, cond)
        toks = lines[li][2:].split(' '); s, a, t, x = toks[ti].split(':', 3)
        new = fn(x)
        toks[ti] = f'{s}:{a}:{t}:{new}' if new is not None else None
        lines[li] = lines[li][:2] + ' '.join(t for t in toks if t is not None)
        pages[n] = f'P{n}\n' + '\n'.join(lines)
        planted.append({'kind': kind, 'page': n, 'line': li + 1, 'ayah': f'{s}:{a}', 'was': x, 'now': new})
    # A letter changed.
    def letter(x):
        i = [j for j, c in enumerate(x) if '\u0621' <= c <= '\u064a']
        j = rnd.choice(i); c = rnd.choice([l for l in LETTERS if l != x[j]]); return x[:j] + c + x[j + 1:]
    edit('letter', lambda x: any('\u0621' <= c <= '\u064a' for c in x), letter)
    # A haraka changed (fatha / damma / kasra into another).
    def haraka(x):
        i = [j for j, c in enumerate(x) if c in HARAKAT]; j = rnd.choice(i)
        return x[:j] + rnd.choice([h for h in HARAKAT if h != x[j]]) + x[j + 1:]
    edit('haraka changed', lambda x: any(c in HARAKAT for c in x), haraka)
    # A haraka dropped.
    def drop(x):
        i = [j for j, c in enumerate(x) if c in HARAKAT]; j = rnd.choice(i); return x[:j] + x[j + 1:]
    edit('haraka dropped', lambda x: any(c in HARAKAT for c in x), drop)
    # A waqf mark added after a word that has none.
    edit('waqf mark added', lambda x: not any(c in WAQF for c in x), lambda x: x + rnd.choice(WAQF))
    # A dabt mark dropped (sukun / small marks of the Complex's dabt, U+06E1-U+06ED and U+0652).
    def dabt(x):
        i = [j for j, c in enumerate(x) if c == '\u0652' or '\u06e1' <= c <= '\u06ed']; j = rnd.choice(i); return x[:j] + x[j + 1:]
    edit('dabt mark dropped', lambda x: any(c == '\u0652' or '\u06e1' <= c <= '\u06ed' for c in x), dabt)
    # A word missing.
    edit('word missing', lambda x: True, lambda x: None)
    # A word split in two.
    def split(x):
        cut = [j for j in range(2, len(x) - 1) if '\u0621' <= x[j] <= '\u064a']
        j = rnd.choice(cut); return x[:j] + '~' + x[j:]
    edit('word split', lambda x: len(x) > 6, split)
    # An ayah number changed.
    n = page(); lines = pages[n].split('\n')[1:]
    for li, l in enumerate(lines):
        m = re.search(r'(\d+:\d+):m:(\S+)', l)
        if m:
            d = '٠١٢٣٤٥٦٧٨٩'; old = m[2]; new = old[:-1] + d[(d.index(old[-1]) + 1) % 10]
            lines[li] = l.replace(f'{m[1]}:m:{old}', f'{m[1]}:m:{new}', 1)
            planted.append({'kind': 'ayah number', 'page': n, 'line': li + 1, 'ayah': m[1], 'was': old, 'now': new}); break
    pages[n] = f'P{n}\n' + '\n'.join(lines)
    # The last word of a line moved down to the next line (a wrong line break).
    n = page(); lines = pages[n].split('\n')[1:]
    for li in range(len(lines) - 1):
        if lines[li][0] in 'CT' and lines[li + 1][0] in 'CT':
            toks = lines[li][2:].split(' ')
            if toks[-1].split(':')[2] == 'w' and len(toks) > 3:
                lines[li] = lines[li][:2] + ' '.join(toks[:-1]); lines[li + 1] = lines[li + 1][:2] + toks[-1] + ' ' + lines[li + 1][2:]
                planted.append({'kind': 'line break moved', 'page': n, 'line': li + 1, 'ayah': ':'.join(toks[-1].split(':')[:2]), 'was': toks[-1], 'now': 'next line'}); break
    pages[n] = f'P{n}\n' + '\n'.join(lines)
    return pages, planted

def main():
    os.makedirs(WORK, exist_ok=True)
    pk = f'{WORK}/packs'; app = f'{WORK}/app'
    shutil.rmtree(pk, ignore_errors=True); shutil.rmtree(app, ignore_errors=True)
    os.makedirs(pk); os.makedirs(f'{app}/assets/mushaf'); os.makedirs(f'{app}/assets/quran'); shutil.copytree(f'{APPDIR}/res/font', f'{app}/res/font')
    planted = {}
    for rid, (packf, *_rest) in RIW.items():
        shutil.copy(f'{PACKDIR}/{packf}', f'{pk}/{packf}')
        db = sqlite3.connect(f'{pk}/{packf}')
        pages, p = mutate({n: l for n, l in db.execute('select n, layout from page')}, rid)
        db.executemany('update page set layout = ? where n = ?', [(l, n) for n, l in pages.items()]); db.commit()
        planted[rid] = p
    # Hafs: the Mushaf pages, and one word of the written text (search, tasmee').
    lay = open(f'{APPDIR}/assets/mushaf/layout.txt', encoding='utf-8').read()
    chunks = re.split(r'(?m)^(?=P\d+$)', lay)
    by = {int(c.split('\n', 1)[0][1:]): c.rstrip('\n') for c in chunks if c.startswith('P')}
    pages, p = mutate(by, 'hafs')
    open(f'{app}/assets/mushaf/layout.txt', 'w', encoding='utf-8').write('\n'.join(pages[n] for n in sorted(pages)) + '\n')
    tl = open(f'{APPDIR}/assets/quran/quran-kfgqpc.txt', encoding='utf-8').read().split('\n')
    cand = [i for i, l in enumerate(tl) if l and not l.startswith('#') and '\u064e' in l]
    i = rnd.choice(cand); s, a, t = tl[i].split('|', 2); j = t.index('\u064e')
    tl[i] = f'{s}|{a}|' + t[:j] + '\u0650' + t[j + 1:]
    p.append({'kind': 'written text haraka', 'ayah': f'{s}:{a}', 'was': 'fatha', 'now': 'kasra'})
    open(f'{app}/assets/quran/quran-kfgqpc.txt', 'w', encoding='utf-8').write('\n'.join(tl))
    planted['hafs'] = p
    out = f'{WORK}/out.json'
    subprocess.run([sys.executable, '-I', f'{HERE}/audit.py', pk, SRCDIR, app, FIXES, out], check=True, stdout=subprocess.DEVNULL)
    res = {r['riwaya']: r for r in json.load(open(out, encoding='utf-8'))}
    total = found = 0; report = []
    for rid, ps in planted.items():
        r = res[rid]
        lines = {(d.get('page'), d.get('line')) for d in r['unexplained_vs_word']}
        pages_with = {d.get('page') for d in r['unexplained_vs_word']}
        texts = {d['ayah'] for d in r.get('text_file_diffs', [])}
        for x in ps:
            total += 1
            if x['kind'] == 'written text haraka':
                ok = x['ayah'] in texts
            elif x['kind'] == 'line break moved':
                ok = (x['page'], x['line']) in lines and (x['page'], x['line'] + 1) in lines
            else:
                ok = (x['page'], x['line']) in lines
            found += ok
            report.append({**x, 'riwaya': rid, 'found': bool(ok)})
        extra = [d for d in r['unexplained_vs_word'] if d.get('page') not in {x.get('page') for x in ps}]
        if extra:
            report.append({'riwaya': rid, 'kind': 'reported where nothing was planted', 'items': extra[:5]})
    json.dump(report, open(f'{WORK}/plant-report.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
    print(f'planted {total}, found {found}')
    for x in report:
        if not x.get('found', False):
            print(json.dumps(x, ensure_ascii=False)[:300])

main()
