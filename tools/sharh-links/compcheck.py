"""Independent check: al-Mizzi files every hadith under its Companion. For linked pairs that he indexes on both sides, is it one Companion?"""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
A,EN,_=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))
def cp(i):
    t=toks(EN[i][1].replace('[صلى الله عليه وسلم]',''))
    if 'مسند' in t[:2]: t=t[t.index('مسند')+1:]; t=t[:t.index('عن')] if 'عن' in t else t
    elif 'عن' in t: t=t[len(t)-t[::-1].index('عن'):]
    k=' '.join(t); return ALIAS.get(k,k)
D1,D2,D3,R=pickle.load(open('/home/claude/w/dec.pkl','rb')); FX=pickle.load(open('/home/claude/w/fathx.pkl','rb'))
c=collections.defaultdict(collections.Counter); L=[]
for nm,D_ in (('d',D1),('fx',FX)):
    for x,v in D_.items():
        y=v[1]
        if x in A and y in A:
            if A[x]==A[y]: c[nm+v[0]]['entry']+=1; continue
            a,b=cp(A[x]),cp(A[y]); same=a==b or a in b or b in a or len(set(a.split())&set(b.split())-{'بن','ابي','عبد','ابو','الله'})>0
            c[nm+v[0]]['comp' if same else 'diff']+=1
            if not same: L.append((nm+v[0],x,y,a,b))
for k in c: print(k,dict(c[k]))
if __name__=='__main__':
    for k,x,y,a,b in L: print(k,x,out[x]['b'][:3],out[x]['num'],a,'//',y,out[y]['b'][:3],out[y]['num'],b,'|',' '.join(out[x]['m'])[:80],'=>',' '.join(out[y]['m'])[:80])
