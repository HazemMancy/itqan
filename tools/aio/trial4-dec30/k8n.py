# trial 4: the ear's upper layers taught by the judge's own answer: real people's marked mistakes, and real recitation asked about a changed text
# python k8.py NAME steps lr FOLD(users kept out, 0-3; -1 none) [real share 0-1]
import sys,json,time,glob,collections,numpy as np,torch,torch.nn as nn,torch.nn.functional as F
W="/home/user/w/";NM,N,LR,FD=sys.argv[1],int(sys.argv[2]),float(sys.argv[3]),int(sys.argv[4]);sys.path[:0]=[W+"s",W+"k8","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
torch.set_num_threads(int(__import__("os").environ.get("TH","2")));torch.manual_seed(3);rng=np.random.default_rng(11);CUT=8;NOWA=__import__("os").environ.get("NOWA")
import judge3 as K,judge2 as J,k8post as Q,aio4_model as M,importlib
def meta(S):sys.argv=["x",S,"x"];sys.modules.pop("j2t",None);return importlib.import_module("j2t").M
IKM,WAM=meta("ikh"),meta("wa");WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};import sc6
TR={m[0]:m for j in range(4) for m in json.load(open(W+f"lp2/tr-fr4-{j}.json"))};Z={}
BIG=np.load(W+"k8/h.npy",mmap_mode="r");Z={k:torch.from_numpy(np.ndarray(v[1:],BIG.dtype,BIG,v[0]*2)) for k,v in json.load(open(W+"k8/h.json")).items()} if __name__=="__main__" else {}
nm=sorted({k.rsplit("|",1)[0] for k in Z});kept=lambda u:FD>=0 and int(u[-2:])%4==FD
IK=[n for n in nm if n[:3]=="ikh" and n[4:] in IKM];WA=[n for n in nm if n[:2]=="wa" and not kept(WL[n[3:]]["u"])];TP=[n for n in nm if n[:2]=="tr" and TR[n[3:]][5]=="people"];TQ=[n for n in nm if n[:2]=="tr" and TR[n[3:]][5]!="people"]
RULE=dict(Idgham_NoGhunnah="A",Qalqala="Q",Iqlab="I",Ikhfa="H",Ikhfa_Shafawi="W",Mad_Tabeei="m",Idgham_Mutjanisain="A",Idgham_Mutqaribain="A",Idgham_Ghunnah="A",Idgham_Shafawi="W");LET="cvogdmle"
def ask(n):
    """[(places, the ones said right, [groups of which one was said wrong])]"""
    S0,i=n.split("|")
    if S0=="tr":
        S=K.slots(*TR[i][1:5]);o=[(S,[j for j,z in enumerate(S) if z[0] in Q.WRONG],[])];C,l=K.mist(S,rng,.09)
        if l:o.append((C,[j for j in range(len(C)) if C[j][0] in Q.WRONG and all(abs(j-q)>3 for q in l)],[[j] for j in l]))
        return o
    s,a,lo,hi,bad,_,_=(IKM if S0=="ikh" else WAM)[i];S=K.slots(s,a,lo,hi);g=[];b=[]
    if S0=="ikh":
        for w in range(lo,hi):
            c=[j for j,z in enumerate(S) if z[1]==w and z[0] in LET];q=[j for j,z in enumerate(S) if z[1]==w and z[0]=="Q"];l=sc6.qlab(i,w)
            if bad[w-lo]:b+=[c]
            else:g+=c
            if q and l==1:b+=[q]
            elif q and l==0:g+=q
    else:
        o=WL[i];kd=RULE.get(o["sub"],"" if o["cat"]=="Tajweed" else LET);bw=[x for x in o["bad"] if x is not None]
        if not o["wrong"]:g=[j for j,z in enumerate(S) if z[0] in Q.WRONG]
        else:
            nr=(lambda w:any(abs(w-x)<2 for x in bw)) if o["cat"]=="Tajweed" else (lambda w:w in bw);g=[j for j,z in enumerate(S) if z[0] in Q.WRONG and not nr(z[1])]
            for x in ([bw] if o["cat"]=="Tajweed" else [[x] for x in bw]):
                c=[j for j,z in enumerate(S) if z[1] in x and z[0] in kd]
                if c:b.append(c)
    return [(S,g,b)]
class Up(nn.Module):
    def __init__(s,m):super().__init__();s.layers=m.encoder.layers[CUT:];s.head=m.head
    def forward(s,x,lens,block=6):
        T=x.shape[1];pos=torch.arange(T-1,-T,-1.)[:,None];dv=torch.exp(torch.arange(0,512,2)*-(np.log(1e4)/512));pe=torch.zeros(2*T-1,512);pe[:,0::2]=torch.sin(pos*dv);pe[:,1::2]=torch.cos(pos*dv)
        c=torch.arange(T)//block;d=c[:,None]-c[None];mask=~((d>=0)&(d<=M.PAST//block));pad=torch.arange(T)[None]>=lens[:,None];mk=mask[None,None]|pad[:,None,None,:]
        for l in s.layers:x=l(x,pe[None],mk,pad)
        l=s.head(x).log_softmax(-1);return torch.cat([torch.logaddexp(l[...,:1],l[...,1:2]),l[...,2:]],-1)
if __name__=="__main__":
    full=M.load(W+"ctr/fr4.pt");m=Up(full);avg={k:v.detach().clone() for k,v in m.state_dict().items()};TH=dict(c=.9,v=.9,o=.4,e=.5,g=.5,d=.4,m=.5,l=.5);print("clips",len(IK),len(WA),len(TP),len(TQ),"kept",FD,flush=True)
    IB=[n for n in IK if sum(map(len,ask(n)[0][2]))] ;WB=[n for n in WA if ask(n)[0][2]];pick=lambda L:L[int(rng.integers(len(L)))];off=M.LEAD//640
    o=torch.optim.AdamW(m.parameters(),lr=LR,weight_decay=.01);Hs=collections.deque(maxlen=20);t0=time.time()
    for i in range(N):
        for g in o.param_groups:g["lr"]=LR*min(1,(i+1)/15)*max(.1,.5*(1+np.cos(np.pi*i/N)))
        ns=[pick(IB if rng.random()<.6 else IK),pick(TP) if NOWA else pick(WB if rng.random()<.6 else WA),pick(TP),pick(TP if rng.random()<.5 else TQ)];X=[Z[n+("|p" if rng.random()<.5 else "|c")].float() for n in ns];ln=torch.tensor([len(x) for x in X])
        s=m(nn.utils.rnn.pad_sequence(X,batch_first=True),ln);r=nn.utils.rnn.pad_sequence([Z[n+"|l"].float() for n in ns],batch_first=True);A=[(b,)+q for b,n in enumerate(ns) for q in ask(n)];fr=ln-off-2
        od=Q.odds(s[torch.tensor([q[0] for q in A]),off:],torch.tensor([int(fr[q[0]]) for q in A]),[q[1] for q in A],J.CI,J.BASE);lp=[];ln_=[]
        for v,(b,S,gd,bd) in zip(od,A):
            th=lambda js:torch.tensor([float(np.log(TH.get(S[j][0],.5)/(1-TH.get(S[j][0],.5)))) for j in js],dtype=v.dtype)
            if gd:x=v[gd]-th(gd);ln_.append(F.softplus(x).topk(min(6,len(gd))).values.mean())
            for c in bd:j=c[int(v[c].argmax())];lp.append(F.softplus(-(v[j]-th([j])[0])))
        P=torch.stack(lp).mean() if lp else s.sum()*0;G=torch.stack(ln_).mean();n=(r.argmax(-1)!=0).float();tt=torch.arange(r.shape[1])[None];n=(n*(tt<ln[:,None])).sum(1).clamp(min=4);k=[]
        for d in range(5):
            q=r.shape[1]-d;z=(r[:,:q].exp()*(r[:,:q]-s[:,d:])).sum(-1);k.append((z*(tt[:,:q]<(ln-d)[:,None])).sum(1)/n)
        kd=torch.stack(k).min(0).values.mean();l=.15*(P+G)+2*kd;o.zero_grad();l.backward();torch.nn.utils.clip_grad_norm_(m.parameters(),1.);o.step();Hs.append((float(P.detach()),float(G.detach()),float(kd.detach())))
        with torch.no_grad():
            for q,v in m.state_dict().items():avg[q].mul_(.98).add_(v,alpha=.02)
        if i%20==19:print(i+1,np.mean(Hs,0).round(3),round((time.time()-t0)/(i+1),2),"s/step",flush=True)
    m.load_state_dict(avg);torch.save({k:v.half() for k,v in m.state_dict().items()},W+f"k8/{NM}.pt")
