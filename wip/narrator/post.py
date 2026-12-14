import re, collections
import isnad as I
from hadith import normalize

def nisba_map(K, kamal_md):
    out = {}
    lines = open(kamal_md, encoding="utf-8").read().split("\n")
    for ln in lines[236000:]:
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
        w = I.words(name)
        if len(w) < 3:
            continue
        got = {K.canon.get(F, F) for F in K.by_item(w[:7]) if I.names_match(w[:7], K.es[F]["hw"], False)}
        key = normalize(head)
        if len(got) == 1:
            out.setdefault(key, set()).update(got)
    return {k: next(iter(v)) for k, v in out.items() if len(v) == 1}

KIN_UP = {"ابيه": 1, "ابي": 1, "ابيها": 1, "جده": 2, "جدي": 2, "جدها": 2}

def lineage_of(hw, up):
    """the forefather 'up' generations up, as named in the heading: hw = X بن Y بن Z ..."""
    k = 2 * up
    if len(hw) < k + 1 or any(hw[i] not in ("بن", "بنت") for i in range(1, k, 2)):
        return None
    w = hw[k:k + 5]
    # cut at the end of the lineage
    out = [w[0]]
    for i in range(1, len(w) - 1, 2):
        if w[i] != "بن":
            break
        out += [w[i], w[i + 1]]
    return out if len(out) >= 3 else None

def unique(K, item, b):
    if not item or len(item) < 3:
        return None
    got = {K.canon.get(x, x) for x in K.by_item(item) if I.names_match(item, K.es[x]["hw"], False)}
    if len(got) != 1:
        return None
    F = next(iter(got))
    key = item[0] if item[0] not in ("ابو", "بن", "ام") else item[0] + " " + item[1]
    if any(I.item_refers(item, hw) for hw in K.bare.get(key, ())):
        return None
    return F

def link(K, E, F, b):
    return I.teaches(K, E, F, b, False) or I.teaches(K, F, E, b, False)

def post(K, NIS, flat, res, b, tail_prophet):
    """flat: raw names in order (one segment assumed straight); res: entries or None. Returns new res and rule tags."""
    res = list(res); tag = [None] * len(res)
    for j, raw in enumerate(flat):
        if res[j] is not None:
            continue
        nr = normalize(raw).split()
        L = res[j - 1] if j > 0 else None
        # C: "عن أبيه", "عن جده": the forefather named in the narrator's own heading
        if len(nr) == 1 and nr[0] in KIN_UP and L is not None:
            item = lineage_of(K.es[L]["hw"], KIN_UP[nr[0]])
            F = unique(K, item, b)
            if F is not None and F != L and link(K, L, F, b):
                res[j] = F; tag[j] = "kin"; continue
        # C2: "عامر بن سعد عن سعد": the father by his first name
        if L is not None and len(I.words(raw)) <= 2:
            item = lineage_of(K.es[L]["hw"], 1)
            cw = I.words(raw)
            if item and cw and cw[0] == item[0] and I.names_match(cw, item, False):
                F = unique(K, item, b)
                if F is not None and F != L and link(K, L, F, b):
                    res[j] = F; tag[j] = "father"; continue
        # B: al-Mizzi's own "الشعبي: عامر بن شراحيل"
        if len(nr) == 1 and nr[0] in NIS:
            F = NIS[nr[0]]
            nb = [x for x in (L, res[j + 1] if j + 1 < len(res) else None) if x is not None]
            ok = (b in I.SYM and I.has_sym(K.es[F]["syms"], b)) or any(link(K, F, x, b) or link(K, x, F, b) for x in nb)
            if ok:
                res[j] = F; tag[j] = "nisba"; continue
    return res, tag
