src=open("/home/user/w/s/res.py").read().split('for jn,(fl')[0];exec(src)
O={o["n"]:o for o in __import__("json").load(open("/home/user/w/ct/list.json"))}
X=lambda v,m:max(v[m][4],0) 
def G(c,kinds,bad,r=None):return [v for k,v in rows if k[0]==c and k[1] in kinds and k[5]==bad and (r is None or O[k[2]]["r"]==r)]
pe=("test","new","heard");Rd=("alijaber","hudhaify")
print("letters threshold chosen on one reader's correct words, scored on the other (sum of both); people scored at the clean threshold")
for m in("run3","run2","v3","hisn"):
  for F in(.3,.5,.7,1,1.5,2):
    o=[]
    for c in("clean","noise","phone"):
        f=n=h=N=0
        for a,b in(Rd,Rd[::-1]):
            th=np.quantile([X(v,m) for v in G(c,("cor",),False,a)],1-F/100)+1e-9
            g=G(c,("cor",),False,b);f+=sum(X(v,m)>=th for v in g);n+=len(g);g=G(c,("mis",),True,b);h+=sum(X(v,m)>=th for v in g);N+=len(g)
        o.append(f"{c} false {100*f/n:.2f} caught {100*h/N:.1f}")
    th=np.quantile([X(v,m) for v in G("clean",("cor",),False)],1-F/100)+1e-9
    p=np.mean([X(v,m)>=th for v in G("people",pe,True)]);q=np.mean([X(v,m)>=th for v in G("people",pe,False)])
    print(m,F,"|"," | ".join(o),"| people th %.2f caught %.1f false %.1f"%(th,100*p,100*q))
