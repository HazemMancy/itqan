import sys,pickle;sys.path[:0]=["/home/user/w/s"];from folplant import *
R=pickle.load(open("rep/folsound.pkl","rb"));RT=[(S,)+r for S in("wa","phone","ikh") for r in load(S)[::3]]
def one(par):
    jump,back,sk=par;c=collections.Counter()
    for S,kd,q,s,a,st,full,i,L in R:
        P,_=passage(s,a);v=[int(t[0]) for t in fol.Fol(P,jump,back).path(L,st,sk)[1]];m=set(full)-set(v);c[kd,q]+=1
        if kd=="skip":T=set(full[i:i+q]);c[kd,q,"the words"]+=m==T;c[kd,q,"told"]+=bool(m) and min(m)>=full[i]-1 and max(m)<=full[i+q-1]+1
        else:c[kd,q,"nothing missed"]+=not m
    for S,n,(s,a,lo,hi,bad,who,lab),L in RT:
        if any(b for b in bad if b):continue
        P,off=passage(s,a);v=[int(t[0]) for t in fol.Fol(P,jump,back).path(L,off+lo,sk)[1]];c[S]+=hi-lo;c[S,"false missed"]+=len({x for x in range(off+lo,off+hi) if x not in v and x<max(v)})
    return par,c
if __name__=="__main__":
    with mp.Pool(4) as p:
        for par,c in p.imap(one,[(9,7,2.5),(6,7,2.5),(4,5,2.5),(6,7,4),(4,5,4),(3,5,6)]):
            print(par,{f"{k[0]} {k[1]} {k[2]}":round(100*v/c[k[:2]]) for k,v in c.items() if type(k) is tuple and len(k)==3},{k[0]:"%.2f%%"%(100*v/c[k[0]]) for k,v in c.items() if type(k) is tuple and k[1]=="false missed"})
