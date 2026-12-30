# the live session that knows a stop in mid-ayah: PAUSE frames (40 ms) of nothing between two words
import sys,os;sys.path[:0]=["/home/user/w/s"];import rec;from rec import *
G=int(os.environ.get("PAUSE","18"));TAG=os.environ.get("TAG","p%d"%G)
VOW=[J.ID[J.SH[k]] for k in 'aiu']+[J.ID[J.LO[k]] for k in 'aiu']
class RecP(rec.Rec):
    def judge(s,run,w,hi,f1):
        if s.bas[w]:return None
        k=next(i for i,q in enumerate(run) if q[0]==w);b=k
        while b>0 and run[b][1]-run[b-1][2]<G and not s.bas[run[b-1][0]]:b-=1
        run=run[b:]                                    # what was said before a stop is not joined to this word
        n0=len(getattr(s,"R",[]));super().judge(run,w,hi,f1);k-=b
        nx=run[k+1] if k+1<len(run) else None
        if nx is not None and nx[1]-run[k][2]>=G:      # a stop after it: the stopped form is as good
            a=s.R.pop();s.C.pop();super().judge(run[:k+1],w,w+1,min(f1,nx[1]-1));c=s.R.pop();s.C.pop()
            sa,ay,i=s.W[w];X=J.REF[sa,ay];q=X["waqf"][i][0];P=X["p"].split("|")
            if q!=P[i]:                                # as the word is said when stopped on
                P[i]=q;J.REF[sa,ay]={**X,"p":"|".join(P)};super().judge(run[:k+1],w,w+1,min(f1,nx[1]-1));e=s.R.pop();s.C.pop();J.REF[sa,ay]=X
            else:e=c
            s.C.append((w,next(z[1] for z in run if z[0]==w)))
            mx=lambda r:max([v-3*(k in"gdml") for v,k,_ in r[3] if k in"cvogdmle"],default=-99)
            if q[-1:] in "AIU":O=[a]+([e] if q!=X["p"].split("|")[i] else [])        # stopped on a long vowel: its own form is judged in full
            else:                                      # the ending may be dropped; a vowel that was sounded after the last letter is still judged as joined
                L=np.exp(np.array(s.L[run[k][1]:nx[1]-1]));lc=np.where(L[:,J.CI].sum(1)>.4)[0];z=L[lc[-1]+1:][:,VOW] if len(lc) else L[:,VOW]
                O=[a] if len(z) and z.sum(1).max()>.1 else [a,c,e]
            s.R.append(min([z for z in O if z[3]] or [a],key=mx))
        return None
rec.Rec=RecP
def evj(p):
    O=pickle.load(open(W+"rep/rec-ev.pkl","rb"));z=np.load(p);out=[]
    for c,r,Wd,bad,tr,_,sec in O:
        if c in z.files:
            L=list(dict.fromkeys(q[:2] for q in Wd));out.append((c,r,Wd,bad,tr,rec.go(z[c].astype(np.float32),L,0,None),sec))
    return out
if __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:
        pickle.dump(sum(p.imap_unordered(evj,glob.glob(W+"hd/evall-?.npz")),[]),open(W+f"rep/rec-ev-{TAG}.pkl","wb"));print("ev",flush=True)
        F=[(S,q) for S in("wa","ikh","phone","clean") for q in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("lib",q) for q in glob.glob(W+"rep/qalun-?.pkl")]+[("tr",q) for q in glob.glob(W+f"lp2/tr-{EAR}-?.npz")]
        R=sum(p.imap_unordered(job,F,1),[])
    D=collections.defaultdict(list)
    for r in R:D[r[0]].append(r[1:])
    pickle.dump(dict(D),open(W+f"rep/rec-{TAG}.pkl","wb"));print({k:len(v) for k,v in D.items()})
