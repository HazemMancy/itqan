import sys;sys.path[:0]=["/home/user/w/s"];import sc6 as Z,numpy as np,glob,pickle,multiprocessing as mp,torch
torch.set_num_threads(1)
def te(a):
    S,f,nm=a;sys.argv=["x","none",nm+"@6"];import j3fit as F;F.m=nm+"@6";return nm,F.test((S,f))
if __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:R=p.map(te,[(S,f"/home/user/w/lp2/{S}-{nm}@6-0.npz",nm) for nm in("t13","b13","mix") for S in("wa","phone")])
    N=Z.nets("rep/j3C-fr4.pt")[0];TT=pickle.load(open("/home/user/w/rep/j3te-fr4.pkl","rb"));T={("fr4",S):TT[S] for S in("wa","phone")}
    for nm,(S,o) in R:T[nm,S]=o
    D={k:Z.words(N,v)[:2] for k,v in T.items()}
    for S in("wa","phone"):
        C=set.intersection(*[set(D[k][0]) for k in D if k[1]==S])
        for nm in("fr4","t13","b13","mix"):
            d,b=D[nm,S];g=np.array([d[k] for k in C if b[k][4] is False]);h=np.array([d[k] for k in C if b[k][4]]);print(S,nm,len(g),len(h),"AUC %.4f"%np.mean([(g<z).mean() for z in h]),"caught at .25/.5/1%",[round(100*np.mean(h>np.quantile(g,1-q/100)),1) for q in(.25,.5,1)])
