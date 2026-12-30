import sys;sys.path[:0]=["/home/user/w/s"];from j3mix import *
nm=sys.argv[1];TT=pickle.load(open(W+f"rep/j3te-{nm}.pkl","rb"));ns=[]
for d in torch.load(W+f"rep/j3B-{nm}.pt"):n=Net();n.load_state_dict(d);ns.append(n.eval())
class Off(nn.Module):
    def __init__(s,n,o):super().__init__();s.n=n;s.o=torch.tensor([float(o.get(k,0)) for k in KS])
    def forward(s,k,y,x):return s.n(k,y,x)-s.o[k]
if __name__=="__main__":
    print("== judge 2, its best kinds");rep(Off(Mix(ns,1.),dict(g=99,d=99,m=99,l=99)),TT)
    for w in(0,.25):
        for o in((1.5,1.5,1.5),(3,3,1.5),(3,3,3)):print("== w",w,"g,d / m / l less",o);rep(Off(Mix(ns,w),dict(g=o[0],d=o[0],m=o[1],l=o[2])),TT)
