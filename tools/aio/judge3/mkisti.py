# vectors for the isti'adha: the first seconds of real recitations that begin with it (nurlingo events, CC BY 4.0)
import sys;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"];P=sys.modules.get("__main__") if hasattr(sys.modules.get("__main__"),"add") else __import__("mkpk");import sess,sess_v2,numpy as np,json,pyarrow.parquet as pq,aio_real as R,r2ev,glob
sess_v2.SC=sess.SC;C=[("test-064",15),("test-031",14),("test-106",16),("test-047",13),("train-107",14),("test-071",13),("train-083",14),("test-030",14),("test-004",14),("train-120",14)]
def ay(c):return list(dict.fromkeys((int(u["ayah_id"][:3]),int(u["ayah_id"][3:])) for u in r2ev.C[c]["units"] if u["ayah_id"]))
X={}
for p in glob.glob(r2ev.d+"/audio/*.parquet"):
    for bt in pq.ParquetFile(p).iter_batches(1):
        r=bt.to_pylist()[0]
        if r["case_id"] in dict(C):X[r["case_id"]]=np.asarray(R.sound(r["audio"]),np.float32)
def cut(x,s):                                       # at the quietest 0.2 s within 2 s of s
    n=int(s*16000);x=x[:n+32000];e=[(np.abs(x[i:i+3200]).mean(),i) for i in range(max(0,n-32000),len(x)-3200,800)];return x[:min(e)[1]+1600] if e else x
if __name__=="__main__":
    keep=set(sys.argv[1:]);S2=sess_v2.Session
    for c,s in C:
        x=cut(X[c],s);A=ay(c)
        if keep and c not in keep:continue
        P.V.clear();y=np.concatenate([x,np.zeros(32000,np.float32)]);lp=P.O.logp(y);o=S2(A,0,None)
        for t in range(0,len(lp),6):o.feed(lp[t:t+6])
        n=sess.Session(A,0,None)
        for t in range(0,len(lp),6):n.feed(lp[t:t+6])
        print(c,A[:2],"%.1f s"%(len(x)/16000),"old",[(z["word"],z["kind"],round(z["score"],1)) for z in o.out],"new",[(z["word"],z["kind"],round(z["score"],1)) for z in n.out],"last word",n.seg and n.idx[n.seg[-1][0]])
