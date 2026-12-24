"links inside one book: Muslim's chapters by the number al-Nawawi prints, the Musnad's own sharh by the page and the chain it prints, 'the like of it' by the narration before"
from sigvia import *; from sigstat import status; import sqlite3
P,R=pickle.load(open(W+'sigvia.pkl','rb')); FP=pickle.load(open(W+'sigfeat.pkl','rb'))[1]
NUM={}
for f in ('hadith-v3','hadith-more-v2'):
    for i,b,n,a in sqlite3.connect(W+'dl/%s.db'%f).execute('select id,book,num,arabic_num from hadith'): NUM[i]=(n,a)
def printed(t):
    r=set()
    for m in re.finditer(r'\[([\d ,،-]+)\]',t): r|={int(x) for x in re.findall(r'\d+',m[1])}
    return r
PR={k:printed(O[k]) for k in K if k[0]=='nawawi6'}
RBX={h:{x[6]:x for x in v} for h,v in RB.items()}
S=[status(x,r,f) for x,r,f in zip(P,R,FP)]
def own(x,s,r):
    h,k,kd,v=x
    if s in 'DV' : return s
    if k[0]=='nawawi6' and h in NUM:
        a=re.match(r'\d+',str(NUM[h][1] or '')); 
        if a and int(a[0]) in PR[k] and out[h]['b']=='muslim': return 'N'
    if k[0]=='rabbani' and kd=='own':
        q=RBX.get(h,{}).get(k[1])
        if q:
            if min(q[1],q[2])>=.6 and q[4]>=.5: return 'P'
            if q[1]>=.8 and q[4]>=.35 or q[4]>=.7: return 'P'
    return s
S1=[own(*z) for z in zip(P,S,R)]
if __name__=='__main__':
    # what a wrong page would score: each hadith against entries of its neighbours on other pages
    import random; random.seed(2); c=collections.Counter()
    E=pickle.load(open(W+'rabcut.pkl','rb'))[1]
    for h,v in RB.items():
        own_=[x for x in P if 0]
    ok={}
    for (h,k,kd,v),s in zip(P,S1):
        if s in 'DVNP': ok.setdefault(h,set()).add(k)
    # the second round: a passage shown to explain y by its own book's place, and y is this hadith
    S2=[]
    for x,s,r in zip(P,S1,R):
        h,k,kd,v=x
        if s in 'v-' and 'ws' in r and r['y'] and (k in ok.get(r['y'],())):
            a,b,cc=r['ws']
            if ((a>=.75 and b>=.35 and cc>=.6) or (a>=.6 and b>=.6 and cc>=.5)) and (r['a'] is True or kd=='text'): s='V'
        S2.append(s)
    t=collections.defaultdict(collections.Counter)
    for x,s in zip(P,S2): t[(x[1][0],x[2])][s]+=1
    for k in sorted(t):
        if t[k]['-']+t[k]['v']>25: print(k,dict(t[k]))
    print(collections.Counter(S2)); pickle.dump(S2,open(W+'sigS.pkl','wb'))
    z=[(round(r['z'],2)) for x,s,r in zip(P,S2,R) if s in 'v-']; print(np.percentile(z,[10,25,50,75,90]))
    H=collections.defaultdict(list)
    for x,s in zip(P,S2): H[x[0]].append(s)
    print('hadiths whose first page is confirmed',sum(v[0] in'DVNP' for v in H.values()),'any',sum(any(z in 'DVNP' for z in v) for v in H.values()))
