import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import pickle,sys,numpy as np,os
print("model/variant        old: false right | known-text: false right caught(any other vowel) missed undecided")
for v in ["clean","noise","phone_fix","phone_real","phone_old"]:
  for m in ["hisn","v3","v4","v6"]:
    p=f"/home/user/w/rep/d-{m}-{v}.pkl"
    if not os.path.exists(p):continue
    R=pickle.load(open(p,"rb"));N=of=orr=0;f=r=0;cs=ca=mi=0
    for fn,n,vow,mk,rt,o,z in R:
        N+=len(vow);of+=len(mk);orr+=len(rt);by={}
        for w,e,q,no in o:
            if e>=0: by.setdefault(w,[]).append((e,q,max(0,-no)))
        for w in vow:
            L=by.get(w,[])
            bad=any(max(q[k] for k in range(3) if k!=e)>=.8 for e,q,p0 in L);ok=all(q[e]+p0>=.6 for e,q,p0 in L)
            f+=bad;r+=(ok and not bad)
            for e,q,p0 in L:
                for e2 in range(3):
                    if e2==e: continue
                    cs+=1;b=max(q[k] for k in range(3) if k!=e2)>=.8;ca+=b;mi+=(not b and q[e2]+p0>=.6)
    print(f"{m:5s}{v:11s} {100*of/N:5.2f} {100*orr/N:5.1f} | {100*f/N:5.2f} {100*r/N:5.1f}  {100*ca/cs:5.1f} {100*mi/cs:5.2f}  n={N}")
