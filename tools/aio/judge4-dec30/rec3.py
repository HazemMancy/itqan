# rec2 + isti'adha and basmala before the passage, said or not, never judged. ISTI=1
import sys,os;sys.path[:0]=["/home/user/w/s"];import rec,rec2,sess;from rec2 import *
J.REF[0,1]=dict(s=0,a=1,w=["أعوذ","بالله","من","الشيطان","الرجيم"],p="ءaعUذu|بiلAهi|مiنa|شaيطAنi|رaجIم",waqf=[],o=[0]*5,wm=[0]*5,iso=[],aux={},we="")
class RecI(rec2.RecP):
    def __init__(s,ayahs,start=0,end=None):
        super().__init__(ayahs,start,end)
        if start>40:return
        pre=[(0,1)]+([(1,1)] if ayahs[0][0] not in(1,9) and not s.bas[0] else []);W0=[(a,b,w) for a,b in pre for w in range(len(J.REF[a,b]["w"]))];n=len(W0)
        s.W=W0+s.W;s.turn=[-1-k for k,(a,b) in enumerate(pre) for _ in J.REF[a,b]["w"]]+s.turn;s.bas=[True]*n+s.bas;s.idx=[-1]*n+s.idx;s.P=[J.REF[a,b]["p"].split("|")[w] for a,b,w in s.W];s.end+=n
        s.open(0,0);b0=next(i for i,z in enumerate(s.W) if z[:2]!=(0,1));t0=next(i for i,z in enumerate(s.bas) if not z)
        for q in(b0,t0+start):s.f.st0[q-s.base]=0
rec.Rec=RecI;TAG=os.environ.get("TAG","i")
if __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:
        pickle.dump(sum(p.imap_unordered(evj,glob.glob(W+"hd/evall-?.npz")),[]),open(W+f"rep/rec-ev-{TAG}.pkl","wb"))
        F=[(S,q) for S in("wa","ikh","phone","clean") for q in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("lib",q) for q in glob.glob(W+"rep/qalun-?.pkl")]+[("tr",q) for q in glob.glob(W+f"lp2/tr-{EAR}-?.npz")]
        R=sum(p.imap_unordered(job,F,1),[])
    D=collections.defaultdict(list)
    for r in R:D[r[0]].append(r[1:])
    pickle.dump(dict(D),open(W+f"rep/rec-{TAG}.pkl","wb"))
