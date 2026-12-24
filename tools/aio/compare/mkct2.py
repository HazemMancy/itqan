import sys;S="/home/user/w/s";sys.argv=["x"]
src=open(S+"/splice.py").read().split("def one(a):")[0].replace('"/home/user/w/pairs.json"','"/home/user/w/ct2/pairs.json"')
exec(src);exec("def spliced(c):"+open(S+"/words.py").read().split("def spliced(c):")[1].split("if __name__")[0]);from multiprocessing import Pool
nz=__import__("types").SimpleNamespace(f=None)
def noisy(x,i):
    r=np.random.default_rng(7000+i);p=float(np.mean(x**2));return (x+r.normal(0,np.sqrt(p/10**1.5),len(x))).astype(np.float32)
def save(n,x,i):
    for v,y in(("clean",x),("noise",noisy(x,i)),("phone",phone(x,i))):np.asarray(y,np.float32).tofile(f"/home/user/w/ct2/{n}.{v}.f32")
def cor(a):
    i,(r,k)=a;x=aud(r,tuple(k))
    if len(x)>25*16000:return None
    save(f"cor{i}",x,i);return dict(n=f"cor{i}",r=r,s=k[0],a=k[1],kind="cor",w=-1)
def mis(a):
    i,c=a
    try:s=spliced(c)
    except Exception:return None
    if not s or len(s[4])>25*16000:return None
    save(f"mis{i}",s[4],15000+i);return dict(n=f"mis{i}",r=c["r"],s=s[0][0],a=s[0][1],kind="mis",w=s[1],want=c["want"],said=c["said"])
if __name__=="__main__":
    with Pool(4) as p:
        o=[z for z in p.map(cor,list(enumerate(json.load(open("/home/user/w/ct2/cor.json")))),8)+p.map(mis,list(enumerate(P)),8) if z]
    json.dump(o,open("/home/user/w/ct2/list.json","w"),ensure_ascii=False);import collections;print(collections.Counter((z["kind"],z["r"]) for z in o))
