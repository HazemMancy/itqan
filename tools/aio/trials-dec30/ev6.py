# an ear against run 4's under judge 3 (nets fixed), same words. python ev6.py NAME [read|score]
import sys,os,json,time,glob,pickle,numpy as np,multiprocessing as mp;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
W="/home/user/w/";nm=sys.argv[1]
def rd(a):
    S,k=a;import torch;torch.set_num_threads(1);import aio4_model as M;m=M.load(W+f"ctr/{nm}.pt").eval();out={}
    if S=="ikh":
        import aio_real as R;seen=set();L=[]
        for r in R.rows("ikhlas"):
            w=R.person(r["audio"]["path"]);f=r["file_name"]
            if w is None or f in seen or int(w)%5:continue
            seen.add(f);x=R.sound(r["audio"])
            if len(x)<28*16000:L.append((f,x))
        L=L[k::4]
    elif S=="wa":L=[(str(o["n"]),np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32)) for o in json.load(open(W+"wa/list.json"))[k::4]]
    else:L=[(o["n"]+"."+S,np.fromfile(W+f"ct2/{o['n']}.{S}.f32",np.float32)) for o in json.load(open(W+"ct2/list.json"))[::4][k::4]]
    for n,x in L:
        if len(x)>=8000:out[f"{nm}@6|{n}"]=M.read(m,x,6).astype(np.float16)
    np.savez(W+f"lp2/{S}-{nm}@6-{k}.npz",**out);return S,k,len(out)
def te(a):
    S,f=a;sys.argv=["x","none",nm+"@6"]
    import importlib;import j3fit as Z;Z.m=nm+"@6";return Z.test((S,f))
if __name__=="__main__":
    t=time.time()
    with mp.Pool(4,maxtasksperchild=1) as p:
        for r in p.imap_unordered(rd,[(S,k) for S in("wa","ikh","phone","clean") for k in range(4)]):pass
    print("read",round(time.time()-t))
    T={}
    with mp.Pool(4,maxtasksperchild=1) as p:
        for S,o in p.imap_unordered(te,[(S,f) for S in("wa","ikh","phone","clean") for f in glob.glob(W+f"lp2/{S}-{nm}@6-?.npz")]):T.setdefault(S,[]).extend(o)
    pickle.dump(T,open(W+f"rep/j3te-{nm}.pkl","wb"));print("feats",round(time.time()-t))
