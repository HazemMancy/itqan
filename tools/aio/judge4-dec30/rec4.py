# the live session with isti'adha only (what goes to the app now): rec.Rec over the new sess.py
import sys;sys.path[:0]=["/home/user/w/s"];import rec;from rec import *;import rec2
rec.Rec.__name__;TAG="ist"
import importlib
rec.Rec=[c for c in rec2.RecP.__mro__ if c.__module__=="rec"][0]      # not the stop rule
if __name__=="__main__":
    with mp.Pool(4,maxtasksperchild=1) as p:
        pickle.dump(sum(p.imap_unordered(rec2.evj,glob.glob(W+"hd/evall-?.npz")),[]),open(W+f"rep/rec-ev-{TAG}.pkl","wb"))
        F=[(S,q) for S in("wa","ikh","phone","clean") for q in glob.glob(W+f"lp2/{S}-{EAR}@6-*.npz")]+[("lib",q) for q in glob.glob(W+"rep/qalun-?.pkl")]+[("tr",q) for q in glob.glob(W+f"lp2/tr-{EAR}-?.npz")]
        R=sum(p.imap_unordered(job,F,1),[])
    D=collections.defaultdict(list)
    for r in R:D[r[0]].append(r[1:])
    pickle.dump(dict(D),open(W+f"rep/rec-{TAG}.pkl","wb"))
