"""Which Companion tells each hadith, worked out strictly, and which links join two Companions or leave one unknown.
Evidence, strongest first: al-Mizzi's index (the entry the hadith is filed under), the Musnad's own sections, the name at the end of the chain,
'X son of Y, from his father', and a narrator of the chain whom al-Mizzi calls a Companion."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from decide2 import *
import cross2
MZ={}
for h,i in cross2._A.items():
    k=cross2._mz(i)
    if k: MZ[h]=k
sec={h:k for h,k in cross2.CK.items() if out[h]['b']=='ahmad' and h not in MZ}
KN={};KC=set()
for i,n,t in I.execute("select id,name,text from kamal"):
    KN[i]=' '.join(toks(n.split('،')[0]))
    t0=t; t=t[:260]
    if re.search(r'له صحبة|لها صحبة|له ولأبيه صحبة|صاحب (?:رسول الله|النبي)|زوج النبي|روى عن: ?(?:النبي|رسول الله)|روت عن: ?(?:النبي|رسول الله)|أمير المؤمنين|خادم رسول الله|شهد بدرا|صحابي',t): KC.add(i)
FATH=re.compile(r'(\S+(?: \S+)?) بن (عبد \S+(?: بن \S+){0,2}|ابي \S+|\S+(?: بن \S+){0,2}) عن ابيه(?: عن جده)?$')
FA={'سالم':'عبد الله بن عمر','سالم بن عبد الله':'عبد الله بن عمر','عامر بن سعد':'سعد بن ابي وقاص','مصعب بن سعد':'سعد بن ابي وقاص','محمد بن سعد':'سعد بن ابي وقاص','ابي برده':'ابي موسي','عروه':'الزبير بن العوام','طاوس':None}
def names(h):
    "the set of Companions the hadith can be told from, and how it is known"
    if h in MZ: return {MZ[h]},'mizzi'
    if h in sec: return {sec[h]},'musnad'
    o=out[h]; n=canon(' '.join(o['n']))
    if h>=900000:   # al-Tabrizi, al-Suyuti and Ibn Taymiyya name the Companion before the text
        if o['n'][:1]==['وعنه'] or not n:
            m=re.search(r'وعنه.{0,6}(?:أي|اي):? ?(?:عن )?([^()،.]{3,40})',DOCS[h]['body'][0][1][:200]); n=canon(' '.join(toks(m.group(1)))) if m else ''
        n=re.sub('^(?:امير المومنين|ام المومنين) ','',n)
        return ({n},'name') if n else (set(),'?')
    if n and n not in cross2.GEN and (n in cross2._cn2 or n in cross2._SAH): return {n},'name'
    s=' '.join(o['c'][-9:]+o['n'])
    m=re.search(r'(?:^| )عن (?:ابيه|ابي)$',s)
    if s.endswith('ابيه'):
        t=s[:-5].split(' عن ')[-1] if False else s
        m=re.search(r'(?:عن |حدثني |حدثنا |سمعت |اخبرني |اخبرنا |ان |^)((?:\S+ ){1,6})عن ابيه$',s)
        if m:
            x=m.group(1).strip()
            if x in FA and FA[x]: return {FA[x]},'father'
            if ' بن ' in x: 
                y=canon(x.split(' بن ',1)[1]); return {y},'father'
    k=[a for a in K.get(h,[]) if a in KC]
    if k: return {canon(KN[a]) for a in k},'chain'
    c={c for c in cross2.CS[h] if c not in('علي بن ابي طالب','عبد الرحمن') or re.search(r'(?:عن|ان|سمعت|قال|حدثنا|حدثني|اخبرني) علي(?: |$)',' '.join(o['c'][-6:]+o['n']+o['m'][:8]))}
    return (c,'words') if c else (set(),'?')
LONG=[('عايشه','عايشه'),('ابي هريره','ابي هريره'),('ابو هريره','ابي هريره'),('ام سلمه','ام سلمه'),('ام حبيبه','ام حبيبه'),('رمله بنت ابي سفيان','ام حبيبه'),('هند بنت ابي اميه','ام سلمه'),('حفصه','حفصه'),('ميمونه','ميمونه'),('جويريه','جويريه'),('صفيه بنت حيي','صفيه'),
 ('مسعود وقد','عبد الله بن مسعود'),('عبد الله بن مسعود','عبد الله بن مسعود'),('سعد بن مالك بن سنان','ابي سعيد'),('ابي سعيد الخدري','ابي سعيد'),('سعد بن ابي وقاص','سعد بن ابي وقاص'),('عبد الله بن قيس بن سليم','ابي موسي'),('ابي موسي','ابي موسي'),
 ('عبد الله بن عباس','عبد الله بن عباس'),('عبد الله بن عمرو','عبد الله بن عمرو'),('عبد الله بن عمر','عبد الله بن عمر'),('جابر بن عبد الله','جابر بن عبد الله'),('جابر بن سمره','جابر بن سمره'),('انس بن مالك','انس بن مالك'),('علي بن ابي طالب','علي بن ابي طالب'),
 ('عمر بن الخطاب','عمر بن الخطاب'),('عثمان بن عفان','عثمان بن عفان'),('المغيره','المغيره بن شعبه'),('حذيفه بن اسيد','حذيفه بن اسيد'),('حذيفه','حذيفه'),('البراء','البراء'),('ابي قتاده','ابي قتاده'),('ابو قتاده','ابي قتاده'),('ابو ذر','ابي ذر'),('ابي ذر','ابي ذر'),
 ('زيد بن خالد','زيد بن خالد'),('زيد بن ارقم','زيد بن ارقم'),('زيد بن ثابت','زيد بن ثابت'),('سمره بن جندب','سمره'),('سهل بن سعد','سهل بن سعد'),('عباده بن الصامت','عباده بن الصامت'),('عمران بن حصين','عمران بن حصين'),('معاويه بن ابي سفيان','معاويه'),
 ('اسامه بن زيد','اسامه بن زيد'),('ابي بن كعب','ابي بن كعب'),('كعب بن عجره','كعب بن عجره'),('كعب بن مالك','كعب بن مالك'),('عقبه بن عامر','عقبه بن عامر'),('ابي امامه','ابي امامه'),('صدي بن عجلان','ابي امامه'),('ابي الدرداء','ابي الدرداء'),('ابو الدرداء','ابي الدرداء'),('عويمر','ابي الدرداء'),
 ('ابي ايوب','ابي ايوب'),('خالد بن زيد بن كليب','ابي ايوب'),('ابي بكره','ابي بكره'),('نفيع بن الحارث','ابي بكره'),('ابي مسعود','ابي مسعود'),('عقبه بن عمرو','ابي مسعود'),('سلمه بن الاكوع','سلمه بن الاكوع'),('سلمه بن عمرو بن الاكوع','سلمه بن الاكوع'),('اسماء بنت ابي بكر','اسماء'),('ابي رافع','ابي رافع')]
EX={'سعد':'سعد بن ابي وقاص','عمر':'عمر بن الخطاب','علي':'علي بن ابي طالب','ابي بكر الصديق':'ابي بكر','سمره':'سمره','معاويه':'معاويه','بن عمر':'عبد الله بن عمر','بن عباس':'عبد الله بن عباس','بن مسعود':'عبد الله بن مسعود','ابي طلحه الانصاري':'ابي طلحه'}
def cn(k):
    k=canon(k)
    if k in EX: return EX[k]
    for a,b in LONG:
        if (' '+k+' ').startswith(' '+a+' '): return b
    return k
GW={'بن','ابي','ابو','عبد','الله','ام','بنت','محمد','الرحمن','عمرو','سعد','سعيد','زيد'}
def eq(a,b):
    if a==b: return True
    x,y=a.split(),b.split()
    if len(x)>1 and len(y)>1 and (x[:3+(x[0]=='عبد')]==y[:3+(y[0]=='عبد')] or ' '+' '.join(x)+' ' in ' '+' '.join(y)+' ' or ' '+' '.join(y)+' ' in ' '+' '.join(x)+' '): return a not in('عبد الله','ابي عبد الله') and b not in('عبد الله',)
    return False
VAR=collections.defaultdict(set)
def _var():
    for z in set(cross2._cn)|set(MZ.values())|set(sec.values()): VAR[cn(z)].add(z)
    for z in list(VAR): VAR[z].add(z)
AMB={'علي','سعد','عمر','عمرو','زيد','سهل','جابر','انس','اسماء','معاذ','بلال','سلمه','طلحه','جرير','اسامه','عثمان','عبد الله','سمره'}
BEF=r'(?:عن|قال|قالت|ان|سمعت|سمع|حدثنا|حدثني|اخبرني|اخبرنا|سال|سالت|يحدث|علي|كان|لقيت|مع|حدثه|اخبره|سالنا|قلت|راي|رايت|يا|اتيت|بعث|لقول)'
def near(h): return ' '+' '.join(out[h]['c'][-14:]+out[h]['n']+out[h]['m'][:45])+' '
def told(a,y):
    "Companion a stands by name in the chain's end or the opening of text y"
    w=near(y) if y<900000 else ' '+' '.join(out[y]['c']+out[y]['n']+out[y]['m'][:12])+' '
    for z in VAR[a]:
        if z in AMB:
            if re.search(' '+BEF+' '+z+' (?!بن )',w): return True
        elif ' '+z+' ' in w: return True
    return False
STR=('mizzi','musnad','name','father')
def same(x,y):
    "True, False or None (not established)"
    if not VAR: _var()
    (a,p),(b,q)=N(x),N(y)
    if any(i in b for i in a) and (len(a)==1 or len(b)==1): return True
    if p in STR and any(told(i,y) for i in a): return True
    if q in STR and any(told(i,x) for i in b): return True
    if a and b and any(eq(i,j) for i in a for j in b): return True if p in STR or q in STR or min(len(a),len(b))==1 else None
    if p in STR and q in STR: return False
    # neither named surely: the last man of both chains, with the man before him
    s,t=(out[h]['c']+out[h]['n'] for h in (x,y))
    if y<900000 and len(s)>4 and s[-4:]==t[-4:]: return True
    return None
_N={}
def N(h):
    if h not in _N:
        a,p=names(h); _N[h]=({cn(k) for k in a},p)
    return _N[h]
if __name__=='__main__':
    T=pickle.load(open('/home/claude/w/links.pkl','rb')); c=collections.Counter(); L=[]
    from ents import pk; from nopair import REP
    X_,L_=pk('ents'); D1,D2,D3,_=pk('dec'); TL=pk('tail')[1]
    def src(h,s,e):
        "the very hadith of the commentary's chapter that the link was made on"
        for x in (h,TL[h][0] if h in TL else None):
            n=0
            while x in D2 and x not in D1 and n<20: x=D2[x]; n+=1
            if x in D1 and D1[x][1] in out: return D1[x][1]
            if x in REP and REP[x][1] in out: return REP[x][1]
        return e if e in out else None
    for h,r in T.items():
        for i,(k,s,e,v) in enumerate(r):
            if k not in('same','ref','text'): continue
            y=v if v in out else src(h,s,e)
            a=same(h,y) if y else 'x'
            c[(k,a)]+=1; L.append((h,i,k,s,e,v,y,a))
    print(c); print(collections.Counter(p for p in (N(l[0])[1] for l in L)))
    pickle.dump(L,open('/home/claude/w/sahabi.pkl','wb'))
    import random; random.seed(5)
    for a in (None,False):
        for l in random.sample([l for l in L if l[7] is a and l[2]=='same'],12): print(a,l[:6],N(l[0]),N(l[6]))
