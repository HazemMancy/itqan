import pickle,numpy as np,sys,collections
r=pickle.load(open("/home/user/w/rep/cmp.pkl","rb"))+pickle.load(open("/home/user/w/rep/cmpi.pkl","rb"))
A=("run3","run2","run3live","hisn","v3");tab=collections.defaultdict(dict);J={}
for m,cond,kind,cl,f,i,bad,x,s,ok,am,ar in r:tab[cond,kind,cl,f,i,bad][m]=(x>=.7 or s>=.95,ok and not(x>=.7 or s>=.95),am,ar,x,s)
rows=[(k,v) for k,v in tab.items() if len(v)==len(A)]
def grp(cond,kinds,bad):return [(k[2],v) for k,v in rows if k[0]==cond and k[1] in kinds and k[5]==bad]
rng=np.random.default_rng(2)
def table(G,col):
    cl=sorted({c for c,_ in G});ix={c:n for n,c in enumerate(cl)};N=np.zeros(len(cl));H={m:np.zeros(len(cl)) for m in A}
    for c,v in G:
        N[ix[c]]+=1
        for m in A:H[m][ix[c]]+=v[m][col if not callable(col) else 0] if not callable(col) else col(m,v[m])
    B=rng.integers(0,len(cl),(2000,len(cl)));den=N[B].sum(1)
    return N.sum(),{m:100*H[m].sum()/N.sum() for m in A},{m:np.percentile(100*(H["run3"][B].sum(1)-H[m][B].sum(1))/den,[2.5,97.5]) for m in A},{m:np.percentile(100*(H["run2"][B].sum(1)-H[m][B].sum(1))/den,[2.5,97.5]) for m in A}
def line(t,G,col,j=""):
    if not G:return
    n,p,d,d2=table(G,col);print(f"{t:34s}n={int(n):5d} "+" ".join(f"{m} {p[m]:.1f}" for m in A)+" | run3-hisn [%.1f,%.1f] run3-v3 [%.1f,%.1f] | run2-hisn [%.1f,%.1f] run2-v3 [%.1f,%.1f]"%(*d["hisn"],*d["v3"],*d2["hisn"],*d2["v3"]))
for jn,(fl,cf) in(("NEW JUDGE .70/.95",(0,1)),("APP'S JUDGE",(2,3))):
    print("==",jn)
    for c in("clean","noise","phone"):
        G=grp(c,("cor",),False);line(c+" right words flagged",G,fl);line(c+" right words confirmed",G,cf);line(c+" made mistakes caught",grp(c,("mis",),True),fl);line(c+" made mistakes called right",grp(c,("mis",),True),cf)
    for kd in(("test","new"),("test","new","heard")):
        line("people "+"+".join(kd)+" caught",grp("people",kd,True),fl);line("  called right",grp("people",kd,True),cf);line("  right flagged",grp("people",kd,False),fl);line("  right confirmed",grp("people",kd,False),cf)
# the same false flags for each model: thresholds on the letters score per condition
print("== NEW JUDGE, each model's threshold set to the same false flags")
for c,kc,km in(("clean",("cor",),("mis",)),("noise",("cor",),("mis",)),("phone",("cor",),("mis",)),("people",("test","new"),("test","new"))):
    for F in((1,2) if c!="people" else(2,4)):
        g=grp(c,kc,False);th={m:np.quantile([v[m][4] for _,v in g],1-F/100)+1e-9 for m in A}
        line(f"{c} caught at {F}% false",grp(c,km,True),lambda m,v:v[4]>=th[m])
