import sys, os, random, collections, sqlite3, pickle, multiprocessing as mp
MOD = sys.argv[1]; OUT = sys.argv[2]; N = int(sys.argv[3]) if len(sys.argv) > 3 else 150
sys.path.insert(0, MOD); sys.path.insert(1, '/root/work/itqan/.github/scripts')
import isnad as I
SAID = pickle.load(open('/tmp/dg/said.pkl','rb')) if os.environ.get('SAID') else {}
K = pickle.load(open('/tmp/ul/K.pkl','rb')) if MOD.endswith('scripts') else None
def init():
    global K
    if K is None:
        allx = I.entries('/tmp/k2/kamal.md'); K = I.Kamal(allx)
    I.K = K
    I.FIRSTS = set(k for k in K.idx if not k.startswith("*") and " " not in k)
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
    if not ch: return (hid, b, [])
    res = I.confirm(K, [(seg, [n[0] for n in names]) for seg, names in ch], b, SAID.get(hid))
    flat = [n for seg, names in ch for n in names]
    return (hid, b, [(n[0], n[1], (K.es[x]["oi"] if x is not None else None)) for n, x in zip(flat, res)])
if __name__ == "__main__":
    init()
    with mp.Pool(4, initializer=init) as p:
        res = p.map(one, sample, chunksize=20)
    pickle.dump(res, open(OUT, 'wb'))
    tot = collections.Counter(); ok = collections.Counter()
    for hid, b, ns in res:
        tot[b] += len(ns); ok[b] += sum(1 for n in ns if n[2] is not None)
    for b in sorted(tot): print(b, ok[b], tot[b], round(100*ok[b]/max(1,tot[b]),1))
    print('all', sum(ok.values()), sum(tot.values()), round(100*sum(ok.values())/sum(tot.values()),1))
