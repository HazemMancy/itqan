# the full judge 3 of one ear: python j3all.py MODEL -> rep/j3C-MODEL.pt, scores
import sys;sys.path[:0]=["/home/user/w/s"];from off import *
nm=sys.argv[1];OFF=dict(g=3,d=3,m=3,l=3)
R=pickle.load(open(W+f"rep/j3tr-{nm}.pkl","rb"));n0=len(R);import json as _j;BAD=set(_j.load(open(W+'rep/rsbad.json')));R=[r for r in R if r[0] not in BAD];print('RetaSy rows of test people or twins dropped',n0-len(R));R=[r for r in R if not(r[1][:6]=="retasy" and not r[2] and r[5][0]>1.5)];print(n0,len(R),collections.Counter(r[1] for r in R))
I=[r for r in TT["ikh"] if int(r[1][1:])%5];X=[];Y=[]
for r in I:
    if r[4] is False and KS[r[5]] in "cvogdmle":X.append(r);Y.append(0.)
    elif r[4] and r[3]==3 and KS[r[5]]=="v" and K.V[r[6][1]]=="ف":X.append(r);Y.append(1.)
import json,re
IK=json.load(open(W+"rep/ikmeta.json"));bare=lambda w:re.sub("[^ءبتثجحخدذرزسشصضطظعغفقكلمنهوي]","",w);QW=[{0:"قل",3:"حد"},{1:"لصمد"},{1:"يلد",3:"يولد"},{4:"حد"}]
def qlab(r):                                # the teacher's mark on a qalqalah: 1 missing, 0 said, None no word on it
    o=IK[r[0]];b=QW[o["v"]-1].get(r[3]);e=[bare(z) for z in o["echo"]];return None if b is None or KS[r[5]]!="Q" else 1 if b in e else 0
for r in I:
    q=qlab(r)
    if q is not None:X.append(r);Y.append(float(q))
print("qalqalah marks of people",sum(1 for r in I if qlab(r)==1),sum(1 for r in I if qlab(r)==0))
a,b,c=arr(X,5,6);t=torch.tensor(Y);torch.manual_seed(0);q=torch.randperm(len(t))[:6000];q=torch.unique(torch.cat([q,torch.where(t>0)[0],torch.where(a==KS.index('Q'))[0]]));ex=(a[q],b[q],c[q],t[q])
B=[fit(R,seed=i,ep=6,extra=ex) for i in range(3)];torch.save([n.state_dict() for n in B],W+f"rep/j3C-{nm}.pt")
for w in(0,.25,.5):print("== w",w);rep(Off(Mix(B,w),OFF),TT)

def qrep(n,nm2):
    T=[r for r in TT["ikh"] if KS[r[5]]=="Q" and int(r[1][1:])%5==0 and qlab(r) is not None];k,y,x=arr(T,5,6)
    with torch.no_grad():v=n(k,y,x).numpy()
    l=np.array([qlab(r) for r in T]);g,h=v[l==0],v[l==1];print(nm2,"qalqalah of learners kept for the test: said",len(g),"missing",len(h),"AUC %.3f"%np.mean((h[:,None]>g)+.5*(h[:,None]==g)),[round(100*np.mean(h>np.quantile(g,1-q))) for q in(.01,.02,.05,.1)])
qrep(Mix(B,1.),"judge 2");qrep(Mix(B,0),"judge 3")
