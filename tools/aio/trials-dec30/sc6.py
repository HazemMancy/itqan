import sys,pickle,json,collections,numpy as np,torch;sys.path[:0]=["/home/user/w/s"]
from j3mix import *
class Off(nn.Module):
    def __init__(s,n,o):super().__init__();s.n=n;s.o=torch.tensor([float(o.get(k,0)) for k in KS])
    def forward(s,k,y,x):return s.n(k,y,x)-s.o[k]
def nets(p):
    n=[]
    for d in torch.load(W+p):z=Net();z.load_state_dict(d);n.append(z.eval())
    return Off(Mix(n,.25),dict(g=3,d=3,m=3,l=3)),Mix(n,0),Mix(n,1.)
IK=json.load(open(W+"rep/ikmeta.json"))
import re
bare=lambda w:re.sub("[^ءبتثجحخدذرزسشصضطظعغفقكلمنهوي]","",w);QW=[{0:"قل",3:"حد"},{1:"لصمد"},{1:"يلد",3:"يولد"},{4:"حد"}]
def qlab(f,w):
    o=IK[f];b=QW[o["v"]-1].get(w);return None if b is None else 1 if b in [bare(z) for z in o["echo"]] else 0
def run(nm,np_="rep/j3C-fr4.pt",show=1):
    N,N0,N1=nets(np_);TT=pickle.load(open(W+f"rep/j3te-{nm}.pkl","rb"));O={}
    for S in("wa","ikh","phone","clean"):
        D,B,_=words(N,TT[S]);O[S]={k:(v,B[k][4],B[k][1]) for k,v in D.items() if B[k][4] is not None and (S!="ikh" or int(B[k][1][1:])%5==0)}
    A={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};X={}
    for S in TT:
        k,y,x=arr(TT[S],5,6)
        with torch.no_grad():a,b=N0(k,y,x).numpy(),N1(k,y,x).numpy()
        for r,u,v in zip(TT[S],a,b):
            kd=KS[r[5]]
            if kd in"AQ":X.setdefault((S,kd),[]).append((r[0],r[3],r[4],u,v))
    return O,X,A
if __name__=="__main__":
    base,XB,A=run("fr4")
    def lim(O,q):
        x=np.concatenate([[v for v,b,_ in O[S].values() if not b] for S in O]);w=np.concatenate([np.full(sum(not b for _,b,_ in O[S].values()),1/sum(not b for _,b,_ in O[S].values())) for S in O])/len(O);i=np.argsort(-x);return x[i][np.searchsorted(np.cumsum(w[i]),q/100)]
    for a in sys.argv[1:]:
        nm,_,npth=a.partition(":");O,X,_=run(nm,npth or "rep/j3C-fr4.pt");C={S:[k for k in O[S] if k in base[S]] for S in O};print("==",a)
        for tag,Z in(("fr4",base),(nm,O)):
            Z={S:{k:Z[S][k] for k in C[S]} for S in Z}
            print("  %-6s"%tag," | ".join("%s%%: "%q+" ".join("%s %.2f/%.1f"%(S,100*np.mean([v>t for v,b,_ in Z[S].values() if not b]),100*np.mean([v>t for v,b,_ in Z[S].values() if b])) for S in Z) for q in(.5,1) for t in[lim(Z,q)]),"| AUC",{S:round(float(np.mean([(h>g)+.5*(h==g) for h in [v for v,b,_ in Z[S].values() if b] for g in np.random.default_rng(0).choice([v for v,b,_ in Z[S].values() if not b],800)])),4) for S in Z})
        for tag,Y in(("fr4",XB),(nm,X)):
            o=[]
            for u,kd in(("Idgham_NoGhunnah","A"),("Qalqala","Q")):
                M={}
                for n,w,b,p0,p1 in Y["wa",kd]:M[n,w]=max(M.get((n,w),-99),p0)
                bad=np.array([max([M.get((n,w-q["lo"]),-99) for w in q["bad"] if w is not None]) for n,q in A.items() if q["sub"]==u and q["wrong"]]);g=np.array([p for n,w,b,p,_ in Y["wa",kd] if not A[n]["wrong"]]+[p for S in("phone","clean") for n,w,b,p,_ in Y[S,kd] if b is False]);o.append((u,"AUC %.3f"%np.mean([(h>g).mean() for h in bad]),[round(100*np.mean(bad>np.quantile(g,1-q/100))) for q in(1,2,5)]))
            q=[(qlab(f,w),p) for f,w,b,p,_ in Y["ikh","Q"] if IK[f]["who"]%5==0];g=np.array([p for l,p in q if l==0]);h=np.array([p for l,p in q if l==1])
            print("  ",tag,o,"learners qalqalah %d/%d AUC %.3f"%(len(g),len(h),np.mean((h[:,None]>g)+.5*(h[:,None]==g))),[round(100*np.mean(h>np.quantile(g,1-z))) for z in(.02,.05,.1)])
