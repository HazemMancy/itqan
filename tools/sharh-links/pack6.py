"""Turns the checked texts and links into the two tables the repository keeps (see repo/sharh6.py)."""
import sys;sys.path.insert(0,'/home/claude/w/scripts');sys.path.insert(0,'/home/claude/w/repo')
from ents import *; import sharh6,gzip,hashlib,os
SRC={'tuhfa6':'tuhfa','nawawi6':'nawawi','suyuti':'suyutinasai','sindimajah6':'sindimajah'}
OUTD='/home/claude/w/repo/sharh6'; os.makedirs(OUTD,exist_ok=True)
X,L=pk('ents'); T=pk('links')
need=collections.defaultdict(set)
for r in T.values():
    for k,s,e,v in r:
        if not s.endswith(('-v4','-v5')): need[s].add(e)
rows=[];bad=[]
os.makedirs('/home/claude/w/repo/src',exist_ok=True)
def table(fn,rs):
    with open(OUTD+'/'+fn,'wb') as f:
        with gzip.GzipFile(filename='',mode='wb',fileobj=f,mtime=0,compresslevel=9) as g: g.write('\n'.join('\t'.join(r) for r in rs).encode()+b'\n')
RX=pk('rab')[0]; rr=[]
for e in sorted(need.pop('rabbani',())):
    P=RX[e]; t=re.sub(r'[\t\\]+',' ','\n'.join(('## ' if p[0] else '')+p[1] for p in P)); assert '\t' not in t and '\\' not in t; rr.append([str(e),P[0][2],P[-1][2],t.replace('\n','\\n')])
table('rabbani.tsv.gz',rr); print('rabbani',len(rr))
for s in need:
    f='/home/claude/w/repo/src/'+s
    if not os.path.exists(f): os.symlink(S+SRC.get(s,s),f)
    P=sharh6.paragraphs(s,f); ix=collections.defaultdict(list)
    for i,p in enumerate(P):
        for a in {p[1][-14:],p[1][:14],p[1][-40:-26]}: ix[a].append(i)
    cl=lambda t: re.sub(r"\s+"," ",sharh6.CROSS_REFERENCE.sub("",sharh6.FOOTNOTE.sub("",t)).replace(" # "," ")).strip()
    def spans(ps,near):
        out=[]
        for p in ps:
            t=cl(p[1])
            if not t: continue
            c=ix.get(t[-14:],[])+ix.get(t[:14],[]) ; c=[i for i in c if t in P[i][1]]
            if not c: c=[i for i in range(max(0,(near or 0)-400),min(len(P),(near or 0)+400)) if t in P[i][1]] or [i for i in range(len(P)) if t in P[i][1]]
            # the right one: same page, then nearest after the paragraph before
            c=sorted(set(c),key=lambda i:(P[i][2]!=p[2],P[i][3]!=p[3],near is not None and i<=near,abs(i-(near if near is not None else i))))
            if not c: bad.append((s,t[:80],p[2])); continue
            i=c[0]; a=P[i][1].index(t); out.append((i,a,a+len(t))); near=i
        return out
    for e in sorted(need[s]):
        n,b,l=X[(s,e)]; bs=spans(b,None); ls=spans(l,None) if l else []
        bt=sharh6.text(P,','.join('%d:%d:%d'%x for x in bs)); lt=sharh6.text(P,','.join('%d:%d:%d'%x for x in ls))
        rows.append([s,str(e),str(n) if n and s not in('tuhfa6','nawawi6') else '',b[0][2],b[-1][3],','.join('%d:%d:%d'%x for x in ls),','.join('%d:%d:%d'%x for x in bs),hashlib.sha256((lt+'\0'+bt).encode()).hexdigest()[:12]])
        want='\n'.join(('## ' if p[0] else '')+cl(p[1]) for p in b if cl(p[1]))
        if want.replace('## ','')!=bt.replace('## ',''): bad.append((s,e,'differs'))
    print(s,len(need[s]),'bad so far',len(bad))
print(bad[:20])
order={k:i for i,k in enumerate(sharh6.PACKS)}
rows.sort(key=lambda r:(order[r[0]],int(r[1])))
def w(fn,rs):
    with open(OUTD+'/'+fn,'wb') as f:
        with gzip.GzipFile(filename='',mode='wb',fileobj=f,mtime=0,compresslevel=9) as g: g.write('\n'.join('\t'.join(r) for r in rs).encode()+b'\n')
w('entries.tsv.gz',rows)
lk=[]
for h,r in sorted(T.items()):
    if not r: lk.append([str(h),'0','none','','0','0'])
    for i,(k,s,e,v) in enumerate(r): lk.append([str(h),str(i),k,re.sub(r'-v\d$','',s),str(e),str(v)])
w('links.tsv.gz',lk); print(len(rows),len(lk),[os.path.getsize(OUTD+'/'+x) for x in os.listdir(OUTD)])
