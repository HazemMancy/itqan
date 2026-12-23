import sqlite3, json, sys
FILES={'warsh':'UthmanicWarsh_V21/UthmanicWarsh V21.json','qalun':'UthmanicQaloun_V21/UthmanicQaloun V21.json',
'duri':'UthmanicDouri_V20/UthmanicDouri V20.json','susi':'UthmanicSousi_V20/UthmanicSousi V20.json','shuba':'UthmanicShuba_V20/UthmanicShuba V20.json','bazzi':'','qunbul':''}
BASE='/home/claude/res/sources/kfgqpc/qpc-fonts/'
def text(r):
    c=sqlite3.connect(f'/tmp/rw/{r}.db'); out={}
    for (lay,) in c.execute('select layout from page order by n'):
        for line in lay.split('\n'):
            if line[:2] not in ('C ','T ','J '): continue
            for tok in line[2:].split(' '):
                s_,a_,k,t=tok.split(':',3)
                if k=='w': out.setdefault((int(s_),int(a_)),[]).append(t)
    return out
surah=int(sys.argv[1]); a0,a1=int(sys.argv[2]),int(sys.argv[3])
for r in (sys.argv[4].split(',') if len(sys.argv)>4 else FILES):
    T=text(r); c=sqlite3.connect(f'/tmp/rw/{r}.db')
    print('==',r)
    for s,a,w,k,h,ref in c.execute('select * from diff where surah=? order by ayah,word',(surah,)):
        hs,ha=map(int,ref.split(':'))
        if a0<=ha<=a1:
            words=T.get((s,a),[])
            rw=words[w-1] if 0<w<=len(words) else '?'
            print(f'  {ref} {k} {h} -> {rw}')
