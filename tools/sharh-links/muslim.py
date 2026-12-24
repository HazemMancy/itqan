import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
out,kn=pickle.load(open('/home/claude/w/matn.pkl','rb'))
H=hadiths('muslim'); s=sqlite3.connect(D+'sharh-nawawi-v4.db')
E=[(h,int(n) if n else None,l,b) for h,n,l,b in s.execute("select hadith,num,lead,body from entry order by hadith")]
an={h[0]:base_ for h in H for base_ in [int(re.match(r'\d+',h[2]).group()) if h[2] else None]}
g=collections.defaultdict(list)
for h in H:
    if an[h[0]]: g[an[h[0]]].append(h[0])
have=v4have('muslim'); direct={e[0] for e in E}
nohave=[n for n,v in g.items() if not set(v)&direct]
def grams(ws,n): return {tuple(ws[i:i+n]) for i in range(len(ws)-n+1)}
mg={n:set().union(*[grams(out[x]['m'],3) for x in v]) for n,v in g.items()}
df=collections.Counter(t for v in mg.values() for t in v)
ent=[]
for h,n,l,b in E:
    ws=toks(b); ent.append((h,an[h],grams(ws,3),b))
eb=[e[1] or 0 for e in ent]
res={}
for n in nohave:
    k=bisect.bisect_right(sorted(eb),n); best=None
    for e in [x for x in ent if x[1] and n-15<=x[1]<=n+4]:
        hit=[t for t in mg[n]&e[2] if any(w not in STOP for w in t)]
        good=[t for t in hit if sum(w not in STOP for w in t)>=2 and df[t]<=6]
        sc=len(good)
        if best is None or sc>best[0]: best=(sc,len(hit),e[0],e[1],good[:4])
    res[n]=best
c=collections.Counter(min(9,(r[0] if r else -1)) for r in res.values())
print('numbers w/o own entry',len(nohave),sorted(c.items()))
import random;random.seed(4)
for lo,hi in((1,1),(2,2),(3,4)):
    ks=[n for n in nohave if res[n] and lo<=res[n][0]<=hi]
    for n in random.sample(ks,5): print(lo,n,'->',res[n][3],[' '.join(t) for t in res[n][4]],'|',' '.join(out[g[n][0]]['m'][:25]))
print([ (n,' '.join(out[g[n][0]]['m'][:12])) for n in nohave if not res[n] or res[n][0]==0][:25])
pickle.dump((res,dict(g),an),open('/home/claude/w/muslim.pkl','wb'))
