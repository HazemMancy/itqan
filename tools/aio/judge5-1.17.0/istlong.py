# the isti'adha before a recitation: short, long, and other forms, from readers' own words (as claude/istiadha-check builds it), 3 openings
import sys;sys.path[:0]=["/home/user/w/s"];sys.argv0=sys.argv;import sess,xp,three,numpy as np,urllib.request,os;W="/home/user/w/"
def ay(r,s,a):
    p=W+f"three/{r}-{s}-{a}.mp3"
    if not os.path.exists(p):
        o=0
        for l in open(W+f"a/{r}/index.txt"):
            x,y,n,h=l.split()
            if int(x)==s:
                if int(y)==a:break
                o+=int(n)
        q=urllib.request.Request(f"{three.B}/audio-v1-ar.{r}/{s:03d}.mp3",headers={"Range":f"bytes={o}-{o+int(n)-1}"});open(p,"wb").write(urllib.request.urlopen(q,timeout=60).read())
    return three.pcm(open(p,"rb").read())
O=xp.Ort(W+"pkgx/aio-run4-stream-int8.onnx",4);sil=np.zeros(6400,np.float32)
def words(r,s,a,i,j):
    x=ay(r,s,a);lp=O.logp(np.concatenate([x,np.zeros(16000,np.float32)]));S=sess.Session([(s,a)],0);seg={}
    for t in range(0,len(lp),6):
        S.feed(lp[t:t+6])
        for z in S.seg:seg[S.idx[z[0]]]=(z[1],z[2])
    b=int((seg[i-1][1]+seg[i][0])/2*640) if i else 0;e=int((seg[j][1]+seg[j+1][0])/2*640) if j+1 in seg else len(x);return x[b:e]
if __name__=="__main__":
    out={}
    for r in("husary","alafasy","minshawi","hudhaify"):
        T=lambda s,a:sess.J.REF[s,a]["w"]
        A=words(r,2,67,len(T(2,67))-6,len(T(2,67))-5);B=words(r,41,36,len(T(41,36))-2,len(T(41,36))-1);C=words(r,16,98,5,7);bas=ay(r,1,1)
        P=dict(none=[],short=[A,sil,C,sil],long=[A,sil,B,sil,C,sil],joined=[A,B,C,sil],basl=[A,B,C,sil,bas,sil])
        for (s,a,k) in((2,255,2),(67,1,2),(112,1,3)):
            y=[ay(r,s,a+i)[:16*16000] for i in range(k if s!=2 else 1)]
            for n,p in P.items():out[f"{r}|{s}:{a}|{k}|{n}"]=np.concatenate(p+y)
    np.savez(W+"rep/istlong.npz",**{k:O.logp(np.concatenate([v,np.zeros(16000,np.float32)])) for k,v in out.items()});print(len(out))
