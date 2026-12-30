import os;os.environ["OPENBLAS_NUM_THREADS"]="1"
import sys,rec;from rec import *
WL={str(o["n"]):o for o in json.load(open("/home/user/w/wa/list.json"))}
want=set(sys.argv[1:])
h=sess.Session.held
def held(s,gap,stop):
    r=h(s,gap,stop);print("   long",[(k,round(d,1),round(rt,1),o,round(l,2),z) for k,d,rt,o,l,z in s.long],"gap",gap,"nat",[round(x) for x in s.nat],"->",[x[1] for x in r]);return r
sess.Session.held=held
for p in sorted(glob.glob("/home/user/w/lp2/wa-fr4@6-*.npz")):
    z=np.load(p)
    for n in z.files:
        k=n.split("|")
        if k[0]=="fr4@6" and k[1] in want:
            o=WL[k[1]];print(n,o["s"],o["a"],o["bad"]);L=z[n];x=sess.Session([(o["s"],o["a"])],0,None,True,True)
            for t in range(0,len(L),6):x.feed(L[t:t+6])
            if hasattr(x,"finish"):x.finish()
            print([(a["word"],a["kind"]) for a in x.out])
