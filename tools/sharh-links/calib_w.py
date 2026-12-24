"measures the order-free rule (same Companion, shared rare words) against al-Mizzi's grouping"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
import random
from decide2 import *
SC={h:set(c) for h,c in C.items()}; SW={h:sum(IDF[w] for w in s) or 1 for h,s in SC.items()}
def bag(x,y):
    s=SC[x]&SC[y]; w=sum(IDF[z] for z in s); return w/SW[x],w/SW[y],w,len(s)
if __name__=='__main__':
    random.seed(5); X=random.sample([h for h in sorted(A) if h not in BARE and len(SC[h])>=3],7000)
    R=cross(X,set(A)); rows=[]
    for x,r in R.items():
        for p in r:
            y=p[0]
            if y==x or y in BARE or rule(p) in RANK or agree(x,y) is not True: continue
            rows.append((x,y,*bag(x,y),p[5],p[1],p[2],A[x]==A[y]))
    pickle.dump(rows,open('/home/claude/w/calw.pkl','wb')); print(len(rows),sum(r[-1] for r in rows))
