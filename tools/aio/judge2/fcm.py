# muaalem-fastconformer-base-v1 (streaming): log-probs [frames of 40 ms, 44], fed in 0.52 s chunks with its caches
import numpy as np,torch,librosa
from ai_edge_litert.interpreter import Interpreter
FB=torch.tensor(librosa.filters.mel(sr=16000,n_fft=512,n_mels=80,fmin=0,fmax=8000,norm="slaney"),dtype=torch.float32);WIN=torch.hann_window(400,periodic=False)
def mel(x):
    x=torch.tensor(np.asarray(x,np.float32));x=torch.cat([x[:1],x[1:]-.97*x[:-1]])
    X=torch.stft(x,512,160,400,WIN,center=True,pad_mode="constant",return_complex=True)
    p=(X.real**2+X.imag**2);return torch.log(FB@p+2**-24)
class M:
    def __init__(s,path="/home/user/w/fc/int8.tflite",threads=1):
        s.r=Interpreter(path,num_threads=threads);s.r.allocate_tensors();s.g=s.r.get_signature_runner();s.sec=0;s.aud=0
    def logp(s,x,lead=6400,tail=16000):
        import time
        x=np.concatenate([np.zeros(lead,np.float32),np.asarray(x,np.float32),np.zeros(tail,np.float32)]);m=mel(x).numpy()
        c=np.zeros((17,1,78,512),np.float32);t=np.zeros((17,1,512,8),np.float32);n=np.zeros(1,np.int32);out=[]
        m=np.concatenate([np.zeros((80,8),np.float32),m],1);p=0;t0=time.time()
        while p+5<m.shape[1]:
            w=m[:,p:p+57]
            if w.shape[1]<57:w=np.pad(w,((0,0),(0,57-w.shape[1])),constant_values=np.log(2**-24))
            o=s.g(args_0=w[None].astype(np.float32),args_1=c,args_2=t,args_3=n);out.append(o["output_4"][0]);c,t,n=o["output_12"],o["output_13"],o["output_14"];p+=52
        s.sec+=time.time()-t0;s.aud+=len(x)/16000
        l=np.concatenate(out);l=l-np.log(np.exp(l-l.max(1,keepdims=True)).sum(1,keepdims=True))-l.max(1,keepdims=True)
        l=np.concatenate([np.logaddexp(l[:,:1],l[:,1:2]),l[:,2:]],1);k=lead//640;return l[k:k+int(np.ceil((len(x)-lead)/640))-2]
if __name__=="__main__":
    import json,sys
    V=json.load(open("/home/user/w/aio/vocab.json"))["vocab"];m=M()
    p=Interpreter("/home/user/w/fc/proc.tflite");p.allocate_tensors();print([(d["name"],d["shape"]) for d in p.get_input_details()+p.get_output_details()])
    sys.path.insert(0,"/home/claude/itqan/training");import aio_real as R;Q=R.K.text()
    for o in json.load(open("ct2/list.json"))[:4]:
        x=np.fromfile(f"ct2/{o['n']}.clean.f32",np.float32);l=m.logp(x);a=l.argmax(1);g=[i for i,j in zip(a,np.r_[-1,a[:-1]]) if i!=j and i];print(g);print("".join(V[i] if i<43 else"?" for i in g));print(" ".join(Q[o["s"],o["a"]]))
    print(m.sec/m.aud)
