import sys;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"];from r2rec import *
k=int(sys.argv[1]);m=M.load("/home/user/w/ctr/fr4.pt").eval();out={};i=-1
for p in sorted(glob.glob(d+"/audio/*.parquet")):
    f=pq.ParquetFile(p)
    for bt in f.iter_batches(1):
        r=bt.to_pylist()[0];i+=1
        if i%4!=k:continue
        x=np.asarray(R.sound(r["audio"]),np.float32);out[r["case_id"]]=np.concatenate([M.read(m,x[a:a+60*16000],6)[:1500 if a+60*16000<len(x) else None] for a in range(0,len(x),60*16000)]).astype(np.float16)
np.savez(f"/home/user/w/hd/evall-{k}.npz",**out);print(k,len(out),flush=True)
