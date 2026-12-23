"Bukhari gaps: the same hadith where Ibn Hajar comments on it (within al-Bukhari)"
import sys;sys.path.insert(0,'/home/claude/w/scripts')
import decide2 as d; from decide2 import *
F={r[0] for r in sqlite3.connect(D+'sharh-fath-v4.db').execute("select hadith from entry where length(body)>=200")}
V=v4have('bukhari'); X=[h for h in out if out[h]['b']=='bukhari' and h not in V]
if __name__=='__main__':
    R=cross(X,F,2); D1=decide(X,R,F); D1={x:v for x,v in D1.items() if v[0]!='o'}
    print(len(X),len(D1),collections.Counter(v[0] for v in D1.values())); pickle.dump(D1,open('/home/claude/w/fathx.pkl','wb'))
