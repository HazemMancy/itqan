import os; from sig import *; import random
K,E1,E2,top=pickle.load(open(W+os.environ.get('SG','sig')+'.pkl','rb')); PK={k:i for i,k in enumerate(K)}
O=pickle.load(open(W+os.environ.get('ET','etext')+'.pkl','rb')); T=pickle.load(open(W+'links.pkl','rb')); RB=pickle.load(open(W+'rabbest.pkl','rb'))
_S={}
def seqs(k):
    if k not in _S:
        t=O[k]; two=set()
        a=[st(w) for w in content(toks(t[:60000]))]
        for l in lemmas(t,k[0]):
            l=[st(w) for w in l[:60]]; two|=set(zip(l,l[1:]))
        _S[k]=(two,set(zip(a,a[1:])))
    return _S[k]
DF2=collections.Counter()
for h in HH: DF2.update(set(zip(CC[h],CC[h][1:])))
def w2(g): return math.log(len(HH)/DF2[g]) if DF2[g] else 0
def sim(a,b):
    x,y=set(CC[a]),set(CC[b]); i=sum(IDF.get(w,0) for w in x&y); return i/max(1,sum(IDF.get(w,0) for w in x)),i/max(1,sum(IDF.get(w,0) for w in y))
def feat(h,k):
    i=PK[k]; j=PH.get(h)
    if j is None: return None
    v=HB[j].multiply(E1[i]).sum() if 0 else 0
    hs=set(HB[j].indices); e={a:b for a,b in zip(E1[i].indices,E1[i].data)}; f=set(E2[i].indices)
    H=HW[j]; S=sum(e[a]*G[a] for a in hs if a in e); LE=sum(e[a]*G[a] for a in e)
    F=sum(G[a] for a in hs if a in f)
    c=CC[h]; g=set(zip(c,c[1:])); two,al=seqs(k)
    b1=sum(w2(x) for x in g if x in two); b2=sum(w2(x) for x in g if x in al); bw=sum(w2(x) for x in g)
    t=S/(LE*.25+S*.25+.5*H+3); bt=top[i][0]
    n1=len(CC[h])
    return dict(H=H,S=S,LE=LE,r=S/max(H,1),p=S/max(LE,1),f=F/max(H,1),b1=b1,b2=b2,rb=b2/max(bw,1),rb1=b1/max(bw,1),t=t,q=t/max(bt[1],1e-6),best=bt[0],n=n1)
