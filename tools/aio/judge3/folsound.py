# the follower on really cut sound: words left out, said twice, read by the ear afresh
import sys;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"];from folplant import *
import aio4_model as M,torch
def xf(a,b,n=80):
    n=min(n,len(a),len(b));w=np.linspace(0,1,n,dtype=np.float32);return np.concatenate([a[:len(a)-n],a[len(a)-n:]*(1-w)+b[:n]*w,b[n:]])
def go(k):
    torch.set_num_threads(1);m=M.load("ctr/fr4.pt").eval();c=[];rng=np.random.default_rng(k)
    for S in("wa","phone"):
        R=[r for r in load(S) if not any(b for b in r[1][4] if b) and r[1][3]-r[1][2]>=6][k::4]
        for n,(s,a,lo,hi,bad,who,lab),L in R[:20]:
            x=np.fromfile(f"wa/{n}.f16",np.float16).astype(np.float32) if S=="wa" else np.fromfile(f"ct2/{n.split('.')[0]}.phone.f32",np.float32);P,off=passage(s,a);F=fol.Fol(P);_,seg=F.path(L,off+lo);w=[t[0] for t in seg];full=list(range(off+lo,off+hi))
            if w!=full:continue
            mm=len(seg);at=lambda i:int(np.clip(((seg[i-1][2]+seg[i][1]+1)/2+rng.uniform(-1.5,1.5))*640,0,len(x))) if i>0 else 0
            for q in(1,2):
                i=int(rng.integers(1,mm-q));c.append((S,"skip",q,s,a,off+lo,full,i,M.read(m,xf(x[:at(i)],x[at(i+q):]),6).astype(np.float16)))
                i=int(rng.integers(q,mm));c.append((S,"twice",q,s,a,off+lo,full,i,M.read(m,xf(x[:at(i)],x[at(i-q):]),6).astype(np.float16)))
    return c
if __name__=="__main__":
    import pickle
    with mp.Pool(4) as p:pickle.dump(sum(p.map(go,range(4)),[]),open("rep/folsound.pkl","wb"))
