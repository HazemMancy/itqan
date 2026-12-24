import pickle,collections
P,R=pickle.load(open('/home/claude/w/sigvia.pkl','rb')); FP=pickle.load(open('/home/claude/w/sigfeat.pkl','rb'))[1]
def status(x,r,f,thr=1.):
    h,k,kd,v=x
    if r['z']>thr: return 'D'
    if 'ws' in r:
        a,b,c=r['ws']
        same=(a>=.75 and b>=.35 and c>=.6) or (a>=.6 and b>=.6 and c>=.5)
        if same and (r['a'] is True or kd=='text') and r['zy']>thr: return 'V'       # passage shown to explain y, y is this hadith
        if same and (r['a'] is True or kd=='text'): return 'v'
    return '-'
if __name__=='__main__':
    c=collections.defaultdict(collections.Counter); H=collections.defaultdict(list)
    for x,r,f in zip(P,R,FP): s=status(x,r,f); c[(x[1][0],x[2])][s]+=1; H[x[0]].append(s)
    t=collections.Counter()
    for k in sorted(c): print(k,dict(c[k])); t+=c[k]
    print(t); print('hadiths',len(H),'first link D/V',sum(v[0] in'DV' for v in H.values()),'any',sum(any(z in 'DV' for z in v) for v in H.values()))
