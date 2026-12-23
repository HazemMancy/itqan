"""Muslim repeats a hadith in another chapter under its first number. al-Nawawi explains it in both places,
so the chapter where the hadith itself stands comes first and the chapter of the first number second."""
import bisect,pickle
from lib import *
out,_k=pickle.load(open('/home/claude/w/matn.pkl','rb'))
def muslim_place(B,res,g,P,MC):
    num={h:n for n,v in g.items() for h in v}; hs=[h[0] for h in hadiths('muslim')]; pos={h:i for i,h in enumerate(hs)}
    chap={h:(MC[h] if h in MC else res[num[h]][0]) for h in hs if h in MC or num.get(h) in res}
    seq=[(h,num[h]) for h in hs if h in num]; tails=[];idx=[];prev=[-1]*len(seq)
    for i,(h,n) in enumerate(seq):
        j=bisect.bisect_right(tails,n)
        if j==len(tails): tails.append(n);idx.append(i)
        else: tails[j]=n;idx[j]=i
        prev[i]=idx[j-1] if j else -1
    k=idx[-1]; keep=set()
    while k!=-1: keep.add(seq[k][0]);k=prev[k]
    def near(h,d):
        i=pos[h]+d
        while 0<=i<len(hs):
            if hs[i] in keep and hs[i] in chap: return chap[hs[i]]
            i+=d
    G={}
    for h,n in seq:
        if h in keep or h not in chap or h in MC and h not in(): continue
        a,b=near(h,-1),near(h,1)
        if a is None or b is None or b<a: print('place?',h,n,a,b); continue
        G.setdefault((n,a,b),[]).append(h)
    bt={}
    def words(k):
        if k not in bt: bt[k]=set(toks(' '.join(P[x][1] for x in range(B[k][0],B[k][1]+1))))
        return bt[k]
    def sc(hs,k):
        m={w for h in hs for w in out[h]['m'] if len(w)>3}; return len(m&words(k))/max(1,len(m))
    R={}
    for (n,a,b),v in G.items():
        hm=res[n][0]; s=sc(v,hm); l,k=max((sc(v,k),k) for k in range(a,b+1)); r=[]
        if l>=.25 or a==b and l>=.15: r.append(k)
        if hm not in r and (s>=.3 or not r): r.append(hm)
        for h in v: R[h]=r
    print('muslim in another chapter',len(R),'with both',sum(len(r)>1 for r in R.values()),'changed',sum(r[0]!=chap[h] for h,r in R.items()))
    return R
