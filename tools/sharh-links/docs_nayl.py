"""Nayl al-Awtar: al-Shawkani explains the hadiths of al-Muntaqa one group after another. A document is the group's texts with
all he says after them; numbers whose text the edition doesn't repeat inside the commentary go with the chapter comment between them."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *; import pickle
P=load('nayl'); N=re.compile(r"^(\d+) ?- ?(.*)$",re.S)
DOT=re.compile(r"^[ .…]*$")
raw=open(S+'nayl',encoding='utf-8').read(); pg=re.split(r"PageV(\d+)P(\d+)",raw[raw.index('#META#Header#End#'):]); top={}; TP={}; ti=''; ls=0; seq=[]
for z_ in range(0,len(pg)-2,3):
    t=pg[z_]; pgn=int(pg[z_+1])*1000+int(pg[z_+2])
    m=re.search(r"^### \|+ *\[نيل الأوطار\] *$",t,re.M); t=t[:m.start()] if m else t
    if not m and not re.search(r'class="matn"',t): continue
    for l in re.sub(r"\n~~"," ",t).split("\n"):
        l=re.sub(r"<[^>]*>","",l); z=re.match(r"^(?:# |### \|+ *)\[?((?:باب|أبواب|كتاب) .*)",l)
        if z and not N.match(l): ti=norm(z.group(1)); continue
        q=re.match(r"^(?:### \|+|#) *(\d+) ?- ?(?:\(|$)",l)
        if q and ls<int(q.group(1))<=ls+60: ls=int(q.group(1)); top[ls]=ti; TP[ls]=pgn; seq.append(ls)
chap=collections.OrderedDict()
for n in seq: chap.setdefault((top[n]),[]).append(n)
print('texts on top',len(seq),'chapters',len(chap))
def pn(p): v,q=p.split('/') if '/' in p else (0,0); return int(v)*1000+int(q)
seg=[]; cur=dict(n=[],b=[],c=False,h='')
def close():
    global cur
    if cur['b']: seg.append(cur)
last=0; pend=False
for o in P:
    t=o[1]
    if DOT.match(t): continue
    m=N.match(t)
    if m and int(m.group(1))>last and abs(TP.get(int(m.group(1)),-99)-pn(o[2]))<=3 and (o[0] or m.group(2).startswith('(')):
        n=int(m.group(1)); last=n
        if cur['c'] or cur['h'] and cur['b'] and not cur['n']: close(); cur=dict(n=[],b=[],c=False,h='')
        cur['n'].append(n); pend=True
        if m.group(2).strip(): t=m.group(2)
        else: continue
    elif o[0] or re.match(r"^\[?(?:باب|أبواب|كتاب) ",t) and len(t)<200:
        if not re.match(r"^\[?(?:باب|أبواب|كتاب|بسم)",t): continue
        close(); cur=dict(n=[],b=[],c=False,h=t,after=pn(o[2])); pend=False; continue
    if pend and t.startswith('('):
        # the text itself, up to who reported it; what follows in the paragraph is comment
        pend=False; e=re.search(r"\) ?\.?(?= |$)(?!.*?\) ?\.? *$)",t); cur['b'].append((0,t,o[2],o[3])); 
        k=t.rfind(')'); 
        if len(t)-k>90 or len(t)>1200 and len(t)-t.find('رواه')>400: cur['c']=True
        continue
    pend=False; cur['b'].append((0,t,o[2],o[3])); cur['c']=True
close()
allk={d['num'] for d in pickle.load(open('/home/claude/w/docs.pkl','rb')).values() if d['b']=='nayl'}
have={n for s in seg for n in s['n']}; mx=max(have)
# chapter comments with no numbers of their own: the numbers printed under that chapter's title in al-Muntaqa's text on top of the pages
def sm(a,b):
    a,b=a.split(),b.split(); return lcs(a,b)/max(1,max(len(a),len(b)))
nums=[];g=0; blk=collections.OrderedDict()
for i,s in enumerate(seg): blk.setdefault((s['h'],s.get('after')) if s['h'] else ('',i),[]).append(s)
keys=list(chap)
for (h,af),ss in blk.items():
    if not h: continue
    s=ss[0]
    if s['n'] or not s['c']: continue
    t=norm(h); t=re.sub(r"^\[|\]$","",t)
    c=[(sm(t,k),-abs(TP[chap[k][0]]-(af or 0)),k) for k in keys if abs(TP[chap[k][0]]-(af or 0))<=4]
    if not c: continue
    v=max(c)
    if v[0]<.75: continue
    miss=[n for n in chap[v[2]] if n not in have and abs(TP[n]-(af or 0))<=4]
    if miss and not s.get('gap'): s['n']=miss; s['gap']=True; g+=len(miss); have|=set(miss)
seg=[s for s in seg if s['n'] and s['c']]
print('groups',len(seg),'hadiths',sum(len(s['n']) for s in seg),'of',len(allk),'by gap',g)
B={n:s for s in seg for n in s['n']}
if __name__=='__main__':
    ds=pickle.load(open('/home/claude/w/docs.pkl','rb')); k=0; body={}
    for h,d in ds.items():
        if d['b']!='nayl': continue
        s=B.get(d['num'])
        d['ok']=bool(s) and len(s['n'])<=9
        if d['ok']: b=body.setdefault(id(s),s['b']); d['body']=b; d['first'],d['last']=b[0][2],b[-1][3]; k+=1
    print('kept',k); pickle.dump(ds,open('/home/claude/w/docs2.pkl','wb'))
    import random; random.seed(int(sys.argv[1]) if len(sys.argv)>1 else 1)
    for h in random.sample([h for h,d in ds.items() if d['b']=='nayl' and d['ok']],14):
        d=ds[h]; t=' / '.join(p[1] for p in d['body']); print('##',d['num'],B[d['num']]['n'],'gap' if B[d['num']].get('gap') else '','|',' '.join(d['n']),'|',' '.join(d['m'])[:110],'\n   ',len(t),d['first'],t[:300],' ... ',t[-110:])
