# long recitation: clips of one reader one after the other, small gaps, through the int8 stream, as the app hears it
import sys;sys.path[:0]=["/home/user/w/s"];import sess,xp,json,numpy as np,multiprocessing as mp,collections,pickle,os
W="/home/user/w/";n=lambda s,a:len(sess.J.REF[s,a]["w"])
def job(a):
    snd,rd,k=a;p=W+f"rep/long/{snd}-{rd}-{k}.npz";L=json.load(open(W+"ct2/list.json"));rng=np.random.default_rng(k);X=[x for x in L if x["r"]==rd];rng.shuffle(X);X=X[:8]
    if not os.path.exists(p):
        os.makedirs(W+"rep/long",exist_ok=True);z=[]
        for x in X:z+=[np.fromfile(W+f"ct2/{x['n']}.{snd}.f32",np.float32),np.zeros(int(16000*rng.uniform(.05,1.2)),np.float32)]
        np.savez(p,lp=xp.Ort(W+"x4/q.onnx",1).logp(np.concatenate(z)).astype(np.float16))
    lp=np.load(p)["lp"];S=sess.Session([(x["s"],x["a"]) for x in X]);bad={};o=0
    for x in X:
        if x["w"]>=0:bad[o+x["w"]]=1
        o+=n(x["s"],x["a"])
    for t in range(0,len(lp),6):S.feed(lp[t:t+6])
    al={}
    for q in S.out:al.setdefault(q["word"],q)
    return snd,rd,k,o,bad,al,[(q["word"],S.W[q["w"]]) for q in al.values()],[int(z[0]) for z in S.seg],len(lp)
if __name__=="__main__":
    N=int(sys.argv[1]);J=[(s,r,k) for s in("clean","phone") for r in("alijaber","hudhaify") for k in range(N)]
    with mp.Pool(4) as p:R=p.map(job,J,1)
    pickle.dump(R,open(W+"rep/seslong.pkl","wb"))
    for s in("clean","phone"):
        Q=[r for r in R if r[0]==s];g=sum(r[3]-len(r[4]) for r in Q);f=sum(sum(w not in r[4] for w in r[5]) for r in Q);b=sum(len(r[4]) for r in Q);c=sum(sum(w in r[4] for w in r[5]) for r in Q)
        print(s,"passages",len(Q),"min %.0f"%(sum(r[8] for r in Q)*.04/60),"right",g,"false %.2f%%"%(100*f/g),"wrong",b,"caught",c,"lost at the end",sum(r[7][-1]<r[3]-2 for r in Q))
        for r in Q:
            for w,q in r[5].items():
                if w not in r[4]:v=r[6][list(r[5]).index(w)][1];print("   ",r[1],r[2],v,sess.J.REF[v[0],v[1]]["w"][v[2]],q["kind"],q["late"],round(q["score"],1),"".join(sess.J.V[i]+" " for i in q["sym"]))
