import pickle,numpy as np,collections,sys
K="cvoegdml";T=dict(zip(K,(.95,.95,.3,.4,.8,.5,1.01,.9)));R=pickle.load(open("rep/j2-rs.pkl","rb"));lg=lambda x:np.log((x+1e-4)/(1-min(x,1)+1e-4))
for ms in(("fcz",),("run3","run3live"),("fcz","run3")):
    d=collections.defaultdict(lambda:collections.defaultdict(float));L={}
    for m,n,u,l,w,b,k,x in R:
        if m in ms and k in K and k!="m":d[n][w,k]+=x/len(ms);L[n]=l
    s={n:max(lg(x)-lg(T[k]) for (w,k),x in v.items()) for n,v in d.items()};g=np.array([s[n] for n in s if L[n]=="correct"]);h=np.array([s[n] for n in s if L[n]=="in_correct"])
    print(ms,len(g),len(h),"AUC %.3f"%np.mean((h[:,None]>g)+.5*(h[:,None]==g)),"at the limits: right clips flagged %.1f wrong clips %.1f"%(100*np.mean(g>=0),100*np.mean(h>=0)),[round(100*np.mean(h>np.quantile(g,1-q)),1) for q in(.05,.1,.2)])
