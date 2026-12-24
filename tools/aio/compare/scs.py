import sys,json,glob,pickle,numpy as np,multiprocessing as mp;sys.path[:0]=["/home/claude/itqan/tools/student","/home/claude/itqan/training"];import aio_real as R
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];C=[""]+V[1:];O={o["n"]:o for o in json.load(open(W+"cts/list.json"))}
def one(p):
    Z=np.load(p);out=[]
    for key in Z.files:
        m,f=key.split("|");n,c=f.rsplit(".",1);q=O[n]["words"];x=np.zeros(len(q));ok=np.ones(len(q))
        for a,b,y,no in R.K.score(Z[key].astype(float),q,C,sukoon=True)[0]:
            y=[float(z) for z in y]
            if b==-2:continue
            if b<0:x[a]=max(x[a],y[1],no);ok[a]=min(ok[a],y[0])
            else:x[a]=max([x[a],no]+[y[j] for j in range(3) if j!=b]);ok[a]=min(ok[a],y[b]+max(0,-no))
        out+=[(m,c,n,i,x[i],ok[i]) for i in range(len(q))]
    return out
if __name__=="__main__":
    with mp.Pool(4) as p:pickle.dump(sum(p.map(one,sorted(glob.glob(W+"lc/"+sys.argv[1])),1),[]),open(W+"rep/"+sys.argv[2],"wb"))
