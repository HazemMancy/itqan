# dev marks of small runs: python evc.py model.pt name k. Unseen shards (every kind made, clean and phone), right clips against near misses, dev people
import sys,json,pickle,torch,numpy as np,glob,os,torch.nn.functional as F
a=sys.argv;sys.argv=["x","n","1","0","0","0"];sys.path.insert(0,"/home/user/w/s");from ctr import *
import aio_real as R
os.environ["HF_HOME"]=W+"hf/home";Q=R.K.text();C0=[""]+V[1:]
m,fe=A.net(43);m.load_state_dict(l(a[1]));m.eval();out=dict(ff=[],mis=[],ppl=[])
def two(y):
    mel=D.app_mel(fe,y)[None]
    with torch.no_grad():return [m(mel)[0],m(mel,block=16)[0]]
def nll(lps,seqs):
    o=[]
    for lp in lps:
        L=lp[:,None].repeat(1,len(seqs),1);o.append(F.ctc_loss(L,torch.tensor([i for s in seqs for i in s]),torch.full((len(seqs),),len(lp)),torch.tensor([len(s) for s in seqs]),blank=0,reduction="none"))
    return torch.stack(o).numpy()   # [full/live, seqs]
sh=("00004","00036","00068","00199")[int(a[3])]
c=B.Cutter([i for i in A.items_of(W+f"un/shard-{sh}.pt",0,set()) if len(i["x"])<9*16000],V)
rng=np.random.default_rng(7);its=c.items[:90]
for n,it in enumerate(its):
    q=[i for i,_ in it["seq"]];al=edits(q,rng,24)
    for ph in(0,1):
        y=D.phone_view(it["x"],torch.zeros(len(it["x"])//640+1,2),rng)[0] if ph else it["x"]
        z=nll(two(y),[q]+al);out["ff"]+=[(ph,n,*(z[:,0]-z[:,j+1])) for j in range(len(al))]
for kind in B.KINDS:
    for n,it in enumerate(its[:60]):
        o=c.make(it,rng,(kind,),1)
        if not o:continue
        x,seq,did=o;_,k,nw,old=did[0]
        for ph in(0,1):
            y=D.phone_view(x,torch.zeros(len(x)//640+1,2),rng)[0] if ph else x
            z=nll(two(y),[seq[:k]+old+seq[k+len(nw):],seq]);out["mis"].append((kind,ph,n,*(z[:,0]-z[:,1])))
rows=[]
for k in range(4):rows+=[(f,o) for f,o in pickle.load(open(W+f"lpp/{k}.pkl","rb"))[0].items() if o["kind"]=="heard" and "#" not in f]
want=dict(sorted(rows)[int(a[3])::4][:110])
for r in R.rows("ikhlas"):
    o=want.get(r["file_name"])
    if not o:continue
    want.pop(r["file_name"]);x=R.sound(r["audio"])
    if len(x)>14*16000:continue
    t=Q[112,o["v"]];s=np.zeros(len(t))
    for lp in two(x):
        w=np.zeros(len(t))
        for i,b,q,no in R.K.score(lp.numpy().astype(float),t,C0,sukoon=True)[0]:
            if b==-2:continue
            w[i]=max(w[i],q[1],no) if b<0 else max([w[i],no]+[q[j] for j in range(3) if j!=b])
        s+=w/2
    out["ppl"]+=[(o["who"],R.bare(t[i]) in o["said"],s[i]) for i in range(len(t))]
os.makedirs(W+"evc",exist_ok=True);pickle.dump(out,open(W+f"evc/{a[2]}-{a[3]}.pkl","wb"));print("done",a[2],a[3],{k:len(v) for k,v in out.items()})
