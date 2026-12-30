# the session of 1.17.0 on every set: alerts of each kind -> rep/live17$TAG.pkl
import os;os.environ["OPENBLAS_NUM_THREADS"]="1"
import livefin,sys;from livefin import *
TAG=os.environ.get("TAG","")
if __name__=="__main__":
    ON=os.environ.get("SETS","skip,wa,ikh,phone,clean,ev,tr").split(",")
    F=[("skip",k) for k in range(16)]+[(S,p) for S in("wa","ikh","phone","clean") for p in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("ev",p) for p in glob.glob(W+"hd/evall-?.npz")]+[("tr",p) for p in glob.glob(W+f"lp2/tr-{EAR}-?.npz")];G=collections.defaultdict(list)
    with mp.Pool(4,maxtasksperchild=1) as p:
        for R in p.imap_unordered(one,[f for f in F if f[0] in ON],1):
            for r in R:G[r[0]].append(r[1:])
            pickle.dump(dict(G),open(W+f"rep/live17{TAG}.pkl","wb"));print({k:len(v) for k,v in G.items()},flush=True)
