package com.hazem.itqan.ui

/*
 * Every source of the app's texts, data and models, with its licence, in one place: the page "About, sources and
 * licences". No other screen names a source or a licence. The English licence notices (CREDITS) follow the list there.
 */

internal class SourceItem(val titleAr: String, val bodyAr: String, val titleEn: String, val bodyEn: String, val url: String? = null)

/** The riwayat Mushafs' source, listed only while they are in the app ([com.hazem.itqan.mushaf.RiwayatData.IN_APP]). */
private val RIWAYAT_SOURCE = SourceItem(
        "مصاحف الروايات",
        "مصاحف مجمع الملك فهد لطباعة المصحف الشريف بروايات شعبة عن عاصم، وورش وقالون عن نافع، والبزي وقنبل عن ابن كثير، والدوري والسوسي عن أبي عمرو: نصها وخطوطها من ملفات المجمع وبياناته للمطورين، حقوقها للمجمع، وهي مجانية لا يجوز تعديلها ولا بيعها. نقل إتقان النص كما هو إلى صفحات من ١٥ سطرًا، وتبدأ كل آية في الصفحة والسطر اللذين تذكرهما بيانات المجمع. والكلمات الملوّنة هي ما يختلف فيه نص مصحف الرواية عن نص مصحف حفص للمجمع (الإصدار ٢٢ بخطه)، كلمة كلمة، بعد استبعاد ما هو اختلاف في طريقة الضبط وحدها لا في القراءة؛ وقواعد ذلك مكتوبة في ملف RIWAYAT-DIFF.md في المستودع. وألوانها على مفتاح الشيخ أحمد عيسى المعصراوي في كتابه «الكامل المفصل في القراءات الأربعة عشر بهامش مصحف القراءات التعليمي بالترميز اللوني» (ص ٤ و٥): الأحمر للأصول والفرش، والأزرق للنقل والسكت، والأخضر للتقليل والإمالة، والبمبي للإبدال، والبنفسجي للإدغام الصغير والكبير؛ ونوع كل كلمة مأخوذ من علامات الضبط في مصحف المجمع للرواية كما شرحها المجمع في آخر مصاحفه. والرمادي لما يخالف حفصًا في صلة الميم أو المد وحدهما، وهو من إتقان لا من الكتاب، لأن الكتاب لا يلوّن ذلك. وقواعد الفرز في riwayat/v4/legend في المستودع. وتُحفظ نسخة كاملة من الملفات في مستودع إتقان.",
        "Riwayat Mushafs",
        "The King Fahd Complex Mushafs in the riwayat of Shu'ba from 'Asim, Warsh and Qalun from Nafi', al-Bazzi and Qunbul from Ibn Kathir, and al-Duri and al-Susi from Abu 'Amr: text and fonts from the Complex's own files and developer data, © KFGQPC, free, and not to be changed or sold. Itqan sets the text unchanged in pages of 15 lines; each ayah starts on the page and line the Complex's data gives. The coloured words are those where the riwaya Mushaf's text differs from the Complex's Hafs Mushaf (version 22, shown in its font), word by word, leaving out differences that are only in how the two Mushafs mark the same reading; the rules are in RIWAYAT-DIFF.md in the repository. The colours follow the key of Shaykh Ahmad Isa al-Ma'sarawi in his al-Kamil al-Mufassal fi al-Qira'at al-Arba'at 'Ashar, printed around the colour-coded teaching Mushaf of the qira'at (pp. 4 and 5): red for usul and farsh, blue for naql and sakt, green for taqlil and imala, pink for ibdal and violet for small and big idgham; each word's kind is read from the marks of the Complex's Mushaf of the riwaya, as the Complex explains them at the end of its Mushafs. Grey marks words that differ from Hafs only in silat al-mim or madd; it is Itqan's, not the book's, which leaves these uncoloured. The sorting rules are in riwayat/v4/legend in the repository. A full copy of the files is kept in Itqan's repository.",
        "https://qurancomplex.gov.sa",
)

internal val SOURCES: List<SourceItem> = listOfNotNull(
    SourceItem(
        "نص القرآن الكريم",
        "نص مصحف حفص لمجمع الملك فهد لطباعة المصحف الشريف (الإصدار ٢٢) بخطه، وهو ما يظهر في التطبيق كله وما يُنسخ ويُشارك ويُبحث فيه، حقوقه للمجمع، مجاني لا يجوز تعديله ولا بيعه. ويتابع محرّك الاستماع نص Tanzil العثماني المنقول كما هو بشرط الموقع، وقد طوبقت كل كلمة منه بكلمة المجمع فوُجدت تُقرأ مثلها.",
        "Quran text",
        "The King Fahd Complex's Hafs text (version 22), in its own font: what the whole app shows, copies, shares and searches, © KFGQPC, free, and not to be changed or sold. The listening engine follows Tanzil's Uthmani text, reproduced verbatim as Tanzil asks; every word of it was checked to read as the Complex's.",
        "https://qurancomplex.gov.sa",
    ),
    SourceItem(
        "صفحات المصحف",
        "مصحف حفص لمجمع الملك فهد لطباعة المصحف الشريف: كل صفحة وسطر كما في ملف المجمع (UthmanicHafs v22)، وتبدأ كل آية في الصفحة والسطر اللذين تذكرهما بيانات المجمع للمطورين، بخط المجمع لحفص وخط أسماء السور، حقوقها للمجمع، مجانية لا يجوز تعديلها ولا بيعها. وتُحفظ نسخة كاملة من الملفات في مستودع إتقان.",
        "Mushaf pages",
        "The King Fahd Complex's Hafs Mushaf: every page and line as in the Complex's file (UthmanicHafs v22), each ayah starting on the page and line of the Complex's developer data, in the Complex's Hafs font and surah-title font, © KFGQPC, free, and not to be changed or sold. A full copy of the files is kept in Itqan's repository.",
        "https://qurancomplex.gov.sa",
    ),
    RIWAYAT_SOURCE.takeIf { com.hazem.itqan.mushaf.RiwayatData.IN_APP },
    SourceItem(
        "متون القراءات",
        "حرز الأماني (الشاطبية): بتحقيق د. أيمن رشدي سويد (مكتبة ابن الجزري)، منقولة صفحة صفحة من المطبوع ومراجَعة عليه في مستودع jashan190/hifz-al-mutun- (رخصة Apache 2.0)، وحقوق التحقيق لصاحبه وناشره. والألوان ألوان الطبعة. والأبيات التي بقي في ضبطها موضع لم يُقطع به بعد المراجعة عليها علامة. الدرة المضية وطيبة النشر: نص المكتبة الشاملة لطبعة د. محمد تميم الزعبي، قوبل بيتًا بيتًا بصور المطبوع وصُحّح عليها، ومعه حواشي الطبعة (وما كُتب منها «بالمعنى» فهو معناها لا لفظها). ونسخة كاملة من الملفات وسجل التصحيحات في مستودع إتقان (mutun/v1)." + if (com.hazem.itqan.mushaf.RiwayatData.IN_APP) " وربط الكلمات الملوّنة في مصاحف الروايات بأبيات الشاطبية مأخوذ من شرح ابن القاصح «سراج القارئ المبتدي» (طبعة مصطفى البابي الحلبي، الثالثة 1373هـ)، من نص OpenITI المنسوخ كاملًا في مستودع إتقان (sources/openiti)، ولا يُربط إلا ما ذكر فيه الشارحُ الكلمةَ والآيةَ والراويَ، وقد رُوجع كل ربط يدويًا (mutun/v1/links)." else "",
        "Qira'at poems",
        "Hirz al-Amani (ash-Shatibiyya): Dr. Ayman Rushdi Suwaid's edition (Ibn al-Jazari Library), transcribed page by page from the print and proofread against it in jashan190/hifz-al-mutun- (Apache License 2.0); the rights in the edition stay with its editor and publisher. The colours are the print's. Bayts with a spot the proofreading left unsettled are marked. al-Durra al-Mudiyya and Tayyibat al-Nashr: the Shamela text of Dr. Muhammad Tamim al-Zu'bi's edition, checked bayt by bayt against the print's pages and corrected from them, with the print's footnotes (those marked «بالمعنى» give their meaning, not their words). A full copy of the files and the list of corrections is in Itqan's repository (mutun/v1)." + if (com.hazem.itqan.mushaf.RiwayatData.IN_APP) " The links from coloured words of the riwaya Mushafs to Shatibiyya bayts come from Ibn al-Qasih's commentary Siraj al-Qari al-Mubtadi (Mustafa al-Babi al-Halabi, 3rd ed. 1373 AH), from the OpenITI text kept whole in Itqan's repository (sources/openiti); a word is linked only where the commentary names the word, its ayah and the reader, and every link was checked by hand (mutun/v1/links)." else "",
        "https://github.com/jashan190/hifz-al-mutun-",
    ),
    SourceItem(
        "متابعة التلاوة",
        "مكتبة Tilawa مفتوحة المصدر (رخصة MIT) ونماذجها (رخصة CC BY 4.0)، وتعمل على الهاتف بمكتبة ONNX Runtime من مايكروسوفت (رخصة MIT).",
        "Recitation recognition",
        "The open-source Tilawa library (MIT) and its models (CC BY 4.0), run on the phone by Microsoft's ONNX Runtime (MIT).",
        "https://github.com/yazinsai/tilawa",
    ),
    SourceItem(
        "فحص التشكيل",
        "النموذج الجديد (itqan-aio): نموذجان صغيران لإتقان، يكمل تدريبهما من نموذج HisnLabs Tajweed v2 (رخصة Apache 2.0)، وتدرّبا على قراءات أخرجها نموذج uabbas79/quran-phoneme-w2v-bert (رخصة MIT)، وعلى تسجيلات مجموعة tarteel-ai/everyayah، وعلى تسجيلات لأناس يتلون بإذن CC BY 4.0: greentechapps/user_recited_verses_full وnurlingo/quran-recitation-events وMuazAhmad7/Surah_Ikhlas-Labeled_Dataset. ويُحكم على ما يسمعانه بمقارنته بنص الآية كما يكتبه مجمع الملك فهد. "
            + "نموذج Itqan: نموذج إتقان الخاص، وهو نموذج صغير درّبه إتقان ليتعلّم من «المعلم القرآني» (Quran Muaalem) لـ obadx، ويُشارَك بشروط رخصته (QML 1.0)، ونص إشعار المعلم القرآني تحت هذه القائمة. أساسه نموذج tarteel-ai/whisper-base-ar-quran (رخصة Apache 2.0)، وتدرّب على تسجيلات مجموعة tarteel-ai/everyayah، وطريقة تدريبه كاملة في مستودع إتقان (training). ويمكن اختيار نموذج Itqan والنموذج السابق من الإعدادات، والسابق هو HisnLabs Tajweed v2 (رخصة Apache 2.0). وكانت الإصدارات حتى 1.8.2 تتيح المعلم القرآني نفسه فحصًا دقيقًا اختياريًا.",
        "Harakat check",
        "The new model (itqan-aio): two small Itqan models whose training goes on from HisnLabs Tajweed v2 (Apache 2.0), trained on readings made by uabbas79/quran-phoneme-w2v-bert (MIT), on recordings of the tarteel-ai/everyayah dataset, and on recordings of people reciting shared under CC BY 4.0: greentechapps/user_recited_verses_full, nurlingo/quran-recitation-events and MuazAhmad7/Surah_Ikhlas-Labeled_Dataset. What they hear is judged against the ayah's text as the King Fahd Complex writes it. "
            + "The Itqan model: Itqan's own small model, which Itqan trained to learn from Quran Muaalem by obadx, shared under its licence (QML 1.0); Quran Muaalem's notice is below this list. Its base is tarteel-ai/whisper-base-ar-quran (Apache 2.0), it was trained on recordings of the tarteel-ai/everyayah dataset, and how it was trained is in Itqan's repository (training). The Itqan model and the previous one, HisnLabs Tajweed v2 (Apache 2.0), can be chosen in Settings. Versions up to 1.8.2 also offered Quran Muaalem itself as an optional accurate check.",
        "https://github.com/HazemMancy/itqan/tree/main/training",
    ),
    SourceItem(
        "التلاوات المسموعة",
        "تسجيلات القراء آيةً آية كما نشرها Islamic Network (alquran.cloud) وموقع EveryAyah، وتلاوات السور كاملة (ومنها الروايات) كما نشرها موقع MP3 Quran (mp3quran.net). وهي متاحة مجانًا مع ذكر المصدر، وحقوقها لأصحابها، وتُشغَّل دون تغيير من نسخة إتقان على GitHub.",
        "Recitations",
        "Recordings per ayah as published by the Islamic Network (alquran.cloud) and EveryAyah, and whole-surah recordings (riwayat included) as published by MP3 Quran (mp3quran.net), free to use with credit; their copyright stays with the reciters. Played unchanged from Itqan's copy on GitHub.",
        "https://alquran.cloud",
    ),
    SourceItem(
        "التفسير والإعراب",
        "التفسير الميسر، والمختصر في تفسير القرآن، وتفسير السعدي، وابن كثير، والبغوي، والطبري، وإعراب القرآن: من قاعدة بيانات مركز تفسير للدراسات القرآنية، برخصة CC BY 4.0. غيّر إتقان الصيغة فقط، والنص كما هو.",
        "Tafsir and i'rab",
        "Al-Muyassar, al-Mukhtasar, al-Sa'di, Ibn Kathir, al-Baghawi, al-Tabari and the i'rab of the Quran, from the Tafsir Center for Quranic Studies database, CC BY 4.0. Itqan changed the format only.",
        "https://tafsir.net",
    ),
    SourceItem(
        "نصوص الحديث",
        "الكتب التسعة إلا أحمد والدارمي، والأربعينات: من مشروع Hadith API (fawazahmed0)، وهو ملكية عامة (Unlicense)، وعناوين الأبواب من hadith-json. وصُحّحت ألفاظها على الطبعة المطبوعة لكل كتاب (البخاري: دار طوق النجاة، ومسلم وابن ماجه ومالك: تحقيق محمد فؤاد عبد الباقي، وأبو داود: طبعة المكنز، والترمذي: تحقيق أحمد شاكر، والنسائي: تحقيق عبد الفتاح أبو غدة) بمقارنة نسختين من كل طبعة في مشروع OpenITI (CC BY-NC-SA 4.0) ونسخة ثالثة مستقلة، ولا يُغيَّر لفظ إلا باتفاقها. ولا يُحذف راوٍ من إسنادنا، ولا يُغيَّر اسم راوٍ إلى راوٍ آخر، إلا بموافقة أسانيد تحفة الأشراف للمزي. وأحكام العلماء منسوبة إلى قائليها كما في المصدر: الألباني، وشعيب الأرناؤوط، وبشار عواد معروف، وسليم الهلالي، وزبير علي زئي.",
        "Hadith texts",
        "Seven of the nine books and the forties, from the Hadith API by fawazahmed0 (public domain, Unlicense); chapter titles from hadith-json. Their words were corrected against each book's printed edition, read in two copies from the OpenITI corpus (CC BY-NC-SA 4.0) and a third independent copy; a word is changed only where they agree. No narrator is removed from our chains, and no narrator's name is changed to another narrator, unless the chains of al-Mizzi's Tuhfat al-Ashraf agree. Rulings are shown with the scholar who made them, as in the source.",
        "https://github.com/fawazahmed0/hadith-api",
    ),
    SourceItem(
        "مسند أحمد وسنن الدارمي وتقريب التهذيب",
        "مسند الإمام أحمد (طبعة مؤسسة الرسالة)، وسنن الدارمي (طبعة دار التأصيل مع ترقيم دار البشائر)، وتقريب التهذيب لابن حجر (تحقيق محمد عوامة): من مشروع OpenITI برخصة CC BY-NC-SA 4.0، وتُشارك بالرخصة نفسها. غيّر إتقان الصيغة فقط، وحروف النص كما هي. والطبعتان في OpenITI بلا تشكيل، فشكّل إتقان مسند أحمد وسنن الدارمي بنموذج CATT (Abjad AI، رخصة Apache 2.0)، ثم قابل كل حركة حرفًا بحرف بنسخة مشكولة متداولة من كل كتاب، فلم يُبقِ إلا الحركة التي توافقها على الحرف نفسه من الكلمة نفسها، وما خالفها تُرك بلا تشكيل. ويُثبت من النسخة كسرة الهمزة تحت الألف (إ) وسكون الحرف بعد همزة الوصل في أول الكلمة لأن الرسم يحددهما. والكلمة التي ليست في نسخة المقابلة أصلًا (مثل «قال» بين رجال الإسناد) لا تُشكّل إلا إذا كانت النسخ المشكولة للكتب التسعة تشكّلها بوجه واحد في ثلاثين موضعًا فأكثر ووافقه تشكيل إتقان. ونسخ المقابلة لا تُنشر مع التطبيق.",
        "Musnad Ahmad, Sunan al-Darimi and Taqrib al-Tahdhib",
        "From the OpenITI corpus, CC BY-NC-SA 4.0, shared under the same licence. Itqan changed the format only, and the letters are as they were. Both editions come without tashkeel there, so Itqan vowelled Musnad Ahmad and Sunan al-Darimi with the CATT model (Abjad AI, Apache 2.0) and checked every mark letter by letter against a vowelled copy of each book in circulation: only a mark that matches on the same letter of the same word is kept, and words that disagree are left bare. The kasra under إ and the sukun after a word-opening hamzat al-wasl are taken from the copy, since the spelling settles them. A word the copy lacks altogether (such as «qala» between the narrators of a chain) is vowelled only where the vowelled copies of the nine books vowel it one way in thirty places or more and Itqan's vowelling agrees. The copies used for checking are not part of the app.",
        "https://github.com/OpenITI",
    ),
    SourceItem(
        "رجال الإسناد",
        "تهذيب الكمال في أسماء الرجال للمزي (تحقيق بشار عواد معروف): من مشروع OpenITI برخصة CC BY-NC-SA 4.0. يُلوَّن اسم الراوي في الإسناد ويُفتح بالضغط فقط إذا ثبت تعيينه من الكتاب: أن يذكر المزي الراويَين المتجاورين في الإسناد كلًّا منهما في شيوخ الآخر أو تلاميذه، برمز الكتاب الذي فيه الحديث في الكتب الستة، أو يذكر أحدَهما في ترجمة الآخر بلفظ لا يصدق على غيره في الكتاب كله حين لا تذكر الترجمة الأخرى صاحبها، وألا يحتمل الاسمَ راوٍ غيره. وإذا عيّن الإسناد نفسه الراوي (حدثنا عثمان يعني ابن غياث، سفيان هو ابن عيينة) فذلك جزء من اسمه. وما لم يثبت تعيينه يبقى بلا تلوين، ولا يخمّن التطبيق.",
        "Narrators of the chains",
        "Al-Mizzi's Tahdhib al-Kamal (ed. Bashar 'Awwad Ma'ruf), from the OpenITI corpus, CC BY-NC-SA 4.0. A name in a chain is coloured and opens only when the book settles who he is: al-Mizzi lists him and the narrator next to him in the chain as each other's teacher or student (with the book's symbol for the six books), or, where one of the two entries leaves the other out, the other lists him in words that fit no other entry of the whole book; and no other narrator of that name fits. Where the chain itself says who he is (\"Uthman, meaning Ibn Ghiyath\"), that is part of his name. Every other name stays plain; the app does not guess.",
        "https://github.com/OpenITI",
    ),
    SourceItem(
        "الشروح وتهذيب التهذيب والكاشف",
        "فتح الباري لابن حجر، والمنهاج للنووي، وعون المعبود للعظيم آبادي، وتحفة الأحوذي للمباركفوري، وحاشيتا السندي على النسائي وابن ماجه، والمنتقى للباجي، وجامع العلوم والحكم لابن رجب على الأربعين النووية، وتهذيب التهذيب لابن حجر، والكاشف للذهبي: من مشروع OpenITI برخصة CC BY-NC-SA 4.0، وتُشارك بالرخصة نفسها. لا يُعرض الشرح تحت حديث إلا إذا اتفق رقم الحديث في الطبعة ولفظه، أو نقل الباجي لفظ الحديث بنصه، أو كان كلام الشارح بين شرحين ثابتين ويبدأ بذكر إسناد هذا الحديث أو بنقل أول لفظه نقلًا لا يوجد بينهما في غيره، وتُعرض للرواية المطبوعة تحت رقم الحديث نفسه في مسلم شرحُ ذلك الرقم إذا ذكر الشارح إسنادها أو لفظها بعينه.\n\nوما لم تفرده هذه الشروح بكلام يُعرض له كلام شارح آخر من المشروع نفسه: إرشاد الساري للقسطلاني، والمنهاج للنووي بشرح الباب كاملًا، وشرح ابن رسلان وبذل المجهود للسهارنفوري على أبي داود، وتحفة الأحوذي، وشرح الزرقاني على الموطأ، وحاشيتا السيوطي على النسائي والسندي على ابن ماجه، ومرقاة المفاتيح لعلي القاري، وفيض القدير للمناوي، ونيل الأوطار للشوكاني. ولمسند أحمد شرحه: الفتح الرباني، بشرحه بلوغ الأماني، لأحمد بن عبد الرحمن البنا الساعاتي (ت ١٣٧٨هـ)، من نسخة مكتوبة كاملة على Internet Archive (2222Htm)، ولم تُقابَل بالمطبوع، ويُعرض منه ما كتبه الساعاتي بنفسه إلى أثناء الجزء الثاني والعشرين دون ما أتمه غيره بعد وفاته، وما بين «» في أول الفقرات هو موضع رقم الحاشية من متن الحديث. فإن كان الحديث نفسه مشروحًا في كتاب آخر عُرض شرحه هناك وذُكر الكتاب والرقم، بعد مقابلة اللفظ واسم الصحابي ورجال الإسناد، وتحفة الأشراف للمزي في الكتب الستة، وترتيب المسانيد في مسند أحمد. وحُذف من نص الشرح ما ليس من كلام الشارح: متن الكتاب المطبوع معه، وعلامات الحواشي، وإحالات الناشر، وكلام الشارح كما هو. وما لم يثبت له شرح يقال فيه ذلك.\n\nولا تُربط ترجمة براوٍ إلا إذا اتفق الاسم والترتيب ورموز الكتب.",
        "Sharh, Tahdhib al-Tahdhib and al-Kashif",
        "Eight commentaries (with Ibn Rajab's Jami' al-'Ulum wa-l-Hikam on al-Nawawi's Forty), Ibn Hajar's Tahdhib al-Tahdhib and al-Dhahabi's al-Kashif, from the OpenITI corpus, CC BY-NC-SA 4.0, shared under the same licence. A commentary is shown under a hadith only where the edition's number and the wording agree (or al-Baji quotes it word for word), or where, between two such entries, the commentator opens by citing this hadith's chain or quoting its opening words, found in no other hadith between the two; another narration printed under the same number in Muslim shares that number's commentary where the commentary cites its chain or quotes its wording.\n\nWhere these give a hadith no entry of its own, another commentator from the same corpus is shown: al-Qastallani's Irshad al-Sari, al-Nawawi's Minhaj by whole chapters, Ibn Raslan and al-Saharanpuri's Badhl al-Majhud on Abu Dawud, Tuhfat al-Ahwadhi, al-Zurqani on the Muwatta, al-Suyuti on al-Nasa'i, al-Sindi on Ibn Majah, 'Ali al-Qari's Mirqat al-Mafatih, al-Munawi's Fayd al-Qadir and al-Shawkani's Nayl al-Awtar. Musnad Ahmad has its own: al-Fath al-Rabbani with its commentary Bulugh al-Amani, by Ahmad ibn 'Abd al-Rahman al-Banna al-Sa'ati (d. 1378 AH/1958), from a full typed copy on the Internet Archive (2222Htm), not compared with the print. Only what al-Sa'ati wrote himself is shown (up to within volume 22), not what others added after his death; the words in «» that open a paragraph are the place of the footnote's number in the hadith. Where the same hadith is explained in another book, the commentary there is shown with that book and number named, after comparing the wording, the Companion and the men of the chain, with al-Mizzi's Tuhfat al-Ashraf for the six books and the Musnad's own arrangement by Companion. What is not the commentator's was taken out of the text: the book printed with it, footnote marks and the publisher's cross-references; his words are as they were. A hadith with no confirmed commentary says so.\n\nAn entry is matched to a narrator only where the name, the order and the book symbols agree.",
        "https://github.com/OpenITI",
    ),
    SourceItem(
        "الأذكار",
        "كتاب حصن المسلم للشيخ سعيد بن علي بن وهف القحطاني، مع تخريج كل ذكر كما في الكتاب. النص المشكول من azkar-db (ملكية عامة) والتخريج من hisn_almuslim_json.",
        "Adhkar",
        "Hisn al-Muslim by Sa'id bin Ali bin Wahf al-Qahtani, with the book's own reference for each dhikr. Text from azkar-db (public domain), references from hisn_almuslim_json.",
    ),
    SourceItem(
        "مواقيت الصلاة والقبلة",
        "تُحسب المواقيت على الهاتف دون إنترنت بمكتبة Adhan (رخصة MIT)، وقورنت بموقع AlAdhan لأربع عشرة مدينة. قائمة المدن من GeoNames (رخصة CC BY 4.0). القبلة: اتجاه الدائرة العظمى إلى الكعبة.",
        "Prayer times and qibla",
        "Worked out on the phone by Adhan (MIT), checked against AlAdhan for 14 cities. City list from GeoNames (CC BY 4.0). The qibla is the great-circle direction to the Kaaba.",
        "https://github.com/batoulapps/adhan-java",
    ),
    SourceItem(
        "الأذان",
        "في إتقان أذانان للفجر وأذانان لبقية الصلوات: الأذانان الأقدم بصوت الشيخ محمد عمران، والأحدث بصوت الشيخ محمد جازي، والافتراضي أذان الشيخ محمد عمران للفجر وأذان الشيخ محمد جازي لبقية الصلوات. أذانا الشيخ محمد جازي (أذان الفجر وأذان الصلوات) أعطاهما للتطبيق مطوّره حازم المنسي في ٢٣ ديسمبر ٢٠٢٦. أذان الفجر منهما هو أول ٥:٢٢ دقيقة من ملفه، قُصّ دون إعادة ترميز، وأذان الصلوات كما هو. وأذانا الشيخ محمد عمران منه أيضًا (خُفض صوت أذان الفجر منهما ٨ ديسيبل لأن ملفه كان عاليًا يتشوّه). ونسخ كاملة من كل الملفات، ومعها الملفات الأصلية، في مستودع إتقان (adhan/v2 وadhan/v1)، ومنه يحمّلها التطبيق.",
        "Adhan",
        "Itqan has two adhans for Fajr and two for the other prayers: the earlier ones are recited by Sheikh Mohamed Omran and the newer ones by Sheikh Mohamed Gazy. By default Fajr has Sheikh Mohamed Omran's and the other prayers Sheikh Mohamed Gazy's. Sheikh Mohamed Gazy's two (the Fajr adhan and the adhan for the other prayers) were supplied by Itqan's developer, Hazem ElMancy, on 23 December 2026. Of these, the Fajr adhan is the first 5:22 of his file, cut without re-encoding, and the other is unchanged. Sheikh Mohamed Omran's two were also supplied by him (his Fajr adhan's volume was lowered by 8 dB because its file was so loud that it distorted). Full copies of all the files, with the originals, are kept in Itqan's repository (adhan/v2 and adhan/v1), and the app downloads them from there.",
        "https://github.com/HazemMancy/itqan/tree/resources/adhan",
    ),
    SourceItem(
        "التاريخ الهجري",
        "أول كل شهر هجري كما أعلنته دار الإفتاء المصرية في بيان رؤية الهلال (مصر)، وكما نشرته جريدة أم القرى الرسمية من تقويم أم القرى وبيانات المحكمة العليا (السعودية). تُحفظ الشهور مع رابط كل بيان في مستودع التطبيق على GitHub، ويقرؤها التطبيق من هناك. ويقرأ التطبيق بنفسه، من التاسع والعشرين من كل شهر هجري، بيانَ الشهر الجديد من موقع دار الإفتاء المصرية أو موقع جريدة أم القرى، ولا يأخذ منه أول الشهر إلا إذا كان الشهر المنتهي تسعة وعشرين يومًا أو ثلاثين، ووافق اليومَ والتاريخَ المكتوبين في البيان. وبين الإعلانات يكمل بتقويم أم القرى في مكتبة ICU في أندرويد.",
        "Hijri date",
        "The first day of each Hijri month as announced by Egypt's Dar al-Ifta in its crescent statement, and as published in the official Umm al-Qura gazette from the Umm al-Qura calendar and the Supreme Court's statements (Saudi Arabia). The months, each with its statement's link, are kept in this app's GitHub repository and read from there. From the 29th of each Hijri month the app itself also reads the new month's statement on the Dar al-Ifta or Umm al-Qura gazette site, and takes the first day from it only when the month that ends has 29 or 30 days and the weekday and date written in the statement agree. Between announcements the date carries on by the Umm al-Qura calendar in Android's ICU library.",
        "https://www.dar-alifta.org",
    ),
    SourceItem(
        "الطقس في الأداة",
        "بيانات الطقس من Open-Meteo.com (رخصة CC BY 4.0)، وهي خدمة مجانية بلا مفتاح للتطبيقات التي لا إعلانات فيها ولا اشتراك. يقرؤها التطبيق نحو مرة كل ساعة ما دامت الأداة على الشاشة الرئيسية ومفتاح «الطقس في الأداة» مفعّلًا، ولا يُرسل إليها إلا مكان الصلاة مقرّبًا إلى منزلتين عشريتين (نحو كيلومتر). والطقس بيانات حيّة لا تُحفظ في المستودع.",
        "Weather in the widget",
        "Weather data by Open-Meteo.com (CC BY 4.0), a free service with no key for apps with no ads or subscription. The app reads it about once an hour while the widget is on the home screen and \"Weather in the widget\" is on, and sends it only the prayer place rounded to two decimals (about a kilometre). Weather is live data, so it is not kept in the repository.",
        "https://open-meteo.com",
    ),
    SourceItem(
        "النسخ إلى Google Drive",
        "إن ربطت حسابك، تُحفظ نسختك في مجلد إتقان الخاص داخل حسابك أنت في Google Drive، عبر خدمة Google Drive ومكتبة الهوية من Google (play-services-auth). لا يطلب إتقان إلا إذن هذا المجلد (drive.appdata)، ولا تمر النسخة بأي خادم آخر. وتحذف Google المجلد بنسخه إن أزلت إتقان من التطبيقات المتصلة بحسابك.",
        "Backups to Google Drive",
        "If you connect your account, your backup is kept in Itqan's own folder inside your Google Drive, through the Google Drive service and Google's identity library (play-services-auth). Itqan asks only for that folder (drive.appdata), and the backup passes through no other server. Google deletes the folder with its backups if you remove Itqan from the apps connected to your account.",
        "https://developers.google.com/workspace/drive/api/guides/appdata",
    ),
    SourceItem(
        "الخطوط والمكتبات",
        "خط Amiri Quran وخط IBM Plex Sans Arabic (رخصة SIL Open Font License 1.1)، ومكتبات AndroidX وJetpack Compose وKotlin (رخصة Apache 2.0).",
        "Fonts and libraries",
        "Amiri Quran and IBM Plex Sans Arabic (SIL Open Font License 1.1); AndroidX, Jetpack Compose and Kotlin (Apache 2.0).",
    ),
)
