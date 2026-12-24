# small run from run 3: usual loss alone, or with the "near miss" loss. python ctr.py name steps weight lr changed
import sys,json,random,time,torch,numpy as np,glob,torch.nn.functional as F,os
sys.dont_write_bytecode=True;sys.path.insert(0,"/home/claude/itqan/training");import aio_exp1 as A,aio_exp2 as B,distill as D
W="/home/user/w/";name,steps,w,lr,ch=sys.argv[1],int(sys.argv[2]),float(sys.argv[3]),float(sys.argv[4]),float(sys.argv[5]);src=sys.argv[6] if len(sys.argv)>6 else "run3/best.pt"
torch.set_num_threads(1);torch.manual_seed(5);V=json.load(open(W+"aio/vocab.json"))["vocab"];blank=0
SH=[i for i,c in enumerate(V) if c in A.SHORT];LE=[i for i,c in enumerate(V) if c in A.LETTERS];NR={i:[j for j in LE if V[j] in B.NEAR.get(V[i],())] for i in LE}
def edits(seq,rng,n):
    """n readings that differ from [seq] in one sound, as the judge's other choices do."""
    out=[];v=[k for k in range(1,len(seq)-1) if seq[k] in SH];c=[k for k in range(1,len(seq)-1) if seq[k] in LE]
    q=[k for k in c if seq[k+1] in LE and seq[k+1]!=seq[k] and seq[k-1]!=seq[k]]
    for _ in range(n*4):
        if len(out)>=n:break
        r=rng.random()
        if r<.3 and v:k=v[rng.integers(len(v))];out.append(seq[:k]+[[s for s in SH if s!=seq[k]][rng.integers(2)]]+seq[k+1:])
        elif r<.6 and v:k=v[rng.integers(len(v))];out.append(seq[:k]+seq[k+1:])
        elif r<.7 and q:k=q[rng.integers(len(q))];out.append(seq[:k+1]+[SH[rng.integers(3)]]+seq[k+1:])
        elif r<.9 and c:
            k=c[rng.integers(len(c))];o=NR[seq[k]] or [x for x in LE if x!=seq[k]];z=o[rng.integers(len(o))];a,b=k,k+1
            while a and seq[a-1]==seq[k]:a-=1
            while b<len(seq) and seq[b]==seq[k]:b+=1
            out.append(seq[:a]+[z]*(b-a)+seq[b:])
        elif c:
            k=c[rng.integers(len(c))]
            if seq[k-1]!=seq[k]!=seq[k+1]:out.append(seq[:k]+seq[k+1:])
    return out
class C(B.Clips):
    N=6
    def __iter__(self):
        rng=np.random.default_rng(self.seed*1000);voices=[];pool=[];real=self._real(rng) if self.real_share else None
        for items,who,cutter in self._sources(0,1,rng):
            for k in rng.permutation(len(items)):
                it,mine=items[k],real is not None and rng.random()<self.real_share
                if mine:it=next(real)
                if len(it["x"])>12*16000:continue
                x,seq=it["x"],[i for i,_ in it["seq"]];alt=[]
                new=cutter.make(it,rng,self.kinds,4) if not mine and rng.random()<self.changed and len(seq)>=8 else None
                if new:
                    x,seq=new[:2];alt=[seq[:k]+old+seq[k+len(nw):] for _,k,nw,old in new[2]]
                elif not mine and rng.random()<self.mixed and len(who[it["who"]])>1:
                    m=A.mix(it,who[it["who"]][int(rng.integers(len(who[it["who"]])))],0,rng)
                    if m:x,seq=m
                y,_=D.augment(x,it["lp"],rng,voices,self.phone);voices.append(x);del voices[:-24]
                mel=D.app_mel(self.fe,y);alt=(alt+edits(seq,rng,self.N))[:self.N]
                if len(seq)<8 or len(alt)<self.N or max(map(len,alt+[seq]))>=mel.shape[1]//2:continue
                pool.append((mel,seq,alt))
                if len(pool)>=self.batch*8:
                    pool.sort(key=lambda p:p[0].shape[1])
                    g=[pool[i:i+self.batch] for i in range(0,len(pool),self.batch)]
                    for i in rng.permutation(len(g)):yield A.collate([p[:2] for p in g[i]]),[p[2] for p in g[i]]
                    pool=[]
def near(lp,lens,tgt,tlen,alts,margin=3.0):
    N=len(alts[0]);L=lp.float().transpose(0,1);z=dict(blank=0,zero_infinity=True,reduction="none")
    said=F.ctc_loss(L,tgt,lens,tlen,**z);al=torch.tensor([i for a in alts for s in a for i in s]);ln=torch.tensor([len(s) for a in alts for s in a])
    o=F.ctc_loss(L.repeat_interleave(N,1),al,lens.repeat_interleave(N),ln,**z).view(-1,N)
    return F.softplus(margin-(o-said[:,None])).mean(),((o-said[:,None])<0).float().mean()
l=lambda p:(lambda d:{k:v.float() for k,v in d.get("model",d).items()})(torch.load(W+p,weights_only=False,map_location="cpu"))
if __name__=="__main__":
    m,fe=A.net(43);m.load_state_dict(l(src));avg=B.Average(m,.98)
    real=sorted(glob.glob(W+"rw/real-*.pt"))[:12]
    dl=C(sorted(glob.glob(W+"sh/*.pt")),fe,V,0,6,7,.25,ch,.5,real=[W+"rw/ikhlas.pt"]+real,real_share=.15);rnd=random.Random(3)
    opt=torch.optim.AdamW(m.parameters(),lr=lr,weight_decay=.01);t=time.time();m.train();S=[]
    for step,((mel,lens,tgt,tlen),alts) in enumerate(dl):
        lp=m(mel,lens,block=rnd.choice(A.BLOCKS));c=F.ctc_loss(lp.float().transpose(0,1),tgt,lens,tlen,blank=0,zero_infinity=True);n,bad=near(lp,lens,tgt,tlen,alts)
        (c+w*n).backward();torch.nn.utils.clip_grad_norm_(m.parameters(),1.0)
        for g in opt.param_groups:g["lr"]=lr*min(1,(step+1)/20)*max(.1,.5*(1+np.cos(np.pi*step/steps)))
        opt.step();opt.zero_grad(set_to_none=True);avg.add(m);S.append((c.item(),n.item(),bad.item()))
        if step%25==24:print(name,step+1,np.mean(S[-25:],0).round(3),round((time.time()-t)/(step+1),2),"s/step",flush=True)
        if step+1>=steps:break
    os.makedirs(W+"ctr",exist_ok=True);torch.save(avg.m.state_dict(),W+f"ctr/{name}.pt")
