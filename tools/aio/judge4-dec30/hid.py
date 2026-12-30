# run 4's inner layers on every training and test clip, 96 numbers a layer. python hid.py pca | run K
import sys,os,json,glob,numpy as np,torch;W="/home/user/w/";sys.argv0=sys.argv[:];cmd=sys.argv[1];k=int(sys.argv[2]) if len(sys.argv)>2 else 0
torch.set_num_threads(1);sys.path[:0]=[W+"s","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
import aio4_model as M;LY=(3,7,11,16)
mod=M.load(W+"ctr/fr4.pt").eval();H={}
for i in LY:mod.encoder.layers[i].register_forward_hook(lambda m,a,o,i=i:H.__setitem__(i,o[0]))
def hid(x):
    l=M.read(mod,x,6);q=M.LEAD//640;return l.astype(np.float16),torch.stack([H[i][q:q+len(l)] for i in LY],1)          # T,4,512
def clips():
    import aio_exp1 as A,aio_exp2 as B,distill as D
    R=[json.load(open(W+f"lp2/tr-fr4-{j}.json")) for j in range(4)];need={x[0] for r in R for x in r};L=[]
    for f in sorted(glob.glob(W+"rw/real-*.pt")):L+=[(it,"people") for it in B.real_items(f,0)]
    for f in sorted(glob.glob(W+"un/*.pt")):L+=[(it,"readers") for it in A.items_of(f,0,D.test_skeletons())]
    for i in range(k,len(L),4):
        if str(i) not in need:continue
        it,src=L[i];x=np.asarray(it["x"],np.float32)
        if src=="readers" and i%2:x=np.asarray(D.augment(x,it["lp"],np.random.default_rng(i),[],1.)[0],np.float32)
        yield "tr",str(i),x
    L=None
def retasy():
    for o in [o for o in json.load(open(W+"rs/list.json")) if o["label"] is None][k::4]:
        p=W+f"rs/{o['n']}.f16";n="r%d"%o["n"]
        if n in RN:yield "tr",n,np.fromfile(p,np.float16).astype(np.float32)
def tests():
    import aio_real as R;seen=set();n=0
    for r in R.rows("ikhlas"):
        w=R.person(r["audio"]["path"]);f=r["file_name"]
        if w is None or f in seen:continue
        seen.add(f);n+=1
        if n%4!=k:continue
        x=R.sound(r["audio"])
        if len(x)<28*16000:yield "ikh",f,x
    for o in json.load(open(W+"wa/list.json"))[k::4]:yield "wa",str(o["n"]),np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32)
    for S in("phone","clean"):
        for o in json.load(open(W+"ct2/list.json"))[k::4]:yield S,o["n"]+"."+S,np.fromfile(W+f"ct2/{o['n']}.{S}.f32",np.float32)

import itertools
if cmd=="pca":
    X=[[] for _ in LY]
    for j,(S,n,x) in enumerate(itertools.chain(itertools.islice(clips(),0,240,2),((S,n,x) for S,n,x in itertools.islice(tests(),0,0)))):
        l,h=hid(x)
        for i in range(4):X[i].append(h[::3,i].numpy())
    P=[]
    for z in X:
        z=np.concatenate(z);m=z.mean(0);u,s,v=np.linalg.svd(z-m,full_matrices=False);print(len(z),"kept %.3f"%((s[:96]**2).sum()/(s**2).sum()));P.append((m,v[:96]/(s[:96,None]/len(z)**.5+1e-3)))
    np.savez(W+"rep/hidpca.npz",m=np.stack([p[0] for p in P]),v=np.stack([p[1] for p in P]))
else:
    z=np.load(W+"rep/hidpca.npz");m,v=torch.tensor(z["m"]),torch.tensor(z["v"]);RN={x[0] for j in range(4) for x in json.load(open(W+f"lp2/trr-fr4-{j}.json"))};os.makedirs(W+"hd",exist_ok=True)
    import gc
    for nm,g in(("te",tests()),("trr",retasy()),("tr",clips())):
        out={}
        for S,n,x in g:l,h=hid(x);out[f"{S}|{n}"]=torch.einsum("tld,led->tle",h-m,v).half().numpy()
        np.savez(W+f"hd/{nm}-{k}.npz",**out);print(nm,k,len(out),flush=True);gc.collect()
