# how much could a teacher teach: longer blocks, the base, and their mean, on the same sound; phone sound against the clean sound's answer
import sys,os,json,numpy as np;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"];import torch,aio4_model as M;torch.set_num_threads(int(sys.argv[1]));W="/home/user/w/"
ms={"t13":(M.load(W+"ctr/fr4.pt").eval(),13),"b13":(M.load(W+"fc/model.safetensors").eval(),13)}
L=json.load(open(W+"wa/list.json"));o={k:{} for k in ms}
for e in L:
    x=np.fromfile(W+f"wa/{e['n']}.f16",np.float16).astype(np.float32)
    if len(x)>=8000:
        for k,(m,b) in ms.items():o[k][f"{k}@6|{e['n']}"]=M.read(m,x,b).astype(np.float16)
for k in o:np.savez(W+f"lp2/wa-{k}@6-0.npz",**o[k])
Q=json.load(open(W+"ct2/list.json"))[::4];o={k:{} for k in ms}
for e in Q:
    x=np.fromfile(W+f"ct2/{e['n']}.phone.f32",np.float32)
    for k,(m,b) in ms.items():o[k][f"{k}@6|{e['n']}.phone"]=M.read(m,x,b).astype(np.float16)
for k in o:np.savez(W+f"lp2/phone-{k}@6-0.npz",**o[k])
for S in("wa","phone"):
    z={k:np.load(W+f"lp2/{S}-{k}@6-0.npz") for k in ms};s={}
    import glob
    for f in glob.glob(W+f"lp2/{S}-fr4@6-?.npz"):
        for q in np.load(f).files:s[q.split("|")[1]]=np.load(f)[q] if 0 else None
    A={}
    for f in glob.glob(W+f"lp2/{S}-fr4@6-?.npz"):
        y=np.load(f)
        for q in y.files:A[q.split("|")[1]]=y[q]
    r={}
    for q in z["t13"].files:
        n=q.split("|")[1];v=[z["t13"][q].astype(np.float32),z["b13"]["b13@6|"+n].astype(np.float32),A[n].astype(np.float32)];T=min(map(len,v));r["mix@6|"+n]=np.log(sum(np.exp(a[:T]) for a in v)/3+1e-9).astype(np.float16)
    np.savez(W+f"lp2/{S}-mix@6-0.npz",**r)
print("ok")
