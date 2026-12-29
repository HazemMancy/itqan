import pickle,numpy as np,collections,sys
lg=lambda x:np.log((x+1e-4)/(1-x+1e-4));TH=dict(c=.9,v=.9,o=.4,e=.5)
D=collections.defaultdict(lambda:-99.);B={}
for m,n,u,l,w,b,k,x in pickle.load(open("rep/j2-ikh.pkl","rb")):
    if k in TH:D[m,n,w]=max(D[m,n,w],lg(x)-lg(TH[k]));B[n,w]=(b,int(u[1:]))
for m in sys.argv[1:]:
  for t in(0,1):
    g=[(D[k],B[k[1:]][0]) for k in D if k[0]==m and (not t or B[k[1:]][1]%5==0)];a=np.array([x for x,b in g if b is False]);h=np.array([x for x,b in g if b]);print(m,"held-out" if t else "all",len(h),{q:round(float(100*np.mean(h>np.quantile(a,1-q/100))),1) for q in(.5,1,2)})
