import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross import *
A,EN,_=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))
O=pickle.load(open('/home/claude/w/own.pkl','rb')); G=set(O)
PREF={'bukhari':0,'muslim':1,'abudawud':2,'tirmidhi':3,'ibnmajah':5,'malik':4,'nasai':6,'nawawi':7}
def tier(y,cx,cy,co,m,nx):
    "how sure it is that y is the same hadith; None if not"
    if co==1:
        if m>=5 and cx>=.85: return 'a'
        if m>=5 and cx>=.7: return 'b'
        if m>=6 and cx>=.6 and cy>=.6: return 'b'
        if m>=3 and cx>=.99 and cy>=.75: return 'b'
    return None
def best(x,cands):
    "cands: (tier, y, cx, cy)"
    return min(cands,key=lambda c:(c[0],-round(c[2]*.6+c[3]*.4,1),PREF[out[c[1]]['b']]))
def decide(X,R,G):
    ea=collections.defaultdict(list)
    for h,i in A.items():
        if h in G: ea[i].append(h)
    D={}
    for x in X:
        c=[]; r=R.get(x,[]); sims={y[0]:y for y in r}
        for y,cx,cy,co,m in r:
            if y not in G: continue
            t=tier(y,cx,cy,co,m,len(C[x]))
            if t: c.append((t,y,cx,cy))
        if x in A:
            for y in ea.get(A[x],()):
                if y!=x:
                    s=sims.get(y); 
                    if s: cx,cy=s[1],s[2]
                    else: m=lcs(C[x],C[y]); cx,cy=m/max(1,len(C[x])),m/max(1,len(C[y]))
                    c.append(('t',y,cx,cy) if not(cx>=.7) else ('a',y,cx,cy))
        if c: D[x]=best(x,c)
    return D
if __name__=='__main__':
    X=[h for h in out if h not in G and out[h]['b'] not in('ahmad',)]
    R=cross(X,G); D1=decide(X,R,G)
    # a second step only through a text that is the same hadith nearly word for word in the same or another book
    G2=set(D1); R2=cross([x for x in X if x not in D1],G2); D2={}
    for x,r in R2.items():
        c=[(cx+cy,y) for y,cx,cy,co,m in r if co==1 and m>=5 and cx>=.8 and cy>=.8]
        if x in A: c+= [(1.5,y) for y in D1 if A.get(y)==A[x]]
        if c: D2[x]=max(c)[1]
    pickle.dump((D1,D2),open('/home/claude/w/dec_small.pkl','wb'))
    for b in ('bukhari','muslim','abudawud','tirmidhi','nasai','ibnmajah','malik','qudsi','dehlawi','darimi'):
        xs=[x for x in X if out[x]['b']==b]; print(b,len(xs),collections.Counter(D1[x][0] if x in D1 else ('2' if x in D2 else ('empty' if len(C[x])<3 else 'none')) for x in xs))
