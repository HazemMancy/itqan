# trial 4, part 2: the same middle layer for the test clips, untouched
import sys;A_=sys.argv;import os,json;exec(open("/home/user/w/s/k8c.py").read().split("def clips")[0])
def L():
    import aio_real as R;seen=set();o=[]
    for r in R.rows("ikhlas"):
        w=R.person(r["audio"]["path"]);f=r["file_name"]
        if w is None or f in seen or int(w)%5:continue
        seen.add(f);o.append((f,r["audio"]))
    for f,a in o[k::4]:
        x=R.sound(a)
        if len(x)<28*16000:yield "ikh|"+f,x
    for o in json.load(open(W+"wa/list.json"))[k::4]:yield "wa|%d"%o["n"],np.fromfile(W+f"wa/{o['n']}.f16",np.float16).astype(np.float32)
    for S in("clean","phone"):
        for o in json.load(open(W+"ct2/list.json"))[::4][k::4]:yield f"{S}|{o['n']}.{S}",np.fromfile(W+f"ct2/{o['n']}.{S}.f32",np.float32)
out={}
for n,x in L():
    if len(x)>=8000:a,l=hid(x);out[n]=a;out[n+"|n"]=np.array(int(np.ceil((len(x)+M.TAIL)/640))-2)
np.savez(W+f"k8/t-{k}.npz",**out);print(k,len(out)//2)
