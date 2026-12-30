# every vector's alerts and words again, from its rows, with the session as it is now
import sys;sys.path[:0]=["/home/user/w/s"];import sess,json,numpy as np;J=sess.J;D="/home/user/w/pkgx/vectors/";V=json.load(open(D+"vectors.json"))
for v in V:
    lp=np.fromfile(D+v["name"]+".f32",np.float32).reshape(-1,43);S=sess.Session([tuple(a) for a in v["ayahs"]],v["start"],v.get("end"),bool(v.get("tajweed")),bool(v.get("left_out")));S.feed(lp[:2])
    for t in range(2,len(lp),6):S.feed(lp[t:t+6])
    old=[(a["index"],a["kind"]) for a in v["alerts"]]
    v["alerts"]=[dict(index=o["word"],surah=S.W[o["w"]][0],ayah=S.W[o["w"]][1],word=S.W[o["w"]][2],kind=o["kind"],late=bool(o["late"]),score=round(float(o["score"]),4),expected=J.V[o["sym"][0]] if o["sym"][0] else "_",heard=J.V[o["sym"][3]] if o["sym"][3] else None,end_ms=(o["end"]+1)*40,up_to=o.get("upto",o["word"])) for o in S.out];v["said"]=[[z[0],z[1],z[2]] for z in S.seg]
    new=[(a["index"],a["kind"]) for a in v["alerts"]]
    if new!=old:print(v["name"],old,"->",new)
json.dump(V,open(D+"vectors.json","w"),ensure_ascii=False,indent=0)
