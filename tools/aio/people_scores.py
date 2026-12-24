import sys,pickle,json,numpy as np,glob,multiprocessing as mp
sys.path[:0]=["/home/claude/itqan/training"];sys.dont_write_bytecode=True;import aio_real as R
W="/home/user/w/";V=json.load(open(W+"aio/vocab.json"))["vocab"];C=[""]+V[1:];Q=R.K.text()
def one(k):
    meta,Z=pickle.load(open(W+f"lpp/{k}.pkl","rb"));out=[]
    for f,o in meta.items():
        t=Q[112,o["v"]]
        out.append((f,o,{m:[(a,b,[float(z) for z in q],float(no)) for a,b,q,no in R.K.score(Z[m][f].astype(float),t,C,sukoon=True)[0]] for m in Z}))
    return out
if __name__=="__main__":
    with mp.Pool(4) as p:r=sum(p.map(one,range(4)),[])
    pickle.dump(r,open(W+"rep/sj.pkl","wb"));print(len(r))
