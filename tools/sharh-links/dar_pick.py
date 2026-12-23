import sys;sys.path.insert(0,'/home/claude/w/scripts')
from cross2 import *
res=pickle.load(open('/home/claude/w/dar_cite.pkl','rb'))
D1,D2,D3,R=pickle.load(open('/home/claude/w/dec_s.pkl','rb')); O=pickle.load(open('/home/claude/w/own.pkl','rb'))
left=[h for h in out if out[h]['b']=='darimi' and h not in D1 and h not in D2 and h not in D3]
Z={h:res[h][2] for h in left if h in res and ((res[h][3][3]==1 and res[h][1]>=.2) or res[h][1]>=.5)}
print(len(Z)); import random;random.seed(9)
for h in random.sample(sorted(Z),45):
    y=Z[h]; print(round(res[h][1],2),out[h]['num'],' '.join((out[h]['n'][-3:]+['/']+out[h]['m'])[:20]),'||',out[y]['b'],out[y]['num'],' '.join((out[y]['n'][-3:]+['/']+out[y]['m'])[:20]))
pickle.dump(Z,open('/home/claude/w/dar_z.pkl','wb'))
print('=====')
D={'قال','رسول','الله','ان','النبي','يقول','انه','قالت','عن','بن'}
c=lambda o:' '.join([w for w in (o['n'][-2:]+['/']+o['m']) if w not in D][:15])
for h in sorted(Z):
    y=Z[h]
    if res[h][1]<.5: print(h,c(out[h]),'||',y,c(out[y]))
