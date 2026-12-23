"""The text of every sharh entry as the app shows it, and the words it quotes: (pack, entry) -> text, lemmas."""
import sys; sys.path.insert(0,'/home/claude/w/scripts')
from ents import *
_X=pk('ents')[0]; _R=pk('rab')[0]; _V={}
def text(s,e):
    if s.endswith(('-v4','-v5')):
        if s not in _V: _V[s]=dict((r[0],r[1]+'\n'+r[2]) for r in sqlite3.connect(W+'dl/sharh-%s.db'%s).execute('select hadith,lead,body from entry'))
        return _V[s].get(e)
    if s=='rabbani': return '\n'.join(p[1] for p in _R[e])
    n,b,l=_X[(s,e)]; return '\n'.join(p[1] for p in (l or [])+b)
if __name__=='__main__':
    T=pk('links'); K=sorted({(x[1],x[2]) for t in (T,pk('links_before')) for r in t.values() for x in r}); miss=collections.Counter(); par=collections.defaultdict(list); O={}
    for s,e in K:
        t=text(s,e)
        if t is None: miss[s]+=1; continue
        O[(s,e)]=t; par[s].append((len(t),len(re.findall(r'\(([^()]{3,})\)',t)),len(re.findall(r'[«"]([^«»"]{3,})[»"]',t)),len(re.findall(r'\bقوله\b',t))))
    pickle.dump(O,open(W+'etext.pkl','wb')); print(len(K),dict(miss))
    for s,v in par.items(): print(s,len(v),'median length',sorted(x[0] for x in v)[len(v)//2],'no brackets',sum(x[1]==0 for x in v),'no quotes at all',sum(x[1]+x[2]+x[3]==0 for x in v))
