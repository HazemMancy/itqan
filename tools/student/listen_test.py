"""Does better listening change the harakat check? A test of the app's listener (Tilawa v3) against perfect listening,
and against a stronger listener where one is given.

The harakat check hears each ayah from 1.5 s before the listener placed the reader at its start to 0.3 s after its
end (ReciteViewModel.checkHarakat). Here whole passages are recited without a break (the ayahs of a reciter one after
another, from cdn.islamic.network), each listener follows them, and each ayah's harakat are checked on the audio its
timing gives, with HisnLabs' model and our v3 as the app feeds them (eval.py). "perfect" uses the true ayah boundaries
(where one recording ends and the next starts), so it is what any listener, however strong, could at best give; the gap
between it and Tilawa is all that better listening could add to the harakat check. "isolated" is each ayah's own
recording, as in the 144-clip test.

The report also gives each listener's own errors on the single ayahs: symbols (phonemes) and whole words it got wrong,
against Tilawa's Quran reference (ref-v3.json), and how far its ayah timing is from the truth.

    python listen_test.py --variant clean --ref ref-v3.json --quran quran-uthmani.txt --vocab teacher-vocab.json \
        --app hisn=hisn.onnx --app v3=v3.onnx --listener tilawa-full=model.onnx:manifest.json --work w --out report.txt
"""
import argparse
import json
import os
import re
import subprocess
import sys
import time
import urllib.request

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
RATE = 16000
RECITERS = ["husary", "alafasy", "minshawi", "abdulbasitmurattal", "mahermuaiqly", "hudhaify"]
PASSAGES = [(1, 1, 7), (20, 25, 28), (36, 1, 5), (55, 1, 4), (67, 1, 5), (78, 6, 7), (112, 1, 4)]
LEAD_MS, TAIL_MS = 1500, 300  # ReciteViewModel.HARAKAT_LEAD_MS and HARAKAT_TAIL_MS
FRAME_MS = 40
LONG = {"aa": "A", "ii": "I", "uu": "U"}
ROW = re.compile(r"^(\S+)\s+\d+ MB \| false\s+([\d.]+)% \| right\s+([\d.]+)% \| caught\s+([\d.]+)%")


# ------------------------------------------------------------------------------------------------------------ audio
def ayah_audio(who, n, variant, rng):
    """One ayah as fetch.py makes it (same filters and noise)."""
    mp3 = "/tmp/%s-%d.mp3" % (who, n)
    if not os.path.isfile(mp3):
        for kbps in (128, 192, 64):
            try:
                urllib.request.urlretrieve("https://cdn.islamic.network/quran/audio/%d/ar.%s/%d.mp3" % (kbps, who, n), mp3)
                break
            except Exception:  # noqa: BLE001 - next bitrate
                time.sleep(1)
        else:
            return None
    filt = ["-af", "aresample=44100,asetrate=44100*1.12,aresample=44100,atempo=0.95,highpass=f=300,lowpass=f=3400"] if variant == "phone" else []
    raw = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", mp3, *filt, "-ac", "1", "-ar", "16000", "-f", "f32le", "-"],
                         check=True, capture_output=True).stdout
    x = np.frombuffer(raw, dtype=np.float32).copy()
    if variant != "clean":
        snr = 15.0 if variant == "noise" else 25.0
        p = float(np.mean(x ** 2)) or 1e-9
        x = x + rng.normal(0, np.sqrt(p / 10 ** (snr / 10)), len(x)).astype(np.float32)
    return x


# --------------------------------------------------------------------------------------------------------- listeners
# A listener turns audio into pieces with their times, [(text, ms)], and says how its pieces and its reference split
# into words. Each is scored against the reference written the way it writes: Tilawa, Zipformer and w2v-bert against
# Tilawa's pronounced Quran reference (ref-v3.json), FastConformer against the written Uthmani text. Letters are
# compared on their consonants (ء for every hamza; alif, alif maqsura and vowel signs left out), words on the consonants
# of each word.
class Listener:
    bounds = True   # whether its output marks where words end

    def pieces(self, audio):
        raise NotImplementedError

    def words(self, pieces):
        """The heard words (strings), or None when it doesn't mark them."""
        return None

    def ref_words(self, s, ay):
        return [w for w in REF[(s, ay)].split("|") if w]


def consonants(text):
    out = []
    for c in text:
        if c in "\u0623\u0625\u0622\u0624\u0626\u0621":
            out.append("\u0621")
        elif c == "\u06ba":
            out.append("\u0646")
        elif c == "\u0629":
            out.append("\u0647")
        elif c in "\u0627\u0649\u0671\u0640":
            continue
        elif "\u0628" <= c <= "\u064a":
            out.append(c)
    return "".join(out)


class Tilawa(Listener):
    def __init__(self, spec, threads):
        import tilawa_listener as T
        model, manifest = spec.split(":", 1)
        self.lis = T.Listener(model, manifest, threads)

    def pieces(self, audio):
        ids = self.lis.logp(audio).argmax(1)
        out, prev = [], 0
        for f, i in enumerate(ids):
            if i != prev and i != 0:
                sym = LONG.get(self.lis.symbols[i], self.lis.symbols[i])
                if sym != "foreign":
                    out.append((sym, f * FRAME_MS))
            prev = i
        return out

    def words(self, pieces):
        return [w for w in "".join(p for p, _ in pieces).split("|") if w]


class W2vBert(Listener):
    """The w2v-bert teacher as a listener (no word marks)."""
    bounds = False

    def __init__(self, spec, vocab):
        import torch
        sys.path.insert(0, os.path.join(HERE, "..", "..", "training"))
        import teacher_w2vbert as W
        folder, _, way = spec.partition(":")
        self.vocab = vocab
        self.t = W.Teacher(folder, vocab, "cuda" if torch.cuda.is_available() else "cpu", way or "processor")

    def pieces(self, audio):
        ids = self.t.logp(audio).argmax(-1).tolist()
        out, prev = [], 0
        for f, i in enumerate(ids):
            if i != prev and i != 0:
                out.append((self.vocab[i], f * FRAME_MS))
            prev = i
        return out


class Zipformer(Listener):
    """Muno459/zipformer_p-quran (NPL-1.1): streaming CTC on phoneme units, run with sherpa-onnx as its card says."""

    def __init__(self, folder, threads):
        import sherpa_onnx
        units = json.load(open(os.path.join(folder, "phoneme_units.json"), encoding="utf-8"))
        if isinstance(units, dict) and not all(isinstance(v, int) for v in units.values()):
            units = units.get("units") or units.get("vocab") or units.get("tokens") or units
        if isinstance(units, dict):
            id2u = {int(i): u for u, i in units.items()}
        else:
            id2u = dict(enumerate(units))
        # Its card builds the model with blank = tok.get_piece_size(): the blank is one past the last unit (250 units,
        # blank 250), not 0. sherpa-onnx finds the blank by the name <blk>, so it is written there; a unit list that
        # already names a blank keeps it where it is.
        blanks = ("<blank>", "<blk>", "<b>", "<pad>", "<eps>")
        have = [i for i, u in id2u.items() if str(u) in blanks]
        if have:
            id2u[have[0]] = "<blk>"
        elif 0 not in id2u:
            id2u[0] = "<blk>"
        else:
            id2u[max(id2u) + 1] = "<blk>"
        tokens = os.path.join(folder, "tokens.txt")
        self.names = {}
        with open(tokens, "w", encoding="utf-8") as f:
            for i in range(max(id2u) + 1):
                u = str(id2u.get(i, "<unk%d>" % i))
                name = u.replace(" ", "") or "<sp>"
                self.names[name] = u
                f.write("%s %d\n" % (name, i))
        print("zipformer units (first 12):", [id2u.get(i) for i in range(12)], "of", len(id2u),
              "blank:", [i for i, u in id2u.items() if u == "<blk>"])
        onnx = sorted(x for x in os.listdir(folder) if x.endswith(".onnx"))
        model = os.path.join(folder, next((x for x in onnx if "int8" in x), onnx[0]))
        print("zipformer model:", os.path.basename(model))
        self.rec = sherpa_onnx.OnlineRecognizer.from_zipformer2_ctc(tokens=tokens, model=model, num_threads=threads,
                                                                   sample_rate=16000, feature_dim=80, decoding_method="greedy_search")
        self.bound = {n for n, u in self.names.items() if n in ("|", "\u2581", "<sp>", "_", "<space>") or not u.strip()}
        self.table = self._table(folder)

    @staticmethod
    def _table(folder):
        """Its own pronounced reference, per ayah, when quran_text2phoneme.json has one in a shape read here."""
        path = os.path.join(folder, "quran_text2phoneme.json")
        if not os.path.exists(path):
            return None
        raw = json.load(open(path, encoding="utf-8"))
        sample = list(raw.items())[:2] if isinstance(raw, dict) else raw[:2]
        print("zipformer reference table:", type(raw).__name__, len(raw), str(sample)[:300])
        out = {}
        # A table keyed by the ayah's text in everyday spelling (vowelled), not by its number: matched to the ayah through
        # the King Fahd Complex's everyday-spelling text of each ayah (hafsData_v18's aya_text_emlaey, kept beside
        # this script), both reduced to bare letters.
        if isinstance(raw, dict) and raw and not any(re.match(r"^\d+[:|_ -]\d+$", str(k)) for k in list(raw)[:20]):
            def bare(t):
                t = re.sub("[\u064B-\u065F\u0670\u06D6-\u06ED\u0640]", "", str(t))
                t = re.sub("[أإآٱ]", "ا", t).replace("ى", "ي").replace("ة", "ه").replace("ؤ", "و").replace("ئ", "ي")
                return re.sub(r"\s+", " ", t).strip()
            em = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "ayah_emlaey.json"), encoding="utf-8"))
            by_text = {}
            for ref, t in em.items():
                s, a = ref.split(":")
                by_text.setdefault(bare(t), []).append((int(s), int(a)))
            for k, v in raw.items():
                for ref in by_text.get(bare(k), []):
                    out[ref] = " ".join(v) if isinstance(v, list) else str(v)
            print("zipformer reference: %d ayahs read (by their text)" % len(out))
            return out or None
        items = raw.items() if isinstance(raw, dict) else enumerate(raw)
        for k, v in items:
            if isinstance(v, dict):
                key = (v.get("surah") or v.get("sura") or v.get("s"), v.get("ayah") or v.get("aya") or v.get("a"))
                val = v.get("phonemes") or v.get("phoneme") or v.get("p")
            else:
                m = re.match(r"^(\d+)[:|_ -](\d+)$", str(k))
                key = (int(m.group(1)), int(m.group(2))) if m else (None, None)
                val = v
            if key[0] is None or val is None:
                continue
            if isinstance(val, list):
                val = " ".join(val) if all(isinstance(x, str) and len(x) > 1 for x in val) else "".join(map(str, val))
            out[(int(key[0]), int(key[1]))] = str(val)
        print("zipformer reference: %d ayahs read" % len(out))
        return out or None

    def ref_words(self, s, ay):
        if self.table and (s, ay) in self.table:
            t = self.table[(s, ay)]
            return [w for w in re.split(r"[ |\u2581]+", t) if w]
        return Listener.ref_words(self, s, ay)

    def pieces(self, audio):
        st = self.rec.create_stream()
        st.accept_waveform(16000, np.asarray(audio, np.float32))
        st.accept_waveform(16000, np.zeros(16000, np.float32))
        st.input_finished()
        while self.rec.is_ready(st):
            self.rec.decode_stream(st)
        r = self.rec.get_result_all(st)
        return [("|" if t in self.bound else self.names.get(t, t), int(ts * 1000))
                for t, ts in zip(r.tokens, r.timestamps) if t != "<blk>"]

    def words(self, pieces):
        if not any(p == "|" for p, _ in pieces):
            return None
        return [w for w in "".join(p for p, _ in pieces).split("|") if w]


class FastConformer(Listener):
    """Muno459/fastconformer-quran (NPL-1.1, from NVIDIA's FastConformer, CC BY 4.0): offline CTC writing vowelled
    Arabic text, run with NeMo as its card says. Scored against the written Uthmani text."""

    def __init__(self, nemo):
        import torch
        from nemo.collections.asr.models import ASRModel
        self.m = ASRModel.restore_from(nemo, map_location="cuda" if torch.cuda.is_available() else "cpu").eval()
        self.torch = torch

    def pieces(self, audio):
        t = self.torch
        dev = next(self.m.parameters()).device
        x = t.as_tensor(np.asarray(audio, np.float32))[None].to(dev)
        with t.no_grad():
            out = self.m.forward(input_signal=x, input_signal_length=t.tensor([x.shape[1]], device=dev))
        lp = out[0][0]
        frame_ms = len(audio) / 16 / max(1, lp.shape[0])
        blank = lp.shape[-1] - 1
        ids = lp.argmax(-1).tolist()
        res, prev = [], blank
        for f, i in enumerate(ids):
            if i != prev and i != blank:
                piece = self.m.tokenizer.ids_to_tokens([i])[0]
                if piece.startswith("\u2581"):
                    res.append(("|", int(f * frame_ms)))
                    piece = piece[1:]
                if piece:
                    res.append((piece, int(f * frame_ms)))
            prev = i
        return res

    def words(self, pieces):
        return [w for w in "".join(p for p, _ in pieces).split("|") if w]

    def ref_words(self, s, ay):
        return TEXT[(s, ay)]


REF, TEXT = {}, {}


# ---------------------------------------------------------------------------------------------------------- scoring
def align(h, r):
    """Edit-distance alignment of h (heard symbols) to r (reference symbols): for each h index the r index it matched
    or replaced (None when inserted), and the distance."""
    n, m = len(h), len(r)
    d = np.zeros((n + 1, m + 1), np.int32)
    d[:, 0] = np.arange(n + 1)
    d[0, :] = np.arange(m + 1)
    for i in range(1, n + 1):
        hi = h[i - 1]
        row, prev = d[i], d[i - 1]
        for j in range(1, m + 1):
            row[j] = min(prev[j] + 1, row[j - 1] + 1, prev[j - 1] + (hi != r[j - 1]))
    at, i, j = [None] * n, n, m
    while i > 0 and j > 0:
        if d[i, j] == d[i - 1, j - 1] + (h[i - 1] != r[j - 1]):
            at[i - 1] = j - 1
            i, j = i - 1, j - 1
        elif d[i, j] == d[i - 1, j] + 1:
            i -= 1
        else:
            j -= 1
    return at, int(d[n, m])


def words_of(seq):
    return [w for w in "".join(seq).split("|") if w]


def word_edits(a, b):
    d = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        prev, d[0] = d[0], i
        for j, cb in enumerate(b, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (ca != cb))
    return d[len(b)]


def eval_set(apps, vocab, quran, clips, items, title, threads):
    """Runs eval.py on the clips in [clips] ([items]: file, surah, ayah) and returns {app: right %}."""
    with open(os.path.join(clips, "list.txt"), "w") as f:
        for name, s, a in items:
            f.write("%s %d %d\n" % (name, s, a))
    rep = os.path.join(clips, "eval.txt")
    subprocess.run([sys.executable, os.path.join(HERE, "eval.py"), "--title", title, "--models", *apps, "--vocab", vocab,
                    "--quran", quran, "--clips", clips, "--list", os.path.join(clips, "list.txt"), "--threads", str(threads),
                    "--out", rep], check=True, stdout=subprocess.DEVNULL)
    out, on = {}, False
    for line in open(rep, encoding="utf-8"):
        if line.startswith("SUMMARY"):
            on = True
        m = ROW.match(line) if on else None
        if m:
            out[m.group(1)] = (float(m.group(3)), float(m.group(2)))
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--variant", choices=["clean", "noise", "phone"], default="clean")
    ap.add_argument("--ref", required=True)
    ap.add_argument("--quran", required=True)
    ap.add_argument("--vocab", required=True)
    ap.add_argument("--app", action="append", required=True, help="name=model.onnx, fed as the app feeds HisnLabs")
    ap.add_argument("--listener", action="append", required=True, help="tilawa-NAME=model.onnx:manifest.json or w2vbert=FOLDER[:way]")
    ap.add_argument("--work", required=True)
    ap.add_argument("--threads", type=int, default=4)
    ap.add_argument("--out", required=True)
    a = ap.parse_args()
    lines = []

    def out(s):
        print(s, flush=True)
        lines.append(s)
        open(a.out, "w", encoding="utf-8").write("\n".join(lines) + "\n")

    REF.update({(x["s"], x["a"]): x["p"] for x in json.load(open(a.ref, encoding="utf-8"))["ayahs"]})
    vocab = json.load(open(a.vocab, encoding="utf-8"))["vocab"]
    order, n = {}, 0
    for line in open(a.quran, encoding="utf-8"):
        p = line.rstrip("\n").split("|", 2)
        if len(p) == 3:
            n += 1
            order[(int(p[0]), int(p[1]))] = n
            TEXT[(int(p[0]), int(p[1]))] = p[2].split()
    os.makedirs(a.work, exist_ok=True)
    rng = np.random.default_rng(7)
    # Passages: the ayahs of each reciter one after another, with the true boundaries
    passages = []
    for who in RECITERS:
        for s, first, last in PASSAGES:
            parts = []
            for ay in range(first, last + 1):
                x = ayah_audio(who, order[(s, ay)], a.variant, rng)
                if x is None:
                    parts = None
                    break
                parts.append(((s, ay), x))
            if parts:
                passages.append((who, parts))
    n_ayahs = sum(len(p) for _, p in passages)
    out("%s: %d passages, %d ayahs, %.1f minutes, 6 reciters" % (a.variant, len(passages), n_ayahs,
                                                                sum(len(x) for _, p in passages for _, x in p) / RATE / 60))
    listeners = {}
    for spec in a.listener:
        name, path = spec.split("=", 1)
        try:
            if name.startswith("w2vbert"):
                listeners[name] = W2vBert(path, vocab)
            elif name.startswith("zipformer"):
                listeners[name] = Zipformer(path, a.threads)
            elif name.startswith("fastconformer"):
                listeners[name] = FastConformer(path)
            else:
                listeners[name] = Tilawa(path, a.threads)
        except Exception as e:  # noqa: BLE001 - the others are still tested
            out("%-14s could not be loaded: %s: %s" % (name, type(e).__name__, str(e)[:300]))
    windows = {"perfect": {}}
    iso_dir = os.path.join(a.work, "isolated")
    os.makedirs(iso_dir, exist_ok=True)
    iso_items = []
    for who, parts in passages:
        pos = 0
        for (s, ay), x in parts:
            windows["perfect"][(who, s, ay)] = (pos * 1000 // RATE, (pos + len(x)) * 1000 // RATE)
            pos += len(x)
            name = "%s-%d_%d.f32" % (who, s, ay)
            x.tofile(os.path.join(iso_dir, name))
            iso_items.append((name, s, ay))
    for lname, lis in listeners.items():
        # Its own errors on the single ayahs, against the reference written its way (not for w2v-bert, which writes
        # doubled letters and no word ends)
        le = ln = we = wn = 0
        words_ok = True
        t0 = time.time()
        for who, parts in passages:
            for (s, ay), x in parts:
                try:
                    got = lis.pieces(x)
                except Exception as e:  # noqa: BLE001 - noted, the clip counts as all wrong
                    out("%-14s error on %s %d:%d: %s" % (lname, who, s, ay, e))
                    got = []
                if not lis.bounds:
                    continue
                rw = [consonants(w) for w in lis.ref_words(s, ay)]
                hc = consonants("".join(p for p, _ in got if p != "|"))
                le += align(list(hc), list("".join(rw)))[1]
                ln += len("".join(rw))
                hw = lis.words(got)
                if hw is None:
                    words_ok = False
                else:
                    we += word_edits([consonants(w) for w in hw if consonants(w)], [w for w in rw if w])
                    wn += len([w for w in rw if w])
        speed = (time.time() - t0) / (sum(len(x) for _, p in passages for _, x in p) / RATE)
        against = "the written text" if isinstance(lis, FastConformer) else "Tilawa's pronounced reference" if not (
            isinstance(lis, Zipformer) and lis.table) else "its own pronounced reference"
        if lis.bounds:
            out("%-14s single ayahs: %.1f%% of letters wrong%s, against %s (%.3f s per s of audio)"
                % (lname, 100 * le / max(1, ln), (", %.1f%% of words wrong" % (100 * we / max(1, wn))) if words_ok else "",
                   against, speed))
        # Its timing of the ayahs in the passages, from its letters matched to the reference's
        found = {}
        for who, parts in passages:
            audio = np.concatenate([x for _, x in parts])
            try:
                got = lis.pieces(audio)
            except Exception as e:  # noqa: BLE001
                out("%-14s error on a passage of %s: %s" % (lname, who, e))
                continue
            heard = [(c, t) for p, t in got if p != "|" for c in consonants(p)]
            r, owner = [], []
            for (s, ay), _ in parts:
                syms = list(consonants("".join(lis.ref_words(s, ay)) if lis.bounds else REF[(s, ay)]))
                r += syms
                owner += [(s, ay)] * len(syms)
            at, _ = align([c for c, _ in heard], r)
            for k, j in enumerate(at):
                if j is None:
                    continue
                key = (who,) + owner[j]
                t = heard[k][1]
                lo, hi = found.get(key, (t, t))
                found[key] = (min(lo, t), max(hi, t + FRAME_MS))
        windows[lname] = found
        errs_s = [found[k][0] - v[0] for k, v in windows["perfect"].items() if k in found]
        errs_e = [found[k][1] - v[1] for k, v in windows["perfect"].items() if k in found]
        out("%-14s ayah timing: %d of %d ayahs found; start off by %d ms (median), %d ms (9 in 10); end off by %d ms "
            "(median), %d ms (9 in 10), against the recordings' edges (their silences included)"
            % (lname, len(found), n_ayahs, np.median(np.abs(errs_s)) if errs_s else -1,
               np.percentile(np.abs(errs_s), 90) if errs_s else -1, np.median(np.abs(errs_e)) if errs_e else -1,
               np.percentile(np.abs(errs_e), 90) if errs_e else -1))
    # The harakat check on each listener's windows
    res = {"isolated": eval_set(a.app, a.vocab, a.quran, iso_dir, iso_items, a.variant + " isolated:", a.threads)}
    for lname, found in windows.items():
        d = os.path.join(a.work, "win-" + lname)
        os.makedirs(d, exist_ok=True)
        items = []
        for who, parts in passages:
            audio = np.concatenate([x for _, x in parts])
            for (s, ay), _ in parts:
                if (who, s, ay) not in found:
                    continue
                st, en = found[(who, s, ay)]
                lo = max(0, (st - LEAD_MS) * RATE // 1000)
                hi = min(len(audio), (en + TAIL_MS) * RATE // 1000)
                name = "%s-%d_%d.f32" % (who, s, ay)
                audio[lo:hi].tofile(os.path.join(d, name))
                items.append((name, s, ay))
        res[lname] = eval_set(a.app, a.vocab, a.quran, d, items, "%s %s:" % (a.variant, lname), a.threads)
        res[lname]["_found"] = len(items)
    out("")
    out("HARAKAT %s: words confirmed correct (right %%) and correct words wrongly flagged (false %%), by whose timing" % a.variant)
    apps = [s.split("=", 1)[0] for s in a.app]
    for key, r in res.items():
        found = r.get("_found", n_ayahs)
        out("%-14s %s | ayahs checked %d of %d" % (key, " | ".join("%s right %5.1f%% false %4.1f%%" % (ap_, *r.get(ap_, (0, 0)))
                                                                   for ap_ in apps), found, n_ayahs))


if __name__ == "__main__":
    main()
