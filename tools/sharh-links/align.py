import sys;sys.path.insert(0,'/home/claude/w/scripts')
from link import *
from ev import w1,HT
def phrases(t):
    out=[]
    for q in re.findall(r"\(([^()]{2,})\)",t):
        a=[w1(x) for x in toks(q)]
        if a: out.append(tuple(a))
    return out
def paras(key):
    P=load(key);Q=[]
    for o in P:
        t=FN.sub("",o[1])
        parts=re.split(r"(?=(?:قوله )?\(?\[\d+\](?! ?\)?$))",t) if re.search(r"\[\d+\]",t) else [t]
        for x in parts:
            if x.strip():
                m=re.search(r"\[(\d+)\]",x); Q.append([o[0],x.strip(),o[2],o[3],int(m.group(1)) if m else None])
    return Q
def run(key,book):
    P=paras(key); H=hadiths(book)
    if book=='muslim': # one row per number of the edition: its narrations together
        g=collections.OrderedDict()
        for h in H:
            b=base(h[2])
            if b: g.setdefault(b,[]).append(h)
        H=[(v[0][0],str(b),str(b)," ".join(x[3] for x in v),[x[0] for x in v]) for b,v in sorted(g.items())]
    T=[HT(h[3]) for h in H]; num=[base(h[1]) for h in H]
    first={}
    for j,n in enumerate(num): first.setdefault(n,j)
    ph=[phrases(o[1]) for o in P]
    def em(p,j):
        s=0
        for q in ph[p]:
            if T[j].has(q): s+=min(len(q),12) if len(q)>1 else .4
            else: s-=.35*min(len(q),6)
        return max(-6,min(s,30))
    anc=[(i,(first[o[4]],)) for i,o in enumerate(P) if o[4] in first]
    # keep anchors that agree with the words of the paragraphs after them
    anc=[a for a in anc if max(em(x,a[1][0]) for x in range(a[0],min(a[0]+3,len(P))))>=1.5]
    anc=rising_keep(anc); print('anchors',len(anc))
    start=re.compile(r"^(?:قوله ?:? ?)?\(?(?:ح?دثنا|أ?خبرنا|حدثني|أخبرني|نا |ثنا |أنا |و?ح?دثنا|عن |وأخبرنا|أنبأنا)")
    can=[bool(o[0]) or o[4] is not None or bool(start.match(o[1])) or norm(o[1]).startswith('باب ') for o in P]
    lab=[None]*len(P)
    A=[(a,j[0]) for a,j in anc]; A.append((len(P),len(H)))
    for (pa,ja),(pb,jb) in zip(A,A[1:]):
        js=list(range(ja,min(jb,len(H)))); n=len(js); best=[-1e9]*n; best[0]=em(pa,ja); back=[]
        for p in range(pa+1,pb):
            pre=[];m=-1e9;mi=0;new=[0]*n;bk=[0]*n
            for x in range(n):
                stay=best[x]
                if can[p] and x>0:
                    if best[x-1]>m: m=best[x-1];mi=x-1
                    if m-1.0>stay: stay=m-1.0;b=mi
                    else: b=x
                else: b=x
                new[x]=stay+em(p,js[x]) ;bk[x]=b
            best=new;back.append(bk)
        x=max(range(n),key=lambda q:best[q])
        for p in range(pb-1,pa,-1): lab[p]=js[x]; x=back[p-pa-1][x]
        lab[pa]=js[0]
    blocks=collections.defaultdict(list)
    for p,l in enumerate(lab):
        if l is not None: blocks[l].append(p)
    R={}
    for j,ps in blocks.items():
        allp=[q for p in ps for q in ph[p]][:60]
        def st(k):
            m=a=L=0
            for q in allp:
                a+=len(q); 
                if T[k].has(q): m+=len(q); L+=len(q)>=2
            return m,a,L
        m,a,L=st(j); oth=max((st(k)[0] for k in range(max(0,j-6),min(len(H),j+7)) if k!=j),default=0)
        nmark=any(P[p][4]==num[j] for p in ps)
        R[j]=(ps[0],ps[-1],m,a,L,oth,nmark)
    return P,H,T,R,ph
def ok(r):
    a,b,m,t,L,oth,n=r
    if n: return m>=3 and L>=1 and m/max(1,t)>=.25 and m>=oth
    return L>=2 and m>=6 and m/max(1,t)>=.4 and m>=oth+2
if __name__=='__main__':
    k,book=sys.argv[1:3]; P,H,T,R,ph=run(k,book); pickle.dump((P,R),open('/home/claude/w/al_%s.pkl'%k,'wb'))
    have=v4have(book); miss=[j for j,h in enumerate(H) if h[0] not in have]; K={j for j in R if ok(R[j])}
    if book=='muslim':
        J=[j for j,h in enumerate(H)]; K={j for j in R if ok(R[j])}
        full=hadiths('muslim'); hv=v4have('muslim'); cov={x for j in K for x in H[j][4]}|{x for h in H if set(h[4])&hv for x in h[4]}
        print('numbers ok',len(K),'of',len(H),'numbers without v4',sum(not set(h[4])&hv for h in H),'closed',sum(j in K and not set(h[4])&hv for j,h in enumerate(H)),'hadiths covered by number',len(cov),'/',len(full))
        print('left',[(h[1],R[j][2:] if j in R else None) for j,h in enumerate(H) if not set(h[4])&hv and j not in K][:120]); sys.exit()
    print(k,'blocks',len(R),'ok',len(K),'gaps',len(miss),'closed',sum(j in K for j in miss),'v4 kept',sum(j in K for j,h in enumerate(H) if h[0] in have),len(have))
    print('left',[(H[j][1],R[j][2:] if j in R else None) for j in miss if j not in K][:150])
