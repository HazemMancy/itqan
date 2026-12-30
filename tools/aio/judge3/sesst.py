import sys;sys.path[:0]=["/home/user/w/s"];import sess,glob,numpy as np,multiprocessing as mp,collections,pickle,os
os.environ["FULL"]="1"
W="/home/user/w/"
def job(a):
    S,p,k,m=a;sys.argv=["x",S,"fr4@6"];import j2t as Q;z=np.load(p);R=[]
    for n0 in z.files[k::m]:
        q,n=n0.split("|")
        if q!="fr4@6" or n not in Q.M or (S=="ikh" and int(Q.M[n][5][1:])%5):continue
        s,a,lo,hi,bad,who,lab=Q.M[n]
        if hi-lo<2:continue
        L=z[n0];x=sess.Session([(s,a)],lo,hi);L=np.concatenate([L]);
        for t in range(0,len(L),6):x.feed(L[t:t+6])
        g={}
        for o in x.out:g.setdefault(o["word"],o)
        for w in range(lo,hi):R.append((S,bad[w-lo],n,w,s,a,g.get(w)))
        for w in g:
            if not lo<=w<hi:R.append((S,"out",n,w,s,a,g[w]))
    return R
sess.Session.FIT=float(os.environ.get('FIT','-.4'))
if __name__=="__main__":
    m=int(sys.argv[1]);F=[(S,p,0,m) for S in("wa","ikh","phone","clean") for p in glob.glob(W+f"lp2/{S}-fr4@6-*.npz")]
    with mp.Pool(4,maxtasksperchild=1) as p:R=sum(p.imap_unordered(job,F,1),[])
    pickle.dump(R,open(W+"rep/sess.pkl","wb"))
    for S in("wa","ikh","phone","clean"):
        g=[r for r in R if r[0]==S and r[1] is False or r[0]==S and r[1]=="out"];h=[r for r in R if r[0]==S and r[1] is True];d=[(r[6]["at"]-r[6]["end"])*.04 for r in h if r[6]]
        print(S,"right %d false %.2f%% (out %d)"%(len(g),100*np.mean([r[6] is not None for r in g]),sum(r[1]=="out" for r in g)),"wrong %d caught %.0f"%(len(h),100*np.mean([r[6] is not None for r in h])),"delay",np.round(np.percentile(d,[50,90]),2) if d else "",collections.Counter((r[6]["kind"],r[6]["late"]) for r in g if r[6]).most_common(8))
