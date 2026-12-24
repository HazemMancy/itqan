"""The Musnad's repeated hadiths: al-Sa'ati explains a hadith once, so its repeats lead to the one he explains."""
import sys;sys.path.insert(0,'/home/claude/w/scripts')
from decide2 import *
from calib_w import bag,SC; from nopair import NO
if __name__=='__main__':
    X2,H2=pickle.load(open('/home/claude/w/rab.pkl','rb')); T=pickle.load(open('/home/claude/w/links.pkl','rb')); D3A=pickle.load(open('/home/claude/w/dec_ref.pkl','rb'))
    AH=[h for h in out if out[h]['b']=='ahmad' and h not in H2]; S={}
    left=[h for h in AH if h not in BARE and len(SC[h])>=3]
    for x,r in cross(left,set(H2)).items():
        c=[]
        for p in r:
            y=p[0]
            if y in BARE or (x,y) in NO or agree(x,y) is not True: continue
            k=rule(p); a,b,w,m=bag(x,y)
            if k in('a','b','s') : c.append((2+min(a,b),y))
            elif w>=20 and min(a,b)>=.45: c.append((min(a,b),y))
        if c: S[x]=(max(c)[1],'same')
    # one more step: a repeat of a repeat, only where the texts are plainly one
    for x,r in cross([x for x in left if x not in S],set(S)).items():
        c=[(p[1]+p[2],p[0]) for p in r if p[0] not in BARE and agree(x,p[0]) is True and rule(p) in('a','s')]
        if c: S[x]=(S[max(c)[1]][0],'same')
    def go(y,n=0): return y if y in H2 else S[y][0] if y in S else go(D3A[y],n+1) if y in D3A and n<12 else None
    for x,y in D3A.items():
        if out[x]['b']=='ahmad' and x not in H2 and x not in S:
            z=go(y)
            if z: S[x]=(z,'ref')
    pickle.dump(S,open('/home/claude/w/rabsib.pkl','wb')); none={h for h,r in T.items() if not r and out[h]['b']=='ahmad'}
    print(len(S),'none',len(none),'own',len(none&set(H2)),'repeat',len(none&set(S)),'left',len(none-set(H2)-set(S)))
