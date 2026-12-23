import sys;sys.path.insert(0,'/home/claude/w/scripts')
from links import *; import random
T=pk('links'); con={k:sqlite3.connect(D+'sharh-%s.db'%k) for k in set(V4.values())}
RAW={h[0]:h for b in ('bukhari','muslim','abudawud','tirmidhi','nasai','ibnmajah','malik','qudsi','dehlawi','nawawi','ahmad','darimi') for h in hadiths(b)}
def ent(s,e):
    if s in con: r=con[s].execute("select num,first_page,body from entry where hadith=?",(e,)).fetchone(); return r
    n,b,l=X[(s,e)]; return n,b[0][2],'\n'.join(p[1] for p in b)
def matn(h):
    o=out[h]; t=' '.join(o['n']+['|']+o['m']); return t
def show(h,i=0,m=230,c=420):
    k,s,e,v=T[h][i]; n,p,b=ent(s,e); mt=[w for w in out[h]['m'] if len(w)>3]
    B=' '.join(toks(b)); hit=[w for w in dict.fromkeys(mt) if w in B]; miss=[w for w in dict.fromkeys(mt) if w not in B]
    print('##',h,out[h]['b'],out[h]['num'],'|',matn(h)[:m]); print('  =>',k,s,n,p,len(b),('via %s %s: %s'%(out[v]['b'],out[v]['num'],matn(v)[:m]) if v else ''),'| words %d/%d missing: %s'%(len(hit),len(hit)+len(miss),' '.join(miss[:8]))); print('    ',b[:c].replace('\n',' / '))
if __name__=='__main__':
    b,k,n,seed=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]); random.seed(seed)
    P=[(h,i) for h,r in T.items() if out[h]['b']==b for i,x in enumerate(r) if x[0]==k or x[1]==k]
    for h,i in random.sample(P,min(n,len(P))): show(h,i,*(int(z) for z in sys.argv[5:7]))
