import pickle,collections,re,numpy as np,sys
sys.path[:0]=["s"];import judge2 as J
V=J.V;O={}
for k in range(4):O.update(pickle.load(open(f"rep/qalun-{k}.pkl","rb")))
def gr(l):
    p=-1;o=""
    for i in l.argmax(1):
        if i!=p and i:o+=V[i]
        p=i
    return o
T={f:gr(v[2]) for f,v in O.items() if v[2] is not None}
print(len(O),"unread",len(O)-len(T),"hours",sum(v[0] for v in O.values())/3600,"dup",len(O)-len({v[1] for v in O.values()}))
who={f:re.match(r"\s*(\d+)",f) for f in O};who={f:(m.group(1) if m else None) for f,m in who.items()}
print("people",len(set(who.values())),"noname",[f for f in O if who[f] is None][:10])
c=collections.Counter(who.values());print("takes",collections.Counter(c.values()))
h=collections.defaultdict(list)
for f,v in O.items():h[v[1]].append(f)
print("dups across people",sum(1 for x in h.values() if len({who[f] for f in x})>1),"dup groups",sum(len(x)>1 for x in h.values()))
print("len pct",np.percentile([v[0] for v in O.values()],[1,10,50,90,99]))
if __name__=="__main__":
    for f in list(T)[::101]:print(f,"%.1f"%O[f][0],T[f])
    print(collections.Counter(re.sub("[^ء-ي]","",t[:0]) for t in T.values()) and "")
    ty=collections.Counter()
    for f,t in T.items():
        m=re.search(r"و[َ]?ي?[ُِ]?ل(.{0,8}?)م[ُ]?ط",t);ty[m.group(1) if m else "?"]+=1
    print(ty.most_common(30))
