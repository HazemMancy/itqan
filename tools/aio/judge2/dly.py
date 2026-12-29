import sys,json,glob,difflib,numpy as np,multiprocessing as mp,collections
sys.dont_write_bytecode=True;sys.path[:0]=["/home/user/w/s"];sys.argv=["x","wa","fr4@6"];import j2t as Q;J=Q.J;M=Q.M
lg=lambda x:np.log((x+1e-4)/(1-x+1e-4));TH=dict(c=.9,v=.9,o=.4,e=.5,g=.5,d=.4);SHIFT=float(sys.argv[3]) if len(sys.argv)>3 else 0
A={str(o["n"]):o for o in json.load(open("wa/list.json"))}
def sc(l,s,a,lo,hi,w):
    r=[lg(x)-lg(TH[k]) for q,k,x in J.judge(l,s,a,lo,hi) if q==w and k in TH];return max(r) if r else -99
def job(p):
    z=np.load(p);out=[]
    for k in z.files:
        n=k.split("|")[1]
        if n not in M:continue
        s,a,lo,hi,bad,_,_=M[n];ws=[lo+i for i,b in enumerate(bad) if b]
        if not ws:continue
        l=z[k].astype(np.float32);P=J.REF[s,a]["p"].split("|");txt="";wd=[]
        for w in range(lo,hi):
            for c in P[w]:
                for q in {"a":"َ","i":"ِ","u":"ُ","A":"َا","I":"ِۦ","U":"ُۥ"}.get(c,c):txt+=q;wd.append(w)
        g=[];pv=-1
        for t,i in enumerate(l.argmax(1)):
            if i!=pv and i:g.append((J.V[i],t))
            pv=i
        end={}
        for x,y,m in difflib.SequenceMatcher(None,txt,"".join(c for c,_ in g),False).get_matching_blocks():
            for j in range(m):end[wd[x+j]]=max(end.get(wd[x+j],0),g[y+j][1])
        for w in ws:
            f=sc(l,s,a,lo,hi,w);e=[end.get(w)]
            if f<LIM or w not in end:continue
            at=None
            for T in range(6*(end[w]//6+1),len(l)+6,6):
                if T<6:continue
                v=sc(l[:T],s,a,lo,min(hi,w+1),w)>=LIM and True or (w+2<=hi and sc(l[:T],s,a,lo,w+2,w)>=LIM and any(end.get(w+1,1e9)<=T-1 for _ in[0]))
                if v:at=T;break
            out.append((at-1-end[w])*.04 if at else None)
    return out
LIM=0.
if __name__=="__main__":
    import pickle
    D=collections.defaultdict(lambda:-99.);B={}
    for m,n,u,l,w,b,k,x in pickle.load(open("rep/j2-wa.pkl","rb")):
        if m=="fr4@6" and k in TH:D[n,w]=max(D[n,w],lg(x)-lg(TH[k]));B[n,w]=b
    LIM=float(np.quantile([D[k] for k in D if B[k] is False],.995));print("limit",LIM)
    with mp.Pool(4) as p:r=sum(p.map(job,sorted(glob.glob("lp2/wa-fr4@6-*.npz"))),[])
    x=np.array([v for v in r if v is not None]);print(len(r),"caught, not by then",sum(v is None for v in r),"seconds after the word's last sound is written: median %.2f p90 %.2f within .5 s %.0f%%"%(np.median(x),np.percentile(x,90),100*np.mean(x<=.5)))
