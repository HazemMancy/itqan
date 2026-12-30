# the session as it will be in the test build, on every set: alerts of each kind
import os;os.environ["OPENBLAS_NUM_THREADS"]="1"
import sys;sys.path[:0]=["/home/user/w/s"];import rec;from rec import *;from skrec import ayahs
def go(L,ay,lo,hi):
    x=sess.Session(ay,lo,hi,True,True)
    if os.environ.get('LOG'):x.log=[]
    for t in range(0,len(L),6):x.feed(L[t:t+6])
    if x.log is not None:global LOGS;LOGS.append(x.log)
    return [(o["word"],o["kind"],o["score"],o["late"],(o["at"]-o["end"])*.04,o.get("upto")) for o in x.out]
LOGS=[]
rec.go=go
def one(a):
    LOGS.clear();R=one_(a)
    if LOGS:assert len(LOGS)==len(R);R=[tuple(r)+(l,) for r,l in zip(R,LOGS)]
    return R
def one_(a):
    S,p=a
    if S=="skip":
        C=[c for c in pickle.load(open(W+"rep/folsound.pkl","rb")) if c[1]=="skip"][p::16];return [("skip",f"{c[0]}{c[2]}",i,(c[7]+int(c[6][0]),c[7]+int(c[6][0])+c[2]-1),c[2],go(np.asarray(c[8],np.float32),ayahs(c[3],c[4]),int(c[6][0]),None)) for i,c in enumerate(C)]
    if S=="ev":
        O=pickle.load(open(W+"rep/rec-ev.pkl","rb"));z=np.load(p);return [("ev",c,r,Wd,bad,go(z[c].astype(np.float32),list(dict.fromkeys(q[:2] for q in Wd)),0,None)) for c,r,Wd,bad,tr,_,sec in O if c in z.files]
    return rec.job(a)
if __name__=="__main__":
    F=[("skip",k) for k in range(16)]+[(S,p) for S in("wa","ikh","phone","clean") for p in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("ev",p) for p in glob.glob(W+"hd/evall-?.npz")]+[("tr",p) for p in glob.glob(W+f"lp2/tr-{EAR}-?.npz")];G=collections.defaultdict(list)
    with mp.Pool(4,maxtasksperchild=1) as p:
        for R in p.imap_unordered(one,F,1):
            for r in R:G[r[0]].append(r[1:])
            pickle.dump(dict(G),open(W+"rep/livefin5.pkl","wb"));print({k:len(v) for k,v in G.items()},flush=True)
