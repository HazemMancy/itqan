import sys;sys.path.insert(0,'/home/claude/w/scripts')
import os;os.environ['DOCS']='0'
from cross2 import *
A,EN,_=pickle.load(open('/home/claude/w/ashraf.pkl','rb'))
import random;random.seed(7); X=random.sample(sorted(A),3500)
R=cross(X,set(A)); rows=[]
for x,r in R.items():
    for p in r:
        y=p[0]
        if rule(p) and rule(p)!='z': continue
        if p[3]!=1: continue
        if EN[A[x]][1]!=EN[A[y]][1]:
            rows.append((x,p,None)); continue
        rows.append((x,p,A[x]==A[y]))
pickle.dump(rows,open('/tmp/calib.pkl','wb'))
