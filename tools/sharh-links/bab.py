"""Muslim: the chapters of al-Nawawi's commentary matched to the numbers of the edition, by the wording they repeat."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
from align import paras
from link import chain
out,kn=pickle.load(open('/home/claude/w/matn.pkl','rb'))
H=hadiths('muslim'); g=collections.OrderedDict()
for h in H:
    m=re.match(r'\d+',h[2] or '')
    if m: g.setdefault(int(m.group()),[]).append(h[0])
nums=sorted(g)
def grams(ws,n=3): return {tuple(ws[i:i+n]) for i in range(len(ws)-n+1)}
mg={n:set().union(*[grams(out[x]['m']) for x in g[n]]) for n in nums}
df=collections.Counter(t for v in mg.values() for t in v)
key=sys.argv[1] if len(sys.argv)>1 else 'nawawi'
P=paras(key); bl=[]
for i,o in enumerate(P):
    t=norm(o[1])
    if not bl or (o[0]>=1 and re.match(r'^(باب|كتاب)',t)): bl.append([i,i])
    bl[-1][1]=i
# a heading cut in two lines: "باب ..." then the rest in the next paragraph; short blocks (a book title) join the next
B=[]
for a,b in bl:
    if B and sum(len(P[x][1]) for x in range(*B[-1]) )+len(P[B[-1][1]][1])<150: B[-1][1]=b
    else: B.append([a,b])
print('chapters',len(B))
bt=[toks(" ".join(P[x][1] for x in range(a,b+1))) for a,b in B]; bg=[grams(w) for w in bt]
marks=[[P[x][4] for x in range(a,b+1) if P[x][4]] for a,b in B]
inv=collections.defaultdict(list)
for k,s in enumerate(bg):
    for t in s: inv[t].append(k)
pairs=[]; ev={}
for x,n in enumerate(nums):
    sc=collections.Counter(); 
    for t in mg[n]:
        c=sum(w not in STOP for w in t)
        if c>=2 and df[t]<=6:
            for k in inv.get(t,()): sc[k]+=1.0/len(inv[t])**.5
    for k,ms in enumerate(marks):
        if n in ms: sc[k]+=6
    for k,v in sc.most_common(6): pairs.append((x,k,min(v,12))); ev[(n,k)]=v
# non-decreasing chain: several numbers may share a chapter
import itertools
best={}
tree=[(0,None)]*(len(B)+2)
nodes=[]
def q(k):
    r=(0,None)
    while k>0:
        if tree[k][0]>r[0]: r=tree[k]
        k-=k&-k
    return r
for x,gr in itertools.groupby(sorted(pairs),key=lambda p:p[0]):
    made=[]
    for _,k,w in gr: r=q(k+1); made.append((r[0]+w,r[1],x,k))
    for m in made:
        nodes.append(m);k=m[3]+1
        while k<len(tree):
            if m[0]>tree[k][0]: tree[k]=(m[0],len(nodes)-1)
            k+=k&-k
e=max(range(len(nodes)),key=lambda i:nodes[i][0]); L={}
while e is not None: L[nums[nodes[e][2]]]=nodes[e][3]; e=nodes[e][1]
have=v4have('muslim'); direct={r[0] for r in sqlite3.connect(D+'sharh-nawawi-v4.db').execute('select hadith from entry')}
res={}
for x,n in enumerate(nums):
    if n in L:
        k=L[n]; good=[t for t in mg[n]&bg[k] if sum(w not in STOP for w in t)>=2 and df[t]<=6]
        if n in marks[k] or len(good)>=2: res[n]=(k,'m' if n in marks[k] else 'w',len(good)); continue
    lo=next((nums[y] for y in range(x-1,-1,-1) if nums[y] in L),None); hi=next((nums[y] for y in range(x+1,len(nums)) if nums[y] in L),None)
    if lo and hi and L[lo]==L[hi]: res[n]=(L[lo],'p',0)
print('numbers',len(nums),collections.Counter(v[1] for v in res.values()),'left',len(nums)-len(res))
no=[n for n in nums if not set(g[n])&direct]
print('without own entry',len(no),collections.Counter(res[n][1] if n in res else '-' for n in no))
print('left',[(n,L.get(n),' '.join(out[g[n][0]]['m'][:9])) for n in no if n not in res][:60])
hid=[h for n in nums if n in res or set(g[n])&direct for h in g[n]]; print('hadiths covered',len(set(hid)|have),'/',len(H))
pickle.dump((P,B,res,g,L),open('/home/claude/w/bab_%s.pkl'%key,'wb'))
