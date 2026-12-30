# a small detector on the ear's inner layers. python hnet.py LAYERS(e.g. 0123) seeds
import sys,glob,pickle,numpy as np,torch,torch.nn as nn;W="/home/user/w/";sys.path[:0]=[W+"s"];import judge3 as K
torch.set_num_threads(4);KS=K.KS
class H(nn.Module):
    def __init__(s,nl,base=1,h=192,d=16):
        super().__init__();s.nl=nl;s.base=base;s.k=nn.Embedding(len(KS),8);s.e=nn.Embedding(K.NSYM,d)
        s.p=nn.Linear(nl*96,96);s.a=nn.Linear(96*3+8+4*d+(K.NF if base else 0),h);s.b=nn.Linear(h,64);s.g=nn.Linear(8+4*d,h);s.c=nn.Linear(64,1);s.dr=nn.Dropout(.2);s.register_buffer("m",torch.zeros(K.NF));s.register_buffer("v",torch.ones(K.NF))
    def forward(s,k,y,x,h):                                  # h [B,3,nl*96]
        q=torch.cat([s.k(k),s.e(y).flatten(1)],1);z=[s.dr(s.p(h)).flatten(1),q]+([((x-s.m)/s.v).clamp(-6,6)] if s.base else [])
        return s.c(torch.relu(s.b(s.dr(torch.relu(s.a(torch.cat(z,1)))*torch.sigmoid(s.g(q))))))[:,0]
def load(names):
    X={};o=0;A=[]
    for nm in names:
        for p in sorted(glob.glob(W+f"hd/{nm}-?.npz")):
            z=np.load(p)
            for k in z.files:a=z[k];X[k]=(o,len(a));o+=len(a);A.append(a)
    return X,torch.from_numpy(np.concatenate(A))
def rows(R,X,ik,iy,it):
    R=[r for r in R if r[0] in X];k=torch.tensor([r[ik] for r in R]);y=torch.tensor([r[iy] for r in R]);x=torch.tensor(np.array([r[iy+1] for r in R],np.float32))
    I=[]
    for r in R:
        o,n=X[r[0]];c=int(round(r[it][1]));f=lambda i:o+min(max(i,0),n-1);I.append([f(c-2),f(c-1),f(c),f(c+1),f(c+2),f(c+3)])
    return R,k,y,x,torch.tensor(I)
def look(Z,I,ly):q=Z[I][:,:,ly].float().flatten(2);return torch.stack([q[:,0:2].mean(1),q[:,2:4].mean(1),q[:,4:6].mean(1)],1).clamp(-8,8)
def train(D,Z,ly,base,seed,ep=4,B=1024,extra=None):
    R,k,y,x,I=D;t=torch.tensor([float(r[3]) for r in R]);w=torch.ones(len(t))
    if extra:k,y,x,I,t=[torch.cat([a,b]) for a,b in zip((k,y,x,I,t),extra)];w=torch.cat([w,torch.full((len(extra[4]),),3.)])
    torch.manual_seed(seed);n=H(len(ly),base);n.m=x.mean(0);n.v=x.std(0)+1e-3;o=torch.optim.AdamW(n.parameters(),lr=2e-3,weight_decay=.03);N=len(t);S=ep*(N//B);i=0
    for e in range(ep):
        for q in torch.randperm(N)[:N//B*B].view(-1,B):
            for g in o.param_groups:g["lr"]=2e-3*min(1,i/200)*.5*(1+np.cos(np.pi*i/S))
            yy=y[q].clone();yy[torch.rand(yy.shape)<.1]=0
            l=(nn.functional.binary_cross_entropy_with_logits(n(k[q],yy,x[q],look(Z,I[q],ly)),t[q],reduction="none")*w[q]).mean();o.zero_grad();l.backward();o.step();i+=1
    return n.eval()
@torch.no_grad()
def score(n,D,Z,ly):_,k,y,x,I=D;return torch.cat([n(k[i:i+8192],y[i:i+8192],x[i:i+8192],look(Z,I[i:i+8192],ly)) for i in range(0,len(k),8192)]).numpy()
