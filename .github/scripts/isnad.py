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
  * the first name of the chain lists the compiler (al-Bukhari, Muslim, ...) among those who narrate from him;
  * among all the narrators of that name, exactly one fits, and it stays one when the book symbols are set aside.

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


def entries(path):
    out, cur = [], None
    for kind, t in lines(path):
        if kind == "h":
            m = HEAD.match(t)
            rest = m.group(2).lstrip("•·-– ").strip()
            syms, name = [], rest
            if ":" in rest:
                a, b = rest.split(":", 1)
                if all(w in SYMWORDS or w == "تمييز" for w in a.split()):
                    syms, name = a.split(), b
            cur = dict(num=int(m.group(1)) if m.group(1) else 0, syms=syms, name=name.strip(), body=[])
            out.append(cur)
        elif kind == "x":
            cur = None
        elif cur is not None:
            cur["body"].append(t)
    for e in out:
        e["name"] = re.sub(r"^[-–\s]+", "", e["name"])
        pre = []  # the name may run on into the paragraphs before "روى عن"
        for b in e["body"]:
            if re.match(r"^(روى|وروى|قال|وقال|ذكره|كان|مات)\b", b) or "روى عن" in b or "روت عن" in b:
                break
            pre.append(b)
        if pre and len(" ".join(pre)) < 300:
            e["name"] = e["name"] + " " + " ".join(pre)
        body = " ".join(e["body"])
        e["text"] = body
        t_m = re.search(r"(?:روى|روت) عن\s*:?\s*(.*?)(?=(?:روى|وروى) عنها?\s*:|$)", body)
        s_m = re.search(r"(?:وروى|روى) عنها?\s*:?\s*(.*?)(?=\s(?:قال|وقال|ذكره|وذكره|مات|توفي|وكان)\s|$)", body)
        e["teachers"] = split_list(t_m.group(1)) if t_m else []
        e["students"] = split_list(s_m.group(1)) if s_m else []
        del e["body"]
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Names

KIN = {"مولاه": "مولاه", "مولاته": "مولاه", "مولاتها": "مولاه", "اخيه": "اخيه", "اخته": "اخته", "اخيها": "اخيه",
       "ابيه": "ابيه", "ابيها": "ابيه", "امه": "امه", "امها": "امه", "جده": "جده", "جدها": "جده", "جدته": "جدته",
       "عمه": "عمه", "عمها": "عمه", "عمته": "عمته", "خاله": "خاله", "خالته": "خالته", "ابنه": "ابنه", "ابنها": "ابنه",
       "ابنته": "ابنته", "امراته": "امراته", "زوجته": "امراته", "زوجها": "زوجها", "زوجه": "زوجها", "سيده": "مولاه"}


def words(s):
    out = []
    for w in normalize(s).split():
        if w == "ابن":
            w = "بن"
        if w in ("ابي", "ابا"):
            w = "ابو"
        if w.startswith("ال") and len(w) > 3 and w != "الله":
            w = w[2:]
        out.append(w)
    j = []
    for w in out:  # two-word names: "عبد الله", "عبد الرحمن", "عبيد الله"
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
    return re.split(r"[،,]?\s*(?:أخو|أخي|اخو|والد|ابن أخي|ابن أخت|صاحب|زوج|ختن|جد|خال|عم|صهر|ربيب|كاتب|راوية)\s", t)[0]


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


def names_match(chain, head, loose=False):
    """The chain's name can be the narrator whose heading is head. Strict: as his name is written; loose: by a
    forefather, a grandfather or a nisba as well."""
    if not chain or not head:
        return False
    if chain[0] == "بن":  # "ابن عمر": his father; "ابن شهاب": a forefather (loose)
        pre, rest = name_parts(chain[1:])
        if not loose:
            return len(head) > 1 and head[1:2 + len(pre)] == ["بن"] + pre and in_order(rest, head, 2 + len(pre))
        for i in contiguous_at(["بن"] + pre, head):
            if i % 2 == 1 and i <= 7 and all(head[k] == "بن" for k in range(1, i, 2)) \
                    and in_order(rest, head, i + len(pre) + 1):
                return True
        return False
    if chain[0] == "ابو":  # kunya: "ابو هريره", "ابو بكر بن ابي شيبه"
        if len(chain) < 2:
            return False
        kun, rest = chain[:2], chain[2:]
        for i in contiguous_at(kun, head):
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
    if item[0] == "ابو":
        if len(item) < 2:
            return False
        return any(in_order([w for w in item[2:] if w != "بن"], head, 0) for _ in contiguous_at(item[:2], head))
    if item[0] == "بن":
        return bool(contiguous_at(item[:2], head))
    if head[0] != item[0]:
        return False
    if in_order([w for w in item[1:] if w != "بن"], head, 1):
        return True
    pre, _ = name_parts(item)  # "شعبة بن الحجاج وجالسه نحوا من عشرين سنة": the name, then a remark
    return 3 <= len(pre) < len(item) and head[:len(pre)] == pre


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
                if hw[k] in ("ابو", "بن"):
                    keys.add(hw[k] + " " + hw[k + 1])
            for k in keys:
                self.idx[k].append(i)
            for w in set(hw[1:]):
                self.idx["*" + w].append(i)
            if e["num"] == 5728 and hw[:3] == ["مالك", "بن", "انس"]:
                self.malik = i
        # entries without a number (mostly in the kunya section) that restate a numbered one:
        # "أبو اليمان الحكم بن نافع" is the entry "الحكم بن نافع"
        self.canon = {}
        for i, e in enumerate(self.es):
            hw = e["hw"]
            if e["num"] or not hw or hw[0] not in ("ابو", "ام", "بن", "بنت"):
                continue
            found = set()
            starts = {2} | {k + 1 for k, w in enumerate(hw[:8]) if w in ("اسمه", "اسمها", "هو", "هي")}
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
            if len(found) == 1:
                self.canon[i] = found.pop()

    def by_item(self, item):
        if not item:
            return []
        if len(item) == 1:
            return self.idx.get(item[0], []) + self.idx.get("*" + item[0], [])
        key = item[0] if item[0] not in ("ابو", "بن") else item[0] + " " + item[1]
        return [i for i in self.idx.get(key, []) if item_refers(item, self.es[i]["hw"])]


CHAIN_KIN = {"ابيه": "ابيه", "ابي": "ابيه", "عمه": "عمه", "جده": "جده", "امه": "امه", "خاله": "خاله", "اخيه": "اخيه",
             "مولاه": "مولاه", "مولاته": "مولاه", "مولاتها": "مولاه", "ابيها": "ابيه", "جدي": "جده", "عمي": "عمه",
             "امي": "امه", "خالي": "خاله", "اخي": "اخيه", "مولاي": "مولاه", "عمتي": "عمته", "خالتي": "خالته"}


def candidates(K, cw, b, loose, nisba=False):
    if not cw:
        return []
    if cw[0] in ("ابو", "بن") and len(cw) > 1:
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


def teaches(K, E, F, b, strict, kin=None):
    """F is among E's teachers and E among F's students; when strict, one of the two marks it with this book."""
    t = [s for ik, iw, s in K.es[E]["tw"] if (not kin or ik == kin) and refers(iw, K.es[F]["hw"])]
    if not t:
        return False
    u = [ss for sk, sw, ss in K.es[F]["sw"] if refers(sw, K.es[E]["hw"])]
    if not u:
        return False
    if not strict:
        return True
    return any(has_sym(s, b) for s in t) or any(has_sym(s, b) for s in u)


def from_compiler(K, F, b):
    comp = COMPILER.get(b)
    if not comp:
        return False
    return any(sw[:1] == ["جماعه"] or any(sw[:len(c)] == c for c in comp) for _, sw, _ in K.es[F]["sw"])


def solve(K, chain, b, strict=True):
    """chain: [(segment, [raw names])]. The candidates left for each name after every link has been checked."""
    FIX = {}
    if b == 7 and chain and chain[0][1] == ["مالك"] and K.malik is not None:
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
    for _ in range(8):
        C = [set(c) for c in C0]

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
    for j in range(n):  # where a name fits closely, the looser readings give way
        if C[j] and C[j] - LOOSE[j]:
            C[j] = C[j] - LOOSE[j]
    return nodes, C


def confirm(K, chain, b):
    """For each name: the entry it is (index into K.es), or None when the book doesn't settle it."""
    nodes, C = solve(K, chain, b, True)
    R = solve(K, chain, b, False)[1] if b in SYM else C
    out = []
    for j in range(len(nodes)):
        out.append(next(iter(C[j])) if len(C[j]) == 1 and len(R[j]) <= 1 else None)
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Chains

LINKS = set(("حدثنا حدثني حدثناه حدثنيه اخبرنا اخبرني اخبرناه انبانا انباني نبانا ثنا نا انا عن سمعت سمع سمعا "
             "قال قالت قالا قالوا يقول تقول يحدث انه انها ان حدثه اخبره اخبرهم حدثهم يذكر يخبر يرفعه رفعه").split())
CUT = {"رضي", "جميعا", "يعني", "المعني", "بهذا", "مثله", "نحوه", "كلاهما", "كلهم", "واللفظ", "وهذا", "وهو"}
READ = {"قرات", "قري", "قرانا", "قرا", "قريت"}


def isnad(text, firsts):
    """[(segment, [(raw name, first word index, word count)])]: the names in the chain, in order, with where they
    stand among the words of normalize(text). A segment is one of the chains joined by "ح"; one position may hold two
    names or more side by side ("فلان وفلان")."""
    ws = normalize(text).split()
    end = min(len(ws), 40)
    for i, w in enumerate(ws):
        if "النبي" in w or ((w.endswith("رسول") or w.endswith("نبي")) and i + 1 < len(ws) and ws[i + 1].startswith("الله")):
            end = i
            break
    chunks, cur, seg = [], [], 0
    i = 0
    while i < end:
        w = ws[i]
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
        else:
            cur.append(i)
        i += 1
    if cur:
        chunks.append((seg, cur))
    out = []
    for seg, c in chunks:
        cut = next((k for k, x in enumerate(c) if ws[x] in CUT), -1)
        c = c[:cut] if cut >= 0 else c
        if not c or len(c) > 9:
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
            if not nm or len(nm) > 7:
                continue
            raw = [ws[x] for x in nm]
            if raw[0].startswith("و") and nm is not names[0]:
                raw[0] = raw[0][1:]
            got.append((" ".join(raw), nm[0], len(nm), 1 if raw[0] != ws[nm[0]] else 0))
        if got:
            out.append((seg, got))
    return out


# ---------------------------------------------------------------------------------------------------------------------
# Running over the books

K = None
FIRSTS = None


def work(rows):
    out = []
    for hid, b, text in rows:
        ch = isnad(text, FIRSTS)
        if b == 7 and ch and [n[0] for n in ch[0][1]] == ["يحيي"]:
            ch = ch[1:]  # the Muwatta's copy opens with its transmitter: "حدثني يحيى عن مالك"
        if not ch:
            continue
        res = confirm(K, [(seg, [n[0] for n in names]) for seg, names in ch], b)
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
    return {Ks[a]: rows[b][0] for a, b in m.items()}, anchors


def main(kamal_md, hadith_db, more_db, rijal_db, out_db, report_path, workers="4"):
    global K, FIRSTS
    report = []
    allx = entries(kamal_md)
    report.append("tahdhib al-kamal entries: %d (%d with lists of teachers or students)"
                  % (len(allx), sum(1 for e in allx if e["teachers"] or e["students"])))
    K = Kamal(allx)
    FIRSTS = set(k for k in K.idx if not k.startswith("*") and " " not in k)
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
                   (i, e["num"], proper_name(e["name"]).strip(" ،,."), " ".join(e["syms"]), tmap.get(i), e["text"]))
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
