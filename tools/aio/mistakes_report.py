import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import pickle,glob
R=[r for f in glob.glob("/home/user/w/rep/sp[0-9].pkl") for r in pickle.load(open(f,"rb"))]
V={"a":0,"u":1,"i":2}
import sys;sys.path.insert(0,S)
print(len(R),"cases; control",sum("alone_ctrl" in r for r in R))
def kt(sl,TH=.8,OK=.6):
    bad=any(max(q[k] for k in range(3) if k!=e)>=TH for e,q,no in sl);ok=all(q[e]+max(0,-no)>=OK for e,q,no in sl)
    return "mark" if bad else "ok" if ok else "?"
for m in("hisn","v3","v4"):
  for c in("clean","phone"):
    o=[]
    for kind in("mistake","control","orig"):
        X=[r["res"][kind,c,m] for r in R if (kind,c,m) in r["res"]]
        for nm,fn in(("old",lambda x:x[0]),("text",lambda x:kt(x[1]))):
            v=[fn(x) for x in X];n=len(v);o.append(f"{kind[:4]} {nm}: mark {100*v.count('mark')/n:5.1f} ok {100*v.count('ok')/n:5.1f}")
    print(m,c," | ".join(o))
# misses
for r in R:
    x=r["res"]["mistake","clean","v3"]
    if kt(x[1])=="ok" or x[0]=="ok": print("missed",r["c"]["want"],r["c"]["said"],r["alone_donor"],x[0],x[1])
