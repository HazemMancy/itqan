# the written win rule on the fresh set. Judge J: mean of the full and live word scores, one threshold for every sound, chosen on set 1 only
import pickle,json,numpy as np,collections,sys
def load(*ps):
    t=collections.defaultdict(dict)
    for p in ps:
        for m,c,kind,cl,f,i,bad,x,s,ok,am,ar in pickle.load(open(f"rep/{p}","rb")):t[c,kind,cl,f,i,bad][m]=(max(x,0),ok,am,ar)
    return {k:v for k,v in t.items() if len(v)>=5 and "hisn" in v}
A,Fr,P=load("set1p.pkl"),load("freshp.pkl"),load("ikhp.pkl");K=("run3","run3live")
sc=lambda v,k=0:(v["run3"][k]+v["run3live"][k])/2
def G(t,c,bad,kinds):return [(k[2],v) for k,v in t.items() if k[0]==c and k[5]==bad and k[1] in kinds]
T=max(np.quantile([sc(v) for _,v in G(A,c,False,("cor",))],1-.007) for c in("clean","noise"))+1e-9
print("threshold for J from set 1 (0.7%% on clean and noise): %.3f"%T)
v3=lambda v:v["v3"][0]>=.7;hs=lambda v:v["hisn"][0]>=.7
def fl(f):return f
sy={"J run3":(lambda v:sc(v)>=T,lambda v:sc(v)<T and sc(v,1)>=.6),
 "hisn .7":(hs,lambda v:not hs(v) and v["hisn"][1]>=.6),"v3 .7":(v3,lambda v:not v3(v) and v["v3"][1]>=.6),
 "app hisn":(lambda v:v["hisn"][2],lambda v:v["hisn"][3]),"app v3":(lambda v:v["v3"][2],lambda v:v["v3"][3])}
rng=np.random.default_rng(4)
def cmp(g,j):
    cl=sorted({c for c,_ in g});ix={c:n for n,c in enumerate(cl)};N=np.zeros(len(cl));H={s:np.zeros(len(cl)) for s in sy}
    for c,v in g:
        N[ix[c]]+=1
        for s in sy:H[s][ix[c]]+=sy[s][j](v)
    B=rng.integers(0,len(cl),(2000,len(cl)));d=N[B].sum(1);o=f"n={int(N.sum())} "
    for s in sy:o+=f"| {s} {100*H[s].sum()/N.sum():.1f}"+("" if s=="J run3" else " [%.1f,%.1f]"%tuple(np.percentile(100*(H["J run3"]-H[s])[B].sum(1)/d,[2.5,97.5])))
    return o
for c in("clean","noise","phone"):
    print(c,"right flagged  ",cmp(G(Fr,c,False,("cor",)),0));print(c,"right confirmed",cmp(G(Fr,c,False,("cor",)),1));print(c,"mistakes caught",cmp(G(Fr,c,True,("mis",)),0))
k=("test","new","heard");print("people right flagged  ",cmp(G(P,"people",False,k),0));print("people right confirmed",cmp(G(P,"people",False,k),1));print("people mistakes caught",cmp(G(P,"people",True,k),0))
