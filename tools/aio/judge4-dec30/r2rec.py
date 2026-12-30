# fresh test: whole passages of the two people of the events set, live session over the passage -> rep/rec-ev.pkl
import sys,json,io,pickle,re;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"];from r2ev import *
import rec,numpy as np,torch,multiprocessing as mp,aio_real as R,aio4_model as M,judge2 as J;torch.set_num_threads(1)
def ay(c):
    L=[]
    for u in c["units"]:
        if u["ayah_id"]:q=(int(u["ayah_id"][:3]),int(u["ayah_id"][3:]));L+=[q] if q not in L else []
    return L
def job(k):
    m=M.load("/home/user/w/ctr/fr4.pt").eval();out=[]
    for i,r in enumerate(x for p in sorted(glob.glob(d+"/audio/*.parquet")) for x in pq.read_table(p).to_pylist()):
        if i%4!=k:continue
        c=C[r["case_id"]];L=ay(c)
        if not L or any(q not in J.REF for q in L):continue
        x=np.asarray(R.sound(r["audio"]),np.float32);lp=np.concatenate([M.read(m,x[a:a+60*16000],6)[:1500 if a+60*16000<len(x) else None] for a in range(0,len(x),60*16000)]) 
        W=[(s,a,w) for s,a in L for w in range(len(J.REF[s,a]["w"]))];bad=[False]*len(W);cnt={q:0 for q in L}
        for e in c["events"]:
            f=e.get("reference") or {}
            if not f.get("ayah_id"):continue
            q=(int(f["ayah_id"][:3]),int(f["ayah_id"][3:]));a,b=f["span"]
            for w in range(a,max(b,a+1)):
                if (q+(w,)) in W:bad[W.index(q+(w,))]=e["label"]
        out.append((r["case_id"],r["reciter"],W,bad,c["transcript"],rec.go(lp,L,0,None),len(x)/16000))
    return out
if __name__=="__main__":
    with mp.Pool(4) as p:O=sum(p.map(job,range(4)),[])
    pickle.dump(O,open("/home/user/w/rep/rec-ev.pkl","wb"));print(len(O),sum(o[6] for o in O)/60,collections.Counter((o[1],str(b)) for o in O for b in o[3]))
    q={w[:2] for o in O for w in o[2]}|{(o["s"],o["a"]) for o in json.load(open("/home/user/w/rs/list.json")) if o["label"] in("correct","in_correct") and o.get("s")}
    T={(o["s"],o["a"]) for f in("wa","ct2") for o in json.load(open(f"/home/user/w/{f}/list.json"))};json.dump(sorted(q-T),open("/home/user/w/hd/extra.json","w"));print("ayat",len(q),len(q-T))
