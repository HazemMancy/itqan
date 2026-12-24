# correct recitation by a voice in no training list: whole surahs cut at pauses; the words said are found from the letters read
import sys,json,subprocess,numpy as np,os,difflib;sys.dont_write_bytecode=True
sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import eval as E,aio_real as R
from multiprocessing import Pool
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];Q=R.K.text()
def sk(words):return [e["c"] for e in []]
def cons(word):
    o=[];
    for k,opt,e,w,x in R.K.slots([word,"ب"]):
        if w==0 and k in "cxs" and x is None and len(opt)==1 or (w==0 and k in "cs"):
            c=next(iter(opt))
            if c in E.CONSONANTS:o.append(c)
    return o
def one(s):
    x=np.frombuffer(subprocess.run(["ffmpeg","-v","error","-i",W+f"sufi/{s:03d}.mp3","-ac","1","-ar","16000","-f","f32le","-"],capture_output=True).stdout,np.float32)
    m=E.Model("app-r2",W+"q/run2-full-int8.onnx",1)
    h=1600;L=np.array([np.sqrt(np.mean(x[i:i+h]**2)+1e-12) for i in range(0,len(x)-h,h)]);q=L<.06*np.percentile(L,85)
    cuts=[0];i=0
    while i<len(q):
        if q[i]:
            j=i
            while j<len(q) and q[j]:j+=1
            if j-i>=3:cuts.append((i+j)//2*h)
            i=j
        else:i+=1
    cuts.append(len(x))
    ws=[w for a in range(1,999) if (s,a) in Q for w in Q[s,a]];wa=[(a,i) for a in range(1,999) if (s,a) in Q for i in range(len(Q[s,a]))]
    C=[cons(w) for w in ws];flat=[c for c in C for c in c];own=[i for i,c in enumerate(C) for _ in c];pos=0;out=[]
    for a,b in zip(cuts,cuts[1:]):
        if not 1.5*16000<b-a<25*16000:continue
        lp=m.logp(x[a:b])[0];ids=lp.argmax(-1);g=[];p=0
        for i in ids:
            if i and i!=p and V[i] in E.CONSONANTS:g.append(V[i])
            p=i
        if len(g)<5:continue
        best=None
        for st in range(max(0,pos-40),min(len(flat)-3,pos+150)):
            if st and own[st]==own[st-1]:continue
            seg=flat[st:st+len(g)+12]
            sm=difflib.SequenceMatcher(None,g,seg,autojunk=False);mb=[z for z in sm.get_matching_blocks() if z.size]
            if not mb:continue
            t=sum(z.size for z in mb);r=t-(mb[0].b)*.5
            if best is None or r>best[0]:best=(r,st,mb[-1].b+mb[-1].size,t)
        if not best:continue
        r,st,n,t=best
        if t<.8*len(g):continue
        w0,w1=own[st],own[min(len(own)-1,st+n-1)]
        if t<.8*sum(len(C[w]) for w in range(w0,w1+1)):continue
        pos=st+n
        name=f"sufi{s}_{a}";out.append((dict(n=name,r="sufi",s=s,a=wa[w0][0],w0=wa[w0][1],words=ws[w0:w1+1],kind="cor",w=-1),x[a:b].copy()))
    return out
if __name__=="__main__":
    os.makedirs(W+"cts",exist_ok=True)
    ss=sorted(int(f[:3]) for f in os.listdir(W+"sufi"))
    sys.argv=["x"];src=open(W+"s/splice.py").read().split("def one(a):")[0].replace('"/home/user/w/pairs.json"','"/home/user/w/ct/pairs.json"');G={"__name__":"z"};exec(src,G)
    with Pool(4) as p:o=[z for y in p.imap_unordered(one,ss,1) for z in y]
    for i,(d,x) in enumerate(o):
        for v,y in(("clean",x),("phone",G["phone"](x,30000+i))):np.asarray(y,np.float32).tofile(W+f"cts/{d['n']}.{v}.f32")
    json.dump([d for d,_ in o],open(W+"cts/list.json","w"),ensure_ascii=False);print(len(o),sum(len(d["words"]) for d,_ in o))
