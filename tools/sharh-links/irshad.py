import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *
P=load('irshad')
ents=[];cur=None
for i,o in enumerate(P):
    if o[0]>=3:
        m=re.match(r"^((?:\d+ ?(?:م|مكرر)? ?- ?)+)(.*)",re.sub(r"\bms\d+\b"," ",o[1]))
        if m:
            cur={'nums':[int(x) for x in re.findall(r"\d+",m.group(1))],'tail':m.group(2),'i':i,'paras':[]}; ents.append(cur); continue
    if o[0] in(1,2): cur=None; continue
    if cur is not None: cur['paras'].append(o)
print(len(ents))
H=hadiths('bukhari'); have=v4have('bukhari')
by=collections.defaultdict(list)
for h in H: by[int(re.match(r"\d+",h[1]).group())].append(h)
E2=collections.defaultdict(list)
for e in ents:
    for n in e['nums']: E2[n].append(e)
print('hadith',len(H),'dup nums in irshad',sum(len(v)>1 for v in E2.values()),'missing',len(set(by)-set(E2)))
miss=[h for h in H if h[0] not in have]
print('missing now without irshad number',[h[1] for h in miss if int(re.match(r'\d+',h[1]).group()) not in E2][:200])
hist=collections.Counter();bad=[]
for h in miss:
    n=int(re.match(r"\d+",h[1]).group()); a=toks(h[3]); best=0;be=None
    for e in E2.get(n,[]):
        m=toks(" ".join(x[1] for x in e['paras'][:6])[:len(h[3])*3+400])
        s=lcs(a,m)/max(1,len(a))
        if s>best: best=s;be=e
    hist[int(best*10)]+=1
    if best<.8: bad.append((round(best,2),h[1],h[3][:120],be and be['paras'][0][1][:120] if be and be['paras'] else None))
print(sorted(hist.items())); 
for b in bad[:40]: print(b)
