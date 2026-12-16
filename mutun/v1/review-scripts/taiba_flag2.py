import re,sys
H='َُِ'; T='ًٌٍ'; S='ْ'; SH='ّ'
L='ء-غف-ي'
pats=[
  (f'[{L}][{H}{T}{S}{SH}]*[{H}{T}][{H}{T}{S}]','two vowels on one letter'),
 (f'(?<=[{L}])ا[{H}]','haraka on alif'),
 (f'ى[{H}]','haraka on alif maqsura'),
 (f'^[{L}][{H}{S}]?[{L}][{S}][{L}][{H}]','sukun early then vowel (shift?)'),
 (f'ة[{S}]','sukun on ta marbuta'),
 (f'[{T}]ا?[{L}]','tanween then letter'),
]
for line in open(sys.argv[1],encoding='utf-8'):
    b,t=line.rstrip('\n').split('\t',1); out=[]
    for w in t.split():
        for p,n in pats:
            if re.search(p,w): out.append(f'{n}: {w}'); break
    if out: print(b,' | '.join(out))
