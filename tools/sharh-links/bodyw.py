"stems of the commentary shown for every hadith that has one"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
import links; from links import *; import cross2
from multiprocessing import Pool
con={}
def body(se):
    s,e=se
    if (s,e) in X: b=' '.join(p[1] for p in X[(s,e)][1])
    else:
        c=con.setdefault(s,sqlite3.connect(D+'sharh-%s.db'%s)); b=c.execute("select body from entry where hadith=?",(e,)).fetchone()[0]
    return se,{cross2.st(w) for w in toks(b)}
if __name__=='__main__':
    H=set(V)|set(L); B={h:links.best(h) for h in H}; S=sorted({b[:2] for b in B.values() if b})
    with Pool(4) as p: W_=dict(p.imap_unordered(body,S,chunksize=200))
    pickle.dump({h:W_[b[:2]] for h,b in B.items() if b},open(W+'bodyw.pkl','wb')); print(len(H),len(S))
