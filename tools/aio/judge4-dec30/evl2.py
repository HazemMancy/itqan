import sys;sys.path[:0]=["/home/user/w/s"];from plcev2 import *
EV=pickle.load(open("/home/user/w/rep/rec-ev%s.pkl"%os.environ.get("EVT",""),"rb"))
import r2ev as _r
def okc(o):
    n=sum(len(u["transcript"].split()) for u in _r.C[o[0]]["units"] if u["ayah_id"])/max(1,len(o[2]));return .8<=n<=1.18
EV=[o for o in EV if okc(o)]
def evw():
    O={}
    for c,r,Wd,bad,tr,R,sec in EV:
        for i,b in enumerate(bad):O[c,i]=[b if b in(False,"substitution_mistake") else None,{},r,Wd[i]]
        for w,l,ok,m in R:
            if not ok or w<0 or (c,w) not in O:continue
            for v,k,y in m:
                if k in KD:q=(int(l>0),k);O[c,w][1][q]=max(O[c,w][1].get(q,-99),v)
    return O
EW=evw()
def sco(d,ky,L,be,lw,at,lo):
    a=-99
    for q,v in d.items():
        p=PL.get(ky+q);x=v-L[q]
        if p:u=max(p.values())-L[q];x+=-be*(u-at) if u>at else lw if u<lo else 0
        a=max(a,x)
    return a
def rep(tag,L,be,lw,at,lo,t=0):
    o=[]
    for who in("R1","R2"):
        g=np.array([sco(d,k,L,be,lw,at,lo) for b,d,r,k in EW.values() if r==who and b is False]);h=np.array([sco(d,k,L,be,lw,at,lo) for b,d,r,k in EW.values() if r==who and b]);o.append((who,len(g),len(h),"at t: %.2f/%.0f"%(100*np.mean(g>t),100*np.mean(h>t)),[round(100*np.mean(h>np.quantile(g,1-q/100))) for q in(.5,1,2,3)]))
    print(tag,o)
if __name__=="__main__":
    have=sum(any(k[3]+q in PL for q in OLD) for k in EW.values());print("words with a place table",have,"of",len(EW))
    rep("now",OLD,0,0,0,-99);rep("d,l",LD,0,0,0,-99);rep("places",LD,.6,2,-3,-6,1.2)
    c=collections.Counter()
    for (cc,i),(b,d,r,k) in EW.items():
        if b is False and alert(d,OLD):c[J.REF[k[:2]]["w"][k[2]]]+=1
    print(c.most_common(25))
