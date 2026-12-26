# where is he? each listener with the same follower, from silence, over the whole Quran: seconds to the right ayah, wrong locks
import sys,json,glob,numpy as np,collections,multiprocessing as mp,os
sys.path[:0]=["/home/user/w/s","/home/user/w/tilawa"];import follow as F
W=F.W;V=json.load(open(W+"aio/vocab.json"))["vocab"];S=json.load(open(W+"tilawa/full/manifest.json"))["symbols"]
AY=F.WI[:,0]*1000+F.WI[:,1];FIRST={}
for i,x in enumerate(AY):FIRST.setdefault(x,i)
AW=AY[F.WORD]
def run(P,s,a,margin):
    f=F.Follower();n=0
    for t,p in enumerate(P):
        f.step(p)
        if t%5!=4:continue
        i=int(f.v.argmax());y=AW[i];o=f.v[AW!=y].max()
        if f.v[i]-o>=margin:
            n+=1
            if n>=1:return (t+1)*.04,bool(y==s*1000+a)
        else:n=0
    return None,None
def job(z):
    m,cond,o,L=z;out=[]
    x=np.fromfile(W+f"ct2/{o['n']}.{cond}.f32",np.float32)
    lp=L[m+"|"+o["n"]+"."+cond] if m in("fc1",) else None
    if lp is None:
        from tilawa_listener import Listener
        lp=Listener(W+f"tilawa/{m}/model.onnx",W+f"tilawa/{m}/manifest.json",1).logp(x)
    P=F.ours(lp,V) if m not in("full","lite") else F.til(lp,S)
    return m,cond,[run(P,o["s"],o["a"],g) for g in(4,6)],len(x)/16000
if __name__=="__main__":
    N=int(sys.argv[1]);O=[o for o in json.load(open(W+"ct2/list.json")) if o["kind"]=="cor"][::max(1,988//N)][:N];Z={}
    for p in glob.glob(W+"lc/oct-fc1*"):
        q=np.load(p);Z.update({k:q[k] for k in q.files if any(k.startswith("fc1|"+o["n"]+".") for o in O)})
    J=[(m,c,o,{k:v for k,v in Z.items() if k.split("|")[1]==o["n"]+"."+c}) for m in("fc1","full","lite") for c in("clean","phone") for o in O]
    with mp.Pool(int(sys.argv[2])) as p:R=p.map(job,J,2)
    d=collections.defaultdict(list)
    for m,c,r,L in R:
        for g,(t,ok) in zip((4,6),r):d[g,c,m].append((t,ok))
    for k,v in sorted(d.items()):
        T=[t for t,ok in v if ok];print(k,"right %.1f%% wrong %.1f%% never %.1f%% | seconds median %.2f 90%% %.2f"%(100*len(T)/len(v),100*np.mean([ok is False for _,ok in v]),100*np.mean([t is None for t,_ in v]),np.median(T),np.quantile(T,.9)))
