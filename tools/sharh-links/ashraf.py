"""al-Mizzi's Tuhfat al-Ashraf: which hadiths of the six books are one hadith (same entry). A hadith of ours is put to
an entry only when the entry's words (its opening), the author's teacher and the chain it is filed under all fit."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
from multiprocessing import Pool
out,kn=pickle.load(open('/home/claude/w/matn.pkl','rb'))
P=load('ashraf')
SYM={'خ':'bukhari','م':'muslim','د':'abudawud','ت':'tirmidhi','س':'nasai','ق':'ibnmajah'}
ent=[];head='';cur=None
for o in P:
    t=o[1]
    if o[0]:
        m=re.match(r"^(\d+) ?- ?(.*)",t)
        if m: cur=dict(n=int(m.group(1)),head=head,t=m.group(2)); ent.append(cur)
        elif re.match(r"^(\.|\[ص)",t): 
            if cur and t.startswith('.'): cur['t']+=' .... '+re.sub(r"^\.+","",t)
        elif 'عن' in t: head=t;cur=None
        else:
            head=t if len(t)>8 else head; cur=None
        continue
    if cur is None: 
        if 'عن' in t and len(t)<160: head=head+' '+t if head.endswith('عن') else head
        continue
    cur['t']+=' \n'+t
print('entries',len(ent))
SEG=re.compile(r"(?:(?<=\n)|(?<=\s))\(?(خت|[خمدتسق])\)? (?=في |فيه|فيهما|عن |أيضا|بهذا)")
def parse(e):
    t=e['t']; m=re.search(r"\n",t)
    parts=[];last=0;lab=None
    it=list(SEG.finditer(t))
    inc=t[:it[0].start()] if it else t
    for k,x in enumerate(it):
        parts.append((x.group(1),t[x.end():it[k+1].start() if k+1<len(it) else len(t)]))
    inc=re.sub(r"^\s*\[[^\]]*\]","",inc.strip())
    e['inc']=content([w for w in toks(inc) if w not in('حديث','الحديث','ك','ز','وفي','قصه','ومنهم','طوله','مختصر')])[:25]
    seg=collections.defaultdict(str)
    for s,x in parts:
        if s in SYM: seg[SYM[s]]+=' '+x
    e['seg']={b:toks(re.sub(r"\([^)]*\)"," ",x)) for b,x in seg.items()}
    e['chain']=toks(e['head'])
for e in ent: parse(e)
C={h:content(o['m']) for h,o in out.items()}
BKS=list(SYM.values())
def fam(o):
    "the author's teacher: first name of the chain, up to the next verb"
    c=o['c']; r=[]
    k=next((i for i,w in enumerate(c) if w in V),None)
    if k is None: return []
    allw=o['c']+o['n']
    for w in allw[k+1:k+9]:
        if w in V or w in('قال','قالا','قالوا','ح','يعني','وهو','هو','وغيره'): break
        r.append(w)
    return r
F={h:fam(o) for h,o in out.items() if o['b'] in BKS}
CH={h:set(o['c'])|set(o['n'])|set(o['m'][:6]) for h,o in out.items() if o['b'] in BKS}
INV={b:collections.defaultdict(list) for b in BKS}
for h in F:
    for w in set(C[h]): INV[out[h]['b']][w].append(h)
N={b:sum(out[h]['b']==b for h in F) for b in BKS}
def names(f):
    "split 'x وy' joint teachers"
    r=[[]]
    for w in f:
        if w.startswith('و') and len(w)>2 and r[-1] and r[-1][-1] not in('بن','ابي','ابو','عبد') and w not in('وكيع','وهب','واصل','وايل','وهيب','وليد'): r.append([w[1:]])
        else: r[-1].append(w)
    return [x for x in r if x]
def sub(a,b):
    "a run of tokens inside b"
    n=len(a)
    return any(b[i:i+n]==a for i in range(len(b)-n+1))
WEAK={'عبد','الله','الرحمن','محمد','المدني','الكوفي','البصري','المكي','مولي','القرشي','ابيه','الانصاري','الشامي','ابو','ابي','احمد','الحافظ','يقال','ويقال','اسمه','واسمه','جده','جد'}
KW={k:set(x for x in toks(v)) for k,v in kn.items()}
def match(i):
    e=ent[i]; res=[]
    hc=[w for w in e['chain'] if w not in STOP and w not in V and w!='بن' and len(w)>2]
    last=[]  # companion: words after the last "عن"
    if 'عن' in e['chain']: last=[w for w in e['chain'][len(e['chain'])-e['chain'][::-1].index('عن'):] if len(w)>2 and w not in STOP]
    mids=[]; run=[]
    for w in e['chain']+['عن']:
        if w in('عن','و'):
            x=[y for y in run if len(y)>2 and y not in WEAK]
            if x: mids.append(x)
            run=[]
        else: run.append(w)
    if last and mids: mids=mids[:-1]
    for b,seg in e['seg'].items():
        cnt=collections.Counter()
        for w in set(e['inc']):
            p=INV[b].get(w,())
            if p and len(p)<N[b]/4:
                v=math.log(N[b]/len(p))
                for h in p: cnt[h]+=v
        tot=sum(math.log(N[b]/len(INV[b][w])) for w in set(e['inc']) if INV[b].get(w)) or 1
        for h,v in cnt.most_common(60):
            cov=v/tot
            if cov<.3: break
            tn=names(F[h]); 
            sh=any(sub(x[:3] if len(x)>3 else x,seg) and (len(x)>1 or x[0] not in('محمد','عبد','ابو')) for x in tn)
            co=(sum(w in CH[h] for w in last)/len(last)) if last else 0
            if last and co<.5 and out[h]['k'] is not None and KW.get(out[h]['k'],set())>=set(x for x in last if x not in('القرشي','الانصاري')): co=.9
            md=sum(any(w in CH[h] for w in x) for x in mids)/len(mids) if mids else 1
            res.append((h,round(cov,2),sh,round(co,2),round(md,2),len(e['inc'])))
    return i,res
if __name__=='__main__':
    with Pool(4) as p: M=dict(p.imap_unordered(match,range(len(ent)),chunksize=200))
    A={}
    byh=collections.defaultdict(list)
    for i,r in M.items():
        for h,cov,sh,co,md,L in r:
            if ((sh and co>=.5 and cov>=.45 and md>=.5) or (co>=.7 and cov>=.75 and md>=.99 and L>=4)): byh[h].append((cov+.5*co+.5*md+min(L,6)*.05,i,cov,co,md,L))
    amb=0
    for h,c in byh.items():
        c.sort(reverse=True)
        if len(c)>1 and c[0][0]-c[1][0]<.08: amb+=1; continue
        s,i,cov,co,md,L=c[0]
        if cov>=.45 and L>=2 and (cov>=.6 or md>=.99): A[h]=i
    print('mapped',len(A),'ambiguous',amb,{b:(sum(out[h]['b']==b for h in A),N[b]) for b in BKS})
    pickle.dump((A,[(e['n'],e['head'],e['inc'],e['t'][:400]) for e in ent],dict(byh)),open('/home/claude/w/ashraf.pkl','wb'))
    import random;random.seed(1)
    for h in random.sample([h for h in A if out[h]['b']=='nasai'],8):
        e=ent[A[h]]; print(out[h]['num'],' '.join(out[h]['c'][-12:]+out[h]['n']+out[h]['m'][:20]),'\n   ',e['n'],e['head'][-60:],'|',e['t'][:150].replace('\n',' '))
