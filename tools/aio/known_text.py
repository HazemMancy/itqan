"""Known-text scoring: a lattice of the ayah's expected letters with alternatives, scored with the CTC forward-backward.
Gives, for each written haraka, the probability of each reading (a,u,i,none) given the audio and the rest of the text."""
import os,sys,numpy as np
ROOT=os.path.join(os.path.dirname(os.path.abspath(__file__)),"..","..")
sys.path.insert(0,os.path.join(ROOT,"tools","student")); import eval as E
CONS=E.CONSONANTS;SMOOTH=2e-3
OPEN={'\u0657':'ً','\u065e':'ٌ','\u0656':'ٍ'}
def text(path=os.path.join(ROOT,'app/src/main/assets/quran/quran-kfgqpc.txt')):
    Q={}
    for l in open(path,encoding='utf-8'):
        p=l.rstrip('\n').split('|')
        if len(p)==3: Q[int(p[0]),int(p[1])]=''.join(OPEN.get(c,c) for c in p[2]).split(' ')
    return Q
SUKOON='ۡ'                                          # written only on a letter that is said clearly (the Complex's print)
def slots(words,sukoon=False):
    """[(kind,{sym:prior},eps prior,word,expected)] kind v scored vowel, c consonant, x unscored.
    With [sukoon], a letter with a sukoon sign is scored too: s the letter, a a vowel added after it, h a meem or noon held."""
    S=[]
    for w,word in enumerate(words):
        i=0;L=len(word)
        while i<L:
            b=word[i];j=i+1
            while j<L and E.is_mark(word[j]): j+=1
            m=word[i+1:j];last=(w==len(words)-1 and j>=L);i=j
            ham=b in E.HAMZA_SEATS or (b in E.CARRIERS and (E.HAMZA_ABOVE in m or E.HAMZA_BELOW in m))
            v=next((E.VOWEL_OF[c] for c in m if c in E.VOWEL_OF),None)
            if b=="ٱ" and not ham:
                S.append(("x",{"ء":.3},.7,w,None));S.append(("x",{x:.1 for x in(E.FATHA,E.DAMMA,E.KASRA)},.7,w,None));continue
            c="ء" if ham else "ت" if b=="ة" else b if b in CONS else None
            if c is None: continue
            if E.SHADDA in m: S.append(("x",{c:.5},.5,w,None))
            stop=j>=L and any(t in m for t in "ۖۗۘۚۛۜ")          # a permitted stop: the ending may be dropped
            if b=="ة" and (stop or last): S.append(("x",{"ت":.45,"ه":.45},.1,w,None));S.append(("x",{x:.2 for x in(E.FATHA,E.DAMMA,E.KASRA)},.4,w,None));S.append(("x",{"ن":.4},.6,w,None));continue
            if v:
                S.append(("c",{c:.9},.03,w,c))
                if last: S.append(("x",{x:.1 for x in(E.FATHA,E.DAMMA,E.KASRA)},.7,w,None))
                elif stop: S.append(("w",{x:.2 for x in(E.FATHA,E.DAMMA,E.KASRA)},.4,w,v))
                else: S.append(("v",{x:.3 for x in(E.FATHA,E.DAMMA,E.KASRA)},.1,w,v))
                if any(t in m for t in "ًࣰٌࣱٍࣲ"): S.append(("x",{"ن":.4},.4,w,None))
            else:
                if sukoon and SUKOON in m and c not in "وي" and c in CONS:
                    S.append(("s",{c:.9},.03,w,c));S.append(("a",{x:.03 for x in(E.FATHA,E.DAMMA,E.KASRA)},.91,w,None))
                    if c in "من": S.append(("h",{c:.05},.95,w,None));S.append(("h",{c:.5},.5,w,None))
                    continue
                S.append(("x",{c:.6},.3,w,None))
                if E.SHADDA in m: pass
    return S
def score(lp,words,chars,T=1.0,sukoon=False):
    S=slots(words,sukoon);P=np.exp(lp*T);P/=P.sum(1,keepdims=True);P=(1-SMOOTH)*P+SMOOTH/P.shape[1]
    id={c:k for k,c in enumerate(chars) if c}
    ci=np.array([id[c] for c in CONS]);vi=[id[E.FATHA],id[E.DAMMA],id[E.KASRA]]
    fill=[0]+[k for k in range(1,len(chars)) if k not in set(ci) and k not in vi]
    F=P[:,fill].sum(1);anyc=P[:,ci].sum(1)
    n=len(S);nt=len(P);O=4   # options per slot: up to 3 symbols + 'any other consonant'
    em=np.zeros((nt,n,O));pr=np.zeros((n,O));ep=np.zeros(n)
    for s,(k,opt,e,w,x) in enumerate(S):
        ep[s]=e
        for o,(c,q) in enumerate(opt.items()): em[:,s,o]=P[:,id[c]];pr[s,o]=q
        if len(opt)==1 and next(iter(opt)) in CONS:
            em[:,s,3]=np.maximum(anyc-em[:,s,0],1e-7)*.3;pr[s,3]=max(0,1-e-pr[s,0])
    # states: a[s,o] in slot s option o; g[s] = gap after s slots (blank or lengthening/nasal symbols)
    def eps_fwd(x):   # x[s]: mass ready to enter slot s (0..n)
        for s in range(n): x[s+1]+=x[s]*ep[s]
        return x
    def eps_bwd(x):
        for s in range(n-1,-1,-1): x[s]+=x[s+1]*ep[s]
        return x
    a=np.zeros((nt,n,O));g=np.zeros((nt,n+1));ent=np.zeros((nt,n,O));c=np.zeros(nt)
    r=np.zeros(n+1);r[0]=1;r=eps_fwd(r)
    for t in range(nt):
        if t==0: ready=r;stay=np.zeros((n,O));same=0
        else:
            base=np.zeros(n+1);base[:]=g[t-1];base[1:]+=a[t-1].sum(1)
            ready=eps_fwd(base.copy());stay=a[t-1].copy()
            stay[:,:]+=g[t-1][1:,None]*0.5*(a_seen)   # the same letter again after a gap (shadda)
        ent[t]=ready[:n,None]*pr*em[t]
        a[t]=ent[t]+stay*em[t]
        g[t]=(ready if t==0 else base)*F[t] if t else ready*0+np.eye(1,n+1,0)[0]*F[t]
        z=a[t].sum()+g[t].sum();c[t]=z;a[t]/=z;g[t]/=z;ent[t]/=z
        a_seen=a[t]*0
    # backward
    bA=np.zeros((n,O));bG=np.zeros(n+1);fin=eps_bwd(np.eye(1,n+1,n)[0].copy())
    bG[:]=fin;bA[:]=fin[1:,None];post=np.zeros((n,O))
    for t in range(nt-1,-1,-1):
        post+=ent[t]*bA
        if t==0: break
        inS=(pr*em[t]*bA).sum(1)                   # entering slot s at t
        x=np.zeros(n+1);x[:n]=inS;x=eps_bwd(x)      # from gap/slot end at t-1, through skipped slots
        gG=F[t]*bG
        nA=(em[t]*bA+(x[1:]+gG[1:])[:,None])/c[t];nG=(x+gG)/c[t]
        bA,bG=nA,nG
    tot=(a[-1]*fin[1:,None]).sum()+(g[-1]*fin).sum()
    post/=max(tot,1e-300)
    out=[]
    for s,(k,opt,e,w,x) in enumerate(S):
        if k in "vw":
            no=max(0,1-post[s].sum());q=post[s,:3].copy()
            if k=="w": no=-no-1e-9     # a stop here is allowed (marked by the minus): no vowel is no mistake
            out.append((w,E.VI[x],q,no))
        elif k=="s":                                  # [said, another letter, a vowel added, held too long], left out
            h=min(1.0,post[s+2:s+4,0].sum()) if s+2<n and S[s+2][0]=="h" else 0.0
            out.append((w,-2,np.array([post[s,0],post[s,3],post[s+1,:3].sum(),h]),max(0,1-post[s].sum())))
        elif k=="c": out.append((w,-1,post[s,[0,3]],max(0,1-post[s].sum())))

    return out,np.log(c).sum()/nt
