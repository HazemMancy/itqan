import re,sys,unicodedata
def sk(s):
    s=re.sub('[ً-ْٰـ]','',s)
    s=s.replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ٱ','ا').replace('ى','ي').replace('ة','ه').replace('ؤ','و').replace('ئ','ي').replace('ء','')
    s=re.sub('[^ء-ي ]',' ',s); return ' '.join(s.split())
raw=open(sys.argv[1],encoding='utf-8').read()
body='\n'.join(l for l in raw.split('\n') if not l.startswith('#NewRec'))
body=body.replace('~~',' ').replace('\n',' ')
body=re.sub(r'PageV\d+P\d+','',body)
parts=re.split(r'\[(\d+)\]',body)
other={}
for i in range(1,len(parts)-1,2):
    other[int(parts[i])]=sk(parts[i+1].split('###')[0].split('# ')[0])
n=0
for line in open(sys.argv[2],encoding='utf-8'):
    b,t=line.rstrip('\n').split('\t',1); b=int(b)
    a=sk(t); o=other.get(b,'')
    if a.replace(' ','')!=o.replace(' ',''):
        n+=1; print(f'{b}\n  S: {a}\n  M: {o}')
print('diffs',n,'other count',len(other),file=sys.stderr)
