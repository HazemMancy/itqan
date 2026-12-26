"""The base of itqan-aio 4: obadx/muaalem-fastconformer-base-v1 (Quran Muaalem License 1.0), a streaming FastConformer, in plain
torch. Reads the same as the published LiteRT file (differences of 1e-5). Our symbols are its own less the unused <s>."""
import os
import math,torch,torch.nn as nn,torch.nn.functional as F
D,H=512,8
BLOCK,PAST=13,78                          # its own blocks: 13 frames of 40 ms, 6 blocks back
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
    def forward(s,m,lens=None,block=BLOCK):  # mel [B,80,T] -> log-probs [B,T/4,43] in our symbol order; [block] frames of 40 ms at a time
        with torch.autocast(device_type=m.device.type,enabled=False):x=s.encoder.pre_encode(m.float())*math.sqrt(D);T=x.shape[1];pos=torch.arange(T-1,-T,-1.,device=x.device)[:,None];dv=torch.exp(torch.arange(0,D,2,device=x.device)*-(math.log(1e4)/D))
        pe=torch.zeros(2*T-1,D,device=x.device);pe[:,0::2]=torch.sin(pos*dv);pe[:,1::2]=torch.cos(pos*dv)
        c=torch.arange(T,device=x.device)//block;d=c[:,None]-c[None];mask=~((d>=0)&(d<=PAST//block))
        pad=torch.zeros(x.shape[:2],dtype=torch.bool,device=x.device) if lens is None else torch.arange(T,device=x.device)[None]>=lens[:,None]
        mk=mask[None,None]|pad[:,None,None,:]
        for l in s.encoder.layers:x=l(x,pe[None].to(x.dtype),mk,pad)
        l=s.head(x).float().log_softmax(-1);return torch.cat([torch.logaddexp(l[...,:1],l[...,1:2]),l[...,2:]],-1)


# --------------------------------------------------------------------------------------------------------------- sound
import numpy as np                                                                                  # noqa: E402
LEAD, TAIL = 6400, 16000                    # quiet before and after a clip, so that its last sounds are read too
_FB = _WIN = None


def mel(x):
    """[80, T]: the base's own features, with LEAD and TAIL samples of quiet around the sound."""
    global _FB, _WIN
    if _FB is None:
        import librosa
        _FB = torch.tensor(librosa.filters.mel(sr=16000, n_fft=512, n_mels=80, fmin=0, fmax=8000, norm="slaney"), dtype=torch.float32)
        _WIN = torch.hann_window(400, periodic=False)
    x = torch.from_numpy(np.concatenate([np.zeros(LEAD, np.float32), np.asarray(x, np.float32), np.zeros(TAIL, np.float32)]))
    x = torch.cat([x[:1], x[1:] - .97 * x[:-1]])
    z = torch.stft(x, 512, 160, 400, _WIN, center=True, pad_mode="constant", return_complex=True)
    return torch.log(_FB @ (z.real ** 2 + z.imag ** 2) + 2 ** -24)


@torch.no_grad()
def read(model, x, block=BLOCK, device="cpu"):
    """log-probabilities [frames of 40 ms, 43] of one clip, as it reads live in blocks of [block] frames."""
    with torch.autocast(device_type="cuda", dtype=torch.float16, enabled=device != "cpu"):
        l = model(mel(x)[None].to(device), block=block)[0].float().cpu().numpy()
    k = LEAD // 640
    return l[k: k + int(np.ceil((len(x) + TAIL) / 640)) - 2]


def load(path):
    """The model with the published weights (model.safetensors) or with ours (a .pt)."""
    m = FC()
    if path.endswith(".pt"):
        w = torch.load(path, map_location="cpu", weights_only=True)
        m.load_state_dict({k: v.float() for k, v in w.get("model", w).items()})
        return m
    from safetensors.torch import load_file
    w, out = load_file(path), {}
    for k, v in w.items():
        if k.startswith("level_to_lm_head.phonemes."):
            out["head." + k.split(".")[-1]] = v
        elif not k.startswith("level_to_lm_head."):
            out[k] = v
    m.load_state_dict(out)
    return m
