"hadiths whose own commentary is under 200 letters or is only a whole-chapter comment: weak targets for a cross link"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from ents import *
X,L=pk('ents'); best=collections.Counter()
for h,v in L.items():
    for s,k,kd in v: best[h]=max(best[h],0 if kd=='bab' else sum(len(p[1]) for p in X[(s,k)][1]))
big={(s,k) for (s,k),e in X.items() if s in('raslan','badhl','fayd','mirqat') and sum(len(p[1]) for p in e[1])>45000}
print('too long',[(s,k,X[(s,k)][0]) for s,k in big])
for b,k in V4.items():
    s=sqlite3.connect(D+'sharh-%s.db'%k)
    ln=dict(s.execute("select hadith,length(body) from entry"))
    for h,n in ln.items(): best[h]=max(best[h],n)
    if b!='nawawi':
        for h,e in s.execute("select hadith,entry from variant"): best[h]=max(best[h],ln[e])
P={h for h,n in best.items() if n<200}; print(len(P),'poor of',len(best))
pickle.dump(P,open(W+'poor.pkl','wb')); pickle.dump(big,open(W+'big.pkl','wb'))
