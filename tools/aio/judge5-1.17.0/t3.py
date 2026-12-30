import sys;sys.argv=["x",sys.argv[1] if len(sys.argv)>1 else "c"]
from ev17b import *
for lk in(None,):
    for top in(1,):
        for lo,a0 in((-.4,-7),(-.3,-7),(-.25,-6),(-.2,-6),(-.5,-7.5),(-.5,-8),(-.4,-8),(-.4,-6.5)):
            MK.LOOK=lk;MK.TOP=top;MK.LO=lo;MK.A0=a0;T=MK.table(PL);print(lk,top,lo,a0,tab(lambda q,k:MK.off(T,q,k)))
