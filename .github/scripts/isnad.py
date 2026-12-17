#!/usr/bin/env python3
"""Confirmed narrators of each chain, from al-Mizzi's Tahdhib al-Kamal.

Usage: isnad.py kamal.md hadith-v1.db hadith-more-v1.db rijal-v1.db OUT.db REPORT.txt [WORKERS]

al-Mizzi's Tahdhib al-Kamal (ed. Bashar 'Awwad Ma'ruf) gives, for every narrator of the six books, the list of those he
narrates from and the list of those who narrate from him, with the symbols of the books in which each of those
narrations stands. A name in a chain is taken to be one narrator only when the book itself settles it:

  * the name fits that narrator's heading in al-Mizzi (his name, kunya, father or nisba as the chain writes it);
  * he and the narrator next to him in the chain list each other: the one is among the other's teachers and the
    other among the first's students; for the six books at least one of the two lists marks that narration with the
    symbol of this book, and al-Mizzi marks the narrator himself with it;
  * or, when no two-way listing settles a name, one of the two lists names the other with this book's symbol in words
    that fit no other entry of the whole book (al-Mizzi's lists are not always written on both sides); this second
    round only adds to the names the first round settled, and never changes them;
  * the first name of the chain lists the compiler (al-Bukhari, Muslim, ...) among those who narrate from him;
  * among all the narrators of that name, exactly one fits, and it stays one when the book symbols are set aside;
  * where the chain itself says who he is ("حدثنا عثمان يعني ابن غياث", "سفيان هو ابن عيينة"), that is part of his name;
  * a run of names that the rest of its chain contradicts is settled only when it holds three places or more, and a
    name written in full ("عبد الله بن وهب") is never settled by a looser reading (a forefather, a nisba) alone.

A name that is not settled this way is left out: the app shows it as plain text. Nothing is ranked or guessed.

For the narrator's card the entry is matched to Ibn Hajar's Taqrib al-Tahdhib (rijal-v1.db), which shortens the same
book in the same order: both lists are walked in order, and an entry is matched only when its name agrees with the
Taqrib's and both give the same book symbols. Entries with no such match keep al-Mizzi's own text.

The database:
  meta(k, v)
  kamal(id, num, name, syms, narrator, text)   id: the entry's place in the book (from 0); narrator: Taqrib id or NULL
  chain(hadith, names)                         how many names were read in the hadith's chain
  link(hadith, pos, at, len, lead, kamal)      pos: the name's place in the chain (from 0); at/len: its words in the
                                               hadith's text, counted as HadithText.words counts them; lead 1 when
                                               the first word carries "و" ("وعفان") that isn't part of the name
"""
import bisect, collections, multiprocessing, os, pickle, re, sqlite3, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402

# ---------------------------------------------------------------------------------------------------------------------
# Reading the book

PAGE = re.compile(r"PageV\d+P\d+|ms\d+")
HEAD = re.compile(r"^### \$+\s*\(?(\d*)\)?\s*[-–]?\s*(.*)$")


def continuation(raw):
    """Some lines of the copy are marked as headings by mistake ("### $$$ عبيد (خ م) ، وأبي إسحاق...")."""
    m = HEAD.match(raw)
    if not m or m.group(1):
        return False
    t = m.group(2).strip()
    if t.startswith("،") or t.startswith("بن "):
        return True
    if re.search(r"\([^()]{1,14}\)\s*[،,]\s*و", t) and not re.search("يأتي|تقدم", t):
        return True
    return bool(re.search(r"(سمعت|أخبرنا|حدثنا|عن أبيه)", t[:80]))


def lines(path):
    """Logical paragraphs: [kind, text]; kind 'h' entry heading, 'p' paragraph, 'x' other heading."""
    out = []
    for raw in open(path, encoding="utf-8"):
        raw = raw.rstrip("\n")
        if raw.startswith("######") or raw.startswith("#META#"):
            continue
        if raw.startswith("### ") and out and continuation(raw):
            out[-1][1] += " " + re.sub(r"^### \$+\s*", "", raw)
        elif raw.startswith("### "):
            out.append(["h" if HEAD.match(raw) else "x", raw])
        elif raw.startswith("# "):
            out.append(["p", raw[2:]])
        elif raw.startswith("~~") and out:
            out[-1][1] += " " + raw[2:]
    for o in out:
        t = PAGE.sub(" ", o[1])
        t = re.sub(r"\(\d{1,2}\)", " ", t)  # footnote marks
        o[1] = re.sub(r"\s+", " ", unicodedata.normalize("NFC", t)).strip()
    return out


SYMP = re.compile(r"\(([^()]{1,40})\)")
SYMWORDS = set("صد ف ل كد خ م د ت س ق ع 4 خت بخ عخ ر ي كن سي مد قد خد تم فق مق عس ص".split())


def split_list(text):
    """'A (خ م) ، وB، وأبي C (د)' -> [(name, {symbols})]"""
    items = []
    parts = [q for p in re.split(r"[،,:]\s*|\s[-–]\s", text)
             for q in re.split(r"\sو(?=(?:أبو|أبي|أبا|ابن|[^\s]+\sبن)\s)", p)]
    for part in parts:
        part = part.strip(" .")
        if not part:
            continue
        syms = set()
        for m in SYMP.finditer(part):
            ws = []
            for w in m.group(1).split():
                if w not in SYMWORDS and all(ch in SYMWORDS for ch in w):
                    ws.extend(w)
                else:
                    ws.append(w)
            if ws and all(w in SYMWORDS for w in ws):
                syms |= set(ws)
        name = SYMP.sub(" ", part)
        name = re.sub(r"^و(?=\S)", "", name.strip())
        name = re.sub(r"^(?:عن|وعن)\s+", "", name)
        name = re.sub(r"\s+", " ", name).strip(" .")
        if name:
            items.append((name, syms))
    return items


def split_syms(tok):
    """A run of symbols written together ("دت", "خدس", "دفق") as the book's symbols, longest first; None if it isn't."""
    if tok in SYMWORDS or tok == "تمييز":
        return [tok]
    best = {0: []}
    for i in range(1, len(tok) + 1):
        for k in (2, 1):
            if i - k in best and tok[i - k:i] in SYMWORDS and (i not in best or len(best[i]) > len(best[i - k]) + 1):
                best[i] = best[i - k] + [tok[i - k:i]]
    return best.get(len(tok))


def head_syms(rest):
    """The symbols before an entry's name, as the copy writes them: "خ م د: X", "دت س: X", "مق، د، ت: X", "4 - X",
    "(د ت س) : X", "ز 4: X", "ت سى: X"."""
    rest = rest.lstrip("|:،,-–•·.) ")
    rest = re.sub(r"^\((?:أ|أب)\)\s*:?\s*[-–]?\s*", "", rest)  # the copy's own marks before the symbols
    rest = re.sub(r"^[بجد]\s*[-–]\s*\[?", "", rest)  # "ب - تمييز": the second, third of one name
    m = re.match(r"^((?:\(?[^\s:،,\-–()]{1,5}\)?[\s،,]*){1,8}?)\s*[:\-–]\s*(.+)$", rest)
    if m:
        out = []
        for tok in re.split(r"[\s،,]+", m.group(1).strip()):
            tok = tok.strip("()[]").replace("ى", "ي")
            if not tok or tok == "أ" or tok.isdigit() and tok != "4":
                continue
            if re.fullmatch(r"4\d", tok):  # "4", and "40" where a footnote number ran into it
                tok = "4"
            got = split_syms(tok)
            if got is None and tok[:1] in "زح" and len(tok) > 1:
                got = split_syms(tok[1:])
                got = [tok[0]] + got if got is not None else None
            if got is None and len(tok) <= 2 and all(ch in "خمدتسقعريزفلكصنح" for ch in tok):
                got = [tok]  # a mark of one of the smaller books, as the copy writes it ("ز", "سن")
            if got is None:
                out = None
                break
            out += got
        if out:
            return out, m.group(2)
    return [], rest


# Slips in the digital copy of the Tahdhib, each found once and checked against the rest of the book: in al-Zuhri's list
# of teachers "وشعبة بن المسيب (ع)" stands where every print has "وسعيد بن المسيب (ع)" (the book has no Shu'ba ibn
# al-Musayyib, and Sa'id's own entry lists al-Zuhri among his students with the same mark).
SLIPS = [("وشعبة بن المسيب (ع)", "وسعيد بن المسيب (ع)")]
STUDENTS_FIXED = []


def first_sentence(body):
    """The opening sentence of an entry's paragraphs, joined: the copy breaks a paragraph at a page ("مولى أنس /
    بن مالك"). It ends at the first full stop, or where the list of teachers begins."""
    return re.split(r"\.\s|\.$|\s(?:روى|روت) عن", " ".join(body), 1)[0].strip()


def entries(path):
    out, cur = [], None
    seen = {old: 0 for old, _ in SLIPS}
    for kind, t in lines(path):
        if kind == "h":
            m = HEAD.match(t)
            rest = m.group(2).lstrip("•·-– ").strip()
            syms, name = head_syms(rest)
            cur = dict(num=int(m.group(1)) if m.group(1) else 0, syms=syms, name=name.strip(), body=[])
            out.append(cur)
        elif kind == "x":
            cur = None
        elif cur is not None:
            for slip, fix in SLIPS:
                if slip in t:
                    seen[slip] += t.count(slip)
                    t = t.replace(slip, fix)
            cur["body"].append(t)
    bad = [slip for slip, n in seen.items() if n != 1]
    if bad:
        raise SystemExit(f"slips not found exactly once (has the source changed?): {bad}")
    for e in out:
        e["name"] = re.sub(r"^[-–\s]+", "", e["name"]).replace(" بن بن ", " بن ")
        pre = []  # the name may run on into the paragraphs before "روى عن"
        for b in e["body"]:
            if re.match(r"^(روى|وروى|قال|وقال|ذكره|كان|مات)\b", b) or "روى عن" in b or "روت عن" in b:
                break
            pre.append(b)
        if pre and len(" ".join(pre)) < 300:
            e["name"] = e["name"] + " " + " ".join(pre)
        elif pre and re.search(r"(?:\bبن|\bابن|ويقال:?|،)$", e["name"].strip()):
            # the heading breaks off in the middle of the lineage: it goes on to the end of the first sentence
            sentence = re.split(r"\.\s|\.$", pre[0], 1)[0]
            e["name"] = e["name"].strip() + " " + sentence[:250]
            # the page shows the whole sentence, which a page break in the copy can carry on into the next
            # paragraph; matching reads the first 250 letters as before
            whole = first_sentence(e["body"])
            e["tail"] = whole[250:] if whole.startswith(sentence[:250]) else sentence[250:]
        e["name"] = e["name"].replace("النخعفي", "النخعي")  # a slip in the copy (Alqama b. Qays)
        if e["body"] and "tail" not in e and re.search(
                r"(?:\bبن|\bابن|\bبنت|\bأبو|\bأبي|\bأم|ويقال:?|وقيل:?|،)$", e["name"].strip()):
            # still broken off (a long first paragraph, or one that runs on into "روى عن"): the page shows the
            # heading to the end of that paragraph's first sentence; matching keeps the name as it was
            e["tail"] = " " + first_sentence(e["body"])
        # A slip of the copy in 13 entries (Aslam mawla 'Umar among them): the list of students opens "روى عن:" as
        # the list of teachers did. Al-Mizzi always gives the teachers, then the students, so in an entry with two
        # paragraphs so opened and none opened "روى عنه", the second is the students.
        opens = [k for k, b in enumerate(e["body"]) if re.match(r"^و?(?:روى|روت) عن\s*:", b)]
        if len(opens) >= 2 and not any(re.match(r"^و?(?:روى|روت) عنها?\s*:", b) for b in e["body"]):
            k = opens[1]
            e["body"][k] = re.sub(r"^و?(روى|روت) عن", r"\1 عنه", e["body"][k], 1)
            STUDENTS_FIXED.append(e["name"][:60])
        body = " ".join(e["body"])
        e["text"] = body
        t_m = re.search(r"(?:روى|روت) عن\s*:?\s*(.*?)(?=(?:روى|وروى) عنها?\s*:|$)", body)
        s_m = re.search(r"(?:وروى|روى) عنها?\s*:?\s*(.*?)(?=\s(?:قال|وقال|ذكره|وذكره|مات|توفي|وكان)\s|$)", body)
        e["teachers"] = split_list(t_m.group(1)) if t_m else []
        e["students"] = split_list(s_m.group(1)) if s_m else []
        if not e["teachers"] and not e["students"]:
            # the short form of an entry with one or two names: "عن: فلان (د) في النهي عن كذا. وعنه: فلان (د)."
            whole = e["name"] + " " + body
            t2 = re.search(r"(?:^|\s)(?:يروي |روى |روت )?عن\s*:\s*([^.:]*?)(?=\s+(?:في|حديث|قال|وقيل|وعنه|وعنها|ويروي)\b|[.:]|$)", whole)
            s2 = re.search(r"(?:^|\s)(?:وعنه|وعنها|ويروي عنه|ويروي عنها)\s*:\s*([^.:]*?)(?=\s+(?:في|حديث|قال|وقيل)\b|[.]|$)", whole)
            # the end sections ("فلان أيضا", "[وهم]", names in one chain) mostly point at a man who has his own entry:
            # they are read only when they give both sides, and never as a second "عبد الله بن وهب"
            nm = e["name"].split("<")[0].strip()
            if (e["num"] or s2) and not re.search(r"أيضا\s*\.?\s*$", nm) and not re.match(r"^[\[(]?\s*وهم", nm):
                # "عن: أبي غالب، عن أبي أمامة": the first name is his teacher, the rest is that teacher's chain
                e["teachers"] = split_list(re.split(r"[،,]?\s*\bعن\s", t2.group(1), 1)[0]) if t2 else []
                e["students"] = split_list(s2.group(1)) if s2 else []
        del e["body"]
    # "وإسماعيل بن مسلم اليشكري": a second entry of one name, written on after the first with "و"
    first = collections.Counter(normalize(e["name"]).split()[0] for e in out if normalize(e["name"]).split())
    for e in out:
        w = normalize(e["name"]).split()[:1]
        if w and w[0].startswith("و") and len(w[0]) > 3 and first[w[0][1:]] >= 3 and first[w[0]] < first[w[0][1:]]:
            e["name"] = re.sub(r"^\s*و", "", e["name"])
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Names

KIN = {"مولاه": "مولاه", "مولاته": "مولاه", "مولاتها": "مولاه", "اخيه": "اخيه", "اخته": "اخته", "اخيها": "اخيه",
       "ابيه": "ابيه", "ابيها": "ابيه", "امه": "امه", "امها": "امه", "جده": "جده", "جدها": "جده", "جدته": "جدته",
       "عمه": "عمه", "عمها": "عمه", "عمته": "عمته", "خاله": "خاله", "خالته": "خالته", "ابنه": "ابنه", "ابنها": "ابنه",
       "ابنته": "ابنته", "امراته": "امراته", "زوجته": "امراته", "زوجها": "زوجها", "زوجه": "زوجها", "سيده": "مولاه"}


KNOWN = {"معروف", "المعروف", "يعرف", "ويعرف", "ملقب", "الملقب", "يلقب", "ويلقب", "لقبه", "ولقبه"}


def words(s):
    out = []
    for w in " ، ".join(normalize(x) for x in re.split(r"[،,]", s)).split():
        if w == "،":
            out.append(w)
            continue
        if w == "ابن":
            w = "بن"
        w = w.replace("اوو", "او")  # "طاووس", "داوود"
        if w in ("ابي", "ابا"):
            w = "ابو"
        if w.startswith("ال") and len(w) > 3 and w != "الله":
            w = w[2:]
        elif w.startswith("بال") and len(w) > 5:  # "المعروف بالأعرابي"
            w = w[3:]
        elif out and out[-1] in KNOWN and w.startswith("ب") and len(w) > 3:  # "المعروف بغندر", "يعرف بابن علية"
            w = "بن" if w == "بابن" else w[1:]
        out.append(w)
    j = []
    for w in out:  # two-word names: "عبد الله", "عبد الرحمن", "عبيد الله"
        if w == "،":
            j.append(w)
        elif j and (j[-1] == "عبد" or (w == "الله" and j[-1] not in ("بن", "ابو", "عبد"))):
            j[-1] = j[-1] + "_" + w
        else:
            j.append(w)
    return [w for w in j if w != "،"]  # never across a comma: "شراحيل بن عبد، الشعبي"


def rejoin(ws):
    """Two-word names joined as words() joins them, for pieces split after it ran."""
    j = []
    for w in ws:
        if j and (j[-1] == "عبد" or (w == "الله" and j[-1] not in ("بن", "ابو", "عبد"))):
            j[-1] = j[-1] + "_" + w
        else:
            j.append(w)
    return j


def item_parse(s):
    """(kin, words) of a list item: 'أبيه عروة بن الزبير' -> ('ابيه', [عروه, بن, زبير])."""
    ws = words(s)
    kin = None
    if ws and ws[0] in KIN:
        kin = KIN[ws[0]]
        ws = ws[1:]
    elif len(ws) > 1 and ws[-1] in KIN:  # "نافع مولاه"
        kin = KIN[ws[-1]]
        ws = ws[:-1]
    elif len(ws) > 1 and ws[0] in ("بن", "بنت") and ws[1] in (
            "اخيه", "اخته", "عمه", "ابنه", "خاله", "اختها", "اخيها", "اخي", "عمها", "ابنها", "ابنته", "خالها", "خالته",
            "عمته", "زوجته", "مولاه"):
        kin = "بن " + ws[1]
        ws = ws[2:]
    return kin, ws


def heading(e):
    """The name as the page shows it: al-Mizzi's whole first sentence, with the other forms of the name after it
    ("وقيل: ..."). proper_name cuts it shorter for matching, before "ابن عم" or "أخو"; shown, that cut left headings
    such as "عبد الله بن عباس ... أبو العباس المدني، ابن"."""
    t = re.sub(r"\s+", " ", e["name"] + e.get("tail", ""))
    parts = re.split(r"\.\s*", t)
    keep = [parts[0]]
    for p in parts[1:]:
        if re.match(r"^(وقيل|ويقال|قيل|يقال)\b", p):
            keep.append(p)
        else:
            break
    t = ". ".join(keep)
    t = re.sub(r"\s+([،,])", r"\1", t)  # "البصري ، مولى": the space before a comma, left by a footnote mark
    t = re.sub(r"،(?:\s*،)+", "،", t)  # "عبيدة، ، ويقال": the comma left on both sides of a mark
    return t.strip(" ،,.")


def proper_name(t):
    """The narrator's own name in a heading: up to the first full stop that does not open another form of it
    ("وقيل: ابن عيسى"), and before words that name someone else ("أخو فلان", "والد فلان")."""
    t = re.sub(r"\s+", " ", t)
    parts = re.split(r"\.\s*", t)
    keep = [parts[0]]
    for p in parts[1:]:
        if re.match(r"^(وقيل|ويقال|قيل|يقال)\b", p):
            keep.append(p)
        else:
            break
    t = " ".join(keep)
    return re.split(r"(?:[،,]\s*|\s+)(?:أخو|أخي|اخو|والد|ابن أخي|ابن أخت|صاحب|زوج|ختن|جد|خال|عم|صهر|ربيب|كاتب|راوية)\s", t)[0]


NISBA_STOP = {"بن", "بنت", "ابو", "ام"}


def name_parts(ws):
    """The genealogical prefix ('X بن Y بن Z') and the rest (nisbas)."""
    k = 0
    while k + 1 < len(ws) and ws[k + 1] in ("بن", "بنت"):
        k += 2
    return ws[:k + 1], ws[k + 1:]


def in_order(want, have, start=0):
    j = start
    for w in want:
        while j < len(have) and have[j] != w:
            j += 1
        if j >= len(have):
            return False
        j += 1
    return True


def contiguous_at(want, have):
    n = len(want)
    return [i for i in range(len(have) - n + 1) if have[i:i + n] == want]


# words before a kunya that make it someone else's: "ابن أبي أمامة", "أمها أم سلمة", "مولى أبي هريرة"
NOT_OWN = {"بن", "بنت", "مولي", "مولاه", "مولاها", "امه", "امها", "ابوه", "ابوها", "اخو", "اخي", "اخت", "زوج", "زوجه",
           "ابنه", "ابنها", "جده", "جدته", "عم", "عمه", "خال", "خاله", "ربيب", "ربيبه", "صاحب", "كاتب", "حفيد", "سبط",
           "ختن", "والد", "والده", "صهر", "لال", "ال", "زمن", "عهد", "ايام", "امره", "امير", "عامل", "قاضي",
           "قاضيها", "غلام", "حاجب", "في"}


def own_kunya(head, i):
    if i == 0:
        return True
    w = head[i - 1]
    w = w[1:] if w.startswith("و") and len(w) > 2 else w
    return w not in NOT_OWN and not re.fullmatch(r"(?:ام|اب|ابو|اخ|اخو|اخت|ابن|بنت|جد|عم|خال)(?:ه|ها|هما|هم)", w)


def names_match(chain, head, loose=False):
    """The chain's name can be the narrator whose heading is head. Strict: as his name is written; loose: by a
    forefather, a grandfather or a nisba as well."""
    if not chain or not head:
        return False
    if chain[0] == "بن":  # "ابن عمر": his father; "ابن شهاب": a forefather (loose)
        pre, rest = name_parts(chain[1:])
        if pre and pre[-1] in ("ابو", "ام") and rest:  # "ابن أبي ربيعة": the kunya whole, not "ابن أبي" and a nisba
            pre, rest = pre + rest[:1], rest[1:]
        if not loose:
            return len(head) > 1 and head[1:2 + len(pre)] == ["بن"] + pre and in_order(rest, head, 2 + len(pre))
        for i in contiguous_at(["بن"] + pre, head):
            if i % 2 == 1 and i <= 7 and all(head[k] == "بن" for k in range(1, i, 2)) \
                    and in_order(rest, head, i + len(pre) + 1):
                return True
        return False
    if chain[0] in ("ابو", "ام"):  # kunya: "ابو هريره", "ابو بكر بن ابي شيبه", "ام سلمه"
        if len(chain) < 2:
            return False
        kun, rest = chain[:2], chain[2:]
        for i in contiguous_at(kun, head):
            if not own_kunya(head, i):
                continue
            if not rest:
                return True
            if rest[0] == "بن":
                if head[i + 2:i + 2 + len(rest)] == rest:
                    return True
                if loose and contiguous_at(rest, head):
                    return True
                continue
            if in_order(rest, head, i + 2):
                return True
        return False
    pre, rest = name_parts(chain)
    if head[:len(pre)] == pre and in_order(rest, head, len(pre)):
        return True
    if loose and head[0] == chain[0] and len(chain) >= 3 and chain[1] == "بن":
        # "عثمان بن أبي شيبة", "إسماعيل ابن علية": named after a forefather further up, or known as "ابن فلان"
        for i in contiguous_at(chain[1:], head):
            if i >= 3 and (head[i - 2] == "ابو" or head[i - 1] in KNOWN):
                return True
        if len(pre) >= 5 and head[:3] == pre[:3] and all(w == "بن" for w in pre[1::2]):
            # "أحمد بن عمرو بن السرح": his own name and his father's as in the heading, then a forefather further up
            for i in contiguous_at(pre[3:], head):
                if i >= 5 and all(head[k] == "بن" for k in range(3, i, 2)) and in_order(rest, head, i + len(pre) - 3):
                    return True
    if loose and head[0] == chain[0]:
        if len(pre) >= 3:
            # "عبد الرحمن بن شيبه": named after his grandfather (X بن A بن Y), nisbas after it in order
            return len(head) > 4 and head[1] == "بن" and head[3] == "بن" and head[4:4 + len(pre) - 2] == pre[2:] \
                and in_order(rest, head, 4 + len(pre) - 2)
        if in_order(rest, head, 1):  # "محمد التيمي"
            return True
    if len(chain) > 1 and chain[0] not in NISBA_STOP:  # "الحميدي عبد الله بن الزبير": a nisba before the name
        pre2, rest2 = name_parts(chain[1:])
        if len(pre2) >= 3 and head[:len(pre2)] == pre2 and chain[0] in head and in_order(rest2, head, len(pre2)):
            return True
    if len(chain) == 1 and loose and chain[0] not in NISBA_STOP:
        # a nisba or laqab alone ("الزهري"), not a forefather's or a patron's name
        for i in range(1, len(head)):
            if head[i] == chain[0] and head[i - 1] not in ("بن", "بنت", "ابو", "ام", "مولي", "اخو", "اخي", "اسمه",
                                                         "واسمه", "اسمها", "واسمها"):
                return True
    return False


def item_refers(item, head):
    """A list item (as al-Mizzi writes the name) is this narrator."""
    if not item or not head:
        return False
    if item[0] in ("ابو", "ام"):
        if len(item) < 2:
            return False
        return any(in_order([w for w in item[2:] if w != "بن"], head, 0) for i in contiguous_at(item[:2], head)
                   if own_kunya(head, i))
    if item[0] == "بن":
        # "ابن أبي علقمة" is not every "... بن أبي ...": with a kunya the name after it must follow too
        n = 3 if len(item) > 2 and item[1] in ("ابو", "ام") else 2
        return bool(contiguous_at(item[:n], head))
    if head[0] != item[0]:
        return False
    if in_order([w for w in item[1:] if w != "بن"], head, 1):
        return True
    pre, rest = name_parts(item)  # "شعبة بن الحجاج وجالسه نحوا من عشرين سنة": the name, then a remark
    return 3 <= len(pre) < len(item) and head[:len(pre)] == pre and rest[0].startswith("و") and len(rest[0]) > 3 \
        and rest[0][1:] not in head


def refers(item, head):
    return item_refers(item, head) or (len(item) == 1 and item[0] in head)


# ---------------------------------------------------------------------------------------------------------------------
# Books

SYM = {1: "خ", 2: "م", 3: "د", 4: "ت", 5: "س", 6: "ق"}
COMPILER = {1: [["بخاري"]], 2: [["مسلم"], ["مسلم", "بن", "حجاج"]], 3: [["ابو", "داود"]], 4: [["ترمذي"], ["ابو", "عيسي"]],
            5: [["نسايي"]], 6: [["بن", "ماجه"]],
            11: [["احمد", "بن", "حنبل"], ["احمد", "بن", "محمد", "بن", "حنبل"]],
            12: [["عبد_الله", "بن", "عبد_رحمن", "دارمي"], ["دارمي"]]}


def has_sym(syms, b):
    s = SYM.get(b)
    if s is None:
        return True
    return s in syms or "ع" in syms or ("4" in syms and s in "دتسق")


class Kamal:
    def __init__(self, allx):
        for n, e in enumerate(allx):
            e["oi"] = n
        self.es = [e for e in allx if e["teachers"] or e["students"]]
        self.idx = collections.defaultdict(list)
        self.malik = None
        for i, e in enumerate(self.es):
            e["hw"] = words(proper_name(e["name"]))[:40]
            e["tw"] = [item_parse(n) + (s,) for n, s in e["teachers"]]
            e["sw"] = [item_parse(n) + (s,) for n, s in e["students"]]
            hw = e["hw"]
            keys = set()
            if hw:
                keys.add(hw[0])
            for k in range(len(hw) - 1):
                if hw[k] in ("ابو", "بن", "ام"):
                    keys.add(hw[k] + " " + hw[k + 1])
            for k in keys:
                self.idx[k].append(i)
            for w in set(hw[1:]):
                self.idx["*" + w].append(i)
            if e["num"] == 5728 and hw[:3] == ["مالك", "بن", "انس"]:
                self.malik = i
        # numbered entries with no lists: not linked, but a list's name may still be theirs
        self.bare = collections.defaultdict(list)
        for e in allx:
            if e["num"] and not (e["teachers"] or e["students"]):
                hw = words(proper_name(e["name"]))[:40]
                for k in {hw[0]} if hw else set():
                    self.bare[k].append(hw)
                for k in range(len(hw) - 1):
                    if hw[k] in ("ابو", "بن", "ام"):
                        self.bare[hw[k] + " " + hw[k + 1]].append(hw)
        # "أبي هريرة وعائشة": two names in one item of a list, joined by "و" with no comma
        for e in self.es:
            for key in ("tw", "sw"):
                e[key] = [x for it in e[key] for x in self.split_joined(it)]
        # entries without a number (mostly in the kunya section) that restate a numbered one:
        # "أبو اليمان الحكم بن نافع" is the entry "الحكم بن نافع"
        self.canon = {}
        kmap = collections.defaultdict(set)  # "ابو قلابه": the numbered entries whose full heading gives that kunya
        full = {}
        for F, f in enumerate(self.es):
            if f["num"]:
                full[F] = words(proper_name(f["name"]))
                for k in range(len(full[F]) - 1):
                    if full[F][k] in ("ابو", "ام") and own_kunya(full[F], k):
                        kmap[full[F][k] + " " + full[F][k + 1]].add(F)
        for i, e in enumerate(self.es):
            hw = e["hw"]
            if e["num"] or not hw or hw[0] not in ("ابو", "ام", "بن", "بنت"):
                continue
            found = set()
            # "أبو قلابة بن زيد الجرمي. اسمه عبد الله بن زيد، وقد تقدم": the name may stand in the first words after
            # the heading
            hw = hw + words(re.split(r"[.]", e["text"].split("روى")[0], 1)[0])[:20]
            starts = {2} | {k + 1 for k, w in enumerate(hw[:24]) if w in ("اسمه", "اسمها", "هو", "هي", "واسمه", "واسمها")}
            for k in sorted(starts):
                if k + 1 >= len(hw) or hw[k + 1] not in ("بن", "بنت") or hw[k] in ("بن", "ابو", "ام"):
                    continue
                for F in self.idx.get(hw[k], []):
                    f = self.es[F]
                    if not f["num"]:
                        continue
                    g, m = f["hw"], 0
                    while m + 1 < len(g) and g[m + 1] in ("بن", "بنت"):
                        m += 2
                    g = g[:min(m + 1, len(hw) - k)]
                    kun = hw[:2] if hw[0] in ("ابو", "ام") else None
                    if kun and not any(f["hw"][x:x + 2] == kun for x in range(len(f["hw"]) - 1)):
                        continue
                    if len(g) >= 3 and hw[k:k + len(g)] == g:
                        found.add(F)
                if found:
                    break
            if not found and e["hw"][0] in ("ابو", "ام") and re.search(r"تقدم\s+في\s+الاسماء|تقدم في الأسماء", e["text"]):
                # "أبو قلابة بن زيد الجرمي ... وقد تقدم في الأسماء": the numbered entry that carries this kunya and name
                item = e["hw"][:e["hw"].index("صاحب")] if "صاحب" in e["hw"] else e["hw"][:6]
                for F in kmap.get(item[0] + " " + item[1], ()):
                    if item_refers(item, full[F]) and expand(self.es[F]["syms"]) & expand(e["syms"]):
                        found.add(F)
            if len(found) == 1:
                self.canon[i] = found.pop()

    def split_joined(self, it):
        kin, ws, syms = it
        out, cur = [], []
        for w in ws:
            if cur and len(w) > 2 and w.startswith("و") and w not in self.idx and (
                    w[1:] in ("ابو", "ابي", "ابا", "بن", "ام", "عبد", "عبيد") or w[1:] in self.idx):
                out.append(cur)
                w = w[1:]
                if w in ("ابي", "ابا"):
                    w = "ابو"
                cur = [w]
            else:
                cur.append(w)
        out.append(cur)
        if len(out) == 1:
            return [it]
        return [(kin if k == 0 else None, rejoin(c), syms) for k, c in enumerate(out) if c]

    def by_item(self, item):
        if not item:
            return []
        if len(item) == 1:
            return self.idx.get(item[0], []) + self.idx.get("*" + item[0], [])
        key = item[0] if item[0] not in ("ابو", "بن", "ام") else item[0] + " " + item[1]
        return [i for i in self.idx.get(key, []) if item_refers(item, self.es[i]["hw"])]


CHAIN_KIN = {"ابيه": "ابيه", "ابي": "ابيه", "عمه": "عمه", "جده": "جده", "امه": "امه", "خاله": "خاله", "اخيه": "اخيه",
             "مولاه": "مولاه", "مولاته": "مولاه", "مولاتها": "مولاه", "ابيها": "ابيه", "جدي": "جده", "عمي": "عمه",
             "امي": "امه", "خالي": "خاله", "اخي": "اخيه", "مولاي": "مولاه", "عمتي": "عمته", "خالتي": "خالته"}


def candidates(K, cw, b, loose, nisba=False):
    if not cw:
        return []
    if cw[0] in ("ابو", "بن", "ام") and len(cw) > 1:
        pool = K.idx.get(cw[0] + " " + cw[1], [])
    elif len(cw) == 1 and loose:
        # a word alone may be a nisba or laqab ("الزهري") only when it has the article
        pool = K.idx.get(cw[0], []) + (K.idx.get("*" + cw[0], []) if nisba else [])
    else:
        pool = K.idx.get(cw[0], [])
        if loose and len(cw) > 1 and cw[0] not in NISBA_STOP:
            pool = pool + K.idx.get(cw[1], [])
    out = set()
    for F in set(pool):
        e = K.es[F]
        if b in SYM and not has_sym(e["syms"], b):
            continue
        if names_match(cw, e["hw"], loose):
            out.add(K.canon.get(F, F))
    return list(out)


ONE_SIDED = True
NISBA_ONE = False
CHAIN_WORDS = 40  # the chain is read in the first words only: past them the matn may be read as names
ISLAND = 3  # a run cut off from the rest of its chain must hold this many positions to stand


def only(K, item, F, owner=None):
    """The list item names this entry and no other in the whole book, the entries without lists included (the entry
    whose list it is aside: a man is not his own teacher, "جده أبي بردة بن أبي موسى" in Burayd's list)."""
    if len(item) < 2:
        return False
    got = {K.canon.get(x, x) for x in K.by_item(item)} - {K.canon.get(owner, owner)}
    if got != {K.canon.get(F, F)}:
        return False
    key = item[0] if item[0] not in ("ابو", "بن", "ام") else item[0] + " " + item[1]
    return not any(item_refers(item, hw) for hw in K.bare.get(key, ()))


def teaches(K, E, F, b, strict, kin=None):
    """F is among E's teachers and E among F's students; when strict, one of the two marks it with this book.
    Al-Mizzi's lists are not always mutual: one side alone is enough when its item names that entry and no other, and
    (when strict) carries this book's mark."""
    # "عن أبيه": the item names the father, so his heading must begin with that name; a word alone anywhere in a
    # heading is not enough ("أبيه أسلم" is not 'Abd Allah ibn 'Umar, whose heading says "أسلم قديما مع أبيه").
    hF = K.es[F]["hw"]
    t = [(iw, s) for ik, iw, s in K.es[E]["tw"]
         if (not kin or ik == kin) and (item_refers(iw, hF) or (len(iw) == 1 and hF[:1] == iw) if kin else refers(iw, hF))
         and mawla_ok(ik, iw, K.es[E]["hw"], hF)]
    u = [(sw, ss) for sk, sw, ss in K.es[F]["sw"] if refers(sw, K.es[E]["hw"]) and mawla_ok(sk, sw, K.es[E]["hw"], K.es[F]["hw"])]
    if t and u:
        if not strict:
            return True
        if any(has_sym(s, b) for _, s in t) or any(has_sym(s, b) for _, s in u):
            return True
    if not ONE_SIDED or kin:
        return False
    # One side alone is not enough where the other side's list names someone of that name as its owner's freedman
    # and he is not this narrator: Ibn 'Umar's "ونافع مولاه" says which Nafi' he means.
    hwE, hwF = K.es[E]["hw"], K.es[F]["hw"]
    if any(refers(sw, hwE) and not mawla_ok(sk, sw, hwE, hwF) for sk, sw, _ in K.es[F]["sw"]) or \
            any(refers(iw, hwF) and not mawla_ok(ik, iw, hwE, hwF) for ik, iw, _ in K.es[E]["tw"]):
        return False
    def marked(s):
        if not strict:
            return True
        return bool(s) and has_sym(s, b)

    if any(marked(s) and (only(K, iw, F, E) or (NISBA_ONE and nisba_item(K, iw, F))) for iw, s in t):
        return True
    if any(marked(ss) and (only(K, sw, E, F) or (NISBA_ONE and nisba_item(K, sw, E))) for sw, ss in u):
        return True
    return False


def mawla_ok(kin, item, mawla_hw, master_hw):
    """"ونافع مولاه" in Ibn 'Umar's list of students (or "مولاه X" in a list of teachers) is his own freedman: a name
    alone written so is the narrator of that name whose own heading calls him the freedman of the list's owner ("نافع
    مولى عبد الله بن عمر"), not another of that name (Abu Suhayl Nafi' ibn Malik, who also narrates from Ibn 'Umar)."""
    if kin != "مولاه" or len(item) > 1:
        return True
    for p, w in enumerate(mawla_hw):
        if w != "مولي":
            continue
        after = mawla_hw[p + 1:p + 4]
        if not after:
            continue
        if after[0] == master_hw[0] and (len(after) < 3 or len(master_hw) < 3 or after[1:3] == master_hw[1:3]
                                         or after[1] != "بن"):
            return True
        if after[0] == "بن" and len(after) > 1 and len(master_hw) > 2 and master_hw[1] == "بن" and after[1] == master_hw[2]:
            return True
    return False


def nisba_item(K, item, F):
    """"الزهري" alone in a list: one of those so called. Which one, the other links of the chain must settle."""
    return len(item) == 1 and len(item[0]) > 3 and item[0] in K.es[F]["hw"][1:]


def from_compiler(K, F, b):
    comp = COMPILER.get(b)
    if not comp:
        return False
    return any(sw[:1] == ["جماعه"] or any(sw[:len(c)] == c for c in comp) for _, sw, _ in K.es[F]["sw"])


def solve(K, chain, b, strict=True, fixed=None, hints=None):
    """chain: [(segment, [raw names])]. The candidates left for each name after every link has been checked.
    fixed: names already settled, {node: entry}. hints: {node: [words]}, who a commentator says the name is."""
    FIX = dict(fixed or {})
    if b == 7 and chain and chain[0][1] == ["مالك"] and K.malik is not None and 0 not in FIX:
        FIX[0] = K.malik
    nodes = []  # [pos, segment, raw, kin]
    for p, (seg, names) in enumerate(chain):
        for raw in names:
            nw = normalize(raw).split()
            nodes.append([p, seg, raw, CHAIN_KIN.get(nw[0]) if len(nw) == 1 else None])
    n = len(nodes)
    at = {}
    for j, nd in enumerate(nodes):
        at.setdefault(nd[0], []).append(j)

    def left(j):
        p, seg = nodes[j][0], nodes[j][1]
        if p == 0 or chain[p - 1][0] != seg:
            return None  # first of its segment: narrated from the compiler
        return at[p - 1]

    def right(j):
        p, seg = nodes[j][0], nodes[j][1]
        if p + 1 >= len(chain) or chain[p + 1][0] != seg:
            return []
        return at[p + 1]

    C = [None] * n
    LOOSE = [set() for _ in range(n)]
    for j, (p, seg, raw, k) in enumerate(nodes):
        if j in FIX:
            C[j] = {FIX[j]}
            continue
        if k:
            continue
        cw = words(raw)
        nr = normalize(raw)
        nis = len(nr.split()) == 1 and nr.startswith("ال")
        st = set(candidates(K, cw, b, False))
        C[j] = st | set(candidates(K, cw, b, True, nis))
        LOOSE[j] = C[j] - st
    for j, hint in (hints or {}).items():  # "قوله: حدثنا سفيان هو ابن عيينة"
        if j < n and C[j]:
            got = said_match(K, C[j], hint)
            if got:
                C[j] = got
                LOOSE[j] &= got
    for j, (p, seg, raw, k) in enumerate(nodes):
        if C[j] is None:  # "عن أبيه": among the teachers of the name before, those he calls his father
            s = set()
            for i in (left(j) or []):
                for E in (C[i] or ()):
                    for ik, iw, ss in K.es[E]["tw"]:
                        if ik == k:
                            s.update(K.canon.get(x, x) for x in K.by_item(iw))
            C[j] = s
    memo = {}

    def T(E, F, kin):
        key = (E, F, kin)
        if key not in memo:
            memo[key] = teaches(K, E, F, b, strict, kin)
        return memo[key]

    C0 = [set(c) for c in C]
    off = set()
    DEAD = set()
    for _ in range(8):
        C = [set() if j in DEAD else set(c) for j, c in enumerate(C0)]

        def live(i, j):
            return (i, j) not in off and any(T(D, E, nodes[j][3]) for D in C[i] for E in C[j])

        for _ in range(12):
            changed = False
            for j in range(n):
                if not C[j] or j in FIX:
                    continue
                L, R = left(j), right(j)
                sides = []
                if L is None:
                    if b in COMPILER and ("c", j) not in off and any(from_compiler(K, E, b) for E in C[j]):
                        sides.append(lambda E: from_compiler(K, E, b))
                else:
                    Ll = [i for i in L if live(i, j)]
                    if Ll:
                        sides.append(lambda E, Ll=Ll, j=j: any(T(D, E, nodes[j][3]) for i in Ll for D in C[i]))
                Rl = [i for i in R if live(j, i)]
                if Rl:
                    sides.append(lambda E, Rl=Rl: any(T(E, F, nodes[i][3]) for i in Rl for F in C[i]))
                keep = {E for E in C[j] if sides and all(f(E) for f in sides)}
                if keep != C[j]:
                    C[j] = keep
                    changed = True
            if not changed:
                break
        # a name that is first in its segment and lost every candidate between "the compiler heard him" and the name
        # after him: the two witnesses disagree (the reader may have missed a name before him, as "أحمد بن عمرو بن
        # السرح أبو طاهر، حدثنا ابن وهب", or the compiler's list may be wrong), so neither decides: he stays plain
        dead = {j for j in range(n) if left(j) is None and b in COMPILER and j not in DEAD and not C[j] and C0[j]
                and any(from_compiler(K, E, b) for E in C0[j])}
        if dead:
            DEAD.update(dead)
            continue
        # a link that held at the start but not at the end was dropped along the way: count it no more, start again
        new_off = set(off)
        for j in range(n):
            for i in right(j):
                if (j, i) in off:
                    continue
                was = any(T(E, F, nodes[i][3]) for E in C0[j] for F in C0[i])
                now = any(T(E, F, nodes[i][3]) for E in C[j] for F in C[i])
                if was and not now:
                    new_off.add((j, i))
        if new_off == off:
            break
        off = new_off
    if ISLAND:
        # a link dropped while both its names kept candidates: the two sides don't fit together. The names after the
        # break were settled only among themselves, which a short run of common names can do by chance.
        for j in range(n):
            for i in right(j):
                if (j, i) in off and C[j] and C[i]:
                    run, p = [], nodes[i][0]
                    while p < len(chain) and chain[p][0] == nodes[i][1]:
                        run += at[p]
                        if any((x, y) in off for x in at[p] for y in (at[p + 1] if p + 1 < len(chain) else [])):
                            break
                        p += 1
                    if len({nodes[x][0] for x in run}) < ISLAND:
                        for x in run:
                            C[x] = set()
    for j in range(n):  # where a name fits closely, the looser readings give way
        if C[j] and C[j] - LOOSE[j]:
            C[j] = C[j] - LOOSE[j]
        elif C[j] and C0[j] - LOOSE[j] and full_name(nodes[j][2]):
            # every narrator whose name is written as in the chain dropped out and only a looser reading is left:
            # that is no proof, so the name stays unsettled
            C[j] = set()
    return nodes, C


def full_name(raw):
    """"عبد الله بن وهب": a name and a father's name, as the narrator is written in his own heading."""
    w = words(raw)
    return len(w) >= 3 and w[0] not in ("بن", "ابو", "ام") and w[1] == "بن"


def said_match(K, cands, hints):
    """The candidates that every one of a commentator's statements about this name fits; empty when they don't
    agree or fit none. Each statement is cut to the longest start of it that is a name ("ابن عيينة الهلالي وهو")."""
    out = None
    for hint in hints:
        w = words(" ".join(hint))
        best = set()
        for k in range(min(len(w), 6), 0, -1):
            if k == 1 and not (hint[0].startswith("ال") and len(w[0]) > 3):
                break
            got = {F for F in cands if names_match(w[:k], K.es[F]["hw"], True)}
            if got:
                best = got
                break
        out = best if out is None else out & best
        if not out:
            return set()
    return out or set()


def hints_for(chain, said):
    """{node: [words after "هو"]}: the commentator's "X هو Y" where X is how the chain writes the name."""
    out = {}
    if not said:
        return out
    j = 0
    for seg, names in chain:
        for raw in names:
            rw = normalize(raw).split()
            for x, y, _ in said:
                if len(rw) <= len(x) and x[-len(rw):] == rw and y and (
                        y[0] in ("ابن", "ابو", "ابي", "ام") or (len(y) > 1 and y[1] in ("بن", "ابن"))
                        or y[0].startswith("ال")):
                    out.setdefault(j, []).append(y)
            j += 1
    return out


def confirm(K, chain, b, said=None):
    """For each name: the entry it is (index into K.es), or None when the book doesn't settle it.
    First by the links al-Mizzi gives both ways; then, for the names still unsettled, also by the links
    he gives one way only, with the names settled in the first round held as they are."""
    global ONE_SIDED
    hints = hints_for(chain, said)
    ONE_SIDED = False
    try:
        out = settle(K, chain, b, None, hints)
    finally:
        ONE_SIDED = True
    if any(x is None for x in out):
        fixed = {j: x for j, x in enumerate(out) if x is not None}
        more = settle(K, chain, b, fixed, hints)
        out = [x if x is not None else y for x, y in zip(out, more)]
    return out


def settle(K, chain, b, fixed=None, hints=None):
    nodes, C = solve(K, chain, b, True, fixed, hints)
    R = solve(K, chain, b, False, fixed, hints)[1] if b in SYM else C
    return [next(iter(C[j])) if len(C[j]) == 1 and len(R[j]) <= 1 else None for j in range(len(nodes))]


# ---------------------------------------------------------------------------------------------------------------------
# Chains

LINKS = set(("حدثنا حدثني حدثناه حدثنيه اخبرنا اخبرني اخبرناه انبانا انباني نبانا ثنا نا انا عن سمعت سمع سمعا "
             "قال قالت قالا قالوا يقول تقول يحدث انه انها ان حدثه اخبره اخبرهم حدثهم يذكر يخبر يرفعه رفعه").split())
CUT = {"رضي", "زوج", "هو", "جميعا", "يعني", "المعني", "بهذا", "مثله", "نحوه", "كلاهما", "كلهم", "واللفظ", "وهذا", "وهو"}
READ = {"قرات", "قري", "قرانا", "قرا", "قريت"}
# Words that end the chain: the story or the matn has begun ("كنا مع", "رأيت", "بلغه أن"). A chunk that opens with one
# is not a name, and nothing after it is read.
END = set(("كان كانت كنا كنت بلغه بلغني بلغنا بلغها نهي امر امرنا رايت راي رات سالت سال سيل سيلت قلت يا اتي اتيت "
           "اتانا اتينا خرج خرجنا خرجت جاء جاءت جاءنا صلي صليت صلينا لعن بينا بينما بينما دخلت دخل دخلنا بعث بعثني "
           "بعثنا غزوت غزونا ما لي الي في من شهدت لقيت مر مررت نزل ذكر قام اذا لما لقد قد لا ان انا انما هذا "
           "هذه ذلك كيف اي اين متي هل اول اخر يوم ليله حين عند مع").split())
OTHERS = {"الاخرون", "الاخران", "الاخر", "الباقون", "الاخرين", "الاخرين"}
# An unnamed narrator ("عن رجل"): not a name to settle, the chain goes on after it
NAMELESS = {"رجل", "رجلا", "امراه", "شيخ", "بعض", "بعضهم", "اصحابه", "اصحابنا", "اشياخ", "اهل", "قوم", "غير",
            "رجال", "ناس", "ناسا", "فلان", "ثقه"}


def lineage_head(ws, nm):
    """A name longer than seven words that is a plain lineage ("X بن Y بن Z بن W", up to seven forefathers) is kept to
    its first seven words, where it still names one man; anything else that long is not a name."""
    if len(nm) > 15:
        return []
    raw = [ws[x] for x in nm]
    w = words(" ".join(raw))
    if len(w) < 5 or len(w) % 2 == 0 or any(w[k] not in ("بن", "بنت") for k in range(1, len(w), 2)) \
            or any(w[k] in ("بن", "بنت", "ابو", "ام") for k in range(0, len(w), 2)):
        return []
    out = []
    for x in nm:
        if len(words(" ".join(ws[y] for y in out + [x]))) > 7:
            break
        out.append(x)
    return out


def isnad(text, firsts):
    """[(segment, [(raw name, first word index, word count)])]: the names in the chain, in order, with where they
    stand among the words of normalize(text). A segment is one of the chains joined by "ح"; one position may hold two
    names or more side by side ("فلان وفلان")."""
    ws = normalize(text).split()
    end = min(len(ws), CHAIN_WORDS)
    if any(w in ("ح", "وح") for w in ws[:end]):
        end = min(len(ws), 2 * CHAIN_WORDS)  # chains joined by "ح" run long before the matn
    first = text.split("\n", 1)[0]  # a note on a line of its own after the hadith ("- قال الأوزاعي: بلغني")
    if first != text and len(normalize(first).split()) >= 8:
        end = min(end, len(normalize(first).split()))
    for i, w in enumerate(ws):
        if "النبي" in w or ((w.endswith("رسول") or w.endswith("نبي")) and i + 1 < len(ws) and ws[i + 1].startswith("الله")):
            end = min(end, i)
            break
    chunks, cur, seg = [], [], 0
    said_at = set()  # chunks that open right after "قال", "وقال"
    i = 0
    while i < end:
        w = ws[i]
        if w in ("يقول", "يقولان", "يقولون", "تقول") and i + 1 < end and ws[i + 1] not in LINKS \
                and not (ws[i + 1].startswith("و") and ws[i + 1][1:] in LINKS) and ws[i + 1] not in ("ح", "وح"):
            end = i  # "سمعت فلانا يقول: ..." and no "حدثنا" after it: what he says has begun
            break
        if w in READ and i + 1 < end and ws[i + 1] in ("علي", "عليه"):  # "قرأت على مالك": as "عن"
            if cur:
                chunks.append((seg, cur))
            cur = []
            i += 2
            continue
        if w in ("ح", "وح"):
            if cur:
                chunks.append((seg, cur))
            cur = []
            seg += 1
        elif w in LINKS or (w.startswith("و") and w[1:] in LINKS):
            if cur:
                chunks.append((seg, cur))
            cur = []
            if w in ("قال", "وقال") and i + 1 < end and ws[i + 1] not in LINKS and ws[i + 1] not in ("ح", "وح") \
                    and not (ws[i + 1].startswith("و") and ws[i + 1][1:] in LINKS):
                said_at.add(len(chunks))  # "قال محمد" with no "حدثنا" after "قال"
        else:
            cur.append(i)
        i += 1
    if cur:
        chunks.append((seg, cur))
    out = []
    seen = set()
    for ci, (seg, c) in enumerate(chunks):
        if ci in said_at and ((seg, ws[c[0]]) in seen or ws[c[0]] in OTHERS):
            continue  # "قال يحيى: أخبرنا، وقال الآخرون: حدثنا": whose wording it is, not a narrator further on
        seen.update((seg, ws[x]) for x in c if not ws[x].startswith("و"))
        seen.update((seg, ws[x][1:]) for x in c if ws[x].startswith("و"))
        w0 = ws[c[0]][1:] if ws[c[0]].startswith("و") and ws[c[0]][1:] in END else ws[c[0]]
        if w0 in END:
            break
        if w0 in NAMELESS:
            continue
        cut = next((k for k, x in enumerate(c) if ws[x] in CUT or ws[x] in END), -1)
        said, more = [], []
        if cut > 0 and ws[c[cut]] in ("يعني", "هو", "وهو"):
            # "حدثنا عثمان يعني ابن غياث", "سفيان هو ابن عيينة": the compiler or a narrator says who he is
            for k in range(cut + 1, min(len(c), cut + 5)):
                x = c[k]
                if ws[x] in CUT or ws[x] in END or ws[x] in LINKS:
                    break
                if said and ws[x].startswith("و") and len(ws[x]) > 2 and (
                        ws[x][1:] in ("عبد", "ابو", "ابي", "ابن") or (ws[x][1:] in firsts and ws[x] not in firsts)):
                    more = c[k:]  # "محمد يعني ابن جعفر، وهاشم": the next name side by side
                    more = more[:next((m for m, y in enumerate(more) if ws[y] in CUT or ws[y] in END), len(more))]
                    break
                said.append(ws[x])
        c = (c[:cut] + more) if cut >= 0 else c
        if not c or len(c) > 24:
            continue
        names, cur = [], []
        for x in c:
            w = ws[x]
            if cur and w.startswith("و") and len(w) > 2 and (
                    w[1:] in ("عبد", "ابو", "ابي", "ابن") or (w[1:] in firsts and w not in firsts)):
                names.append(cur)
                cur = [x]
            else:
                cur.append(x)
        names.append(cur)
        got = []
        for nm in names:
            if nm and len(nm) > 7:
                nm = lineage_head(ws, nm)  # "عبيد الله بن عبد الله بن عتبة بن مسعود": a long lineage, kept to its start
            if not nm:
                continue
            raw = [ws[x] for x in nm]
            if raw[0].startswith("و") and nm is not names[0]:
                raw[0] = raw[0][1:]
            if len(raw) == 1 and raw[0].endswith("ا") and raw[0] not in firsts and raw[0][:-1] in firsts:
                raw[0] = raw[0][:-1]  # "سمعت أنسا", "عن جابرا"
            if said and nm is names[0] and len(names) == 1 + (1 if more else 0):
                raw = raw + (["بن"] + said[1:] if said[0] in ("ابن", "بن") and len(said) > 1 else said)
            got.append((" ".join(raw), nm[0], len(nm), 1 if raw[0] != ws[nm[0]] else 0))
        if got:
            out.append((seg, got))
    return out


# ---------------------------------------------------------------------------------------------------------------------
# A second look at names the chain left plain (isnad-v3): only in a straight chain of one segment, and each time only
# when al-Mizzi's book settles it, as in the first pass: the named narrator is the only entry of that name and he and
# the narrator next to him list each other as teacher and student (or al-Mizzi gives him the book's symbol).

def nisba_map(K, kamal_md):
    """al-Mizzi's own referrals in the closing chapters ("الشعبي: عامر بن شراحيل"): a one-word nisba or title whose
    referral names exactly one entry of the book."""
    out = {}
    raw = open(kamal_md, encoding="utf-8").read().split("\n")
    start = next((i for i, ln in enumerate(raw) if ln.startswith("### || فصل فيمن اشتهر بالنسبة إلى أبيه")), len(raw))
    for ln in raw[start:]:
        if not ln.startswith("### $$$ "):
            continue
        t = re.sub(r"ms\d+|\(\d+\)|PageV\d+P\d+", "", ln[8:]).strip().lstrip("•-").strip()
        m = re.match(r"^([^\s،:,]+)\s*[،,:]\s*(?:هو\s*:?\s*)?(.*)$", t)
        if not m:
            continue
        head, rest = m.group(1), m.group(2)
        if not rest or re.match(r"^(جماعة|اثنان|ثلاثة|رجل|تقدم|لقب)", rest) or "تقدم" in rest[:30]:
            continue
        name = re.split(r"[.،,؛]", rest)[0]
        w = words(name)
        if len(w) < 3:
            continue
        got = {K.canon.get(F, F) for F in K.by_item(w[:7]) if names_match(w[:7], K.es[F]["hw"], False)}
        if len(got) == 1:
            out.setdefault(normalize(head), set()).update(got)
    return {k: next(iter(v)) for k, v in out.items() if len(v) == 1}


def ibn_map(K, kamal_md):
    """al-Mizzi's own list of those known as "ابن فلان" ("ابن شهاب، هو: محمد بن مسلم بن شهاب الزهري"): for each such
    name, the entries he says it is."""
    raw = open(kamal_md, encoding="utf-8").read().split("\n")
    start = next((i for i, ln in enumerate(raw) if ln.startswith("### || فصل فيمن اشتهر بالنسبة إلى أبيه")), len(raw))
    end = next((i for i in range(start, len(raw)) if raw[i].startswith("### | كتاب النساء")), len(raw))
    out = {}
    i = start
    while i < end:
        if not raw[i].startswith("### $$$ "):
            i += 1
            continue
        para, i = [raw[i][8:]], i + 1
        while i < end and not raw[i].startswith("###"):
            para.append(raw[i].lstrip("#~ "))
            i += 1
        t = re.sub(r"ms\d+|\(\d+\)|PageV\d+P\d+", "", " ".join(para)).strip().lstrip("•-").strip()
        t = re.sub(r"^[^:]{0,12}:\s*(?=ابن)", "", t)  # "م د س ق: ابن البراء بن عازب"
        m = re.match(r"^(ابن [^،,:.]+?)\s*(?:[،,:.]|هو|$)(.*)$", t)
        if not m:
            continue
        head = [w for w in words(m.group(1)) if w != "،"]
        body = re.sub(r"^\s*(?:هو|هم|ثلاثة|اثنان)?\s*:?\s*", "", m.group(2))[:600]
        items = []
        for part in re.split(r"[،,.؛]|\sو(?=\S)", body):
            w = [x for x in words(part) if x not in ("،", "ويقال", "وقيل", "ابنه", "ابناه", "وابناه", "اخوه", "واخوه", "اخيه")]
            if len(w) >= 2:
                items.append(w[:8])
        got, found = set(), set()
        for F in K.by_item(head):
            hw = K.es[F]["hw"]
            if names_match(head, hw, True):
                hit = [n for n, it in enumerate(items) if ibn_item_is(it, hw)]
                if hit:
                    got.add(K.canon.get(F, F))
                    found.update(hit)
        key = " ".join(head)
        out.setdefault(key, set()).update(got)
        if not got or len(found) < len(items):  # "جماعة، منهم ..." or a name not found: his list is not the whole
            UNSURE.add(key)
    return out


def ibn_item_is(it, hw):
    for w in (it, it[2:] if it[0] == "ابو" and len(it) > 4 else None):  # "أبو الطاهر أحمد بن عمرو بن السرح"
        if w and (names_match(w, hw, True) or (len(w) >= 3 and w[:3] == hw[:3])):
            return True
    return False


def ibn_ok(K, ibn, raw, F):
    """A name "ابن فلان" stays linked to F only when فلان is F's father, or al-Mizzi's own list of those known as
    "ابن فلان" names F ("ابن شهاب" is al-Zuhri; "ابن عباس" after "محمد بن علي بن عبد الله بن عباس" is not his father).
    Where al-Mizzi names everyone it means and all are found, his list decides alone ("ابن جريج" is never his father
    Abd al-Aziz, "ابن مهدي" never Ibrahim bin Mahdi)."""
    cw = [w for w in words(raw) if w != "،"]
    if not cw or cw[0] != "بن":
        return True
    for k in range(len(cw), 1, -1):  # al-Mizzi names those known by it: only they ("ابن جريج" is never his brother)
        got = ibn.get(" ".join(cw[:k]))
        if got is not None:
            if k < len(cw) and cw[k] == "بن":  # "ابن جابر بن عتيك" is not al-Mizzi's "ابن جابر"
                break
            if K.canon.get(F, F) in got or F in got:
                return True
            if got and " ".join(cw[:k]) not in UNSURE:
                return False
            break
    return names_match(cw, K.es[F]["hw"], False)  # not in his list, or his list not the whole: the son of فلان


KIN_UP = {"ابيه": 1, "ابي": 1, "ابيها": 1, "جده": 2, "جدي": 2, "جدها": 2}


def lineage_of(hw, up):
    """The forefather [up] generations up, as the narrator's own heading names him (hw = X بن Y بن Z ...)."""
    k = 2 * up
    if len(hw) < k + 1 or any(hw[i] not in ("بن", "بنت") for i in range(1, k, 2)):
        return None
    w = hw[k:k + 5]
    out = [w[0]]
    for i in range(1, len(w) - 1, 2):
        if w[i] != "بن":
            break
        out += [w[i], w[i + 1]]
    return out if len(out) >= 3 else None


def unique_entry(K, item):
    """The one entry a name of three words or more refers to, or None when it fits more than one."""
    if not item or len(item) < 3:
        return None
    got = {K.canon.get(x, x) for x in K.by_item(item) if names_match(item, K.es[x]["hw"], False)}
    if len(got) != 1:
        return None
    F = next(iter(got))
    key = item[0] if item[0] not in ("ابو", "بن", "ام") else item[0] + " " + item[1]
    if any(item_refers(item, hw) for hw in K.bare.get(key, ())):
        return None
    return F


def linked(K, E, F, b):
    return teaches(K, E, F, b, False) or teaches(K, F, E, b, False)


def post_pass(K, nis, flat, res, b):
    """[flat]: the chain's names in order; [res]: the first pass's entries (None where plain). Returns the entries with
    the names this pass settles: "عن أبيه" and "عن جده" as the forefather the narrator's own heading names; a father
    named by his first name only ("عامر بن سعد عن سعد"); and a one-word nisba al-Mizzi refers to one entry."""
    res = list(res)
    for j, raw in enumerate(flat):
        if res[j] is not None:
            continue
        nr = normalize(raw).split()
        L = res[j - 1] if j > 0 else None
        if len(nr) == 1 and nr[0] in KIN_UP and L is not None:
            F = unique_entry(K, lineage_of(K.es[L]["hw"], KIN_UP[nr[0]]))
            if F is not None and F != L and linked(K, L, F, b):
                res[j] = F
                continue
        if L is not None and len(words(raw)) <= 2:
            item = lineage_of(K.es[L]["hw"], 1)
            cw = words(raw)
            if item and cw and cw[0] == item[0] and names_match(cw, item, False):
                F = unique_entry(K, item)
                if F is not None and F != L and linked(K, L, F, b):
                    res[j] = F
                    continue
        if len(nr) == 1 and nr[0] in nis:
            F = nis[nr[0]]
            nb = [x for x in (L, res[j + 1] if j + 1 < len(res) else None) if x is not None]
            if (b in SYM and has_sym(K.es[F]["syms"], b)) or any(linked(K, F, x, b) or linked(K, x, F, b) for x in nb):
                res[j] = F
    return res


# ---------------------------------------------------------------------------------------------------------------------
# Running over the books

K = None
FIRSTS = None
SAID = {}
NIS = {}
IBN = {}
UNSURE = set()  # names in al-Mizzi's list whose paragraphs are not wholly found


def work(rows):
    out = []
    for hid, b, text in rows:
        ch = isnad(text, FIRSTS)
        if b == 7 and ch and [n[0] for n in ch[0][1]] == ["يحيي"]:
            ch = ch[1:]  # the Muwatta's copy opens with its transmitter: "حدثني يحيى عن مالك"
        if not ch:
            continue
        res = confirm(K, [(seg, [n[0] for n in names]) for seg, names in ch], b, SAID.get(hid))
        flat = [raw for _, names in ch for raw, _, _, _ in names]
        res = list(res)
        for j in range(len(res)):
            if res[j] is not None and not ibn_ok(K, IBN, flat[j], res[j]):
                res[j] = None  # and "عن أبيه" after him, which was read as his father
                k = j + 1
                while k < len(res) and len(normalize(flat[k]).split()) == 1 and normalize(flat[k]) in KIN_UP:
                    res[k] = None
                    k += 1
        if len(set(s for s, _ in ch)) == 1 and all(len(names) == 1 for _, names in ch):
            res = post_pass(K, NIS, flat, res, b)
        pos = 0
        for seg, names in ch:
            for raw, at, ln, lead in names:
                x = res[pos]
                if x is not None:
                    out.append((hid, pos, at, ln, lead, K.es[x]["oi"]))
                pos += 1
        out.append((hid, -1, pos, 0, 0, -1))  # how many names were read
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Matching al-Mizzi's entries to the Taqrib

SIX = set("خ م د ت س ق".split())


def expand(s):
    """The six books a list of symbols names ("ع" all six, "4" the four Sunan); when it names none of them, the symbols
    of the other books as they are ("بخ", "تمييز"), so that two lists agree only when they name the same books."""
    s = set(s)
    out = s & SIX
    if "ع" in s:
        out |= SIX
    if "4" in s:
        out |= set("د ت س ق".split())
    return frozenset(out or s)


def short_name(name):
    w = [x for x in words(proper_name(name)) if x not in ("وقيل", "ويقال", "قيل", "يقال")]
    return w[:10]


def lineage(w):
    k = 0
    while k + 1 < len(w) and w[k + 1] in ("بن", "بنت"):
        k += 2
    return w[:k + 1]


def agree(a, b):
    """How far two names agree, 0..1."""
    if not a or not b or a[0] != b[0]:
        return 0.0
    ga, gb = lineage(a), lineage(b)
    n = min(len(ga), len(gb))
    if n >= 3 and ga[:n] == gb[:n]:
        return 1.0
    sa, sb = set(a[:8]), set(b[:8])
    return len(sa & sb) / max(1, min(len(sa), len(sb)))


def ordered_match(A, B):
    """Two lists of narrators in the same order, each item (name words, set of six-book symbols): {a index: b index}.
    Names that are unique keys in both lists, with the same symbols, fix the walk (the longest run that keeps the order of
    both); the items between are paired in order by their names. A pair is kept only when its names agree and both
    lists give the same symbols, or when it fills the one place left between two kept pairs."""
    def key(w):
        g = lineage(w)
        if len(g) >= 3:
            return tuple(g[:5])
        return tuple(w[:3]) if len(w) >= 3 else None

    ka, kb = collections.defaultdict(list), collections.defaultdict(list)
    for a, (w, _) in enumerate(A):
        if key(w):
            ka[key(w)].append(a)
    for b, (w, _) in enumerate(B):
        if key(w):
            kb[key(w)].append(b)
    anchors = sorted((la[0], kb[k][0]) for k, la in ka.items()
                     if len(la) == 1 and len(kb.get(k, [])) == 1 and A[la[0]][1] == B[kb[k][0]][1])
    tails, idx, prev = [], [], [None] * len(anchors)
    for n, (a, b) in enumerate(anchors):
        p = bisect.bisect_left(tails, b)
        if p == len(tails):
            tails.append(b)
            idx.append(n)
        else:
            tails[p] = b
            idx[p] = n
        prev[n] = idx[p - 1] if p > 0 else None
    seq, n = [], idx[-1] if idx else None
    while n is not None:
        seq.append(anchors[n])
        n = prev[n]
    seq.reverse()
    pairs = dict(seq)
    bounds = [(-1, -1)] + seq + [(len(A), len(B))]
    for (a0, b0), (a1, b1) in zip(bounds, bounds[1:]):
        xs, ys = list(range(a0 + 1, a1)), list(range(b0 + 1, b1))
        if not xs or not ys or len(xs) * len(ys) > 400000:
            continue
        D = [[0.0] * (len(ys) + 1) for _ in range(len(xs) + 1)]
        for x in range(1, len(xs) + 1):
            for y in range(1, len(ys) + 1):
                a, b = A[xs[x - 1]], B[ys[y - 1]]
                s = agree(a[0], b[0])
                m = D[x - 1][y - 1] + ((s + (0.5 if a[1] == b[1] else 0)) if s >= 0.34 else -1)
                D[x][y] = max(D[x - 1][y], D[x][y - 1], m)
        x, y = len(xs), len(ys)
        while x > 0 and y > 0:
            if D[x][y] == D[x - 1][y]:
                x -= 1
            elif D[x][y] == D[x][y - 1]:
                y -= 1
            else:
                pairs[xs[x - 1]] = ys[y - 1]
                x -= 1
                y -= 1
    kept = {a: b for a, b in pairs.items() if A[a][1] == B[b][1] and agree(A[a][0], B[b][0]) >= 0.6}
    # An entry that stands between two kept pairs, in the one place left between them in both books, with names that
    # agree, is the same narrator even where the two books differ on a symbol.
    for a, b in pairs.items():
        if a not in kept and kept.get(a - 1) == b - 1 and kept.get(a + 1) == b + 1 and agree(A[a][0], B[b][0]) >= 0.6:
            kept[a] = b
    return kept, len(seq)


def taqrib_map(allx, rows):
    """{entry index: Taqrib id}: al-Mizzi's entries and the Taqrib's, matched in order (see ordered_match)."""
    Ks = [i for i, e in enumerate(allx) if e["syms"]]
    A = [(short_name(allx[i]["name"]), expand(allx[i]["syms"])) for i in Ks]
    B = [(short_name(r[1]), expand(r[2].split())) for r in rows]
    m, anchors = ordered_match(A, B)
    # Between two matched entries, where both books hold the same number of entries in between and each pair, in
    # order, has the same book symbols and the same first name, the two books list the same narrators there
    # ("أسلم القرشي العدوي، مولى عمر" and "أسلم العدوي مولى عمر"), though their names differ too much to match alone.
    pairs = sorted(m.items())
    for (a0, b0), (a1, b1) in zip(pairs, pairs[1:]):
        if a1 - a0 == b1 - b0 > 1 and all(A[a0 + k][1] == B[b0 + k][1] and A[a0 + k][0][:1] == B[b0 + k][0][:1]
                                          and A[a0 + k][0] for k in range(1, a1 - a0)):
            for k in range(1, a1 - a0):
                m[a0 + k] = b0 + k
    return {Ks[a]: rows[b][0] for a, b in m.items()}, anchors


def main(kamal_md, hadith_db, more_db, rijal_db, out_db, report_path, workers="4"):
    global K, FIRSTS, NIS, IBN
    report = []
    allx = entries(kamal_md)
    report.append("lists of students opened as lists of teachers, read as students: %d" % len(STUDENTS_FIXED))
    report.append("tahdhib al-kamal entries: %d (%d with lists of teachers or students)"
                  % (len(allx), sum(1 for e in allx if e["teachers"] or e["students"])))
    K = Kamal(allx)
    FIRSTS = set(k for k in K.idx if not k.startswith("*") and " " not in k)
    NIS.update(nisba_map(K, kamal_md))
    report.append("al-Mizzi's referrals by nisba used in the second look: %d" % len(NIS))
    IBN.update(ibn_map(K, kamal_md))
    report.append("al-Mizzi's list of those known as ibn so-and-so: %d names, %d with their entries"
                  % (len(IBN), sum(1 for v in IBN.values() if v)))
    report.append("  of them wholly found, so his list decides alone: %d" % sum(1 for k, v in IBN.items() if v and k not in UNSURE))
    rows = []
    for path, cond in ((hadith_db, "book <= 7"), (more_db, "book IN (11, 12)")):
        rows += sqlite3.connect(path).execute("SELECT id, book, text FROM hadith WHERE %s ORDER BY id" % cond).fetchall()
    chunks = [rows[i:i + 500] for i in range(0, len(rows), 500)]
    links, names, lengths = [], collections.Counter(), []
    done = collections.Counter()
    book_of = {r[0]: r[1] for r in rows}
    with multiprocessing.get_context("fork").Pool(int(workers)) as pool:
        for part in pool.imap(work, chunks):
            for t in part:
                if t[1] == -1:
                    names[book_of[t[0]]] += t[2]
                    lengths.append((t[0], t[2]))
                else:
                    links.append(t)
                    done[book_of[t[0]]] += 1
    for b in sorted(names):
        report.append("book %d: %d names read in the chains, %d confirmed (%.1f%%)"
                      % (b, names[b], done[b], 100.0 * done[b] / max(1, names[b])))
    trows = sqlite3.connect(rijal_db).execute("SELECT id, name, books FROM narrator WHERE xref = 0 ORDER BY id").fetchall()
    tmap, anchors = taqrib_map(allx, trows)
    report.append("matched to a Taqrib entry: %d of %d entries with symbols (%d fixed by unique names)"
                  % (len(tmap), sum(1 for e in allx if e["syms"]), anchors))
    used = sorted(set(t[5] for t in links))
    report.append("narrators confirmed in at least one chain: %d, of them matched to the Taqrib: %d"
                  % (len(used), sum(1 for i in used if i in tmap)))
    if os.path.exists(out_db):
        os.remove(out_db)
    db = sqlite3.connect(out_db)
    db.executescript("""
        CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT);
        CREATE TABLE kamal(id INTEGER PRIMARY KEY, num INTEGER NOT NULL, name TEXT NOT NULL, syms TEXT NOT NULL,
                           narrator INTEGER, text TEXT NOT NULL);
        CREATE TABLE link(hadith INTEGER NOT NULL, pos INTEGER NOT NULL, at INTEGER NOT NULL, len INTEGER NOT NULL,
                          lead INTEGER NOT NULL, kamal INTEGER NOT NULL, PRIMARY KEY(hadith, pos)) WITHOUT ROWID;
        CREATE INDEX link_kamal ON link(kamal);
        CREATE TABLE chain(hadith INTEGER PRIMARY KEY, names INTEGER NOT NULL);
    """)
    for i in used:
        e = allx[i]
        db.execute("INSERT INTO kamal VALUES (?, ?, ?, ?, ?, ?)",
                   (i, e["num"], heading(e), " ".join(e["syms"]), tmap.get(i), e["text"]))
    db.executemany("INSERT INTO link VALUES (?, ?, ?, ?, ?, ?)", links)
    db.executemany("INSERT INTO chain VALUES (?, ?)", lengths)
    for k in ("source", "commit"):
        db.execute("INSERT INTO meta VALUES (?, ?)", (k, os.environ.get("ISNAD_" + k.upper(), "")))
    db.execute("INSERT INTO meta VALUES ('schema', '1')")
    db.commit()
    db.execute("VACUUM")
    db.close()
    report.append("links stored: %d" % len(links))
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:8])
