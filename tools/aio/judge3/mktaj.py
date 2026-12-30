# more vectors: tajweed and words left out (the session with both asked for)
import sys;src=open("/home/user/w/s/mkpk.py").read();exec(src.split("with open(D")[0]);exec("O=xp"+src.split("O=xp")[1].split("def add")[0]);V=[v for v in json.load(open(D+"vectors/vectors.json")) if not v["name"].startswith(("tajweed-","left-"))]
def logp(x):
    y=np.concatenate([x.astype(np.float32)/32768,np.zeros(16000,np.float32)]);lp=O.logp(np.concatenate([y,np.zeros(16000,np.float32)]));n=((len(y)+6400-200)//160+1+6-27)//24*6+6-10;return lp[:n].astype(np.float32)
def add(nm,x,ay,start,end,kind,note,src):
    x=np.clip(np.round(x*32767),-32768,32767).astype(np.int16);x.tofile(D+f"vectors/{nm}.s16");lp=logp(x);lp.tofile(D+f"vectors/{nm}.f32")
    S=sess.Session(ay,start,end,True,True);S.feed(lp[:2])
    for t in range(2,len(lp),6):S.feed(lp[t:t+6])
    V.append(dict(name=nm,kind=kind,note=note,source=src,ayahs=ay,start=start,rows=len(lp),tajweed=True,left_out=True,alerts=[dict(index=o["word"],surah=S.W[o["w"]][0],ayah=S.W[o["w"]][1],word=S.W[o["w"]][2],kind=o["kind"],late=bool(o["late"]),score=round(o["score"],4),expected=J.V[o["sym"][0]] if o["sym"][0] else "_",heard=J.V[o["sym"][3]] if o["sym"][3] else None,end_ms=(o["end"]+1)*40,up_to=o.get("upto",o["word"])) for o in S.out],said=[[z[0],z[1],z[2]] for z in S.seg]));print(nm,kind,[(a["index"],a["up_to"],a["kind"],a["score"],a["end_ms"]) for a in V[-1]["alerts"]])
if __name__=="__main__":
    L=json.load(open(W+"wa/list.json"));got={}
    for o in L:
        if o["cat"]!="Tajweed" or o["sub"] not in("Idgham_NoGhunnah","Idgham_Ghunnah","Idgham_Mutjanisain","Idgham_Mutqaribain","Qalqala","Iqlab","Ikhfa","Ikhfa_Shafawi"):continue
        k=(o["sub"],o["wrong"]);u=int(o["u"][-2:])
        if k in got or u<4+len(got)%5:continue
        got[k]=1;add("tajweed-%s-%s"%(o["sub"].lower().replace("_","-"),"wrong" if o["wrong"] else "right"),np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32),[(o["s"],o["a"])],o["lo"],None,"tajweed","a person's recitation, the rule %s at word(s) %s"%("broken" if o["wrong"] else "kept",[b for b in o["bad"] if b is not None]),"WalawAya, CC BY 4.0")
    ev="reciter's ayah files in our own repo (audio releases), words cut out here"
    for r,A,i,q in(("husary",[(2,13)],6,1),("alafasy",[(2,13)],4,2),("hudhaify",[(86,11),(86,12)],2,2),("alijaber",[(2,13)],9,3)):
        x=np.concatenate([pcm(open(W+f"three/{r}-{s}-{a}.mp3","rb").read()) for s,a in A]);S=sess.Session(A,0);lp=logp((x*32767).astype(np.int16));seg={}
        for t in range(0,len(lp),6):
            S.feed(lp[t:t+6])
            for z in S.seg:seg[S.idx[z[0]]]=(z[1],z[2])
        at=lambda k:int((seg[k-1][1]+seg[k][0]+1)/2*640);y=np.concatenate([x[:at(i)],x[at(i+q):]]);add(f"left-{r}-{i}-{q}",y,A,0,None,"left out",f"words {i} to {i+q-1} cut out of a right recitation",ev)
        if r=="husary":z=np.concatenate([y,x]);add("left-husary-then-whole",z,A+A,0,None,"left out","words cut out, then the ayah read whole again (given as the same ayah twice)",ev);add("left-husary-and-back",np.concatenate([x[:at(i)],x[at(i+q):at(i+q+4)],x[at(i-1):]]),A,0,None,"left out","a word left out, then the reader goes back and says it",ev)
    json.dump(V,open(D+"vectors/vectors.json","w"),ensure_ascii=False,indent=0)
