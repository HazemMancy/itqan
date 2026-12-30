import os,sys;os.environ["PAUSE"]="18";sys.path[:0]=["/home/user/w/s"]
import rec2,rec3,rec,sess,numpy as np,pickle,glob,json,collections,multiprocessing as mp
J=sess.J;W="/home/user/w/";KD="cvogdmle"
C={o["n"]:o for o in json.load(open(W+"ct2/list.json"))}
OLD={(l,k):(1-l)+(3 if k in"gdml" else 0) for l in(0,1) for k in KD}
Base=rec3.rec2.rec.Rec.__mro__[2]
CL=dict(base=Base,p18=rec2.RecP,i18=rec3.RecI)
def go(c,L,ay,lo=0,hi=None):
    x=CL[c](ay,lo,hi)
    for t in range(0,len(L),6):x.feed(L[t:t+6])
    x.R=[r for r in getattr(x,"R",[])]
    d=collections.defaultdict(lambda:-99);
    for w,l,ok,m in x.R:
        if w<0:continue
        if not ok:d[w]=max(d[w],-50);continue
        for v,k,y in m:
            if k in KD:d[w]=max(d[w],v-OLD[int(l>0),k])
    return dict(d),x
def blank(n):
    r=np.full((n,43),-12.,np.float32);r[:,0]=-.0003;return r
LP={}
for f in glob.glob(W+"lp2/clean-fr4@6-*.npz"):
    z=np.load(f)
    for k in z.files:
        q,n=k.split("|")
        if q=="fr4@6":LP[n.rsplit(".",1)[0]]=z[k].astype(np.float32)
O={}
for p in glob.glob(W+"rep/qalun-?.pkl"):O.update({k:v[2].astype(np.float32) for k,v in pickle.load(open(p,"rb")).items() if v[2] is not None})
def segend(L,ay,w):
    f=J_f(ay);_,s=f.path(L);
    q=[z for z in s if z[0]==w];return (q[0][1],q[0][2]) if q else None
def J_f(ay):
    import fol;return fol.Fol([p for a in ay for p in J.REF[a]["p"].split("|")])
def pau(n):
    o=C[n];q=(o["s"],o["a"]);w=o["w"];L=LP[n];nw=len(J.REF[q]["w"])
    if w>=nw-1:return None
    e=segend(L,[q],w)
    if e is None or e[1]>=len(L)-3:return None
    a,b=o["want"],o["said"]
    MK="ًٌٍَُِّْٰۭۡۢۖۗۚۛۘٓـ";la=max(i for i,c in enumerate(a) if c not in MK) ;d=next((i for i,(x,y) in enumerate(zip(a,b)) if x!=y),min(len(a),len(b)))
    end="end-haraka" if d>la else "last-letter" if d==la else "inside";r=[n,end]
    for g in(0,24,50):
        X=np.concatenate([L[:e[1]+1],blank(g),L[e[1]+1:]]) if g else L
        for c in("base","i18"):r.append(go(c,X,[q])[0].get(w,-99))
    return r
if __name__=="__main__":
    ms=[n for n in LP if C.get(n,{}).get("kind")=="mis"];print("mis",len(ms))
    with mp.Pool(4) as p:R=[r for r in p.map(pau,ms) if r]
    G=collections.defaultdict(list)
    for r in R:G[r[1]].append(r[2:])
    print("caught at score>0; columns: no pause base/new, 24 frames base/new, 50 frames base/new")
    for k,v in G.items():v=np.array(v);print(k,len(v),(v>0).sum(0),"with t=1.8 (no table)",(v>1.8).sum(0))
    for r in R:
        if r[4]>0>=r[5] or r[6]>0>=r[7]:print("lost by pause",r[0],C[r[0]]["want"],"->",C[r[0]]["said"],[round(x,1) for x in r[2:]])
    pickle.dump(R,open(W+"rev/pau.pkl","wb"))
