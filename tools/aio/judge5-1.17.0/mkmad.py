exec(open("/home/user/w/s/mktaj.py").read().split('if __name__=="__main__":')[0].replace('if not v["name"].startswith(("tajweed-","left-"))',''))
L=json.load(open(W+"wa/list.json"));got={};V[:]=[v for v in V if not v["name"].startswith(("tajweed-mad","tajweed-idgham-shafawi","stop-"))]
WANT={("Mad_Lazem",80),("Mad_Wajib",80),("Mad_Tabeei",79),("Idgham_Shafawi",104)}
for o in L:
    if o["cat"]!="Tajweed" or (o["sub"],o["s"]) not in WANT:continue
    k=(o["sub"],o["wrong"])
    if k in got:continue
    got[k]=1;add("tajweed-%s-%s"%(o["sub"].lower().replace("_","-"),"wrong" if o["wrong"] else "right"),np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32),[(o["s"],o["a"])],o["lo"],None,"tajweed","a person's recitation, the rule %s at word(s) %s"%("broken" if o["wrong"] else "kept",[b for b in o["bad"] if b is not None]),"WalawAya, CC BY 4.0")
ev="reciter's ayah files in our own repo (audio releases), a second and a half of quiet put in here"
x=pcm(open(W+"three/husary-2-13.mp3","rb").read());lp=logp((x*32767).astype(np.int16));S=sess.Session([(2,13)],0);seg={}
for t in range(0,len(lp),6):
    S.feed(lp[t:t+6])
    for z in S.seg:seg[S.idx[z[0]]]=(z[1],z[2])
i=8;c=int((seg[i-1][1]+seg[i][0]+1)/2*640);add("stop-husary-2-13",np.concatenate([x[:c],np.zeros(24000,np.float32),x[c:]]),[(2,13)],0,None,"right","read right, a stop put in before word 8",ev)
json.dump(V,open(D+"vectors/vectors.json","w"),ensure_ascii=False,indent=0)
