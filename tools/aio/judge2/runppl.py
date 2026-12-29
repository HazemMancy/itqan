# log-probs of the models on real people's clips (rs = RetaSy, sb = sobolev), and Tilawa's listener. python runppl.py k N set models...
import sys,os,json,time,numpy as np;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.dont_write_bytecode=True
sys.path[:0]=["/home/user/w/s","/home/claude/itqan/tools/student","/home/claude/itqan/training","/home/user/w/tilawa"];import eval as E
W="/home/user/w/";k,N=int(sys.argv[1]),int(sys.argv[2]);what=sys.argv[3];ms=sys.argv[4:]
class T:
    def __init__(s,t):from tilawa_listener import Listener;s.l=Listener(W+f"tilawa/{t}/model.onnx",W+f"tilawa/{t}/manifest.json",1)
    def logp(s,x):return s.l.logp(x)
class FT:                                   # a trained copy of the streaming base (ctr/<name>.pt), read as it streams
    def __init__(s,n):
        import torch,fctorch,fcm;torch.set_num_threads(1);s.t=torch;s.f=fcm;n,_,b=n.partition("@")
        if b:fctorch.CH=int(b);fctorch.LC=78//int(b)
        s.m=fctorch.FC();s.m.load_state_dict(torch.load(W+f"ctr/{n}.pt"));s.m.eval()
    def logp(s,x):
        y=np.concatenate([np.zeros(6400,np.float32),x,np.zeros(16000,np.float32)])
        with s.t.no_grad():l=s.m(s.f.mel(y)[None])[0].numpy()
        return l[10:10+int(np.ceil((len(x)+16000)/640))-2]
def mk(m):
    if m[:3]=="fcs":                          # the untouched base with small blocks: fcs6 = 6 frames of 40 ms
        import torch,fctorch;f=FT.__new__(FT);import fcm;torch.set_num_threads(1);f.t,f.f=torch,fcm;fctorch.CH=int(m[3:]);fctorch.LC=78//fctorch.CH;f.m=fctorch.load().eval();return f
    if os.path.exists(W+f"ctr/{m.split(chr(64))[0]}.pt") and m[:2] in("fc","fr") and m!="fc1":return FT(m)
    if m in("fc1","fcz"):import fcm;return fcm.M(threads=1)
    if m=="q4":import xp;return xp.Ort(W+"x4/q.onnx")
    if m[:3]=="til":return T(m[3:])
    e=E.Model("hisn" if m=="hisn" else "app-"+m,W+dict(hisn="m/hisn.onnx",v3="m/v3/student-int8.onnx",run3="q/run3-full-int8.onnx",run3live="q/run3-live-int8.onnx")[m],1);e.lp=e.logp;e.logp=lambda x:e.lp(x)[0];return e
M={m:mk(m) for m in ms};out={};sec={m:0. for m in ms};au=0
if what=="ikh":
    import aio_real as R;seen=set();L=[]
    for r in R.rows("ikhlas"):
        w=R.person(r["audio"]["path"]);f=r["file_name"]
        if w is None or f in seen:continue
        seen.add(f);x=R.sound(r["audio"])
        if len(x)<28*16000:L.append((f,x,0))
elif what in("clean","phone"):L=[(o["n"],f"ct2/{o['n']}.{what}.f32",np.float32) for o in json.load(open(W+"ct2/list.json"))]
else:L=[(str(o["n"]),f"{what}/{o['n']}.f16",np.float16) for o in json.load(open(W+what+"/list.json"))]
if what=="rs":L=[l for l,o in zip(L,json.load(open(W+"rs/list.json"))) if o["label"]]
if os.environ.get("EV"):L=L[::int(os.environ["EV"])]
for n,p,t in L[k::N]:
    x=p if t==0 else np.fromfile(W+p,t).astype(np.float32);au+=len(x)/16000
    if len(x)<8000:continue
    for m in ms:
        t0=time.time();out[m+"|"+n+("."+what if what in("clean","phone") else "")]=np.asarray(M[m].logp(x)).astype(np.float16);sec[m]+=time.time()-t0
np.savez(W+f"lp2/{what}-{'_'.join(ms)}-{k}.npz",**out);print({m:round(s/au,4) for m,s in sec.items()},len(out))
