import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
from multiprocessing import Pool
out,kn=pickle.load(open('/home/claude/w/matn.pkl','rb'))
import os
DOCS={}
if os.environ.get('DOCS','1')=='1':
    DOCS={h:d for h,d in pickle.load(open('/home/claude/w/docs2.pkl','rb')).items() if d.get('ok',True) and h!=914679 and sum(len(p[1]) for p in d['body'])>=100 and len(d['m'])>=3}
    out.update(DOCS)
CL=re.compile(r"^(?:وال|فال|بال|كال|لل|ال|و|ف)(?=...)")
def st(w):
    w=CL.sub("",w)
    w=re.sub(r"(?:هما|هم|ها|ه|كم|نا|ون|ين|ات)$","",w) if len(w)>=5 else w
    return w
END=re.compile(r" (?:قال ابو عيسي|وفي الباب عن|قال ابو عبد الرحمن|قال ابو داود|قال ابو عبد الله|هذا حديث (?:حسن|غريب|صحيح|لا نعرفه)|قال ابو محمد|سيل ابو محمد|قال مالك|قال يحيي وسمعت|حديث \S+(?: \S+){0,6} حديث (?:حسن|غريب|صحيح)).*$")
def text(o):
    return END.sub("",' '.join(text0(o))).split()
def text0(o):
    # for texts whose split left nothing, the words after the last chain word
    return o['m'] if len(content(o['m']))>=2 else o['n']+o['m']
C={h:[st(w) for w in content(text(o))] for h,o in out.items()}
NDOC=len(C); DF=collections.Counter(w for c in C.values() for w in set(c))
IDF={w:math.log(NDOC/d) for w,d in DF.items()}
WT={h:sum(IDF[w] for w in c) or 1 for h,c in C.items()}
I=sqlite3.connect(D+'isnad-v9.db'); K=collections.defaultdict(list)
for h,p,k in I.execute("select hadith,pos,kamal from link order by hadith,pos"): K[h].append(k)
KS={h:set(v) for h,v in K.items()}
TAIL={h:set(w for w in (o['c'][-6:]+o['n']+o['m'][:10]) if len(w)>2 and w not in STOP and w not in V) for h,o in out.items()}
GEN={'النبي','رجل','ابيه','جده','امه','عمه','عبد الله','','ابي'}
# companions named at the end of the chain or the start of the text: the people al-Mizzi's index is arranged by
_AS=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))[1]
_cn=collections.Counter()
for n,hd,inc,t in _AS:
    x=toks(hd)
    if 'عن' in x:
        y=x[len(x)-x[::-1].index('عن'):]
        if 1<=len(y)<=4 and ' '.join(y) not in('ابيه','جده','امه','عمه','رجل','النبي','ابي'): _cn[' '.join(y)]+=1
_cn={k for k,v in _cn.items() if v>=2 and k not in('عبد الله','محمد','عمرو','سعيد','سعد','زيد','يزيد')}
ALIAS={'بن عمر':'عبد الله بن عمر','بن عباس':'عبد الله بن عباس','بن مسعود':'عبد الله بن مسعود','انس':'انس بن مالك','جابر':'جابر بن عبد الله','ابا هريره':'ابي هريره','ابو هريره':'ابي هريره','ابو سعيد':'ابي سعيد','ابي سعيد الخدري':'ابي سعيد','ابو سعيد الخدري':'ابي سعيد','ابا سعيد الخدري':'ابي سعيد','ابا سعيد':'ابي سعيد','ابو موسي':'ابي موسي','ابا موسي':'ابي موسي','ابي موسي الاشعري':'ابي موسي','عمر':'عمر بن الخطاب','علي':'علي بن ابي طالب','عثمان':'عثمان بن عفان','ابو قتاده':'ابي قتاده','ابو ذر':'ابي ذر','ابا ذر':'ابي ذر','ابو ايوب':'ابي ايوب','حذيفه بن اليمان':'حذيفه','البراء بن عازب':'البراء','عمران':'عمران بن حصين','ابو بكره':'ابي بكره','ابو بكر الصديق':'ابي بكر','ابو بكر':'ابي بكر','جابرا':'جابر بن عبد الله','انسا':'انس بن مالك'}
_cn|=set(ALIAS)|set(ALIAS.values())
def cset(o):
    w=(['']+o['c'][-5:]+o['n']+['|']+o['m'][:16]); r=set(); i=0
    while i<len(w):
        for L in (4,3,2,1):
            k=' '.join(w[i:i+L])
            # "على" is spelt like "علي" once the text is folded: alone it is the Companion only after a word that names a teller
            if k=='علي' and w[i-1] not in('عن','ان','سمعت','وعن','رايت','حدثنا','حدثني','اخبرني','سال','سالت'): continue
            if len(w[i:i+L])==L and k in _cn: r.add(ALIAS.get(k,k)); i+=L-1; break
        i+=1
    return r
CS={h:cset(o) for h,o in out.items()}
# the Companion each hadith is filed under: by al-Mizzi's index, by the Musnad's own arrangement, or as the text names him
_A=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))[0]
ALIAS2={'ابي موسي الاشعري':'ابي موسي','ابو موسي':'ابي موسي','بن مغفل':'عبد الله بن مغفل','سعد بن مالك':'سعد بن ابي وقاص','عبد الله':'','عبد الله بن قيس':'ابي موسي','عمرو':'','ابي سعيد الخدري':'ابي سعيد','ام المومنين':'','عبد الله بن العباس':'عبد الله بن عباس'}
def canon(k):
    k=re.sub(r"^(?:(?:ابيه|جده|جدته|امه|عمه|عمته|خاله|خالته|اخيه|مولاه|ابيهما|النبي) ?)+","",k); k=re.sub(r" (?:ح \d+|\d+|ويقال .*|الانصاري|الجهني|الاسلمي|السلمي)$","",k)
    k=ALIAS.get(k,k); return ALIAS2.get(k,k)
CK={}
def _mz(i):
    t=toks(_AS[i][1].replace('[صلى الله عليه وسلم]',''))
    if 'مسند' in t[:2]: t=t[t.index('مسند')+1:]; t=t[:t.index('عن')] if 'عن' in t else t
    elif 'عن' in t: t=t[len(t)-t[::-1].index('عن'):]
    return canon(' '.join(t))
for h,i in _A.items():
    k=_mz(i)
    if k: CK[h]=k
_cn2={k for k in _cn|set(CK.values()) if len(k.split())>1 or k in('عايشه','حذيفه','ثوبان','البراء','سمره','عايش','بلال','سلمان','ميمونه','حفصه','بريده','صهيب','خباب','جرير')}
for a,b,n in sqlite3.connect(D+'hadith-more-v2.db').execute("select first,last,name_ar from section where book=11"):
    t=toks(n); w=t[1:] if t and t[0]=='ومن' else t
    if not w or w[0] not in('مسند','حديث','تمام','بقيه','حديثا','تتمه'): continue
    s=' '.join(w); s=s.replace('عبد الله بن العباس','عبد الله بن عباس'); c=[k for k in _cn2 if ' '+canon(k)+' ' in ' '+s+' ' or ' '+k+' ' in ' '+s+' ']
    if ',' in n or 'عن ابيه' in s or 'عن جده' in s or not c: continue
    k=canon(min(c,key=lambda k:((' '+s+' ').find(' '+k+' ') if ' '+k+' ' in ' '+s+' ' else (' '+s+' ').find(' '+canon(k)+' '),-len(k))))
    first=[z for z in w[1:3]]
    if ' '.join(w[1:]).find(k.split()[0])>12: continue
    for h in range(a,b+1): CK.setdefault(h,k)
_SAH={k for k in _cn2 if any(' '+k+' ' in ' '+' '.join(toks(n))+' ' for (n,) in sqlite3.connect(D+'hadith-more-v2.db').execute('select distinct name_ar from section where book=11'))}|{'سهل بن سعد','ابي هريره','عبد الله بن عباس','عمر بن الخطاب','سعد بن ابي وقاص','عايشه'}
for h,o in out.items():
    if h not in CK:
        k=canon(' '.join(o['n']))
        if k in _SAH: CK[h]=k
_GW={'بن','ابي','ابو','عبد','الله','ام','بنت','محمد'}
def agree(a,b):
    a,b=CK.get(a),CK.get(b)
    if not a or not b: return None
    if a==b or ' '+a+' ' in ' '+b+' ' or ' '+b+' ' in ' '+a+' ': return True
    return False if {'بن عمر','بن عباس'}&set() or not ((set(a.split())-_GW)&(set(b.split())-_GW)) else (None if len(a.split())>1 and len(b.split())>1 and a.split()[0]!=b.split()[0] else True)
def comp(a,b):
    r=agree(a,b)
    if r is False: return -1
    if r: return 1
    r=comp0(a,b)
    if r!=1:
        if CS[a]&CS[b]: return 1
        s=len(KS.get(a,set())&KS.get(b,set()))
        if s>=3 or (r==0 and s>=2): return 1
    return r
def comp0(a,b):
    x,y=out[a],out[b]; nx=' '.join(x['n']); ny=' '.join(y['n'])
    if x['k'] is not None and x['k']==y['k']: return 1
    if nx==ny and nx not in GEN: return 1
    for p,q in((x,b),(y,a)):   # the companion's name stands in the other's tail
        n=[w for w in p['n'] if w!='بن']
        if len(n)>=2 and ' '.join(p['n']) not in GEN and all(w in TAIL[q] or w in ('ابي','ابو','ابا') for w in n) and any(w in TAIL[q] for w in n): return 1
    if x['k'] is None or y['k'] is None: return 0
    return -1
SG={h:{(c[i],c[i+1]) for i in range(len(c)-1)}|{(c[i],c[i+2]) for i in range(len(c)-2)} for h,c in C.items()}
INV=collections.defaultdict(list)
for h,s in SG.items():
    for t in s: INV[t].append(h)
def pair(x,y):
    c,d=C[x],C[y]
    sm=difflib.SequenceMatcher(None,c,d,autojunk=False); mt=[w for b in sm.get_matching_blocks() for w in c[b.a:b.a+b.size]]
    w=sum(IDF[z] for z in mt)
    sub=sum(min(sum(IDF[z] for z in c[a:b]),sum(IDF[z] for z in d[e:f])) for op,a,b,e,f in sm.get_opcodes() if op=='replace')/WT[x]
    return y,w/WT[x],w/WT[y],comp(x,y),len(mt),len(KS.get(x,set())&KS.get(y,set())),w,sub
def work(x):
    cnt=collections.Counter()
    for t in SG[x]:
        p=INV.get(t)
        if p and len(p)<=600:
            w=1/len(p)**.5
            for y in p:
                if GS is None or y in GS: cnt[y]+=w
    cnt.pop(x,None)
    # texts of the same companion come first where the words are common
    top=[y for y,_ in cnt.most_common(400)]
    top=top[:30]+[y for y in top[30:] if comp(x,y)==1][:30]
    return x,[pair(x,y) for y in top]
def init(g):
    global GS; GS=g
def cross(X,G,procs=4):
    with Pool(procs,init,(G,)) as p: return dict(p.imap_unordered(work,[x for x in X if C[x]],chunksize=100))
def rule(p):
    "a letter for how the pair is confirmed to be one hadith, or None"
    y,cx,cy,co,m,sh,w,sub=p
    if co!=1: return 'o' if m>=5 and cx>=.9 and cy>=.6 and w>=22 and sub<=.08 else None
    if (cx>=.9 and cy>=.7 and sh>=2 and w<19) or (cx>=.95 and cy>=.95 and sub<.01): return 's'
    if w>=60 and m>=12 and ((sh>=2 and cx>=.4 and cy>=.3) or (sh>=3 and cx>=.35 and cy>=.25)): return 'g'
    if w<14: return None
    if m>=3 and cx>=.95 and w>=19: return 'a'
    if m>=5 and cx>=.8: return 'a'
    if m>=4 and cx>=.65 and (cy>=.5 or (w>=35 and (cy>=.35 or m>=8))): return 'b'
    if m>=4 and w>=20 and cy>=.8 and cx>=.35: return 'p'
    if m>=5 and w>=25 and cy>=.7 and cx>=.35 and sub<.15: return 'p'
    if m>=3 and cx>=.7 and sub<.1: return 'p'
    if m>=3 and cx>=.75 and sh>=2: return 'p'
    if sub>.22: return 'z' if cx>=.5 and cy>=.4 else None
    if m>=5 and cx>=.57 and cy>=.5: return 'c'
    if m>=5 and cx>=.5 and cy>=.5: return 'c2'
    if sh>=2 and m>=4 and cx>=.5 and cy>=.3: return 'd'
    if sh>=2 and m>=5 and w>=25 and cx>=.4 and cy>=.4: return 'e'
    return None
if __name__=='__main__':
    A,EN,_=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))
    import random;random.seed(1); X=random.sample(sorted(A),5000)
    R=cross(X,set(A)); t=collections.defaultdict(collections.Counter); ex=collections.defaultdict(list)
    for x,r in R.items():
        for p in r:
            y=p[0]
            if EN[A[x]][1]!=EN[A[y]][1] : continue   # filed under the same chain: a different entry is a different hadith
            k=rule(p); s=A[x]==A[y]; t[k][s]+=1
            if k and not s: ex[k].append((x,y,p))
    for k in t: print(k,dict(t[k]),'precision',round(t[k][True]/sum(t[k].values()),3))
    for k in ('b','c','c2','d'):
        for x,y,p in random.sample(ex[k],min(4,len(ex[k]))): print(k,[round(z,2) for z in p[1:]],out[x]['b'],out[x]['num'],' '.join(out[x]['m'][:22]),'||',out[y]['b'],out[y]['num'],' '.join(out[y]['m'][:22]),'##',EN[A[x]][0],EN[A[y]][0])
