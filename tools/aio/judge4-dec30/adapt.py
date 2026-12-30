from sim import *
# does a reader's own earlier level say anything about his next false alerts? shift each limit by a share of his level on his OTHER clips
def lev(S):
    P=collections.defaultdict(lambda:collections.defaultdict(list))
    for (n,w),(b,d,who) in W[S].items():
        if b is False:
            for q,v in d.items():P[who][q].append((n,v))
    return P
C=cal(.05);L0={k:min(OLD[k],C[k]) if k[1] in "dlo" else OLD[k] for k in OLD}
def go(S,sh,qn,c):
    P=lev(S);g=[];h=[]
    M={q:np.quantile([v for p in P.values() for _,v in p.get(q,[])] or [0],qn) for q in L0}
    for (n,w),(b,d,who) in W[S].items():
        if b is None:continue
        a=-99
        for q,v in d.items():
            o=[x for m,x in P[who].get(q,[]) if m!=n];s=0
            if len(o)>=15:s=sh*np.clip(np.quantile(o,qn)-M[q],-2,2)
            a=max(a,v-s-L0[q])
        (h if b else g).append(a)
    g=np.array(g);h=np.array(h);t=[np.quantile(g,1-f/100) for f in(.25,.5,1)];return [round(100*np.mean(h>x),1) for x in t],"at 0: %.2f/%.1f"%(100*np.mean(g>c),100*np.mean(h>c) if len(h) else 0)
for S in("wa","lib"):
    for sh in(0,.5,1):
        for qn in(.9,.97):print(S,"share",sh,"level at",qn,go(S,sh,qn,0) if S=="wa" else go(S,sh,qn,0)[1])
c=collections.defaultdict(lambda:[0,0])
for (n,w),(b,d,who) in W["lib"].items():c[who,w][0]+=alert(d,L0);c[who,w][1]+=1
m=collections.Counter(a for a,t in c.values() if t>=4);print("same word, same reader, alerts in 4-5 takes:",sorted(m.items()))
