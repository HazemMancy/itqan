import sys;sys.path.insert(0,'/home/claude/w/scripts')
from own import *
CL=re.compile(r"^(?:وال|فال|بال|كال|لل|ال|و|ف)(?=..)")
def w1(w): return CL.sub("",w)
def phr(t):
    out=[]
    for q in re.findall(r"[(«\"]([^()«»\"]{2,})[)»\"]",t):
        a=[w1(x) for x in toks(q)]
        if a: out.append(a)
    return out
class HT:
    "hadith text index for phrase tests"
    def __init__(s,t):
        s.t=[w1(x) for x in toks(t)]; s.j=" "+" ".join(s.t)+" "; s.n=len(s.t)
    def has(s,p): return (" "+" ".join(p)+" ") in s.j
def ev(ps,h):
    "(matched phrase tokens, all phrase tokens, distinct long matches)"
    m=a=0;L=0
    for p in ps:
        a+=len(p)
        if h.has(p): m+=len(p); L+= len(p)>=3
    return m,a,L
if __name__=='__main__':
    k=sys.argv[1]; P,E=cut(k); book=CFG[k][0]
    H=hadiths(book); T=[HT(h[3]) for h in H]; bn=collections.defaultdict(list)
    for i,h in enumerate(H): bn[base(h[2] if book=='muslim' else h[1])].append(i)
    r=[];w=[]
    for e in E:
        if e['nums'][0] not in bn: continue
        ps=phr(" ".join(b[1] for b in e['body'])[:4000])
        if not ps: r.append(None); continue
        def best(ix):
            b=(0,1,0)
            for i in ix:
                x=ev(ps,T[i]); 
                if x[0]/max(1,x[1])>b[0]/max(1,b[1]): b=x
            return b
        i=bn[e['nums'][0]]; r.append(best(i)); w.append(best([j for j in range(i[0]-2,i[-1]+3) if 0<=j<len(H) and j not in i]))
    q=lambda L:[sum(1 for x in L if x and lo<=x[0]/max(1,x[1])<lo+.1) for lo in [y/10 for y in range(11)]]
    print(k,'none',sum(x is None for x in r),'\n true',q(r),'\n neigh',q(w))
