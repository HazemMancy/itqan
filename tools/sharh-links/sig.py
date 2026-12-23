"""Which hadith does a sharh passage explain, going by the passage alone? The words it quotes (between brackets, after "قوله", in quotation marks) are
weighed against the text of every hadith; nothing here knows how the link was made."""
import sys; sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *; from cross2 import C as CC
import numpy as np, scipy.sparse as sp
W='/home/claude/w/'
Q1=re.compile(r'\(([^()]{2,400})\)'); Q2=re.compile(r'[«"“]([^«»"“”]{3,600})[»"”]'); Q3=re.compile(r'(?:^|\s)و?(?:قوله|وقوله|قولها|قولهم)(?: تعالى| صلى الله عليه وسلم| عليه السلام)?[ :(«"]+((?:\S+ ?){1,9})')
REFER=re.compile(r'^\s*(?:تقدم|سبق|مر|سيأتي|يأتي|أي|بفتح|بضم|بكسر|بالتنوين|\d)')
def lemmas(t,s):
    "the words the commentator quotes from the hadith in hand, as word lists; the first ones count most"
    r=[]
    br=[m for m in Q1.finditer(t) if not REFER.match(m[1])]
    for m in br: r.append((m.start(),m[1]))
    if len(br)<3 or s in('fath-v4','nawawi-v4','nawawi6','baji-v4'):
        for m in Q3.finditer(t): r.append((m.start(),m[1]))
    head=t[:60 if s in('irshad','zurqani') else 700]
    if s in('mirqat','nayl','fayd','ibnrajab-v5','sindimajah-v4','sindinasai-v4','suyuti','rabbani'): 
        for m in Q2.finditer(t[:3000]): r.append((m.start(),m[1]))
    r.sort(); return [content(toks(x)) for p,x in r]
V={}; HH=[h for h in CC]; PH={h:i for i,h in enumerate(HH)}
for h in HH:
    for w in CC[h]: V.setdefault(w,len(V))
G=np.zeros(len(V))
for w,i in V.items(): G[i]=IDF.get(w,0)
def mat(bags):
    "rows of {stem: weight}"
    r=[];c=[];d=[]
    for i,b in enumerate(bags):
        for w,x in b.items():
            if w in V: r.append(i);c.append(V[w]);d.append(x)
    return sp.csr_matrix((d,(r,c)),shape=(len(bags),len(V)),dtype=np.float32)
def cap(d): # words that stand in the bones of every chain or gloss weigh nothing
    return {w:x for w,x in d.items() if IDF.get(w,0)>1.5}
HB=mat([cap({w:1. for w in CC[h]}) for h in HH]); HW=np.asarray(HB@G).ravel()  # the weight of each hadith's words
def bag(t,s):
    "what the passage quotes, as weighted stems: the first lemmas whole, later ones half; the opening words too"
    b={}
    L=lemmas(t,s)
    for i,l in enumerate(L):
        x=1. if i<25 else .5
        for w in l[:45]:
            w=st(w); b[w]=max(b.get(w,0),x)
    for w in content(toks(t[:500])): w=st(w); b[w]=max(b.get(w,0),.6 if s!='irshad' else .3)
    return cap(b)
def full(t): return cap({st(w):1. for w in content(toks(t[:9000]))})
