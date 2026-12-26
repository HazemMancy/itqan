"""Judge 2: the known text as it is said joined up (Tilawa's Quran reference, MIT: assimilation, long vowels, doubled letters),
with a place for each thing a sheikh corrects: letter, haraka, shadda dropped or added, long vowel dropped, short vowel drawn out."""
import json,numpy as np
W="/home/user/w/";REF={(x["s"],x["a"]):x for x in json.load(open(W+"tilawa/ref.json"))["ayahs"]}
V=json.load(open(W+"aio/vocab.json"))["vocab"];ID={c:i for i,c in enumerate(V)};CON="ءبتثجحخدذرزسشصضطظعغفقكلمنهوي";CI=[ID[c] for c in CON]
SH=dict(a="َ",i="ِ",u="ُ");LO=dict(a="ا",i="ۦ",u="ۥ");THREE=[ID[c] for c in "َُِ"];LONG=[ID[c] for c in "اۦۥ"]
BASE=[0]+[i for i in range(1,43) if i not in CI and i not in THREE and i not in LONG];EPS=2e-3
def slots(s,a,lo,hi):
    x=REF[s,a];P=x["p"].split("|");g=x["aux"]["gem"];S=[];k=sum(len(p)+1 for p in P[:lo])
    for w in range(lo,hi):
        p=P[w];k0=k;gem=g[k:k+len(p)];k+=len(p)+1;last=w==hi-1;n=len(p)
        if last and hi<len(P):pass
        if p[0]!="ء":S.append(("x",w,{ID["ء"]:.1},.9,0,[]));S.append(("x",w,{t:.04 for t in THREE},.88,0,[]))
        txt=x["w"][w];tan=any(t in txt[-4:] for t in "ًٌٍ");wq=x["waqf"][w][0];c0="ن" if tan else wq[-1] if wq[-1] in CON else ""
        tail=last                                             # the end of what is said: the ending may be dropped, taa becomes haa
        for i,c in enumerate(p):
            endv=i==n-1;gm=gem[i]=="1"
            if c in "aiu":
                if endv:S.append(("x" if tail else "e",w,{ID[SH[c]]:.6,**{t:.05 for t in THREE if t!=ID[SH[c]]}},.3,0,[]))
                else:
                    S.append(("v",w,{ID[SH[c]]:.86,**{t:.05 for t in THREE if t!=ID[SH[c]]}},.04,0,[]))
                    S.append(("l",w,{ID[LO[c]]:.04},.96,0,[ID[LO[c]]]))
            elif c in "AIU":
                v=c.lower();S.append(("v",w,{ID[SH[v]]:.86,**{t:.05 for t in THREE if t!=ID[SH[v]]}},.04,0,[]))
                S.append(("m",w,{ID[LO[v]]:.92},.08,0,[ID[LO[v]]]))
            elif c in CON or c=="ں":
                q=ID[c];rest=p[i+1:]
                if i==n-1 and c=="م" and c0=="ن" and not last:        # noon turned into meem before baa
                    S.append(("I",w,{q:.4,ID["۾"]:.4,ID["ن"]:.15},.05,0,[q,ID["۾"]]));continue
                if c=="ں":S.append(("H",w,{ID["ں"]:.6,ID["ن"]:.3},.1,0,[q]));continue
                near={"م":["۾"],"ن":["ں"],"ں":["ن"]}.get(c,[])
                if tail and c=="ت" and x["w"][w].rstrip("ًٌٍَُِۭۢۖۗۚۛۘ")[-1:]=="ة" and all(z in "aiuن" for z in rest):
                    S.append(("x",w,{q:.45,ID["ه"]:.45},.1,0,[]));continue
                o={q:.9 if not near else .5,**{ID[t]:.4 for t in near}}
                kind="x" if c=="ں" or tail and i==n-1 and c=="ن" and p[-2:-1] in "aiu" else "c"
                S.append((kind,w,o,.03,1,[q]+[ID[t] for t in near] if c in "منں" else []))
                nasal=c in "منں"
                if x["aux"]["qalqalah"][k0+i] in "12":S.append(("Q",w,{ID["ڇ"]:.8},.2,0,[]))
                if c=="م" and i==n-1 and not last and P[w+1][:1]=="ب":S[-1]=("W",w,{ID["۾"]:.6,q:.36},.04,0,[q,ID["۾"]])
                if gm:S.append(("x" if nasal else "g",w,{q:.9},.1,0,[q]))
                elif not nasal and i<n-1 and c not in "وي" and not(i==0 and w==lo):S.append(("d",w,{q:.03},.97,0,[]))
                if (i<n-1 and p[i+1] not in "aiuAIU" or i==n-1 and not last) and not gm and c not in "وي":S.append(("o",w,{t:.03 for t in THREE},.91,0,[]))
        if not last and c0 and p[-1]!=c0 and p[-1] not in "مں":        # a letter merged into the next word: said anyway?
            S.append(("A",w,{ID[c0]:.3,**({ID["ں"]:.1} if c0=="ن" else {})},.6,0,[]))
            if c0 in "بجدطق":pass
    return S
def post(lp,S):
    P=np.exp(lp.astype(np.float64));P/=P.sum(1,keepdims=True);P=(1-EPS)*P+EPS/P.shape[1];T,n=len(P),len(S);O=5
    em=np.zeros((T,n,O));pr=np.zeros((n,O));ep=np.array([z[3] for z in S]);anyc=P[:,CI].sum(1);G=np.repeat(P[:,BASE].sum(1)[:,None],n+1,1)
    for s,(k,w,o,e,wild,ex) in enumerate(S):
        for j,(c,q) in enumerate(o.items()):em[:,s,j]=P[:,c];pr[s,j]=q
        if wild:em[:,s,4]=np.maximum(anyc-em[:,s,:4].sum(1),1e-7)*.3;pr[s,4]=max(0,1-e-pr[s].sum())
        for c in ex:
            if c not in BASE:G[:,s+1]+=P[:,c]
    # a gap after a skipped slot must not lend its extra sounds: they need the slot itself, so G of a skipped slot is close to base only by its prior
    def ef(x):
        for s in range(n):x[s+1]+=x[s]*ep[s]
        return x
    def eb(x):
        for s in range(n-1,-1,-1):x[s]+=x[s+1]*ep[s]
        return x
    B=P[:,BASE].sum(1);A=np.zeros((T,n,O));H=np.zeros((T,n+1));E=np.zeros((T,n,O));Z=np.zeros(T);U=np.zeros((T,n+1)) # H: gap after the slot was said; U: gap entered by skipping
    r=np.eye(1,n+1,0)[0]
    for t in range(T):
        if t==0:rd=ef(r.copy());bs=r;st=np.zeros((n,O));hh=np.zeros(n+1);uu=r
        else:
            hh=H[t-1].copy();hh[1:]+=A[t-1].sum(1);uu=U[t-1];rd=ef(hh+uu);st=A[t-1]
        E[t]=rd[:n,None]*pr*em[t];A[t]=E[t]+st*em[t];H[t]=hh*G[t];U[t]=uu*B[t]
        if t==0:H[t]*=0
        z=A[t].sum()+H[t].sum()+U[t].sum();Z[t]=z;A[t]/=z;H[t]/=z;U[t]/=z;E[t]/=z
    fin=eb(np.eye(1,n+1,n)[0].copy());bA=np.repeat(fin[1:,None],O,1);bH=fin.copy();bU=fin.copy();out=np.zeros((n,O))
    for t in range(T-1,-1,-1):
        out+=E[t]*bA
        if t==0:break
        i=(pr*em[t]*bA).sum(1);x=np.zeros(n+1);x[:n]=i;x=eb(x);h=x+G[t]*bH;u=x+B[t]*bU
        bA,bH,bU=(em[t]*bA+h[1:][:,None])/Z[t],h/Z[t],u/Z[t]
    tot=(A[-1]*fin[1:,None]).sum()+((H[-1]+U[-1])*fin).sum();return out/max(tot,1e-300)
KIND=dict(c="letter",v="haraka",g="shadda dropped",d="shadda added",m="long dropped",l="drawn out",o="vowel added",e="ending",A="merge not done",I="iqlab not done",H="ikhfa not done",Q="qalqalah not heard",W="meem hidden not done")
def judge(lp,s,a,lo,hi):
    """[(word, kind, doubt)]"""
    S=slots(s,a,lo,hi);q=post(lp,S);out=[]
    for z,p in zip(S,q):
        k=z[0];no=max(0,1-p.sum())
        if k=="c":n=len(z[2]);x=max(p[4],no)
        elif k in "ve":x=max(p[1],p[2]) if k=="e" else max(p[1],p[2],no)
        elif k in "gm":x=no
        elif k in "dloA":x=p.sum()
        elif k=="I":x=p[2]
        elif k in "HW":x=p[1]
        elif k=="Q":x=no
        else:continue
        out.append((z[1],k,float(x)))
    return out
