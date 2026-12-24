"Collects every confirmed own-book link: {hadith: [(source, how)]}"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *; import pickle
W='/home/claude/w/'
def own():
    O=collections.defaultdict(list)
    for b,k in V4.items():
        s=sqlite3.connect(D+'sharh-%s.db'%k)
        for (h,) in s.execute("select hadith from entry"): O[h].append((k,'own'))
        if b!='nawawi':
            for (h,) in s.execute("select hadith from variant"): O[h].append((k,'variant'))
    for k,b in (('irshad','bukhari'),('raslan','abudawud'),('badhl','abudawud'),('zurqani','malik')):
        E,S_,R=pickle.load(open(W+k+'.pkl','rb')); H=hadiths(b)
        for j in R: O[H[j][0]].append((k,'own'))
    from align import ok
    for h in pickle.load(open(W+'suy.pkl','rb')): O[h].append(('suyuti','own'))
    P,R=pickle.load(open(W+'al_tuhfa.pkl','rb')); H=hadiths('tirmidhi')
    for j,r in R.items():
        if ok(r): O[H[j][0]].append(('tuhfa6','own'))
    TR=pickle.load(open(W+'tuh_rest.pkl','rb')); blk=sorted((r[0],r[1]) for r in R.values()); X={}
    for h,(a,b,k,hit) in TR.items():
        if k=='number': X[h]=(a,b); O[h].append(('tuhfa6','own')); continue
        if sum(x[1] for x in hit)<2: continue
        c=[x[0] for x in hit if x[1]>=3] or [x[0] for x in hit]; p=min(c)
        e=next((q[1] for q in blk if q[0]<=p<=q[1]),None)
        if e is not None: X[h]=(p,e); O[h].append(('tuhfa6','part'))
    pickle.dump(X,open(W+'tuh_x.pkl','wb'))
    import json
    for h,(k,i) in json.load(open(W+'scripts/man_own.json')).items(): O[int(h)].append((k,'own'))
    for h in (33428,34153): O[h].append(('sindimajah6','own'))
    TX={22168:(27652,27655),23214:(37468,37473),23402:(39184,39189),23231:(37565,37567),23227:(37576,37588),23228:(37576,37588),23229:(37589,37592)}
    X.update(TX); pickle.dump(X,open(W+'tuh_x.pkl','wb'))
    for h in TX: O[h].append(('tuhfa6','part'))
    P,B,res,g,L=pickle.load(open(W+'bab_nawawi.pkl','rb'))
    for n,r in res.items():
        for h in g[n]: O[h].append(('nawawi6','bab-'+r[1]))
    from muslim_ch import CH
    num={h:n for n,v in g.items() for h in v}; prev=None; MC={}
    for h in hadiths('muslim'):
        h=h[0]; n=num.get(h)
        if h in CH: MC[h]=prev=CH[h]
        elif n in res: prev=res[n][0]
        elif n is None and prev is not None and h not in O: MC[h]=prev     # a tie-chain row that belongs to the number before it
    pickle.dump(MC,open(W+'muslim_ch.pkl','wb'))
    for h in MC: O[h].append(('nawawi6','bab-e'))
    return O
if __name__=='__main__':
    O=own()
    for b in ['bukhari','muslim','abudawud','tirmidhi','nasai','ibnmajah','malik']:
        H=hadiths(b); print(b,len(H),'own now',sum(h[0] in O for h in H),'left',sum(h[0] not in O for h in H))
    pickle.dump(dict(O),open(W+'own.pkl','wb'))  # NOCOM: ents.py then leaves out rows with no comment
