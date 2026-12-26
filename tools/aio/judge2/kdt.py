"""Small proof: the streaming base learns the doubts of two judges together (run 3 and itself before training), on what
they hear clean, while it hears the same clip as on a phone. For each clip, readings that differ in one sound (haraka,
letter, sound left out or added): the margin log P(text) - log P(other), averaged over the teachers, is the target.
python kdt.py name steps lr freeze weight"""
import sys,json,random,time,glob,os;sys.dont_write_bytecode=True;sys.path[:0]=["/home/user/w/s"]
import torch,numpy as np,torch.nn.functional as F
A0=sys.argv;import fctorch,fcm;sys.argv=["ctr.py","x","1","0","0","0"];import ctr;from ctr import A,B,D,V,W
name,steps,lr,fz,w=A0[1],int(A0[2]),float(A0[3]),int(A0[4]),float(A0[5]);NA=10;BS=5;torch.set_num_threads(4);torch.manual_seed(5)
app=D.app_mel;fmel=lambda y:fcm.mel(np.concatenate([np.zeros(6400,np.float32),np.asarray(y,np.float32),np.zeros(9000,np.float32)]))
def nll(lp,L,seqs):                         # lp [T,V] -> -log P of each sequence
    n=len(seqs);t=torch.tensor([i for s in seqs for i in s]);l=torch.tensor([len(s) for s in seqs])
    return F.ctc_loss(lp[:,None].expand(-1,n,-1),t,torch.full((n,),L),l,blank=0,zero_infinity=False,reduction="none")
def clips(rng):
    """(sound, sounds in it, who): recitations, people's own clips, with a share of made mistakes."""
    sh=sorted(glob.glob(W+"sh/*.pt"));real=sorted(glob.glob(W+"rw/real-*.pt"))[:12];voices=[]
    R=ctr.C(sh,None,V,0,6,7,.25,.3,.5,real=[W+"rw/ikhlas.pt"]+real,real_share=.5);it=R._real(rng)
    while True:
        for items,who,cut in R._sources(0,1,rng):
            for k in rng.permutation(len(items)):
                x=next(it) if rng.random()<.6 else items[k];mine=x is not items[k]
                if len(x["x"])>10*16000 or len(x["x"])<24000:continue
                s,q=x["x"],[i for i,_ in x["seq"]]
                if not mine and rng.random()<.4:
                    n=cut.make(x,rng,B.KINDS,3)
                    if n:s,q=n[:2]
                y,_=D.augment(s,x["lp"],rng,voices,.7);voices.append(s);del voices[:-24]
                if len(q)>=8:yield np.asarray(s,np.float32),np.asarray(y,np.float32),q
if __name__=="__main__":
    rng=np.random.default_rng(11);m=fctorch.load();old=fctorch.load().eval();run3,fe=A.net(43);run3.load_state_dict(ctr.l("run3/best.pt"));run3.eval();avg=B.Average(m,.98)
    for z in list(m.encoder.pre_encode.parameters())+[p for l in m.encoder.layers[:fz] for p in l.parameters()]:z.requires_grad=False
    P=[p for p in m.parameters() if p.requires_grad];opt=torch.optim.AdamW(P,lr=lr,weight_decay=.01);g=clips(rng);t=time.time();H=[];m.train()
    for step in range(steps):
        tot=0;h=[]
        for _ in range(BS):
            x,y,q=next(g);alts=ctr.edits(q,rng,NA)
            if len(alts)<4:continue
            with torch.no_grad():
                a=old(fmel(x)[None])[0];b=run3(app(fe,x)[None])[0].float()
                T=[]
                for lp in(a,b):
                    try:z=nll(lp,lp.shape[0],[q]+alts)
                    except Exception:z=torch.full((len(alts)+1,),float("inf"))
                    T.append((z[1:]-z[0]).clamp(-12,12))
                tg=(T[0]+T[1])/2;ok=torch.isfinite(tg)
            s=m(fmel(y)[None])[0];z=nll(s,s.shape[0],[q]+alts);mg=(z[1:]-z[0])
            ok&=torch.isfinite(mg.detach())
            if not ok.any() or not torch.isfinite(z[0]):continue
            c=z[0]/len(q);k=F.smooth_l1_loss(torch.tanh(mg[ok]/6)*6,torch.tanh(tg[ok]/6)*6)
            ((c+w*k)/BS).backward();h.append((c.item(),k.item(),float(((mg>0)==(tg>0))[ok].float().mean())))
        torch.nn.utils.clip_grad_norm_(P,1.0)
        for o in opt.param_groups:o["lr"]=lr*min(1,(step+1)/20)*max(.1,.5*(1+np.cos(np.pi*step/steps)))
        opt.step();opt.zero_grad(set_to_none=True);avg.add(m);H+=h
        if step%10==9:print(name,step+1,np.mean(H[-50:],0).round(3),round((time.time()-t)/(step+1),2),"s/step",flush=True)
        if step+1==steps:torch.save(avg.m.state_dict(),W+f"ctr/{name}.pt")
