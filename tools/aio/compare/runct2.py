import sys,os,json,time,numpy as np;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.dont_write_bytecode=True
sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import eval as E
W="/home/user/w/";k,N=int(sys.argv[1]),int(sys.argv[2]);what=sys.argv[3]
P=dict(hisn="m/hisn.onnx",v3="m/v3/student-int8.onnx",run2="q/run2-full-int8.onnx",run3="q/run3-full-int8.onnx",run3live="q/run3-live-int8.onnx",run2live="q/run2-live-int8.onnx")
ms=sys.argv[4:] or list(P);M={m:E.Model("hisn" if m=="hisn" else "app-"+m,W+P[m],1) for m in ms};out={};sec=[0.0]*(len(ms)+1)
def go(n,x):
    if len(x)<8000:return
    sec[-1]+=len(x)/16000
    for i,m in enumerate(ms):
        t=time.time();out[m+"|"+n]=M[m].logp(x.astype(np.float32))[0].astype(np.float16);sec[i]+=time.time()-t
if what=="ct":
    L=[(o["n"],v) for o in json.load(open(W+"ct2/list.json")) for v in("clean","noise","phone")]
    for n,v in L[k::N]:go(n+"."+v,np.fromfile(W+f"ct2/{n}.{v}.f32",np.float32))
else:
    import aio_real as R
    seen=set()
    rows=list(R.rows("ikhlas"));j=0
    for r in rows:
        w=R.person(r["audio"]["path"]);f=r["file_name"]
        if w is None or f in seen:continue
        seen.add(f);j+=1
        if j%N==k:
            x=R.sound(r["audio"])
            if len(x)<28*16000:go(f,x)
np.savez(W+f"lc/{sys.argv[5] if 0 else "f"}{what}-{'_'.join(ms)}-{k}.npz",**out);print({m:round(s/sec[-1],4) for m,s in zip(ms,sec)},"s per s of audio",len(out))
