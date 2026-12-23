import os; from sig import *; import multiprocessing as mp,time
O=pickle.load(open(W+os.environ.get('ET','etext')+'.pkl','rb')); K=sorted(O)
def f(k): return bag(O[k],k[0]),full(O[k])
if __name__=='__main__':
    t0=time.time()
    with mp.Pool(4) as p: B=p.map(f,K,chunksize=200)
    E1=mat([b[0] for b in B]); E2=mat([b[1] for b in B])
    GD=sp.diags(G.astype(np.float32)); HT=(HB@GD).T.tocsc()
    top=[]
    for a in range(0,len(K),1000):
        S=(E1[a:a+1000]@HT).toarray()
        # shared weight, less a little for what the hadith has and the passage never quotes
        LE=np.asarray(E1[a:a+1000]@G).ravel()[:,None]
        t=S/(LE*.25+S*.25+.5*HW[None,:]+3)
        ix=np.argpartition(-t,20,axis=1)[:,:20]
        for i in range(len(S)):
            o=sorted(ix[i],key=lambda j:-t[i,j]); top.append([(HH[j],float(t[i,j]),float(S[i,j])) for j in o])
    pickle.dump((K,E1,E2,top),open(W+os.environ.get('SG','sig')+'.pkl','wb')); print(time.time()-t0)
