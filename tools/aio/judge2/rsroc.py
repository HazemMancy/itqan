import sys,pickle,numpy as np,collections
R=pickle.load(open("rep/ppl-rs.pkl","rb"));d=collections.defaultdict(dict);lab={};who={}
for m,s,n,w,i,b,x,ok,l in R:d[n].setdefault(m,[]).append(x);lab[n]=l;who[n]=w
S={m:(lambda v,m=m:max(v[m])) for m in("fc1","run3","hisn","v3")};J=lambda v:(np.array(v["run3"])+v["run3live"])/2
S["J"]=lambda v:max(J(v));S["J+fc1"]=lambda v:max((J(v)+v["fc1"])/2)
for e in sys.argv[1:]:
    S[e]=lambda v,e=e:max(v[e]);S["J+"+e]=lambda v,e=e:max((J(v)+np.array(v[e]))/2)
g=[n for n in d if lab[n]=="correct"];h=[n for n in d if lab[n]=="in_correct"];print(len(g),len(h),len({who[n] for n in g}),len({who[n] for n in h}))
for m,f in S.items():
    a=np.array([f(d[n]) for n in g]);b=np.array([f(d[n]) for n in h]);auc=np.mean((b[:,None]>a)+.5*(b[:,None]==a));print(m,"AUC %.3f"%auc,"at .905: right clips flagged %.1f, wrong clips flagged %.1f"%(100*np.mean(a>=.905),100*np.mean(b>=.905)),"caught at 5/10/20%% false: %s"%[round(100*np.mean(b>np.quantile(a,1-q)),1) for q in(.05,.1,.2)])
