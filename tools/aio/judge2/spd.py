# one process per model: time per look, memory. python spd.py which threads
import sys,time,resource,os,json,numpy as np;os.environ["HF_HOME"]="/home/user/w/hf/home"
W="/home/user/w/";sys.path[:0]=[W+"s","/home/claude/itqan/tools/student","/home/claude/itqan/training",W+"tilawa"];w,th=sys.argv[1],int(sys.argv[2])
rss=lambda:int(open("/proc/self/statm").read().split()[1])*4096/1e6
o=json.load(open(W+"wa/list.json"));x=np.concatenate([np.fromfile(W+f"wa/{e['n']}.f16",np.float16).astype(np.float32) for e in o[:12]])[:16000*60]
if w=="run4":
    import xp;import torch;b=rss();M=xp.Ort(W+"x4/q.onnx",th);kv,cv=xp.zero();m=np.zeros((1,27,80),np.float32);T=[]
    mel=xp.M.mel(x).numpy().T
    for t in range(200):
        q=mel[24*t:24*t+27][None];t0=time.perf_counter();_,kv,cv=M.run(q,kv,cv,np.array([min(6*t,78)],np.float32));T.append(time.perf_counter()-t0)
    T=1e3*np.array(T[10:]);print("run4",th,"thread: per 0.24 s block median %.1f p95 %.1f ms = %.3f s per s; memory +%.0f MB"%(np.median(T),np.percentile(T,95),np.median(T)/240,rss()-b))
elif w=="til":
    from tilawa_listener import Listener;b=rss();M=Listener(W+"tilawa/full/model.onnx",W+"tilawa/full/manifest.json",th);M.logp(x[:16000*4]);t0=time.perf_counter();M.logp(x);t=time.perf_counter()-t0;print("tilawa",th,"thread: %.3f s per s, per 0.64 s? block %.1f ms; memory +%.0f MB"%(t/60,1e3*t/60*.32,rss()-b))
else:
    import eval as E;b=rss();Z={n:E.Model("app-"+n,W+p,th) for n,p in(("run3","q/run3-full-int8.onnx"),("run3live","q/run3-live-int8.onnx"))}
    for n in Z:
        for d in(8,):
            T=[]
            for i in range(12):t0=time.perf_counter();Z[n].logp(x[i*16000:(i+d)*16000]);T.append(time.perf_counter()-t0)
            print(n,th,"thread: a look back over %d s median %.0f ms; memory +%.0f MB"%(d,1e3*np.median(T[2:]),rss()-b))
