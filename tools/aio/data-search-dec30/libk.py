import sys;sys.path[:0]=["s"];import libs as L,collections,numpy as np
from libt import ll
P=collections.defaultdict(list);d=[]
for f,t in L.T.items():
    for x in("كَاانُ","كَاالُ"):
        i=t.rfind(x)
        if i>0:
            u=t[:i]+"كَاا%sُ"+t[i+len(x):];l=L.O[f][2];v=ll(l,u%"ن")-ll(l,u%"ل");P[L.who[f]].append(v);d.append((v,f));break
c=collections.Counter()
for w,v in P.items():
    if len(v)>=3:c[sum(x>0 for x in v),len(v)]+=1
print(sorted(c.items()));print(np.percentile([x[0] for x in d],[5,25,50,75,95]));print(sorted(d)[-6:],sorted(d)[:4])
