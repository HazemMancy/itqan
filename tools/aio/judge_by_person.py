import pickle,sys,numpy as np
sys.path[:0]=["/home/claude/itqan/training"];sys.dont_write_bytecode=True;import aio_real as R
Q=R.K.text();D=pickle.load(open("/home/user/w/rep/sj.pkl","rb"));MS=[m for m in("run1","run2","run3","avg25","avg50","avg75","hisn")]
TH=np.array([.5,.6,.7,.8,.9]);TS=np.array([.3,.5,.7,.8,.9,.95,1.01])
def words(o,L):
    n=len(Q[112,o["v"]]);x=np.zeros((n,2))
    for a,b,q,no in L:
        if b==-2:x[a,1]=max(x[a,1],max(q[1],q[2],q[3]),no)
        elif b<0:x[a,0]=max(x[a,0],q[1],no)
        else:x[a,0]=max([x[a,0],no]+[q[k] for k in range(3) if k!=b])
    return x
who=[];lab=[];kind=[];X={m:[] for m in MS};info=[]
for f,o,S in D:
    x={m:words(o,S[m]) for m in MS}
    for k,w in enumerate(Q[112,o["v"]]):
        who.append(o["who"]);lab.append(R.bare(w) in o["said"]);kind.append(o["kind"]);info.append((f,o,k))
        for m in MS:X[m].append(x[m][k])
who,lab,kind=map(np.array,(who,lab,kind));X={m:np.array(v) for m,v in X.items()}
if __name__=="__main__":
    P=np.unique(who);fold=dict(zip(np.random.default_rng(3).permutation(P),np.arange(len(P))%5));fo=np.array([fold[w] for w in who]);rng=np.random.default_rng(1)
    boots=[rng.choice(P,len(P)) for _ in range(400)];ix={p:np.where(who==p)[0] for p in P}
    for F in(.02,.03,.04):
        for suk in(0,1):
            hits={}
            for m in MS:
                h=np.zeros(len(who),bool);pick=[]
                for f in range(5):
                    tr=fo!=f;best=(-1,)
                    for a in list(np.arange(.4,.96,.02))+[.97,.98,.99,.995,.999,1.01]:
                        for b in(TS if suk else[1.01]):
                            z=(X[m][:,0]>=a)|(X[m][:,1]>=b)
                            if z[tr&~lab].mean()<=F:best=max(best,(z[tr&lab].sum(),-z[tr&~lab].sum(),a,b))
                    a,b=best[2:];h|=(fo==f)&((X[m][:,0]>=a)|(X[m][:,1]>=b));pick.append((round(a,2),b))
                hits[m]=h
            print(f"limit {F:.0%} sukoon judged: {bool(suk)}")
            for m in MS:
                h=hits[m];B=[np.concatenate([ix[p] for p in b]) for b in boots]
                d=[h[i][lab[i]].mean()*100 for i in B];e=[(h[i][lab[i]].mean()-hits["run2"][i][lab[i]].mean())*100 for i in B]
                print(f"  {m:6s} caught {h[lab].sum()}/{lab.sum()} = {100*h[lab].mean():.1f}% [{np.percentile(d,2.5):.0f},{np.percentile(d,97.5):.0f}] minus run2 [{np.percentile(e,2.5):.1f},{np.percentile(e,97.5):.1f}] | right flagged {h[~lab].sum()}/{(~lab).sum()} = {100*h[~lab].mean():.2f}%  | test50 {h[lab&(kind=='test')].sum()} new62 {h[lab&(kind=='new')].sum()}")
