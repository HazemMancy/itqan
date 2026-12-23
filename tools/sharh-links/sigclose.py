"closing the circle: a hadith already shown to be this passage's vouches for its own repeats; a narration 'like it' for the one before it; a chapter for what stands inside it"
from sigown import *
S2=pickle.load(open(W+'sigS.pkl','rb')); MZ=pickle.load(open(W+'ashraf.pkl','rb'))[0]
def mz(h): 
    x=MZ.get(h); return x
OKC='DVNPMTC'
for i,(x,s) in enumerate(zip(P,S2)):
    if s=='v': S2[i]='V'
mem=collections.defaultdict(set)
for x,s in zip(P,S2):
    if s in OKC: mem[x[1]].add(x[0])
def same_text(h,y):
    a,b,c=wsim(h,y); n=HW[PH[h]]
    return (a>=.75 and b>=.35 and c>=.6) or (a>=.6 and b>=.6 and c>=.5) or (a>=.9 and c>=.8 and n>=18)
REF=re.compile(r'(?:مثله|نحوه|بمثله|بنحوه|بمعناه|معناه|بهذا الاسناد|بهذا|فذكر|فذكره|مثل|نحو|بمثل|بنحو|كنحو|مثل ذلك|الحديث|غير ان)')
def go():
    n=collections.Counter()
    for i,(x,r) in enumerate(zip(P,R)):
        if S2[i]!='-': continue
        h,k,kd,v=x; t=None
        cand=set(mem[k])|({r['y']} if r['y'] in CC else set())
        if kd=='bab':
            if out[h]['b']=='muslim' and any(q in mem[k] for q in(h-1,h-2,h-3)) and any(q in mem[k] for q in(h+1,h+2,h+3)): t='N'
            elif NUM[h][1] and any(NUM.get(q,(0,0))[1] and re.match(r'\d+',str(NUM[q][1])) and re.match(r'\d+',str(NUM[q][1]))[0]==(re.match(r'\d+',str(NUM[h][1])) or [''])[0] for q in mem[k] if out[q]['b']=='muslim'): t='N'
        if not t and kd!='ref' and h in CC and len(CC[h])>=2:
            for y in cand:
                if y==h or y not in CC: continue
                if same_text(h,y) and (kd in('text','own','part','bab') or sahabi.same(h,y) is True): t='V'; break
                if kd!='text' and mz(h) and mz(h)==mz(y): t='M'; break
        if kd=='ref' and not t:
            q=v or r['y']
            for q in {v,h-1,h-2,h-3}:
                if q in mem[k] and REF.search(' '.join(out[h]['c'][-6:]+out[h]['n']+out[h]['m'])): t='T'; break
        if t: S2[i]=t; mem[k].add(h); n[t]+=1
    return n
if __name__=='__main__':
    print({type(v) for v in list(MZ.values())[:50]},list(MZ.items())[:2])
    for _ in range(6):
        n=go(); print(n)
        if not n: break
    print(collections.Counter(S2)); pickle.dump(S2,open(W+'sigC.pkl','wb'))
    t=collections.defaultdict(collections.Counter)
    for x,s in zip(P,S2): t[(x[1][0],x[2])][s]+=1
    for k in sorted(t):
        if t[k]['-']>25: print(k,dict(t[k]))
    H=collections.defaultdict(list)
    for x,s in zip(P,S2): H[x[0]].append(s)
    print('hadiths whose first page is confirmed',sum(v[0]!='-' for v in H.values()),'any',sum(any(z!='-' for z in v) for v in H.values()),len(H))
