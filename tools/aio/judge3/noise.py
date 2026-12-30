import json
import sys;sys.path[:0]=["/home/user/w/s"];sys.argv=["j3fit.py","x","fr4@6"];import j3fit as F,glob
from j3mix import *
class Off(nn.Module):
    def __init__(s,n,o):super().__init__();s.n=n;s.o=torch.tensor([float(o.get(k,0)) for k in KS])
    def forward(s,k,y,x):return s.n(k,y,x)-s.o[k]
if __name__=="__main__":
    n=[]
    for d in torch.load(W+"rep/j3C-fr4.pt"):z=Net();z.load_state_dict(d);n.append(z.eval())
    N=Off(Mix(n,.25),dict(g=3,d=3,m=3,l=3))
    T=sum((F.test(("noise",f))[1] for f in glob.glob(W+"lp2/noise-fr4@6*")),[]);D,B,_=words(N,T);g=np.array([v for q,v in D.items() if B[q][4] is False]);h=np.array([v for q,v in D.items() if B[q][4]]);print("noise",len(g),len(h),"limit 0: false %.1f caught %.0f"%(100*np.mean(g>0),100*np.mean(h>0)),{q:round(float(100*np.mean(h>np.quantile(g,1-q/100)))) for q in(.5,1)})
    TT=pickle.load(open(W+"rep/j3te-fr4.pkl","rb"))
    for s in("wa","ikh","phone","clean"):
        D,B,_=words(N,TT[s]);f=lambda b:s!="ikh" or int(b[1][1:])%5==0;g=np.array([v for q,v in D.items() if B[q][4] is False and f(B[q])]);h=np.array([v for q,v in D.items() if B[q][4] and f(B[q])]);print(s,"limit 0: false %.1f caught %.0f"%(100*np.mean(g>0),100*np.mean(h>0)))
    KEEP=set(o["n"] for o in json.load(open(W+"ct2/list.json"))[::4]);X={};Y={}
    for r in pickle.load(open(W+"rep/cmp.pkl","rb")):
        if r[1]=="noise" and r[0] in("run3","run3live") and r[4].split(".")[0] in KEEP:X.setdefault((r[4],r[5]),[]).append(r[7]);Y[r[4],r[5]]=r[6]
    v={k:np.mean(z) for k,z in X.items()};g=np.array([x for k,x in v.items() if Y[k] is not None and not Y[k]]);h=np.array([x for k,x in v.items() if Y[k]]);print("app now, noise",len(g),len(h),{t:"false %.1f caught %.0f"%(100*np.mean(g>t),100*np.mean(h>t)) for t in(.981,.928,.905)})
