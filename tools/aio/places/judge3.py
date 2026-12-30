"""Judge 3: judge 2's places (plus a letter merged inside a word), each then weighed by a small learned decision that knows the
place's surroundings. feats() gives one row per place; mist() changes the EXPECTED text, so that right recitation becomes a natural mistake."""
import numpy as np,judge2 as J
V,ID,CON=J.V,J.ID,J.CON;KS="cvogdmleAQHIW";W3=J.THREE;NSYM=len(V)
NEAR={k:v for k,v in dict(ص="سزث",س="صثزش",ث="سفذت",ز="سذظ",ذ="زدظث",ظ="ضذزد",ض="ظدط",د="تضطذ",ت="طدث",ط="تدض",ق="كغء",ك="قخت",ع="ءحه",ء="عه",ح="هخع",ه="حءع",خ="حغك",غ="خعق",ف="بث",ب="مف",م="نب",ن="مل",ل="نر",ر="لغ",ش="سج",ج="شزد",و="ي",ي="و").items()}
MARK="ًٌٍَُِّْٰۭۡۢۖۗۚۛۘٓـ"
def inword(txt,p):
    """places in p before which a written letter was merged away inside the word: عَبَدتُّمْ"""
    out=[];L=[(i,c) for i,c in enumerate(txt) if c in CON]
    for (i,c),(j,d) in zip(L,L[1:]):
        if j==i+1 and c not in "لويءن" and j+1<len(txt) and "ّ" in txt[j+1:j+3]:out.append((c,d))
    return out
def slots(s,a,lo,hi):
    S=J.slots(s,a,lo,hi);x=J.REF[s,a];P=x["p"].split("|")
    for w in range(lo,hi):
        for c,d in inword(x["w"][w],P[w]):
            i=next((i for i,z in enumerate(S) if z[1]==w and z[0] in"cx" and ID[d] in z[2] and i and S[i-1][0] in"lm"),None)
            if i:S.insert(i,("A",w,{ID[c]:.3,ID["ڇ"]:.1},.6,0,[]))
    i=0
    while i<len(S):                                # a word's last short vowel drawn out into a long one: أرسلهو
        z=S[i];nxt=x["p"].split("|")[z[1]+1][:1] if z[1]+1<hi else ""
        if z[0]=="e":
            v=max(z[2],key=z[2].get);l={ID[J.SH[k]]:ID[J.LO[k]] for k in "aiu"}[v];S.insert(i+1,("l",z[1],{l:.04},.96,0,[l]));i+=1
        i+=1
    return S
def post(lp,S):
    """judge 2's post, and when each place is said"""
    P=np.exp(lp.astype(np.float64));P/=P.sum(1,keepdims=True);Q=(1-J.EPS)*P+J.EPS/P.shape[1];T,n=len(P),len(S);O=5
    em=np.zeros((T,n,O));pr=np.zeros((n,O));ep=np.array([z[3] for z in S]);anyc=Q[:,J.CI].sum(1);B=Q[:,J.BASE].sum(1);G=np.repeat(B[:,None],n+1,1)
    for s,(k,w,o,e,wild,ex) in enumerate(S):
        for j,(c,q) in enumerate(o.items()):em[:,s,j]=Q[:,c];pr[s,j]=q
        if wild:em[:,s,4]=np.maximum(anyc-em[:,s,:4].sum(1),1e-7)*.3;pr[s,4]=max(0,1-e-pr[s].sum())
        for c in ex:
            if c not in J.BASE:G[:,s+1]+=Q[:,c]
    # skipping from place i to place j: a product of eps, as one matrix
    lg=np.concatenate([[0],np.cumsum(np.log(np.maximum(ep,1e-12)))]);SK=np.tril(np.exp(lg[:,None]-lg[None]))      # SK[j,i], j>=i
    A=np.zeros((T,n,O));H=np.zeros((T,n+1));U=np.zeros((T,n+1));E=np.zeros((T,n,O));Z=np.zeros(T)
    for t in range(T):
        if t==0:hh=np.zeros(n+1);uu=np.eye(1,n+1,0)[0];st=np.zeros((n,O))
        else:hh=H[t-1].copy();hh[1:]+=A[t-1].sum(1);uu=U[t-1];st=A[t-1]
        rd=SK@(hh+uu);E[t]=rd[:n,None]*pr*em[t];A[t]=E[t]+st*em[t];H[t]=hh*G[t] if t else 0;U[t]=uu*B[t]
        z=A[t].sum()+H[t].sum()+U[t].sum();Z[t]=z;A[t]/=z;H[t]/=z;U[t]/=z;E[t]/=z
    fin=SK[n];bA=np.repeat(fin[1:,None],O,1);bH=fin.copy();bU=fin.copy();out=np.zeros((n,O));tm=np.zeros(n)
    for t in range(T-1,-1,-1):
        g=E[t]*bA;out+=g;tm+=t*g.sum(1)
        if t==0:break
        x=np.zeros(n+1);x[:n]=(pr*em[t]*bA).sum(1);x=x@SK;h=x+G[t]*bH;u=x+B[t]*bU
        bA,bH,bU=(em[t]*bA+h[1:][:,None])/Z[t],h/Z[t],u/Z[t]
    tot=max((A[-1]*fin[1:,None]).sum()+((H[-1]+U[-1])*fin).sum(),1e-300);sm=out.sum(1);tm=np.where(sm>1e-3*tot,tm/np.maximum(sm,1e-300),np.nan)
    return out/tot,tm,P
def doubt(k,z,p):
    no=max(0,1-p.sum())
    return float(max(p[4],no) if k=="c" else max(p[1],p[2]) if k=="e" else max(p[1],p[2],no) if k=="v" else no if k in "gmQ" else p.sum() if k in "dloA" else p[2] if k=="I" else p[1])
lt=lambda x:np.log((x+1e-4)/(1-min(x,1)+1e-4))
def feats(lp,S,PO=None):
    """for each judged place: (index, word, kind, [expected, before, after, strongest rival] as symbols, numbers)"""
    q,tm,P=PO or post(lp,S);n=len(S);T=len(P);ok=~np.isnan(tm)
    if ok.sum()<2:return []
    t=np.interp(np.arange(n),np.where(ok)[0],tm[ok]);ab=[max(z[2],key=z[2].get) for z in S];sure=[i for i in range(n) if S[i][3]<.3];out=[]
    rate=(t[-1]-t[0])/max(1,len(sure));dd=np.array([doubt(z[0],z,p) if z[0] in KS else 0 for z,p in zip(S,q)]);bl=1-P[:,0];mess=float(np.mean(-(P*np.log(P+1e-9)).sum(1)))
    for i,z in enumerate(S):
        if z[0] not in KS:continue
        a=max([j for j in sure if j<i],default=None);b=min([j for j in sure if j>i],default=None)
        ta=t[a] if a is not None else t[i]-3;tb=t[b] if b is not None else t[i]+3;u,v=int(max(0,np.floor(ta))),int(min(T,np.ceil(tb)+1))
        X=P[u:v] if v>u else P[max(0,u-1):u+1];e=ab[i];sm=X.sum(0);mx=X.max(0);R=sm.copy();R[0]=0;R[e]=0
        for j in(a,b):
            if j is not None:R[ab[j]]=0
        r=int(R.argmax());x=dd[i];near=np.delete(dd[max(0,i-8):i+9],min(i,8))
        out.append((i,z[1],z[0],(e,ab[a] if a is not None else 0,ab[b] if b is not None else 0,r),
          [lt(x),lt(q[i].sum()),lt(q[i][0]),np.log(sm[e]+1e-4),mx[e],np.log(sm[r]+1e-4),mx[r],np.log(sum(sm[c] for c in W3)+1e-4),np.log(1e-4+sum(sm[c] for c in J.CI if c not in(ab[a] if a is not None else -1,ab[b] if b is not None else -1))),
           (tb-ta)/8,rate/4,(tb-ta)/max(rate,.5)/2,mess,float(np.sort(near)[-3:].mean()) if len(near)>2 else 0,float(i<4),float(i>n-6),float(z[1]==S[-1][1])]))
    return out
NF=17
def mist(S,rng,p=.07):
    """(changed places, {place: 1 where what is expected is no longer what was said}); a wrong reference for right recitation"""
    S=[(z[0],z[1],dict(z[2]),z[3],z[4],list(z[5])) for z in S];lab={};i=0;last=-9;inv={ID[J.LO[k]]:ID[J.SH[k]] for k in "aiu"};fw={v:k for k,v in inv.items()}
    vs=lambda q,e=.04:{q:.86,**{t:.05 for t in W3 if t!=q}}
    while i<len(S):
        k,w,o,e,wild,ex=S[i];nx=S[i+1][0] if i+1<len(S) else "";q=max(o,key=o.get);did=None
        if i-last>5 and rng.random()<p and k in KS+"x":
            u=rng.random()
            if k=="c" and V[q] in NEAR and u<.6:
                n=ID[(NEAR[V[q]] if rng.random()<.8 else CON)[int(rng.integers(len(NEAR[V[q]]) if False else 10**6))%len(NEAR[V[q]])]];S[i]=("c",w,{n:.9},e,1,[]);did=i
                if nx in"dg" and nx:S[i+1]=(nx,w,{n:S[i+1][2][max(S[i+1][2],key=S[i+1][2].get)]},S[i+1][3],0,[n] if nx=="g" else [])
            elif k=="v" and nx=="l":
                if u<.45:n=[t for t in W3 if t!=q][int(rng.integers(2))];S[i]=("v",w,vs(n),e,0,[]);S[i+1]=("l",w,{fw[n]:.04},.96,0,[fw[n]]);did=i
                elif u<.7:S[i:i+2]=[("o",w,{t:.03 for t in W3},.91,0,[])];did=i
                else:S[i+1]=("m",w,{fw[q]:.92},.08,0,[fw[q]]);did=i+1
            elif k=="v" and nx=="m":
                if u<.6:S[i+1]=("l",w,{fw[q]:.04},.96,0,[fw[q]]);did=i+1
                else:n=[t for t in W3 if t!=q][int(rng.integers(2))];S[i]=("v",w,vs(n),e,0,[]);S[i+1]=("m",w,{fw[n]:.92},.08,0,[fw[n]]);did=i
            elif k=="o":
                if u<.75:n=W3[int(rng.integers(3))];S[i:i+1]=[("v",w,vs(n),.04,0,[]),("l",w,{fw[n]:.04},.96,0,[fw[n]])];did=i
                elif i and V[max(S[i-1][2],key=S[i-1][2].get)] in "بتدطقكج" or u>.9:S[i:i+1]=[("Q",w,{ID["ڇ"]:.8},.2,0,[]),S[i]];did=i
            elif k=="d":S[i]=("g",w,{q:.9},.1,0,[q]);did=i
            elif k=="g":S[i]=("d",w,{q:.03},.97,0,[]);did=i
            elif k=="H" and 0:pass
            elif k=="c" and V[q] in "نلدتقبك" and nx not in "gdv":            # a letter that was said, where the text now has it merged away
                S[i]=("A",w,{q:.3,**({ID["ں"]:.1} if V[q]=="ن" else {})},.6,0,[]);did=i
            elif k=="e" and u<.7:n=[t for t in W3 if t!=q][int(rng.integers(2))];S[i]=("e",w,{n:.6,**{t:.05 for t in W3 if t!=n}},.3,0,[]);S[i+1:i+2]=[("l",w,{fw[n]:.04},.96,0,[fw[n]])] if nx=="l" else S[i+1:i+2];did=i
        if did is not None:lab[did]=1;last=i
        i+=1
    return S,lab
