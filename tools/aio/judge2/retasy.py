# RetaSy (CC BY 4.0): 16 kHz clips cut to .f32 with a list: surah, ayah(s), label, person
import io,json,re,sys,os,collections,numpy as np,pyarrow.parquet as q,soundfile as sf,librosa
sys.dont_write_bytecode=True;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import aio_real as R
W="/home/user/w/";os.makedirs(W+"rs",exist_ok=True);Q=R.K.text()
def nb(s):
    s=s.replace("ی","ي").replace("ک","ك").replace("ؤ","و")
    return re.sub(r"[^\u0621-\u063a\u0641-\u064a ]","",re.sub("[أإآٱ]","ا",s.replace("ٰ","ا"))).replace("ى","ي").replace("ا","").replace("ء","").replace("ئ","").replace("ؤ","و").replace("ـ","").split()
name={"Al-Faatihah":1,"Al-Ikhlas":112,"An-Nas":114,"Ayat al-Kursi":2,"Al-Kafiroon":109,"Al-Falaq":113,"Al-Kauthar":108,"Al-Asr":103,"Al-Masad":111,"Al-Humazah":104,"An-Nasr":110,"Al-Qadr":97,"Al-Fil":105,"Al-Maaoon":107,"Quraish":106,"Al-NABAA":78}
ix={}
for (s,a),w in Q.items():
    f=[(a,i,z) for i,x in enumerate(w) for z in nb(x)[:1]];ix[s,a]=f
def find(s,t):
    t=nb(t)
    for a in([255] if s==2 else range(1,60)):
        f=ix.get((s,a));
        if not f:continue
        z=[c for *_,c in f]
        for k in range(len(z)-len(t)+1):
            if sum(x!=y for x,y in zip(z[k:k+len(t)],t))<=len(t)//4 and len(t)>=1 and (len(t)>1 or z[k]==t[0] and len(z)==1):return a,f[k][1],f[k+len(t)-1][1]+1
L=[];miss=collections.Counter();n=0
for i in range(3):
    for r in q.read_table(f"retasy/{i}.parquet").to_pylist():
        n+=1;s=name.get(r["Surah"])
        w=find(s,r["Aya"]) if s else None
        if not w:miss[r["Surah"],r["Aya"]]+=1;continue
        try:x,sr=sf.read(io.BytesIO(r["audio"]["bytes"]),dtype="float32")
        except Exception as e:miss["bad",str(e)[:30]]+=1;continue
        if x.ndim>1:x=x.mean(1)
        if sr!=16000:x=librosa.resample(x,orig_sr=sr,target_sr=16000)
        if not .6*16000<len(x)<28*16000:continue
        x.astype(np.float16).tofile(f"rs/{n}.f16")
        L.append(dict(n=n,s=s,a=w[0],b=w[1],e=w[2],label=r["final_label"],gold=r["golden"],who=r["reciter_id"],country=r["reciter_country"],jn=r["judgments_num"],sec=len(x)/16000,ann=[json.loads(r["annotation_metadata"] or "{}").get(f"label_{k}") for k in(1,2,3)] if r["annotation_metadata"] else None))
json.dump(L,open("rs/list.json","w"));print(len(L),sum(o["sec"] for o in L)/3600,len({o["who"] for o in L}),collections.Counter(o["label"] for o in L));print(miss.most_common(25))
