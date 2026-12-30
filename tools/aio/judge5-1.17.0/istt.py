import sys;sys.path[:0]=["/home/user/w/s"];import sess,sess_v5,numpy as np,collections
sess_v5.K=sess.K
z=np.load("/home/user/w/rep/istlong.npz");C=collections.Counter()
for n in z.files:
    r,q,k,p=n.split("|");s,a=map(int,q.split(":"));k=int(k);L=z[n].astype(np.float32);row=[]
    for M in(sess_v5,sess):
        S=M.Session([(s,a+i) for i in range(1 if s==2 else k)],0,None,True,True)
        for t in range(0,len(L),6):S.feed(L[t:t+6])
        o=[(x["word"],x["kind"],round(float(x["score"]),1)) for x in S.out];C[p,M.__name__]+=len(o);row.append(o)
    if row[0] or row[1]:print(n,row)
print(C)
