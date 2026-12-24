"""Darimi: the printed edition of al-Zahrani says which hadith number of the six books each hadith is. A link is kept only
when the cited hadith also shares words with ours."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
O=pickle.load(open('/home/claude/w/own.pkl','rb'))
raw=open('/home/claude/w/ed/dar5',encoding='utf-8').read()
raw=re.sub(r"\bms\d+\b"," ",raw); raw=raw.replace("\n~~"," ")
cutp=raw.index("PageV02P1104") if raw.count("PageV01P149\n")>1 else None
i2=[m.start() for m in re.finditer(r"PageV01P002",raw)][1]; i2=raw.rindex("# (¬1)",0,i2)
def chunks(t):
    p=re.split(r"(PageV\d+P\d+)",t); return [(p[i+1],p[i]) for i in range(0,len(p)-1,2)]
NOTE=collections.defaultdict(dict)
for pg,t in chunks(raw[i2:]):
    last=None
    for l in t.split("\n"):
        m=re.match(r"^# \(¬(\d+)\) *(.*)",l)
        if m: last=m.group(1); NOTE[pg][last]=m.group(2)
        elif last and l.strip(): NOTE[pg][last]+=' '+l.strip()
ent=[];cur=None
for pg,t in chunks(raw[:i2]):
    for l in t.split("\n"):
        l=re.sub(r"^#+ *(?:\|+)? *","",l).strip()
        m=re.match(r"^(\d+) ?- ?\((\d+)\)(.*)",l)
        if m: cur=dict(n=int(m.group(1)),t=m.group(3),c=[]); ent.append(cur)
        elif cur is not None and l and not l.startswith('['): cur['t']+=' '+l
        if cur is not None:
            for k in re.findall(r"\(¬(\d+)\)",l):
                if k in NOTE[pg]: cur['c'].append(NOTE[pg][k])
print('entries',len(ent),'with notes',sum(bool(e['c']) for e in ent))
BK=[('bukhari',r"البخاري"),('muslim',r"مسلم"),('abudawud',r"أبو ?داود|أبي داود"),('tirmidhi',r"الترمذي"),('nasai',r"النسائي"),('ibnmajah',r"ابن ماجه|ابن ماجة")]
def cites(s):
    r=[]
    for b,n in BK:
        for m in re.finditer(r"(?:%s)[^()]{0,40}?(?:حديث|رقم) ?\(([\d،, ]+)"%n,s):
            if re.search(r"انظر|راجع",s[max(0,m.start()-12):m.start()]): continue
            for x in re.findall(r"\d+",m.group(1)): r.append((b,int(x)))
    return r
for e in ent: e['cite']=[c for s in e['c'] for c in cites(s)]
print('cited',sum(bool(e['cite']) for e in ent))
# our rows <-> the edition, by words
Hd=[h for h in out if out[h]['b']=='darimi']
W={h:(out[h]['c']+out[h]['n']+out[h]['m']) for h in Hd}
gi=collections.defaultdict(set)
eg=[]
def g3(w): return {tuple(w[i:i+3]) for i in range(len(w)-2)}
for i,e in enumerate(ent):
    s=g3(toks(re.sub(r"\(¬\d+\)|\*"," ",e['t']))); eg.append(s)
    for t in s: gi[t].add(i)
M={}
for h in Hd:
    s=g3(W[h]); c=collections.Counter(i for t in s for i in gi.get(t,()))
    if c:
        i,v=c.most_common(1)[0]; 
        if v/len(s)>=.6: M[h]=i
print('rows matched',len(M),'/',len(Hd))
num=collections.defaultdict(list)
for h,o in out.items():
    if o['b'] in dict(BK):
        k=o['an'] if o['b']=='muslim' else o['num']
        m=re.match(r"\d+",str(k or ''))
        if m: num[(o['b'],int(m.group()))].append(h)
res={}
for h,i in M.items():
    c=[]
    for b,n in ent[i]['cite']:
        for y in num.get((b,n),()):
            p=pair(h,y); c.append((p[3]==1,min(p[1],p[2]*1.5)+p[1]*.01,y,p))
    if c: res[h]=max(c,key=lambda v:(v[1]>=.2,v[1]))
if __name__=='__main__':
    pickle.dump(res,open('/home/claude/w/dar_cite.pkl','wb'))
    D1,D2,D3,R=pickle.load(open('/home/claude/w/dec_s.pkl','rb')); left=[h for h in Hd if h not in D1 and h not in D2 and h not in D3]
    print('left',len(left),'with a cited hadith',sum(h in res for h in left),'words agree',sum(h in res and res[h][1]>=.2 for h in left))
    print(collections.Counter(int(res[h][1]*10) for h in left if h in res))
    # check of the word method against the editor: same target family?
    import random;random.seed(3)
    for h in random.sample([h for h in left if h in res],25):
        r=res[h];y=r[2]; print(round(r[1],2),out[h]['num'],' '.join((out[h]['n']+['/']+out[h]['m'])[-22:]),'||',out[y]['b'],out[y]['num'],' '.join((out[y]['n']+['/']+out[y]['m'])[:22]))
