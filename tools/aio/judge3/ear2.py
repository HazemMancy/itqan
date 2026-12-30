import sys,json,numpy as np,torch;sys.dont_write_bytecode=True;torch.set_num_threads(1)
W="/home/user/w/";k,N,m=int(sys.argv[1]),int(sys.argv[2]),sys.argv[3];sys.path[:0]=[W+"s","/home/claude/itqan/training"];import aio4_model as M,judge2 as J,os
mod=M.load(W+f"ctr/{m}.pt").eval();L=[o for o in json.load(open(W+"rs/list.json")) if o["label"] is None][k::N];out={};meta=[]
for o in L:
    p=W+f"rs/{o['n']}.f16"
    if not os.path.exists(p):continue
    x=np.fromfile(p,np.float16).astype(np.float32)
    if not 16000<len(x)<14*16000 or not o.get("s") or (o["s"],o["a"]) not in J.REF or o["e"]<=o["b"]:continue
    n="r%d"%o["n"];out[n]=M.read(mod,x,6).astype(np.float16);meta.append((n,o["s"],o["a"],o["b"],o["e"],"retasy",str(o["who"]),"as it is"))
np.savez(W+f"lp2/trr-{m}-{k}.npz",**out);json.dump(meta,open(W+f"lp2/trr-{m}-{k}.json","w"));print(len(L),len(meta))
