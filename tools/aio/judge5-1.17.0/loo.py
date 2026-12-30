# a place's limit from three readers, tried on the fourth: how often its right words would be told, by the way the limit is made
import pickle,collections,numpy as np,mkplaces as M
PL=pickle.load(open("/home/user/w/rep/pltab.pkl","rb"))[0]
R=["husary","alafasy","minshawi","muhammadayyoub"];rs=sorted({r for p in PL.values() for r in p});print(rs)
def cut(p,m):
    v=sorted(p.values(),reverse=True);a=v[0];b=v[1] if len(v)>1 else a
    if m=="top1":return a
    if m=="top2":return b
    if m[0]=="cap":return ("cap",a,m[1])
    if m[0]=="gap":return a if len(v)<2 else min(a,max(b+m[1],m[2]-3))
def L(v,l,k,cap=99):
    o=M.lim(v-(1-l),k);o=M.LO+.25*max(0,np.ceil((o-M.LO)/.25-1e-9));return min(o,cap)
V=["top1","top2",("cap",2.5),("cap",3.),("cap",4.),("gap",1.5,2.),("gap",2.,2.5),("gap",1.,1.5)]
F=collections.defaultdict(collections.Counter);big=collections.Counter()
P={q:p for q,p in PL.items() if q[4] in "cvogdmle"}
words=len({q[:3] for q in P})*len(rs)
D=collections.defaultdict(dict)
for q,p in P.items():D[q[:3]+(q[4],)][q[3]]=p
for m in V:
    n=0
    for q,d in D.items():
        # full table: how many places have 3 or more off
        o=max(L(*( (cut(p,m)[1],l,q[3],cut(p,m)[2]) if isinstance(cut(p,m),tuple) else (cut(p,m),l,q[3]) )) for l,p in d.items());big[m]+=o>=3
        for r in rs:
            e={l:{x:y for x,y in p.items() if x!=r} for l,p in d.items()};e={l:p for l,p in e.items() if p}
            if not e:continue
            c={l:cut(p,m) for l,p in e.items()};o=max(L(c[l][1],l,q[3],c[l][2]) if isinstance(c[l],tuple) else L(c[l],l,q[3]) for l in c)-(0)
            for l,p in d.items():
                if r in p and p[r]-(1-l)-o+(q[3] in "dl")*0>0:F[m,r][q[:3]]+=1
    print(m,"places with 3 or more off",big[m],"told a hundred words of the left-out reader",{r:round(100*len(F[m,r])/(words/len(rs)),2) for r in rs},"mean %.3f"%np.mean([100*len(F[m,r])/(words/len(rs)) for r in rs]),flush=True)
