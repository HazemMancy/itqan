"""Second pass over the hadiths still without a commentary: the same Companion, and the words shared whatever their order
(the first pass compares them in order, so a hadith told with its sentences turned round was missed)."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from decide2 import *
from calib_w import bag,SC
def cands(left,G):
    "for each hadith: the pairs with one Companion"
    R=cross(left,G); D={}
    for x,r in R.items():
        c=[]
        for p in r:
            y=p[0]
            if y==x or y in BARE or agree(x,y) is not True: continue
            if x in A and y in A and A[x]!=A[y] and EN[A[x]][1]==EN[A[y]][1] and p[1]<.8: continue
            a,b,w,m=bag(x,y)
            if w>=16 and m>=3 and min(a,b)>=.25: c.append((y,a,b,w,m,p[1],p[2],p[5],said(x,y)))
        if c: D[x]=c
    return D
# read and refused
NOT={25261,25679,28761,26053,130069,129809,130091,28701}
def pick(x,v):
    "the pairs read by eye in bands (0 wrong of 26, 1 of 30, 0 of 11): how much of both texts is shared, and how much of x the commentary takes up"
    if x in NOT: return None
    v=[c for c in v if out[c[0]]['b']!='fayd' or min(c[1],c[2])>=.42]   # al-Munawi's hadiths are the shortest: a part of a longer one looks like the whole
    ok=[c for c in v if (min(c[1],c[2])>=.35 and c[3]>=20 and (c[8]>=.3 or min(c[1],c[2])>=.5)) or (min(c[1],c[2])>=.28 and c[3]>=25 and c[8]>=.45)]
    return max(ok,key=lambda c:(c[0] not in PL,min(c[1],c[2])+.3*c[8]+min(c[3],60)/200)) if ok else None
if __name__=='__main__':
    D1,D2,D3,R0=pickle.load(open('/home/claude/w/dec.pkl','rb')); D3A=pickle.load(open('/home/claude/w/dec_ref.pkl','rb')); T=pickle.load(open('/home/claude/w/links.pkl','rb'))
    left=[h for h,r in T.items() if not r and h not in BARE and len(SC[h])>=3]; print(len(left),'of',sum(not r for r in T.values()))
    D=cands(left,G); pickle.dump(D,open('/home/claude/w/wide.pkl','wb')); new={}
    for x,v in D.items():
        c=pick(x,v)
        if c and x not in D1 and x not in D2: D1[x]=('w',c[0],c[5],c[6]); new[x]='w'
    from nasai_read import SAME,TEXT
    for M,k in((SAME,'r'),(TEXT,'o')):
        for x,y in M.items():
            if y not in G: print('no commentary of its own',x,y); continue
            if x in D1 or x in D2 or T.get(x): print('linked already',x); continue
            if k=='r' and agree(x,y) is False: print('another Companion?',x,CK.get(x),y,CK.get(y)); continue
            p=pair(x,y); D1[x]=(k,y,p[1],p[2]); D3.pop(x,None); new[x]=k
    # the same hadith told twice: what one is linked to serves the other
    rest=[x for x in left if x not in new]; n=0
    for x,r in cross(rest,set(rest)|set(new)|set(D1)|set(D2)).items():
        c=[(p[1]+p[2],p[0]) for p in r if rule(p) in('a','b','s') and p[0] not in BARE and agree(x,p[0]) is True and (p[0] in D1 or p[0] in D2)]
        if c and x not in new: D2[x]=max(c)[1]; new[x]='2'; n+=1
    def linked(y,k=0): return y in O or y in D1 or y in D2 or (y in D3A and k<12 and linked(D3A[y],k+1))
    b=len(D3)
    for x,y in D3A.items():
        if x not in D3 and x not in D1 and x not in D2 and linked(y): D3[x]=y; new[x]='ref'
    pickle.dump((D1,D2,D3,R0),open('/home/claude/w/dec.pkl','wb')); pickle.dump(new,open('/home/claude/w/wide_new.pkl','wb'))
    print(collections.Counter((out[x]['b'],k) for x,k in new.items()))
