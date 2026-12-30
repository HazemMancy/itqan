# judge 3's rows with the times, and the inner layers beside them. python hfeat.py -> hd/rows-tr.pkl, rows-te.pkl
import sys,json,glob,pickle,numpy as np,multiprocessing as mp,inspect;W="/home/user/w/";sys.path[:0]=[W+"s"]
import judge3 as K
src=inspect.getsource(K.feats).replace("float(z[1]==S[-1][1])]))","float(z[1]==S[-1][1])],(ta,t[i],tb)))");assert "(ta,t[i],tb)" in src
exec(src.replace("def feats","def featst"),K.__dict__);featst=K.featst
def tr(f):
    z=np.load(f);R=[];rng=np.random.default_rng(500+ord(f[-5])+len(f)*7);BAD=set(json.load(open(W+"rep/rsbad.json")))
    for n,s,a,lo,hi,src,who,snd in json.load(open(f[:-3]+"json")):
        if n in BAD:continue
        S=K.slots(s,a,lo,hi)
        for rep in range(3):
            Q,lab=(S,{}) if rep==0 else K.mist(S,rng,.09)
            if rep and not lab:continue
            for i,w,kd,sy,x,t in featst(z[n],Q):
                if rep and i not in lab and rng.random()>.15:continue
                R.append(("tr|"+n,src+"/"+snd,who,int(i in lab),K.KS.index(kd),sy,x,t))
    return R
def te(a):
    S0,p=a;sys.argv=["x",S0,"fr4@6"];import os;os.environ["FULL"]="1";import j2t as Q;z=np.load(p);out=[]
    for k in z.files:
        q,n=k.split("|")
        if q!="fr4@6" or n not in Q.M:continue
        s,a,lo,hi,bad,who,lab=Q.M[n]
        for i,w,kd,sy,x,t in featst(z[k],K.slots(s,a,lo,hi)):out.append((S0+"|"+n,lab,who,bad[w-lo],K.KS.index(kd),sy,x,t,w-lo))
    return out
if __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:
        pickle.dump(sum(p.map(te,[(S,f) for S in("wa","ikh","phone","clean") for f in glob.glob(W+f"lp2/{S}-fr4@6-?.npz")],1),[]),open(W+"hd/rows-te.pkl","wb"))
        pickle.dump(sum(p.map(tr,sorted(glob.glob(W+"lp2/tr-fr4-?.npz")+glob.glob(W+"lp2/trr-fr4-?.npz")),1),[]),open(W+"hd/rows-tr.pkl","wb"))
