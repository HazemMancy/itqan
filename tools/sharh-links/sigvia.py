"what the passage does not show directly: it is shown to explain y, and y's text is this hadith's"
from sigcal import *; from sigrule import vec; import sahabi,nopair,multiprocessing as mp
m,s,b=pickle.load(open(W+'sigrule.pkl','rb'))
def z(h,k):
    f=feat(h,k)
    if not f: return -9,None
    return float(np.r_[(np.array(vec(f))-m)/s,1]@b),f
def wsim(h,y):
    "words of h in y, words of y in h, pairs of words of h standing together in y"
    a,c=sim(h,y); g=set(zip(CC[h],CC[h][1:])); t=set(zip(CC[y],CC[y][1:]))|set(zip(CC[y],CC[y][2:]))
    w=sum(w2(x) for x in g); return a,c,(sum(w2(x) for x in g if x in t)/w if w else 0)
L=pickle.load(open(W+'sahabi.pkl','rb')); SRC={(h,s_,e):(y,a) for h,i,k,s_,e,v,y,a in L}
def f(x):
    h,k,kd,v=x; q,ft=z(h,k); y,a=SRC.get((h,)+k,(v or None,None))
    if y is None and k[0] not in('rabbani',): y=k[1] if k[1] in CC else None
    r=dict(z=q,y=y,a=a)
    if y in CC and y!=h: r['zy']=z(y,k)[0]; r['ws']=wsim(h,y)
    return r
if __name__=='__main__':
    P=pickle.load(open(W+'sigfeat.pkl','rb'))[0]
    with mp.Pool(4) as p: R=p.map(f,P,chunksize=300)
    pickle.dump((P,R),open(W+'sigvia.pkl','wb'))
    for h,y in nopair.BADY.items(): 
        if y in CC: print(h,y,[round(x,2) for x in wsim(h,y)],end='; ')
