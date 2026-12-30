import sess,numpy as np,collections
z=np.load("/home/user/w/rep/istlong.npz");C=collections.Counter();lat=[]
def go(L,ay):
    S=sess.Session(ay,0,None,True,True);seg={}
    for t in range(0,len(L),6):
        S.feed(L[t:t+6])
        for g in S.seg:seg[S.idx[g[0]] if not S.bas[g[0]] else -1-g[0]]=(g[1],g[2])
    return S.out,seg
for n in z.files:
    r,q,k,p=n.split("|");s,a=map(int,q.split(":"));ay=[(s,a+i) for i in range(int(k) if s!=2 else 1)];L=z[n]
    o,seg=go(L,ay);C[p,"right told"]+=bool(o)
    if o:print("RIGHT",n,[(x["word"],x["kind"]) for x in o])
    for c in(1,2):
        if 0 in seg and c in seg:
            a0=(seg[0][0]-1);b0=seg[c][0]-1;M=np.concatenate([L[:a0],L[b0:]]);o2,_=go(M,ay);g=[(x["word"],x["upto"] if "upto" in x else None,x["kind"]) for x in o2];ok=any(x[2]=="S" and x[0]==0 for x in g);C[p,c,"told" if ok else "marked" if g else "lost"]+=1
            if [x for x in g if x[2]!="S" ]:print(n,c,g)
print(sorted(C.items(),key=str))
