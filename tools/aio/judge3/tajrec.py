# tajweed as it would be told live: at the second look at each word, every rule's place in it, by judge 3's nets and by judge 2's plain doubt
import os;os.environ["OPENBLAS_NUM_THREADS"]="1"
import sys;sys.path[:0]=["/home/user/w/s"];import rec;from rec import *
Z=json.load(open("/home/claude/itqan/tools/aio/judge3/judge3-nets.json"));S0=sess.Score({**Z,"judge2_share":0.});TJ="AQHIW"
class T(sess.Session):
    def judge(s,run,w,hi,f1):
        if s.bas[w]:return None
        a,b,i=s.W[w];r=[q for q in run if s.turn[q[0]]==s.turn[w] and w-3<=q[0]<=w];lo=r[0][0];f=max(0,r[0][1]-6);L=np.array(s.L[f:f1]);s.R=getattr(s,"R",[]);s.C=getattr(s,"C",[]);me=next(q for q in run if q[0]==w)
        n=sum(x==w and abs(y-me[1])<25 for x,y in s.C);s.C.append((w,me[1]));nx=next((q for q in run if q[0]==w+1),None);gap=nx[1]-me[2] if nx else None
        if n and len(L)>=4:
            F=[z for z in K.feats(L,sess.slots(a,b,i-(w-lo),i+(hi-w))) if z[1]==i];G=[z for z in F if z[2] in TJ];wd=[z for z in F if z[2] in "cvogdmle"]
            if G:
                e=J.REF[a,b]["p"].split("|")[i][-1];hl=max([z[0] for z in F if z[2]=="H"],default=-1)
                v=S0(G);s.R.append((s.idx[w],s.fit(me[1])>=s.FIT,gap,float(max(SC(wd))) if wd else -9.,[(z[2],float(x),float(z[4][0]),(z[2] in "IW" or z[2]=="A" and not any(y[0]>z[0] and y[2] in "cgve" for y in F) or z[2]=="H" and e=="ں" and z[0]==hl),z[3],f1-1-me[2]) for z,x in zip(G,v)]))
        return None
rec.Rec=T
def ev(p):
    O=pickle.load(open(W+"rep/rec-ev.pkl","rb"));z=np.load(p);out=[]
    for c,r,Wd,bad,tr,_,sec in O:
        if c in z.files:L=list(dict.fromkeys(q[:2] for q in Wd));out.append(("ev",c,r,Wd,bad,rec.go(z[c].astype(np.float32),L,0,None)))
    return out
def one(a):return ev(a[1]) if a[0]=="ev" else rec.job(a)
if __name__=="__main__":
    F=[(S,p) for S in("wa","ikh","phone","clean") for p in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("ev",p) for p in glob.glob(W+"hd/evall-?.npz")]+[("tr",p) for p in glob.glob(W+f"lp2/tr-{EAR}-?.npz")]
    G=collections.defaultdict(list)
    with mp.Pool(4,maxtasksperchild=1) as p:
        for R in p.imap_unordered(one,F,1):
            for r in R:G[r[0]].append(r[1:])
            pickle.dump(dict(G),open(W+"rep/tajrec.pkl","wb"));print({k:len(v) for k,v in G.items()},flush=True)
