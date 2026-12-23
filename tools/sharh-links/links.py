"""The final table: for every hadith without a v4 entry, what the app shows and where from.
rows: hadith -> [(kind, pack, entry key, via)]; kinds: own, part, bab (whole chapter), same (same hadith elsewhere), ref, text (same words, another Companion)"""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from ents import *; import os; from nopair import NO,REP
X,L=pk('ents'); D1,D2,D3,_=pk('dec'); FX=pk('fathx'); L2=pk('bab2'); big={('fayd',914679)}
out,_k=pk('matn'); NAME={h:(o['b'],o['num']) for h,o in out.items()}
V={}   # v4: hadith -> (pack, entry, kind, length)
for b,k in V4.items():
    s=sqlite3.connect(D+'sharh-%s.db'%k); ln=dict(s.execute("select hadith,length(body) from entry"))
    for h,n in ln.items(): V[h]=(k,h,'own',n)
    if b!='nawawi':
        for h,e in s.execute("select hadith,entry from variant"): V.setdefault(h,(k,e,'own',ln[e]))
def size(s,k): return sum(len(p[1]) for p in X[(s,k)][1])
PR={'irshad':0,'raslan':1,'badhl':2,'zurqani':1,'tuhfa6':1,'sindimajah6':1,'suyuti':3,'nawawi6':4,'mirqat':5,'nayl':6,'fayd':5}
def best(h):
    "the entry that explains hadith h itself"
    c=[]
    if h in V: c.append((0 if V[h][3]>=200 else 3,-V[h][3],V[h][:3]))
    for s,k,kd in L.get(h,()):
        if (s,k) in big: continue
        c.append((PR[s] if size(s,k)>=200 else 4,-size(s,k),(s,k,kd)))
    return min(c)[2] if c else None
PROPH=re.compile(r'النبي|رسول الله|نبي الله')
from cross2 import agree
def kd(h,y,o):
    "a saying of a Companion or a Successor is the same narration only when the same man says it"
    if o: return 'text'
    if out[h]['b']=='darimi' and y<900000 and not PROPH.search(' '.join(out[h]['n']+out[h]['m'])) and agree(h,y) is not True: return 'text'
    return 'same'
def H9(): return pk('rab')[1]
def rows():
    T={}
    for h,o in sorted(out.items()):
        if h in V: continue
        r=[]
        if L.get(h):
            b=best(h); r.append((b[2] if b[2]!='doc' else 'own',b[0],b[1],0))
        if h in L2 and r and r[0][0]=='bab': r.append(('bab','nawawi6',L2[h],0))
        if h in FX: y=FX[h][1]; r.append(('same','fath-v4',V[y][1],y))
        elif r and h in D1:
            y=D1[h][1]; b=best(y); r.append((kd(h,y,D1[h][0]=='o'),b[0],b[1],0 if y>=900000 else y))
        if not r:
            x=h; k='same'
            if h in D3:
                k='ref'; y=D3[h]; n=0
                while y in D3 and not best(y) and n<13: y=D3[y];n+=1
                b=best(y)
                if b: r.append(('ref',b[0],b[1],y)); T[h]=r; continue
                x=y
            if x in D1: y=D1[x][1]; k2=kd(h,y,D1[x][0]=='o')
            elif x in D2:
                m=D2[x]; k2='same'; 
                while m in D2: m=D2[m]
                if m not in D1: print('chain?',h,x,m); continue
                y=D1[m][1]; k2=kd(h,y,D1[m][0]=='o')
            else: k2=None
            if k2:
                b=best(y)
                r.append(('ref' if k=='ref' else k2,b[0],b[1],x if k=='ref' else (0 if y>=900000 else y)))
        T[h]=r
    for h in T: T[h]=[x for x in T[h] if (h,x[3]) not in NO]
    for h,(k,y) in REP.items():
        if T.get(h): continue
        b=best(y) if y in out or y in V else ('fayd',y)
        if b is None:
            if os.environ.get('NORAB') or y not in H9(): continue
            b=('rabbani',H9()[y][0])
        T[h]=[(k,b[0],b[1],0 if y>=900000 else y)]
    if os.path.exists(W+'rab.pkl') and not os.environ.get('NORAB'): own_ahmad(T)
    if os.path.exists(W+'tail.pkl') and not os.environ.get('NORAB') and not os.environ.get('NOTAIL'):
        from nopair import TAILNO
        for h,n in pk('tail')[1].items():
            if T.get(h) or (h,None) in TAILNO: continue
            z=n[0]; r=T.get(z)
            if r: k,s_,e,v=r[0]
            elif z in V: k,s_,e,v='own',V[z][0],V[z][1],0
            elif z>=900000: continue
            else: continue
            T[h]=[('text' if k=='text' else 'same',s_,e,z if k in('own','bab','part') else v)]
    from nopair import OTHER,BADY,REP2,RABTEXT
    for h,y in BADY.items(): T[h]=[x for x in T.get(h,[]) if x[0]=='own' or x[0]=='bab' or not(x[3]==y or x[3]==0 and x[2]==y)]
    for h,(k,y) in REP2.items():
        if any(x[0]=='own' for x in T[h]): continue
        b=best(y) if y in out or y in V else ('fayd',y)
        if b is None: r=T.get(y); b=(r[0][1],r[0][2]) if r else None
        if b is None: print('no page for',h,y); continue
        T[h].append((k,b[0],b[1],0 if y>=900000 else y))
    for h in OTHER: T[h]=[('text' if k=='same' and (s_=='rabbani')==(h in RABTEXT) else k,s_,e,v) for i,(k,s_,e,v) in enumerate(T[h])]
    from nopair import SAMEMAN
    for h,s_,e in SAMEMAN: T[h]=[('same',)+x[1:] if x[0]=='text' and x[1:3]==(s_,e) else x for x in T[h]]
    text_check(T)
    for h,r in T.items():
        seen=set(); T[h]=[x for x in r if not((x[1],x[2]) in seen or seen.add((x[1],x[2])))]
    return T
def text_check(T):
    "What the check from the commentary's side changed (sigfinal.py, read by eye): wrong rows out, chapters put right, the passage that quotes the text put in"
    import json; from textadd import BADROW,BABOUT,BABIN,FIX,LIKE,ISSAME,GROUP4,ISTEXT,ISTEXT2
    J=json.load(open(W+'scripts/textlinks.json')); A={int(h):tuple(v) for h,v in J['add'].items()}; R={int(h):tuple(v) for h,v in J['rep'].items()}
    for h,s_,e in BADROW: assert any(x[1:3]==(s_,e) for x in T[h]),(h,s_,e); T[h]=[x for x in T[h] if x[1:3]!=(s_,e)]
    for h,k in BABOUT.items(): T[h]=[x for x in T[h] if x[:3]!=('bab','nawawi6',k)]
    for h,k in BABIN.items(): T[h]=[('bab','nawawi6',k,0)]+T[h]
    for h,v in A.items():
        if not T.get(h): T[h]=[v]
    for h,v in R.items():
        if any(x[0]=='own' and x[1:3]==v[1:3] for x in T[h]): continue
        own=[x for x in T[h] if x[0] in('own','part','bab') and x[1:3]!=v[1:3]]
        first=[x for x in own if x[0]=='bab' or size(x[1],x[2])>=300]; T[h]=first+[v]+[x for x in own if x not in first]
    T.update({h:list(v) for h,v in FIX.items()})
    T.pop(None,None)
    for h,(k,z) in GROUP4.items():
        if T.get(h): print('GROUP4: already linked',h); continue
        if z>=900000: b=best(z) if z>=914680 else ('mirqat' if z<906154 else 'fayd',z); assert b,(h,z); T[h]=[(k,b[0],b[1],0)]; continue
        r=[x for x in T.get(z,()) if x[0]!='ref']
        if not r: b=best(z); assert b,(h,z); r=[('own',b[0],b[1],0)]
        T[h]=[(('text' if k=='text' or x[0]=='text' else 'same'),x[1],x[2],z if x[0] in('own','bab','part') else x[3]) for x in(r[:1] if k=='text' else r)]
    for h,y in LIKE.items(): assert T[y],(h,y); T[h]=[('ref',s_,e,y) for k,s_,e,v in T[y]]
    for h in ISSAME: T[h]=[('same',)+tuple(x[1:]) if x[0]=='text' else x for x in T[h]]
    for h in ISTEXT: T[h]=[('text',)+tuple(x[1:]) if x[0]=='same' else x for x in T[h]]
    T.update({h:[('text',)+tuple(x[1:]) if (h,x[1]) in ISTEXT2 and x[0]=='same' else x for x in T[h]] for h,_ in ISTEXT2})
    # does the passage speak of this very wording? (own words check, read by eye): a better passage, or none; and a passage that only names who else has the hadith is no commentary on a hadith other than its own
    J=json.load(open(W+'scripts/review3.json')); bare=set(J['bare'])
    for h in J['drop']: T[h]=[]
    for h,s_ in J['rows']: T[h]=[x for x in T[h] if x[1]!=s_]
    for h,v in J['repl'].items(): h=int(h); T[h]=[tuple(v)]+[x for x in T.get(h,[]) if x[0] in('own','part') and x[1:3]!=tuple(v[1:3])]
    for h in T: T[h]=[x for x in T[h] if x[0] in('own','part') or x[1]!='rabbani' or x[2] not in bare]
    for h,v in J.get('more',{}).items():   # the passage only glosses a word or two of a long text: another one that explains more of it, beside it
        h=int(h); v=tuple(v); r=T[h]; nas=out[h]['b']=='nasai' and r and r[0][1] in('sindinasai-v4','suyuti'); T[h]=r[:1]+[v]+r[1:] if nas else [v]+r
def own_ahmad(T):
    "Musnad Ahmad's own commentary, al-Fath al-Rabbani: first where it explains the text, second where it only names who else has the hadith"
    X2,H2=pk('rab'); SIB=pk('rabsib') if os.path.exists(W+'rabsib.pkl') else {}
    full={i for i,x in X2.items() if any(p[0] and p[1]!='تخريجه' for p in x) and sum(len(p[1]) for p in x)>=150}
    for h in out:
        if out[h]['b']!='ahmad' or h not in T: continue
        if h in H2: a=('own','rabbani',H2[h][0],0)
        elif h in SIB: y,k=SIB[h]; a=(k,'rabbani',H2[y][0],y)
        else: continue
        r=[x for x in T[h] if x[1]!='rabbani']; T[h]=[a]+r if a[2] in full or not r else r+[a]
if __name__=='__main__':
    T=rows(); pickle.dump(T,open(W+'links.pkl','wb'))
    st=collections.defaultdict(collections.Counter); use=collections.defaultdict(set)
    for h,r in T.items():
        b=out[h]['b']; st[b][r[0][0] if r else 'none']+=1
        for k,s,e,v in r: use[s].add(e)
    for b in st: print(b,dict(st[b]))
    for s,e in use.items(): print(s,len(e),'' if (s,next(iter(e))) not in X else sum(size(s,k) for k in e if (s,k) in X))
    print('second',sum(len(r)>1 for r in T.values()))
