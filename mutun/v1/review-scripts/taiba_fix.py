import sys,collections,re
def can(x): return re.sub('([ً-ِْ])ّ','ّ\\1',x)
src={};order=[]
for l in open(sys.argv[1],encoding='utf-8'):
    b,t=l.rstrip('\n').split('\t',1); src[b]=can(t); order.append(b)
bad=0;n=0
for l in open(sys.argv[2],encoding='utf-8'):
    if l.startswith('#') or not l.strip(): continue
    p=l.rstrip('\n').split('\t'); b,o,nw=p[0],can(p[1]),can(p[2])
    c=src[b].count(o)
    if c!=1: print('BAD',b,o,c); bad+=1; continue
    src[b]=src[b].replace(o,nw); n+=1
open(sys.argv[3],'w',encoding='utf-8').write('\n'.join(f'{b}\t{src[b]}' for b in order)+'\n')
print('applied',n,'bad',bad)
