src=open("/home/user/w/s/res.py").read().split('for jn,(fl')[0];exec(src)
# run 2/3 with the new judge, held to the false flags of today's app, against the old models with the app's judge
def boot(g,fa,fb):
    cl=sorted({c for c,_ in g});ix={c:n for n,c in enumerate(cl)};N=np.zeros(len(cl));D=np.zeros(len(cl));a=b=0
    for c,v in g:N[ix[c]]+=1;D[ix[c]]+=int(fa(v))-int(fb(v));a+=fa(v);b+=fb(v)
    B=rng.integers(0,len(cl),(2000,len(cl)));return 100*a/len(g),100*b/len(g),np.percentile(100*D[B].sum(1)/N[B].sum(1),[2.5,97.5]).round(1)
for c,kc,km in(("clean",("cor",),("mis",)),("noise",("cor",),("mis",)),("phone",("cor",),("mis",)),("people",("test","new","heard"),("test","new","heard"))):
    g=grp(c,kc,False);b=grp(c,km,True)
    for new in("run3","run2"):
        for old in("hisn","v3"):
            f=np.mean([v[old][2] for _,v in g]);th=np.quantile([v[new][4] for _,v in g],1-f)+1e-9
            print(c,new,"v",old,"flags %.2f%%"%(100*f),"caught",*boot(b,lambda v:v[new][4]>=th,lambda v:v[old][2]))
k=[x for x in tab if x[0]=="people" and x[5]];print("clips",len({x[3] for x in tab if x[0]=="people"}),"people",len({x[2] for x in tab if x[0]=="people"}),"words",collections.Counter(x[4] for x in k))
g=[(k[2],v) for k,v in rows if k[0]=="people" and k[5] and k[4]!=2]
for m in A:print("mistakes outside the third word",m,len(g),np.mean([v[m][0] for _,v in g]).round(3))
