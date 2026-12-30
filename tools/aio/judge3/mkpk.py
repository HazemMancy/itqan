import sys;sys.path[:0]=["/home/user/w/s"];import sess,xp,json,numpy as np,glob,os
from three import pcm
W="/home/user/w/";D=W+"pkgx/";J=sess.J
assert J.V[1:]==list("ءبتثجحخدذرزسشصضطظعغفقكلمنهويا")+list("\u06E6\u06E5\u064E\u064F\u0650\u06EA\u0640\u0672\u0687\u06BA\u06FE\u06DC\u0619"),J.V
with open(D+"aio4-ref.tsv","w") as f:
    for (s,a),x in sorted((k,v) for k,v in J.REF.items() if k[0]):
        assert not any(" " in w or "\t" in w for w in x["w"]) and all(len(z)>0 for z in x["waqf"])
        f.write("\t".join([str(s),str(a)," ".join(x["w"]),x["p"],x["aux"]["gem"],x["aux"]["qalqalah"],"|".join(z[0] for z in x["waqf"])])+"\n")
O=xp.Ort(W+"x4/q.onnx",4);V=[]
def add(nm,x,ay,start,end,kind,note,src):
    x=np.clip(np.round(x*32767),-32768,32767).astype(np.int16);x.tofile(D+f"vectors/{nm}.s16");y=np.concatenate([x.astype(np.float32)/32768,np.zeros(16000,np.float32)])
    lp=O.logp(np.concatenate([y,np.zeros(16000,np.float32)]));
    n=((len(y)-0)//640-4)//6*6                                # the blocks whose sound is all here
    F=(len(y)+6400-3400)//640;n=((len(y)+6400-200)//160+1+6-27)//24*6+6-10;lp=lp[:n].astype(np.float32);lp.tofile(D+f"vectors/{nm}.f32")
    S=sess.Session(ay,start,end);S.feed(lp[:2])
    for t in range(2,len(lp),6):S.feed(lp[t:t+6])
    V.append(dict(name=nm,kind=kind,note=note,source=src,ayahs=ay,start=start,rows=len(lp),alerts=[dict(index=o["word"],surah=S.W[o["w"]][0],ayah=S.W[o["w"]][1],word=S.W[o["w"]][2],kind=o["kind"],late=bool(o["late"]),score=round(o["score"],4),expected=J.V[o["sym"][0]],heard=J.V[o["sym"][3]] if o["sym"][3] else None,end_ms=(o["end"]+1)*40) for o in S.out],said=[[z[0],z[1],z[2]] for z in S.seg]));print(nm,kind,[(a["word"],a["kind"],a["score"],a["late"]) for a in V[-1]["alerts"]])
if __name__=="__main__":
    ev="reciter's ayah files in our own repo (audio releases)"
    for r in("husary","alafasy","hudhaify","alijaber","minshawi"):
        for A in([(2,13)],[(87,1),(87,2)],[(86,11),(86,12)]):add(f"right-{r}-{A[-1][0]}_{A[-1][1]}",np.concatenate([pcm(open(W+f"three/{r}-{s}-{a}.mp3","rb").read()) for s,a in A]),A,0,None,"right","read right: must give no alert",ev)
    for r in("husary","alafasy","hudhaify"):add(f"right-{r}-basmala-87_2",np.concatenate([pcm(open(W+f"three/{r}-{s}-{a}.mp3","rb").read()) for s,a in((1,1),(87,1),(87,2))]),[(87,1),(87,2)],0,None,"right","the basmala, then read right: must give no alert",ev)
    L={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))};c=0
    for n,o in L.items():
        if o["wrong"] and o["cat"]!="Tajweed" and o["hi"]-o["lo"]>=3 and int(n)%7==0 and c<10:c+=1;add(f"people-{n}",np.fromfile(W+f"wa/{n}.f16",np.float16).astype(np.float32),[(o["s"],o["a"])],o["lo"],o["hi"],"mistake",f"a person's recitation with a mistake at word(s) {[b for b in o['bad'] if b is not None]} of the ayah","WalawAya, CC BY 4.0")
    json.dump(V,open(D+"vectors/vectors.json","w"),ensure_ascii=False,indent=0)
    import mkisti
    for c in("test-064","test-071","test-106","train-083","train-107"):add("istiadha-"+c,mkisti.cut(mkisti.X[c],dict(mkisti.C)[c]),mkisti.ay(c)[:8],0,None,"right","the isti'adha (and basmala), then read right: must give no alert","nurlingo/quran-recitation-events, CC BY 4.0")
    json.dump(V,open(D+"vectors/vectors.json","w"),ensure_ascii=False,indent=0)
