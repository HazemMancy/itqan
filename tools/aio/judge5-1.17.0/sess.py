"""The live session: log-prob rows come in as the ear gives them (6 at a time), alerts go out. This file is the reference for the app's port.
Follower (best path over the known words, may go back or skip) says where the reader is; judge 3 weighs a word 0.12 s after its end (over 1),
and again when the next word is over, or after a pause (over 0)."""
import os,sys;sys.path[:0]=["/home/user/w/s"];import numpy as np,judge3 as K,judge2 as J,fol,json
ID=J.ID;KS=K.KS
NETS=json.load(open("/home/claude/itqan/tools/aio/judge3/judge3-nets.json"))
class Score:
    def __init__(s,z=NETS):
        s.n=[{k:np.array(v) for k,v in d.items()} for d in z["nets"]];s.th=np.array([np.log((z["judge2_limits"].get(k,.5)+1e-4)/(1-z["judge2_limits"].get(k,.5)+1e-4)) for k in KS]);s.off=np.array([z["offsets"].get(k,0) for k in KS]);s.w=z["judge2_share"]
    def __call__(s,f):
        k=np.array([KS.index(r[2]) for r in f]);y=np.array([r[3] for r in f]);x=np.array([r[4] for r in f],np.float64);a=0
        for n in s.n:
            z=np.concatenate([n["k.weight"][k],n["e.weight"][y].reshape(len(f),-1),np.clip((x-n["m"])/n["v"],-6,6)],1)
            for q in"ab":z=np.maximum(z@n[q+".weight"].T+n[q+".bias"],0)
            a=a+(z@n["c.weight"].T+n["c.bias"])[:,0]
        return (1-s.w)*a/len(s.n)+s.w*(x[:,0]-s.th[k])-s.off[k]
SC=Score();PLAIN=Score({**NETS,"judge2_share":0.,"offsets":{}})
TAJ=dict(A=(0,-2.),Q=(0,1.),H=(1,0.),I=(1,-3.5),W=(1,3.75))      # each rule's limit: 0 on the nets' own score, 1 on the plain doubt
VOW=J.THREE+J.LONG
def silent_end(word,nextword):
    """whether the word ends with a letter that is merged away when read on: written bare, or a tanween (not before hamzat wasl)"""
    w=word.rstrip("\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC\u06DF\u06E1\u06ED\u06E2\u0652 ");return nextword[:1]!="\u0671" and (w[-1:] in J.CON or any(t in word[-4:] for t in "\u064B\u064C\u064D"))
def taj(F,text,i,nxt,joined):
    """tajweed places of the word i done wrong: [(score over its limit, kind, symbols)], one a kind. nxt: the next word's sounds; joined: said on into it"""
    G=[z for z in F if z[2] in TAJ]
    if not G:return []
    p=text["p"].split("|")[i];lastH=max((z[0] for z in G if z[2]=="H"),default=-1);wr=PLAIN(G);out={}
    for z,x in zip(G,wr):
        k=z[2];end=k in "IW" or k=="H" and p[-1]=="ں" and z[0]==lastH or k=="A" and not any(y[0]>z[0] and y[2] in "cgve" for y in F)
        if end and not joined:continue
        if k=="A" and (not silent_end(text["w"][i],text["w"][i+1]) if end else J.V[z[3][0]]=="ق"):continue      # نخلقكم may keep some of its qaf
        if k=="A" and J.V[z[3][0]] in "هويء" and not (end and nxt[:1]==J.V[z[3][0]]):continue      # a taa marbuta or a long vowel, not a letter merged
        v=float((x,z[4][0])[TAJ[k][0]]-TAJ[k][1])
        if k not in out or v>out[k][0]:out[k]=(v,k,z[3])
    return [out[k] for k in "AQHIW" if k in out]               # told when over 0
def heard_said(rows,left,after):
    """whether what was heard after the word before reads better with the words left out in it than without them (edits; the text may go on past it)"""
    def flat(t):return "".join(c for i,c in enumerate(t) if i==0 or c!=t[i-1])
    p=np.asarray(rows).argmax(1);h=flat("".join(J.V[k] for k in p if k))
    def ed(t):
        d=list(range(len(t)+1))                          # nothing heard yet
        for i,c in enumerate(h):
            q=[i+1]
            for j,x in enumerate(t):q.append(min(d[j]+(c!=x),d[j+1]+1,q[j]+1))
            d=q
        return min(d)
    return ed(flat(left+after))<ed(flat(after))
J.REF[0,1]=dict(w="أعوذ بالله من الشيطان الرجيم".split(),p="ءaعUذu|بiلAهi|مiنa|شaيطAنi|رaجIم")
def madd(x,w):
    """the long vowels of the word w that a length is asked of: {its number among the word's sounds: kind}. N as long as any, T with a hamza after it in the word, L with a letter doubled or still after it"""
    P=x["p"].split("|");p=P[w];g=x["aux"]["gem"];k=sum(len(z)+1 for z in P[:w]);V="aiuAIU";t=x["w"][w];D={}
    if len(p)>3 and not any(c in t for c in "\u064E\u064F\u0650\u064B\u064C\u064D"):return D        # the letters that open a surah
    for i,c in enumerate(p):
        r=p[i+1:]
        if c not in "AIU":continue
        if not r:                                                  # at the word's end: joined to a hamza it may be long or short; otherwise only a measure of the reader
            if w+1<len(P) and P[w+1][0]!="ء":D[i]="n"
            continue
        if r[0]=="ء":
            if not(i<=3 and i and p[i-1] in "يه" and ("\u064A\u064E\u0640\u0670\u0653" in t or "\u0647\u064E\u0640\u0670\u0653" in t)):D[i]="T"     # يا and ها are words of their own
        elif g[k+i+1]=="1" or len(r)>1 and r[1] not in V:
            if p[:2]!="ءA" or p[2]=="م":D[i]="L"                                # ءالذكرين and its like are read in two ways
        elif len(r)==1:continue                                    # one still letter left: a stop
        else:D[i]="N"
    return D
ATANI=next(z for z in J.REF[27,36]["w"] if "ت" in z and z[0]=="ء" and z[-1]!="م" and "ن" in z)
ALT={(27,36):(7,"ءAتAن"),(76,4):(3,"سaلAسiلA")}           # words Hafs may stop on in a second way
def lengths(S,PO,x,i):
    """how long things were held in the word i: [(kind, frames, frames a sound of this stretch, where it ends (0 this word, 1 the next), whether the word's last short vowel was heard, sounds left in the word)]"""
    q,tm,_=PO;sm=q.sum(1);ok=[j for j,z in enumerate(S) if z[3]<.3 and z[0] not in "mgQ" and not np.isnan(tm[j])];out=[]
    if len(ok)<3:return out
    rate=(tm[ok[-1]]-tm[ok[0]])/(len(ok)-1);D=madd(x,i);p=x["p"].split("|")[i];q0=x["waqf"][i][0];lv=[k for k,c in enumerate(p) if c in "AIU"];n=0
    sure=[j for j,z in enumerate(S) if z[3]<.3 and z[0] not in "mgQ"];M=J.ID["م"]
    for j,z in enumerate(S):
        if z[1]!=i:continue
        nx=next((y for y in sure if y>j),None)
        if z[0]=="m":
            k=lv[n];n+=1
            if nx is None or k not in D or sm[j-1]<=.5 or np.isnan(tm[nx]-tm[j-1]):continue
            e=next((y for y in range(nx+1,len(S)) if S[y][1]==i and S[y][0] in "eov"),None)
            out.append((D[k],float(tm[nx]-tm[j-1]),float(rate),S[nx][1]-i,float(sm[e]) if e is not None else 0.,p[k+1:],len(p)-k<=3 or len(p)-k==4 and p[-1] in "نمں" or q0[:k+1]==p[:k+1] and len(q0)==k+2 or (x["w"][i]==ATANI)))
        elif z[0]=="c" and M in z[2] and i and j+1<len(S) and S[j+1][0]=="x" and M in S[j+1][2] and nx is not None:
            pv=next((y for y in sure[::-1] if y<j),None)
            if pv is None or S[pv][1]!=i-1 or sm[j]<.5 or np.isnan(tm[nx]-tm[pv]):continue
            if x["w"][i-1].rstrip("\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC\u06DF\u06E1\u06ED\u06E2\u0652 ")[-1:]=="م":out.append(("M",float(tm[nx]-tm[pv]),float(rate),0,0.,"",False))
    return out
class Inc(fol.Fol):
    """the follower fed a row at a time"""
    def begin(s,start,skipsym=2.5):
        N=len(s.st);s.sc=np.full(N,-1e9);s.sg=np.full(N,-1e9);s.bp=[];s.bg=[];s.st0=np.full(s.n,-12.);s.st0[start]=0;s.G=0.;s.k=skipsym;s.best=[];s.free=[];return s
    def step(s,row):
        P=np.exp(row.astype(np.float64));P/=P.sum();E=np.log(P@s.A.T+1e-4);b=P[J.BASE].sum();g=np.log(b+1e-4);N=len(s.st);sc,sg=s.sc,s.sg
        now=np.maximum(sc,sg);src=np.where(sc>=sg,0,1);prev=np.full(N,-1e9);pi=np.full(N,-1);prev[1:]=now[:-1];pi[1:]=np.arange(N-1)*2+src[:-1]
        p2=np.full(N,-1e9);p2[2:]=now[:-2]-s.k;q=p2>prev;prev=np.where(q,p2,prev);pi[2:]=np.where(q[2:],np.arange(N-2)*2+src[:-2],pi[2:])
        l2=np.maximum(s.last-1,s.first);e=np.maximum(now[s.last],now[l2]-s.k);es=np.where(now[s.last]>=now[l2]-s.k,s.last,l2);M=e[:,None]-s.pen;j=M.argmax(0);v=M[j,np.arange(s.n)]
        z=s.st0+s.G;use=z>v;prev[s.first]=np.where(use,z,v);pi[s.first]=np.where(use,-1,es[j]*2+src[es[j]])
        stay=sc>=prev;s.bp.append(np.where(stay,np.arange(N)*2,pi).astype(np.int32));s.bg.append(src.astype(np.int8));s.sc=np.where(stay,sc,prev)+E;s.sg=now+np.log(np.exp(g)+.02);s.G+=g;s.best.append(max(s.G,s.sc.max(),s.sg.max()));s.free.append((s.free[-1] if s.free else 0.)+np.log(P.max()))
    def segs(s,most=9):
        """the last words said: [word, first frame, last frame, last sound's number]"""
        if s.G>np.maximum(s.sc,s.sg).max():return []             # nothing said yet
        t=len(s.bp)-1;i=int(np.maximum(s.sc,s.sg).argmax());k=0 if s.sc[i]>=s.sg[i] else 1;V=[]
        while t>=0 and i>=0:
            if k==1:k=int(s.bg[t][i]);t-=1;continue
            V.append((i,t));b=int(s.bp[t][i]);t-=1
            if b<0:break
            i,k=b//2,b%2
        V=V[::-1];seg=[]
        for a,(i,t) in enumerate(V):
            w=int(s.w[i])
            if not seg or seg[-1][0]!=w or (i==s.first[w] and V[a-1][0]!=i):seg.append([w,t,t,i])
            seg[-1][2]=t;seg[-1][3]=i
        return seg[-most:]
def slots(s,a,lo,hi):
    """judge 3's places; the hamza and haraka that open an ayah beginning with hamzat wasl are not judged (it may be joined to what came before)"""
    S=K.slots(s,a,lo,hi);x=J.REF[s,a]
    if lo==0 and x["w"][0][0]=="\u0671" and x["p"][0]=="ء":
        S=[("x",z[1],{k:v*.6 for k,v in z[2].items()},.4,0,z[5]) if i<2 else z for i,z in enumerate(S)]
    return S
def places(p):
    D={}
    for l in open(p):
        z=l.split()
        for w,t in enumerate(z[2:]):
            if t!="-":D[int(z[0]),int(z[1]),w]={t[i]:ord(t[i+1])-97 for i in range(0,len(t)-1,2)} if t!="." else {}
    return D
PLACES=places(os.environ.get("PLACES","/home/user/w/pkgx/aio4-places.txt"))
class Session:
    FIRST,SECOND,PAUSE,PLIM,BACK,AHEAD=1.,0.,12,0.,12,60;FIT=-.4;STILL=75;JOIN=12;STOP=18;HELD=45
    def __init__(s,ayahs,start=0,end=None,tajweed=False,skips=False):
        """ayahs: [(surah, ayah)] in order; start: the first word to be said, counted from the first ayah's first word"""
        s.taj,s.skips,s.found,s.jump,s.nat,s.long=tajweed,skips,[],{},[],[];s.log=None
        t=[]                                             # the basmala before each surah: said or not, never judged
        if start<=0:t=[(0,1,True)]+([(1,1,True)] if ayahs[0][1]!=1 else [])      # isti'adha (and basmala) before the first word: the same
        s.pre=len(t)
        for a,b in ayahs:t+=([(1,1,True)] if b==1 and a not in(1,9) else [])+[(a,b,False)]
        s.W=[(a,b,w) for a,b,_ in t for w in range(len(J.REF[a,b]["w"]))];s.turn=[k for k,(a,b,_) in enumerate(t) for w in J.REF[a,b]["w"]];s.bas=[z for a,b,z in t for w in J.REF[a,b]["w"]]
        s.P=[J.REF[a,b]["p"].split("|")[w] for a,b,w in s.W];s.idx=[];n=0
        for z in s.bas:s.idx.append(-1 if z else n);n+=not z
        inn=[k for k,z in enumerate(s.bas) if not z];s.L=[];s.tm=[];s.now=0;s.still=0;s.f0=0;s.done={};s.out=[];s.end=inn[end-1]+1 if end else len(s.W)
        s.open(0 if start<=0 else inn[min(start,len(inn)-1)],0)
        if start<=0:                                     # it may begin at the isti'adha, at the basmala or at the ayah itself
            for q in(next(i for i,z in enumerate(s.W) if z[:2]!=(0,1)),inn[0]):s.f.st0[q]=0
    def open(s,w,f):
        s.base=max(0,min(w-s.BACK,w-s.W[w][2]));s.top=min(len(s.P),w+s.AHEAD);s.f=Inc(s.P[s.base:s.top]).begin(w-s.base);s.f0=f
        for r in s.L[f:]:s.f.step(r)
    def look(s,run,w,hi,f1):
        """run: the words said one after the other up to w; hi: the text goes to here; f1: the sound goes to here. The judged places' (score, kind, symbols)"""
        a,b,i=s.W[w];r=[q for q in run if s.turn[q[0]]==s.turn[w] and w-3<=q[0]<=w];lo=r[0][0];f=max(0,r[0][1]-6)
        L=np.array(s.L[f:f1]);s.found=[];s.long=[];s.part=(1,1)
        if len(L)<4:return []
        S=slots(a,b,i-(w-lo),i+(hi-w));PO=K.post(L,S);F=[z for z in K.feats(L,S,PO) if z[1]==i]
        if s.taj:s.found=taj(F,J.REF[a,b],i,s.P[w+1] if hi>w+1 else "",s.join);s.long=lengths(S,PO,J.REF[a,b],i)
        if s.skips:h=[float(PO[0][j].sum()) for j,z in enumerate(S) if z[1]==i and z[0] in "cvHIW"];s.part=(sum(x>.5 for x in h),len(h))
        if not F:return []
        v=SC(F);return [(float(v[j])-s.off(w,z[2]),z[2],z[3]) for j,z in enumerate(F) if z[2] in"cvogdmle"]
    def stop(s,w):
        """how many rows of nothing before the word w are a stop: more where its first letter is held through the nose, merged with the word before"""
        a,b,i=s.W[w]
        if not i:return s.STOP
        x=J.REF[a,b];p=x["p"].split("|");t=x["w"][i-1].rstrip("\u06D6\u06D7\u06D8\u06D9\u06DA\u06DB\u06DC\u06DF\u06E1\u06ED\u06E2\u0652 ")
        return s.HELD if x["aux"]["gem"][sum(len(z)+1 for z in p[:i])]=="1" and (p[i][0] in "من" or p[i][0] in "يو" and (t[-1:]=="ن" or any(c in t[-3:] for c in "\u064B\u064C\u064D"))) else s.STOP
    def off(s,w,k):
        """the limit of this place of the text, from how four professional readers' own recitation scores there (aio4-places.txt): 0.25 a level for the word kinds from -.5, 0.5 for Q and A from -4"""
        t=PLACES.get(s.W[w])
        if k in "QA":return 0. if t is None or k not in t else -4+.5*t[k]
        if k not in "cvogdmle":return 0.
        return (1.5 if t is None else -.25+.25*t[k] if k in t else -.5)-(k in "dl")
    def judge(s,run,w,hi,f1):
        """as look, the clearest place; what was said before a stop is not joined to this word, and before a stop the stopped form is as good"""
        if s.bas[w]:return None
        k=next(i for i,q in enumerate(run) if q[0]==w);b=k
        while b>0 and run[b][1]-run[b-1][2]<s.stop(run[b][0]) and not s.bas[run[b-1][0]]:b-=1
        run=run[b:];k-=b;nx=run[k+1] if k+1<len(run) else None;O=[s.look(run,w,hi,f1)];found,long,part=s.found,s.long,s.part
        if nx is not None and nx[1]-run[k][2]>=s.stop(nx[0]):
            f2=min(f1,nx[1]-1);sa,ay,i=s.W[w];X=J.REF[sa,ay];q=X["waqf"][i][0];P=X["p"].split("|");c=s.look(run[:k+1],w,w+1,f2);e=None
            if q!=P[i]:P[i]=q;J.REF[sa,ay]={**X,"p":"|".join(P)};e=s.look(run[:k+1],w,w+1,f2);J.REF[sa,ay]=X
            if (sa,ay) in ALT and i==ALT[sa,ay][0]:P[i]=ALT[sa,ay][1];J.REF[sa,ay]={**X,"p":"|".join(P)};z=s.look(run[:k+1],w,w+1,f2);J.REF[sa,ay]=X;O+=[z] if z else []
            if q[-1:] in "AIU":O+=[e] if e is not None else []             # stopped on a long vowel: its own form is judged in full
            else:                                                          # the ending may be dropped; a vowel sounded after the last letter is judged as joined
                L=np.exp(np.array(s.L[run[k][1]:run[k][2]+1]));lc=np.where(L[:,J.CI].sum(1)>.4)[0];z=np.exp(np.array(s.L[run[k][1]+(int(lc[-1])+1 if len(lc) else 0):f2]))[:,VOW]
                if not(len(z) and z.sum(1).max()>.1):O+=[c]+([e] if e is not None else [])
        s.found,s.long,s.part=found,long,part
        if s.log is not None:s.log.append((s.idx[w],w,s.now,s.fit(run[k][1])>=s.FIT,O,[(z[1],float(z[0])) for z in s.found],list(s.long),nx[1]-run[k][2] if nx is not None else None,part))
        v=min([[max(o,default=None,key=lambda x:x[0])] for o in O if o] or [[None]],key=lambda o:o[0][0] if o[0] else -99)[0];return v
    def held(s,gap,stop):
        """the lengths of the word just judged against this reader's own natural long vowels before it"""
        n=float(np.median(s.nat[-12:])) if len(s.nat)>1 else None;out=[]
        for k,d,rate,over,last,rest,short in s.long:
            if k=="T" and d<(min(1.45*n,14) if n else 11.5) and d/rate<3.4:out.append((1.,"T",(0,0,0,0)))
            if k=="L" and d<(min(2.6*n,24) if n else 17):out.append((1.,"L",(0,0,0,0)))
            if k=="M" and d<13.2 and d/rate<3.15 and (not n or d/n<1.6):out.append((1.,"M",(0,0,0,0)))
            if k=="n" and over==1 and gap is not False and gap<=s.JOIN and d<20:s.nat.append(d)
            if k=="N":
                on=gap is not False and gap<stop
                if (on or not short) and (not short or last>.8) and (not short or rest[-1:]!="ه") and (max(2.6*n,20) if n else 24)<d<=(45 if short else 90):out.append((1.,"N",(0,0,0,0)))
                if d<20 and (on or not short):s.nat.append(d)
        return [x for j,x in enumerate(out) if x[1] not in [y[1] for y in out[:j]]]
    def fit(s,a):
        """how well the known text follows what was heard, a row (0: as well as any text could), over the last 60 rows or from the word's start"""
        f=s.f;T=len(f.best);u=max(0,min(T-61,a-s.f0));n=T-1-u;return 0. if n<5 else (f.best[T-1]-f.best[u]-f.free[T-1]+f.free[u])/n
    def left_out(s,seg):
        """words left out: the path goes on from one word to a word further on, two looks running. S: told; s: taken back (they were said after all, or are now)"""
        new=[];cur={}
        for u,v in zip(seg,seg[1:]):
            f0=next((k for k in range(u[0]+1,v[0]) if not s.bas[k]),None)                          # the first word of the text among them
            if f0 is not None and not any(s.bas[f0:v[0]+1]) and (f0==u[0]+1 or s.bas[u[0]]):
                o=next((x for x in s.jump.values() if x["from"]==u[0] and x["to"]==v[0] and abs(x["at"]-v[1])<12),None) or dict(n=0,told=False,back=False,first=f0);o.update({"from":u[0],"to":v[0],"at":v[1],"since":u[1]});o["n"]+=1;cur[u[0],v[0],v[1]]=o
                if o["n"]>=2 and not o["told"] and heard_said(s.L[u[2]+1:],"".join(s.P[f0:v[0]]),"".join(s.P[v[0]:v[0]+4])):continue
                if o["n"]>=2 and not o["told"] and not o["back"] and s.fit(u[1])>=s.FIT:o["told"]=True;new.append(dict(word=s.idx[f0],upto=s.idx[v[0]]-1,w=f0,at=s.now,end=s.tm[v[1]],late=False,score=0.,kind="S",sym=(0,0,0,0)))
        for k,x in list(s.jump.items())+[(k,x) for k,x in cur.items() if not any(x is y for y in s.jump.values())]:
            on=any(x is y for y in cur.values())
            if x["told"] and not x["back"]:
                gone=not on and seg and seg[0][1]<=x["since"];said=any(x["first"]<=z[0]<x["to"] and z[1]>x["at"] for z in seg)
                if gone or said:x["back"]=True;new.append(dict(word=s.idx[x["first"]],upto=s.idx[x["to"]]-1,w=x["first"],at=s.now,end=s.tm[x["at"]],late=False,score=0.,kind="s",sym=(0,0,0,0)))
                elif not on:cur[k]=x
        s.jump=cur;return new
    def feed(s,rows):
        for r in rows:
            s.now+=1;s.still=s.still+1 if r[0]>-.1 else 0
            if s.still<=s.STILL:s.L.append(r);s.tm.append(s.now-1);s.f.step(r)
        T=len(s.L);seg=[[w+s.base,a+s.f0,b+s.f0,i] for w,a,b,i in s.f.segs()];new=[]
        for q,(w,a,b,i) in enumerate(seg):
            run=[seg[q]]
            for z in seg[:q][::-1]:
                if z[0]==run[0][0]-1:run.insert(0,z)
                else:break
            key=(w,a//25);d=next((v for (x,y),v in s.done.items() if x==w and abs(y-a)<25),None)
            if d is None:d=s.done[w,a]=[0,None,0,set()]
            if d[0]==2:continue
            nx=seg[q+1] if q+1<len(seg) else None;full=i>=s.f.last[w-s.base];same=w+1<len(s.W) and s.turn[w+1]==s.turn[w]
            gap=T-1-b
            lp=s.P[w][-1];over=nx is not None and T-1-nx[1]>=2 or full and gap>=3 or i>=s.f.last[w-s.base]-1 and gap>=12 and lp in "aiu"
            if not over:continue
            def say(x,late):
                if x and not s.bas[w] and s.fit(a)>=s.FIT and x[0]>(s.SECOND if late else s.FIRST) and not d[1]:d[1]=x;new.append(dict(word=s.idx[w],w=w,fit=s.fit(a),at=s.now,end=s.tm[b],late=late,score=x[0],kind=x[1],sym=x[2]))
            def rules():
                if s.bas[w] or s.fit(a)<s.FIT:return
                F=s.held(nx is not None and nx[1]-b,s.stop(nx[0]) if nx is not None else s.STOP);
                if d[1]:return
                for x in s.found+F:
                    if x[0]-s.off(w,x[1])>0 and x[1] not in d[3]:d[3].add(x[1]);new.append(dict(word=s.idx[w],w=w,fit=s.fit(a),at=s.now,end=s.tm[b],late=True,score=x[0],kind=x[1],sym=x[2]))
            s.join=nx is not None and nx[0]==w+1 and same and nx[1]-b<=s.JOIN
            if d[0]==0:
                j=nx is not None and nx[0]==w+1 and same;x=s.judge(run+([nx] if j else []),w,w+2 if j else w+1,T if j or nx is None else min(T,b+4))
                say(x,0);d[0]=1
            nf=nx is not None and (q+2<len(seg) or nx[3]>=s.f.last[nx[0]-s.base] and T-1-nx[2]>=6 or T-1-nx[2]>=12)
            if nf:
                j=nx[0]==w+1 and same;say(s.judge(run+([nx] if j else []),w,w+2 if j else w+1,min(T,(nx[2] if j else b)+7)),1);rules();d[0]=2
            elif nx is None and gap>=s.PAUSE and d[0]<1.5:say(s.judge(run,w,w+1,min(T,b+13)),1);rules();d[0]=2 if w==s.end-1 else 1.5 if d[0]==1 else d[0]
        if s.skips:new+=s.left_out(seg)
        s.seg=seg;s.out+=new
        # move the window on: from the start of the word before, said in order
        if len(seg)>3 and (s.top-seg[-1][0]<36 and s.top<len(s.P) or T-s.f0>1500) and seg[-1][0]==seg[-2][0]+1==seg[-3][0]+2:s.open(seg[-3][0],max(0,seg[-3][1]-2))
        return new
