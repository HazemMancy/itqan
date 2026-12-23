"the rule: does the passage itself show that it explains this hadith? A plain weighing learnt from true links and planted wrong ones"
import pickle,numpy as np,collections
from scipy.optimize import minimize
def vec(f):
    return [f['r'],f['f'],f['rb'],f['rb1'],min(f['q'],1),np.log1p(f['b1']),np.log1p(f['b2']),np.log1p(f['S']),np.log1p(f['H']),f['p'],f['r']*f['q'],f['rb']*np.log1p(f['b2'])]
if __name__=='__main__':
    P,FP,N,FN=pickle.load(open('/home/claude/w/sigfeat.pkl','rb')); rng=np.random.default_rng(3)
    I=[i for i,x in enumerate(P) if x[2] in('own','same') and x[1][0] not in('rabbani','sindinasai-v4','suyuti','nawawi6')]
    A=np.array([vec(FP[i]) for i in I]); B=np.array([vec(f) for f in FN]); kind=np.array([x[0] for x in N])
    X=np.vstack([A,B]); y=np.r_[np.ones(len(A)),np.zeros(len(B))]; m,s=X.mean(0),X.std(0); Z=np.c_[(X-m)/s,np.ones(len(X))]
    w=np.r_[np.full(len(A),.5/len(A)),np.where(kind=='chapter',.1/2235,np.where(kind=='41',.15/41,.25/1468))]
    tr=rng.random(len(X))<.5
    def L(b,t=tr):
        z=Z[t]@b; yy=y[t]; ww=w[t]; return (ww*np.logaddexp(0,np.where(yy==1,-z,z))).sum()*2+1e-4*(b[:-1]**2).sum()
    b=minimize(L,np.zeros(Z.shape[1]),method='L-BFGS-B').x; z=Z@b
    te=~tr; zp=z[:len(A)]; zn=z[len(A):]; tp=te[:len(A)]; tn=te[len(A):]
    for thr in (0,1,2,2.5,3,3.5,4,5):
        print(thr,'true links kept %.3f'%(zp[tp]>thr).mean(),*['%s caught %d/%d'%(k,(zn[(kind==k)&(tn|(kind=='41'))]<=thr).sum(),((kind==k)&(tn|(kind=='41'))).sum()) for k in('41','chapter','companion')])
    pickle.dump((m,s,b),open('/home/claude/w/sigrule.pkl','wb'))
    al=np.array([vec(f) for f in FP]); za=np.c_[(al-m)/s,np.ones(len(al))]@b
    for thr in (2,3,4):
        c=collections.defaultdict(list)
        for x,q in zip(P,za): c[(x[1][0],x[2])].append(q>thr)
        print(thr,'all',(za>thr).mean(),{k:(len(v),round(sum(v)/len(v),2)) for k,v in sorted(c.items()) if len(v)>150})
    o=[(round(float(q),1),x[0],x[1],x[2]) for x,q in zip(N,zn) if q>2]; o.sort(reverse=True); pickle.dump(o,open('/tmp/negpass.pkl','wb')); print(len(o),o[:12])
