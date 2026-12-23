"""Own-book commentaries: entries cut at the edition's numbers; link confirmed by number + words."""
import sys,pickle,os;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *
CFG={ # key: book, number regexes, which head level closes an entry, mode
 'irshad':('bukhari',[r"^((?:\d+ ?(?:م|مكرر)? ?- ?)+)"],2),
 'badhl':('abudawud',[r"^\(?(\d+) ?\)? ?- ?(?=\()"],9),
 'raslan':('abudawud',[r"^\[(\d+)\]",r"^(\d+) ?- ?(?=\()"],9),
 'zurqani':('malik',[r"^(\d+(?: ?- ?\d+)*) ?-"],9),
 'ikmal':('muslim',[r"^\d+ ?- ?\((\d+)\)"],9),
 'nawawi':('muslim',[r"^\[(\d+)\]"],9),
 'dibaj':('muslim',[r"^\[(\d+)\]"],9),
 'tuhfa':('tirmidhi',[r"^(?:\d+ ?- ?)?(?:قوله ?|قوله: ?|وقوله )?\(?\[(\d+)\]"],9),
 'qut':('tirmidhi',[r"^\[(\d+)\]"],9),
 'suyutinasai':('nasai',[r"^\[(\d+)\]"],9),
 'sindinasai':('nasai',[r"^\[(\d+)\]"],9),
 'awn':('abudawud',[r"^\[(\d+)\]"],9),
 'sindimajah':('ibnmajah',[r"^(\d+) - "],9),
}
def base(s):
    m=re.match(r"\d+",s or ''); return int(m.group()) if m else None
def rising_keep(c,maxjump=None):
    a=[x[1][0] for x in c]; tails=[];idx=[];prev=[-1]*len(a)
    for i,x in enumerate(a):
        j=bisect.bisect_left(tails,x)
        if j==len(tails): tails.append(x);idx.append(i)
        else: tails[j]=x;idx[j]=i
        prev[i]=idx[j-1] if j>0 else -1
    out=[];k=idx[-1] if idx else -1
    while k!=-1: out.append(k);k=prev[k]
    return [c[i] for i in out[::-1]]
def cut(key):
    book,rx,close=CFG[key]; P=load(key); rx=[re.compile(r) for r in rx]; c=[]
    for i,o in enumerate(P):
        for r in rx:
            m=r.match(o[1])
            if m:
                ns=[int(x) for x in re.findall(r"\d+",m.group(1))]
                if key=='zurqani': ns=[ns[-1]]
                c.append((i,ns,m.end())); break
    keep=rising_keep(c) if key!='irshad' else c
    ents=[]
    for a,(i,ns,e) in enumerate(keep):
        nx=keep[a+1][0] if a+1<len(keep) else len(P)
        body=[]
        for x in range(i,nx):
            o=P[x]
            if x>i and 0<o[0]<=close and key=='irshad': break
            t=o[1][e:].strip() if x==i else o[1]
            if t or x==i: body.append((o[0],t,o[2],o[3]))
        # chapter heading at the tail belongs to the next entry
        ents.append(dict(key=key,nums=ns,i=i,end=i+len(body),body=body,first=P[i][2],last=body[-1][3]))
    return P,ents
if __name__=='__main__':
    for k in sys.argv[1:]:
        P,E=cut(k); book=CFG[k][0]
        H=hadiths(book); have=v4have(book)
        bn=collections.defaultdict(list)
        for h in H: bn[base(h[2] if book=='muslim' else h[1])].append(h)
        N={n for e in E for n in e['nums']}
        miss=[h for h in H if h[0] not in have]
        cov=[h for h in miss if base(h[2] if book=='muslim' else h[1]) in N]
        print(k,'entries',len(E),'book gaps',len(miss),'gap has a number here',len(cov),'of all',len([h for h in H if base(h[2] if book=='muslim' else h[1]) in N]),'/',len(H))
