"""Reads Arabic year phrases written in words ("سنة ست وعشرين ومائة") into numbers."""
import re

UNITS = {
    'واحدة': 1, 'واحد': 1, 'إحدى': 1, 'احدى': 1, 'أحد': 1,
    'اثنتين': 2, 'اثنين': 2, 'اثنتي': 2, 'اثني': 2, 'اثنتا': 2, 'اثنا': 2, 'ثنتين': 2,
    'ثلاث': 3, 'ثلاثة': 3, 'أربع': 4, 'أربعة': 4, 'اربع': 4, 'خمس': 5, 'خمسة': 5,
    'ست': 6, 'ستة': 6, 'سبع': 7, 'سبعة': 7, 'ثمان': 8, 'ثماني': 8, 'ثمانية': 8, 'تسع': 9, 'تسعة': 9,
}
TENS = {
    'عشرين': 20, 'عشرون': 20, 'ثلاثين': 30, 'ثلاثون': 30, 'أربعين': 40, 'أربعون': 40, 'اربعين': 40,
    'خمسين': 50, 'خمسون': 50, 'ستين': 60, 'ستون': 60, 'سبعين': 70, 'سبعون': 70,
    'ثمانين': 80, 'ثمانون': 80, 'تسعين': 90, 'تسعون': 90,
}
TEN = {'عشر': 10, 'عشرة': 10}
HUNDREDS = {
    'مائة': 100, 'مئة': 100, 'ومائة': 100, 'المائة': 100, 'مائتين': 200, 'مائتان': 200, 'المائتين': 200, 'مئتين': 200,
    'ثلاثمائة': 300, 'ثلاثمئة': 300, 'أربعمائة': 400, 'أربعمئة': 400, 'خمسمائة': 500, 'خمسمئة': 500,
}
MULT_HUNDRED = {'ثلاث': 300, 'أربع': 400, 'خمس': 500}  # "ثلاث مائة"


def _strip_wa(w):
    return w[1:] if w.startswith('و') and len(w) > 2 and (w[1:] in UNITS or w[1:] in TENS or w[1:] in HUNDREDS or w[1:] in TEN) else w


def read_number(words, i):
    """Reads a number starting at words[i]. Returns (value, next index, has_hundreds, parts) or None."""
    j = i
    val = 0
    parts = []
    w = words[j] if j < len(words) else ''
    # hundreds alone at the start ("سنة مائتين", "سنة ثلاثمائة")
    if w in HUNDREDS:
        return HUNDREDS[w], j + 1, True, ['h']
    if w in MULT_HUNDRED and j + 1 < len(words) and words[j + 1] in ('مائة', 'مئة'):
        return MULT_HUNDRED[w], j + 2, True, ['h']
    if w in UNITS:
        u = UNITS[w]
        j += 1
        if j < len(words) and words[j] in TEN:  # teens
            val = 10 + u; parts.append('teen'); j += 1
        else:
            val = u; parts.append('u')
            if j < len(words) and words[j].startswith('و') and words[j][1:] in TENS:
                val += TENS[words[j][1:]]; parts.append('t'); j += 1
    elif w in TENS:
        val = TENS[w]; parts.append('t'); j += 1
    elif w in TEN:
        val = 10; parts.append('t'); j += 1
    else:
        return None
    has_h = False
    if j < len(words) and words[j].startswith('و'):
        rest = words[j][1:]
        if rest in HUNDREDS:
            val += HUNDREDS[rest]; has_h = True; parts.append('h'); j += 1
        elif rest in MULT_HUNDRED and j + 1 < len(words) and words[j + 1] in ('مائة', 'مئة'):
            val += MULT_HUNDRED[rest]; has_h = True; parts.append('h'); j += 2
    return val, j, has_h, parts


YEAR = ('سنة', 'سنه')
DOUBT_AFTER = ('أو', 'او', 'ويقال', 'وقيل', 'أوفي', 'أو في')
DOUBT_BEFORE = ('بضع', 'نيف', 'نيفا', 'بضعا')


def phrases(text):
    """Every "سنة <number>" in text: (start char, end char, value, has_hundreds, certain_form)."""
    out = []
    for m in re.finditer(r'(?<!\S)(?:سنة|سنه)\s+', text):
        start_num = m.end()
        rest = text[start_num:]
        toks = list(re.finditer(r'\S+', rest))
        words = [re.sub(r'[,،.:؛)("»”]+$', '', t.group()) for t in toks[:6]]
        if not words or words[0] in DOUBT_BEFORE:
            continue
        r = read_number(words, 0)
        if not r:
            continue
        val, nxt, has_h, parts = r
        end = start_num + toks[nxt - 1].start() + len(words[nxt - 1])
        after = words[nxt] if nxt < len(words) else ''
        # a bare unit followed by "or" / "it is said" ("سنة سبع أو ثمان وثلاثين") is the first half of a range whose
        # tens come later: not certain. A whole number before "or" ("سنة سبع عشرة أو بعدها") is read as written.
        form_ok = not (parts == ['u'] and after in ('أو', 'او', 'ويقال', 'وقيل'))
        out.append((m.start(), end, val, has_h, form_ok, parts))
    return out
