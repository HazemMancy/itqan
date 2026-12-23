import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
A,EN,_=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))
O=pickle.load(open('/home/claude/w/own.pkl','rb')); import json; MAN={int(a):b for a,b in json.load(open('/home/claude/w/scripts/reviewed.json')).items()}; G=set(O)|set(DOCS)
PREF={'bukhari':0,'muslim':1,'abudawud':2,'tirmidhi':3,'malik':4,'ibnmajah':5,'nasai':6,'nawawi':7,'mirqat':8,'nayl':9,'fayd':10}
RANK={'a':0,'t':1,'b':1,'c':2,'d':2,'c2':3,'s':1,'g':3,'p':4,'o':9}
REF=re.compile(r"(?:^| )(?:مثله|نحوه|بمثله|بنحوه|بمعناه|بهذا الاسناد|باسناده|بهذا الحديث|فذكر الحديث|فذكره|فذكر مثله|فذكر نحوه|فذكر معناه|مثل ذلك|بهذا|معناه|مثل حديث|نحو حديث|بمثل حديث|بنحو حديث|بمعني حديث|بمثل هذا الحديث|مثل هذا)(?: |$)")
PL=pickle.load(open('/home/claude/w/poor.pkl','rb')) if os.path.exists('/home/claude/w/poor.pkl') else set()
BARE={h for h,o in out.items() if REF.search(' '+' '.join(o['n']+o['m'])+' ') and len(set(content(o['m'])))<4}   # "with this chain, the like of it": no wording of its own to compare
BW=pickle.load(open('/home/claude/w/bodyw.pkl','rb'))
def said(x,y):
    "how much of hadith x's own wording the commentary on y takes up"
    c=set(C[x]); return sum(IDF[w] for w in c if w in BW.get(y,()))/(sum(IDF[w] for w in c) or 1)
def decide(X,R,own):
    ea=collections.defaultdict(list)
    for h,i in A.items():
        if h in own: ea[i].append(h)
    D={}
    for x in X:
        c={}
        for p in (() if x in BARE else R.get(x,[])):
            y=p[0]
            if y not in own or y in BARE: continue
            if x in A and y in A and A[x]!=A[y] and EN[A[x]][1]==EN[A[y]][1] and p[1]<.8: continue
            t=rule(p)
            if t in RANK: c[y]=(RANK[t],t,y,p[1],p[2])
        if x in A:
            for y in ea.get(A[x],()):
                if y!=x and y not in c and y not in BARE:
                    p=pair(x,y); c[y]=(1,'t',y,p[1],p[2])
        if c:
            tier=lambda v: (0 if v[1] in 'atsb' else 1 if v[1]!='o' else 5)+(3 if v[2] in PL else 0)+(.5 if out[v[2]]['b']=='nayl' else 0)
            m=min(map(tier,c.values())); D[x]=min((v for v in c.values() if tier(v)==m),key=lambda v:(-round(2*said(x,v[2])+.6*v[3]+.4*v[4],1),PREF.get(out[v[2]]['b'],9)))[1:]
    return D
if __name__=='__main__':
    import time;t0=time.time()
    V=set().union(*[v4have(b) for b in V4]); X=[h for h in out if h not in G or (h in PL and h not in V and h<900000)]   # also those whose own commentary is a line or a whole chapter's
    if len(sys.argv)>1: X=[h for h in X if out[h]['b']!='ahmad']
    R=cross(X,G); D1=decide(X,R,G); print('step1',len(D1),time.time()-t0)
    left=[x for x in X if x not in D1 and x not in G]
    R2=cross(left,set(D1)); D2={}
    for x,r in R2.items():
        if x in BARE: continue
        c=[(-RANK[rule(p)],p[1]+p[2],p[0]) for p in r if p[0] not in BARE and rule(p) in('a','b','c','s','g','d','p') and not (x in A and p[0] in A and A[x]!=A[p[0]] and EN[A[x]][1]==EN[A[p[0]]][1])]
        if c: D2[x]=max(c)[2]
    left2=[x for x in left if x not in D2]
    for x,r in cross(left2,set(D2)).items():
        if x in BARE: continue
        c=[(p[1]+p[2],p[0]) for p in r if p[0] not in BARE and rule(p) in('a','s')]
        if c: D2[x]=max(c)[1]
    ids=sorted(out); pos={h:i for i,h in enumerate(ids)}; D3={}
    for x in left:
        if x in D2: continue
        full=' '.join(out[x]['n']+out[x]['m'])
        if REF.search(' '+full) and len(C[x])<=9:
            y=ids[pos[x]-1] if pos[x] else None
            if y and out[y]['b']==out[x]['b'] and out[y]['sec']==out[x]['sec'] and (comp(x,y)==1 or KS.get(x,set())&KS.get(y,set())): D3[x]=y
    Z=pickle.load(open('/home/claude/w/dar_z.pkl','rb')); BAD={130069,129809,130091}; [MAN.pop(z,None) for z in (25261,25679,28761,26053)]
    for x,y in Z.items():
        if x in BAD or x in G or x in D1 or x in D2: continue
        if y in G: p=pair(x,y); D1[x]=('o' if agree(x,y) is False else 'k',y,p[1],p[2]); D3.pop(x,None)
        elif y in D1 or y in D2: D2[x]=y; D3.pop(x,None)
    for x,(k,y) in MAN.items():
        if (x in G and x not in PL) or x in D1 or x in D2: continue
        if x in G and k=='ref': continue
        if k=='ref': D3[x]=y
        elif y in G: p=pair(x,y); D1[x]=('o' if agree(x,y) is False else 'r',y,p[1],p[2]); D3.pop(x,None)
        elif y in D1 or y in D2: D2[x]=y; D3.pop(x,None)
    # keep references whose hadith is itself linked, following the row of references back
    def linked(y,n=0): return y in O or y in D1 or y in D2 or (y in D3 and n<12 and linked(D3[y],n+1))
    pickle.dump(D3,open('/home/claude/w/dec_ref.pkl','wb'))   # wide.py asks again once it has linked more
    D3={x:y for x,y in D3.items() if linked(y)}
    pickle.dump((D1,D2,D3,R),open('/home/claude/w/dec%s.pkl'%('_s' if len(sys.argv)>1 else ''),'wb'))
    for b in ('bukhari','muslim','abudawud','tirmidhi','nasai','ibnmajah','malik','qudsi','dehlawi','darimi','ahmad'):
        xs=[x for x in X if out[x]['b']==b]
        if xs: print(b,len(xs),dict(collections.Counter(D1[x][0] if x in D1 else ('2' if x in D2 else 'ref' if x in D3 else 'none') for x in xs)))
    print(time.time()-t0)
