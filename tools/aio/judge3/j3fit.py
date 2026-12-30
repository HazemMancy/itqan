# features for training and tests, then the small decision. python j3fit.py feats MODEL | fit MODEL
import sys,json,glob,pickle,numpy as np,multiprocessing as mp,collections
sys.dont_write_bytecode=True;W="/home/user/w/";sys.path[:0]=[W+"s"];cmd,m=sys.argv[1:3];nm=m.split("@")[0]
import judge3 as K,judge2 as J
def tr(f):
    z=np.load(f);R=[];rng=np.random.default_rng(100+len(f)*7+ord(f[-5]))
    for n,s,a,lo,hi,src,who,snd in json.load(open(f[:-3]+"json")):
        S=K.slots(s,a,lo,hi);L=z[n]
        for rep in range(3):
            Q,lab=(S,{}) if rep==0 else K.mist(S,rng,.09)
            if rep and not lab:continue
            for i,w,kd,sy,x in K.feats(L,Q):
                if rep and i not in lab and rng.random()>.15:continue
                R.append((n,src+" "+snd,int(i in lab),K.KS.index(kd),sy,x,-1))
    return R
def test(a):
    S0,p=a;sys.argv=["x",S0,m];import j2t as Q;z=np.load(p);out=[]
    for k in z.files:
        q,n=k.split("|")
        if q!=m or n not in Q.M or (S0 in("clean","phone","noise") and n not in Q.KEEP):continue
        s,a,lo,hi,bad,who,lab=Q.M[n]
        for i,w,kd,sy,x in K.feats(z[k],K.slots(s,a,lo,hi)):out.append((n,who,lab,w-lo,bad[w-lo],K.KS.index(kd),sy,x))
    return S0,out
if cmd=="feats" and __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:
        if "x" not in sys.argv[3:]:pickle.dump(sum(p.map(tr,sorted(glob.glob(W+f"lp2/tr-{nm}-?.npz")+glob.glob(W+f"lp2/trr-{nm}-?.npz")),1),[]),open(W+f"rep/j3tr-{nm}.pkl","wb"))
        L=[(s,f) for s in("wa","rs","ikh","phone","clean") for f in glob.glob(W+f"lp2/{s}-*.npz")+(glob.glob(W+"lc/ikh-*")+glob.glob(W+"lc/f*ikh*") if s=="ikh" else [])+(glob.glob(W+"lc/fct*") if s in("clean","phone","noise") else []) if any(k.startswith(m+"|") for k in np.load(f).files)]
        T=collections.defaultdict(list)
        for s,o in p.imap_unordered(test,L):T[s]+=o
        pickle.dump(dict(T),open(W+f"rep/j3te-{nm}.pkl","wb"));print({s:len(v) for s,v in T.items()})
