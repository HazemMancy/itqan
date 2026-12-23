"""Cuts and matches: rab.pkl {key: (vol, first page, last page, paragraphs)}, and hadith -> [(key, chain score, text score)]"""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from rabbani import *; from decide2 import *
END=(22,None)
SAN=re.compile(r'\(? ?سند[هة] ?\)'); CUE=re.compile(r'\(? ?(?:غريب[هة]|تخريج[هة]) ?\)|(?<= )(?:الخ|إلخ|الح)(?= |$)|[-("]? ?الحديث ?["\)]')
TR=set('حدثنا حدثني ثنا انا نا انبانا انباني اخبرنا اخبرني قال قالا قالوا عن سمعت سمع يقول يحدث يعني ح انه ان انها حدثه حدثهم اخبره حدثته ابي وحدثنا الخ'.split())
def names(ts): return [w for w in ts if w not in TR and len(w)>1]
def cut():
    V=streams(); E=[]
    for v,d in V.items():
        n=d['n']; S=[m for m in SAN.finditer(n)]; st=[]
        for m in S:
            b=n[max(0,m.start()-110):m.start()]; k=[q for q in re.finditer(r'\((\d+)\)|\* ?|\(ز\)|\((?:خط|قط|ز خط)\)',b)]
            num=[q for q in re.finditer(r'\((\d+)\)',b)]
            i=m.start()-len(b)+(num[-1].start() if num else (b.rfind('. ')+2 if '. ' in b else len(b)))
            st.append((max(i,st[-1][1] if st else 0),m.end(),int(num[-1].group(1)) if num else None))
        for j,(a,b,k) in enumerate(st):
            z=st[j+1][0] if j+1<len(st) else len(n); t=n[b:z]
            c=CUE.search(t); ce=c.start() if c else min(len(t),300)
            if ce>900: ce=300
            y=re.search(r'\(? ?زوائد الباب',t)
            if y: t=t[:y.start()]
            E.append(dict(v=v,p=at(d['np'],a),q=at(d['np'],b+max(0,len(t)-2)),k=k,a=b,z=b+len(t),chain=t[:ce],body=t[ce:],text=t))
    return V,E
if __name__=='__main__':
    V,E=cut(); print(len(E))
    pickle.dump((V,E),open('/home/claude/w/rabcut.pkl','wb'))
    # the completion after al-Sa'ati's death: where his own notes stop
    d=V[22]
    for m in re.finditer(r'جرير',d['m']): print(at(d['mp'],m.start()),d['m'][max(0,m.start()-80):m.start()+90])
    AH=[h for h,o in out.items() if o['b']=='ahmad']; NC={h:names(out[h]['c']+out[h]['n']) for h in AH}
    I2=collections.defaultdict(set)
    for h,c in NC.items():
        for g in zip(c,c[1:]): I2[g].add(h)
    MW={v:[(p,None) for p in ()] for v in V}
    pm={}
    for v,p,t in pages():
        m=t.partition('__________')[0]; pm[(v,p)]=set(st_ for st_ in (st(w) for w in toks(m)))
    M=collections.defaultdict(list); un=0
    for i,e in enumerate(E):
        c=names(toks(e['chain']))
        if len(c)<4: un+=1; continue
        cnt=collections.Counter()
        for g in zip(c,c[1:]):
            s=I2.get(g,())
            if len(s)<4000:
                for h in s: cnt[h]+=1/ (len(s)**.5)
        win=set().union(*[pm.get((e['v'],q),set()) for q in range(e['p']-1,min(e['q'],e['p']+3)+1)])
        for h,_ in cnt.most_common(60):
            x=NC[h][:len(c)+4]; sm=difflib.SequenceMatcher(None,c,x,autojunk=False); l=sum(b.size for b in sm.get_matching_blocks())
            s1=l/max(1,min(len(c),len(NC[h]))); s0=l/len(c)
            if s0<.55: continue
            cc=set(C[h]); w=sum(IDF[z] for z in cc) or 1; s2=sum(IDF[z] for z in cc if z in win)/w
            M[i].append((round(s0,2),round(s1,2),round(s2,2),len(cc),h))
    print('no chain',un,'entries with candidates',len(M)); pickle.dump(dict(M),open('/home/claude/w/rabm.pkl','wb'))
    for a in (.6,.7,.8,.9):
        for b in (.5,.6,.7,.8): 
            hs={h for v in M.values() for s0,s1,s2,n,h in v if min(s0,s1)>=a and s2>=b and n>=3}; es=sum(any(min(s[0],s[1])>=a and s[2]>=b and s[3]>=3 for s in v) for v in M.values()); print(a,b,len(hs),es)
