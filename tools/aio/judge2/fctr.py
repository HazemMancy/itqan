# small training of the streaming base (muaalem-fastconformer) on our mistakes. python fctr.py name steps lr changed real_share freeze [near weight]
import sys,json,random,time,glob,os;sys.dont_write_bytecode=True
sys.path[:0]=["/home/user/w/s"];import torch,numpy as np,torch.nn.functional as F
A0=sys.argv;import fctorch,fcm
sys.argv=["ctr.py","x","1","0","0","0"];import ctr;from ctr import A,B,D,V,W
name,steps,lr,ch,rs,fz=A0[1],int(A0[2]),float(A0[3]),float(A0[4]),float(A0[5]),int(A0[6]);w=float(A0[7]) if len(A0)>7 else 0
torch.set_num_threads(int(os.environ.get("TH","4")));torch.manual_seed(5)
# mel as this model wants it: 0.4 s of quiet before, then a multiple of 0.52 s chunks (13 frames of 40 ms)
D.app_mel=lambda fe,y:fcm.mel(np.concatenate([np.zeros(6400,np.float32),np.asarray(y,np.float32),np.zeros(9000,np.float32)]))
def lens_of(l):return (l+1).div(2,rounding_mode="floor")   # collate gives 20 ms frames of the app's model
class S(ctr.C):N=6 if w else 1
if __name__=="__main__":
    m=fctorch.load();avg=B.Average(m,.98)
    for p in m.encoder.pre_encode.parameters():p.requires_grad=False
    for l in m.encoder.layers[:fz]:
        for p in l.parameters():p.requires_grad=False
    real=sorted(glob.glob(W+"rw/real-*.pt"))[:12]
    dl=S(sorted(glob.glob(W+"sh/*.pt")),None,V,0,6,7,.25,ch,.5,real=[W+"rw/ikhlas.pt"]+real,real_share=rs)
    opt=torch.optim.AdamW([p for p in m.parameters() if p.requires_grad],lr=lr,weight_decay=.01);t=time.time();m.train();H=[]
    for step,((mel,lens,tgt,tlen),alts) in enumerate(dl):
        L=torch.full_like(lens,0);L=lens_of(lens);lp=m(mel);L=L.clamp(max=lp.shape[1]);c=F.ctc_loss(lp.transpose(0,1),tgt,L,tlen,blank=0,zero_infinity=True);loss=c;n=torch.zeros(())
        if w:n,_=ctr.near(lp,L,tgt,tlen,alts);loss=c+w*n
        loss.backward();torch.nn.utils.clip_grad_norm_([p for p in m.parameters() if p.requires_grad],1.0)
        for g in opt.param_groups:g["lr"]=lr*min(1,(step+1)/20)*max(.1,.5*(1+np.cos(np.pi*step/steps)))
        opt.step();opt.zero_grad(set_to_none=True);avg.add(m);H.append((c.item(),n.item()))
        if step%10==9:print(name,step+1,np.mean(H[-10:],0).round(3),tuple(lp.shape),round((time.time()-t)/(step+1),2),"s/step",flush=True)
        if step+1>=steps:break
    torch.save({k:v for k,v in avg.m.state_dict().items()},W+f"ctr/{name}.pt")
