# each place's own limits from the readers -> aio4-places.txt: a line for an ayah "s a words", words by spaces, in each word its kinds with a level
import pickle,collections,json,numpy as np,sys;sys.path[:0]=["/home/user/w/s"];import judge2 as J
W="/home/user/w/";LEV="abcdefghijklmnopqrstuvwxyz"
def lim(u,k):
    """what is taken off a word kind's score, by the readers' best score u over its limit"""
    u=u+(k in "dl");return LO if u<A0 else LO+(u-A0)*(1.5-LO)/(-3-A0) if u<-3 else 1.5+.6*(u+3)
LOOK=None;LO=-.5;A0=-7.5
def top(p):
    """the readers' best score; one much over the other three was that reader's own, not the place's"""
    v=sorted(p.values());return v[-1] if len(v)<2 else min(v[-1],max(v[-2]+1.5,-1))
def table(PL):
    U=collections.defaultdict(dict)
    for (s,a,w,l,k),p in PL.items():
        if k in "cvogdmle":
            v=top(p)-(1-l)
            if LOOK is None:U[s,a,w][k]=max(U[s,a,w].get(k,-99),v)
            elif l==LOOK or (s,a,w,LOOK,k) not in PL:U[s,a,w][k]=top(p)-(1-l)
        elif k in "QA" and l:
            v=[x for x in p.values() if x>-50]
            if v:U[s,a,w][k]=max(v)
    T={}
    for q,D in U.items():
        t={}
        for k,u in D.items():
            if k in "cvogdmle":
                o=lim(u,k)
                n=int(np.ceil((o-LO)/.25-1e-9))
                if n>0:t[k]=min(25,n)-1                                    # n: half a point more each, from 0. Absent: read clearly by all, -.5
            else:
                m=max(min(0,u+(4 if k=="Q" else 3)),-4) if u<=0 else u+1;t[k]=min(20,int(np.ceil((m+4)/.5-1e-9)))             # over -4, in halves. Absent: 0 as before
        T[q]=t
    return T
def off(T,q,k):
    """for a word kind: what is taken off (d and l as they are); None where the place isn't in the table"""
    t=T.get(q)
    if k in "QA":return 0. if t is None or k not in t else -4+.5*t[k]
    if t is None:return 1.5-(k in "dl")
    return (LO+.25+.25*t[k] if k in t else LO)-(k in "dl")
if __name__=="__main__":
    PL=pickle.load(open(W+"rep/pltab.pkl","rb"))[0];T=table(PL);n=0
    with open(W+"pkgx/aio4-places.txt","w") as f:
        for (s,a),x in sorted((q,x) for q,x in J.REF.items() if q[0]):
            o=[]
            for w in range(len(x["w"])):
                t=T.get((s,a,w));o.append("-" if t is None else "".join(k+LEV[v] for k,v in sorted(t.items())) or ".");n+=t is None
            f.write(f"{s} {a} {' '.join(o)}\n")
    import gzip,os;b=open(W+"pkgx/aio4-places.txt","rb").read();print(len(b),len(gzip.compress(b,9)),"words not in it",n);print(b[:300].decode())
    c=collections.Counter(k+LEV[v] for t in T.values() for k,v in t.items());print(c.most_common(40));print(collections.Counter(len(t) for t in T.values()))
