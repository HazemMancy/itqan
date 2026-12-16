import json, re, sys, sqlite3, unicodedata, difflib, collections
sys.path.insert(0, '/root/work/scripts/shl')
from parse_sharh import norm
SUR = {n: i + 1 for i, n in enumerate(json.load(open('/root/work/scripts/shl/surahs.json')))}
SUR.update({'الإسرا': 17, 'براءة': 9, 'بني إسرائيل': 17, 'المؤمن': 40, 'حم السجدة': 41, 'الدهر': 76, 'هل أتى': 76})

def skel(s):
    s = norm(s).replace('ا', '').replace(' ', '')
    return s

def variants(s):
    k = skel(s)
    out = {k}
    for p in ('و', 'ف'):
        if k.startswith(p) and len(k) > 2: out.add(k[1:])
    for k2 in list(out):
        if k2.startswith('ل') and k2[1:2] == 'ل': pass
        if k2.startswith('ل') and len(k2) > 3: out.add(k2[1:])  # ال after removing alef leaves ل
    return out

NAMES = {
    'shuba': ['شعبة', 'أبو بكر', 'أبي بكر', 'أبا بكر', 'عاصم', 'الكوفيون', 'الكوفيين'],
    'warsh': ['ورش', 'نافع', 'الحرميان', 'الحرميين', 'المدني'],
    'qalun': ['قالون', 'نافع', 'الحرميان', 'الحرميين', 'المدني'],
    'bazzi': ['البزي', 'ابن كثير', 'المكي', 'الحرميان', 'الحرميين'],
    'qunbul': ['قنبل', 'ابن كثير', 'المكي', 'الحرميان', 'الحرميين'],
    'duri': ['الدوري', 'أبو عمرو', 'أبي عمرو', 'أبا عمرو', 'البصري'],
    'susi': ['السوسي', 'أبو عمرو', 'أبي عمرو', 'أبا عمرo', 'البصري'],
}
NAMES['susi'][3] = 'أبا عمرو'
CIT = re.compile(r'\[([^\]\[:\d]{1,20}):\s*([\d،,\s-]+)\]')

def load_bayts(path):
    d = json.load(open(path, encoding='utf-8'))
    B = []; head = ''
    for p in d['pages']:
        for it in p['items']:
            if it['type'] == 'heading': head = it['text']; continue
            qs = []
            for h in ('sadr', 'ajuz'):
                qs += re.findall(r'\{q\}(.*?)\{/q\}', it[h]['markup'])
            qw = set()
            for q in qs:
                for w in q.split():
                    w = re.sub(r'\{[^}]*\}', '', w)
                    if len(skel(w)) >= 2: qw |= variants(w)
            B.append(dict(n=it['n'], text=it['sadr']['text'] + ' ... ' + it['ajuz']['text'], head=head, q=qw))
    return B

def segments(sharh, B):
    paras, amap = sharh['paras'], {int(k): v[0] for k, v in sharh['map'].items()}
    ns = [b['n'] for b in B]
    texts = {b['n']: norm(b['text'].replace(' ... ', ' ')) for b in B}
    # place unaligned bayts: a paragraph between neighbours whose start reads like the bayt
    start = dict(amap)
    for i, n in enumerate(ns):
        if n in start: continue
        lo = max([start[m] for m in ns[:i] if m in start] or [0])
        hi = min([amap[m] for m in ns[i + 1:] if m in amap] or [len(paras)])
        t = texts[n]; best = (0, None)
        for k in range(lo + 1, hi):
            pk = norm(paras[k][:len(t) + 40])[:len(t)]
            r = difflib.SequenceMatcher(None, t, pk, autojunk=False).ratio()
            if r > best[0]: best = (r, k)
        if best[0] >= 0.8: start[n] = best[1]
    seg = {}; merged = set()
    order = sorted((v, n) for n, v in start.items())
    for i, (k, n) in enumerate(order):
        end = order[i + 1][0] if i + 1 < len(order) else len(paras)
        body = ' '.join(p[2:] if p.startswith('# ') else p for p in paras[k:end])
        if k not in amap.values():  # bayt run into its commentary: drop the bayt's own words
            t = B[ns.index(n)]['text'].replace(' ... ', ' ')
            body = body  # citations never sit in the bayt text, so keep whole
        else:
            body = body.split(' ', 0)[0] if False else body
            first = paras[k][2:]
            body = body[len(first):]
        body = re.sub(r'PageV\d+P\d+', ' ', body)
        body = re.sub(r'\bms\d+\b', ' ', body)
        seg[n] = body
    for n in ns:
        if n not in seg: merged.add(n)
    return seg, merged

HAFS_SIDE = {r: ['حفص', 'عاصم', 'الكوفيون', 'الكوفيين', 'السبعة', 'القراء كلهم', 'أجمع'] for r in NAMES}
HAFS_SIDE['shuba'] = ['حفص', 'السبعة', 'القراء كلهم', 'أجمع']
NAMES['shuba'] = ['شعبة', 'أبو بكر', 'أبي بكر', 'أبا بكر']

STOP = {skel(w) for w in 'ما لا من في إن أن عن على إلى يا هو هي ثم قد لم لن بل كم هم له لك أو أم ذا هذا ذلك الذي التي ولا وما فما فلا ومن إذ إذا لو كل'.split()}

def sentence(body, pos):
    """The sentence holding a citation: back to the last full stop or a new 'أخبر'/'ثم أمر', forward to the next full stop."""
    a = body.rfind('.', 0, pos) + 1
    for kw in ('أخبر', 'ثم أمر', 'ثم قال'):
        k = body.rfind(kw, a, pos)
        if k > a: a = k
    b = body.find('.', pos)
    if b < 0: b = len(body)
    # the readers who read the word this way come before "the rest" (فتعين للباقين / والباقون)
    cut = [k for k in (body.find(w, pos, b) for w in ('فتعين', 'والباقون', 'للباقين', 'الباقون')) if k >= 0]
    if cut: b = min(cut)
    return body[a:b]

def citations(body):
    out = []
    for m in CIT.finditer(body):
        name = m.group(1).strip()
        s = SUR.get(name)
        if not s: continue
        ayat = [int(x) for x in re.findall(r'\d+', m.group(2))]
        pre = body[max(0, m.start() - 80):m.start()]
        pre = re.split(r'[\]\.،:؛\(\)«»]', pre)[-1]
        words = pre.split()[-6:]
        out.append((s, ayat, words, m.start()))
    return out

if __name__ == '__main__':
    B = load_bayts('/root/dl/shat/suwaid.json')
    sharh = json.load(open('/root/dl/sharh/siraj.json', encoding='utf-8'))
    seg, merged = segments(sharh, B)
    print('segments', len(seg), 'unplaced', sorted(merged))
    short = [n for n in seg if len(seg[n].strip()) < 40]
    print('short segments', len(short), short[:40])
    T = json.load(open('/root/dl/docx/tokens.json'))
    byn = {b['n']: b for b in B}
    byn = {b['n']: b for b in B}
    # bayts quoted together and explained once: the commentary sits after the last of them
    groups = {}; run = []
    for b in B:
        run.append(b['n'])
        if len(seg[b['n']].strip()) >= 40:
            for n in run: groups[n] = tuple(run)
            run = []
    for n in run: groups[n] = tuple(run)
    gq = {}
    for n, g in groups.items():
        gq[n] = set().union(*[byn[m]['q'] for m in g])
    cits = {n: citations(seg[n]) for n in seg}
    print('citations', sum(len(v) for v in cits.values()))
    idx = collections.defaultdict(list)  # (s,a) -> [(n, words, pos)]
    for n, cs in cits.items():
        for s, ayat, words, pos in cs:
            for a in ayat: idx[(s, a)].append((n, words, pos))
    links = {}; stats = {}
    for r in NAMES:
        tok = {(s, a, w): t for s, a, w, t in T[r]}
        c = sqlite3.connect(f'/root/dl/rwout/riwayat-{r}-v2.db')
        rows = c.execute('select surah,ayah,word,kind,hafs,hafs_ref from diff').fetchall()
        L = {}; cnt = collections.Counter()
        for s, a, w, kind, hafs, ref in rows:
            hs, ha = map(int, ref.split(':'))
            vs = variants(tok[(s, a, w)]) | (set().union(*[variants(x) for x in hafs.split()]) if hafs else set())
            found = []
            for n, words, pos in idx.get((hs, ha), []):
                if not any(variants(x) & vs for x in words): continue
                body = seg[n]
                sent = sentence(body, pos)
                if not any(nm in sent for nm in NAMES[r]): cnt['noname'] += 1; continue
                if any(nm in sent for nm in HAFS_SIDE[r]): cnt['hafs-too'] += 1; continue
                hit = {k for k in gq[n] & vs if k not in STOP}
                ph = {k for x in words for k in variants(x) & vs if k not in STOP}
                if not ph: cnt['stopword'] += 1; continue
                tier = 'A' if hit else 'B'
                at = [m for m in groups[n] if byn[m]['q'] & hit] if hit else list(groups[n])
                found.append((at, tier))
            if found:
                L[(s, a, w)] = found
                cnt['A' if any(t == 'A' for _, t in found) else 'B'] += 1
        stats[r] = (len(rows), cnt)
        links[r] = L
    for r, v in stats.items(): print(r, v)
    json.dump({r: {f'{s}:{a}:{w}': v for (s, a, w), v in L.items()} for r, L in links.items()}, open('/root/dl/sharh/links_raw.json', 'w'), ensure_ascii=False)
