# gate 2: small runs against run 3 on unseen readers and test people. Equal false flags for each model; false flags at equal catches too
import pickle,json,numpy as np,collections,sys
sys.argv=["x"];t=collections.defaultdict(dict)
for p in("freshp.pkl","freshn.pkl","freshw.pkl","ikhp.pkl","ikhn.pkl","ikhw.pkl"):
    try:R=pickle.load(open("rep/"+p,"rb"))
    except FileNotFoundError:continue
    for m,c,kind,cl,f,i,bad,x,s,ok,am,ar in R:t[c,kind,cl,f,i,bad][m]=max(x,0)
O={o["n"]:o for o in json.load(open("ct2/list.json"))};rng=np.random.default_rng(6)
S={n:(lambda v,a=a:(v[a]+v[a+"live"])/2) for n,a in(("run3","run3"),("ctl","ctl"),("near10","near10"),("few","few"))};S["v3"]=lambda v:v["v3"]
def bt(g,a,b):
    cl=sorted({c for c,_ in g});ix={c:n for n,c in enumerate(cl)};N=np.zeros(len(cl));X=np.zeros(len(cl))
    for (c,v),x,y in zip(g,a,b):N[ix[c]]+=1;X[ix[c]]+=float(x)-float(y)
    B=rng.integers(0,len(cl),(2000,len(cl)));return "[%.2f,%.2f]"%tuple(np.percentile(100*X[B].sum(1)/N[B].sum(1),[2.5,97.5]))
def G(c,ks,bad):return [(k[2],v) for k,v in t.items() if k[0]==c and k[1] in ks and k[5]==bad and all(m in v for m in("few","near10","ctl","run3","v3"))]
for c,kr,km in(("clean",("cor",),("mis",)),("phone",("cor",),("mis",)),("people",("test","new"),("test","new")),("people",("test","new","heard"),)*1+(("test","new","heard"),)):
    g,h=G(c,kr,False),G(c,km,True)
    if not g:continue
    for F in((.4,.7,1.5) if c!="people" else(1,2,4)):
        th={n:np.quantile([f(v) for _,v in g],1-F/100)+1e-9 for n,f in S.items()}
        z={n:[f(v)>=th[n] for _,v in h] for n,f in S.items()};print(c,len(g),len(h),"caught at",F,{n:"%.1f "%(100*np.mean(z[n]))+("" if n=="run3" else bt(h,z[n],z["run3"])) for n in S})
    T=.905;z={n:[f(v)>=T for _,v in g] for n,f in S.items()};print("   right flagged at .905",{n:"%.2f "%(100*np.mean(z[n]))+("" if n=="run3" else bt(g,z[n],z["run3"])) for n in S},"caught",{n:round(100*np.mean([f(v)>=T for _,v in h]),1) for n,f in S.items()})
