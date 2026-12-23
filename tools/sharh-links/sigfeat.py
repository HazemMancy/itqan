from sigcal import *; import multiprocessing as mp
import nopair, sahabi
POS=[(h,(s,e),k,v) for h,r in T.items() for k,s,e,v in r]
E_of=collections.defaultdict(list)
for h,k,kd,v in POS: E_of[h].append(k)
random.seed(7)
def negs():
    N=[]
    old=pickle.load(open('/home/claude/w/links_before.pkl','rb'))
    for h,y in nopair.BADY.items():
        for x in old[h]:
            if x[0] not in('own','bab') and (x[3]==y or x[3]==0 and x[2]==y): N.append(('41',h,(x[1],x[2])))
    P=[p for p in POS if p[1][0]!='rabbani' and len(CC.get(p[0],()))>=3]; 
    for h,k,kd,v in random.sample(P,3000):
        b=out[h]['b']; o=[y for y in range(h-6,h+7) if y!=h and y in E_of and out[y]['b']==b and max(sim(h,y))<.5]
        if o: 
            y=random.choice(o); k2=random.choice(E_of[y])
            if k2 not in E_of[h] and k2[0]!='rabbani' and k2 in PK: N.append(('chapter',h,k2))
    ix=collections.defaultdict(list)
    for h in E_of:
        a,p=sahabi.N(h)
        for c in a: ix[c].append(h)
    for h,k,kd,v in random.sample(P,2500):
        a,p=sahabi.N(h); o=[y for c in a for y in random.sample(ix[c],min(400,len(ix[c]))) if y!=h]
        o=[(max(sim(h,y)),y) for y in o]; o=[x for x in o if .2<x[0]<.5]
        if o: 
            y=max(o)[1]; k2=random.choice(E_of[y])
            if k2 not in E_of[h] and k2[0]!='rabbani': N.append(('companion',h,k2))
    return N
def f(x): return feat(*x)
if __name__=='__main__':
    N=negs(); print(collections.Counter(x[0] for x in N))
    with mp.Pool(4) as p:
        FP=p.map(f,[(x[0],x[1]) for x in POS],chunksize=300); FN=p.map(f,[(x[1],x[2]) for x in N],chunksize=100)
    pickle.dump((POS,FP,N,FN),open(W+'sigfeat.pkl','wb')); print(len(FP),len(FN))
