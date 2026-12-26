"""The training idea of itqan-aio 4, small: the streaming base learns to answer in small blocks and on phone sound what it says itself
in its own blocks on clean sound (frozen copy), beside the usual loss on what was really said (with made mistakes).
python kd2.py name steps lr freeze"""
import sys,random,time,glob,os;sys.dont_write_bytecode=True;sys.path[:0]=["/home/user/w/s"]
import torch,numpy as np,torch.nn.functional as F
A0=sys.argv;import fctorch as T,fcm;sys.argv=["ctr.py","x","1","0","0","0"];import kdt;from kdt import ctr,A,B,D,V,W,fmel
name,steps,lr,fz=A0[1],int(A0[2]),float(A0[3]),int(A0[4]);torch.set_num_threads(4);torch.manual_seed(5);BS=4
def ch(n):T.CH=n;T.LC=78//n
if __name__=="__main__":
    rng=np.random.default_rng(11);m=T.load();old=T.load().eval();avg=B.Average(m,.98)
    for z in list(m.encoder.pre_encode.parameters())+[p for l in m.encoder.layers[:fz] for p in l.parameters()]:z.requires_grad=False
    P=[p for p in m.parameters() if p.requires_grad];opt=torch.optim.AdamW(P,lr=lr,weight_decay=.01);g=kdt.clips(rng);t=time.time();H=[];m.train()
    for step in range(steps):
        X=[next(g) for _ in range(BS)];mx=[fmel(x) for x,_,_ in X];my=[fmel(y) for _,y,_ in X];n=max(z.shape[1] for z in mx+my)
        pad=lambda L:torch.stack([F.pad(z,(0,n-z.shape[1]),value=float(z.min())) for z in L]);l=torch.tensor([min(a.shape[1],b.shape[1])//4 for a,b in zip(mx,my)])
        with torch.no_grad():ch(13);r=old(pad(mx))
        ch([6,6,6,3,13][step%5]);s=m(pad(my));l=l.clamp(max=s.shape[1])
        c=F.ctc_loss(s.transpose(0,1),torch.tensor([i for *_,q in X for i in q]),l,torch.tensor([len(q) for *_,q in X]),blank=0,zero_infinity=True)
        best=[]                                     # it may answer up to two frames later than in its own blocks
        for d in(0,1,2):
            k=(r[:,:r.shape[1]-d].exp()*(r[:,:r.shape[1]-d]-s[:,d:])).sum(-1);ok=torch.arange(k.shape[1])[None]<(l-d)[:,None];best.append((k*ok).sum(1)/torch.tensor([len(q) for *_,q in X]))
        same=torch.tensor([1. if len(x)==len(y) else 0. for x,y,_ in X]);k=(torch.stack(best).min(0).values*same).sum()/same.sum().clamp(min=1)
        (c+.5*k).backward();torch.nn.utils.clip_grad_norm_(P,1.)
        for o in opt.param_groups:o["lr"]=lr*min(1,(step+1)/20)*max(.1,.5*(1+np.cos(np.pi*step/steps)))
        opt.step();opt.zero_grad(set_to_none=True);avg.add(m);H.append((c.item(),k.item(),same.mean().item()))
        if step%10==9:print(name,step+1,np.mean(H[-10:],0).round(3),round((time.time()-t)/(step+1),2),"s/step",flush=True)
    torch.save(avg.m.state_dict(),W+f"ctr/{name}.pt")
