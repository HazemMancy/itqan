# words told live, per set: mistakes caught of 100 and right words told a hundred (word kinds)
import pickle,sys,collections;import json;W="/home/user/w/";WL={str(o["n"]):o for o in json.load(open(W+"wa/list.json"))}
for t in sys.argv[1:]:
    G=pickle.load(open(W+f"rep/{t}.pkl","rb"));o=[t]
    for S in("wa","ikh","phone","clean","people","ev","readers","readers-ph"):
        if S not in G:continue
        c=b=f=g=0
        for r in G[S]:
            lo,lab,al=r[2],r[3],r[4];N=len(lab);lo=0 if S=='ev' else lo
            if S=='wa' and (lambda o:o['cat']=='Tajweed' and o['wrong'])(WL[r[0]]):continue
            bad={i for i,x in enumerate(lab) if x} if not isinstance(lab,dict) else set(lab)
            A={a[0]-0 for a in al if a[1] in "cvogdmle"}
            for i in range(N):
                w=lo+i
                if i in bad:b+=1;c+=w in A
                elif lab[i] in(0,False):g+=1;f+=w in A
        o.append(f"{S} {c}/{b}={100*c/max(b,1):.1f} false {f}/{g}={100*f/max(g,1):.2f}")
    print(" | ".join(o))
