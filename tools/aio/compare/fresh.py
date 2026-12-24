# fresh set: is run 3's mean of its full and live word scores as good as v3? threshold at v3's own false flags, from the other reader
import pickle,json,numpy as np,collections
r=pickle.load(open("rep/fresh.pkl","rb"));O={o["n"]:o for o in json.load(open("ct2/list.json"))};t=collections.defaultdict(dict)
for m,c,kind,cl,f,i,bad,x,s,ok,am,ar in r:t[c,kind,cl,i,bad][m]=max(x,0)
S={"run3 full":lambda v:v["run3"],"run3 mean":lambda v:(v["run3"]+v["run3live"])/2,"run2 mean":lambda v:(v["run2"]+v["run2live"])/2,"all four":lambda v:(v["run3"]+v["run3live"]+v["run2"]+v["run2live"])/4,"v3":lambda v:v["v3"]}
rng=np.random.default_rng(1);RD=("alijaber","hudhaify")
def g(c,kind,bad,rd):return [(k[2],v) for k,v in t.items() if k[0]==c and k[1]==kind and k[4]==bad and O[k[2]]["r"]==rd]
for c in("clean","noise","phone"):
  for F in(.4,.7,1.0,1.5):
    hit={};ff={}
    for n,f in S.items():
        H=[];X=[]
        for a,b in(RD,RD[::-1]):
            th=np.quantile([f(v) for _,v in g(c,"cor",False,a)],1-F/100)+1e-9
            H+=[f(v)>=th for _,v in g(c,"mis",True,b)];X+=[(q,f(v)>=th) for q,v in g(c,"cor",False,b)]
        hit[n]=np.array(H,float);ff[n]=100*np.mean([z for _,z in X])
    B=rng.integers(0,len(H),(3000,len(H)))
    print(c,F,"%",len(X),"right",len(H),"mistakes |"," | ".join(f"{n} {100*hit[n].mean():.1f} (ff {ff[n]:.2f}) "+("" if n=="v3" else "[%.1f,%.1f]"%tuple(np.percentile(100*(hit[n]-hit["v3"])[B].mean(1),[2.5,97.5]))) for n in S))
