src=open("/home/user/w/s/res.py").read().split('for jn,(fl')[0];exec(src)
O={o["n"]:o for o in __import__("json").load(open("/home/user/w/ct/list.json"))}
S={m:(lambda v,m=m:max(v[m][4],0)) for m in A}
S["mean23"]=lambda v:(max(v["run2"][4],0)+max(v["run3"][4],0))/2
S["mean3live"]=lambda v:(max(v["run3live"][4],0)+max(v["run3"][4],0))/2
S["min3live"]=lambda v:min(max(v["run3live"][4],0),max(v["run3"][4],0))
S["mean23live"]=lambda v:(max(v["run2"][4],0)+max(v["run3"][4],0)+max(v["run3live"][4],0))/3
S["mean3v3"]=lambda v:(max(v["v3"][4],0)+max(v["run3"][4],0))/2
S["mean2v3"]=lambda v:(max(v["v3"][4],0)+max(v["run2"][4],0))/2
def G(c,kinds,bad,r=None):return [v for k,v in rows if k[0]==c and k[1] in kinds and k[5]==bad and (r is None or O[k[2]]["r"]==r)]
D={(c,b):G(c,("mis",) if b else("cor",),b) for c in("clean","noise","phone") for b in(0,1)}
for b in(0,1):D["people",b]=G("people",("test","new","heard"),bool(b))
for m,f in S.items():
    o=[]
    for c,Fs in(("clean",(.5,.7,1)),("noise",(.5,.7,1)),("phone",(1,2)),("people",(1,2,4))):
        a=np.array([f(v) for v in D[c,0]]);h=np.array([f(v) for v in D[c,1]]);o.append(c+" "+" ".join("%.1f"%(100*np.mean(h>=np.quantile(a,1-F/100)+1e-9)) for F in Fs))
    print(f"{m:10s}"," | ".join(o))
