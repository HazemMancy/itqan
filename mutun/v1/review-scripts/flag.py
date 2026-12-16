import re,sys
H='ً-ْ'  # harakat incl. sukun, shadda
lines=[l.rstrip('\n').split('\t',1) for l in open(sys.argv[1],encoding='utf-8')]
names=['أبوجعفر','يعقوب','روح','خلف','رويس','ابن وردان']
for n,t in lines:
    issues=[]
    for m in re.finditer(r'[ً-ِْ]{2,}',t):
        s=m.group()
        # allow shadda+haraka combos (shadda ّ not in this class), tanwin fatha + alif ok
        issues.append('doubled marks '+repr(s)+' near '+t[max(0,m.start()-4):m.end()+2])
    for m in re.finditer(r'(^|\s)[ً-ْ]+',t):
        issues.append('stray mark near '+t[max(0,m.start()-4):m.end()+3])
    for nm in names:
        for m in re.finditer(nm,t):
            seg=t[max(0,m.start()-3):m.end()+3]
            # undiacritized name inserted
            issues.append('bare name? '+seg)
    for w in t.replace('...','').split():
        letters=re.sub(r'[ً-ْٰـ\-]','',w)
        if len(letters)>=4 and not re.search(r'[ً-ْ]',w):
            issues.append('no marks: '+w)
        if len(letters)>=11: issues.append('long word (missing space?): '+w)
    if issues: print(n,'|',' ; '.join(issues))
