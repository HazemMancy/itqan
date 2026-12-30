"""Follower: where the reciter is, word by word, over a passage; may go back or skip at a price. Best path over the ear's log-probs."""
import numpy as np,judge2 as J
ID=J.ID
def syms(p,last):
    o=[]
    for c in p:
        if c in "aiu":o.append((ID[J.SH[c]],))
        elif c in "AIU":o+=[(ID[J.SH[c.lower()]],),(ID[J.LO[c.lower()]],)]
        elif c=="ں":o.append((ID["ں"],ID["ن"]))
        elif c=="م":o.append((ID["م"],ID["۾"]))
        elif c=="ن":o.append((ID["ن"],ID["ں"]))
        elif c in ID:o.append((ID[c],))
    return o
class Fol:
    def __init__(s,words,jump=4.,back=5.,near=.25):          # words: list of phoneme strings
        s.st=[];s.w=[];s.first=[];s.last=[]
        for i,p in enumerate(words):
            y=syms(p,0);s.first.append(len(s.st));s.st+=y;s.w+=[i]*len(y);s.last.append(len(s.st)-1)
        s.w=np.array(s.w);s.first=np.array(s.first);s.last=np.array(s.last);n=len(words);d=np.arange(n)[None]-np.arange(n)[:,None]      # d[i,j]=j-i
        s.pen=np.where(d==1,0,np.where(d>1,jump+near*(d-2),back+near*(-d)));s.A=np.zeros((len(s.st),43));
        for i,y in enumerate(s.st):s.A[i,list(y)]=1
        s.n=n
    def path(s,lp,start=0,skipsym=2.5):
        """word index per frame (-1 before), and the list of (word, first frame, last frame) said"""
        P=np.exp(lp.astype(np.float64));P/=P.sum(1,keepdims=True);E=np.log(P@s.A.T+1e-4);G=np.log(P[:,J.BASE].sum(1)+1e-4);T,N=E.shape
        sc=np.full(N,-1e9);sg=np.full(N,-1e9);bp=np.zeros((T,N),np.int32);bg=np.zeros((T,N),np.int8);isf=np.zeros(N,bool);isf[s.first]=True
        # sc: best ending in symbol i sounding now; sg: symbol i said, now in a gap
        st0=np.full(s.n,-12.);st0[start]=0;frm=np.full(s.n,-1)
        for t in range(T):
            now=np.maximum(sc,sg);src=np.where(sc>=sg,0,1)
            prev=np.full(N,-1e9);pi=np.full(N,-1)
            prev[1:]=now[:-1];pi[1:]=np.arange(N-1)*2+src[:-1]
            p2=np.full(N,-1e9);p2[2:]=now[:-2]-skipsym;q=p2>prev;prev=np.where(q,p2,prev);pi[2:]=np.where(q[2:],np.arange(N-2)*2+src[:-2],pi[2:])      # one sound not heard
            e=np.maximum(now[s.last],now[np.maximum(s.last-1,s.first)]-skipsym);M=e[:,None]-s.pen;j=M.argmax(0);v=M[j,np.arange(s.n)]
            es=np.where(now[s.last]>=now[np.maximum(s.last-1,s.first)]-skipsym,s.last,np.maximum(s.last-1,s.first))
            z=st0+(G[:t].sum() if t else 0);use=z>v;prev[s.first]=np.where(use,z,v);pi[s.first]=np.where(use,-1,es[j]*2+src[es[j]])
            stay=sc>=prev;nb=np.where(stay,np.arange(N)*2,pi);ns=np.where(stay,sc,prev)+E[t]
            gg=np.maximum(sc,sg);ng=gg+np.log(np.exp(G[t])+.02);bg[t]=src;sc,sg=ns,ng;bp[t]=nb
        i=int(np.maximum(sc,sg).argmax());k=0 if sc[i]>=sg[i] else 1;out=[]
        t=T-1;W=np.full(T,-1);V=[]
        while t>=0 and i>=0:
            if k==1:W[t]=s.w[i];k=int(bg[t][i]);t-=1;continue
            W[t]=s.w[i];V.append((i,t));b=int(bp[t][i]);t-=1
            if b<0:break
            i,k=b//2,b%2
        V=V[::-1];seg=[]
        for a,(i,t) in enumerate(V):
            w=s.w[i];new=not seg or seg[-1][0]!=w or (i==s.first[w] and V[a-1][0]!=i)
            if new:seg.append([w,t,t])
            seg[-1][2]=t
        return W,seg
