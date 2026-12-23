"""al-Sa'ati's notes as entries: one paragraph a note, each with the words of the hadith it stands on (the print marks them with a
number in the text above), and the hadith of the Musnad each entry goes with."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from rabbani2 import *
NUM=re.compile(r'\((\d{1,2})\)')
HEAD={'تخريجة':'تخريجه','غريبه':'غريبه','غريبة':'غريبه','تخريجه':'تخريجه','الأحكام':'الأحكام'}
def anchors(V):
    "note marker position (in the notes) -> the words before the same marker in the hadith's text"
    A={}
    for v,d in V.items():
        mk={'m':collections.defaultdict(list),'n':collections.defaultdict(list)}
        for k in 'mn':
            for q in NUM.finditer(d[k]): mk[k][at(d[k+'p'],q.start())].append((q.start(),int(q.group(1))))
        used=set()
        for p,N in sorted(mk['n'].items()):
            Mx=[(a,n,1.0) for a,n in mk['m'].get(p-1,[]) if a not in used]+[(a,n,1.01) for a,n in mk['m'].get(p,[])]
            R=len(N);K=len(Mx); D=[[0]*(K+1) for _ in range(R+1)]
            for i in range(R-1,-1,-1):
                for j in range(K-1,-1,-1):
                    D[i][j]=max(D[i+1][j],D[i][j+1],(D[i+1][j+1]+Mx[j][2]) if N[i][1]==Mx[j][1] else 0)
            i=j=0
            while i<R and j<K:
                if N[i][1]==Mx[j][1] and D[i][j]==D[i+1][j+1]+Mx[j][2]:
                    A[(v,N[i][0])]=Mx[j][0]; used.add(Mx[j][0]); i+=1;j+=1
                elif D[i][j]==D[i+1][j]: i+=1
                else: j+=1
    return A
def words_at(m,pos):
    t=m[max(0,pos-90):pos].rstrip(); t=re.split(r'[()\[\]{}«».،؛:؟!"*_]|- | -',t)[-1] if not re.search(r'[()\[\]{}«».،؛:؟!"*_-]\s*$',t) else re.split(r'[()\[\]{}«».،؛:؟!"*_]|- | -',re.sub(r'[()\[\]{}«».،؛:؟!"*_\s-]+$','',t))[-1]
    w=t.split(); w=w[1:] if len(w)>3 and pos>90 else w
    w=w[-3:]
    while w and w[0] in('وسلم','عليه','وآله','وصحبه','الله','عنه','عنها','عنهما','صلى'): w=w[1:]
    return ' '.join(w)
def body(V,A,e):
    d=V[e['v']]; n=d['n']; t=n[e['a']:e['z']]; i=len(e['chain']); out_=[]; cur=[]
    pg=lambda k: '%d/%d'%(e['v'],at(d['np'],e['a']+k))
    # the notes on the hadiths after this one that he gives without a chain ("explained before, in such a place") are not this hadith's
    y=next((q.start() for q in re.finditer('تخريج[هة]',t) if q.start()>=i),-1)
    if y>=0:
        c=re.search(r'(?:\* ?)?(?:\([زخطق. ]+\) ?)?\(?\b\d{1,4}\)?[ .\-–]*(?:\([زخطق. ]+\) ?)?\(?\s*(?:و?عن |و?حد[ّ]?ثنا |و?حد[ّ]?ثن[يى] |و?عنه |حديث |قال عبد الله حد|ز )|\* ?\(',t[y:])
        if c: t=t[:y+c.start()]
    parts=[]; last=i
    for q in re.finditer(r'\(? ?(غريب[هة]|تخريج[هة]|الأحكام) ?\)|\((\d{1,2})\)',t[i:]):
        a,b=i+q.start(),i+q.end()
        if q.group(2):
            z=A.get((e['v'],e['a']+a))
            if z is None: continue
            parts.append((last,t[last:a],None)); last=b; parts.append((a,None,words_at(d['m'],z)))
        else: parts.append((last,t[last:a],None)); last=b; parts.append((a,None,'##'+HEAD[q.group(1)]))
    parts.append((last,t[last:],None))
    P=[]; pre=''
    for k,s,m in parts:
        if m is not None:
            if m.startswith('##'): P.append([1,m[2:],pg(k)]); pre=''
            else: pre='«%s»: '%m if m else ''
            continue
        s=re.sub(r'\s+',' ',s).strip()
        s=re.sub(r'^(?:الخ|إلخ|الح|الحديث)?[\s."\-:،*)]*(?:الخ|الحديث)?[\s."\-:،*)]*(?=\S)','',s) if not P or len(P)==0 else s
        s=re.sub(r'(?:\s*(?:\*|\((?:ز|خط|قط|باب|ز ?\.|\d+)\)|\bباب\b(?=\s*$)|\d+ ?-))+\s*$','',s).strip()
        if not P and s.strip(' ()"-.') in('الخ','إلخ','الح','الحديث','الخ الحديث','الحديث الخ'): continue
        if not s or not re.search(r'\w\w',s): continue
        P.append([0,pre+s,pg(k)]); pre=''
    if len(P)>1 and not P[0][0] and P[1][0] and len(re.sub(r'\W','',P[0][1]))<14: P.pop(0)
    Q=[]
    for q in P:
        m=None if q[0] else re.match(r'[({\[ ]*(تخريجه|تحريجه|تخرجه|غريبه)[)}\]" ]*(\(\) ?)?(?=\S)',q[1])
        if m:
            Q.append([1,'غريبه' if m[1]=='غريبه' else 'تخريجه',q[2]]); r=q[1][m.end():]
            if r.count(')')>r.count('(') and not r.startswith('('): r='('+r
            if r.strip(): Q.append([0,r,q[2]])
        else: Q.append(q)
    P=Q
    while P and P[-1][0]==1: P.pop()
    return [p for j,p in enumerate(P) if not(p[0]==1 and j+1<len(P) and P[j+1][0]==1)]
if __name__=='__main__':
    V,E=pickle.load(open('/home/claude/w/rabcut.pkl','rb')); B=pickle.load(open('/home/claude/w/rabbest.pkl','rb')); A=anchors(V)
    tot=sum(len(NUM.findall(d['n'])) for d in V.values()); print('notes',tot,'placed',len(A))
    X={}; H={}; drop=collections.Counter()
    for h,v in B.items():
        for sc,s0,s1,s2,s3,n,i in v[:6]:
            m=min(s0,s1)
            ok=(n>=5 and (m>=.6 and s3>=.4 and s2>=.6 or m>=.8 and s2>=.5 and s3>=.3 or m>=.4 and s3>=.7 and s2>=.8)) or (n>=2 and m>=.8 and s2>=.85 and s3>=.5)
            if not ok: continue
            if i not in X: X[i]=body(V,A,E[i])
            L_=sum(len(p[1]) for p in X[i] if not p[0])
            if L_<25: drop['empty']+=1; continue
            if any('؟؟' in p[1] or 'XX' in p[1] or '**' in p[1] or '. . . .' in p[1] or 'اللة' in p[1] or 'علية ' in p[1] for p in X[i]) or L_>9000: drop['holes']+=1; continue
            H[h]=(i,L_,(s0,s1,s2,s3,n)); break
    X={i:X[i] for i,_,_ in H.values()}
    pickle.dump((X,H),open('/home/claude/w/rab.pkl','wb')); print(len(X),len(H),drop,sum(len(p[1]) for x in X.values() for p in x))
