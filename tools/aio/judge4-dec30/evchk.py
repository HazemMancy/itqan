# is a marked substitution really in the sound? the two ears' own writing around the word, against what was meant and what is said to have been said
import sys,re;sys.path[:0]=["/home/user/w/s"];from evl2 import *;import r2ev,glob,difflib
CON=J.CON;LP={}
for f in glob.glob("/home/user/w/hd/evlp-?.npz"):
    z=np.load(f);LP.update({k:z[k].astype(np.float32) for k in z.files})
def gr(l):
    p=-1;o=[]
    for t,i in enumerate(l.argmax(1)):
        if i!=p and i:o.append((J.V[i],t))
        p=i
    return o
def bones(s):
    s=re.sub("[أإآٱء]","ا",s);s=s.replace("ى","ي").replace("ة","ه").replace("ؤ","و").replace("ئ","ي").replace("ں","ن").replace("۾","م");return re.sub("[^ابتثجحخدذرزسشصضطظعغفقكلمنهوي]","",s)
sk=lambda s:re.sub(r"(.)\1+",r"\1",bones(s))
def dist(a,b):                                  # cheapest place of a inside b: (edits)
    D=list(range(len(b)+1));D=[0]*(len(b)+1)
    for i,c in enumerate(a,1):
        N=[i]
        for j,e in enumerate(b,1):N.append(min(N[-1]+1,D[j]+1,D[j-1]+(c!=e)))
        D=N
    return min(D)
OUT=[];c=collections.Counter();ph=lambda q,a,b:"".join(J.REF[q]["p"].split("|")[a:b])
for cc,r,Wd,bad,tr,R,sec in EV:
    if "fr4|"+cc not in LP:continue
    G={m:gr(LP[m+"|"+cc]) for m in("fr4","base")}
    for e in r2ev.C[cc]["events"]:
        f=e.get("reference") or {}
        if e["label"]!="substitution_mistake" or not f.get("ayah_id"):continue
        q=(int(f["ayah_id"][:3]),int(f["ayah_id"][3:]));a,b=f["span"];W0=J.REF[q]["w"]
        if b>len(W0) or b<=a:continue
        hy=" ".join(h["words"] for h in e["hyp_locations"][:1]);pr=sk("".join(J.REF[q]["p"].split("|")[max(0,a-2):a]));po=sk("".join(J.REF[q]["p"].split("|")[b:b+2]))
        ref=sk(pr+sk("".join(J.REF[q]["p"].split("|")[a:b]))+po);v={}
        for m in G:
            t=sk("".join(x for x,_ in G[m]));hh=sk(pr+sk(hy)+po).replace("ا","");v[m]=(dist(ref.replace("ا",""),t.replace("ا","")),dist(hh,t.replace("ا","")))
        ver="said" if all(v[m][1]<v[m][0] for m in v) else "not said" if all(v[m][1]>v[m][0] for m in v) else "unclear"
        i0=Wd.index(q+(a,)) if q+(a,) in Wd else None
        got=any(alert(EW[cc,i][1],OLD) for i in range(i0,min(i0+b-a,len(Wd)))) if i0 is not None else None
        nb=any(alert(EW[cc,i][1],OLD) for i in range(max(0,i0-1),min(i0+b-a+1,len(Wd))) ) if i0 is not None else None
        c[r,ver,got]+=1;OUT.append(dict(cc=cc,r=r,q=q,a=a,b=b,ref=" ".join(W0[a:b]),hyp=hy,v=v,ver=ver,got=got,near=nb))
if __name__=="__main__":
    json.dump(OUT,open("/home/user/w/rep/evchk.json","w"),ensure_ascii=False);print(c)
    for o in OUT:
        if o["ver"]=="said":print("CAUGHT" if o["got"] else "near" if o["near"] else "MISS",o["cc"],o["r"],o["ref"],"<-",o["hyp"],o["v"])
    print("--- unclear");[print(o["got"],o["ref"],"<-",o["hyp"],o["v"]) for o in OUT if o["ver"]=="unclear"][:0]
