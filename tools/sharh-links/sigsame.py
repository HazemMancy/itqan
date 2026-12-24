"are two texts one hadith? learnt from al-Mizzi's index: his number joins the narrations that are one hadith"
from sigvia import *; from scipy.optimize import minimize; import difflib
import cross2
MZ=pickle.load(open(W+'ashraf.pkl','rb'))[0]
def run(h,y):
    a,b=CC[h],CC[y]; sm=difflib.SequenceMatcher(None,a,b,autojunk=False); bl=[x for x in sm.get_matching_blocks() if x.size]
    I=lambda s:sum(IDF.get(w,0) for w in s)
    return (max((I(a[x.a:x.a+x.size]) for x in bl),default=0), sum(I(a[x.a:x.a+x.size]) for x in bl), sum(x.size for x in bl)/max(1,min(len(a),len(b))))
def fv(h,y):
    a,b,c=wsim(h,y); a2,b2,c2=b,a,wsim(y,h)[2]; r,o,m=run(h,y); lo,hi=min(a,b),max(a,b)
    H=min(HW[PH[h]],HW[PH[y]]); X=max(HW[PH[h]],HW[PH[y]])
    return [lo,hi,min(c,c2),max(c,c2),math.log1p(r),math.log1p(o),m,math.log1p(H),math.log1p(X),lo*max(c,c2)]
def Z(h,y):
    m,s,b=RULE; return float(np.r_[(np.array(fv(h,y))-m)/s,1]@b)
RULE=pickle.load(open(W+'sigsame.pkl','rb')) if os.path.exists(W+'sigsame.pkl') else None
cmpn=collections.defaultdict(list)
for h in MZ:
    if h in PH and len(CC[h])>=2 and h<34154:
        k=cross2._mz(MZ[h]); 
        if k: cmpn[k].append(h)
def job(h):
    k=cross2._mz(MZ[h]); o=[y for y in cmpn[k] if y!=h and out[y]['b']!=out[h]['b']]
    if len(o)>700: o=random.Random(h).sample([y for y in o if MZ[y]!=MZ[h]],600)+[y for y in o if MZ[y]==MZ[h]]
    t={}
    for y in o:
        s=sum(sim(h,y)); e=MZ[y]==MZ[h]
        if s>t.get(e,(0,0))[0]: t[e]=(s,y)
    return [(e,h,y,fv(h,y)) for e,(s,y) in t.items() if s>.5]
import cross2
if __name__=='__main__':
    random.seed(5); A=[h for v in cmpn.values() for h in v]; A=random.sample(A,9000)
    with mp.Pool(4) as p: R=[x for r in p.map(job,A,chunksize=100) for x in r]
    X=np.array([x[3] for x in R]); y=np.array([x[0] for x in R],float); print(len(R),y.mean()); m,s=X.mean(0),X.std(0); Q=np.c_[(X-m)/s,np.ones(len(X))]; tr=np.arange(len(X))%2==0
    b=minimize(lambda b:np.logaddexp(0,np.where(y[tr]==1,-Q[tr]@b,Q[tr]@b)).mean()+1e-4*(b[:-1]**2).sum(),np.zeros(Q.shape[1])).x; z_=Q@b
    for t in(-1,0,1,2,3,4,5): print(t,'one hadith kept %.3f'%(z_[(~tr)&(y==1)]>t).mean(),'others passed %.4f'%(z_[(~tr)&(y==0)]>t).mean())
    pickle.dump((m,s,b),open(W+'sigsame.pkl','wb')); RULE=(m,s,b)
    print('the 41:',sorted(round(Z(h,y),1) for h,y in nopair.BADY.items() if y in CC and h in CC))
    w=[(round(q,1),x[1],x[2]) for q,x in zip(z_,R) if not x[0]]; w.sort(reverse=True)
    for q,h,y in w[:12]: print(q,MZ[h],MZ[y],'|',' '.join(out[h]['m'][:22]),'|',' '.join(out[y]['m'][:22]))
