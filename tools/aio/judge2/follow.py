"""Finding the place from sound alone, over the whole Quran, one frame (40 ms) at a time: every sound of the Quran is a state,
a state holds, moves on, or skips a sound; any word may be entered from anywhere at a price. Same follower for every listener."""
import json,sys,re,numpy as np
W="/home/user/w/";CO="ءبتثجحخدذرزسشصضطظعغفقكلمنهوي";SY=CO+"aiu";ID={c:i for i,c in enumerate(SY)}
ref=json.load(open(W+"tilawa/ref.json"))["ayahs"];LOW={"A":"a","I":"i","U":"u","ں":"ن"}
def build():
    sym=[];word=[];start=[];wi=[]
    for x in ref:
        for k,p in enumerate(x["p"].split("|")):
            prev=sym[-1] if sym else -1;first=True
            for c in p:
                c=ID.get(LOW.get(c,c))
                if c is None or c==prev:continue
                sym.append(c);word.append(len(wi));start.append(first);first=False;prev=c
            wi.append((x["s"],x["a"],k))
    return np.array(sym),np.array(word),np.array(start),np.array(wi)
SYM,WORD,START,WI=build()
def ours(lp,V):                         # our 43 symbols -> the shared 31 + blank last
    P=np.exp(lp.astype(np.float32));out=np.zeros((len(P),32),np.float32);m={"َ":"a","ا":"a","ِ":"i","ۦ":"i","ُ":"u","ۥ":"u","ں":"ن","ۨ":"ن","۾":"م"}
    for i,c in enumerate(V):out[:,ID.get(m.get(c,c),31) if i else 31]+=P[:,i]
    return out
def til(lp,S):
    P=np.exp(lp.astype(np.float32));out=np.zeros((len(P),32),np.float32);m={"aa":"a","ii":"i","uu":"u","ں":"ن"}
    for i,c in enumerate(S):out[:,ID.get(m.get(c,c),31)]+=P[:,i]
    return out
class Follower:
    def __init__(s,jump=9.,skip=4.,floor=1e-2):s.j,s.k,s.f=jump,skip,floor;s.reset()
    def reset(s):s.v=np.where(START,0.,-60.).astype(np.float32);s.t=0
    def step(s,p):
        e=np.log(np.maximum(p[:31],s.f))[SYM];h=np.log(np.maximum(p[:31][SYM]+p[31],s.f));v=s.v
        a=np.maximum(np.r_[-99.,v[:-1]],np.r_[-99.,-99.,v[:-2]]-s.k)
        a=np.where(START,np.maximum(a,v.max()-s.j),a)
        s.v=np.maximum(v+h,a+e).astype(np.float32);s.v-=s.v.max();s.t+=1
    def place(s):                       # best word, and how far the best word elsewhere is behind
        w=int(WORD[int(s.v.argmax())]);return w
AY={};KEY=[]
for x in ref:
    k="".join(LOW.get(c,c) for c in x["p"]).replace("|","");KEY.append(k)
