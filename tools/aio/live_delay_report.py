import pickle,glob,sys,numpy as np
m,cd=sys.argv[1:3]
R=[r for f in glob.glob(f"/home/user/w/rep/live-{m}-{cd}-*.pkl") for r in pickle.load(open(f,"rb"))]
def med(d): return f"n={len(d)} median {np.median(d):.2f} 90% {np.percentile(d,90):.2f}" if d else "-"
print(m,cd,len(R),"cases; delay = first look that flags, after the word's end")
def flag(L,TH,need,word=None):
    """word -> first look time at which another haraka led in [need] looks running"""
    run={};out={}
    for T,o,d in L:
        now={w for w,e,q,t in o if w>0 and max(q[k] for k in range(3) if k!=e)>=TH and q.sum()>.5}
        run={w:run.get(w,0)+1 for w in now}
        for w in now:
            if run[w]>=need: out.setdefault(w,T)
    return out
for TH in (.8,.9,.97):
  for need in (1,2,3):
    n=sum(len({w for w,*_ in r["right"][-1][1]}-{0}) for r in R);fa=sum(len(flag(r["right"],TH,need)) for r in R)
    d=[flag(r["haraka"],TH,need).get(r["i"]) for r in R];dl=[x-r["end"] for x,r in zip(d,R) if x is not None]
    late=[ [w for w,e,q,t in r["right"][-1][1] if w>0 and max(q[k] for k in range(3) if k!=e)>=TH] for r in R]
    print(f"TH {TH} looks {need}: caught {100*len(dl)/len(R):5.1f}% {med(dl)} | false {100*fa/n:.2f}% of {n} | false if judged only at the end {100*sum(len(set(l)) for l in late)/n:.2f}%")
sys.exit()
for TH in (.8,.9,.97):
  for g in (0,.1,.2,.3,.5):      # the haraka must be at least g s old
    fa=n=0;dl=[];pre=0;miss=0;late=0
    for r in R:
        seen={}
        for T,o,dev in r["right"]:
            for idx,(w,e,q,t) in enumerate(o):
                seen.setdefault(w,0)
                if w>0 and T-t>=g and max(q[k] for k in range(3) if k!=e)>=TH and q.sum()>.5: seen[w]=1
        nw=len({w for w in seen})-1;n+=nw;fa+=sum(seen.values())
        hit=None
        for T,o,dev in r["haraka"]:
            for w,e,q,t in o:
                if w==r["i"] and T-t>=g and max(q[k] for k in range(3) if k!=e)>=TH and q.sum()>.5: hit=T-r["end"] if hit is None else hit
        if hit is None: miss+=1
        else: dl.append(hit)
    print(f"haraka TH {TH} guard {g}: caught {100*len(dl)/len(R):5.1f}%  {med(dl)}  | correct words ever flagged {100*fa/n:.2f}% of {n}")
# words: deviation from the text over the last W s of the recitation
for W in (10,15,20):
    def peak(L): return [(T,float(d[-1]-d[max(0,len(d)-1-W)])) for T,o,d in L]
    base=[max(v for T,v in peak(r["right"])) for r in R if r["right"]]
    allw=sum(len({w for w,*_ in r["right"][-1][1]}) for r in R if r["right"])
    for th in (np.percentile(base,90),np.percentile(base,97)):
        s=f"words, window {W*.1:.1f}s, thr {th:.1f} (correct ayahs ever flagged {100*np.mean([b>th for b in base]):.0f}%, {sum(b>th for b in base)} in {allw} words):"
        for k,e in(("wrong","word_end"),("skip","skip_at")):
            X=[r for r in R if k in r and r[k]];d=[next((T-r[e] for T,v in peak(r[k]) if v>th),None) for r in X]
            dd=[x for x in d if x is not None];s+=f" {k}: caught {100*len(dd)/len(X):.0f}% {med(dd)};"
        print(s)
