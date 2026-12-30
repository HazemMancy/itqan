import sys,json,glob,collections,numpy as np;sys.path[:0]=["/home/user/w/s"];import fol,judge2 as J
# right recitation: how often does it see a skip or a return that is not there?  sets: wa right, clean/phone correct, Ikhlas
def load(S,m="fr4@6"):
    sys.argv=["x",S,m];sys.modules.pop("j2t",None);import j2t as Q;R=[]
    for f in glob.glob(f"lp2/{S}-{m}-*"):
        z=np.load(f)
        for k in z.files:
            n=k.split("|")[1]
            if n in Q.M:R.append((n,Q.M[n],z[k]))
    return R
import importlib
if __name__=="__main__":
    for S in("wa","clean","phone","ikh"):
        c=collections.Counter()
        for n,(s,a,lo,hi,bad,who,lab),L in load(S)[::3]:
            P=J.REF[s,a]["p"].split("|");F=fol.Fol(P);W,seg=F.path(L,lo);w=[x[0] for x in seg];c["words"]+=hi-lo;c["clips"]+=1;ok=w==list(range(lo,hi));c["clean path"]+=ok
            for x,y in zip(w,w[1:]):c["skip"]+=y>x+1;c["back"]+=y<=x
            if not ok and c["shown"]<4:c["shown"]+=1;print(S,n,lo,hi,w)
        print(S,dict(c))
