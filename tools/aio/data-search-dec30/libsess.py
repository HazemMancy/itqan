import sys;sys.path[:0]=["/home/user/w/s"];import sess,numpy as np,multiprocessing as mp,collections,pickle
def job(k):
    O={}
    for i in range(4):O.update(pickle.load(open(f"/home/user/w/rep/qalun-{i}.pkl","rb")))
    seen=set();R=[]
    for n,f in enumerate(sorted(f for f in O if O[f][2] is not None)):
        if O[f][1] in seen:continue
        seen.add(O[f][1])
        if n%4!=k:continue
        x=sess.Session([(83,1),(83,2),(83,3)]);L=O[f][2].astype(np.float32)
        for t in range(0,len(L),6):x.feed(L[t:t+6])
        R.append((f,[(o["word"],round(o["score"],1),o["kind"],o["sym"],o["late"]) for o in x.out]))
    return R
if __name__=="__main__":
    with mp.Pool(4) as p:R=sum(p.map(job,range(4)),[])
    pickle.dump(R,open("/home/user/w/rep/libsess.pkl","wb"))
    W=[w for a in(1,2,3) for w in sess.J.REF[83,a]["w"]];c=collections.Counter();k=collections.defaultdict(collections.Counter)
    for f,o in R:
        for w in {x[0] for x in o}:c[w]+=1
        for x in o:k[x[0]][x[2],x[3]]+=1
    n=len(R);print(n,"clips",len({f.split("-")[0] for f,_ in R}),"people; none",sum(not o for _,o in R),"alerts/100 words %.2f"%(100*sum(c.values())/n/len(W)))
    for w in range(len(W)):print(w,W[w],c[w],"%.1f%%"%(100*c[w]/n),k[w].most_common(5))
