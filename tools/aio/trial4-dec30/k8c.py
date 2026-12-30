# trial 4, part 1: the ear's middle layer (after layer CUT) for every clip, as it is and as over a phone, and what the ear says of the clean one
import sys,os,json,glob,numpy as np,torch;k=int(sys.argv[1]);W="/home/user/w/";os.environ["HF_HOME"]=W+"hf/home";torch.set_num_threads(1)
sys.path[:0]=[W+"s","/home/claude/itqan/training","/home/claude/itqan/tools/student"];CUT=8
import aio4_model as M,aio_exp1 as A,aio_exp2 as B,distill as D
mod=M.load(W+"ctr/fr4.pt").eval();H={};mod.encoder.layers[CUT-1].register_forward_hook(lambda m,a,o:H.__setitem__(0,o))
@torch.no_grad()
def hid(x):l=mod(M.mel(x)[None],block=6)[0];return H[0][0].half().numpy(),l.half().numpy()
def clips():
    metas={m[0]:m for j in range(4) for m in json.load(open(W+f"lp2/tr-fr4-{j}.json"))};L=[]
    for f in sorted(glob.glob(W+"rw/real-*.pt")):L+=[(it,"people") for it in B.real_items(f,0)]
    for f in sorted(glob.glob(W+"un/*.pt")):L+=[(it,"readers") for it in A.items_of(f,0,D.test_skeletons())]
    for i in range(k,len(L),4):
        if str(i) in metas and len(L[i][0]["x"])<9*16000:yield "tr|%d"%i,np.asarray(L[i][0]["x"],np.float32),L[i][0]["lp"]
    L=None
    import aio_real as R;seen=set();n=0
    for r in R.rows("ikhlas"):
        w=R.person(r["audio"]["path"]);f=r["file_name"]
        if w is None or f in seen or int(w)%5==0:continue
        seen.add(f);n+=1
        if n%4==k:
            x=R.sound(r["audio"])
            if 8000<len(x)<12*16000:yield "ikh|"+f,x,torch.zeros(max(1,len(x)//640),2)
    for o in json.load(open(W+"wa/list.json"))[k::4]:
        x=np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32)
        if len(x)<14*16000:yield "wa|%d"%o["n"],x,torch.zeros(max(1,len(x)//640),2)
out={};rng=np.random.default_rng(k);vo=[]
for n,x,lp in clips():
    try:y,_,z=D.augment(x,lp,rng,vo,1.,with_plain=True)
    except Exception as e:print(n,e);continue
    z=np.asarray(z,np.float32);y=np.asarray(y,np.float32);vo.append(z);del vo[:-24]
    if len(y)!=len(z):continue
    a,l=hid(z);b,_=hid(y);out[n+"|c"]=a;out[n+"|p"]=b;out[n+"|l"]=l
np.savez(W+f"k8/h-{k}.npz",**out);print(k,len(out)//3,sum(v.nbytes for v in out.values())/1e6,"MB")
