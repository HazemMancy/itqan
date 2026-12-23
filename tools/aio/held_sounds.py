# is the length of a held sound measurable from WHEN the sounds around it are heard? original clip against the edited one
# data folder: /home/user/w (run from it)
import sys,json,torch,numpy as np
sys.dont_write_bytecode=True;sys.path.insert(0,"/home/claude/itqan/training");import aio_exp1 as A,aio_exp2 as B,distill as D
torch.set_num_threads(1);V=json.load(open("aio/vocab.json"))["vocab"]
l=lambda p:(lambda d:d.get("model",d))(torch.load(p,weights_only=True,map_location="cpu"));h,v=l("aio/hisn-init.pt"),l("aio/init.pt")
m,fe=A.net(43);m.load_state_dict({k:.75*h[k].float()+.25*v[k].float() for k in v});m.eval()
hold=[i for i in A.items_of("aio/shards/shard-00199.pt",0,set()) if len(i["x"])<10*16000]
c=B.Cutter(hold,V)
def heard(x):
    with torch.no_grad():lp=m(D.app_mel(fe,x)[None])[0]
    o=[];p=0
    for t,i in enumerate(lp.argmax(-1).tolist()):
        if i and i!=p:
            if o and o[-1][0]==i:o[-1][2]=t       # run: first and last time
            else:o.append([i,t,t])
        p=i
    return o
def span(o,k,sym):       # around the k-th run (runs collapsed): from the sound before to the sound after
    for d in (0,-1,1,-2,2,-3,3):
        j=k+d
        if 0<j<len(o)-1 and o[j][0]==sym:return (o[j+1][1]-o[j-1][2])*.02
for phone in(0,1):
  for kind in("shorter","longer"):
    r=np.random.default_rng(41);R=[]
    for it in c.items:
        e=c.make(it,r,(kind,),1)
        if not e or len(R)>=60:continue
        x,seq,did=e;_,k,new,old=did[0];run=len(A.letters(seq[:k+1]))-1
        y=it["x"];true=(len(x)-len(y))/16000
        if phone:
            g=lambda z:D.phone_view(z,torch.zeros(len(z)//640+1,2),np.random.default_rng(len(y)))[0];n0=len(y);y=g(y);x=g(x);true*=len(y)/n0
        a,b=span(heard(y),run,new[0]),span(heard(x),run,new[0])
        if a is None or b is None:R.append(None);continue
        R.append((true,b-a,b/a))
    g=[z for z in R if z];e=np.array([z[1]-z[0] for z in g]);t=np.array([z[0] for z in g])
    print("phone" if phone else "clean",kind,"cases",len(R),"found",len(g),"true change median",round(float(np.median(t)),2),"error median abs",round(float(np.median(np.abs(e))),3),"within 0.06 s",round(float(np.mean(np.abs(e)<=.06)*100)),"right direction by >0.06",round(float(np.mean(np.sign(t)*np.array([z[1] for z in g])>.06)*100)),flush=True)
