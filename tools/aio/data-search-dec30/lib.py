# Libyan Qalun set: read with run 4's ear. python lib.py K
import sys,os,subprocess,glob,numpy as np,hashlib,pickle
sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training","/home/claude/itqan/tools/student"]
import torch,aio4_model as M;torch.set_num_threads(1)
W="/home/user/w/";k=int(sys.argv[1]);D=W+"new/qalun/quran-recitation-dataset - all/"
m=M.load(W+"ctr/fr4.pt").eval();out={}
for f in sorted(os.listdir(D))[k::4]:
    b=open(D+f,"rb").read()
    r=subprocess.run(["ffmpeg","-v","error","-i","file:"+D+f,"-t","60","-ac","1","-ar","16000","-f","f32le","-"],capture_output=True)
    x=np.frombuffer(r.stdout,np.float32).copy()
    if len(x)<16000:out[f]=(len(x)/16000,hashlib.md5(b).hexdigest(),None,r.stderr[-80:]);continue
    out[f]=(len(x)/16000,hashlib.md5(x.tobytes()).hexdigest(),M.read(m,x,6).astype(np.float16),float(np.sqrt((x**2).mean())))
pickle.dump(out,open(W+f"rep/qalun-{k}.pkl","wb"));print(k,len(out))
