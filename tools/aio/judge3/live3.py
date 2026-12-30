# judge 3 as it runs live: word w is judged when it is over (+d frames), and again when the next word is over
import sys;sys.path[:0]=["/home/user/w/s"];from j3mix import *
import glob,multiprocessing as mp
import judge2 as J
torch.set_num_threads(1);n=[]
class Off(nn.Module):
    def __init__(s,n,o):super().__init__();s.n=n;s.o=torch.tensor([float(o.get(k,0)) for k in KS])
    def forward(s,k,y,x):return s.n(k,y,x)-s.o[k]
for d in torch.load(W+"rep/j3C-fr4.pt"):z=Net();z.load_state_dict(d);n.append(z.eval())
N=Off(Mix(n,.25),dict(g=3,d=3,m=3,l=3));SETS=("wa","ikh","phone","clean")
def sc(l,s,a,lo,hi,w):
    if len(l)<4:return -20.
    f=[r for r in K.feats(l,K.slots(s,a,lo,hi)) if r[1]==w and r[2] in "cvogdmle"]
    if not f:return -20.
    with torch.no_grad():return float(N(torch.tensor([KS.index(r[2]) for r in f]),torch.tensor([r[3] for r in f]),torch.tensor(np.array([r[4] for r in f],np.float32))).max())
def job(a):
    S0,p,o=a;sys.argv=["x",S0,"fr4@6"];import j2t as Q;z=np.load(p);out=[]
    for i,k in enumerate(z.files):
        q,n1=k.split("|")
        if q!="fr4@6" or n1 not in Q.M or (S0 in("clean","phone") and n1 not in Q.KEEP) or (S0=="ikh" and int(Q.M[n1][5][1:])%5):continue
        s,a,lo,hi,bad,who,lab=Q.M[n1];L=z[k];S=K.slots(s,a,lo,hi);_,tm,_=K.post(L,S);end={}
        for t,y in zip(tm,S):
            if t==t and y[3]<.3:end[y[1]]=max(end.get(y[1],0),t)
        for w in range(lo,hi):
            b=bad[w-lo]
            if b is None or w not in end:continue
            e=end[w];r=[sc(L[:int(e)+1+d],s,a,max(lo,w-3),w+1,w) for d in(3,6,9)];nx=min(w+2,hi)
            r.append(sc(L[:int(end.get(w+1,e+12))+1+6],s,a,max(lo,w-3),nx,w));out.append((S0,bool(b),n1,w,e,end.get(w+1,e+12),r))
    return out
if __name__=="__main__":
    F=[(s,f,0) for s in SETS for f in glob.glob(W+f"lp2/{s}-fr4@6-*")]
    with mp.Pool(4,maxtasksperchild=1) as p:R=sum(p.imap_unordered(job,F),[])
    pickle.dump(R,open(W+"rep/live3.pkl","wb"));print(len(R))
