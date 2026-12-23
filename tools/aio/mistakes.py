import os,sys;S=os.path.dirname(os.path.abspath(__file__));ROOT=os.path.join(S,"..","..")  # data folder: /home/user/w
import sys,json,numpy as np,subprocess,os,pickle
sys.path.insert(0,S);import known_text as lat;E=lat.E
from multiprocessing import Pool
V=json.load(open("/home/user/w/m/v3/student-vocab.json"))["vocab"];ch=[c if len(c)==1 else None for c in V];vi=[V.index(q) for q in "َُِ"];E.VOCAB=V
K=lat.text();T={}
for l in open(ROOT+"/app/src/main/assets/quran/quran-uthmani.txt",encoding="utf-8"):
    p=l.rstrip("\n").split("|")
    if len(p)==3:T[int(p[0]),int(p[1])]=p[2].split(" ")
P=json.load(open("/home/user/w/pairs.json"))
def aud(r,k):
    return np.frombuffer(subprocess.run(["ffmpeg","-loglevel","error","-i",f"/home/user/w/a/{r}/{k[0]}_{k[1]}.mp3","-ac","1","-ar","16000","-f","f32le","-"],capture_output=True,check=True).stdout,np.float32)
M={}
def model(n):
    if n not in M: M[n]=E.Model("hisn" if n=="hisn" else "app-"+n,"/home/user/w/m/hisn.onnx" if n=="hisn" else f"/home/user/w/m/{n}/student-int8.onnx",1)
    return M[n]
def bounds(x,W,i):
    """sample range of word i, from HisnLabs' timing (it keeps real time), cut at the quietest point between the words"""
    lp,_=model("hisn").logp(x);sy=E.ctc(lp,ch,0,vi);hd=E.heard(sy);ref=E.expected(W);pr=E.align(ref,hd)
    t={r:hd[h] for r,h in pr};fr=[s["t"] for s in sy]
    def cut(rn):   # rn: index in ref of the first letter of the word after the cut
        if rn not in t: return None
        h=[q for q,s in enumerate(sy) if s["s"]==ref[rn]["c"] and s["t"]<=t[rn]["t"]]
        if not h or h[-1]==0: return None
        a,b=fr[h[-1]-1],fr[h[-1]]
        if b-a<2: return None
        lo,hi=(a+1)*320-6400,(b)*320-6400
        n=(hi-lo)//80
        if n<1: return None
        e=[np.sum(x[max(0,lo+q*80-80):lo+q*80+80]**2) for q in range(n+1)]
        return lo+int(np.argmin(e))*80
    first=[next((r for r in range(len(ref)) if ref[r]["w"]==w),None) for w in (i,i+1)]
    if None in first: return None
    a,b=cut(first[0]),cut(first[1])
    return (a,b) if a and b and b-a>1600 else None
def join(h,hb,d,db):
    seg=d[db[0]:db[1]].copy();old=h[hb[0]:hb[1]]
    seg*=np.sqrt(np.mean(old**2)/max(1e-9,np.mean(seg**2)));f=80;w=np.linspace(0,1,f)
    seg[:f]*=w;seg[-f:]*=w[::-1];a=h[:hb[0]].copy();a[-f:]*=w[::-1];b=h[hb[1]:].copy();b[:f]*=w
    return np.concatenate([a,seg,b])
def phone(x,i):
    import types
    src=open(S+"/phone_clips.py").read().split("def codec")[1].split("def go")[0];ns={"np":np,"subprocess":subprocess}
    exec("def noise"+open(S+"/phone_clips.py").read().split("def noise")[1].split("def codec")[0]+"def codec"+src,ns)
    return ns["codec"](ns["noise"](ns["room"](x*.5,i),18,i))
def one(a):
    n,c=a;r=c["r"];ho,i=tuple(c["host"][0]),c["host"][1];h=aud(r,ho);hb=bounds(h,T[ho],i)
    if not hb:return None
    out=dict(c=c,res={});au={"orig":h}
    for nm in("donor","ctrl"):
        if not c[nm]:continue
        k,j=tuple(c[nm][0]),c[nm][1];d=aud(r,k);db=bounds(d,T[k],j)
        if not db: continue
        # the piece alone must be read as that word (no ayah around it to guess from)
        y=join(h,hb,d,db);au["mistake" if nm=="donor" else "control"]=y
        z=np.concatenate([np.zeros(3200,np.float32),d[db[0]:db[1]],np.zeros(3200,np.float32)])
        lp,_=model("v3").logp(z);out["alone_"+nm]="".join(s["s"] for s in E.ctc(lp,ch,0,vi))
    if "mistake" not in au:return None
    for nm,x in list(au.items()):
        for cond in("clean","phone"):
            xx=x if cond=="clean" else phone(x,n)
            for m in("hisn","v3","v4"):
                lp,_=model(m).logp(xx);mk,rt=E.judge(T[ho],E.heard(E.ctc(lp.astype(float),ch,0,vi)))
                o,_=lat.score(lp.astype(float),K[ho],ch)
                out["res"][nm,cond,m]=("mark" if i in mk else "ok" if i in rt else "?",[(e,[float(v) for v in q],float(no)) for w,e,q,no in o if w==i and e>=0],len(mk-{i}))
    return out
if __name__=="__main__":
    k=int(sys.argv[1]);R=[]
    for q in list(enumerate(P))[k::8]:
        R.append(one(q));pickle.dump([r for r in R if r],open(f"/home/user/w/rep/sp{k}.pkl","wb"))
    print("done",k,len(R))
