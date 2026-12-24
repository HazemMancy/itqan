"""Commentaries on collections (Mishkat, al-Jami' al-Saghir, al-Muntaqa): one document per hadith they explain."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from matn import *
def name_split(t):
    ws=toks(t); 
    if ws and ws[0] in('وعن','عن'): ws=ws[1:]
    elif len(ws)>1 and ws[0]=='و' : ws=ws[1:]
    n=[];k=0
    while k<len(ws) and k<9 and ws[k] not in Q: n.append(ws[k]);k+=1
    return n,ws[k:]
SRC=re.compile(r"\s(?:متفق عليه|رواه|رواهما|أخرجه|أخرجاه|وفي رواية)\b.*$",re.S)
docs={}
def add(src,key,n,m,body,rows,extra=''):
    docs[(src,key)]=dict(b=src,num=key,an='',c=['عن'],n=n,m=m,k=None,sec=0,body=body,first=rows[0],last=rows[1],src=extra)
def mirqat():
    P=load('mirqat'); E=[];cur=None
    for o in P:
        m=re.match(r"^\(?(\d+)\)? ?- ?(.*)$",o[1])
        if m and (o[0] or re.match(r"^\(?\s*و?عن|^\(?$|^\(?\S",m.group(2))) and 1<=int(m.group(1))<=6300:
            n=int(m.group(1))
            if E and (n==E[-1][0] or n==E[-1][0]+1 or 0<n-E[-1][0]<=6) or not E or any(x[0]==n for x in E[-6:]):
                cur=[n,[]];E.append(cur)
                if m.group(2).strip(): cur[1].append((0,m.group(2).strip(),o[2],o[3]))
                continue
        if cur is not None: cur[1].append((o[0],o[1],o[2],o[3]))
    M={};B={}
    for n,ps in E:
        ps=[p for p in ps if p[1].strip()]
        if not ps: continue
        t=ps[0][1]
        if t.startswith('(') or n in M:
            B.setdefault(n,[]).extend(ps)
        else: M[n]=ps
    k=0
    for n,ps in M.items():
        if n not in B: continue
        t=SRC.sub('',' '.join(p[1] for p in ps)); nm,m=name_split(t)
        add('mirqat',n,nm,m,B[n],(B[n][0][2],B[n][-1][3]),' '.join(p[1] for p in ps)[-160:]); k+=1
    print('mirqat matn',len(M),'comment',len(B),'both',k)
SY=r"(?:حم|خ|م|د|ت|ن|ه|ق|ك|ع|عد|طب|طس|طص|هب|هق|حل|خط|فر|عق|حب|قط|ش|ص|عب|بز|تخ|خد|3|4|طيالسي|الطيالسي|البزار|الحكيم|القضاعي|الشيرازي|الديلمي|الرافعي|الحارث|الضياء|والضياء|الحكيم|سمويه|الباوردي|البغوي|بن \\S+|وابن \\S+|ابو \\S+|وابو \\S+)"
CUT=re.compile(r"(?: \d+)?(?: %s(?: والضياء)?(?: في(?: \S+){1,4})?)+ (?:عن|عنه) "%SY)
def fayd():
    P=load('fayd');E=[]
    for o in P:
        m=re.match(r"^(\d+) ?- ?(.*)$",o[1].strip())
        if m and (o[0] or m.group(2).startswith('(')):
            E.append([int(m.group(1)),[]])
            if m.group(2): E[-1][1].append((0,m.group(2),o[2],o[3]))
            continue
        if o[0] and o[1].startswith('[ص'): continue
        if E: E[-1][1].append((o[0],o[1],o[2],o[3]))
    k=0
    for i,(n,ps) in enumerate(E):
        if not ps: continue
        q=' '.join(toks(' '.join(re.findall(r"\(([^()]*)\)",' '.join(p[1] for p in ps)))))+' '
        m=CUT.search(' '+q)
        if not m or m.start()<6 or m.start()>1500: continue
        nm=(' '+q)[m.end():].split()[:5]
        for j,w in enumerate(nm):
            if j and (w.startswith('و') and w not in('واصل','وايل') or w in('قال','مرسلا') or re.fullmatch(SY,w) or w.isdigit()): nm=nm[:j];break
        add('fayd','%d|%d'%(n,i),nm,['قال']+(' '+q)[:m.start()].split(),ps,(ps[0][2],ps[-1][3]),m.group().strip()); k+=1
    pickle.dump(E,open('/home/claude/w/faydE.pkl','wb'))
    print('fayd',len(E),'used',k)
def nayl():
    P=load('nayl');grp=[];cur=None;mode='c'
    def num(o):
        return re.match(r"^(\d+) ?- ?(.*)$",o[1])
    pend=None
    for o in P:
        m=num(o)
        if m and (o[0] or m.group(2).startswith('(')):
            if mode!='m': cur=dict(h=[],b=[]);grp.append(cur);mode='m'
            cur['h'].append([int(m.group(1)),m.group(2)]); continue
        if o[0] and 'نيل الأوطار' in o[1]: mode='c'; continue
        if cur is None: continue
        if mode=='m':
            if o[0]: continue
            if cur['h']: cur['h'][-1][1]+=' '+o[1]
        else:
            if o[0] and o[1].startswith('[ص'): continue
            cur['b'].append((o[0],o[1],o[2],o[3]))
    k=0
    for g in grp:
        if not g['b']: continue
        for n,t in g['h']:
            t=re.sub(r"[()«»]"," ",t); s=t; t=SRC.sub('',t); nm,m=name_split(t)
            add('nayl',n,nm,m,g['b'],(g['b'][0][2],g['b'][-1][3]),s[-120:]); k+=1
    print('nayl groups',len(grp),'hadiths',k)
mirqat();fayd();nayl()
ids={}
for i,(k,d) in enumerate(docs.items()): ids[900001+i]=d
# entries whose sources the pattern above did not catch, set by eye (kept last so that the ids above do not move)
FE=pickle.load(open('/home/claude/w/faydE.pkl','rb')); used={d['num'] for d in ids.values() if d['b']=='fayd'}
for i,m in ((4012,'خير الزاد التقوي وخير ما القي في القلب اليقين'),(5402,'عده المومن دين وعده المومن كالاخذ باليد'),(7598,'ليس شيء اطيع الله تعالي فيه اعجل ثوابا من صله الرحم وليس شيء اعجل عقابا من البغي وقطيعه الرحم واليمين الفاجره تدع الديار بلاقع')):
    n,ps=FE[i]
    if '%d|%d'%(n,i) not in used: ids[max(ids)+1]=dict(b='fayd',num='%d|%d'%(n,i),an='',c=['عن'],n=[],m=['قال']+m.split(),k=None,sec=0,body=ps,first=ps[0][2],last=ps[-1][3],src='')
    print(i,next(h for h,d in ids.items() if d['num']=='%d|%d'%(n,i)))
pickle.dump(ids,open('/home/claude/w/docs.pkl','wb')); print(len(ids),max(ids))
import random;random.seed(1)
for h in random.sample(sorted(ids),12): d=ids[h]; print(d['b'],d['num'],'|',' '.join(d['n']),'|',' '.join(d['m'][:22]),'|',d['src'][-60:],'|',d['first'],len(' '.join(p[1] for p in d['body'])))
