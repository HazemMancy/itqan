# the comparison. word tables for each model and judge, then paired differences with 95% intervals (clips or people resampled)
import sys,os,json,glob,pickle,numpy as np,multiprocessing as mp
sys.dont_write_bytecode=True;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import eval as E,aio_real as R
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];C=[""]+V[1:];Q=R.K.text();VI=[V.index(c) for c in "َُِ"];CH=[None]+V[1:]
T={}
for l in open("/home/claude/itqan/app/src/main/assets/quran/quran-uthmani.txt",encoding="utf-8"):
    p=l.rstrip("\n").split("|")
    if len(p)==3:T[int(p[0]),int(p[1])]=p[2].split(" ")
O={o["n"]:o for o in json.load(open(W+sys.argv[3]+"/list.json"))}
def ikmeta():
    m={}
    for k in range(4):
        for f,o in pickle.load(open(W+f"lpp/{k}.pkl","rb"))[0].items():
            if "#" not in f:m[f]=o
    return m
def words(p):
    out=[];Z=np.load(p);meta=ikmeta()
    for key in Z.files:
        m,f=key.split("|");lp=Z[key].astype(float)
        if f in meta:
            o=meta[f];k=(112,o["v"]);cond,cl,kind="people",f"p{o['who']}",o["kind"];bad=[R.bare(w) in o["said"] for w in Q[k]]
        elif f.startswith("data/"):continue
        else:
            n,cond=f.rsplit(".",1);o=O[n];k=(o["s"],o["a"]);cl=n;kind=o["kind"];bad=[i==o["w"] for i in range(len(Q[k]))]
        x=np.zeros((len(Q[k]),2));ok=np.ones(len(Q[k]))
        for a,b,q,no in R.K.score(lp,Q[k],C,sukoon=True)[0]:
            q=[float(z) for z in q]
            if b==-2:x[a,1]=max(x[a,1],q[1],q[2],q[3],no)
            elif b<0:x[a,0]=max(x[a,0],q[1],no);ok[a]=min(ok[a],q[0])
            else:x[a,0]=max([x[a,0],no]+[q[j] for j in range(3) if j!=b]);ok[a]=min(ok[a],q[b]+max(0,-no))
        mk,rt=E.judge(T[k],E.heard(E.ctc(lp,CH,0,VI))) if len(T[k])==len(Q[k]) else (set(),set())
        for i in range(len(Q[k])):out.append((m,cond,kind,cl,f,i,bool(bad[i]),x[i,0],x[i,1],float(ok[i]),i in mk,i in rt))
    return out
if __name__=="__main__":
    fs=sorted(glob.glob(W+"lc/"+sys.argv[1]))
    with mp.Pool(4) as p:r=sum(p.map(words,fs,1),[])
    pickle.dump(r,open(W+"rep/"+sys.argv[2],"wb"));print(len(r))
