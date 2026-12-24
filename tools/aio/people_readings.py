# test people (who%5==0) and other people none of whose clips were trained on: judge scores of each model. args: part parts models...
import sys,os,json,torch,numpy as np
os.environ["HF_HOME"]="/home/user/w/hf/home";sys.dont_write_bytecode=True
sys.path.insert(0,"/home/claude/itqan/training");import aio_real as R,aio_exp1 as A,distill as D
torch.set_num_threads(1);W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];C=[""]+V[1:];Q=R.K.text()
l=lambda p:(lambda d:{k:v.float() for k,v in d.get("model",d).items()})(torch.load(p,weights_only=True,map_location="cpu"))
P=dict(run2="run2/best.pt",run3="run3/best.pt",run1="run1/aio-exp1.pt",hisn="aio/hisn-init.pt")
info=json.load(open("/home/claude/itqan/training/real_labels.json"));tr={c["file"] for c in info["ikhlas"]};trp={c["who"] for c in info["ikhlas"]}
rows=[r for r in R.rows("ikhlas")];n=[r["file_name"] for r in rows]
pick=[]
for r in rows:
    w=R.person(r["audio"]["path"])
    if w is None:continue
    if w%5==0 or (n.count(r["file_name"])==1 and r["file_name"] not in tr):pick.append((r,w))
if sys.argv[1]=="count":
    f=lambda g:[(len(g),len({w for _,w in g}),sum(bool(R.ikhlas_marks(r)[0]) for r,_ in g))]
    print("test",f([x for x in pick if x[1]%5==0]),"people never trained on",f([x for x in pick if x[1]%5 and x[1] not in trp]),"clips never trained on, person heard",f([x for x in pick if x[1]%5 and x[1] in trp]));sys.exit()
k,N=int(sys.argv[1]),int(sys.argv[2]);M={}
for a in sys.argv[3:]:
    s=l(W+P[a]) if a in P else None
    if a[:3]=="avg":f=int(a[3:])/100;x,y=l(W+P["run2"]),l(W+P["run3"]);s={q:x[q]*(1-f)+y[q]*f for q in x}   # avg75: three quarters run 3
    m,fe=A.net(43);m.load_state_dict(s);m.eval();M[a]=m
import pickle
Z={a:{} for a in M};meta={}
for r,w in pick[k::N]:
    x=R.sound(r["audio"])
    if not .5*D.SR<len(x)<28*D.SR:continue
    sd,ec=R.ikhlas_marks(r);key=r["file_name"]
    if key in meta:key+="#2"
    meta[key]=dict(who=w,v=int(r["verse_number"]),kind="test" if w%5==0 else "new" if w not in trp else "heard",said=sorted(sd),echo=sorted(ec),loc=r["error_location"],why=r["error_explanation"])
    mel=D.app_mel(fe,x)[None]
    with torch.no_grad():
        for a,m in M.items():Z[a][key]=m(mel)[0].numpy().astype(np.float16)
pickle.dump((meta,Z),open(W+f"lpp/{k}.pkl","wb"));print("ok",len(meta))
