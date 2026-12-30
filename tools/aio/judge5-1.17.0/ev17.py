# the logged looks of every set with the places' own limits: python ev17.py LOGTAG
import sys;sys.path[:0]=["/home/user/w/s"];import pickle,json,collections,numpy as np;W="/home/user/w/"
import judge2 as J
TAG=sys.argv[1] if len(sys.argv)>1 else "d"
PL,LEN,AL=pickle.load(open(W+"rep/pltab.pkl","rb"));G=pickle.load(open(W+f"rep/live17{TAG}.pkl","rb"))
WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};CT={o["n"]:o for o in json.load(open(W+"ct2/list.json"))};IK=json.load(open(W+"rep/ikmeta.json"))
import glob
TR={}
for p in glob.glob(W+"lp2/tr-fr4-?.json"):
    for n,s,a,lo,hi,src,who,snd in json.load(open(p)):TR[src+("-ph" if snd=="phone" else ""),n]=(s,a,lo)
EVW={}
for c,r,Wd,bad,tr,_,sec in pickle.load(open(W+"rep/rec-ev.pkl","rb")):EVW[c]=Wd
def place(S,r,w):
    if S=="wa":o=WL[r[0]];return o["s"],o["a"],w
    if S in("clean","phone"):o=CT[r[0].rsplit(".",1)[0]];return o["s"],o["a"],w
    if S=="ikh":return 112,IK[r[0]]["v"],w
    if S=="ev":
        A=list(dict.fromkeys(q[:2] for q in EVW[r[0]]))
        for q in A:
            n=len(J.REF[q]["w"])
            if w<n:return q+(w,)
            w-=n
        return None
    if (S,r[0]) in TR:s,a,lo=TR[S,r[0]];return s,a,w
    return None
def OLD(l,k):return (1. if not l else 0.)                       # kinds' own offsets are inside the scores
def words():
    """[(set, clip, who, word, bad, place, [(look, ok, alternatives, rules)])]"""
    O=[]
    for S in G:
        if S=="skip":continue
        for r in G[S]:
            D=collections.defaultdict(list)
            for g in r[5]:D[g[0]].append(g)
            bad=r[3];lo=r[2] if S!="ev" else 0
            if S=="ev":bad=None
            for w,L in D.items():
                if w<0:continue
                b=None
                if S in("wa","ikh","clean","phone"):
                    b=bool(bad[w-lo]) if bad and 0<=w-lo<len(bad) else None
                    if S=="wa" and WL[r[0]]["cat"]=="Tajweed":b=False if not WL[r[0]]["wrong"] else None
                    if S=="wa" and b and J.REF[WL[r[0]]["s"],WL[r[0]]["a"]]["w"][w]=="وَٱلْأَرْضِ" and WL[r[0]]["sub"]=="Error_3":b=None
                else:b=False
                O.append((S,r[0],r[1],w,b,place(S,r,w),[(min(i,1),g[3],g[4],g[5]) for i,g in enumerate(L)]))
    return O
def score(o,be=0,at=-3,lw=0,lo=-99,dl=0):
    """the word's best score over its limits; be: how much a high score of the readers takes off, lw: what a very low one gives back"""
    best=-99
    for l,ok,O,T in o[6]:
        if not ok:continue
        v=99
        for alt in O:
            if not alt:continue
            m=-99
            for x,k,y in alt:
                x=x-OLD(l,k)+(dl if k in"dl" else 0);p=PL.get(o[5]+(l,k)) if o[5] else None
                if p:u=max(p.values())-OLD(l,k)+(dl if k in"dl" else 0);x-=be*(u-at) if u>at else 0;x+=lw if u<lo else 0
                m=max(m,x)
            v=min(v,m)
        if v<99:best=max(best,v)
    return best
M=("wa","ikh","clean","phone")
if __name__=="__main__":
    O=words();print(len(O),collections.Counter(o[0] for o in O if o[5] is None))
    def table(P,t=None,f=None):
        X=[(o[0],o[4],score(o,**P)) for o in O if o[4] is not None];A={S:(np.array([x for s,b,x in X if s==S and not b]),np.array([x for s,b,x in X if s==S and b])) for S in dict.fromkeys(x[0] for x in X)}
        if t is None:
            q=np.concatenate([A[S][0] for S in M]);w=np.concatenate([np.full(len(A[S][0]),.25/len(A[S][0])) for S in M]);i=np.argsort(-q);t=q[i][np.searchsorted(np.cumsum(w[i]),f)]
        return t," ".join("%s %.2f/%.1f"%(S,100*np.mean(g>t),100*np.mean(h>t)) if len(h) else "%s %.2f"%(S,100*np.mean(g>t)) for S,(g,h) in A.items()),np.mean([np.mean(A[S][0]>t) for S in M])
    t,s,f=table({},0);print("now  t %.2f"%t,s)
    for P in (dict(dl=.0,be=.6,at=-3,lw=2,lo=-6),dict(dl=1,be=.6,at=-3,lw=2,lo=-6),dict(dl=1,be=1,at=-3,lw=2,lo=-6),dict(dl=1,be=.6,at=-3,lw=1,lo=-6),dict(dl=1,be=.6,at=-3,lw=0,lo=-6),dict(dl=1,be=.6,at=-2,lw=1,lo=-5)):
        t,s,_=table(P,f=f);print("t %.2f"%t,s,P)
