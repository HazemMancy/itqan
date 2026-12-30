# judge 3 v the app now on the very same words, one limit for all sets; phone and clean on the 3/4 of ct2 never looked at while building
import sys,os;os.environ["FULL"]="1";sys.path[:0]=["/home/user/w/s"];from noise import *
n=[]
for d in torch.load(W+"rep/j3C-fr4.pt"):z=Net();z.load_state_dict(d);n.append(z.eval())
N=Off(Mix(n,.25),dict(g=3,d=3,m=3,l=3))
if __name__=="__main__":
    TT=pickle.load(open(W+"rep/j3te-fr4.pkl","rb"));L=[(s,f) for s in("phone","clean") for f in glob.glob(W+f"lp2/{s}-fr4@6*")]+[("noise",f) for f in glob.glob(W+"lp2/noise-fr4@6*")];T=collections.defaultdict(list)
    import multiprocessing as mp
    with mp.Pool(4,maxtasksperchild=1) as p:
        for s,o in p.imap_unordered(F.test,L):T[s]+=o
    TT.update(T);ap=collections.defaultdict(dict);Q4=set(o["n"] for o in json.load(open(W+"ct2/list.json"))[::4])
    for f in("freshp","ikhp"):
        for r in pickle.load(open(W+f"rep/{f}.pkl","rb")):
            if r[0] in("run3","run3live"):ap["ikh" if r[1]=="people" else r[1]].setdefault((r[4],r[5]),[]).append((r[6],r[7]))
    for r in pickle.load(open(W+"rep/ppl-wa.pkl","rb")):
        if r[0] in("run3","run3live"):ap["wa"].setdefault((str(r[2]),r[4]),[]).append((r[5],r[6]))
    O={}
    for s in("wa","ikh","phone","clean","noise"):
        D,B,_=words(N,TT[s]);a=ap[s];ok=lambda k:(s!="ikh" or int(B[k][1][1:])%5==0) and (s not in("phone","clean") or k[0].split(".")[0] not in Q4)
        for nm in((s,"wa all right words") if s=="wa" else (s,)):
            I=[k for k in D if len(a.get(k,[]))==2 and ok(k) and (B[k][4] is not None or nm!=s) and a[k][0][0] is not None]
            O[nm]=dict(bad=np.array([bool(a[k][0][0]) for k in I]),who=np.array([B[k][1] if s in("wa","ikh") else k[0] for k in I]),new=np.array([D[k] for k in I]),app=np.array([np.mean([z[1] for z in a[k]]) for k in I]))
    S=["wa","ikh","phone","clean","noise"]
    def lim(m,q):
        x=np.concatenate([O[s][m][~O[s]["bad"]] for s in S]);w=np.concatenate([np.full((~O[s]["bad"]).sum(),1/(~O[s]["bad"]).sum()) for s in S])/len(S);i=np.argsort(-x);return x[i][np.searchsorted(np.cumsum(w[i]),q/100)]
    for q in(.5,1):
        t={m:lim(m,q) for m in("app","new")};print("one limit",q,{m:round(float(v),3) for m,v in t.items()})
        for s,o in O.items():
            b=o["bad"];d=(o["new"]>t["new"])*1.-(o["app"]>t["app"]);u=np.unique(o["who"]);ix=[np.where(o["who"]==x)[0] for x in u];r=np.random.default_rng(1);Z=[]
            for _ in range(1500):
                i=np.concatenate([ix[j] for j in r.integers(0,len(u),len(u))])
                if b[i].any():Z.append(100*d[i][b[i]].mean())
            print("  %-18s right %d wrong %d | app %.2f/%.0f new %.2f/%.0f | diff %+.0f [%.0f,%.0f]"%(s,(~b).sum(),b.sum(),100*(o["app"][~b]>t["app"]).mean(),100*(o["app"][b]>t["app"]).mean(),100*(o["new"][~b]>t["new"]).mean(),100*(o["new"][b]>t["new"]).mean(),100*d[b].mean(),*np.percentile(Z,[2.5,97.5])))
