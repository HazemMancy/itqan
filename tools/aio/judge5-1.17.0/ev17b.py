from ev17 import *;import mkplaces as MK
T=MK.table(PL);O=words()
def sc(o,off):
    best=-99
    for l,ok,A,_ in o[6]:
        if not ok:continue
        v=min([max((x-(1-l)-off(o[5],k) for x,k,y in a),default=-99) for a in A if a] or [-99]);best=max(best,v)
    return best
def tab(off,O=O):
    D=collections.defaultdict(lambda:[[],[]])
    for o in O:
        if o[4] is not None:D[o[0]][int(o[4])].append(sc(o,off))
    return " ".join("%s %.2f"%(S,100*np.mean(np.array(g)>0))+("/%.1f"%(100*np.mean(np.array(h)>0)) if h else "")+"(%d)"%sum(np.array(g)>0) for S,(g,h) in D.items())
if __name__=="__main__":
    print("limits as now",tab(lambda q,k:0.));print("places",tab(lambda q,k:MK.off(T,q,k)))
