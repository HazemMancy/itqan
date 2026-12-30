import sys,json,numpy as np,torch,time;W="/home/user/w/";sys.path[:0]=[W+"s",W+"k8"];import judge3 as K,judge2 as J,k8post as Q;torch.set_num_threads(4)
z=np.load(W+"lp2/tr-fr4-0.npz");M=json.load(open(W+"lp2/tr-fr4-0.json"));r=np.random.default_rng(1);B=[];SS=[];ref=[]
for c,m in enumerate(M[5:13]):
    S=K.slots(*m[1:5])
    if c%2:S,_=K.mist(S,r,.09)
    L=z[m[0]];p,_,_=K.post(L,S);B.append(torch.tensor(L.astype(np.float32)));SS.append(S);ref.append(p)
fr=torch.tensor([len(b) for b in B]);lp=torch.nn.utils.rnn.pad_sequence(B,batch_first=True).requires_grad_();t=time.time();p,b,lo=Q.post(lp,fr,SS,J.CI,J.BASE);print("largest difference from the judge",max(float(np.abs(p[k,:len(q)].detach().numpy()-q).max()) for k,q in enumerate(ref)),"frames",fr.tolist(),"fwd",round(time.time()-t,2))
t=time.time();o=Q.odds(lp,fr,SS,J.CI,J.BASE);o[:,5:9].sum().backward();print("fwd+back",round(time.time()-t,2),torch.isfinite(lp.grad).all())
