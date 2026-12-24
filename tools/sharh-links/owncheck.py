"""The third check: a passage can belong to the right hadith and still say nothing about the words in front of the reader. It may explain
another part of a longer version, or only name who else has the hadith. For each linked hadith: how much of its own wording do its passages touch?
  -1    every passage only names sources (al-Fath al-Rabbani under تخريجه): left on the Musnad's own hadith and counted apart, taken off any other
  0     no word of the text in any passage: all read, a better passage put in (review3.json "repl") or taken off ("drop", "rows")
  <0.2  a word or two of a long text: a second passage that explains more of it put beside the first where one was found ("more")"""
import sys; sys.path.insert(0,'/home/claude/w/scripts')
from sig import *
ST=set('قال قالت رسول الله النبي ان انه عن من في ما لا الي علي يا كان فقال ثم هو له به بن ابي وهو او اذا قد لم هذا ذلك فلما حتي كل انا يقول'.split())
def st(w): return re.sub('^(وال|بال|كال|فال|لل|ال)','',w)
def expl(p,e):
    t=O[(p,e)]
    if p=='rabbani': t=re.sub(r'^\s*غريبه','',re.sub(r'(^|\s)تخريجه.*','',t,flags=re.S))
    return len(re.sub(r'\s+',' ',t).strip())
if __name__=='__main__':
    T=pickle.load(open(W+'links.pkl','rb')); O=pickle.load(open(W+'etext_all.pkl','rb')); E={}; R=[]
    def stems(k):
        if k not in E: n=norm(O[k]); E[k]={st(w) for w in (n.split() if isinstance(n,str) else n)}
        return E[k]
    for h,r in T.items():
        w={st(a) for a in set(out[h]['m'])-ST}; r=[x for x in r if x[0] not in('bab','ref')]
        if not r or not w or any(x[1:3] not in O for x in r): continue
        full=[x for x in r if expl(x[1],x[2])>=25]
        R.append((max(len(w&stems(x[1:3]))/len(w) for x in full) if full else -1,h,r[0][0]))
    print(collections.Counter((k,'takhrij' if b<0 else 'none' if b==0 else '<.2' if b<.2 else 'ok') for b,h,k in R))
    with open(W+'owncheck.txt','w') as f:
        for b,h,k in sorted(R):
            if b<.2: f.write('%d %.2f %s | %s\n'%(h,b,' '.join(out[h]['m'])[:120],re.sub(r'\s+',' ',O[T[h][0][1:3]])[:160]))
