# the session over the whole Quran by the four readers: every place's best score -> pl/READER-*.pkl
import os;os.environ["OPENBLAS_NUM_THREADS"]="1"
import sys;sys.path[:0]=["/home/user/w/s"];import sess,numpy as np,glob,pickle,multiprocessing as mp,time;W="/home/user/w/";os.makedirs(W+"pl",exist_ok=True)
def rows(n,k,v):
    L=np.full((len(n),43),np.log(4e-5),np.float32);t=np.repeat(np.arange(len(n)),n);L[t,k]=-v.astype(np.float32)/40;return L
def one(f):
    o=W+"pl/"+f.split("/")[-1][:-4]+".pkl"
    if os.path.exists(o):return 0
    z=np.load(f);s=int(f.split("/")[-1].split("-")[1]);R={}
    for a in sorted(int(k[:-1]) for k in z.files if k.endswith("n")):
        if (s,a) not in sess.J.REF:continue
        L=rows(z[f"{a}n"],z[f"{a}k"],z[f"{a}v"]);S=sess.Session([(s,a)],0,None,True,True);S.log=[]
        for t in range(0,len(L),6):S.feed(L[t:t+6])
        R[a]=([(r[0],r[3],[[(round(x[0],2),x[1]) for x in O] for O in r[4]],[(k,round(v,2)) for k,v in r[5]],[(k,round(d,1),round(ra,1),ov,round(la,2),len(re),re[-1:]) for k,d,ra,ov,la,re in r[6]],r[7]) for r in S.log if r[0]>=0],[(x["word"],x.get("upto"),x["kind"],round(float(x["score"]),2)) for x in S.out])
    pickle.dump(R,open(o,"wb"));return len(R)
if __name__=="__main__":
    F=sorted(glob.glob(W+"pr/*.npz"),key=os.path.getsize)
    if len(sys.argv)>1:F=F[:int(sys.argv[1])]
    t=time.time()
    with mp.Pool(4,maxtasksperchild=8) as p:
        for i,r in enumerate(p.imap_unordered(one,F)):
            if i%20==0:print(i,round(time.time()-t),flush=True)
