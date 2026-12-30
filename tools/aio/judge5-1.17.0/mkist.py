exec(open("/home/user/w/s/mktaj.py").read().split('if __name__=="__main__":')[0].replace('if not v["name"].startswith(("tajweed-","left-"))',''))
V[:]=[v for v in V if v["name"]!="left-first-word-after-istiadha"];k=next(v["kind"] for v in V if v["name"].startswith("left-"))
v=next(v for v in V if v["name"]=="istiadha-test-071");x=np.fromfile(D+"vectors/istiadha-test-071.s16",np.int16);S=v["said"]
i0=next(i for i,z in enumerate(S) if z[0]==min(z[0] for z in S if z[1]>=[q for q in S if q[0]][0][1]) ) if 0 else None
lp=logp(x);T=sess.Session([(2,120)],0);seg={}
for t in range(0,len(lp),6):
    T.feed(lp[t:t+6])
    for z in T.seg:
        if not T.bas[z[0]]:seg[T.idx[z[0]]]=(z[1],z[2])
a=int((seg[0][0]-1)*640);b=int((seg[1][0]-1)*640);print(seg[0],seg[1])
add("left-first-word-after-istiadha",np.concatenate([x[:a],x[b:]]).astype(np.float32)/32767,[(2,120)],0,None,k,"the isti'adha, then the ayah without its first word","nurlingo/quran-recitation-events, CC BY 4.0")
json.dump(V,open(D+"vectors/vectors.json","w"),ensure_ascii=False,indent=0)
v=V[-1];print(v["name"],[(a["index"],a["kind"]) for a in v["alerts"]],v.get("left_out"),v.get("tajweed"))
