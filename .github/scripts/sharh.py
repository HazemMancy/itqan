#!/usr/bin/env python3
"""Builds one sharh (commentary) pack for the Hadith tab from an OpenITI text, linked hadith by hadith to hadith-v1.db.

Usage: sharh.py KEY SOURCE.md hadith-v1.db OUT.db REPORT.txt

The commentary is cut into entries: at its own hadith numbers where the edition prints them ("[N]" or "N - "), or, for
al-Baji's al-Muntaqa, which prints none, at each quoted text of the Muwatta "(ص)". Each entry is then linked to one
hadith of our pack by a single pass that keeps the order of both books (a weighted longest rising chain): an entry may
only go to a hadith whose text shares enough rare words with it, and a matching number counts extra. The link records
how it was made, and only confirmed links are stored:
  n  the entry's number is the hadith's number and the texts agree
  q  (al-Baji, whose edition prints no numbers) his "(ص)" paragraph quotes the hadith's text: it repeats nearly all of
     the hadith's words, and no other hadith comes close
  i  between two confirmed entries, the commentator cites the start of this hadith's chain, which names no other
     hadith between them ("قوله حدثنا عبد الله بن يوسف")
  w  between two confirmed entries, he quotes this hadith's wording: two runs of five words found in this hadith alone
     between them (and in at most three hadiths of the whole book)
A narration printed under the same number as a stored entry (Muslim's edition keeps a hadith's narrations under one
number) is shown that entry only where the entry itself cites that narration's chain or quotes its wording (table
variant). Links made in other ways (the number alone, or some shared words) are not stored: the hadith shows no sharh rather
than a sharh that may belong to another hadith. Each entry runs to the next entry that links anywhere, so no entry takes
in the comment on another hadith. Each entry keeps the volume and page of the printed edition where it starts and
ends, read from OpenITI's page marks.
"""
import bisect, collections, math, os, re, sqlite3, sys, unicodedata

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hadith import normalize  # noqa: E402

# key: (our book id, how the entries are marked, column holding the number the edition uses, weight of a matching
# number: high where the edition numbers its hadiths as our pack does, low where its numbering drifts from ours)
BOOKS = {
    "fath": (1, "bracket", "num", 1.0),
    "nawawi": (2, "bracket", "arabic_num", 1.0),
    "awn": (3, "bracket", "num", 1.0),
    "tuhfa": (4, "bracket", "num", 1.0),
    "sindinasai": (5, "bracket", "num", 0.3),
    "sindimajah": (6, "dash", "num", 1.0),
    "baji": (7, "sad", None, 0.0),
}
MARKS = {
    "bracket": re.compile(r"^\[(\d+)\]\s*"),
    "dash": re.compile(r"^(\d+) - "),
    "sad": re.compile(r"^\(ص\)\s*:?\s*"),
}
STARTS = ("[", "(", "قوله", "باب", "تنبيه", "فائدة", "قال")


def paragraphs(path):
    """[kind, text, first page, last page]: kind "h" heading or "p" paragraph. A paragraph that only continues across a
    page mark is joined back to the one before it."""
    out, page, cur, after_page = [], "", None, False
    for raw in open(path, encoding="utf-8"):
        raw = raw.rstrip("\n")
        if raw.startswith("######OpenITI") or raw.startswith("#META#") or raw.startswith("#####"):
            continue
        m = re.match(r"^# PageV(\d+)P(\d+)", raw)
        if m:
            page = "%d/%d" % (int(m.group(1)), int(m.group(2)))
            after_page = True
            if cur is not None:
                cur[3] = page
            continue
        if raw.startswith("~~"):
            if cur is not None:
                cur[1] += " " + raw[2:].strip()
            continue
        if raw.startswith("### "):
            cur = ["h", re.sub(r"^###\s*\|+\s*", "", raw).strip(), page, page]
            out.append(cur)
            after_page = False
            continue
        if raw.startswith("# ") or raw == "#":
            text = re.sub(r"\s+", " ", re.sub(r"</?span[^>]*>|\bms\d+\b", " ", raw[2:])).strip()
            if not text:
                continue
            if after_page and cur is not None and cur[0] == "p" and not text.startswith(STARTS) \
                    and not MARKS["bracket"].match(text) and not MARKS["dash"].match(text):
                cur[1] += " " + text
                cur[3] = page
            else:
                cur = ["p", text, page, page]
                out.append(cur)
            after_page = False
    for o in out:
        t = re.sub(r"\s*ms\d+\s*", " ", o[1])
        t = re.sub(r"</?span[^>]*>", " ", t)
        t = unicodedata.normalize("NFC", t).replace("‏", "").replace("‎", "")
        o[1] = re.sub(r"\s+", " ", t).strip()
        if o[0] == "h":
            o[1] = o[1].strip(" .|")
    # In al-Muntaqa a quoted text "(ص) :" or a comment "(ش) :" sometimes runs on in the paragraph before it: split there.
    split = []
    for o in out:
        if o[0] == "p" and re.search(r".\s\((?:ص|ش)\)\s*:", o[1]):
            for part in re.split(r"\s(?=\((?:ص|ش)\)\s*:)", o[1]):
                split.append([o[0], part.strip(), o[2], o[3]])
        else:
            split.append(o)
    out = [o for o in split if not (o[0] == "h" and o[1].strip("[] ") == "المنتقى")]
    # al-Muntaqa's printed page puts the Muwatta's texts "(ص)" at its top and the comments "(ش)" below them, so the
    # comments of a page come after all of its texts, sometimes in another order, and a comment that runs over a page
    # goes on after the next page's texts. Each block (a run of texts and the comments after it) is put back in order:
    # a paragraph with no mark joins the comment before it, and each comment goes after the text of the block whose
    # words it repeats most (a comment quotes its text: "قوله ...").
    out = _reorder_sad(out)
    # al-Baji heads each comment with the book's own title, "[المنتقى]", between the text and its commentary: not a
    # chapter, so it is dropped and the comment stays with its text.
    return [o for o in out if o[1] and not (o[0] == "h" and o[1].strip("[] ") == "المنتقى")]


def _sad_kind(o):
    if o[0] != "p":
        return "h"
    return "s" if o[1].startswith("(ص)") else "c" if o[1].startswith("(ش)") else "x"


def _stems(t):
    return set(w[1:] if w[0] in "وف" and len(w) > 4 else w for w in normalize(t).split() if len(w) >= 3)


def _reorder_sad(paras):
    if not any(_sad_kind(o) == "s" for o in paras):
        return paras
    df = collections.Counter(w for o in paras for w in _stems(o[1]))
    weight = lambda ws: sum(1.0 / df[w] for w in ws)
    out, i, last_comment = [], 0, None
    while i < len(paras):
        if _sad_kind(paras[i]) != "s":
            o = paras[i]
            if _sad_kind(o) == "x" and last_comment is not None and not o[1].startswith("("):
                last_comment[1] += " " + o[1]
                last_comment[3] = o[3]
            else:
                out.append(o)
                if _sad_kind(o) == "c":
                    last_comment = o
                elif _sad_kind(o) == "h":
                    last_comment = None
            i += 1
            continue
        texts = []
        # A chapter title between two texts stays in the run: the comments below may still be for the texts above it.
        while i < len(paras) and (_sad_kind(paras[i]) == "s" or (
                _sad_kind(paras[i]) in ("h", "x") and len(paras[i][1]) < 80 and i + 1 < len(paras)
                and _sad_kind(paras[i + 1]) == "s")):
            texts.append(paras[i])
            i += 1
        # Paragraphs before the block's first comment carry on the comment before the block.
        while i < len(paras) and _sad_kind(paras[i]) == "x":
            if last_comment is not None and not paras[i][1].startswith("("):
                last_comment[1] += " " + paras[i][1]
                last_comment[3] = paras[i][3]
            else:
                texts.append(paras[i])
            i += 1
        groups = []
        while i < len(paras) and _sad_kind(paras[i]) in ("c", "x"):
            if _sad_kind(paras[i]) == "c" or not groups:
                groups.append([paras[i]])
            else:
                groups[-1].append(paras[i])
            i += 1
        tsets = [_stems(t[1]) if _sad_kind(t) == "s" else set() for t in texts]
        owned = [[] for _ in texts]
        for g in groups:
            gw = _stems(" ".join(x[1] for x in g)[:600])
            best = max(range(len(texts)), key=lambda k: (weight(gw & tsets[k]), _sad_kind(texts[k]) == "s", -k))
            owned[best].append(g)
        for t, gs in zip(texts, owned):
            out.append(t)
            for g in gs:
                out.extend(g)
        last_comment = groups[-1][0] if groups else None
    return out


def rising(a):
    """Indexes of a longest strictly rising subsequence of a."""
    tails, idx, prev = [], [], [-1] * len(a)
    for i, x in enumerate(a):
        j = bisect.bisect_left(tails, x)
        if j == len(tails):
            tails.append(x)
            idx.append(i)
        else:
            tails[j] = x
            idx[j] = i
        prev[i] = idx[j - 1] if j > 0 else -1
    out, k = [], idx[-1] if idx else -1
    while k != -1:
        out.append(k)
        k = prev[k]
    return out[::-1]


def units(paras, how):
    """Entries: dict(num, start, end) over paras. Numbered marks are kept only where they rise (a stray "[12]" inside
    a comment is not an entry). The text of an entry runs to the next heading; what lies between that and the next
    entry (the next chapter's title and its commentary) becomes that entry's lead."""
    rx = MARKS[how]
    cand = []
    for i, (k, t, _, _) in enumerate(paras):
        if k != "p":
            continue
        m = rx.match(t)
        if m:
            cand.append((i, int(m.group(1)) if how != "sad" else len(cand)))
    keep = [cand[j] for j in rising([n for _, n in cand])] if how != "sad" else cand
    res = []
    for j, (i, n) in enumerate(keep):
        nxt = keep[j + 1][0] if j + 1 < len(keep) else len(paras)
        own = nxt
        for x in range(i + 1, nxt):
            if paras[x][0] == "h":
                own = x
                break
        if how == "sad":  # al-Baji's comment can go on past a chapter title, up to the next quoted text
            own = nxt
        elif len(words(rx.sub("", paras[i][1], count=1))) < 3:
            # The edition prints the number alone, before the chapter title it then explains: the comment on this
            # number is what follows, up to the next number.
            own = nxt
        res.append({"num": n if how != "sad" else None, "start": i, "own": own, "next": nxt})
    return res


def words(t):
    return [w for w in normalize(t).split() if len(w) >= 3]


def link(us, paras, rows, how, bonus, report):
    """Links entries to hadiths: returns {entry index: (row index, "n" or "t")}."""
    base = lambda s: int(re.match(r"(\d+)", s).group(1)) if s and re.match(r"(\d+)", s) else None
    hw = [set(words(t)) for _, _, t in rows]
    df = collections.Counter(w for s in hw for w in s)
    n_rows = len(rows)
    idf = {w: math.log(n_rows / (1 + c)) for w, c in df.items()}
    inv = collections.defaultdict(list)
    for j, s in enumerate(hw):
        for w in s:
            if df[w] <= 40:
                inv[w].append(j)
    by_num = collections.defaultdict(list)
    for j, (_, num, _) in enumerate(rows):
        b = base(num)
        if b is not None:
            by_num[b].append(j)
    pairs = []  # (entry, row, score, how)
    sims = {}
    tws = {}
    for i, u in enumerate(us):
        # al-Baji quotes the Muwatta's text in his "(ص)" paragraph: that alone is compared. Elsewhere the comment's start,
        # where it quotes or retells its hadith.
        if how == "sad":
            own_text = MARKS["sad"].sub("", paras[u["start"]][1])
        else:
            own_text = " ".join(paras[x][1] for x in range(u["start"], u["own"]))
        tw = set(words(own_text[:2500]))
        tws[i] = tw
        total = sum(idf.get(w, 0) for w in tw) or 1.0
        cand = collections.Counter()
        for w in tw:
            for j in inv.get(w, ()):
                cand[j] += idf[w]
        js = {j for j, _ in cand.most_common(6)}
        if u["num"] is not None:
            for d in range(-6, 7):
                js.update(by_num.get(u["num"] + d, ()))
        for j in js:
            common = tw & hw[j]
            sim = sum(idf[w] for w in common)
            # The share of the hadith's own rare words that the entry repeats: a commentary quotes its hadith.
            own_total = sum(idf[w] for w in hw[j]) or 1.0
            s = min(1.0, sim / min(total, own_total))
            sims[(i, j)] = s
            same = u["num"] is not None and base(rows[j][1]) == u["num"]
            if same:
                pairs.append((i, j, s + bonus, "n" if s >= 0.15 else "a"))
            elif u["num"] is not None and abs((base(rows[j][1]) or -99) - u["num"]) <= 6 and s >= 0.2:
                pairs.append((i, j, s + 0.1, "t"))
            elif s >= 0.3 and sim >= 8:
                pairs.append((i, j, s, "t"))
    # Weighted longest chain rising in both entry and row: a Fenwick tree of best totals over rows.
    tree = [(0.0, -1)] * (n_rows + 1)

    def best(j):  # best chain ending at a row < j
        r, j = (0.0, -1), j
        while j > 0:
            if tree[j][0] > r[0]:
                r = tree[j]
            j -= j & -j
        return r

    def put(j, v):
        j += 1
        while j <= n_rows:
            if v[0] > tree[j][0]:
                tree[j] = v
            j += j & -j

    nodes = []  # (total, prev node, entry, row, how)
    by_entry = collections.defaultdict(list)
    for p in pairs:
        by_entry[p[0]].append(p)
    for i in sorted(by_entry):
        made = []
        for _, j, s, h in by_entry[i]:
            t, prev = best(j)
            made.append((t + s, prev, i, j, h))
        for m in made:
            nodes.append(m)
            put(m[3], (m[0], len(nodes) - 1))
    end = best(n_rows)[1] if nodes else -1
    links = {}
    while end != -1:
        _, prev, i, j, h = nodes[end]
        links[i] = (j, h)
        end = prev
    if how == "sad":  # al-Baji: confirmed only where he quotes the hadith nearly word for word
        for i, (j, h) in list(links.items()):
            s = sims[(i, j)]
            cover = len(tws[i] & hw[j]) / max(1, len(hw[j]))
            other = max((v for (a, k), v in sims.items() if a == i and k != j), default=0.0)
            if s >= 0.9 and cover >= 0.85 and s - other >= 0.2:
                links[i] = (j, "q")
    c = collections.Counter(h for _, h in links.values())
    top = collections.defaultdict(float)
    for (i, j), s in sims.items():
        top[i] = max(top[i], s)
    # A number link is not confirmed when another hadith shares clearly more of the entry's words: the entry may be
    # about that one (an edition numbered differently, or a chapter explained together). Not stored ("d").
    doubt = 0
    for i, (j, h) in list(links.items()):
        if top[i] > sims[(i, j)] + 0.25:
            doubt += 1
            if h == "n":
                links[i] = (j, "d")
    c = collections.Counter(h for _, h in links.values())
    report.append("links where another hadith shares clearly more words (not stored): %d" % doubt)
    report.append("entries %d, linked %d (number and text %d, quoted word for word %d; not stored: number only %d, text only %d), "
                  "hadiths %d, with a confirmed comment %d" % (
        len(us), len(links), c["n"], c["q"], c["a"], c["t"], n_rows, len({j for j, h in links.values() if h in "nq"})))
    return links


# Between two confirmed entries, a hadith the edition gives no number of (or whose number entry was not confirmed) is
# linked only where the commentator's own words show which hadith he is explaining: he cites the start of its chain
# ("قوله حدثنا عبد الله بن يوسف") and that names one hadith only between the two entries, or he quotes its wording (two
# five-word runs found in that hadith alone between the two entries, and in at most three hadiths of the whole book).
VERBS = {"حدثنا", "حدثني", "اخبرنا", "اخبرني", "ثنا", "انبانا", "وحدثنا", "وحدثني", "واخبرنا", "واخبرني", "وثنا"}
NAME_STOP = {"قال", "قالا", "قالوا", "عن", "سمعت", "يقول", "ان", "انه", "يعني", "هو", "وهو", "ح", "في", "زاد", "كذا",
             "ثم", "قلت", "حديث", "الحديث", "اي", "به", "بهذا", "نحوه", "مثله", "بفتح", "بضم", "بكسر", "وقال", "وفي"} | VERBS
JOIN = {"بن", "ابن", "ابي", "ابو", "ام", "عبد", "بنت"}
OPENS = ("(", "قوله", "حدثنا", "حدثني", "أخبرنا", "أخبرني", "وحدثنا", "ثنا", "باب", "[")
RARE = 3  # a five-word run counts as a quotation when at most this many hadiths of the book have it


def name_after(ws, k):
    """The name after the verb at ws[k]: up to a stop word or a second name joined by "و"."""
    out = []
    for w in ws[k + 1:k + 9]:
        if w in NAME_STOP:
            break
        if out and w.startswith("و") and len(w) > 2 and out[-1] not in JOIN:
            break
        out.append(w)
    while out and out[-1] in JOIN:
        out.pop()
    return out


def row_name(text):
    """The first narrator of a hadith of our pack: the name after its first "حدثنا"."""
    ws = normalize(text).split()
    for k, w in enumerate(ws[:6]):
        if w in VERBS:
            return name_after(ws, k)
    return []


def cited_names(text):
    """Chains the commentator explains: "قوله حدثنا X", "(حدثنا X" or a paragraph that opens with "حدثنا X"."""
    ws = normalize(text).split()
    return [n for k, w in enumerate(ws) if w in VERBS and (k == 0 or ws[k - 1] in ("قوله", "قال", "الله"))
            for n in [name_after(ws, k)] if n]


def same_name(a, b):
    """One name is the start of the other ("عبد الله بن محمد" of "عبد الله بن محمد المسندي"); a single word only
    against a single word."""
    s, l = (a, b) if len(a) <= len(b) else (b, a)
    return l[:len(s)] == s and (len(s) >= 2 or len(l) == 1)


def shingles(ws, n=5):
    return {" ".join(ws[i:i + n]) for i in range(len(ws) - n + 1)}


class Evidence:
    """What a paragraph of the commentary shows about which hadith it explains."""

    def __init__(self, rows):
        self.names = [row_name(t) for _, _, t in rows]
        self.sh = [shingles(normalize(t).split()) for _, _, t in rows]
        # The runs of each hadith's opening: its chain and the first half of its words (not the author's closing remarks).
        self.early = []
        for _, _, t in rows:
            ws = normalize(t).split()
            self.early.append(shingles(ws[:max(40, len(ws) // 2)]))
        self.df = collections.Counter(x for s in self.sh for x in s)

    def of(self, text, window, early=False):
        """{row: "i" (its chain cited) and/or "w" (its wording quoted)} for rows in window that alone fit. With early,
        the wording must come from the hadith's opening."""
        ev = collections.defaultdict(set)
        for n in cited_names(text):
            hits = [j for j in window if self.names[j] and same_name(n, self.names[j])]
            if len(hits) == 1:
                ev[hits[0]].add("i")
        cnt = collections.Counter()
        for x in shingles(normalize(text).split()):
            if self.df.get(x, 0) <= RARE:
                hits = [j for j in window if x in self.sh[j]]
                if early and len(hits) == 1 and x not in self.early[hits[0]]:
                    continue
                if len(hits) == 1:
                    cnt[hits[0]] += 1
        for j, c in cnt.items():
            if c >= 2:
                ev[j].add("w")
        return ev


def fill(paras, us, rows, links, ev, report):
    """Adds entries for hadiths between two confirmed entries that the commentator's own words point to (see above):
    returns the new list of entries and links. A link found this way is stored with how "i" (chain) or "w" (wording)."""
    base = lambda s: int(re.match(r"(\d+)", s).group(1)) if s and re.match(r"(\d+)", s) else None
    conf = sorted((i, j) for i, (j, h) in links.items() if h in "nq")
    cbase = {base(rows[j][1]) for _, j in conf}
    starts = {u["start"]: i for i, u in enumerate(us)}
    heads = [p for p, x in enumerate(paras) if x[0] == "h"]
    found = {}  # paragraph -> (row, how)
    for (i1, j1), (i2, j2) in zip(conf, conf[1:]):
        missing = {j for j in range(j1 + 1, j2) if base(rows[j][1]) not in cbase}
        if not missing:
            continue
        window = list(range(j1, j2 + 1))
        assign = []
        for p in range(us[i1]["own"], us[i2]["start"]):
            if paras[p][0] != "p":
                continue
            e = ev.of(paras[p][1], window)
            if len(e) == 1:
                (j, h), = e.items()
                # Where his comment on the hadith starts: the paragraph opens a comment (a number, a quotation in
                # brackets, "قوله", the chain, or it follows a chapter title) and its opening words already quote or
                # cite this hadith's opening (its chain or the first half of its words). A later paragraph that quotes
                # it (its end, the author's closing remark, al-Mundhiri's takhrij) keeps the order but starts nothing.
                t = paras[p][1]
                opens = paras[p - 1][0] == "h" or t.startswith(OPENS) or bool(MARKS["bracket"].match(t)) \
                    or bool(MARKS["dash"].match(t))
                head = ev.of(" ".join(normalize(t).split()[:40]), window, early=True)
                assign.append((p, j, h, opens and list(head) == [j]))
        keep = [assign[k] for k in rising([j * 1_000_000 + n for n, (_, j, _, _) in enumerate(assign)])]
        first = {}
        for p, j, h, starts_here in keep:
            if j in first:
                first[j][1].update(h)
            elif starts_here:
                first[j] = (p, set(h))
        bounds = sorted(p for p, _ in first.values()) + [us[i2]["start"]]
        for j, (p, h) in first.items():
            if j not in missing:
                continue
            # The comment from here to the next such start must share its rare words with this hadith most of all.
            end = bounds[bounds.index(p) + 1]
            seg = set(words(" ".join(paras[x][1] for x in range(p, end))[:4000]))
            score = {k: len(seg & set(words(rows[k][2]))) for k in window}
            if max(score.values()) == score[j] and sorted(score.values())[-2:] != [score[j]] * 2:
                found[p] = (j, "".join(sorted(h)))
    new_us, new_links = [], {}
    for i, u in enumerate(us):
        if u["start"] in found:
            continue
        new_links_i = links.get(i)
        new_us.append((u["start"], dict(u), new_links_i))
    for p, (j, h) in found.items():
        if p in starts:  # an entry of the edition the number alone could not confirm
            u = dict(us[starts[p]])
        else:
            nxt = min([x["start"] for x in us if x["start"] > p] + [len(paras)])
            own = next((x for x in heads if p < x < nxt), nxt)
            u = {"num": base(rows[j][1]), "start": p, "own": own, "next": nxt, "added": True}
        new_us.append((p, u, (j, h)))
    new_us.sort(key=lambda x: x[0])
    for n, (_, u, l) in enumerate(new_us):
        if l is not None:
            new_links[n] = l
    # The next entry and the end of each one's own text now count the added entries.
    for n, (_, u, _) in enumerate(new_us):
        nxt = new_us[n + 1][0] if n + 1 < len(new_us) else len(paras)
        u["next"] = nxt
        u["own"] = min(u["own"], nxt)
    c = collections.Counter(h for _, h in found.values())
    report.append("found from the commentator's own words between confirmed entries: %d (chain %d, wording %d, both %d)" % (
        len(found), c["i"], c["w"], c["iw"]))
    return [u for _, u, _ in new_us], new_links


def render(ps):
    """Paragraphs to stored text: a heading line starts with "## ", paragraphs are separated by one newline."""
    return "\n".join(("## " + t) if k == "h" else t for k, t, _, _ in ps)


def main(key, src, hadith_db, out_db, report_path):
    book, how, col, bonus = BOOKS[key]
    paras = paragraphs(src)
    us = units(paras, how)
    con = sqlite3.connect(hadith_db)
    if col == "arabic_num":
        q = "SELECT id, COALESCE(NULLIF(arabic_num, ''), ''), text FROM hadith WHERE book = ? ORDER BY id"
    else:
        q = "SELECT id, num, text FROM hadith WHERE book = ? ORDER BY id"
    rows = con.execute(q, (book,)).fetchall()
    report = ["%s: %d paragraphs" % (key, len(paras))]
    links = link(us, paras, rows, how, bonus, report)
    ev = Evidence(rows)
    us, links = fill(paras, us, rows, links, ev, report)
    if os.path.exists(out_db):
        os.remove(out_db)
    out = sqlite3.connect(out_db)
    out.executescript("""
        CREATE TABLE entry(hadith INTEGER PRIMARY KEY, how TEXT NOT NULL, num TEXT NOT NULL, first_page TEXT NOT NULL,
                           last_page TEXT NOT NULL, lead TEXT NOT NULL, body TEXT NOT NULL);
        CREATE TABLE meta(key TEXT PRIMARY KEY, value TEXT NOT NULL);
        CREATE TABLE variant(hadith INTEGER PRIMARY KEY, entry INTEGER NOT NULL, how TEXT NOT NULL);
    """)
    linked = sorted(links)
    stored = {}

    def lead_start(n):  # the chapter text before linked entry n starts where the entry before it ends its own text
        i = linked[n]
        return us[i - 1]["own"] if i > 0 else us[i]["start"]

    rx = MARKS[how]
    for n, i in enumerate(linked):
        u = us[i]
        if n == 0:
            lead = [p for p in paras[:u["start"]] if p[0] == "h"][-2:]
        else:
            lead = paras[lead_start(n):u["start"]]
        stop = lead_start(n + 1) if n + 1 < len(linked) else us[-1]["own"]
        body = paras[u["start"]:max(stop, u["start"] + 1)]
        first = body[0]
        body = [[first[0], rx.sub("", first[1], count=1), first[2], first[3]]] + body[1:]
        j, h = links[i]
        if h not in ("n", "q", "i", "w", "iw"):
            continue
        num = str(u["num"]) if u["num"] is not None and not u.get("added") else ""
        out.execute("INSERT INTO entry VALUES (?, ?, ?, ?, ?, ?, ?)", (
            rows[j][0], h, num, body[0][2], body[-1][3], render(lead), render(body)))
        stored[j] = body
    # Another narration printed under the same number in the edition (Muslim's numbering keeps a hadith's narrations
    # together) shares that entry only where the entry itself cites that narration's chain or quotes its wording, as
    # the Evidence above defines it among the narrations of that number.
    base = lambda s: int(re.match(r"(\d+)", s).group(1)) if s and re.match(r"(\d+)", s) else None
    group = collections.defaultdict(list)
    for j, r in enumerate(rows):
        group[base(r[1])].append(j)
    variants = collections.Counter()
    for j, body in stored.items():
        same = group.get(base(rows[j][1]), [])
        if len(same) < 2:
            continue
        seen = {}
        for para in body:
            for k, h in ev.of(para[1], same).items() if para[0] == "p" else ():
                seen.setdefault(k, set()).update(h)
        for k, h in seen.items():
            if k != j and k not in stored:
                cur = out.execute("SELECT 1 FROM variant WHERE hadith = ?", (rows[k][0],)).fetchone()
                if cur is None:
                    out.execute("INSERT INTO variant VALUES (?, ?, ?)", (rows[k][0], rows[j][0], "".join(sorted(h))))
                    variants["".join(sorted(h))] += 1
    report.append("narrations of the same number sharing an entry that cites or quotes them: %d %s" % (
        sum(variants.values()), dict(variants)))
    for k in ("source", "commit"):
        out.execute("INSERT INTO meta VALUES (?, ?)", (k, os.environ.get("SHARH_" + k.upper(), "")))
    out.commit()
    sizes = out.execute("SELECT COUNT(*), SUM(LENGTH(body) + LENGTH(lead)) FROM entry").fetchone()
    report.append("stored %d entries, %d characters" % sizes)
    out.execute("VACUUM")
    out.close()
    open(report_path, "w", encoding="utf-8").write("\n".join(report) + "\n")
    print("\n".join(report))


if __name__ == "__main__":
    main(*sys.argv[1:6])
