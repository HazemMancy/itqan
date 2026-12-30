import sys,collections,numpy as np;sys.path[:0]=["/home/user/w/s"];from foltest import *;import multiprocessing as mp
def passage(s,a,k=4):
    P=[];off=0;n=max(x for y,x in J.REF if y==s)
    for q in range(max(1,a-k),min(n,a+k)+1):
        if q==a:off=len(P)
        P+=J.REF[s,q]["p"].split("|")
    return P,off
def run(a):
    S,part=a;rng=np.random.default_rng(part);R=load(S);c=collections.Counter();pool=[]
    for i,(n,(s,a,lo,hi,bad,who,lab),L) in enumerate(R):
        if i%3!=part or any(b for b in bad if b) or hi-lo<4:continue
        P,off=passage(s,a);F=fol.Fol(P);_,seg=F.path(L,off+lo);w=[x[0] for x in seg];full=list(range(off+lo,off+hi));c["right clips"]+=1;c["right words"]+=hi-lo
        if w!=full:c["right clips with an alarm"]+=1;continue
        b=[x[1] for x in seg];cut=lambda i:0 if i<=0 else (seg[i-1][2]+seg[i][1]+1)//2          # between words
        m=len(seg)
        for k in(1,2,3):
            if m<k+3:continue
            i=int(rng.integers(1,m-k-1));X=np.concatenate([L[:cut(i)],L[cut(i+k):]]);w=[x[0] for x in F.path(X,off+lo)[1]];c[f"skip {k}"]+=1;c[f"skip {k} seen"]+=w==full[:i]+full[i+k:];miss=set(full)-set(w);c[f"skip {k} seen, same words"]+=miss==set(full[i:i+k])
            i=int(rng.integers(k,m));X=np.concatenate([L[:cut(i)],L[cut(i-k):]]);w=[x[0] for x in F.path(X,off+lo)[1]];c[f"back {k}"]+=1;c[f"back {k} seen"]+=w==full[:i]+full[i-k:];c[f"back {k} nothing called missed"]+=set(full)<=set(w)
        # another word in place of one: said by the same clip elsewhere
        if m>=6:
            i,j=2,int(rng.integers(3,m-1));D=L[cut(j):cut(j+1)];X=np.concatenate([L[:cut(i)],D,L[cut(i+1):]]);w=[x[0] for x in F.path(X,off+lo)[1]];c["other word"]+=1;c["other word: place kept after it"]+=w[-2:]==full[-2:]
    return S,c
if __name__=="__main__":
    with mp.Pool(4) as p:r=p.map(run,[(S,k) for S in("wa","clean","phone","ikh") for k in range(3)],1)
    for S in("wa","clean","phone","ikh"):
        c=sum((x for s,x in r if s==S),collections.Counter());print(S,{k:v if not any(z in k for z in("seen","kept","nothing")) else "%d%%"%round(100*v/max(1,c[" ".join(k.split()[:2])] if k[:5]!="other" else c["other word"])) for k,v in sorted(c.items())})
