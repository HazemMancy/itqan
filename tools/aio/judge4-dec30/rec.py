# every look of the live session with each place's score before the kinds' offsets. -> rep/rec.pkl: {set:[(clip,who,word,bad,look,fit ok,[(score,kind,sym)])]}
import sys;sys.path[:0]=["/home/user/w/s"];import sess,glob,numpy as np,multiprocessing as mp,collections,pickle,os,json
os.environ["FULL"]="1";W="/home/user/w/";K,J,SC=sess.K,sess.J,sess.SC;EAR=os.environ.get("EAR","fr4")
class Rec(sess.Session):
    def judge(s,run,w,hi,f1):
        if s.bas[w]:return None
        a,b,i=s.W[w];r=[q for q in run if s.turn[q[0]]==s.turn[w] and w-3<=q[0]<=w];lo=r[0][0];f=max(0,r[0][1]-6);L=np.array(s.L[f:f1]);s.R=getattr(s,"R",[]);s.C=getattr(s,"C",[]);at=next(q[1] for q in run if q[0]==w)
        n=sum(x==w and abs(y-at)<25 for x,y in s.C);s.C.append((w,at));m=[]
        if len(L)>=4:
            F=[z for z in K.feats(L,sess.slots(a,b,i-(w-lo),i+(hi-w))) if z[1]==i]
            if F:v=SC(F)+SC.off[[K.KS.index(z[2]) for z in F]];m=[(float(v[j]),z[2],z[3]) for j,z in enumerate(F) if z[2] in"cvogdmleQA"]
        s.R.append((s.idx[w],n,s.fit(at)>=s.FIT,m));return None
def go(L,ay,lo,hi):
    x=Rec(ay,lo,hi)
    for t in range(0,len(L),6):x.feed(L[t:t+6])
    return getattr(x,"R",[])
def job(a):
    S,p=a;out=[]
    if S in("wa","ikh","phone","clean"):
        sys.argv=["x",S,EAR+"@6"];import j2t as Q;z=np.load(p)
        for n0 in z.files:
            q,n=n0.split("|")
            if q!=EAR+"@6" or n not in Q.M or (S=="ikh" and int(Q.M[n][5][1:])%5):continue
            s,a,lo,hi,bad,who,lab=Q.M[n]
            if hi-lo<2:continue
            out.append((S,n,who,lo,bad,go(z[n0],[(s,a)],lo,hi)))
    elif S=="lib":
        O=pickle.load(open(p,"rb"));out=[("lib",f,f.split("-")[0],0,None,go(v[2].astype(np.float32),[(83,1),(83,2),(83,3)],0,None)) for f,v in O.items() if v[2] is not None]
    else:
        z=np.load(p);BAD=set(json.load(open(W+"rep/rsbad.json")))
        for n,s,a,lo,hi,src,who,snd in json.load(open(p[:-3]+"json")):
            if n in BAD:continue
            out.append((src+("-ph" if snd=="phone" else ""),n,who,lo,[False]*(hi-lo),go(z[n],[(s,a)],lo,hi)))
    return out
if __name__=="__main__":
    F=[(S,p) for S in("wa","ikh","phone","clean") for p in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("lib",p) for p in glob.glob(W+"rep/qalun-?.pkl")]+[("tr",p) for p in glob.glob(W+f"lp2/tr-{EAR}-?.npz")+glob.glob(W+f"lp2/trr-{EAR}-?.npz")]
    with mp.Pool(4,maxtasksperchild=1) as p:R=sum(p.imap_unordered(job,F,1),[])
    G=collections.defaultdict(list)
    for r in R:G[r[0]].append(r[1:])
    pickle.dump(dict(G),open(W+f"rep/rec-{EAR}.pkl","wb"));print({k:len(v) for k,v in G.items()})
