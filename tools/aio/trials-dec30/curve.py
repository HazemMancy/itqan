import sys;sys.path[:0]=["/home/user/w/s"];sys.argv=["x","fr4"];src=open("/home/user/w/s/j3all.py").read();exec(src[:src.index("B=[fit(R")])
import sc6 as Z,random
base,XB,A=Z.run("fr4")
def ev(n,tag):
    N=Z.Off(Z.Mix(n,.25),OFF);o={}
    for S in("wa","ikh","phone","clean"):
        D,Bk,_=words(N,TT[S]);o[S]=([v for k,v in D.items() if Bk[k][4] is False and (S!="ikh" or int(Bk[k][1][1:])%5==0)],[v for k,v in D.items() if Bk[k][4] and (S!="ikh" or int(Bk[k][1][1:])%5==0)])
    x=np.concatenate([o[S][0] for S in o]);w=np.concatenate([np.full(len(o[S][0]),1/len(o[S][0])/4) for S in o]);i=np.argsort(-x);t=[x[i][np.searchsorted(np.cumsum(w[i]),q)] for q in(.005,.01)]
    print(tag,{S:["%.1f"%(100*np.mean(np.array(h)>u)) for u in t]+["%.4f"%np.mean([(np.array(g)<z).mean() for z in h])] for S,(g,h) in o.items()},"mean AUC %.4f"%np.mean([np.mean([(np.array(g)<z).mean() for z in h]) for g,h in o.values()]),flush=True)
ids=sorted({r[0] for r in R})
for f in(.1,.3,1.):
    for sd in(0,1):
        keep=set(random.Random(sd).sample(ids,int(len(ids)*f)));Q=[r for r in R if r[0] in keep];ev([fit(Q,seed=sd*10+i,ep=max(6,int(6/f**.5)),extra=ex) for i in range(2)],(f,sd,len(Q)))
