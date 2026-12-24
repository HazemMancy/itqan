"""itqan-aio run 3: the known-text judge for the app. Reference code to port (numpy only, nothing else needed).

In: log-probabilities [frames, 43] of one recitation (20 ms a frame, output 0 is the CTC blank) and the words the reader
should be saying, from app/src/main/assets/quran/quran-kfgqpc.txt (Hafs, the Complex's marks, with the sukoon sign).
Out: for each word a mistake score 0..1 and a sureness 0..1.

After an ayah (or a stretch of whole words):
    s = (word_scores(logp of FULL model) + word_scores(logp of LIVE model)) / 2, for each word, both columns
    wrong     when mistake >= WRONG
    confirmed when not wrong and sureness >= SURE
    otherwise unsure: say nothing
While the reader is still reciting: live_scores() on the LIVE model alone (see HANDOFF.md).
"""
import numpy as np

WRONG, SURE = 0.905, 0.6
FATHA, DAMMA, KASRA, SHADDA, SUKOON = "\u064e", "\u064f", "\u0650", "\u0651", "\u06e1"
SYMBOLS = [None] + list("\u0621\u0628\u062a\u062b\u062c\u062d\u062e\u062f\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063a\u0641\u0642\u0643"
                        "\u0644\u0645\u0646\u0647\u0648\u064a\u0627\u06e6\u06e5\u064e\u064f\u0650\u06ea\u0640\u0672\u0687\u06ba\u06fe\u06dc\u0619")
CONS = "\u0621\u0628\u062a\u062b\u062c\u062d\u062e\u062f\u0630\u0631\u0632\u0633\u0634\u0635\u0636\u0637\u0638\u0639\u063a\u0641\u0642\u0643\u0644\u0645\u0646\u0647\u0648\u064a"
HAMZA, HAMZA_SEATS, CARRIERS, HAMZA_MARKS = "\u0621", "\u0623\u0625\u0624\u0626\u0621", "\u0627\u0648\u0649\u064a\u0640", "\u0654\u0655"
VOWEL_OF = {"\u064e": 0, "\u064b": 0, "\u08f0": 0, "\u064f": 1, "\u064c": 1, "\u08f1": 1, "\u0650": 2, "\u064d": 2, "\u08f2": 2}
TANWEEN = "\u064b\u08f0\u064c\u08f1\u064d\u08f2"
OPEN = {"\u0657": "\u064b", "\u065e": "\u064c", "\u0656": "\u064d"}   # the Complex's open tanween, read as tanween
STOPS = "\u06d6\u06d7\u06d8\u06da\u06db\u06dc"                         # a permitted stop: the ending may be dropped
ID = {c: i for i, c in enumerate(SYMBOLS) if c}
V = [ID[FATHA], ID[DAMMA], ID[KASRA]]
CI = [ID[c] for c in CONS]
FILL = [0] + [i for i in range(1, 43) if i not in CI and i not in V]
SMOOTH = 2e-3


def is_mark(c):
    return ("\u064b" <= c <= "\u065f" or c == "\u0670" or "\u06d6" <= c <= "\u06ed" or "\u0610" <= c <= "\u061a" or "\u08f0" <= c <= "\u08ff")


def slots(words):
    """What may be heard, in order: (kind, [(symbol, prior)], prior of nothing, word, vowel index or None).
    kinds: c a letter, v a haraka, w a haraka before a permitted stop, s a letter with a sukoon; x, a, h are not judged."""
    out, three = [], lambda p: [(v, p) for v in V]
    for w, word in enumerate(words):
        word, i = "".join(OPEN.get(c, c) for c in word), 0
        while i < len(word):
            b, j = word[i], i + 1
            while j < len(word) and is_mark(word[j]):
                j += 1
            m, end, i = word[i + 1:j], j >= len(word), j
            last = end and w == len(words) - 1
            hamza = b in HAMZA_SEATS or (b in CARRIERS and any(c in m for c in HAMZA_MARKS))
            v = next((VOWEL_OF[c] for c in m if c in VOWEL_OF), None)
            if b == "\u0671":                                # hamzat wasl
                out += [("x", [(ID[HAMZA], .3)], .7, w, None), ("x", three(.1), .7, w, None)]
                continue
            c = HAMZA if hamza else "\u062a" if b == "\u0629" else b if b in CONS else None
            if c is None:
                continue
            k = ID[c]
            if SHADDA in m:
                out.append(("x", [(k, .5)], .5, w, None))
            stop = end and any(t in m for t in STOPS)
            if b == "\u0629" and stop:
                out += [("x", [(k, .45), (ID["\u0647"], .45)], .1, w, None), ("x", three(.2), .4, w, None), ("x", [(ID["\u0646"], .4)], .6, w, None)]
            elif v is not None:
                out.append(("c", [(k, .9)], .03, w, None))
                out.append(("x", three(.1), .7, w, None) if last else ("w", three(.2), .4, w, v) if stop else ("v", three(.3), .1, w, v))
                if any(t in m for t in TANWEEN):
                    out.append(("x", [(ID["\u0646"], .4)], .4, w, None))
            elif SUKOON in m and c not in "\u0648\u064a":
                out += [("s", [(k, .9)], .03, w, None), ("a", three(.03), .91, w, None)]
                if c in "\u0645\u0646":
                    out += [("h", [(k, .05)], .95, w, None), ("h", [(k, .5)], .5, w, None)]
            else:
                out.append(("x", [(k, .6)], .3, w, None))
    return out


def tables(lp, S):
    P = np.exp(np.asarray(lp, np.float64))
    P /= P.sum(1, keepdims=True)
    P = (1 - SMOOTH) * P + SMOOTH / P.shape[1]
    F, anyc, n, nt = P[:, FILL].sum(1), P[:, CI].sum(1), len(S), len(P)
    em, pr, ep = np.zeros((nt, n, 4)), np.zeros((n, 4)), np.zeros(n)
    for s, (kind, opt, e, w, x) in enumerate(S):
        ep[s] = e
        for o, (k, q) in enumerate(opt):
            em[:, s, o], pr[s, o] = P[:, k], q
        if len(opt) == 1:                                   # any other letter instead: option 3
            em[:, s, 3], pr[s, 3] = np.maximum(anyc - em[:, s, 0], 1e-7) * .3, max(0, 1 - e - pr[s, 0])
    return F, em, pr, ep


def posterior(lp, S, open_end=False):
    """post[slot, option]: how likely each thing was said, given all the audio (forward-backward). With [open_end] the
    recitation may stop anywhere in the text."""
    F, em, pr, ep = tables(lp, S)
    nt, n = em.shape[:2]
    a, g, ent, c = np.zeros((n, 4)), np.zeros(n + 1), np.zeros((nt, n, 4)), np.zeros(nt)
    for t in range(nt):
        ready = np.zeros(n + 1)
        if t == 0:
            ready[0] = 1
        else:
            ready[:] = g
            ready[1:] += a.sum(1)
        base = ready.copy()
        for s in range(n):                                  # slots may be passed without a sound
            ready[s + 1] += ready[s] * ep[s]
        ent[t] = ready[:n, None] * pr * em[t]
        a = ent[t] + a * em[t]
        g = base * F[t]
        c[t] = a.sum() + g.sum()
        a, g, ent[t] = a / c[t], g / c[t], ent[t] / c[t]
    end = np.ones(n + 1) if open_end else np.eye(1, n + 1, n)[0]
    if not open_end:
        for s in range(n - 1, -1, -1):
            end[s] += end[s + 1] * ep[s]
    bA, bG, post = np.repeat(end[1:, None], 4, 1), end.copy(), np.zeros((n, 4))
    total = (a * bA).sum() + (g * bG).sum()
    for t in range(nt - 1, -1, -1):
        post += ent[t] * bA
        if t == 0:
            break
        x = np.zeros(n + 1)
        x[:n] = (pr * em[t] * bA).sum(1)
        for s in range(n - 1, -1, -1):
            x[s] += x[s + 1] * ep[s]
        gap = F[t] * bG
        bA, bG = (em[t] * bA + (x[1:] + gap[1:])[:, None]) / c[t], (x + gap) / c[t]
    return post / max(total, 1e-300)


def word_scores(lp, words):
    """[words, 2]: mistake score and sureness of each word of a finished stretch, from one model."""
    S = slots(words)
    post, out = posterior(lp, S), np.tile([0.0, 1.0], (len(words), 1))
    for s, (kind, opt, e, w, x) in enumerate(S):
        none = max(0.0, 1 - post[s].sum())
        if kind == "c":                                     # another letter, or the letter left out
            bad, good = max(post[s, 3], none), post[s, 0]
        elif kind == "v":                                   # another haraka, or none
            bad, good = max([none] + [post[s, o] for o in range(3) if o != x]), post[s, x]
        elif kind == "w":                                   # the same, but dropping it at a permitted stop is right
            bad, good = max(post[s, o] for o in range(3) if o != x), post[s, x] + none
        else:
            continue
        out[w] = max(out[w, 0], bad), min(out[w, 1], good)
    return out


def verdict(lp_full, lp_live, words):
    s = (word_scores(lp_full, words) + word_scores(lp_live, words)) / 2
    return s, ["wrong" if m >= WRONG else "ok" if y >= SURE else "unsure" for m, y in s]


def live_scores(lp, words):
    """[words]: the mistake score while still reciting. Only another haraka or another letter counts: a sound that isn't
    there yet can't be told from one left out."""
    S = slots(words)
    post, out = posterior(lp, S, open_end=True), np.zeros(len(words))
    for s, (kind, opt, e, w, x) in enumerate(S):
        if kind == "c":
            out[w] = max(out[w], post[s, 3])
        elif kind in "vw":
            out[w] = max([out[w]] + [post[s, o] for o in range(3) if o != x])
    return out
