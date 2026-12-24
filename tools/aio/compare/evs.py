# paired comparison of small runs with run 3. All marks at a threshold giving each model the same rate on right clips
import pickle,glob,sys,numpy as np,collections
ns=sys.argv[1:];D={n:[pickle.load(open(f"evc/{n}-{k}.pkl","rb")) for k in range(4) if glob.glob(f"evc/{n}-{k}.pkl")] for n in ns};rng=np.random.default_rng(3)
sg=lambda a:1/(1+np.exp(-np.clip(a,-50,50)))
J=lambda r:(sg(r[-2])+sg(r[-1]))/2
def ff(n):return [((s,r[1]),r[0],J(r)) for s,d in enumerate(D[n]) for r in d["ff"]]
def mi(n):return {(s,r[0],r[1],r[2]):J(r) for s,d in enumerate(D[n]) for r in d["mis"]}
def pp(n):return [(s*1000+r[0],r[1],r[2]) for s,d in enumerate(D[n]) for r in d["ppl"]]
F={n:ff(n) for n in ns};M={n:mi(n) for n in ns};P={n:pp(n) for n in ns}
def boot(ids,a,b):
    cl=sorted(set(ids));ix={c:i for i,c in enumerate(cl)};N=np.zeros(len(cl));X=np.zeros(len(cl))
    for i,x,y in zip(ids,a,b):N[ix[i]]+=1;X[ix[i]]+=float(x)-float(y)
    B=rng.integers(0,len(cl),(3000,len(cl)));return "[%.2f,%.2f]"%tuple(np.percentile(100*X[B].sum(1)/N[B].sum(1),[2.5,97.5]))
ref=ns[0]
for T in(.5,.9):
  for ph in(0,1):
    print("right clips, alternative believed at",T,"phone" if ph else "clean",{n:"%.2f "%(100*np.mean([j>=T for _,p,j in F[n] if p==ph]))+("" if n==ref else boot([i for i,p,_ in F[ref] if p==ph],[j>=T for _,p,j in F[n] if p==ph],[j>=T for _,p,j in F[ref] if p==ph])) for n in ns})
for rate in(.5,):
  for ph in(0,1):
    th={n:np.quantile([j for _,p,j in F[n] if p==ph],1-rate/100) for n in ns}
    for k in("vowel","letter","left out","said twice","shadda"):
        q=[x for x in M[ref] if x[1]==k and x[2]==ph and all(x in M[n] for n in ns)]
        print("caught at",rate,"% false","phone" if ph else "clean",k,len(q),{n:"%.1f "%(100*np.mean([M[n][x]>=th[n] for x in q]))+("" if n==ref else boot([(x[0],x[3]) for x in q],[M[n][x]>=th[n] for x in q],[M[ref][x]>=th[ref] for x in q])) for n in ns})
for rate in(1,2,4):
    th={n:np.quantile([j for _,b,j in P[n] if not b],1-rate/100) for n in ns}
    q=[i for i,(w,b,_) in enumerate(P[ref]) if b];print("dev people at",rate,"% false",len(q),{n:"%.1f "%(100*np.mean([P[n][i][2]>=th[n] for i in q]))+("" if n==ref else boot([P[ref][i][0] for i in q],[P[n][i][2]>=th[n] for i in q],[P[ref][i][2]>=th[ref] for i in q])) for n in ns})
