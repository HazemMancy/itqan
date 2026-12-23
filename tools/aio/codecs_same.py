# the codecs in the process against the ffmpeg program: the same clip, codec and rate
import sys,glob,torch,numpy as np;sys.dont_write_bytecode=True;sys.path.insert(0,"training");import distill as D
xs=[i["audio"].float().numpy().astype(np.float64)/32767 for i in torch.load("shard-00000.pt",weights_only=True)[:80]]
here=D._codec_here;d={};n=0
for k,x in enumerate(xs):
    D._codec_here=here;ok=[];w=lambda *a:(ok.append((a[0],here(*a))),ok[-1][1])[1];D._codec_here=w
    a=D._codec(x,np.random.default_rng(k));D._codec_here=lambda *z:None;b=D._codec(x,np.random.default_rng(k))
    if not ok:print("fallback");continue
    S=lambda z:np.log(np.abs(np.fft.rfft(z[:len(z)//512*512].reshape(-1,512)*np.hanning(512)))+1e-3)
    d.setdefault(ok[0][0],[]).append((np.abs(S(a)-S(b)).mean(),np.abs(S(x)-S(b)).mean(),np.abs(a-b).max()/np.abs(b).max()))
for k,v in d.items():print(k,len(v),"new v ffmpeg %.3f | original v ffmpeg %.3f | peak diff %.3f"%tuple(np.mean(v,0)))
