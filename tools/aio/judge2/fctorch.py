# muaalem-fastconformer-base-v1 in plain torch (cache-aware streaming FastConformer; NeMo's layout), for training here
import math,torch,torch.nn as nn,torch.nn.functional as F
D,H,CH,LC=512,8,13,6
class Sub(nn.Module):
    def __init__(s):
        super().__init__();s.conv=nn.ModuleList([nn.Conv2d(1,256,3,2),nn.ReLU(),nn.Conv2d(256,256,3,2,groups=256),nn.Conv2d(256,256,1),nn.ReLU()]);s.out=nn.Linear(256*21,D)
    def forward(s,m):                       # m [B,80,T]
        x=m.transpose(1,2)[:,None];p=(2,1,2,1)
        x=F.relu(s.conv[0](F.pad(x,p)));x=F.relu(s.conv[3](s.conv[2](F.pad(x,p))))
        B,C,T,Q=x.shape;return s.out(x.transpose(1,2).reshape(B,T,C*Q))
class Att(nn.Module):
    def __init__(s):
        super().__init__()
        s.linear_q,s.linear_k,s.linear_v,s.linear_out=(nn.Linear(D,D) for _ in range(4));s.linear_pos=nn.Linear(D,D,bias=False);s.pos_bias_u=nn.Parameter(torch.zeros(H,D//H));s.pos_bias_v=nn.Parameter(torch.zeros(H,D//H))
    def forward(s,x,pe,mask):
        B,T,_=x.shape;f=lambda z:z.view(B,-1,H,D//H);q,k,v=f(s.linear_q(x)),f(s.linear_k(x)).transpose(1,2),f(s.linear_v(x)).transpose(1,2)
        p=s.linear_pos(pe).view(1,-1,H,D//H).transpose(1,2)
        ac=(q+s.pos_bias_u).transpose(1,2)@k.transpose(2,3);bd=(q+s.pos_bias_v).transpose(1,2)@p.transpose(2,3)
        b,h,t,L=bd.shape;bd=F.pad(bd,(1,0)).view(b,h,L+1,t)[:,:,1:].view(b,h,t,L)[...,:T]
        a=((ac+bd)/math.sqrt(D//H)).masked_fill(mask,-1e4).softmax(-1).masked_fill(mask,0)
        return s.linear_out((a@v).transpose(1,2).reshape(B,T,D))
class FF(nn.Module):
    def __init__(s):super().__init__();s.linear1,s.linear2=nn.Linear(D,4*D),nn.Linear(4*D,D)
    def forward(s,x):return s.linear2(F.silu(s.linear1(x)))
class Conv(nn.Module):
    def __init__(s):super().__init__();s.pointwise_conv1=nn.Conv1d(D,2*D,1);s.depthwise_conv=nn.Conv1d(D,D,9,groups=D);s.batch_norm=nn.LayerNorm(D);s.pointwise_conv2=nn.Conv1d(D,D,1)
    def forward(s,x,pad):
        x=F.glu(s.pointwise_conv1(x.transpose(1,2)),1).masked_fill(pad[:,None],0);x=s.depthwise_conv(F.pad(x,(8,0)))
        return s.pointwise_conv2(F.silu(s.batch_norm(x.transpose(1,2)).transpose(1,2))).transpose(1,2)
class Layer(nn.Module):
    def __init__(s):
        super().__init__();s.norm_feed_forward1,s.norm_self_att,s.norm_conv,s.norm_feed_forward2,s.norm_out=(nn.LayerNorm(D) for _ in range(5));s.feed_forward1,s.feed_forward2,s.self_attn,s.conv=FF(),FF(),Att(),Conv()
    def forward(s,x,pe,mask,pad):
        x=x+.5*s.feed_forward1(s.norm_feed_forward1(x));x=x+s.self_attn(s.norm_self_att(x),pe,mask);x=x+s.conv(s.norm_conv(x),pad)
        return s.norm_out(x+.5*s.feed_forward2(s.norm_feed_forward2(x)))
class Enc(nn.Module):
    def __init__(s,n=17):super().__init__();s.pre_encode=Sub();s.layers=nn.ModuleList(Layer() for _ in range(n))
class FC(nn.Module):
    def __init__(s,n=17,v=44):super().__init__();s.encoder=Enc(n);s.head=nn.Linear(D,v)
    def forward(s,m,lens=None):             # mel [B,80,T] -> log-probs [B,T/4,43] in our symbol order
        x=s.encoder.pre_encode(m)*math.sqrt(D);T=x.shape[1];pos=torch.arange(T-1,-T,-1.,device=x.device)[:,None];dv=torch.exp(torch.arange(0,D,2,device=x.device)*-(math.log(1e4)/D))
        pe=torch.zeros(2*T-1,D,device=x.device);pe[:,0::2]=torch.sin(pos*dv);pe[:,1::2]=torch.cos(pos*dv)
        c=torch.arange(T,device=x.device)//CH;d=c[:,None]-c[None];mask=~((d>=0)&(d<=LC))
        pad=torch.zeros(x.shape[:2],dtype=torch.bool,device=x.device) if lens is None else torch.arange(T,device=x.device)[None]>=lens[:,None]
        mk=mask[None,None]|pad[:,None,None,:]
        for l in s.encoder.layers:x=l(x,pe[None].to(x.dtype),mk,pad)
        l=s.head(x).float().log_softmax(-1);return torch.cat([torch.logaddexp(l[...,:1],l[...,1:2]),l[...,2:]],-1)
def load(p="/home/user/w/fc/model.safetensors"):
    from safetensors.torch import load_file
    w=load_file(p);m=FC();w={("head."+k.split(".")[-1] if k.startswith("level_to_lm_head.phonemes.") else k):v for k,v in w.items() if not k.startswith("level_to_lm_head.") or ".phonemes." in k}
    print(m.load_state_dict(w,strict=False));return m
if __name__=="__main__":
    import sys,json,numpy as np;sys.path.insert(0,"/home/user/w/s");import fcm
    m=load().eval();a=fcm.M("/home/user/w/fc/f32.tflite")
    for o in json.load(open("/home/user/w/ct2/list.json"))[:3]:
        x=np.fromfile(f"/home/user/w/ct2/{o['n']}.clean.f32",np.float32);l=a.logp(x)
        y=np.concatenate([np.zeros(6400,np.float32),x,np.zeros(9000,np.float32)])
        with torch.no_grad():z=m(fcm.mel(y)[None])[0].numpy()
        for off in(8,9,10,11,12):print(off,round(float(np.abs(np.exp(z[off:off+len(l)-6])-np.exp(l[:len(l)-6])).mean()),5),end=" | ")
        print()
