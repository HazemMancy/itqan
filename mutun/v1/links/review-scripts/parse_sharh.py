import json, re, sys, difflib, unicodedata
MARKS = re.compile(r'[ؐ-ًؚ-ٰٟۖ-ۭـ]')
def norm(s):
    s = unicodedata.normalize('NFC', s)
    s = MARKS.sub('', s)
    s = re.sub('[إأآٱا]', 'ا', s).replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي').replace('ء', '')
    s = re.sub(r'[^ء-ي ]', ' ', s)
    return re.sub(r'\s+', ' ', s).strip()

def load_sharh(path):
    lines = open(path, encoding='utf-8').read().split('\n')
    # join continuation lines (~~) into paragraphs
    paras = []
    for l in lines:
        if l.startswith('~~'):
            if paras: paras[-1] += ' ' + l[2:]
        else:
            paras.append(l)
    return paras

def bayts_suwaid(path):
    d = json.load(open(path, encoding='utf-8'))
    out = []
    for p in d['pages']:
        for it in p['items']:
            if it['type'] == 'bayt':
                out.append((it['n'], it['sadr']['text'], it['ajuz']['text']))
    return out

if __name__ == '__main__':
    paras = load_sharh(sys.argv[1])
    B = bayts_suwaid(sys.argv[2])
    cand = [(i, p) for i, p in enumerate(paras) if p.startswith('# ') and ' ... ' in p]
    print('bayt-like paras', len(cand), 'suwaid', len(B))
    a = [norm(s + ' ' + j) for _, s, j in B]
    b = [norm(p[2:].replace(' ... ', ' ')) for _, p in cand]
    # sequence alignment by similarity: DP with ratio threshold
    import functools
    n, m = len(a), len(b)
    def sim(i, j):
        return difflib.SequenceMatcher(None, a[i], b[j], autojunk=False).ratio()
    # greedy monotone: for each suwaid bayt, search forward window
    j = 0; amap = {}
    for i in range(n):
        best = (0, None)
        for k in range(j, min(m, j + 8)):
            r = sim(i, k)
            if r > best[0]: best = (r, k)
        if best[0] >= 0.75:
            amap[B[i][0]] = (cand[best[1]][0], round(best[0], 3)); j = best[1] + 1
    print('aligned', len(amap))
    missing = [x[0] for x in B if x[0] not in amap]
    print('missing', missing[:50], len(missing))
    low = sorted((v[1], k) for k, v in amap.items())[:10]
    print('lowest', low)
    json.dump({'paras': paras, 'map': amap}, open(sys.argv[3], 'w', encoding='utf-8'), ensure_ascii=False)
