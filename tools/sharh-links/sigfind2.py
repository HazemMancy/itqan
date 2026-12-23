import os; os.environ.update(ET='etext_all',SG='sig_all')
from sigvia import *
weak,none,F=pickle.load(open(W+'sigfind.pkl','rb')); S2=pickle.load(open(W+'sigC.pkl','rb')); P=pickle.load(open(W+'sigvia.pkl','rb'))[0]
MEM=collections.defaultdict(set)
for x,s in zip(P,S2):
    if s in'DVNPM' and x[2]!='text': MEM[x[1]].add(x[0])
for k in K:
    if k[1] in CC and (k[0].endswith(('-v4','-v5')) or k[1]>=900000): MEM[k].add(k[1])
def best(h,k):
    r=[]
    for y in MEM[k]:
        if y!=h and y in CC: r.append((sahabi.same(h,y) is True,round(sum(wsim(h,y))/3,2),y,[round(q,2) for q in wsim(h,y)]))
    r.sort(key=lambda x:(-(x[1]+.15*x[0]),)); return r[0] if r else None
if __name__=='__main__':
    print('no owner',collections.Counter(k[0] for k in K if not MEM[k]))
    res={}
    for h in weak+none:
        c=[]
        for q in F.get(h,())[:10]:
            if q[0]<.3: break
            b=best(h,q[1]); c.append((q,b))
        res[h]=c
    pickle.dump(res,open(W+'sigf2.pkl','wb'))
    for n,l in(('weak',weak),('none',none)):
        c=collections.Counter()
        for h in l:
            g='none'
            for q,b in res[h]:
                if q[0]>1 and b and b[0] and b[1]>=.5: g='A same comp'; break
                if q[0]>1 and b and not b[0] and min(b[3])>=.6: g='B text'; 
                elif g=='none' and q[0]>1: g='C'+('' if b else ' noowner')
            c[out[h]['b'],g]+=1
        print(n,sorted(c.items()))
