"""A last look at what is still without a commentary: same Companion, the same man telling it from him, and shared words."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from decide2 import *
from calib_w import bag,SC
import collections
from cross2 import agree
def tl(h,n=9):
    c=[w for w in out[h]['c'] if w not in('عن','قال','حدثنا','اخبرنا','حدثني','سمعت','انه','بن','ابن','ابي','ابو','يقول','النبي','رسول','الله','سمع','ان','عبد','ثنا','انا','يحدث','قالا','يعني','اخبره','اخبرني','حدثه','ابيه')]
    return set(c[-n:])
if __name__=='__main__':
    T=pickle.load(open('/home/claude/w/links.pkl','rb')); none=[h for h,r in T.items() if not r and h not in BARE and len(SC[h])>=2]
    src=[h for h in out if h not in none and h not in BARE and T.get(h,1)]
    inv=collections.defaultdict(list)
    for h in src:
        for w in SC[h]: inv[w].append(h)
    R={}
    for x in none:
        c=collections.Counter()
        for w in sorted(SC[x],key=lambda w:-IDF[w])[:12]:
            if len(inv[w])<9000:
                for z in inv[w]: c[z]+=IDF[w]
        best=[]
        for z,_ in c.most_common(80):
            a,b,w,n=bag(x,z); m=min(a,b); s=len(tl(x)&tl(z))
            if n<2 or w<9: continue
            if agree(x,z) is not True: continue
            best.append((a+b+.15*min(s,4),a,b,round(w),n,s,z))
        if best: R[x]=sorted(best,reverse=True)[:4]
    from nopair import NO; from wide import NOT; from nopair import TAILNO
    def ok(a,b,w,n,s):
        "bands read by eye: 22 of 22, 9 of 9, 16 of 16 and 14 of 14 right"
        m=min(a,b)
        return (m>=.35 and s>=1) or m>=.5 or (a>=.6 and s>=2 and w>=14 and n>=3) or (a>=.4 and s>=3 and w>=14 and n>=4)
    N={}
    for x,l in R.items():
        if x in NOT: continue
        for _,a,b,w,n,s,z in l:
            if not ok(a,b,w,n,s) or (x,z) in NO or (x,z) in TAILNO: continue
            r=[t for t in T.get(z,[]) if t[0]!='none']
            v=(r[0][3] if r and r[0][0]!='own' and r[0][0]!='bab' else z)
            if r and r[0][0] in('same','ref','text') and not v: # a pack of its own (Mirqat, Fayd, Nayl): the text there is z's
                e=r[0][2] if r[0][1] in('mirqat','fayd','nayl') else 0
                if not e or e not in SC or bag(x,e)[0]<.4: continue
            elif v and v!=z and (x,v) not in NO and bag(x,v)[0]<.4: continue
            elif not v or (x,v) in NO: continue
            N[x]=(z,v,round(a,2),round(b,2),w,n,s); break
    pickle.dump((R,N),open('/home/claude/w/tail.pkl','wb')); print(len(none),len(R),len(N),collections.Counter(out[x]['b'] for x in N))
