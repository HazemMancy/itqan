import pickle,collections,numpy as np
t=collections.defaultdict(dict)
for m,c,n,i,x,ok in pickle.load(open("rep/sufi.pkl","rb")):t[c,n,i][m]=(max(x,0),ok)
# clips where most models flag many words are wrongly cut texts, not the reader: drop clips flagged on >30% of words by at least 3 of 4 models
bad=set()
for c,n in {(k[0],k[1]) for k in t}:
    v=[t[k] for k in t if k[:2]==(c,n)]
    if c=="clean" and sum(np.mean([w[m][0]>=.7 for w in v])>.3 for m in("run2","run3","v3","hisn"))>=3:bad.add(n)
print("clips",len({k[1] for k in t}),"dropped",len(bad))
ends={}
for k in t:ends[k[1]]=max(ends.get(k[1],0),k[2])
S={"run3":lambda v:v["run3"][0],"J run3":lambda v:(v["run3"][0]+v["run3live"][0])/2,"J run2":lambda v:(v["run2"][0]+v["run2live"][0])/2,"v3":lambda v:v["v3"][0],"hisn":lambda v:v["hisn"][0]}
for c in("clean","phone"):
    g=[v for k,v in t.items() if k[0]==c and k[1] not in bad];print(c,"inner words",len(gi:=[v for k,v in t.items() if k[0]==c and k[1] not in bad and 0<k[2]<ends[k[1]]]),{s:[(T,round(100*float(np.mean([f(v)>=T for v in gi])),2)) for T in(.7,.8,.9)] for s,f in S.items()});0 and print(c,len(g),{s:[(T,round(100*np.mean([f(v)>=T for v in g]),2)) for T in(.7,.8,.9)] for s,f in S.items()})
