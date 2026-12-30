# a wrong last haraka (and other mistakes) with a stop made after the word: the old session (sess_v5) against the new
import sys;sys.path[:0]=["/home/user/w/s"];import sess,sess_v5,numpy as np,glob,json,collections,multiprocessing as mp,fol
J=sess.J;W="/home/user/w/";sess_v5.K=sess.K
C={o["n"]:o for o in json.load(open(W+"ct2/list.json"))}
def blank(n):
    r=np.full((n,43),-12.,np.float32);r[:,0]=-.0003;return r
LP={}
for f in glob.glob(W+"lp2/clean-fr4@6-*.npz"):
    z=np.load(f)
    for k in z.files:
        q,n=k.split("|")
        if q=="fr4@6":LP[n.rsplit(".",1)[0]]=z[k].astype(np.float32)
def run(M,X,q,w):
    x=M.Session([q],0,None,True,True)
    for t in range(0,len(X),6):x.feed(X[t:t+6])
    return [(o["word"],o["kind"]) for o in x.out]
MK="ًٌٍَُِّْٰۭۡۢۖۗۚۛۘٓـ"
def one(n):
    o=C[n];q=(o["s"],o["a"]);w=o["w"];L=LP[n];nw=len(J.REF[q]["w"])
    if w>=nw-1:return None
    _,s=fol.Fol(J.REF[q]["p"].split("|")).path(L);e=next(((z[1],z[2]) for z in s if z[0]==w),None)
    if e is None or e[1]>=len(L)-3:return None
    a,b=o["want"],o["said"];la=max(i for i,c in enumerate(a) if c not in MK);d=next((i for i,(x,y) in enumerate(zip(a,b)) if x!=y),min(len(a),len(b)));end="end" if d>la else "last" if d==la else "in";r=[n,end]
    k=L.argmax(1);v=[t for t in range(max(0,e[1]-8),min(len(L),e[1]+7)) if k[t] in J.THREE+J.LONG]
    if not v:return None
    nc=[t for t in v if any(k[u] in J.CI for u in range(max(0,t-14),t))];t0=max([t for t in v if t<=e[1]+1] or v)
    while any(k[u] in J.CI for u in range(t0-3,t0)) is False and t0>0 and k[t0] in J.THREE+J.LONG and False:t0-=1
    # the last vowel that has no new consonant between it and the word's own last letter
    ow=J.V;P=J.REF[q]['p'].split('|')[w];lc=[c for c in P if c in J.CON][-1:];cs=[t for t in range(e[0],min(len(L),e[1]+4)) if lc and ow[k[t]]==lc[0]]
    if not cs:return None
    fv=[t for t in range(cs[-1]+1,min(len(L),cs[-1]+16)) if k[t] in J.THREE]
    if not fv or any(k[t] in J.CI for t in range(cs[-1]+1,fv[0])):return None
    e=(e[0],fv[0]+(1 if fv[0]+1<len(L) and k[fv[0]+1]==k[fv[0]] else 0))
    for g in(0,24,50):
        X=np.concatenate([L[:e[1]+1],blank(g),L[e[1]+1:]]) if g else L
        for M in(sess_v5,sess):z=run(M,X,q,w);r+=[any(x[0]==w and x[1] in "cvogdmle" for x in z),sum(x[0]!=w for x in z)]
    return r
if __name__=="__main__":
    ms=[n for n in LP if C.get(n,{}).get("kind")=="mis"]
    with mp.Pool(4) as p:R=[r for r in p.map(one,ms) if r]
    for e in("end","last","in"):
        z=[r for r in R if r[1]==e];print(e,len(z),"no stop old/new, 24, 50 rows:",[sum(r[2+2*i] for r in z) for i in range(6)],"others",[sum(r[3+2*i] for r in z) for i in range(6)])
