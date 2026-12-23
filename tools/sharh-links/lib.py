import re,unicodedata,sqlite3,collections,math,bisect,difflib
D='/home/claude/w/dl/'; S='/home/claude/w/src/'
DIA=re.compile("[\u0610-\u061a\u064b-\u065f\u0670\u06d6-\u06ed\u0640]")
def norm(s):
    s=DIA.sub("",unicodedata.normalize("NFC",s))
    s=re.sub("[آأإٱ]","ا",s).replace("ى","ي").replace("ة","ه").replace("ؤ","و").replace("ئ","ي")
    return " ".join(re.sub("[^ء-ي0-9]+"," ",s).split())
HON=re.compile(r"(?:^| )(?:صلي الله عليه و(?: ?اله و)? ?سلم|صلي الله عليه وعلي اله وسلم|رضي الله (?:تعالي )?(?:عنهما|عنهم|عنها|عنه|عنهن)|عز وجل|رضي الله)(?= |$)")
PERS=str.maketrans({"\u06a9":"ك","\u06aa":"ك","\u06cc":"ي","\u06be":"ه","\u06c1":"ه","\u06c0":"ه","\u06d5":"ه","\u06c3":"ه","\u067e":"ب","\ufeff":""})
def toks(s):
    s=unicodedata.normalize("NFKC",s).translate(PERS)
    s=HON.sub(" ",norm(s)); s=HON.sub(" ",s)
    out=[]
    for w in s.split():
        if w=='ابن':w='بن'
        if w in('ثنا','نا','انا','انبانا'): w='حدثنا' if w in('ثنا','نا') else 'اخبرنا'
        out.append(w)
    return out
def source(fn):
    """The commentator's own text. Badhl: every page prints Abu Dawud's text on top, then "===", then the commentary: the
    tops go. Fayd: what a modern centre added after the book's end ("شرح المركز") goes."""
    t=open(S+fn,encoding='utf-8').read()
    if fn=='fayd': return t[:t.index("### | من شرح المركز")].split("\n")
    if fn=='nayl' and not globals().get('NAYL_TOP'):
        # every page prints al-Muntaqa's text on top, then "[نيل الأوطار]", then al-Shawkani's commentary: the tops go
        k=t.index('#META#Header#End#'); pg=re.split(r"(PageV\d+P\d+)",t[k:]); out=[t[:k]]
        for i in range(0,len(pg),2):
            a=pg[i]; m=re.search(r"^### \|+ *\[نيل الأوطار\] *$",a,re.M)
            if m:
                a=a[m.end():].lstrip("\n"); prev=''.join(out[-3:]).rstrip(); prev=re.sub(r"(?:# )?PageV\d+P\d+$","",prev).rstrip()
                a=("\n~~"+a[2:]) if re.match(r"# (?!\(|و?قوله|\d+ -)",a) and prev and not prev.splitlines()[-1].startswith('###') and prev[-1] not in ".؟!:]" else "\n"+a
            elif i==0: pass
            out.append(a); out+=pg[i+1:i+2]
        return re.sub(r"\n# (PageV\d+P\d+)(?=\n~~)",r" \1",''.join(out)).split("\n")
    if fn!='badhl': return t.split("\n")
    k=t.index('#META#Header#End#'); pg=re.split(r"(PageV\d+P\d+)",t[k:]); out=[t[:k]]
    for i in range(0,len(pg),2):
        m=re.search(r"^# ===[ ]*$",pg[i],re.M)
        a=pg[i]
        if m:
            a=a[m.end():].lstrip("\n"); prev=''.join(out[-3:]).rstrip(); prev=re.sub(r"(?:# )?PageV\d+P\d+$","",prev).rstrip()
            # a sentence that runs over the page goes on in the same paragraph
            a=("\n~~"+a[2:]) if a.startswith("# ") and prev and prev[-1] not in ".؟!:]" and not re.match(r"# \(?\d+",a) else "\n"+a
        out.append(a); out+=pg[i+1:i+2]
    return re.sub(r"\n# (PageV\d+P\d+)(?=\n~~)",r" \1",''.join(out)).split("\n")
def load(fn,strip_notes=True):
    """list of [kind level, text, first page, last page]; heading level = number of |"""
    out=[];page="";cur=None;after=False
    for raw in source(fn):
        raw=raw.rstrip("\n")
        if raw.startswith(("######","#META#")): continue
        m=re.match(r"^(?:# )?PageV(\d+)P(\d+)\s*$",raw)
        if m:
            if m.group(1)!='00' : page="%d/%d"%(int(m.group(1)),int(m.group(2)))
            if cur is not None and m.group(1)!='00': cur[3]=page
            after=True; continue
        ms=re.findall(r"PageV(\d+)P(\d+)",raw)
        raw=re.sub(r"PageV\d+P\d+"," ",raw)
        if raw.startswith("~~"):
            if cur is not None: cur[1]+=" "+raw[2:].strip()
        elif raw.startswith("### "):
            m=re.match(r"^### (\|+|\$+)\s*(.*)",raw)
            cur=[len(m.group(1)) if m else 1,m.group(2).strip() if m else raw[4:],page,page]; out.append(cur); after=False
        elif raw.startswith("# "):
            t=raw[2:].strip()
            # page break in mid paragraph marks a "# " continuation
            cur=[0,t,page,page]; cur.append(after); out.append(cur); after=False
        elif raw.strip():
            if cur is not None: cur[1]+=" "+raw.strip()
        for a,b in ms:
            if a!='00':
                page="%d/%d"%(int(a),int(b))
                if cur is not None: cur[3]=page
    res=[]
    for o in out:
        t=re.sub(r"</?span[^>]*>|\bms\d+\b|\bAUTO\b"," ",o[1])
        t=unicodedata.normalize("NFC",t).replace("‏","").replace("‎","")
        o[1]=re.sub(r"\s+"," ",t).strip()
        res.append(o)
    return res
def quoted(t):
    "text the commentator puts in brackets"
    return " ".join(re.findall(r"[(«]([^()«»]*)[)»]",t))
def lcs(a,b):
    "matched tokens (difflib blocks, no junk)"
    sm=difflib.SequenceMatcher(None,a,b,autojunk=False)
    return sum(x.size for x in sm.get_matching_blocks())
def hadiths(book):
    db='hadith-more-v2.db' if book in('ahmad','darimi') else 'hadith-v3.db'
    c=sqlite3.connect(D+db)
    return c.execute("select h.id,h.num,h.arabic_num,h.text,h.section from hadith h join book b on b.id=h.book where b.key=? order by h.id",(book,)).fetchall()
V4={'bukhari':'fath-v4','muslim':'nawawi-v4','abudawud':'awn-v4','tirmidhi':'tuhfa-v4','nasai':'sindinasai-v4','malik':'baji-v4','ibnmajah':'sindimajah-v4','nawawi':'ibnrajab-v5'}
def v4have(book):
    s=sqlite3.connect(D+'sharh-%s.db'%V4[book]); q="select hadith from entry"
    if s.execute("select 1 from sqlite_master where name='variant'").fetchone(): q+=" union select hadith from variant"
    return {r[0] for r in s.execute(q)}
