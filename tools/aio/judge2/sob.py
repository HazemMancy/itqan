import os,json,re,sys,collections,numpy as np;os.environ["HF_HOME"]="/home/user/w/hf/home";sys.dont_write_bytecode=True
from huggingface_hub import snapshot_download
sys.path[:0]=["s","/home/claude/itqan/tools/student","/home/claude/itqan/training"]
import librosa,aio_real as R;Q=R.K.text()
src=open("s/retasy.py").read();exec(src[src.index("def nb"):src.index("name=")])
os.makedirs("sb",exist_ok=True);out=[];C=collections.Counter()
for d in("quran-recitation-errors","quran-recitation-errors-test"):
    p=snapshot_download("sobolev210/"+d,repo_type="dataset",local_dir="sob/"+d,max_workers=4)
    for i,l in enumerate(open(p+"/metadata.jsonl")):
        o=json.loads(l);C[d,o["riwayah"],bool(o["errors"]),o["reviewer_id"]=="not reviewed"]+=1
        if o["riwayah"]!="Hafs":continue
        t=nb(o["text"]);s=int(o["surah"]);best=None
        z=[(a,k,w) for a in range(1,287) if (s,a) in Q for k,x in enumerate(Q[s,a]) for w in nb(x)[:1]]
        for st in range(len(z)-len(t)+1):
            e=sum(z[st+j][2]!=t[j] for j in range(len(t)))
            if best is None or e<best[0]:best=(e,st)
        if not t or best is None or best[0]>len(t)//4:C["nomatch",o["text"][:40]]+=1;continue
        r=z[best[1]:best[1]+len(t)];bad={nb(k)[0]:v for k,v in o["errors"].items() if nb(k)}
        x,_=librosa.load(p+"/"+o["file_name"],sr=16000)
        n=f"{'t' if d.endswith('test') else 'r'}{i}"
        if len(x)>28*16000 or len(x)<8000:C["length"]+=1;continue
        x.astype(np.float16).tofile(f"sb/{n}.f16");m=[bad.get(w) for *_,w in r]
        if o["errors"] and not any(m):C["mark not placed",str(o["errors"])]+=1
        out.append(dict(n=n,words=[[s,a,k] for a,k,_ in r],marks=m,rev=o["reviewer_id"]!="not reviewed",rec=o["recording_id"],pub=o["mushaf_publisher"],sec=len(x)/16000,err=o["errors"]))
json.dump(out,open("sb/list.json","w"),ensure_ascii=False);print(len(out),sum(o["sec"] for o in out)/3600,sum(1 for o in out for m in o["marks"] if m),len({o["rec"] for o in out}),"reviewed",sum(o["rev"] for o in out));print(C)
