import json, re, sys
lay = json.load(open(sys.argv[1]))['pages']; ih = json.load(open(sys.argv[2]))
DIG = '٠١٢٣٤٥٦٧٨٩'
# doc: first (page, line) of each aya, counting all lines incl. headers (1..15)
first = {}
for pi, p in enumerate(lay, 1):
    for li, l in enumerate(p, 1):
        if l['t'] == 'a':
            k = (l['sura'], l['aya'])
            # aya starting on this line: w==0
            if l['w'] == 0: first.setdefault(k, (pi, li))
            # later ayas starting mid-line
            ws = re.sub('([^ ' + DIG + '])([' + DIG + ']+)(?= |$)', r'\1 \2', l['x']).split()
            a = l['aya']
            for i, w in enumerate(ws):
                if re.fullmatch('[' + DIG + ']+', w):
                    a += 1
                    if i + 1 < len(ws): first.setdefault((l['sura'], a), (pi, li))
ok = bad = 0; ex = []
for x in ih:
    g = lambda *n: next(x[m] for m in n if m in x)
    k = (int(g('sura_no','sora')), int(g('aya_no','aya_no'))); want = (int(str(g('page')).split('-')[0]), int(g('line_start')))
    got = first.get(k)
    if got == want: ok += 1
    else:
        bad += 1
        if len(ex) < 6: ex.append((k, want, got))
print('ih ayas', len(ih), 'same start', ok, 'differ', bad, ex)
