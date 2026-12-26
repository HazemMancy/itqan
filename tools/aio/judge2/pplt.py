# word level tables on wa (16 people) and sb (teacher's marks): caught at equal false flags, and at the fixed threshold
import pickle,sys,numpy as np,collections
sets=sys.argv[1].split(",");extra=[a for a in sys.argv[2:]]
d=collections.defaultdict(dict);bad={};who={};lab={}
for s in sets:
    for f in ["rep/ppl-%s.pkl"%s]:
        for m,s_,n,w,i,b,x,ok,l in pickle.load(open(f,"rb")):d[s,n,i][m]=x;bad[s,n,i]=b;who[s,n,i]=w;lab[s,n,i]=l
J=lambda v:(v["run3"]+v["run3live"])/2
S=dict(fc1=lambda v:v["fc1"],J=J,Jfc=lambda v:(J(v)+v["fc1"])/2,v3=lambda v:v["v3"],hisn=lambda v:v["hisn"])
for e in extra:S[e]=lambda v,e=e:v[e];S["J+"+e]=lambda v,e=e:(J(v)+v[e])/2
g=[k for k in d if bad[k] is False and len(d[k])>=5+len(extra)];h=[k for k in d if bad[k] and len(d[k])>=5+len(extra)];print(sets,"right words",len(g),"wrong words",len(h),"people",len({who[k] for k in g}))
rng=np.random.default_rng(3)
def boot(a,b):
    W=sorted({who[k] for k in h});ix={w:[i for i,k in enumerate(h) if who[k]==w] for w in W};z=[]
    for _ in range(1000):
        i=np.concatenate([ix[W[j]] for j in rng.integers(0,len(W),len(W))]).astype(int);z.append(100*(a[i].mean()-b[i].mean()))
    return "[%.0f,%.0f]"%tuple(np.percentile(z,[2.5,97.5]))
C={}
for n,f in S.items():
    a=np.array([f(d[k]) for k in g]);b=np.array([f(d[k]) for k in h]);r="%-7s .905: false %.2f caught %.1f |"%(n,100*np.mean(a>=.905),100*np.mean(b>=.905))
    for q in(.5,1,2,4):
        z=b>np.quantile(a,1-q/100);C[n,q]=z;r+=" at %s%%: %.1f"%(q,100*z.mean())+("" if n in("fc1",) else boot(z,C["fc1",q]))
    print(r)
