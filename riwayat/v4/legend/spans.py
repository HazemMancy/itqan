"""Turn the per-letter kinds of classify3 into coloured character ranges of the riwaya word as the pack writes it."""
import sys, io, contextlib, collections
CODE = {'naql': 'B', 'sakt': 'B', 'imala': 'G', 'ibdal': 'P', 'idgham': 'V',
        'usul': 'R', 'farsh': 'R', 'vowel': 'R', 'tashil': 'R', 'grey': 'N', 'unsure': 'U'}
RANK = {'U': 9, 'V': 6, 'B': 5, 'P': 4, 'G': 3, 'R': 2, 'N': 1}
def letter_of_chars(w, L):
    """For each character of w, the index of the letter (as L counts letters) it belongs to."""
    out = []; prev = 0
    for k in range(1, len(w) + 1):
        n = len(L(w[:k]))
        out.append(max(n - 1, 0))
    # a character that starts no new letter (a mark) belongs to the letter before it: already so, since n doesn't grow
    return out
def spans(w, mk, L):
    whole = None
    per = {}
    for j, kind in mk:
        c = CODE[kind]
        if j == 'W':
            whole = c if whole is None or RANK[c] > RANK[whole] else whole
        else:
            if j not in per or RANK[c] > RANK[per[j]]: per[j] = c
    loc = letter_of_chars(w, L)
    col = []
    for i, ch in enumerate(w):
        c = per.get(loc[i])
        if whole and (c is None or RANK[whole] > RANK[c] and c != 'N' and False): c = c or whole
        if c is None and whole: c = whole
        col.append(c)
    # leave a leading rub' el-hizb sign and its joiner as they are
    for i, ch in enumerate(w):
        if ch in '۞~ ': col[i] = None
    out = []; i = 0
    while i < len(w):
        if col[i] is None: i += 1; continue
        k = i
        while k < len(w) and col[k] == col[i]: k += 1
        out.append(f'{col[i]}{i}-{k}'); i = k
    return ' '.join(out)
