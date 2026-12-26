import sys,json,pickle,collections,glob,numpy as np
sys.path[:0]=["/home/user/w/s"];import judge2 as J
R=pickle.load(open("rep/j2-wa.pkl","rb"));A={str(o["n"]):o for o in json.load(open("wa/list.json"))};c=collections.defaultdict(collections.Counter);tot=collections.Counter();ex={}
Z={}
for f in glob.glob("lp2/wa-fc1*"):
    z=np.load(f);Z.update({k:z[k] for k in z.files if k[:4]=="fc1|"})
def gr(l):
    a=l.argmax(1);p=-1;o=""
    for i in a:
        if i!=p and i:o+=J.V[i]
        p=i
    return o
for m,n,u,l,w,b,k,x in R:
    if m!="fc1":continue
    o=A[n];W=J.REF[o["s"],o["a"]];word=W["w"][o["lo"]+w];tot[word]+=1
    if x>=.5 and b is False:c[k][word]+=1;ex[k,word]=n
for k in c:
    print(k,sum(c[k].values()))
    for w,n in c[k].most_common(9):
        o=A[ex[k,w]];r=J.REF[o["s"],o["a"]];i=r["w"].index(w);print("   ",w,n,"/",sum(1 for q in A.values() if (q["s"],q["a"])==(o["s"],o["a"])),"| ref",r["p"].split("|")[max(0,i-1):i+2],"| heard",gr(Z["fc1|"+ex[k,w]]))
