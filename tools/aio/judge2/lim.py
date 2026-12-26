# limits per kind chosen on one set of people, scored on the other
import pickle,numpy as np,collections,sys
W="/home/user/w/";K="cvoegdml"
def load(s,ms):
    D=collections.defaultdict(lambda:np.zeros((len(ms),len(K))));bad={};who={}
    for m,n,u,l,w,b,k,x in pickle.load(open(W+f"rep/j2-{s}.pkl","rb")):
        if m in ms and k in K:D[n,w][ms.index(m),K.index(k)]=max(D[n,w][ms.index(m),K.index(k)],x);bad[n,w]=b;who[n,w]=u
    z=[(D[k].mean(0),bad[k],who[k]) for k in D if bad[k] is not None];return np.array([a for a,_,_ in z]),np.array([b for _,b,_ in z]),[c for *_,c in z]
G=[.2,.3,.4,.5,.6,.7,.8,.87,.93,.97,.99,1.01]
def fit(X,b,F):
    t=np.full(len(K),1.01)
    for _ in range(6):
        old=t.copy()
        for j in range(len(K)):
            best=None
            for g in G:
                t[j]=g;f=(X>=t).any(1);fr=f[~b].mean();c=f[b].mean();s=c-(1e3*(fr-F) if fr>F else 0)-.3*fr
                if best is None or s>best[0]+1e-9:best=(s,g)
            t[j]=best[1]
        if (old==t).all():break
    return t
for ms in [x.split("+") for x in sys.argv[1:]]:
    S={s:load(s,ms) for s in("wa","ikh")}
    for F in(.005,.01,.02):
        r=[]
        for a,c in(("wa","ikh"),("ikh","wa")):
            t=fit(*S[a][:2],F);X,b,_=S[c];f=(X>=t).any(1);r.append(f"{a}->{c}: false {100*f[~b].mean():.2f} caught {100*f[b].mean():.1f}")
        t=fit(np.concatenate([S["wa"][0],S["ikh"][0]]),np.concatenate([S["wa"][1],S["ikh"][1]]),F);q=[(100*(S[s][0]>=t).any(1)[~S[s][1]].mean(),100*(S[s][0]>=t).any(1)[S[s][1]].mean()) for s in S]
        print("+".join(ms),F,r,"both",dict(zip(K,t)),np.round(q,1).tolist())
