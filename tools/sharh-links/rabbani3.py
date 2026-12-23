"""Scores the matches by the hadith's own words standing together on al-Sa'ati's page, and keeps the best entry for each hadith."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from rabbani2 import *
if __name__=='__main__':
    V,E=pickle.load(open('/home/claude/w/rabcut.pkl','rb')); M=pickle.load(open('/home/claude/w/rabm.pkl','rb')); T=pickle.load(open('/home/claude/w/links.pkl','rb'))
    pp={}
    for v,p,t in pages():
        c=[st(w) for w in content(toks(t.partition('__________')[0]))]; pp[(v,p)]=c
    B={}
    for i,v in M.items():
        e=E[i]
        if (e['v'],e['p'])>=(22,212) or e['v']>22: continue      # al-Sa'ati died here; the rest is by those who completed the book
        seq=[]
        for q in range(e['p']-1,min(e['q'],e['p']+3)+1): seq+=pp.get((e['v'],q),[])
        two=set(zip(seq,seq[1:]))|set(zip(seq,seq[2:]))
        for s0,s1,s2,n,h in v:
            c=C[h]; g=list(zip(c,c[1:])); s3=sum(x in two for x in g)/len(g) if g else 0
            B.setdefault(h,[]).append((round(min(s0,s1)+s2+s3,2),s0,s1,s2,round(s3,2),n,i))
    for h in B: B[h].sort(reverse=True)
    pickle.dump(B,open('/home/claude/w/rabbest.pkl','wb')); print(len(B))
    none={h for h,r in T.items() if not r}
    for a in (.55,.6,.7,.8):
        for b in (.4,.5,.6,.7,.8): 
            hs=[h for h,v in B.items() if min(v[0][1],v[0][2])>=a and v[0][4]>=b]; print(a,b,len(hs),'none among',sum(h in none for h in hs))
