import sys;sys.path[:0]=["/home/user/w/s"];from plcev import *
C5=cal(.05);LD={k:min(OLD[k],C5[k]) if k[1] in"dl" else OLD[k] for k in OLD}
def run(L,st,beta,low,at,lo,tag,qs=(.35,.57,.9),show=1,RR=None):
    G={}
    for S in("wa","ikh","clean","phone","lib"):
        g=[];h=[]
        for (n,w),(b,d,who) in W[S].items():
            if b is None:continue
            a=-99
            for q,v in d.items():
                p=PL.get(key(S,n,w)+q);x=v-L[q]
                if p:
                    z=sorted((v for r,v in p.items() if RR is None or r in RR),reverse=True)
                    if z:
                        u=(z[0] if st=="max" else z[min(1,len(z)-1)] if st=="2nd" else np.mean(z))-L[q]
                        x+=-beta*(u-at) if u>at else low if u<lo else 0
                a=max(a,x)
            (h if b else g).append(a)
        G[S]=(np.array(g),np.array(h))
    x=np.concatenate([G[S][0] for S in("wa","ikh","clean","phone")]);w=np.concatenate([np.full(len(G[S][0]),.25/len(G[S][0])) for S in("wa","ikh","clean","phone")]);i=np.argsort(-x);cw=np.cumsum(w[i])
    if show:print("%-26s"%tag,"  ".join("[%s] "%f+" ".join("%s %.2f/%.1f"%(S,100*np.mean(g>t),100*np.mean(h>t) if len(h) else 0) for S,(g,h) in G.items()) for f in qs for t in [x[i][np.searchsorted(cw,f/100)]]),flush=True)
    return G
if __name__=="__main__":
    run(OLD,"max",0,0,0,-99,"now")
    for RR in(["husary"],["alafasy"],["muhammadayyoub"],None):run(LD,"max",.6,2,-3,-6,"max .6/2 %s"%(RR or "all"),RR=RR)
    for st in("max","2nd","mean"):
        for be,lw,at,lo in((.6,2,-3,-6),(1,2,-3,-6),(.6,2,-4,-5),(.6,3,-3,-6),(.6,1,-3,-5)):run(LD,st,be,lw,at,lo,f"{st} {be} {lw} {at} {lo}")
