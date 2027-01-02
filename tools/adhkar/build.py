"""Builds app/src/main/assets/adhkar/adhkar.json, Itqan's adhkar, from two open copies of Hisn al-Muslim.

Text with full tashkeel and repeat counts: azkar-db by osamayy (github.com/osamayy/azkar-db, azkar.json), which its
README puts in the public domain ("بدون رخصة استخدام، يحق لك فعل ما تريد بها مجانا"). References (takhrij): the book's
own footnotes, from rn0x/hisn_almuslim_json (hisn_almuslim.json). Only chapters of Hisn al-Muslim are kept, plus the
Quranic ruqyah; morning and evening follow the book's chapter exactly (items the database adds are left out).

The Quran in the adhkar is then put right from the app's own Hafs text (quran-corrections.tsv, checked by quran.py), and
the spaces missing around the numbers and after the stops of the references are put in (spaced). Last come the slips of
typing in the rest of the text, each with its source (text-corrections.tsv).

    python3 tools/adhkar/build.py azkar.json hisn_almuslim.json app/src/main/assets/adhkar/adhkar.json
"""
import difflib
import json
import os
import re
import sys

az_path, hisn_path, out_path = sys.argv[1:4]
rows = json.load(open(az_path, encoding="utf-8"))["rows"]
hisn = json.load(open(hisn_path, encoding="utf-8"))

BOOK = re.compile(r"(أخرجه|رواه|البخاري|مسلم|أبو داود|أبي داود|الترمذي|ترمذي|النسائي|نسائي|ابن ماجه|ابن ماجة|أحمد|الحاكم|"
                  r"ابن السني|الطبراني|الموطأ|مالك|الدارمي|البيهقي|ابن حبان|ابن خزيمة|الأدب المفرد|عبد الرزاق|ابن أبي شيبة|"
                  r"أهل السنن|أصحاب السنن|الدار قطني|قطني|انظر)")


def norm(s):
    s = re.sub(r"[ً-ْٰـ]", "", s)
    s = re.sub(r"[^ء-ي]", "", s)
    return s.replace("أ", "ا").replace("إ", "ا").replace("آ", "ا").replace("ة", "ه").replace("ى", "ي")


def clean(s):
    s = s.replace("ـ", "").replace("‌", "").replace("\r", "")
    s = s.replace("((", "«").replace("))", "»")
    s = re.sub(r"[ \t]+", " ", s)
    s = re.sub(r" ?\n ?", "\n", s)
    s = re.sub(r" ([،,.:؛])", r"\1", s)
    s = re.sub(r"([(«﴿\[]) +", r"\1", s)
    s = re.sub(r" +([)»﴾\]])", r"\1", s)
    return s.strip()


def as_list(x):
    return x if isinstance(x, list) else [x]


def takhrij(note):
    """Splits a footnote into its virtue (what comes before the first source named) and its reference."""
    note = clean(note)
    for bad, good in FIX.items():
        note = note.replace(bad, good)
    m = re.search(r"أخرجه|رواه", note) or BOOK.search(note)
    if not m:
        return "", note
    head, ref = note[: m.start()].strip(" .،,"), note[m.start():].strip(" .،,")
    if ref.startswith("انظر"):
        ref = ref
    if len(head) < 40 or re.search(r"\.\.+ ?الحديث", head):
        return "", note.strip(" .،,") if len(head) < 40 else ref
    for bad, good in FIX.items():
        head = head.replace(bad, good)
    return head, ref


# Typing slips in the source's copy of the footnotes, checked against the printed book.
FIX = {"من المؤمن الضعف": "من المؤمن الضعيف", "وأبو موقوف": "وأبو داود موقوفاً"}


def footnotes(chapter):
    return [f for f in as_list(hisn[chapter]["footnote"]) if BOOK.search(f)]


cats = []
for r in rows:
    if r[0] not in cats:
        cats.append(r[0])
by_cat = {c: [r for r in rows if r[0] == c] for c in cats}
hk = list(hisn)


def hisn_chapter(c):
    m = difflib.get_close_matches(norm(c), [norm(k) for k in hk], 1, 0.6)
    return hk[[norm(k) for k in hk].index(m[0])] if m else None


ME = "أذكار الصباح والمساء"
F = footnotes(ME)  # the 35 notes of the morning and evening chapter, by position in the book's list


def me(i):
    return takhrij(as_list(hisn[ME]["footnote"])[i])


# Morning and evening: (row index in the database's chapter, footnote index in the book, count or None to keep).
MORNING = [(0, 1, 1), (1, 2, 3), (2, 2, 3), (3, 2, 3), (4, 5, 1), (5, 9, 1), (7, 11, 4), (8, 13, 1), (14, 14, 3),
           (15, 14, 3), (9, 15, 7), (16, 16, 1), (19, 17, 1), (10, 18, 3), (6, 19, 3), (17, 20, 1), (11, 7, 1),
           (18, 23, 1), (12, 25, 1), (13, 30, 3), (26, 31, 1), (29, 26, 100), (28, 29, 100), (30, 32, 100),
           (21, 34, 10)]
EVENING = [(0, 1, 1), (2, 2, 3), (3, 2, 3), (4, 2, 3), (5, 5, 1), (6, 9, 1), (8, 11, 4), (9, 13, 1), (15, 14, 3),
           (16, 14, 3), (10, 15, 7), (17, 16, 1), (20, 17, 1), (11, 18, 3), (7, 19, 3), (18, 20, 1), (12, 7, 1),
           (19, 23, 1), (13, 25, 1), (21, 33, 3), (29, 26, 100), (27, (27, 28), 10), (22, 34, 10)]
# The last two ayahs of Al-Baqarah: the book gives them for the night (sleep chapter), so they also suit the evening.
BAQARAH_END = (1, "البخاري مع الفتح 9/94، ومسلم 1/554، والآيتان من سورة البقرة 285–286", "من قرأ بالآيتين من آخر سورة البقرة في ليلة كفتاه.")

# Chapters whose database rows don't line up one to one with the book's footnotes: row index -> footnote list.
OVERRIDE = {
    "دعاء لبس الثوب الجديد": ("دعاء لبس الثوب الجديد", "الدعاء لمن لبس ثوباً جديداً", [("دعاء لبس الثوب الجديد", 0), ("الدعاء لمن لبس ثوباً جديداً", 1), ("الدعاء لمن لبس ثوباً جديداً", 0)]),
    "دعاء الذهاب إلى المسجد": ([("دعاء الذهاب إلى المسجد", 0)]),
    "دعاء دخول المسجد": ([("دعاء دخول المسجد", 0), ("دعاء دخول المسجد", 1), ("دعاء دخول المسجد", 2), ("دعاء دخول المسجد", 3)],),
    "أذكار الآذان": ([("أذكار الأذان", 0)], [("أذكار الأذان", 1), ("أذكار الأذان", 2)], [("أذكار الأذان", 3)], [("أذكار الأذان", 4)], [("أذكار الأذان", 5)]),
    "ما يفعل من رأى الرؤيا أو الحلم في النوم": ([("ما يفعل من رأى الرؤيا أو الحلم", 0), ("ما يفعل من رأى الرؤيا أو الحلم", 1)], [("ما يفعل من رأى الرؤيا أو الحلم", 4)]),
    "دعاء لقاء العدو و ذي السلطان": ([("دعاء لقاء العدو وذي السلطان", 0)], [("دعاء لقاء العدو وذي السلطان", 1)], [("دعاء لقاء العدو وذي السلطان", 2)], [("دعاء من خاف ظلم السلطان", 0)], [("دعاء من خاف ظلم السلطان", 1)]),
    "دعاء من أصابه وسوسة في الإيمان": ([("دعاء من أصابه شك في الإيمان", 0)], [("دعاء من أصابه شك في الإيمان", 2)], [("دعاء من أصابه شك في الإيمان", 3)]),
    "دعاء الركوب": ([("دعاء ركوب الدابة", 0)],),
    "التعريض بالدعاء لطلب الطعام أو الشراب": ([("الدعاء لمن سقاه أو إذا أراد ذلك", 0)],),
    "كفارة اﻟﻤﺠلس": ([("كفارة المجلس ومايختم به المجالس", 0)],),
}
# The first form of the new-clothes override is unusual; normalise it to the per-row form.
OVERRIDE["دعاء لبس الثوب الجديد"] = ([("دعاء لبس الثوب الجديد", 0)], [("الدعاء لمن لبس ثوباً جديداً", 1)], [("الدعاء لمن لبس ثوباً جديداً", 0)])
OVERRIDE["دعاء الذهاب إلى المسجد"] = ([("دعاء الذهاب إلى المسجد", 0), ("دعاء الذهاب إلى المسجد", 1), ("دعاء الذهاب إلى المسجد", 2)],)
OVERRIDE["دعاء دخول المسجد"] = ([("دعاء دخول المسجد", i) for i in range(4)],)
OVERRIDE["دعاء صلاة الاستخارة"] = ([("دعاء صلاة الاستخارة", 0)],)
OVERRIDE["الدعاء حينما يقع ما لا يرضاه أو غلب على أمره"] = ([("الدعاء حينما يقع ما لا يرضاه أو غلب على أمره", 0), ("الدعاء حينما يقع ما لا يرضاه أو غلب على أمره", 1)],)
OVERRIDE["الدعاء للفرط في الصلاة عليه"] = ([("الدعاء للفرط في الصلاة عليه", 0), ("الدعاء للفرط في الصلاة عليه", 1)], [("الدعاء للفرط في الصلاة عليه", 2)])
OVERRIDE["ما يعصم الله به من الدجال"] = ([("ما يعصم به من الدجال", 0)],)

QURAN_RUQYAH = ["سورة الفاتحة", "سورة البقرة 1–5", "سورة البقرة 255 (آية الكرسي)", "سورة البقرة 284–286",
                "سورة الكافرون", "سورة الإخلاص", "سورة الفلق", "سورة الناس"]
OWN_REF = {"من تعار من الليل": ["البخاري (1154)"]}
DROP = {"الرقية الشرعية من السنة النبوية", "أماكن وأوقات إجابة الدعاء "}

GROUPS = [
    ("morning_evening", "أذكار الصباح والمساء", "Morning and evening"),
    ("sleep", "النوم والاستيقاظ", "Sleep and waking"),
    ("prayer", "الطهارة والمسجد والصلاة", "Purity, mosque and prayer"),
    ("daily", "اليوم والبيت", "Daily life and home"),
    ("food", "الطعام والصيام", "Food and fasting"),
    ("travel", "السفر", "Travel"),
    ("hardship", "الهم والكرب والشدائد", "Worry, distress and hardship"),
    ("illness", "المرض والموت", "Illness and death"),
    ("nature", "المطر والريح والهلال", "Rain, wind and the new moon"),
    ("people", "مع الناس", "With others"),
    ("hajj", "الحج والعمرة", "Hajj and umrah"),
    ("dhikr", "التسبيح والاستغفار والصلاة على النبي", "Tasbih, istighfar and salawat"),
    ("ruqyah", "الرقية من القرآن", "Ruqyah from the Quran"),
]
GROUP_OF = {
    "أذكار الصباح": "morning_evening", "أذكار المساء": "morning_evening",
    "أذكار الاستيقاظ من النوم": "sleep", "أذكار النوم": "sleep", "الدعاء إذا تقلب في الليل": "sleep",
    "دعاء الفزع في النوم و من بلي بالوحشة": "sleep", "ما يفعل من رأى الرؤيا أو الحلم في النوم": "sleep", "من تعار من الليل": "sleep",
    "الذكر قبل الوضوء": "prayer", "الذكر بعد الفراغ من الوضوء": "prayer", "دعاء الذهاب إلى المسجد": "prayer",
    "دعاء دخول المسجد": "prayer", "دعاء الخروج من المسجد": "prayer", "أذكار الآذان": "prayer", "دعاء الاستفتاح": "prayer",
    "دعاء الركوع": "prayer", "دعاء الرفع من الركوع": "prayer", "دعاء السجود": "prayer", "دعاء الجلسة بين السجدتين": "prayer",
    "دعاء سجود التلاوة": "prayer", "التشهد": "prayer", "الصلاة على النبي بعد التشهد": "prayer",
    "الدعاء بعد التشهد الأخير قبل السلام": "prayer", "الأذكار بعد السلام من الصلاة": "prayer", "دعاء صلاة الاستخارة": "prayer",
    "دعاء قنوت الوتر": "prayer", "الذكر عقب السلام من الوتر": "prayer", "دعاء الوسوسة في الصلاة و القراءة": "prayer",
    "دعاء لبس الثوب": "daily", "دعاء لبس الثوب الجديد": "daily", "ما يقول إذا وضع الثوب": "daily", "دعاء دخول الخلاء": "daily",
    "دعاء الخروج من الخلاء": "daily", "الذكر عند الخروج من المنزل": "daily", "الذكر عند دخول المنزل": "daily",
    "دعاء دخول السوق": "daily", "دعاء العطاس": "daily", "دعاء الغضب": "daily", "ما يقال في اﻟﻤﺠلس": "daily",
    "كفارة اﻟﻤﺠلس": "daily", "الدعاء قبل إتيان الزوجة": "daily", "دعاء المتزوج و شراء الدابة": "daily",
    "ما يقول عند الذبح أو النحر": "daily", "دعاء نباح الكلب بالليل": "daily", "الدعاء عند سماع صياح الديك ونهيق الحمار": "daily",
    "دعاء التعجب والأمر السار": "daily", "ما يفعل من أتاه أمر يسره": "daily", "ما يقول من أتاه أمر يسره أو يكرهه": "daily",
    "دعاء كراهية الطيرة": "daily", "من أنواع الخير والآداب الجامعة": "daily", "ﺗﻬنئة المولود له وجوابه": "daily",
    "ما يعوذ به الأولاد": "daily", "دعاء من خشي أن يصيب شيئا بعينه": "daily",
    "الدعاء عند إفطار الصائم": "food", "الدعاء قبل الطعام": "food", "الدعاء عند الفراغ من الطعام": "food",
    "دعاء الضيف لصاحب الطعام": "food", "التعريض بالدعاء لطلب الطعام أو الشراب": "food", "الدعاء إذا أفطر عند أهل بيت": "food",
    "دعاء الصائم إذا حضر الطعام ولم يفطر": "food", "ما يقول الصائم إذا سابه أحد": "food", "الدعاء عند رؤية باكورة الثمر": "food",
    "دعاء الركوب": "travel", "دعاء السفر": "travel", "دعاء دخول القرية أو البلدة": "travel", "الدعاء إذا تعس المركوب": "travel",
    "دعاء المسافر للمقيم": "travel", "دعاء المقيم للمسافر": "travel", "التكبير و التسبيح في سير السفر": "travel",
    "دعاء المسافر إذا أسحر": "travel", "الدعاء إذا نزل مترلا في سفر أو غيره": "travel", "ذكر الرجوع من السفر": "travel",
    "دعاء الهم والحزن": "hardship", "دعاء الكرب": "hardship", "دعاء لقاء العدو و ذي السلطان": "hardship",
    "الدعاء على العدو": "hardship", "ما يقول من خاف قوما": "hardship", "دعاء من أصابه وسوسة في الإيمان": "hardship",
    "دعاء قضاء الدين": "hardship", "دعاء من استصعب عليه أمر": "hardship", "ما يقول ويفعل من أذنب ذنبا": "hardship",
    "دعاء طرد الشيطان و وساوسه": "hardship", "الدعاء حينما يقع ما لا يرضاه أو غلب على أمره": "hardship",
    "دعاء من أصيب بمصيبة": "hardship", "ما يقال عند الفزع": "hardship", "ما يقول لرد كيد مردة الشياطين": "hardship",
    "ما يعصم الله به من الدجال": "hardship", "دعاء الخوف من الشرك": "hardship",
    "الدعاء للمريض في عيادته": "illness", "فضل عيادة المريض": "illness", "دعاء المريض الذي يئس من حياته": "illness",
    "تلقين المحتضر": "illness", "الدعاء عند إغماض الميت": "illness", "الدعاء للميت في الصلاة عليه": "illness",
    "الدعاء للفرط في الصلاة عليه": "illness", "دعاء التعزية": "illness", "الدعاء عند إدخال الميت القبر": "illness",
    "الدعاء بعد دفن الميت": "illness", "دعاء زيارة القبور": "illness", "ما يقول من أحس وجعا في جسده": "illness",
    "دعاء من رأى مبتلى": "illness",
    "دعاء الريح": "nature", "دعاء الرعد": "nature", "من أدعية الاستسقاء": "nature", "الدعاء إذا نزل المطر": "nature",
    "الذكر بعد نزول المطر": "nature", "من أدعية الاستصحاء": "nature", "دعاء رؤية الهلال": "nature",
    "ما يقال للكافر إذا عطس فحمد الله": "people", "الدعاء للمتزوج": "people", "الدعاء لمن قال غفر الله لك": "people",
    "الدعاء لمن صنع إليك معروفا": "people", "الدعاء لمن قال إني أحبك في الله": "people", "الدعاء لمن عرض عليك ماله": "people",
    "الدعاء لمن أقرض عند القضاء": "people", "الدعاء لمن قال بارك الله فيك": "people", "إفشاء السلام": "people",
    "كيف يرد السلام على الكافر إذا سلم": "people", "الدعاء لمن سببته": "people", "ما يقول المسلم إذا مدح المسلم": "people",
    "ما يقول المسلم إذا زكي": "people",
    "كيف يلبي المحرم في الحج أو العمرة ؟": "hajj", "التكبير إذا أتى الركن الأسود": "hajj",
    "الدعاء بين الركن اليماني والحجر الأسود": "hajj", "دعاء الوقوف على الصفا والمروة": "hajj", "الدعاء يوم عرفة": "hajj",
    "الذكر عند المشعر الحرام": "hajj", "التكبير عند رمي الجمار مع كل حصاة": "hajj",
    "الاستغفار و التوبة": "dhikr", "التسبيح، التحميد، التهليل، التكبير": "dhikr", "كيف كان النبي يسبح؟": "dhikr",
    "فضل الصلاة على النبي صلى الله عليه و سلم": "dhikr",
    "الرقية الشرعية من القرآن الكريم": "ruqyah",
}
IDS = {"أذكار الصباح": "morning", "أذكار المساء": "evening", "أذكار النوم": "sleep", "أذكار الاستيقاظ من النوم": "waking",
       "الأذكار بعد السلام من الصلاة": "after_prayer", "أذكار الآذان": "adhan"}


VFIX = {"يمسى": "يمسي", "شىء": "شيء", "والأخرة": "والآخرة", "صلى على حين": "صلى عليّ حين",
        "ادركته شفاعتى": "أدركته شفاعتي", "ولم يأتي": "ولم يأت", "إلا احد": "إلا أحد"}


def fix_virtue(v):
    v = re.sub(r"\s+و$", "", clean(v)).strip()
    if not v or v.endswith(":") or BOOK.match(v) or BOOK.search(v[:15]) or v.startswith("كان عبد الله"):
        return ""
    if v.startswith("مائة حسنة"):
        v = "كُتبت له " + v
    for bad, good in VFIX.items():
        v = v.replace(bad, good)
    return v


# A typo in the open copy's vowels: "على كل شيءٍ قديرٌ" (genitive after على, then the predicate), as the same
# words read in every other dhikr of the book.
TFIX = {"شَيْءِ قَدِيرِ": "شَيْءٍ قَدِيرٌ"}


def item(row, ref, virtue="", count=None):
    c = count if count is not None else (row[3] or 1)
    v = fix_virtue(row[2] or "") or fix_virtue(virtue)
    text = clean(row[1])
    for bad, good in TFIX.items():
        text = text.replace(bad, good)
    return {"text": text, "count": int(c), "virtue": clean(v), "ref": clean(ref)}


def ref_of(pairs):
    vs, rs = [], []
    for chap, i in pairs:
        key = chap if chap in hisn else hisn_chapter(chap)
        v, r = takhrij(as_list(hisn[key]["footnote"])[i])
        if v and v not in vs:
            vs.append(v)
        if r not in rs:
            rs.append(r)
    return "؛ ".join(vs), "؛ ".join(rs)


def spaced(ref):
    """The spaces the copy of the footnotes lost: "562وصححه", "الترمذي3/ 142", "4/321،وصحح". Nothing else changes."""
    ref = re.sub(r"(\d)(?=[ء-ي])", r"\1 ", ref)
    ref = re.sub(r"(?<=[ء-ي])(?<!ص)(?<! و)(?=\d)", " ", ref)
    return re.sub(r"([،؛:.])(?=[ء-ي«])|([،؛:])(?=\d)", lambda m: m.group() + " ", ref)


def table(name):
    return [l.rstrip("\n").split("\t") for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)), name), encoding="utf-8")
            if l.strip() and not l.startswith("#")]


def by_place(groups):
    return {(c["id"], i): x for g in groups for c in g["categories"] for i, x in enumerate(c["items"])}


def correct_quran(groups):
    texts, rows = by_place(groups), table("quran-corrections.tsv")
    for chapter, i, ayah, at, before, after, _ in reversed(rows):   # from the end, so that the places still hold
        x, at = texts[(chapter, int(i))], int(at)
        if x["text"][at:at + len(before)] != before:
            sys.exit(f"{chapter} {i}: {before} ({ayah}) isn't at {at} any more")
        x["text"] = x["text"][:at] + after + x["text"][at + len(before):]


def correct_text(groups):
    texts = by_place(groups)
    for chapter, i, field, before, after, _ in table("text-corrections.tsv"):
        x = texts[(chapter, int(i))]
        if before not in x[field]:
            sys.exit(f"{chapter} {i}: {before} isn't there any more")
        x[field] = x[field].replace(before, after)


out_cats = []
problems = []
for n, c in enumerate(cats):
    if c in DROP:
        continue
    rs = by_cat[c]
    items = []
    if c in ("أذكار الصباح", "أذكار المساء"):
        plan = MORNING if c == "أذكار الصباح" else EVENING
        for row_i, fi, count in plan:
            fis = fi if isinstance(fi, tuple) else (fi,)
            vs, refs = [], []
            for f in fis:
                v, r = me(f)
                if v:
                    vs.append(v)
                refs.append(r)
            items.append(item(rs[row_i], "؛ ".join(refs), "؛ ".join(vs), count))
            if c == "أذكار المساء" and row_i == 0:
                items.append(item(rs[BAQARAH_END[0]], BAQARAH_END[1], BAQARAH_END[2], 1))
    elif c in OVERRIDE:
        for row, pairs in zip(rs, OVERRIDE[c]):
            v, r = ref_of(pairs)
            items.append(item(row, r, v))
            if "-v" in sys.argv:
                print(c, "|", clean(row[1])[:40], "| V:", v[:60], "| R:", r)
    elif c == "الرقية الشرعية من القرآن الكريم":
        for row, r in zip(rs, QURAN_RUQYAH):
            items.append(item(row, r))
    elif c in OWN_REF:
        for row, r in zip(rs, OWN_REF[c]):
            items.append(item(row, r))
    else:
        hc = hisn_chapter(c)
        fn = footnotes(hc) if hc else []
        if not hc or len(fn) != len(rs):
            problems.append(f"{c}: {len(rs)} rows, {len(fn)} notes")
            continue
        for row, f in zip(rs, fn):
            v, r = takhrij(f)
            items.append(item(row, r, v))
    if c not in GROUP_OF:
        problems.append(f"{c}: no group")
        continue
    out_cats.append({"id": IDS.get(c, f"c{n}"), "group": GROUP_OF[c], "title": clean(c).replace("ﺗﻬ", "ته").replace("اﻟﻤﺠ", "المج").replace("مترلا", "منزلا"), "items": items})

if problems:
    print("PROBLEMS:\n" + "\n".join(problems))
    sys.exit(1)
groups = [{"id": g, "title": t, "titleEn": e, "categories": [c for c in out_cats if c["group"] == g]} for g, t, e in GROUPS]
for g in groups:
    for c in g["categories"]:
        del c["group"]
        for x in c["items"]:
            x["ref"] = spaced(x["ref"])
correct_quran(groups)
correct_text(groups)
json.dump({"source": "حصن المسلم من أذكار الكتاب والسنة، سعيد بن علي بن وهف القحطاني", "groups": groups},
          open(out_path, "w", encoding="utf-8"), ensure_ascii=False, indent=0)
n_items = sum(len(c["items"]) for g in groups for c in g["categories"])
print(f"{sum(len(g['categories']) for g in groups)} chapters, {n_items} adhkar; without a reference: "
      f"{sum(1 for g in groups for c in g['categories'] for i in c['items'] if not i['ref'])}")
