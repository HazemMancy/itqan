import sys;sys.path[:0]=["/home/user/w/s"];import sess,xp,numpy as np,subprocess,os,av,io,glob
W="/home/user/w/";os.makedirs(W+"three",exist_ok=True);B="https://github.com/HazemMancy/itqan/releases/download"
def pcm(b):
    c=av.open(io.BytesIO(b));r=av.AudioResampler("flt","mono",16000);o=[]
    for f in c.decode(audio=0):o+=[g.to_ndarray()[0] for g in r.resample(f)]
    return np.concatenate(o).astype(np.float32)
if __name__=="__main__":
  O=xp.Ort(W+"x4/q.onnx",4);P=[[(2,13)],[(87,1),(87,2)],[(86,11),(86,12)],[(86,12)],[(87,1)],[(1,1),(87,1)]]
  pass
for d in (sorted(glob.glob(W+"a/*/index.txt")) if __name__=="__main__" else []):
    r=d.split("/")[-2];off={};cur={}
    for l in open(d):s,a,n,h=l.split();s=int(s);o=cur.get(s,0);off[s,int(a)]=(o,int(n));cur[s]=o+int(n)
    for A in P:
        x=[]
        for s,a in A:
            p=W+f"three/{r}-{s}-{a}.mp3"
            if not os.path.exists(p):o,n=off[s,a];subprocess.run(["curl","-fsSL","--retry","4","-r",f"{o}-{o+n-1}","-o",p,f"{B}/audio-v1-{'ea' if r in('alijaber','nasserqatami') else 'ar'}.{r}/{s:03d}.mp3"],check=True)
            x+=[pcm(open(p,"rb").read())]
        lp=O.logp(np.concatenate(x+[np.zeros(8000,np.float32)]));S=sess.Session([x for x in A if x!=(1,1)])
        for t in range(0,len(lp),6):S.feed(lp[t:t+6])
        print(r,A,"alerts",[(S.W[q["w"]],q["kind"],round(q["score"],1),q["late"]) for q in S.out])
