"""Every commentary entry that a hadith without a v4 entry needs: text paragraphs per (source, key)."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from lib import *; import pickle
from link import FN
from muslim_place import muslim_place
W='/home/claude/w/'
def pk(f): return pickle.load(open(W+f+'.pkl','rb'))
HEAD=re.compile(r"^(?:\d+ )?(?:باب|كتاب|ابواب|بسم الله|تفريع|اول كتاب|اخر كتاب|جماع)")
def split_tail(body,k=''):
    "headings of the next chapter that close an entry (with what stands under them) are not this hadith's"
    for i in range(1,len(body)):
        if (body[i][0]>0 or k!='irshad' and len(body[i][1])<160 or k!='irshad' and re.match(r'^\(\d+\) ?\(?باب',body[i][1])) and HEAD.match(norm(body[i][1])): return body[:i],body[i:]
    return body,[]
RF=re.compile(r"\s*\[(?:ا?ل?حديث )?\s*[\d،, ]* ?-? ?(?:أطرافه|طرفه|طرفاه|أطراف)[^\]]*(?:\]|$)|\s*\[(?:الحديث|انظر الحديث)[^\]]{0,40}(?:\]|$)")
def trim(k,body,h=None):
    "drops what the printers set beside the commentary: the hadith's own text before it, and the next hadith's text after it"
    if k=='zurqani':
        while len(body)>1 and '(' not in body[-1][1] and re.match(r'(?:\d+ - )?(?:و?حدثني|و?حدثنا|قال يحيي|مالك)',norm(body[-1][1])) : body=body[:-1]
    if k=='irshad' and h:
        t=toks(h); i=0
        while i<len(body)-1 and body[i][0]==0 and not re.match(r'^(?:وبه|وب)',body[i][1]) and '(' not in body[i][1]:
            w=toks(body[i][1])
            if not w or lcs(w,t)/len(w)<.8: break
            i+=1
        if sum(len(p[1]) for p in body[i:])>=120: body=body[i:]
    if k=='fayd':
        c=next((i for i,p in enumerate(body) if 'شرح المركز' in p[1] or p[1].startswith('(*)')),None)
        if c is not None: body=body[:c]
    body=[(p[0],RF.sub('',p[1]).strip(),p[2],p[3]) for p in body]; body=[p for p in body if p[1]]
    while len(body)>1:
        t=norm(body[-1][1])
        if not t or t.isdigit() or t in('قوله','وقوله') or len(t)<90 and '(' not in body[-1][1] and not body[-1][1].rstrip().endswith('.') and re.match(r'^(?:\d+ )?(?:باب|كتاب|ابواب|ما جاء|ومن سوره|بسم الله)',t): body=body[:-1]
        else: break
    if body:
        t=re.sub(r'\s+(?:و?قوله:?|\d+ ?- ?باب(?: منه)?)\s*$','',body[-1][1]); body=body[:-1]+[(body[-1][0],t,*body[-1][2:])]
    return body
QP=re.compile(r"\([^()]{4,}\)")
def all_entries():
    X={}; L2={}; NOCOM=[]   # (src,key) -> (num, body)
    L=collections.defaultdict(list)  # hadith -> [(src,key,kind)]
    MO=__import__('json').load(open(W+'scripts/man_own.json'))
    for k,b in (('irshad','bukhari'),('raslan','abudawud'),('badhl','abudawud'),('zurqani','malik')):
        E,S_,R=pk(k); H=hadiths(b); TX_={h[0]:h[3] for h in H}; rows=[(H[j][0],r[0],r[1]) for j,r in R.items() if str(H[j][0]) not in MO]+[(int(h),v[1],v[1]) for h,v in MO.items() if v[0]==k]
        for h,a,z in rows:
            full=[tuple(q[:4]) for x in range(a,z+1) for q in E[x]['body']]
            body=trim(k,[p for x in range(a,z+1) for p in split_tail([tuple(q[:4]) for q in E[x]['body']],k)[0]],TX_[h])
            if not QP.search(' '.join(p[1] for p in body)):      # nothing quoted: this is only the hadith's text, his words come after
                t=toks(TX_[h]); c=[]
                i=next((i for i,p in enumerate(full) if p[1].startswith('(') or re.search(r'- \(',p[1])),None)
                if i is not None: c=trim(k,full[i:],TX_[h])
                elif a+1<len(E):
                    q=trim(k,split_tail([tuple(q[:4]) for q in E[a+1]['body']],k)[0],TX_[h])
                    if lcs(t,toks(quoted(' '.join(p[1] for p in q))))/max(1,len(t))>=.9: c=q; a=z=a+1
                if c: body=c
                elif lcs(toks(' '.join(p[1] for p in body)),t)/max(1,len(toks(' '.join(p[1] for p in body))))>.7: NOCOM.append((k,h)); continue
            lead=split_tail([tuple(q[:4]) for q in E[a-1]['body']],k)[1] if a and k=='badhl' else []
            key=(k,a*10+min(z-a,9)); X[key]=('-'.join(str(n) for x in range(a,z+1) for n in E[x]['nums'][:3] if n),body,lead); L[h].append((*key,'own'))
    for h,(n,t,p) in pk('suy').items(): X[('suyuti',h)]=(str(n),[(0,t,p,p)],[]); L[h].append(('suyuti',h,'own'))
    from align import ok
    P,R=pk('al_tuhfa'); H=hadiths('tirmidhi'); SP={H[j][0]:(r[0],r[1],'own') for j,r in R.items() if ok(r)}
    for h,(a,b) in pk('tuh_x').items(): SP.setdefault(h,(a,b,'part'))
    own=pk('own')
    for h,(a,b,kd) in SP.items():
        X[('tuhfa6',a*100+min(b-a,99))]=('',trim('tuhfa',[tuple(P[x][:4]) for x in range(a,b+1)]),[]); L[h].append(('tuhfa6',a*100+min(b-a,99),kd))
    P,B,res,g,_=pk('bab_nawawi'); MC=pk('muslim_ch'); m={h:r[0] for n,r in res.items() for h in g[n]}; m.update(MC)
    for h,c in muslim_place(B,res,g,P,MC).items():   # numbers repeated in another chapter: the chapter the hadith stands in comes first
        m[h]=c[0]
        for k in c[1:]: L2[h]=k; X[('nawawi6',k)]=('',trim('nawawi',[tuple(P[x][:4]) for x in range(B[k][0],B[k][1]+1)]),[])
    for h,k in m.items(): X[('nawawi6',k)]=('',trim('nawawi',[tuple(P[x][:4]) for x in range(B[k][0],B[k][1]+1)]),[]); L[h].append(('nawawi6',k,'bab'))
    P=load('sindimajah')
    X[('sindimajah6',33428)]=('',[tuple(P[x][:4]) for x in (12054,12055)],[]); L[33428].append(('sindimajah6',33428,'own'))
    t=P[14229]; X[('sindimajah6',34153)]=('',[(0,t[1][t[1].index('قوله: (فذلك'):],t[2],t[3])],[]); L[34153].append(('sindimajah6',34153,'own'))
    D_=pk('docs2'); seen={}
    for h,d in D_.items():
        if not d.get('ok',True): continue
        k=(d['b'],id(d['body']) if d['b']=='nayl' else h)
        key=seen.setdefault(k,h); X[(d['b'],key)]=(d['num'].split('|')[0] if isinstance(d['num'],str) else str(d['num']),trim(d['b'],[tuple(q[:4]) for q in d['body']]),[]); L[h].append((d['b'],key,'doc'))
    print('text only, no comment',NOCOM); pickle.dump(L2,open(W+'bab2.pkl','wb')); return X,L
if __name__=='__main__':
    X,L=all_entries(); pickle.dump((X,dict(L)),open(W+'ents.pkl','wb')); O=pk('own'); V=set().union(*[v4have(b) for b in V4]); n=[h for h in O if h not in L and h not in V]; print('own dropped',n); pickle.dump({h:v for h,v in O.items() if h not in n},open(W+'own.pkl','wb'))
    c=collections.defaultdict(list)
    for (s,k),(n,b,l) in X.items(): c[s].append(sum(len(p[1]) for p in b))
    for s,v in c.items(): v.sort(); print(s,len(v),'chars',sum(v),'median',v[len(v)//2],'max',v[-5:],'under60',sum(x<60 for x in v))
