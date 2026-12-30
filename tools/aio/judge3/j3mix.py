import sys;sys.path[:0]=["/home/user/w/s"];from j3net import *
import j3net
TH=dict(c=.9,v=.9,o=.4,e=.5,g=.5,d=.4,m=.5,l=.5);lg=lambda x:np.log((x+1e-4)/(1-x+1e-4))
class Mix(nn.Module):
    def __init__(s,ns,w2):super().__init__();s.ns,s.w=nn.ModuleList(ns),w2;s.th=torch.tensor([float(lg(TH.get(k,.5))) for k in KS])
    def forward(s,k,y,x):a=torch.stack([n(k,y,x) for n in s.ns]).mean(0);return (1-s.w)*a+s.w*(x[:,0]-s.th[k])
if __name__=="__main__":
    nm=sys.argv[1];R=pickle.load(open(W+f"rep/j3tr-{nm}.pkl","rb"));TT=pickle.load(open(W+f"rep/j3te-{nm}.pkl","rb"))
    I=[r for r in TT["ikh"] if int(r[1][1:])%5];X=[];Y=[]
    for r in I:
        if r[4] is False and KS[r[5]] in "cvogdmle":X.append(r);Y.append(0.)
        elif r[4] and r[3]==3 and KS[r[5]]=="v" and K.V[r[6][1]]=="ف":X.append(r);Y.append(1.)
    a,b,c=arr(X,5,6);t=torch.tensor(Y);print("judge 2 rule alone (all kinds)");rep(Mix([Net()],1.),TT)
    A=[fit(R,seed=i,ep=8) for i in range(3)];print("== natural x3");rep(Mix(A,0),TT);print("== natural x3 + judge 2 (.4)");rep(Mix(A,.4),TT)
    q=torch.randperm(len(t))[:6000];q=torch.unique(torch.cat([q,torch.where(t>0)[0]]));B=[fit(R,seed=i,ep=8,extra=(a[q],b[q],c[q],t[q])) for i in range(3)];print("== Ikhlas x3");rep(Mix(B,0),TT);print("== Ikhlas x3 + judge 2 (.4)");rep(Mix(B,.4),TT)
    torch.save([n.state_dict() for n in B],W+f"rep/j3B-{nm}.pt")
