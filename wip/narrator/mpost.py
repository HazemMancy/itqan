import sys, os, random, collections, sqlite3, pickle, multiprocessing as mp
sys.path.insert(0, '/tmp/ul/mod'); sys.path.insert(1, '/root/work/itqan/.github/scripts'); sys.path.insert(2,'/tmp/ul')
import isnad as I, post as P
N = int(sys.argv[1]); OUT = sys.argv[2]
K = None; NIS = None
def init():
    global K, NIS
    if K is None:
        K = pickle.load(open('/tmp/ul/K.pkl','rb'))
    I.K = K; I.FIRSTS = set(k for k in K.idx if not k.startswith("*") and " " not in k)
    NIS = pickle.load(open('/tmp/ul/nis.pkl','rb')) if os.path.exists('/tmp/ul/nis.pkl') else {}
rows = []
for path, cond in (('/tmp/h1/hadith-v1.db', "book <= 7"), ('/tmp/pk/hadith-more-v1.db', "book IN (11, 12)")):
    rows += sqlite3.connect(path).execute("SELECT id, book, text FROM hadith WHERE %s ORDER BY id" % cond).fetchall()
random.seed(20261214)
byb = collections.defaultdict(list)
for r in rows: byb[r[1]].append(r)
sample = [r for b in sorted(byb) for r in random.sample(byb[b], min(N, len(byb[b])))]
def one(r):
    hid, b, text = r
    ch = I.isnad(text, I.FIRSTS)
    if b == 7 and ch and [n[0] for n in ch[0][1]] == ["يحيي"]: ch = ch[1:]
    if not ch: return (hid, b, [], [])
    chain = [(seg, [n[0] for n in names]) for seg, names in ch]
    res = I.confirm(K, chain, b)
    flat = [n for seg, names in ch for n in names]
    # post-pass only on straight single-segment, one-name-per-position chains
    if len(set(s for s, _ in ch)) == 1 and all(len(names) == 1 for _, names in ch):
        res2, tag = P.post(K, NIS, [n[0] for n in flat], res, b, False)
    else:
        res2, tag = res, [None]*len(res)
    return (hid, b, [(n[0], n[1], (K.es[x]["oi"] if x is not None else None), (K.es[y]["oi"] if y is not None else None), t) for n, x, y, t in zip(flat, res, res2, tag)], text[:400])
if __name__ == "__main__":
    init()
    if not os.path.exists('/tmp/ul/nis.pkl') or os.environ.get('REBUILD'):
        pickle.dump(P.nisba_map(K, '/tmp/k2/kamal.md'), open('/tmp/ul/nis.pkl','wb')); NIS = pickle.load(open('/tmp/ul/nis.pkl','rb'))
    print('nisba map', len(NIS))
    with mp.Pool(4, initializer=init) as p:
        res = p.map(one, sample, chunksize=20)
    pickle.dump(res, open(OUT, 'wb'))
    tot=collections.Counter(); a=collections.Counter(); c=collections.Counter(); tags=collections.Counter()
    for hid,b,ns,_ in res:
        tot[b]+=len(ns); a[b]+=sum(n[2] is not None for n in ns); c[b]+=sum(n[3] is not None for n in ns)
        tags.update(n[4] for n in ns if n[4])
    for b in sorted(tot): print(b, a[b], c[b], tot[b], round(100*c[b]/max(1,tot[b]),1))
    print('all', sum(a.values()), sum(c.values()), sum(tot.values()), round(100*sum(c.values())/sum(tot.values()),1), dict(tags))
