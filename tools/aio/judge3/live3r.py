import pickle,numpy as np
R=pickle.load(open("/home/user/w/rep/live3.pkl","rb"));S=("wa","ikh","phone","clean");X=np.array([r[6] for r in R]);b=np.array([r[1] for r in R]);s=np.array([r[0] for r in R]);e=np.array([r[4] for r in R]);e2=np.array([r[5] for r in R])
def show(f,at,nm):print("%-46s"%nm,{q:"false %.1f caught %.0f"%(100*f[(s==q)&~b].mean(),100*f[(s==q)&b].mean()) for q in S},"delay of the caught, s: median %.2f p90 %.2f"%tuple(np.percentile(at[f&b],[50,90])))
for t in(-1,-.5,0,.5):
    show(X[:,3]>t,(e2-e+6)*.04,"after the next word, limit %.1f"%t)
for i,d in enumerate((3,6,9)):show(X[:,i]>0,np.full(len(b),d*.04),"alone %.2f s after its end, limit 0"%(d*.04))
for d,i in((3,0),(6,1),(9,2)):
    for h in(1,2,3):
        a=X[:,i]>h;f=a|(X[:,3]>0);show(f,np.where(a,d*.04,(e2-e+6)*.04),"at once if over %d, else next word (%.2f)"%(h,d*.04))
