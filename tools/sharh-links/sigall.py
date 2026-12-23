"every passage of every sharh we hold, linked or not"
from etext import *; from etext import _V,_X,_R
import glob
O={}
for f in glob.glob(W+'dl/sharh-*.db'):
    s=os.path.basename(f)[6:-3] if 0 else f.split('/sharh-')[1][:-3]; text(s,1)
    for e,t in _V[s].items(): O[(s,e)]=t
print(collections.Counter(k[0] for k in O)); 
for k in _X: O[k]=text(*k)
for e in _R: O[('rabbani',e)]=text('rabbani',e)
print(collections.Counter(k[0] for k in O),len(O),sum(map(len,O.values()))); pickle.dump(O,open(W+'etext_all.pkl','wb'))
for f in glob.glob(W+'dl/sharh-*.db'):
    print(f[-20:],sqlite3.connect(f).execute('select count(*) from variant').fetchall())
