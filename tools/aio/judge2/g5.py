import sys,os,glob,time;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.path.insert(0,"/home/claude/itqan/training")
import aio5 as X,aio_exp2 as B,torch,numpy as np,random;torch.set_num_threads(4);torch.manual_seed(5);W="/home/user/w/"
m=X.M.load(W+"ctr/frm5.pt");base=X.M.load(W+"fc/model.safetensors").eval()
for p in base.parameters():p.requires_grad_(False)
R=sorted(glob.glob(W+"aio*/people*/*.pt")+glob.glob(W+"rw/*ikhlas*.pt"));free=X.retasy("/tmp/aio4",lambda u,n:W+"retasy/"+n.split("-")[1],False)[1]
C=iter(X.Clips(sorted(glob.glob(W+"un/*.pt")),X.J.V,4,3,[],free,.15,real_share=0));o=torch.optim.AdamW(m.parameters(),lr=2e-5,weight_decay=.01);avg=B.Average(m,.98);r=random.Random(3);H=[];t=time.time();N=130
for i in range(N):
    for g in o.param_groups:g["lr"]=2e-5*min(1,(i+1)/15)*max(.1,.5*(1+np.cos(np.pi*i/N)))
    l,c,k=X.loss_of(m,base,next(C),r.choices(X.BLOCKS,X.SHARE)[0],"cpu","cpu");o.zero_grad();l.backward();torch.nn.utils.clip_grad_norm_(m.parameters(),1.);o.step();avg.add(m);H.append((c,k))
    if i%10==9:print(i+1,np.mean(H[-10:],0).round(3),round((time.time()-t)/(i+1),1),"s/step",flush=True)
torch.save(avg.m.state_dict(),W+"ctr/frg.pt")
