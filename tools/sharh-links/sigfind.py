"for hadiths with no confirmed sharh: the passages, of all we hold, whose own words fit them"
import os; os.environ.update(ET='etext_all',SG='sig_all')
from sigvia import *
OWNB={'bukhari':('irshad','fath-v4'),'muslim':('nawawi6','nawawi-v4'),'abudawud':('awn-v4','raslan','badhl'),'tirmidhi':('tuhfa-v4','tuhfa6'),'nasai':('sindinasai-v4','suyuti'),'ibnmajah':('sindimajah-v4','sindimajah6'),'malik':('zurqani','baji-v4'),'ahmad':('rabbani',)}
def targets():
    S2=pickle.load(open(W+'sigC.pkl','rb')); P=pickle.load(open(W+'sigvia.pkl','rb'))[0]
    H=collections.defaultdict(list)
    for x,s in zip(P,S2): H[x[0]].append(s)
    weak=[h for h,v in H.items() if all(q=='-' for q in v)]
    none=[h for h,r in T.items() if not r]
    return weak,none
def g(a):
    h,i=a; q,f=z(h,K[i]); return (round(q,2),K[i],round(f['q'],2),f['best'],round(f['r'],2),round(f['rb'],2)) if f else None
if __name__=='__main__':
    weak,none=targets(); print(len(weak),len(none)); TG=[h for h in weak+none if h in PH and len(CC[h])>=2]; print(len(TG))
    GD=sp.diags(G.astype(np.float32)); LE=np.asarray(E1@G).ravel(); X1=(E1@GD).T.tocsc(); X2=(E2@GD).T.tocsc(); jobs=[]
    packs=np.array([k[0] for k in K])
    for a in range(0,len(TG),300):
        hs=TG[a:a+300]; B=HB[[PH[h] for h in hs]]; h_=HW[[PH[h] for h in hs]][:,None]
        S=(B@X1).toarray(); t=S/(LE[None]*.25+S*.25+.5*h_+3); c=(B@X2).toarray()/np.maximum(h_,1)
        for r,h in enumerate(hs):
            j=set(np.argpartition(-t[r],14)[:14])|set(np.argpartition(-(c[r]+t[r]),14)[:14])
            for p in OWNB.get(out[h]['b'],()):
                m=np.where(packs==p)[0]; j|=set(m[np.argsort(-(c[r,m]+t[r,m]))[:4]])
            jobs+=[(h,int(i)) for i in j]
    print(len(jobs))
    with mp.Pool(4) as p: Rz=p.map(g,jobs,chunksize=400)
    F=collections.defaultdict(list)
    for (h,i),r in zip(jobs,Rz):
        if r and r[0]>-1.5: F[h].append(r)
    for v in F.values(): v.sort(key=lambda x:-x[0])
    pickle.dump((weak,none,dict(F)),open(W+'sigfind.pkl','wb'))
    for n,l in(('weak',weak),('none',none)):
        c=collections.Counter()
        for h in l: b=F[h][0][0] if h in F else -9; c[out[h]['b'],'>2' if b>2 else '>1' if b>1 else '>0' if b>0 else '-']+=1
        print(n,sorted(c.items()))
