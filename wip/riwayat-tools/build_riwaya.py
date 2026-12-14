"""Build one riwaya's page layout from the KFGQPC Word file and check it against the KFGQPC JSON text.
Usage: build_riwaya.py DOCX JSON OUT.json"""
import json, re, sys
sys.path.insert(0, '/home/claude/kfgtools')
from docx_lines import pages
DIG = '٠١٢٣٤٥٦٧٨٩'
NUM = re.compile('^[' + DIG + ']+$')
BARE = re.compile('[^\u0621-\u063a\u0641-\u064a ]')
def bare(s): return BARE.sub('', s)
def num(s): return int(''.join(str(DIG.index(c)) for c in s))
docx, js, out = sys.argv[1:4]
ref = json.load(open(js))
# split the reference into suras by aya numbers restarting at 1
P = pages(docx)
res = []; sura = 0; aya = 1; cur = []; texts = {}
problems = []
for pi, p in enumerate(P):
    lines = [l for l in p if l]
    pl = []
    for l in lines:
        if l.startswith('سُورَةُ') or l.startswith('سُورَةُ'):
            sura += 1; aya = 1; cur = []
            pl.append({'t': 's', 'x': l, 'sura': sura}); continue
        if sura == 0: problems.append(('before sura', pi, l)); continue
        if not cur and aya == 1 and bare(l).startswith('بسم') and 'رحيم' in bare(l) and not any(NUM.match(w) for w in l.split()):
            pl.append({'t': 'b', 'x': l, 'sura': sura}); continue
        words = re.sub('([^ ' + DIG + '])([' + DIG + ']+)(?= |$)', r'\1 \2', l).split()
        start = (sura, aya, len(cur))
        marks = []
        for w in words:
            if NUM.match(w):
                n = num(w)
                if n != aya: problems.append(('num', pi + 1, sura, aya, n))
                texts[(sura, aya)] = ' '.join(cur)
                marks.append(aya)
                aya += 1; cur = []
            else:
                cur.append(w)
        pl.append({'t': 'a', 'x': l, 'sura': start[0], 'aya': start[1], 'w': start[2]})
    res.append(pl)
if cur: problems.append(('trailing', cur[:5]))
order = sorted(texts)
print('pages', len(res), 'suras', sura, 'ayas', len(texts), 'ref', len(ref))
strip = lambda s: re.sub('[' + DIG + ']', '', s).split()
bad = 0
for k, (t, n) in zip(order, ref):
    if strip(t) != texts[k].split():
        bad += 1
        if bad <= 6: print('diff', k, '\n  ref', ' '.join(strip(t))[:160], '\n  doc', texts[k][:160])
print('text differences', bad, 'problems', len(problems), problems[:8])
json.dump({'pages': res, 'count': len(texts)}, open(out, 'w'), ensure_ascii=False, separators=(',', ':'))
