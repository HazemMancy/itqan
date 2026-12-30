import sys,pickle,numpy as np,torch,torch.nn as nn,collections
W="/home/user/w/";sys.path[:0]=[W+"s"];import judge3 as K
KS=K.KS;WORD=[i for i,k in enumerate(KS) if k in "cvogdmle"]
class Net(nn.Module):
    def __init__(s,h=48,d=6):super().__init__();s.k=nn.Embedding(len(KS),8);s.e=nn.Embedding(K.NSYM,d);s.a=nn.Linear(8+4*d+K.NF,h);s.b=nn.Linear(h,h);s.c=nn.Linear(h,1);s.register_buffer("m",torch.zeros(K.NF));s.register_buffer("v",torch.ones(K.NF))
    def forward(s,k,y,x):z=torch.cat([s.k(k),s.e(y).flatten(1),((x-s.m)/s.v).clamp(-6,6)],1);return s.c(torch.relu(s.b(torch.relu(s.a(z)))))[:,0]
def arr(R,ik,iy):return torch.tensor([r[ik] for r in R]),torch.tensor([r[iy] for r in R]),torch.tensor(np.array([r[iy+1] for r in R],np.float32))
def fit(R,seed=0,ep=12,extra=None):
    torch.manual_seed(seed);k,y,x=arr(R,3,4);t=torch.tensor([float(r[2]) for r in R]);w=torch.ones(len(t))
    if extra:
        a,b,c,l=extra;n0=len(t);k=torch.cat([k,a]);y=torch.cat([y,b]);x=torch.cat([x,c]);t=torch.cat([t,l]);w=torch.cat([w,torch.full((len(l),),3.)])
    n=Net();n.m=x.mean(0);n.v=x.std(0)+1e-3;o=torch.optim.AdamW(n.parameters(),lr=3e-3,weight_decay=.01);N=len(t);B=1024;S=ep*(N//B)
    i=0
    for e in range(ep):
        for q in torch.randperm(N)[:N//B*B].view(-1,B):
            for g in o.param_groups:g["lr"]=3e-3*.5*(1+np.cos(np.pi*i/S))
            yy=y[q].clone();yy[torch.rand(yy.shape)<.1]=0
            l=(nn.functional.binary_cross_entropy_with_logits(n(k[q],yy,x[q]),t[q],reduction="none")*w[q]).mean();o.zero_grad();l.backward();o.step();i+=1
    return n.eval()
def words(n,T):
    k,y,x=arr(T,5,6)
    with torch.no_grad():s=torch.cat([n(k[i:i+50000],y[i:i+50000],x[i:i+50000]) for i in range(0,len(k),50000)]).numpy()
    D={};B={}
    for r,v in zip(T,s):
        if r[5] in WORD:D[r[0],r[3]]=max(D.get((r[0],r[3]),-99),v);B[r[0],r[3]]=r
    return D,B,s
def rep(n,TT,old=None):
    G={}
    for s in("wa","ikh","ikh held-out","phone","clean","rs"):
        T=TT[s.split()[0]];D,B,_=words(n,T)
        if s=="rs":
            c={}
            for (f,w),v in D.items():c[f]=max(c.get(f,-99),v)
            L={r[0]:r[2] for r in T};g=np.array([v for f,v in c.items() if L[f]=="correct"]);h=np.array([v for f,v in c.items() if L[f]=="in_correct"]);print("  rs AUC %.3f"%np.mean((h[:,None]>g)+.5*(h[:,None]==g)));continue
        f=(lambda b:int(b[1][1:])%5==0) if s=="ikh held-out" else lambda b:True
        g=np.array([v for q,v in D.items() if B[q][4] is False and f(B[q])]);h=np.array([v for q,v in D.items() if B[q][4] and f(B[q])]);G[s]=(g,h);print("  %-13s right %d wrong %d"%(s,len(g),len(h)),"caught",{q:round(float(100*np.mean(h>np.quantile(g,1-q/100))),1) for q in(.25,.5,1,2)})
    for F in(.5,1):
        t=np.quantile(np.concatenate([np.random.default_rng(0).choice(G[s][0],2400) for s in("wa","ikh","phone","clean")]),1-F/100);print("  one limit, %.1f%% over all:"%F,{s:"false %.1f caught %.0f"%(100*np.mean(g>t),100*np.mean(h>t)) for s,(g,h) in G.items()})
if __name__=="__main__":
    nm=sys.argv[1];R=pickle.load(open(W+f"rep/j3tr-{nm}.pkl","rb"));TT=pickle.load(open(W+f"rep/j3te-{nm}.pkl","rb"));print(len(R),"places, changed",sum(r[2] for r in R),collections.Counter(KS[r[3]] for r in R if r[2]))
    # Ikhlas, people not kept for the test: the marks of the word kufuwan's haraka, and every right word
    I=[r for r in TT["ikh"] if int(r[1][1:])%5];X=[];Y=[]
    for r in I:
        if r[4] is False and KS[r[5]] in "cvogdmle":X.append(r);Y.append(0.)
        elif r[4] and r[3]==3 and KS[r[5]]=="v" and K.V[r[6][1]]=="ف":X.append(r);Y.append(1.)
    ex=arr(X,5,6)+(torch.tensor(Y),);print("Ikhlas places",len(Y),sum(Y))
    for name,e in(("natural only",None),("with Ikhlas people",ex)):
        n=fit(R,extra=e);print(name);rep(n,TT);torch.save(n.state_dict(),W+f"rep/j3-{nm}-{'i' if e else 'n'}.pt")
