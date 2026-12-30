from syn import *
import random
random.seed(3)
# prelude pieces from the Libyan readers: isti'adha+basmala, cut where 83:1 begins
def prel():
    out=[]
    for n,L in O.items():
        x=rec3.RecI([(83,1),(83,2),(83,3)],0,None);segs=None
        for t in range(0,len(L),6):
            x.feed(L[t:t+6]);s=x.seg
            if s and any(x.W[z[0]][:2]==(83,1) for z in s) :segs=s;break
        if not segs:continue
        z=[q for q in x.f.segs(60)];z=[(x.W[q[0]+x.base],q[1]+x.f0,q[2]+x.f0) for q in z];k={q[0][:2] for q in z}
        if (0,1) in k and (1,1) in k and sum(q[0][:2]==(1,1) for q in z)==4 and sum(q[0][:2]==(0,1) for q in z)==5:
            c=next(q[1] for q in z if q[0][:2]==(83,1));i=[q[2] for q in z if q[0]==(0,1,4)][0]+3;out.append((L[:c-1],L[:i],L[i:c-1]))
    return out
def job(a):
    kind,n,pre,seed=a;o=C[n];q=(o["s"],o["a"]);L=LP[n];w=o["w"];nw=len(J.REF[q]["w"]);r=[]
    for c in("base","i18"):
        if kind in("isti+bas","isti","none"):d,_=go(c,np.concatenate([pre,L]) if pre is not None else L,[q])
        elif kind=="midstart":
            e=segend(L,[q],2);d,_=go(c,np.concatenate([pre,L[max(0,e[0]-1):]]),[q],2)
            d={k-0:v for k,v in d.items()}
        elif kind=="repeat":d,x=go(c,np.concatenate([L,blank(12),L]),[q])
        elif kind=="repeat-wrong2":
            d,x=go(c,np.concatenate([LP[pre],blank(12),L]),[q])
        elif kind=="firstdrop":
            e=segend(L,[q],1);d,_=go(c,L[max(0,e[0]-1):],[q])
        lo=2 if kind=="midstart" else 0
        r.append((sum(d.get(i,-99)>0 for i in range(lo,nw) if i!=w),sum(d.get(i,-99)<=-50 for i in range(lo,nw)),nw-lo-(w>=0),d.get(w,-99)>0 if w>=0 else None))
    return kind,o["s"]==9,r
if __name__=="__main__":
    P=prel();print("preludes",len(P));cor=[n for n in LP if C.get(n,{}).get("kind")=="cor"];mis=[n for n in LP if C.get(n,{}).get("kind")=="mis"]
    s1=[n for n in LP if n in C and C[n]["s"]==1];s9=[n for n in cor if C[n]["s"]==9];print("surah1 clips",len(s1),"surah9",len(s9))
    A=[]
    for n in random.sample(cor,120)+random.sample(mis,80)+s9:
        for k,j in(("none",None),("isti+bas",0),("isti",1),("midstart",0),("midstart",1),("repeat",None)):
            if k=="midstart" and (C[n]["w"] in(0,1,2) or len(J.REF[C[n]["s"],C[n]["a"]]["w"])<5):continue
            A.append((k,n,random.choice(P)[j] if j is not None else None,0))
    with mp.Pool(4) as p:R=p.map(job,A,4)
    G=collections.defaultdict(list)
    for k,s,r in R:G[k,"surah 9" if s else "other"].append(r)
    for k,v in G.items():
        print(k,len(v),"; ".join("%s false %d/%d unscored %d caught %d/%d"%(c,sum(r[i][0] for r in v),sum(r[i][2] for r in v),sum(r[i][1] for r in v),sum(bool(r[i][3]) for r in v),sum(r[i][3] is not None for r in v)) for i,c in enumerate(("base","new"))))
    # al-Fatiha: isti'adha then 1:1 read as basmala
    f=collections.Counter()
    for a,b,c in P:
        for nm,L in(("isti+1:1",a),("1:1 only",c)):
            for cl in("base","i18"):
                d,_=go(cl,np.concatenate([L,blank(15)]),[(1,1)]);f[nm,cl,"false"]+=sum(v>0 for v in d.values());f[nm,cl,"unscored"]+=sum(d.get(i,-99)<=-50 for i in range(4));f[nm,cl,"n"]+=4
    print(dict(f))
