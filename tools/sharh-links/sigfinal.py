import os; os.environ.update(ET='etext_all',SG='sig_all')
import sigfind2
from sigfind2 import *
import sigsame
from sigsame import Z
# whose passage is it: the number in its own book
for p in('irshad','raslan','badhl','zurqani'):
    for h,(i,j,s) in pickle.load(open(W+p+'.pkl','rb'))[2].items():
        if s>.6: MEM[(p,i*10)].add(h)
for h in pickle.load(open(W+'suy.pkl','rb')): MEM[('suyuti',h)].add(h)
def owner(h,k):
    "the hadith of this passage that is this hadith, by wording"
    r=[]
    for y in MEM[k]:
        if y!=h and y in PH and len(CC[y])>=2:
            c=sahabi.same(h,y); r.append((Z(h,y),c,y))
    r.sort(key=lambda x:-(x[0]+(1.5 if x[1] is True else 0))); return r[0] if r else None
def j1(a):
    h,k=a; return owner(h,k) if h in PH and len(CC[h])>=2 else None
def j2(a):
    h,q=a; return (h,q,owner(h,q[1]))
if __name__=='__main__':
    I=[i for i,s in enumerate(S2) if s=='-']; kd=[P[i][2] for i in I]
    with mp.Pool(4) as p:
        A=p.map(j1,[(P[i][0],P[i][1]) for i in I],chunksize=50)
        J=[(h,q) for h in weak+none for q in F.get(h,())[:14] if q[0]>-.8]; print(len(I),len(J))
        B=p.map(j2,J,chunksize=100)
    ok=0; S3=list(S2)
    for i,a in zip(I,A):
        if a and a[0]>.6 and (a[1] is True or P[i][2]=='text'): S3[i]='W'
    print(collections.Counter(S3)); cand=collections.defaultdict(list)
    for h,q,o in B: cand[h].append((q,o))
    pickle.dump((S3,dict(zip(I,A)),dict(cand)),open(W+'sigfinal.pkl','wb'))
    H=collections.defaultdict(list)
    for x,s in zip(P,S3): H[x[0]].append(s)
    wk=[h for h in weak if all(s=='-' for s in H[h])]; print('still unshown',len(wk))
    for n,l in(('weak',wk),('none',none)):
        c=collections.Counter()
        for h in l:
            g='z nothing'
            for q,o in cand.get(h,()):
                if o and o[0]>.6 and o[1] is True: g='1 same'; break
                if o and o[0]>.6 and q[0]>0: g='2 text'
                elif g[0]=='z' and q[0]>1 and o and o[1] is True: g='3 same comp, wording apart'
                elif g[0]=='z' and q[0]>1: g='4 fits, other'
            c[g,out[h]['b']]+=1
        for a in sorted(c.items()): print(n,a)
