# small trial: run 4's ear taught by itself (longer blocks, clean sound) on phone and room sound, plus planted mistakes: noon said where it should merge, qalqalah cut off, and the old kinds
import sys,os,glob,time,json;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
_a=sys.argv;sys.argv=["x","0","1","fr4"]
import aio5 as X,aio_exp1 as A,aio_exp2 as B,distill as D,torch,numpy as np,random,ear,judge2 as J
sys.argv=_a;W="/home/user/w/";V=J.V;NM,N,LR=sys.argv[1],int(sys.argv[2]),float(sys.argv[3]);PL=float(sys.argv[4])
def merges(it):
    """places k (first of a doubled lam or raa) where a noon before was merged into it"""
    ids=[i for i,_ in it["seq"]];pl=ear.place(ids)
    if not pl:return []
    s,a,lo,hi=pl;x=J.REF[s,a];p=x["p"].split("|");i=ear.P.index((s,a,lo));out=[];j=i-1;k=0
    lt=lambda q:V[q].replace("ں","ن").replace("۾","م")
    while k<len(ids):
        c=lt(ids[k])
        if c in J.CON:
            e=k
            while e+1<len(ids) and lt(ids[e+1])==c:e+=1
            j+=1
            if j>=len(ear.T) or ear.T[j]!=c:return out
            if c in"لر" and e-k>=1 and j>i and ear.P[j][:2]==ear.P[j-1][:2] and ear.P[j][2]==ear.P[j-1][2]+1:
                w=ear.P[j][2]-1;tan=any(t in x["w"][w][-4:] for t in"ًٌٍ");q=x["waqf"][w][0][-1]
                if (tan or q=="ن") and p[w][-1] not in"نمں":out.append((k,e+1))
            k=e+1
        else:k+=1
    return out
class Cut(B.Cutter):
    def options(s,it,kind,rng):
        q=it["seq"];ids=[i for i,_ in q]
        if kind=="qalq":
            c=[k for k in range(2,len(q)-2) if V[ids[k]]=="ڇ"]
            if not c:return
            k=c[int(rng.integers(len(c)))];return k,k+1,[],s._onset(it,k),s._onset(it,k+1),[]
        if kind=="noon":
            c=merges(it);t=[z for (w,a,b),d in s.near.items() if w==it["who"] for z in d.get("ن",[])]
            if not c or not t:return
            k,e=c[int(rng.integers(len(c)))];d,j=t[int(rng.integers(len(t)))];a=s._onset(it,k);b=s._mid(it,k+(e-k)//2)
            if b<=a:return
            z=d["x"][s._at(d,d["seq"][j][1]-.5):s._at(d,d["seq"][j][1]+1.5)];z=np.tile(z,1)*(D._rms(it["x"][max(0,a-800):b])/max(1e-4,D._rms(z)))
            return k,e,[J.ID["ن"],ids[k]],a,b,[z]
        return super().options(it,kind,rng)
fit0=lambda x:1.2*16000<len(x)<11*16000
def items():
    I=[]
    for f in sorted(glob.glob(W+"un/*.pt")):I.append(A.items_of(f,0,D.test_skeletons()))
    return I
def clips(seed,B_=4):
    rng=np.random.default_rng(seed);S=[(i,Cut(i,V)) for i in items()];MG=[[z for z in i if fit0(z['x']) and merges(z)] for i,_ in S];print('with a merged noon',[len(z) for z in MG],'of',[len(i) for i,_ in S],flush=True);free=X.retasy("/tmp/aio4",lambda u,n:W+"retasy/"+n.split("-")[1],False)[1] if 0 else FREE;pool=[];vo=[];fit=lambda x:1.2*16000<len(x)<11*16000;st={}
    while 1:
        it_,c=S[int(rng.integers(len(S)))];it=it_[int(rng.integers(len(it_)))];u=rng.random();x=it["x"];seq=None
        if not fit(x):continue
        if u<PL:
            z=rng.random();kd=("noon",) if z<.35 else ("qalq",) if z<.65 else B.KINDS;it=MG[[q is it_ for q,_ in S].index(True)][int(rng.integers(10**6))%len(MG[[q is it_ for q,_ in S].index(True)])] if kd==("noon",) else it;got=c.make(it,rng,kd,3)
            if not got:continue
            x,seq,did=got
            for z in did:st[z[0]]=st.get(z[0],0)+1
            if not fit(x):continue
        elif u<PL+.2 and free:x=free[int(rng.integers(len(free)))].astype(np.float32)/32767
        if not fit(x):continue
        y,_,x=D.augment(np.asarray(x,np.float32),torch.zeros(max(1,len(x)//640),2),rng,vo,.7,with_plain=True);vo.append(np.asarray(x,np.float32));del vo[:-24];a,b=X.M.mel(x),X.M.mel(y)
        if a.shape!=b.shape:continue
        pool.append((a,b,seq))
        if len(pool)>=B_*8:
            pool.sort(key=lambda p:p[0].shape[1]);g=[pool[i:i+B_] for i in range(0,len(pool),B_)]
            for q in rng.permutation(len(g)):yield X.collate(g[q]),st
            pool=[]
if __name__=="__main__":
    torch.set_num_threads(4);torch.manual_seed(5);m=X.M.load(W+"ctr/fr4.pt");base=X.M.load(W+"ctr/fr4.pt").eval()
    for p in base.parameters():p.requires_grad_(False)
    FREE=X.retasy("/tmp/aio4",lambda u,n:W+"retasy/0.parquet",True)[1] if 0 else []
    C=clips(7);o=torch.optim.AdamW(m.parameters(),lr=LR,weight_decay=.01);avg=B.Average(m,.98);H=[];t=time.time()
    for i in range(N):
        for g in o.param_groups:g["lr"]=LR*min(1,(i+1)/15)*max(.1,.5*(1+np.cos(np.pi*i/N)))
        b,st=next(C);l,c,k=X.loss_of(m,base,b,6,"cpu","cpu",kd=2.);o.zero_grad();l.backward();torch.nn.utils.clip_grad_norm_(m.parameters(),1.);o.step();avg.add(m);H.append((c,k))
        if i%10==9:print(i+1,np.mean(H[-10:],0).round(3),round((time.time()-t)/(i+1),1),"s/step",st,flush=True)
    torch.save(avg.m.state_dict(),W+f"ctr/{NM}.pt")
