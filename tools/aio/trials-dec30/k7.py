# trial 3: two longer-listening teachers (run 4 and the base, 0.52 s blocks, clean sound) teach the 0.24 s ear on real people's clips and readers, as over a phone
import sys;A0=sys.argv;sys.argv=["x","k","1","1","0"];sys.path[:0]=["/home/user/w/s"];import k6 as K;from k6 import *
sys.argv=A0;NM,N,LR=A0[1],int(A0[2]),float(A0[3]);torch.set_num_threads(4);torch.manual_seed(9)
m=X.M.load(W+"ctr/fr4.pt");t1=X.M.load(W+"ctr/fr4.pt").eval();t2=X.M.load(W+"fc/model.safetensors").eval()
for q in(t1,t2):
    for p in q.parameters():p.requires_grad_(False)
class Two:
    def __call__(s,x,l):return torch.logaddexp(t1(x,l),t2(x,l))-np.log(2)
rng=np.random.default_rng(3);P=[]
for f in sorted(glob.glob(W+"rw/real-*.pt")):
    for it in B.real_items(f,0):
        x=np.asarray(it["x"],np.float32)
        if 1.2*16000<len(x)<11*16000:P.append((np.clip(x,-1,1)*32767).astype(np.int16))
R=[(np.clip(np.asarray(it["x"],np.float32),-1,1)*32767).astype(np.int16) for g in items() for it in g if fit0(it["x"])];print("people",len(P),"readers",len(R),flush=True)
def gen():
    vo=[];pool=[]
    while 1:
        S=P if rng.random()<.6 else R;x=S[int(rng.integers(len(S)))].astype(np.float32)/32767;y,_,x=D.augment(x,torch.zeros(max(1,len(x)//640),2),rng,vo,.6,with_plain=True);vo.append(np.asarray(x,np.float32));del vo[:-24];a,b=X.M.mel(x),X.M.mel(y)
        if a.shape!=b.shape:continue
        pool.append((a,b,None))
        if len(pool)>=32:
            pool.sort(key=lambda p:p[0].shape[1])
            for q in rng.permutation(8):yield X.collate(pool[4*q:4*q+4])
            pool=[]
C=gen();o=torch.optim.AdamW(m.parameters(),lr=LR,weight_decay=.01);avg=B.Average(m,.98);H=[];t=time.time()
for i in range(N):
    for g in o.param_groups:g["lr"]=LR*min(1,(i+1)/15)*max(.1,.5*(1+np.cos(np.pi*i/N)))
    l,c,k=X.loss_of(m,Two(),next(C),6,"cpu","cpu",kd=1.);o.zero_grad();l.backward();torch.nn.utils.clip_grad_norm_(m.parameters(),1.);o.step();avg.add(m);H.append((c,k))
    if i%10==9:print(i+1,np.mean(H[-10:],0).round(3),round((time.time()-t)/(i+1),1),"s/step",flush=True)
torch.save(avg.m.state_dict(),W+f"ctr/{NM}.pt")
