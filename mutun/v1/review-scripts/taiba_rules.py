import re,sys
L='ء-غف-ي'; M='ً-ْ'
rules=[
 (re.compile(f'([{L}])يِ(?=\\s|$)'),'\\1ِي'),      # final kasra typed after ya
 (re.compile(f'([{L}])اَ'),'\\1َا'),               # fatha typed after alif
 (re.compile(f'([{L}])ىَ(?=\\s|$)'),'\\1َى'),      # fatha typed after alif maqsura
 (re.compile(f'(ِ[يى])ِ(?=\\s|$)'),'\\1'),          # extra kasra after ya with kasra before
 (re.compile('ُِ'),'ُ'),(re.compile('ٍِ'),'ٍ'),(re.compile('ٍٍ'),'ٍ'),(re.compile('ِِ'),'ِ'),(re.compile('ََ'),'َ'),
]
n=0;out=[]
for line in open(sys.argv[1],encoding='utf-8'):
    b,t=line.rstrip('\n').split('\t',1); o=t
    for r,s in rules: t=r.sub(s,t)
    if t!=o: n+=1
    out.append(f'{b}\t{t}')
open(sys.argv[2],'w',encoding='utf-8').write('\n'.join(out)+'\n'); print('changed bayts',n)
