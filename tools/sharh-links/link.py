import sys;sys.path.insert(0,'/home/claude/w/scripts')
from own import *
FN=re.compile(r"\(¬\d+\)|¬\d+")
CFG['irshad']=('bukhari',[r"^((?:\d+ ?(?:م|مكرر)? ?- ?)+)"],2)
def entries(key):
    book,rx,close=CFG[key]; P=load(key); rx=[re.compile(r) for r in rx]; c=[]
    if key=='tuhfa': # numbers also stand inside paragraphs and headings
        Q=[]
        for o in P:
            parts=re.split(r"(?=(?:قوله )?\(?\[\d+\](?! ?\)$))",o[1]) if re.search(r"\[\d+\]",o[1]) else [o[1]]
            for t in parts:
                if t.strip(): Q.append([o[0],t.strip(),o[2],o[3]])
        P=Q
    for i,o in enumerate(P):
        if key in('raslan','badhl','zurqani','tibi'): o[1]=re.sub(r"\s+"," ",FN.sub("",o[1])).replace(" # "," ")
        if key=='irshad':
            r=r"^(\d+(?:\s*(?:[-،,]|و)\s*\d+)*)\s*م?\s*(?:-|$)" if o[0]>=3 else r"^(\d+(?:\s*(?:[-،,]|و)\s*\d+)+|\d+(?= ?- ?(?:و?حدثن|و?أخبرن)))\s*-" if o[0]==0 else None
            m=r and re.match(r,o[1])
            if m: c.append((i,[int(x) for x in re.findall(r"\d+",m.group(1))],m.end()))
            continue
        for r in rx:
            m=r.match(o[1])
            if m:
                ns=[int(x) for x in re.findall(r"\d+",m.group(1))]
                if key=='zurqani': ns=[ns[-1]]
                c.append((i,ns,m.end())); break
        else:
            if key=='zurqani' and o[0]==0 and re.match(r"^\(?\(?(?:حدثني (?:يحيى )?عن )?مالك",o[1]): c.append((i,[],0))
    keep=c if key in('irshad','zurqani') else rising_keep(c)
    E=[]
    for a,(i,ns,e) in enumerate(keep):
        nx=keep[a+1][0] if a+1<len(keep) else len(P)
        body=[]
        for x in range(i,nx):
            o=P[x]
            if x>i and key=='irshad' and 0<o[0]<=2: break
            t=o[1][e:].strip() if x==i else o[1]
            if t: body.append((o[0] if x>i else 0,t,o[2],o[3]))
        # chapter headings at the tail (and what follows them) introduce the next hadith
        if not body: continue
        E.append(dict(nums=ns,body=body,first=body[0][2],last=body[-1][3]))
    if key=='zurqani': # "N - N -" heading alone, then the paragraph that opens with the chain
        E=[e for e in E if e['body']]
    for e in E:
        txt=" ".join(b[1] for b in e['body'])
        if key=='irshad':
            m=[];rest=False
            for b in e['body']:
                if re.match(r"^\(|^وب(?:ه|السند)|^\[?الحديث",b[1]) or b[0]: rest=True;break
                m.append(b[1])
            e['q']=toks(" ".join(m)); e['com']=rest or len(e['body'])>len(m)
        else: e['q']=toks(quoted(txt[:12000]))
    return E
def sims(E,H,book,W=8):
    T=[toks(h[3]) for h in H]; num=[base(h[2] if book=='muslim' else h[1]) for h in H]
    df=collections.Counter(w for t in T for w in set(t)); N=len(H)
    inv=collections.defaultdict(list)
    for j,t in enumerate(T):
        for w in set(t):
            if df[w]<=30: inv[w].append(j)
    byn=collections.defaultdict(list)
    for j,n in enumerate(num): byn[n].append(j)
    out=[]
    for i,e in enumerate(E):
        q=e['q']; sq=set(q); c=collections.Counter()
        for w in sq:
            for j in inv.get(w,()): c[j]+=math.log(N/df[w])
        cand={j for j,_ in c.most_common(5)}
        for n in e['nums']:
            for d in range(-W,W+1): 
                js=byn.get(n+d,())
                if d==0: cand.update(js)
                else: cand.update(j for j in js if c[j]>4)
        for j in cand:
            t=T[j]
            if not t or not q: continue
            m=lcs(t,q[:len(t)*4+60]) if len(q)>len(t)*4+60 else lcs(t,q)
            out.append((i,j,m/len(t),m/len(q),num[j] in e['nums']))
    return out,T
def chain(p):
    "weighted longest rising chain over (entry,row,weight)"
    p=sorted(p,key=lambda x:(x[0],-x[1])); rows=sorted({x[1] for x in p}); ix={r:k+1 for k,r in enumerate(rows)}
    tree=[(0,-1)]*(len(rows)+2); nodes=[]
    import itertools
    for i,g in itertools.groupby(p,key=lambda x:x[0]):
        made=[]
        for _,j,w in g:
            k=ix[j]-1;b=(0,-1)
            while k>0:
                if tree[k][0]>b[0]: b=tree[k]
                k-=k&-k
            made.append((b[0]+w,b[1],i,j))
        for m in made:
            nodes.append(m);k=ix[m[3]]
            while k<len(tree):
                if m[0]>tree[k][0]: tree[k]=(m[0],len(nodes)-1)
                k+=k&-k
    e=max(range(len(nodes)),key=lambda x:nodes[x][0]); out={}
    while e!=-1: out[nodes[e][2]]=nodes[e][3]; e=nodes[e][1]
    return out

def resolve(E,H,S_,T,book,thr=.7,maxspan=4):
    """{row: (first entry, last entry, cover, how)}: an entry (or up to four in a row, where our text joins texts the
    edition numbers apart) whose quoted text repeats at least thr of the hadith's words in order"""
    L=chain([(i,j,c+.3*s) for i,j,c,p,s in S_ if c>.25 or s]); d={(i,j):(c,p,s) for i,j,c,p,s in S_}
    out={}; rev=sorted((j,i) for i,j in L.items() if d[(i,j)][0]>=.5); rj=[x[0] for x in rev]
    for i,j in L.items():
        c,p,s=d[(i,j)]
        if c>=.85: out[j]=(i,i,c)
    def cov(a,b,t):
        q=[w for x in range(a,b+1) for w in E[x]['q'][:len(t)*4+60]]
        return lcs(t,q)/max(1,len(t))
    for j in range(len(H)):
        if j in out: continue
        k=bisect.bisect_left(rj,j); lo=rev[k-1][1] if k>0 else 0; k2=bisect.bisect_right(rj,j); hi=rev[k2][1] if k2<len(rev) else len(E)-1
        lo=max(lo-1,hi-25,0); hi=min(hi+1,lo+27,len(E)-1); best=(0,0,0)
        for n in range(1,maxspan+1):
            for a in range(lo,hi-n+2):
                c=cov(a,a+n-1,T[j])
                if c>best[2]+(.08 if n>1 else 0): best=(a,a+n-1,c)
        if best[2]>=thr: out[j]=best
    return out
if __name__=='__main__':
    k=sys.argv[1]; book=CFG[k][0]; H=hadiths(book); E=entries(k)
    S_,T=sims(E,H,book)
    R=resolve(E,H,S_,T,book)
    pickle.dump((E,S_,R),open('/home/claude/w/%s.pkl'%k,'wb'))
    have=v4have(book); miss=[j for j,h in enumerate(H) if h[0] not in have]
    print(k,'entries',len(E),'linked',len(R),'/',len(H),'spans',sum(r[0]!=r[1] for r in R.values()),'gaps',len(miss),'closed',sum(j in R for j in miss),'left',[H[j][1] for j in miss if j not in R][:120])
