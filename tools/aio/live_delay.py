"""How soon can a mistake be judged? The recitation is fed as it would come in (a new look every STEP s, each look hears all
the audio so far, at most 8 s) and the ayah's text is scored with an open end. Raw results per look are saved."""
import sys,json,numpy as np,pickle,os
sys.argv=[sys.argv[0]]+sys.argv[1:];S=os.path.dirname(os.path.abspath(__file__))
src=open(S+"/mistakes.py").read().split("if __name__")[0]
exec(src)
STEP=.2
def score_open(lp,words,first=0):
    """slot posteriors with the time each haraka was heard; text may stop anywhere. -> [(word,e,q[3],t_heard)], E(t)"""
    Sl=lat.slots(words);id={c:k for k,c in enumerate(ch) if c}
    P=np.exp(lp);P/=P.sum(1,keepdims=True);P=(1-lat.SMOOTH)*P+lat.SMOOTH/P.shape[1]
    ci=[id[c] for c in lat.CONS];fill=[0]+[k for k in range(1,len(ch)) if k not in set(ci) and k not in vi]
    F=P[:,fill].sum(1);anyc=P[:,ci].sum(1);n=len(Sl);nt=len(P);em=np.zeros((nt,n,4));pr=np.zeros((n,4));ep=np.zeros(n)
    for s,(k,opt,e,w,x) in enumerate(Sl):
        ep[s]=e
        for o,(c,q) in enumerate(opt.items()): em[:,s,o]=P[:,id[c]];pr[s,o]=q
        if len(opt)==1 and next(iter(opt)) in lat.CONS:
            em[:,s,3]=np.maximum(anyc-em[:,s,0],1e-7)*.3;pr[s,3]=max(0,1-e-pr[s,0])
    # skipped slots as one matrix: K[a,b] = product of ep over a..b-1
    K=np.zeros((n+1,n+1))
    for a in range(n+1):
        K[a,a]=1
        for b in range(a+1,min(n+1,a+7)): K[a,b]=K[a,b-1]*ep[b-1]
    a_=np.zeros((n,4));g=np.zeros(n+1);ent=np.zeros((nt,n,4));c=np.zeros(nt)
    for t in range(nt):
        if t==0: base=np.zeros(n+1);base[0]=1
        else: base=g.copy();base[1:]+=a_.sum(1)
        r=base@K;ent[t]=r[:n,None]*pr*em[t];a_=ent[t]+a_*em[t];g=base*F[t];z=a_.sum()+g.sum();c[t]=z;a_/=z;g/=z;ent[t]/=z
    bA=np.ones((n,4));bG=np.ones(n+1);post=np.zeros((n,4));tm=np.zeros((n,4))
    for t in range(nt-1,-1,-1):
        m=ent[t]*bA;post+=m;tm+=m*t
        if t==0:break
        x=np.zeros(n+1);x[:n]=(pr*em[t]*bA).sum(1);x=K@x;gG=F[t]*bG
        bA,bG=(em[t]*bA+(x[1:]+gG[1:])[:,None])/c[t],(x+gG)/c[t]
    out=[(w,E.VI[x],post[s,:3].astype(np.float32),float((tm[s,:3].sum()/max(1e-9,post[s,:3].sum()))*.02)) for s,(k,o,e,w,x) in enumerate(Sl) if k in "vw"]
    dev=np.cumsum(np.log(P.max(1)))-np.cumsum(np.log(c))
    return out,dev[::5].astype(np.float32)
def looks(x,W,m,t0,t1):
    R=[]
    for T in np.arange(t0,t1,STEP):
        y=x[:int(T*16000)]
        if len(y)<8000: continue
        lp,_=model(m).logp(y.astype(np.float32));lp=lp.astype(float)[20:]   # the 0.4 s of lead silence dropped
        lp=lp[:max(1,len(y)//320)]
        R.append((float(T),)+score_open(lp,W))
    return R
def cond(x,c,n): return x if c=="clean" else phone(x,n)
def spliced(c):
    r=c["r"];ho,i=tuple(c["host"][0]),c["host"][1];h=aud(r,ho);hb=bounds(h,T[ho],i);k,j=tuple(c["donor"][0]),c["donor"][1];d=aud(r,k);db=bounds(d,T[k],j)
    if not hb or not db:return None
    return ho,i,h,hb,join(h,hb,d,db),(hb[0]+db[1]-db[0])/16000,d,db
if __name__=="__main__":
    part,N,m,cd=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3],sys.argv[4];out=[];lim=int(sys.argv[5]) if len(sys.argv)>5 else 999
    todo=[q for q in list(enumerate(P))[part::N]][:lim]
    for n,c in todo:
        s=spliced(c)
        if not s: continue
        ho,i,h,hb,y,end,d,db=s;W=K[ho]
        if len(y)/16000>12: continue
        res=dict(n=n,ho=ho,i=i,end=end)
        res["haraka"]=looks(cond(y,cd,n),W,m,end-.2,min(len(y)/16000+.01,end+2.01))
        # a wrong word: another word of the reciter (the donor's neighbour) in its place; a skipped word: cut out
        nb=bounds(d,T[tuple(c["donor"][0])],c["donor"][1]-1) if c["donor"][1]>1 else None
        if nb:
            z=join(h,hb,d,nb);e2=(hb[0]+nb[1]-nb[0])/16000;res["word_end"]=e2;res["wrong_text"]=(W[i],T[tuple(c["donor"][0])][c["donor"][1]-1])
            res["wrong"]=looks(cond(z,cd,n),W,m,hb[0]/16000+.2,min(len(z)/16000+.01,e2+2.01))
        z=np.concatenate([h[:hb[0]],h[hb[1]:]]);res["skip_at"]=hb[0]/16000
        res["skip"]=looks(cond(z,cd,n),W,m,hb[0]/16000+.2,min(len(z)/16000+.01,hb[0]/16000+2.6))
        res["right"]=looks(cond(h,cd,n),W,m,.6,len(h)/16000+.01)
        out.append(res);pickle.dump(out,open(f"/home/user/w/rep/live-{m}-{cd}-{part}.pkl","wb"))
    print("done",part,len(out))
