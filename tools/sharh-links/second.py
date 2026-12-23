"""The second check, made to fail differently from the first (sig*.py): no weights by rarity, no stems, nothing learnt. Plain words in their order.
 same/ref/text rows: is the hadith the passage stands on the one, of all hadiths, that this text runs along best? and is the Companion the same?
 own/part/bab rows: do the passage's own words carry this text, and its chain, more than they carry the hadiths standing beside it?"""
import sys; sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *; import sahabi, difflib, multiprocessing as mp
W='/home/claude/w/'
HO={'صلي','عليه','وسلم','الله','رسول','النبي','رضي','عنه','عنها','عنهما','قال','قالت','ان','انه','انها','و','ثم','عز','وجل','نبي'}
def words(h):
    o=out[h]; t=text(o) if len(o['m'])>=3 else o['n']+o['m']; return [re.sub('^ابن$','بن',w) for w in t if w not in HO]
MW={h:words(h) for h in out}
def grams(w,n): return {tuple(w[i:i+n]) for i in range(len(w)-n+1)}
IX=collections.defaultdict(list)
for h,w in MW.items():
    for g in grams(w,2): IX[g].append(h)
def al(a,b):
    "share of the shorter text that runs along in the other, in runs of two words or more; the longest run; share of each"
    sm=difflib.SequenceMatcher(None,a,b,autojunk=False); bl=[x.size for x in sm.get_matching_blocks() if x.size>1]
    s=sum(bl); return s/max(1,min(len(a),len(b))),max(bl,default=0),s/max(1,len(a)),s/max(1,len(b))
def sc(r): return r[0]*.4+r[2]*.4+min(r[1],8)/8*.2
T=pickle.load(open(W+'links.pkl','rb')); O=pickle.load(open(W+'etext_all.pkl','rb'))
SR={(h,s_,e):(y,a) for h,i,k,s_,e,v,y,a in pickle.load(open(W+'sahabi.pkl','rb'))}
def rivals(h,n=12):
    c=collections.Counter()
    for g in grams(MW[h],2):
        l=IX[g]
        if len(l)<1500: 
            for x in l: c[x]+=1
    c.pop(h,None); return [x for x,_ in c.most_common(n*3)]
_P={}
def pw(k):
    if k not in _P:
        t=toks(O[k]) if k in O else []; t=[re.sub('^ابن$','بن',w) for w in t if w not in HO]; _P[k]=(set(t),grams(t,2),grams(t,3))
    return _P[k]
def cov(h,k):
    "how much of the text, and of its chain, stands in the passage"
    w=MW[h]; o=out[h]; one,two,three=pw(k); g=grams(w,2); ch=[x for x in o['c']+o['n'] if x not in V and x not in HO and len(x)>2 and x not in('حدثنا','اخبرنا','حدثني','اخبرني','عن','سمعت','انبانا')]
    return (sum(x in one for x in w)/max(1,len(w)), sum(x in two for x in g)/max(1,len(g)), sum(x in one for x in ch)/max(1,len(ch)) if ch else None,len(w))
def job(a):
    h,i,x=a; kd,s,e,v=x; k=(s,e); r={'cov':cov(h,k)}
    if kd in('same','ref','text'):
        y=v if v in out else SR.get((h,s,e),(None,))[0]
        if y is None and s not in('rabbani',) and e in out: y=e
        r['y']=y
        if y in out and y!=h:
            r['al']=al(MW[h],MW[y]); r['comp']=sahabi.same(h,y); b=(sc(r['al']),y); best=(0,None)
            if kd!='ref':
                for q in rivals(h):
                    if q==y: continue
                    z=sc(al(MW[h],MW[q]))
                    if z>best[0]: best=(z,q)
                r['riv']=best+((al(MW[y],MW[best[1]]),) if best[1] else (None,))
    else:
        bk=out[h]['b']; N=[]
        for q in range(h-5,h+6):
            if q!=h and q in out and out[q]['b']==bk and not any((z[1],z[2])==k for z in T.get(q,())): N.append((cov(q,k)[1],q,cov(q,k)))
        r['nb']=max(N,default=None)
    return h,i,x,r
if __name__=='__main__':
    J=[(h,i,x) for h,r in T.items() for i,x in enumerate(r)]; J.sort(key=lambda a:(a[2][1],a[2][2]))
    with mp.Pool(4) as p: R=p.map(job,J,chunksize=120)
    pickle.dump(R,open(W+'second.pkl','wb')); print(len(R))
