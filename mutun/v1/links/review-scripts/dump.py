import json, sqlite3, sys, re
sys.path.insert(0, '/root/work/scripts/shl')
from link import load_bayts
from parse_sharh import norm
B = {b['n']: b for b in load_bayts('/root/dl/shat/suwaid.json')}
L = json.load(open('/root/dl/sharh/links_raw.json'))
T = json.load(open('/root/dl/docx/tokens.json'))
strip = lambda s: re.sub(r'[ً-ٰٟۖ-ۭ]', '', s)
for r in sys.argv[1:]:
    tok = {f'{s}:{a}:{w}': t for s, a, w, t in T[r]}
    c = sqlite3.connect(f'/root/dl/rwout/riwayat-{r}-v2.db')
    d = {f'{s}:{a}:{w}': (h, ref) for s, a, w, h, ref in c.execute('select surah,ayah,word,hafs,hafs_ref from diff')}
    for k, v in sorted(L[r].items(), key=lambda x: tuple(map(int, x[0].split(':')))):
        A = [g for g, t in v if t == 'A']
        if not A: continue
        ns = sorted({n for g in A for n in g})
        h, ref = d[k]
        print(f"{r} {k} {ref} {strip(tok[k])}|{strip(h)} -> " + ' / '.join(f"{n}: {strip(B[n]['text'])}" for n in ns))
