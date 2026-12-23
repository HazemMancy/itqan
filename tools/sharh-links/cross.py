import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
from multiprocessing import Pool
out,kn=pickle.load(open('/home/claude/w/matn.pkl','rb'))
C={h:content(o['m']) for h,o in out.items()}
def sg(c): return {(c[i],c[i+1]) for i in range(len(c)-1)}|{(c[i],c[i+2]) for i in range(len(c)-2)}
SG={h:sg(c) for h,c in C.items()}
ORD={b:i for i,b in enumerate(['bukhari','muslim','abudawud','tirmidhi','ibnmajah','nasai','malik','nawawi'])}
def comp(a,b):
    x,y=out[a],out[b]
    if x['k'] is not None and x['k']==y['k']: return 1
    if x['n'] and x['n']==y['n'] and x['n'][-1] not in('ابيه','جده','رجل','امه','عمه','النبي') and x['n']!=['عبد','الله']: return 1
    if x['k'] is None or y['k'] is None:
        # the companion's name may stand inside the text ("ان ابا هريره قال")
        return 0
    return -1
def work(args):
    x,G=args; r=[]
    cnt=collections.Counter()
    for t in SG[x]:
        p=INV.get(t)
        if p and len(p)<=400:
            w=1/len(p)**.5
            for y in p:
                if y in GS: cnt[y]+=w
    c=C[x]
    for y,_ in cnt.most_common(40):
        if y==x: continue
        d=C[y]; m=lcs(c,d); r.append((y,m/len(c),m/len(d),comp(x,y),m))
    return x,r
def init(gs):
    global GS; GS=gs
INV=collections.defaultdict(list)
for h,s in SG.items():
    for t in s: INV[t].append(h)
def cross(X,G,procs=4):
    with Pool(procs,init,(G,)) as p: return dict(p.imap_unordered(work,[(x,0) for x in X if C[x]],chunksize=200))
