import sys,json,glob,collections,io;sys.path[:0]=["/home/user/w/s","/home/claude/itqan/training"]
import pyarrow.parquet as pq
d=glob.glob("/home/user/w/hf/home/hub/datasets--nurlingo--quran-recitation-events/snapshots/*")[0];C={}
for p in glob.glob(d+"/data/*.jsonl"):
    for l in open(p):r=json.loads(l);C[r["case_id"]]=r
A={}
for p in glob.glob(d+"/audio/*.parquet"):
    t=pq.read_table(p)
    if not A:print(t.schema.names)
    for r in t.select(["case_id","reciter"]).to_pylist():A[r["case_id"]]=r["reciter"]
if __name__=="__main__":
    print(collections.Counter(A.values()));K=collections.Counter()
    c=next(C[k] for k in A if A[k]=="R2" and len(C[k].get("events",[]))>1);print(json.dumps({k:v for k,v in c.items() if k!="units"},ensure_ascii=False)[:2500])
    for k,r in A.items():
        for e in C[k].get("events",[]):K[r,e.get("type",e.get("event_type"))]+=1
    print(K)
