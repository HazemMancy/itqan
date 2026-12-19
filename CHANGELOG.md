# Changelog

## 1.11.0

- A new icon: an eight-pointed star around an open Mushaf, gold and cream on green, with a one-colour version for Android 13's themed icons and the notifications. The app's colours follow it: the same green, a warmer gold, and dark mode a little deeper, every text colour readable at 4.5:1 or more in both modes.
- The Hafs Mushaf now follows the King Fahd Complex's own files exactly: every page and every line as in the Complex's Word file of its Hafs Mushaf (UthmanicHafs v22), each ayah starting on the page and line of the Complex's developer data, in the Complex's own Hafs font. Before, the words were the Complex's page fonts but their arrangement on the lines came from another library, and about 480 of the 604 pages broke their lines differently from the Complex (al-Nisa's title, for one, stood at the foot of page 76 instead of the head of page 77).
- The Mushaf is now inside the app, all 604 pages, with nothing to download: the 200 MB of page fonts that the Mushaf used to download are no longer needed, and are removed from the phone.
- Every ayah the app writes outside the Mushaf pages (recitation, search, the ayah of the day, tafsir, copy and share, mistakes, du'as) is now the Complex's own Hafs text in its font, with the Mushaf's pause, sakt and sajda signs as the Complex prints them. Before it was Tanzil's text, which matched the Complex letter for letter in only 63 of 6,236 ayahs (it writes the same reading with other Unicode marks). The listener still follows Tanzil's text, whose every word was checked to read as the Complex's.
- The Warsh and Qunbul Mushafs show the Complex's text exactly as its files have it again: the twelve words that 1.9.3 corrected from the Shatibiyya and al-Nashr (اللاتي in Warsh, 4:135 and 10:16 in Qunbul) are back as the Complex writes them.

## 1.9.9

- The tabs at the bottom are in a new order: Quran on the far right, then Hadith, Home in the middle, then Prayer, and Adhkar on the far left (in English, the same from left to right). The app still opens on Home.
- Every tab has the same settings gear at the top, and it always opens the app's settings, as on Home. On the Prayer tab the gear used to open the prayer settings, which the "Prayer settings" button below the times still opens.
- The two tashkeel check models (Itqan and the previous model) both download once (about 49 MB) and stay on the phone, so switching between them in Settings is instant. Before, choosing one model downloaded it and removed the other. Itqan's model still waits until its notice has been seen.
- Itqan's two adhans are now the prayers' sound: "أذان الفجر" (Fajr adhan) for Fajr and "أذان الصلوات" (adhan for the other prayers) for Dhuhr, Asr, Maghrib and Isha. They download by themselves when the app opens (about 6 MB), with nothing to tap; until they are on the phone, the alert uses the phone's notification sound. This update sets them for everyone once, also where another sound was chosen. Each prayer's sound can still be changed in the prayer settings, and from now on that choice is kept.

## 1.9.8

- The tashkeel check now uses Itqan's own model, named Itqan, by default: a small model Itqan trained to learn from the Quranic Teacher (Quran Muaalem), about 26 MB, downloaded once from Itqan's repository. On the same 144-clip test it was right 96.1% of the time on clear recitation and 94.7% with noise, against 95.6% and 93.9% for the previous model (HisnLabs Tajweed v2); on weak, phone-like audio it was right 77.8% against 78.7%. Settings > Tashkeel check model (Itqan, or the previous model) can switch back to the previous model at any time; the chosen model downloads and the other is removed. A stronger model is still training.
- Because the Itqan model learned from the Quranic Teacher, its notice shows once before the model is first used, as the Quranic Teacher's licence asks: "This Quranic Teacher is an artificial-intelligence model that may make mistakes…". You can go on with it or choose the previous model. The notice stays in About.
- The prayer counter in the notifications showed a double minus ("−−00:46") when it turned round late at the adhan, still reading "باقي على الأذان" after the adhan time. The counter now always shows one sign: a minus before the adhan and a plus after it. The turn at the adhan is now set as an alarm clock for those minutes, which Android rings on time even while the phone is idle, so the counter turns green with a plus at the adhan. A reminder set up to a minute before the adhan no longer swallows the counter's turn.
- Two built-in adhans to choose from for prayer alerts: "أذان الفجر" (Fajr adhan) for Fajr, and "أذان الصلوات" (adhan for the other prayers) for Dhuhr, Asr, Maghrib and Isha. Each prayer's sound list offers only its own adhan: tap Download beside it (about 4 MB for Fajr, 2 MB for the other), then pick it. The file is checked by size and SHA-256 before it plays. Choosing an adhan for "All prayers" gives Fajr the Fajr adhan and the other four the other one. Every prayer still starts on the phone's notification sound until you choose. The Fajr recording's volume was lowered because it was encoded so loud that phones would distort it; nothing else was changed. Both are kept in Itqan's repository and download from there; their source is in About.
- Sunrise in the prayer counter: Prayer settings > Prayer counter now has a Sunrise chip beside the five prayers (off until you turn it on). The counter then counts down to sunrise and up after it, like the prayers, and at sunrise itself a short alert comes by vibration, a soft sound or silently, as you choose under "Sunrise alert". The soft sound is Itqan's own short chime; sunrise never plays an adhan.
- New tabs: Home, Quran, Prayer, Hadith, and Adhkar. The Quran tab holds the Mushafs (open the Mushaf, or choose Hafs or any of the seven King Fahd Complex riwayat, and open the Shatibiyya, Durra or Tayyiba directly), Memorize (today's wird, your goal and mistakes), Review and Progress. Recitation now opens over the tabs, with a back arrow, from the Mushaf, today's wird, a review or the Recite tile. The Prayer tab shows the times, qibla and prayer settings; the adhkar, tasbih and every chapter of Hisn al-Muslim moved to the Adhkar tab.
- Home brings the app together: the date, the next prayer with its counter, today's wird, tiles for the Mushaf, recitation, the qira'at poems, the adhkar of the moment, qibla and tasbih, and three readings of the day, each with its source:
  - Ayah of the day: an ayah of the Hafs text, with its surah and number. Tap it to copy or share.
  - Hadith of the day: from Sahih al-Bukhari or Sahih Muslim, only from 1,222 hadiths with the full chain and the Prophet's words ﷺ whose letters match the printed edition, never one of the 566 hadiths with an open difference. It shows once the hadith books are downloaded; tap it to open the hadith.
  - Du'a of the day: one of 14 du'as of the Quran that begin with "رب" or "ربنا", or one of 10 du'as of Hisn al-Muslim that the book refers to al-Bukhari or Muslim, with the book's reference.
  - The same 24 du'as are listed on the Adhkar tab, under the Quran and the Sunnah.
- Notifications: the alert at each prayer time pops up over the screen, as before, with the sound you chose for that prayer. The prayer counter now stays in the notification shade and on the lock screen without popping up: it vibrates once, lightly, when it starts before the prayer, and makes no sound. The dhikr reminder pops up over the screen, silently, with one short dhikr each time, in turn: الله أكبر، لا إله إلا الله، الحمد لله، سبحان الله، سبحان الله وبحمده سبحان الله العظيم، لا حول ولا قوة إلا بالله، اللهم صل وسلم وبارك على نبينا محمد. Tap it to open the tasbih on that same dhikr, ready to count. Prayer settings > "A dhikr reminder through the day" sets how often: every half hour, hour (the default), 2, 3, 4 or 6 hours, from 8 am to 10 pm.
- The prayer alert, the prayer counter and the dhikr reminder are now on by default, and this update turns them on once for everyone, also where one was turned off before. Each can be turned off again in Prayer settings, and Itqan keeps that choice. On Android 13 and up, Itqan asks once for leave to send notifications. The alerts and the counter need the prayer place to be set.
- Steps against the crash reported when a notification comes: Itqan no longer loads the listening model each time Android wakes it for a reminder, only when you open the app; an adhan that Android won't let play now falls back to the phone's own notification sound instead of stopping Itqan; and an error in a reminder no longer stops the app. If Itqan ever stops because of an error, a report of it is kept on the phone only, and Settings offers to share it with the developer or delete it. Nothing is sent by itself.
- The free tasbih now counts the dhikr you choose. "Change dhikr" opens a list: the transmitted adhkar (the seven of the dhikr reminder, and سبحان الله وبحمده، أستغفر الله وأتوب إليه، لا إله إلا الله وحده لا شريك له له الملك وله الحمد وهو على كل شيء قدير، and سبحان الله والحمد لله ولا إله إلا الله والله أكبر), then "My adhkar", where "+ Add your own dhikr" saves any dhikr you type (up to 300 letters), shown exactly as you wrote it. Each dhikr keeps its own count, so you can move between them and carry on; Start over clears only the dhikr in front of you. Hold one of your own adhkar to remove it.
- Dhikr statistics: every dhikr you count is now kept on the phone with its day, from the tasbih (free and after prayer) and from the counters of the morning and evening adhkar, the du'as and every chapter of Hisn al-Muslim. "Dhikr statistics" (on the Adhkar tab, and the chart button in the tasbih) shows a day, a week, a month or a year, with arrows to go back in time: the total, the days with dhikr, a bar chart by day or by month (tap a bar for its figure), and the adhkar you said most. Nothing leaves the phone.
- Backup: "Save backup" in Settings now also carries your dhikr counts and your own adhkar, with your settings, progress, hadith bookmarks and notes. Android's file picker lets you keep the file on the phone or in Google Drive, and "Restore backup" brings it all back, on this phone or a new one. A backup saved by an earlier version restores as before and leaves the dhikr counts as they are.
- Android's own backup to your Google account (when Google backup is on in the phone's settings) now also covers the hadith bookmarks and notes and the dhikr counts, besides the settings and progress. The downloaded books, Mushafs, recitations and models are left out, because they download again from Itqan's repository. After a restore to a new phone, Itqan asks again for leave to send notifications.
- Hisn al-Muslim: in the morning and evening adhkar, "وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ" had wrong vowels at its end ("شَيْءِ قَدِيرِ"), a typo in the open copy Itqan's adhkar come from. It now reads as in every other dhikr of the book.
- The prayer counter now looks the same on every phone and every Android version, from Android 8 to Android 17, whoever made the phone: the prayer, its adhan time, and the count in a red box with one minus before the adhan or a green box with a plus after it. On Android 16 and up it used Android's standard counter until now, which each maker draws its own way: on Samsung's One UI 9 it showed the count with no sign and no colour, pressed against the prayer's name. Android still draws the frame around the counter in its own style (the app's icon and name, the corners and the buttons), so that part differs a little from phone to phone. The counter no longer shows as a chip in the status bar on Android 16, since Android draws that chip only for its standard counter.
- On Android 8 to 12, the notifications and the widget now use Itqan's language, Arabic or the English chosen in Settings, like the app's screens. Until now they followed the phone's own language there, often English. Android 13 and up already did this.
- On Android 13 and up, a new install of Itqan opened in the phone's own language (English on many phones) instead of Arabic, because Itqan asked for Arabic a moment too early for Android to take it. It now opens in Arabic as intended, and phones where this happened switch to Arabic once, unless English was chosen in Settings.
- Fixed in this release before it shipped: the tashkeel model choice and the notice were not kept after the app was closed.
- Open issues: none closed or added in this release; 76,978 stay open.
- A whole-surah recitation that stops downloading because the connection dropped for a moment now tries once more by itself, going on from where it stopped, before it shows "Couldn't play the recitation".

## 1.9.7

- The prayer counter in the notifications has a new look: the prayer's name and its adhan time, and beside them a coloured box with the counter. Before the adhan it counts down in red with a minus sign ("باقي على الأذان"); after the adhan it counts up in green with a plus sign ("مضى على الأذان"). The colours follow the phone's light or dark mode. On Android 16 the counter keeps the standard look of the status-bar chip.
- Hadith wording: 620 open items (638 places in 566 hadiths) where Itqan's text differs from a copy of the printed edition and the difference is not settled yet now carry a small mark under the hadith. Tap it to see Itqan's word and the printed edition's word side by side. Itqan's text stays as it is until the place is checked on the printed page.
- The Quran text outside the Mushaf page (recitation, search, the mistakes list, and the page shown while a Mushaf font is downloading) now shows the sakta sign ۜ in its five places (18:1, 36:52, 69:28, 75:27, 83:14), the sajda sign ۩ at the end of the 15 sajda ayahs, and the pause marks, after the words they follow, as the tafsir and copied ayahs already did. The words and what the recitation check listens for are unchanged. The line over the sajda word itself is not drawn yet (the font draws that mark as a small madda), so it stays on the open-issues list.
- Narrator links (pack isnad-v9): five of al-Mizzi's headings that the digital copy of Tahdhib al-Kamal misspelled are corrected (عبيد الله بن عبد الله بن عتبة بن مسعود الهذلي، عبيد الله بن سعيد بن يحيى، أشهب بن عبد العزيز، حماد بن أبي سليمان، أيوب بن بشير بن كعب), each confirmed by the books named in kamal_fixes.tsv, and two links hidden in 1.9.3 are back (al-Tirmidhi 1750 and 2694), each confirmed by Tuhfat al-Ashraf. The pack downloads again once (about 8 MB).
- Open issues: this release closes 4 (the sakta and sajda signs, and the two links) and adds 1 (the line over the sajda word); 76,978 stay open, none of them shown as confirmed.

## 1.9.6

- The prayer place's name follows the app's language: a city chosen while the app was in English now shows in Arabic in the Arabic screens, the widget and the prayer notifications, and the other way round. A place set before this version gets both names the first time the Prayer tab opens.
- The Mushaf download no longer reads 604/604 (100%) while a pack whose pages had already come is still downloading: that pack is skipped or stopped.
- The screen check on GitHub failed one run because it read two prayer alarms where Itqan sets one. It now counts each alarm once by its own id and, when the count is still wrong, lists the alarms, so the cause shows.
- Open issues: Itqan now keeps one list of every open item (OPEN-ISSUES.md in the repository), with the sources already tried for each. This release closes 2 (the first two items above); 76,788 stay open, none of them shown as confirmed.

## 1.9.5

- Narrator years in the Taqrib: 1949 narrators now show the number beside the death year (1649 before). Tahdhib al-Tahdhib's printed text gives many years in digits ("مات سنة 284"), and these now count when checking the century. Where al-Kashif or Tahdhib al-Tahdhib gives the whole year ending in the same units and tens as the Taqrib, that year is shown even when Ibn Hajar's generation rule would put it in another century (Sa'id ibn Jubayr, 3rd generation, killed 95, not 195) or the man has no generation (Ahmad ibn Hanbal, 241).
- One wrong number is corrected: al-Mu'afa ibn 'Imran's "وقيل سنة ست" showed 206; it is 186, the year after the 185 just before it. A year written as a bare unit ("مات سنة سبع") now shows only when another book gives exactly that year.
- A year followed by "or after it" or "or about then" ("سنة سبع عشرة أو بعدها", "سنة ثلاث عشرة ومئتين أو نحوها") shows its number; only a bare unit whose tens come after "or" ("سنة سبع أو ثمان وثلاثين") stays as written. Years in Tahdhib al-Tahdhib and Tahdhib al-Kamal that end in a quotation mark are read too.

## 1.9.4

- Prayer alerts: choose each prayer's sound in the Prayer settings. Every prayer starts on the phone's usual notification sound; you can pick any ringtone or notification sound on the phone, add your own adhan from a file on the phone or from a link (Itqan downloads it and keeps it on the phone), or set vibration only or silent. A chosen adhan or sound plays whole and stops from the Stop button in its notification; with the phone on silent or vibrate it stays quiet or vibrates, unless you allow the adhan even then. Itqan ships no adhan recording of its own.
- A prayer counter in the notifications, from 30 minutes before the adhan to 30 minutes after it, counting down and then up, on the lock screen too. It works on Android 8 and up; on Android 16 it also shows as a chip in the status bar. You can turn it off, choose its prayers or change both times in the Prayer settings.
- A new prayer widget in three sizes, in the Material You style of current Android: the next prayer with its countdown, the day's five times and the Hijri date, in the phone's own colours on Android 12 and up, light or dark with the phone.
- The Hijri date follows the official month announcements: Egypt (Dar al-Ifta's crescent statement) or Saudi Arabia (the Umm al-Qura calendar and the Supreme Court's sighting statements), by where you are or as you choose, with an adjustment of up to two days either way. The list of months is kept in Itqan's repository and read again every day, so a month that starts a day early or late shows the right date without an update.
- Narrator pages: the book symbols at the end of each entry are explained by that book's own introduction: the Taqrib's by Ibn Hajar's introduction, Tahdhib al-Kamal's by al-Mizzi's, and al-Kashif's by al-Dhahabi's (with the few he used beyond it from the introduction of the edition's editors). A symbol no introduction explains shows without a meaning.
- A year written in words in a narrator's entry ("سنة إحدى ومائة") shows its number beside it ("(١٠١ هـ)"), without changing the book's words, only where the reading is certain: in Tahdhib al-Tahdhib and Tahdhib al-Kamal where the hundreds are written out; in the Taqrib, where Ibn Hajar usually leaves out the hundreds, by the rule in his introduction and only when al-Kashif, Tahdhib al-Tahdhib or Tahdhib al-Kamal puts the same man's death in the same century (1649 narrators). Ranges ("this year or that"), birth years read by that rule and years no other book settles stay as written.

## 1.9.3

- Musnad Ahmad and Sunan al-Darimi now show with tashkeel. Itqan vowelled both books itself and compared every word, letter by letter, with a vowelled copy that circulates among readers; that copy was used for the comparison only and is not part of the app. A mark shows only where the two agree, with two spelling rules taken from the copy (the kasra under إ and the sukun after a connecting alif). A letter the two disagree on stays without a mark rather than carry a guess. Words the copy lacks get marks only where the vowelled copies of the nine books agree on that word in 30 places or more and Itqan's own vowelling matches them. The result: 95.4% of the words of Musnad Ahmad and 94.4% of al-Darimi match the copy exactly, and 1.7% of each are left bare. The two books download again once (about 9 MB).
- A commentary on al-Nawawi's Forty: Ibn Rajab al-Hanbali's Jami' al-'Ulum wa-l-Hikam, for all 42 hadiths, in the commentary button of each hadith.
- Hadith texts (pack hadith-v3): 3358 corrections in 2938 hadiths of the six books and the Muwatta', each where two copies of the printed edition named in About agree against Itqan's old text. Every correction was checked again in place, and 205 that could not be settled beyond doubt were left out (no words deleted or moved on one copy's word, and no narrator name changed unless Tuhfat al-Ashraf reads it the same way). Grading words of al-Tirmidhi are never changed.
- Narrators (pack rijal-v2): each ruling of Taqrib al-Tahdhib shows whole (it was cut at 80 letters before), with 124 corrections checked against more copies, and the narrator page shows al-Mizzi's whole heading.
- Narrator links (pack isnad-v8): the links follow the corrected texts. 78 links now point to the narrator al-Mizzi's heading names, and 6 links that could not be confirmed are removed.
- The riwayat Mushafs: twelve words of Warsh and Qunbul are corrected, each against the Shatibiyya and its commentaries (pack v3, downloads again once). The nun of يس and ن read into the waw by Shu'ba and Warsh now shows in colour with its explanation, although the Mushaf doesn't print it.
- Search by word across ash-Shatibiyya, al-Durra and Tayyibat al-Nashr, from the search button of the poems.
- A hadith or narrator pack, or a riwaya Mushaf, that a newer version replaces now downloads again by itself when you open the Hadith tab or that Mushaf, so no old copy stays in use.

## 1.9.2

- The Mushaf in the riwayat colours every word that the riwaya reads differently from Hafs: red where the letters differ (a letter added, dropped or changed, a hamza dropped, eased or changed), blue where only the vowels or the reading signs differ (madd, sila, imala and taqlil, tasheel). Tap a coloured word to see it beside the Hafs word at the same place, in the King Fahd Complex's Hafs Mushaf and its font, with the Hafs ayah; hold to open the whole ayah as before. The eye button in the top bar turns the colours off and on. The words come from comparing the Complex's riwaya Mushaf with its Hafs Mushaf word by word, leaving out what is only a different way of writing the same reading (the Maghribi signs of Warsh and Qalun, hamzat al-wasl, the opening letters of surahs and the like); the rules are in RIWAYAT-DIFF.md in Itqan's repository. Each riwaya Mushaf downloads again once (about 1 MB), by itself when you open it.
- The qira'at poems, in the Mushaf's riwaya choice: ash-Shatibiyya (Dr. Ayman Suwaid's edition, all 1173 bayts, in the print's colours: red for the code letters and readers' names, blue for the words of the Quran, with its chapters), al-Durra al-Mudiyya (241 bayts) and Tayyibat al-Nashr (1015 bayts), both checked bayt by bayt against the pages of Dr. Tamim al-Zu'bi's print, with its footnotes under their bayt. Go to any bayt by number, and hold a bayt to copy it. The 37 Shatibiyya bayts where the proofreading left a mark unsettled say so.
- A coloured word of a riwaya Mushaf names the Shatibiyya bayt that mentions it, where Ibn al-Qasih's commentary Siraj al-Qari settles it (573 words across the seven riwayat, each checked by hand), with a button that opens the poem at that bayt. Words the commentary doesn't settle get no bayt rather than a guess.

## 1.9.1

- Fixes a crash in 1.9.0: tapping "Download all books and models" in Settings, Downloads closed the app. The button still looked for the accurate model that 1.9.0 removed. It now downloads what is missing, one item after another. The size on the button was right: on a phone that already had everything from 1.8.x, only the new narrator links pack (8 MB) is left to download.

## 1.9.0

- One model checks the tashkeel while you recite (the listener that follows your words is unchanged): HisnLabs Tajweed v2 (23 MB), the fast check the app already had. Four models were compared on the same 144 ayahs, clear, with noise and recorded through a phone: Quran Muaalem was a little more accurate (97.0% against 95.6% on clear recitation) but is 372 MB and about twenty times slower on a phone, and a new distilled model and a combination of the two small models did worse. So the optional accurate check (Quran Muaalem) is gone from Settings, Downloads and the recitation screen, and its 372 MB file is deleted from the phone on the first launch. The tashkeel model now downloads only from Itqan's own repository and is checked against its SHA-256 before it is kept. A stronger small model may follow if a new training round beats this one on the same test.
- The Mushaf in the riwayat: search inside the riwaya's own text (the results open on its own pages), and listen in the Mushaf to that riwaya's own recitation where one exists (Qalun, al-Duri, Warsh and al-Susi). Shu'ba, al-Bazzi and Qunbul have no recording yet, and the app says so instead of playing Hafs.
- Narrators: a name is never cut at "أبي" or "أبو" (Shu'ayb ibn Abi Hamza, not Shu'ayb ibn Abi), and the narrator's ruling shows whole in the header.
- Narrator links (pack isnad-v5): Nafi' the freedman of Ibn 'Umar and Aslam the freedman of 'Umar are now linked to their entries (about 700 more links). Two slips of the Tahdhib copy are corrected after checking (al-Zuhri's teacher "Sa'id ibn al-Musayyib" was misprinted, and 11 entries open their students list with "روى عن"). "His father" links only to an entry whose name starts with the father's name al-Mizzi gives. The first name of a chain stays plain when the compiler's teachers and the name after it disagree: this removes about 170 wrong old links (such as "Abu Nu'aym" in Ahmad's Musnad shown as 'Abd al-Salam ibn Harb) and leaves about 200 others plain for the full review. The pack (8 MB) downloads again once.

## 1.8.2

- Recitation check, first part of the rework: start at any ayah of the page. The take begins where you begin, the ayahs before it are neither skipped nor mistakes, and Hide mode counts from there.
- Free recitation shows only the words you have said, one at a time, not the whole ayah from its first word.
- The page no longer jumps to another ayah on one word that sounds like it (a repeated phrase or a similar opening): a jump forward, a start at a later ayah, a place outside the page and every new place in free recitation now wait for three words heard there (a short ayah heard whole is enough).
- The score after a take counts only the ayahs you went through, so a take that starts mid-page or stops early isn't scored against ayahs you never reached, and it shows how many words were read correctly, out of 100. A skip that turns out not to be one (the words were heard after all) no longer marks its ayah as wrong.
- The experimental tajweed notes are gone, with their switch in Settings. The tashkeel checks stay as they were; one stronger model for recitation and tashkeel together comes in 1.9.0.

## 1.8.1

- Whole-surah recitations: 14 recordings made a whole surah at a time, marked "whole surah" wherever they are listed, each playing a surah from its start to its end. Abdul Rashid Sufi in al-Susi from Abu 'Amr, Khalaf from Hamza and Hafs; Al-Husary in Qalun, al-Duri and Warsh as well as Hafs (murattal and mujawwad); Mahmoud Ali Al-Banna (murattal and mujawwad); Al-Minshawi (murattal, mujawwad, al-Mu'allim and the 1967 recording). Pick one in the reciter list, under "Whole surahs". The Mushaf's listen buttons then play the whole surah of the page, and the bar shows how much of a surah has downloaded the first time it plays.
- Each surah comes from Itqan's own repository and is checked against its SHA-256 before it is kept; an interrupted download goes on from where it stopped. They can also be downloaded whole from Settings, Downloads, in their own section.

## 1.8.0

- The Mushaf in seven more riwayat, from the King Fahd Complex's own Mushafs: Shu'ba from 'Asim, Warsh and Qalun from Nafi', al-Bazzi and Qunbul from Ibn Kathir, al-Duri and al-Susi from Abu 'Amr. Tap the riwaya button beside the surah name to switch; Hafs stays the default. Each riwaya is about 0.6 MB, downloaded the first time it opens (or from Settings, Downloads) from Itqan's repository, with the Complex's own font and page layout, and checked against its SHA-256. Hold an ayah to copy or share it in that riwaya.
- Recitation speed: ×0.7 to ×1.5, a tenth at a time, in the Listen dialog and on the bar while a recitation plays. The reciter's pitch stays the same, and the speed you choose is kept.
- Narrators of the chains: some "ibn so-and-so" names were linked to the wrong man (a grandson, a brother or a namesake). Such a name now stays linked only when the narrator is the son of so-and-so, or al-Mizzi's own chapter of those known as "ibn so-and-so" names him; where that chapter names everyone it means, it alone decides. "His father" and "his grandfather" now follow the narrator's lineage as al-Mizzi gives it, and more long lineages and single-narrator nisbas are linked. Tahdhib al-Kamal is now read from Itqan's own copy. The narrator links pack (8 MB) downloads again once.
- The surah name in the Mushaf's top bar stays on one line beside the riwaya button.
- Five new recitations, ayah by ayah: Al-Husary (mujawwad), Al-Husary (al-Mu'allim), Abdul Basit (mujawwad), Al-Minshawi (mujawwad) and Mahmoud Ali Al-Banna. They download from Itqan's own repository, each ayah checked against its SHA-256, and can be downloaded whole from Settings > Downloads.
- The whole-surah recordings (14, riwayat included) come in 1.8.1.

## 1.7.2

- Narrators of the chains: a wider and safer reading of al-Mizzi's Tahdhib al-Kamal (both his teacher and student lists, and the chain's own "يعني" and "هو"). Confirmed names per book went from 58.5–73.8% to 74.6–86.1% (about 80% of all chain names in the nine books). A name is still coloured only when one narrator in al-Mizzi is the student of the man after him and the teacher of the man before him in that chain; every other name stays plain.
- Sharh: 21,295 hadiths now have their commentary, up from 17,755. Besides the number and the quoted text, an entry is linked when the commentator, at the opening of his comment, cites the hadith's first narrator or quotes wording found in that hadith alone, and only between two entries already confirmed. Muslim's narrations that share one number share an entry only when that entry quotes them, and the page says so. No nearest-entry fallback.
- Takhrij: each related narration shows where its chain meets this hadith's chain (the first confirmed narrator both share), for about 79% of them.
- Copy: hold a whole hadith, dhikr or dua to copy or share it with its source, as you hold an ayah in the Mushaf. Every other reading text (sharh, takhrij, rulings, narrators, tafsir, search results, About) can be selected with Android's own long press and copied.
- New packs (narrator links 8 MB, each sharh 0.4–7 MB) replace the old ones on their next download; copies are kept in Itqan's repository.
- Downloads: one page in Settings lists everything the app can download, with its size and whether it is on the phone: the Mushaf pages, the recognition, tashkeel and accurate-check models, the seven tafsir books, the hadith books, the seven commentaries, the narrator books and the 14 reciters. Download one item, or every book and model at once, pause the Mushaf or a reciter, and delete any of them. A reciter can now be downloaded whole (6,236 ayahs) for listening without the internet: from Itqan's repository a surah at a time, each ayah checked against its SHA-256. Each item can still be downloaded where it is used.
- Reciters: Abdul Basit (murattal), al-Sudais and Basfar are now copied in Itqan's repository too, so all 14 reciters play and download from it first; the original site is only a fallback. The copy had stalled because each missing file was retried at a bitrate the source doesn't have; the copier now finds each reciter's bitrate once.
- The sharh's "what comes before" line now says only that, since it can hold commentary on earlier hadiths as well as the chapter.

## 1.7.1

- All source and licence notes moved to one page: Settings, About, sources and licences.
- Narrator names are coloured only when Tahdhib al-Kamal settles them; no counts or guesses. Sharh is shown only for hadiths whose number and text match.

## 1.7.0

- Each hadith now has its own page, opened by "Sharh and takhrij" under it, with five tabs: the sharh, the takhrij, the ruling, the narrators of the chain, and your own notes. The narrators' names in the text are coloured (green and gold, one after the other) and can be tapped: a name the app matched with confidence opens his entry, another opens the chain page.
- Sharh, hadith by hadith, in seven commentaries, each an optional download of its own: Fath al-Bari by Ibn Hajar on al-Bukhari (4,992 places), al-Minhaj by al-Nawawi on Muslim (2,089), 'Awn al-Ma'bud on Abu Dawud (4,218), Tuhfat al-Ahwadhi on al-Tirmidhi (2,302), al-Sindi's notes on al-Nasa'i (2,150) and on Ibn Majah (2,245), and al-Muntaqa by al-Baji on the Muwatta (1,410 of its 1,829 hadiths). The sharh shows with its volume and page in the printed edition, the chapter heading before it on a tap, and copy and share with the reference. Where the commentator explains a few hadiths together, the nearest commentary before shows, and says so. Where the link was made by the number or the wording alone it says "approximate link". Musnad Ahmad, al-Darimi and the forties have no open commentary linked yet.
- Takhrij: the texts in the other books with the same wording, split into mutaba'at (from the same companion) and shawahid (from another companion), by the last name of each chain. It is the app's own reading, said so on the tab.
- Narrators: a narrator's page now has tabs too. The card: name and lineage, kunya, attribution, generation, Ibn Hajar's verdict, death and the books that narrate from him. Scholars' sayings: Ibn Hajar's verdict, al-Dhahabi's words in al-Kashif, and the imams' sayings in Tahdhib al-Tahdhib with the critics' names in gold (not the narrator's own name, and not a name that is only part of another, such as Ibrahim ibn Sa'd), and his teachers and students. Sources: each book's entry with its number, volume and page, to copy or share. Notes: your own. Tahdhib al-Tahdhib (8,488 narrators linked) and al-Kashif (6,531) are one optional download of 3 MB.
- Your notes on hadiths and narrators, and your hadith bookmarks, are now in the backup file.
- Reciter audio now comes from Itqan's own repository first: every ayah of 11 of the 14 reciters is copied there unchanged and checked against its SHA-256 when it downloads, and the app falls back to the original site only if our copy can't be reached. Abdul Basit, al-Sudais and Basfar are still being copied and play from the original site until the next update. Every other download in the app already comes from our repository first.
- The commentaries, Tahdhib al-Tahdhib and al-Kashif are from the OpenITI corpus, CC BY-NC-SA 4.0, credited in About; copies are kept in Itqan's repository. Each can be deleted on its own in Settings.

## 1.6.0

- Narrator biographies: Taqrib al-Tahdhib by Ibn Hajar al-'Asqalani (ed. Muhammad 'Awwama), 8,522 narrators of the six books with 3,217 cross-references, as an optional download of 1 MB (5 MB on the phone). Search by name, with or without tashkeel, "ابن" or "بن", with or without "ال" ("حجاج بن منهال" finds حجاج بن المنهال). Each entry shows Ibn Hajar's verdict in his words (coloured only to help the eye), the narrator's generation, his death, the books that narrate from him with Ibn Hajar's symbols spelled out (خ البخاري، م مسلم، ع الستة…), and the full entry to copy or share with its number in the Taqrib.
- "Narrators in the chain": a button on every hadith reads the names in its chain and shows, for each, the closest Taqrib entry, or the few it could be, or how many share the name. It goes by the name, the books each narrator is in, and the generations going down the chain. The page says plainly that it is a suggestion made by the app, to be checked.
- Musnad Ahmad (Mu'assasat al-Risala edition, as you chose, 27,490 hadiths in its companion musnads) and Sunan al-Darimi (Dar al-Ta'sil edition, 3,530 hadiths, each also with its number in the Dar al-Bashair edition) in the Hadith tab, as a second optional download of 8 MB (27 MB on the phone). Their texts have no tashkeel and no rulings, as in the source. They are in the search, and "Similar texts" links them with the other books both ways (48,545 links).
- The texts of these three books are from the OpenITI corpus, CC BY-NC-SA 4.0, credited in About; copies are kept in Itqan's repository. Each pack can be deleted on its own in Settings.
- Fix: a book's chapter list showed the app's internal numbers beside each chapter for every book after al-Bukhari (Muslim's "Belief" read 7584–8019). It now shows the hadith numbers as cited (Muslim's Belief: 8–222).

## 1.5.0

- Tafsir and i'rab, in seven books: al-Tafsir al-Muyassar, al-Mukhtasar, al-Sa'di, Ibn Kathir, al-Baghawi, al-Tabari, and the i'rab of the Quran by the Tafsir Center for Quranic Studies. Each book is an optional download of its own (from 0.6 MB for al-Muyassar to 9 MB for al-Tabari), made once, after which it works offline. Downloads resume if cut off and are checked before use.
- Hold an ayah on the Mushaf page: the ayah opens with its copy and share buttons (as before) and, under them, what the chosen book says on it, with the editors' footnotes. Switch books with the chips at the top, move to the ayah before or after with the arrows, and copy the tafsir with its reference.
- A tafsir button beside the moon on the Mushaf page shows the chosen book in place of the pages: the tafsir of the page's ayahs, each ayah in the Mushaf's script above what the book says on it, scrolling down when it's long. Swipe left and right to turn the pages as in the Mushaf; tap the button again, or Back, to return to the Mushaf on the same page. When a book explains a few ayahs together (al-Muyassar often does), they show together.
- Quran quotations inside the tafsir are green between ﴿ ﴾, and al-Sa'di's ayah numbers are marked in gold.
- The i'rab is the Tafsir Center's. Al-Da'as's i'rab has no open digital copy that may be shared, so it isn't included.
- The tafsir books can be deleted one by one in Settings. The texts are from the Tafsir Center's database (tafsir.net), CC BY 4.0, credited in About.

## 1.4.0

- A new Hadith tab: Sahih al-Bukhari, Sahih Muslim, the Sunans of Abu Dawud, at-Tirmidhi, an-Nasa'i and Ibn Majah, the Muwatta of Malik, and the forty hadiths of an-Nawawi, the forty qudsi hadiths and the forty of ad-Dehlawi: 36,104 hadiths in Arabic with full tashkeel. They are an optional download of 12 MB (57 MB on the phone), made once, after which everything works offline. The download resumes if it is cut off, and is checked before it is used.
- Browse a book by its chapters (kutub), with each hadith numbered as it is usually cited (Muslim by the Arabic edition's numbers, for example "1907").
- Search all the books or one, with or without tashkeel. Without tashkeel every spelling matches (أ إ آ ا, ى ي, ة ه); with tashkeel only the words whose tashkeel agrees with what you typed. The last word can be the start of a word, and the words found are highlighted in the text.
- Copy or share a hadith with its tashkeel and its reference, for example "[صحيح مسلم، كتاب الإمارة، رقم ١٩٠٧]". Bookmark hadiths and pick up where you stopped reading.
- "Similar texts": for 15,419 hadiths, the places in the other books where the same wording appears, found by comparing the texts. It is a pointer, not a scholar's takhrij, and the app says so.
- The texts come from the Hadith API by fawazahmed0, which is public domain (Unlicense); a copy is kept in Itqan's repository. They were compared with a second, independent digitization of the same books: the wording agrees, and the differences in tashkeel are spelling conventions.
- Each hadith of the Sunans and the Muwatta shows the scholars' rulings on it, each as that scholar's ruling: "حكم الألباني: صحيح", "حكم شعيب الأرناؤوط: إسناده حسن", with a green dot for sound and a red one for weak. The rulings are those of al-Albani, Shu'ayb al-Arna'ut, Bashar 'Awwad Ma'ruf, Salim al-Hilali and Zubair 'Ali Za'i, and are copied and shared with the hadith. Al-Albani's were checked against sunnah.com. The source also credits four editors of printed editions (Ahmad Shakir, Muhammad Fu'ad 'Abd al-Baqi, Muhammad Muhyi ad-Din 'Abd al-Hamid, Abu Ghuddah) with rulings; these match al-Albani's in 95 to 97 percent of hadiths and Ahmad Shakir is credited far past the part of at-Tirmidhi he edited, so they are not shown.
- Search the Quran: a search button beside the moon on the Mushaf page. Type a word or part of an ayah in everyday spelling, with or without tashkeel: "يا أيها الذين آمنوا" finds the 89 ayahs written يَـٰٓأَيُّهَا ٱلَّذِينَ ءَامَنُوا۟, "الصلاة" finds ٱلصَّلَوٰةَ. Typing a hamza keeps it (شيء does not find شيطان). The words found are highlighted; tap an ayah to open its Mushaf page with the ayah marked.
- Navigation now has six tabs: Today, Recite, Prayer, Hadith, Review, Progress. The hadith books can be deleted in Settings (bookmarks stay).

## 1.3.1

- "Use my location" is fast: the place your phone already knows (from the last six hours) shows at once with its prayer times, and a fresh fix then corrects it only if you are over 1 km away. Every location source is now asked at the same time instead of one after another (each had 20 seconds before), and the city list is read ahead, so naming your place costs nothing when you tap.
- A new home screen widget: a deep green card with gold, an eight-pointed star in its corner, and the launcher's own rounded corners. It shows the Hijri date, your place, the next prayer in large type with its countdown in a gold pill, and the five prayer times with the next one marked. Resize it: at 2 cells wide it keeps just the next prayer and its countdown; at 4x3 and up it adds the Gregorian date and today's wird (tap the wird to recite). It follows the phone's light and dark mode, and the widget list shows a real preview of it.

## 1.3.0

- A new Prayer tab. Prayer times for where you are, worked out on the phone with no internet: set your place once with your approximate location (asked only when you tap "Use my location") or by picking your city from a list of 13,352 cities, searchable in Arabic or English. The next prayer shows with a live countdown.
- The calculation method follows your country (the Egyptian General Authority of Survey in Egypt, Umm al-Qura in Saudi Arabia, and the usual method elsewhere), and you can choose another of 11 methods, the Hanafi Asr, and a few minutes' adjustment per prayer to match your mosque. In Ramadan, Umm al-Qura puts Isha two hours after Maghrib, as the Saudi calendar does. Times were checked against AlAdhan for 14 cities on 4 dates in a year: within 1 to 2 minutes, except Dubai, where the Adhan library adds 3 to 4 minutes of caution to sunrise and Asr.
- Adhkar from Hisn al-Muslim: 133 chapters and 301 adhkar, each with the book's reference. Tap a dhikr to count it (with a light vibration), long-press to copy or share it. Morning and evening adhkar, after prayer, sleep and waking are one tap away on the Prayer tab, and the evening adhkar come first after Asr.
- A tasbih counter: after the prayer it counts 33, 33, 34 and closes with the tahlil; or count freely.
- Qibla: the great-circle direction to the Kaaba with a compass, true north corrected for your place's magnetic declination, the compass's accuracy, how to calibrate it, and a light vibration once you face the qibla.
- Reminders, all off until you turn them on in Prayer settings: at each prayer's time (for the prayers you pick), the adhkar after the prayer, morning and evening adhkar, adhkar before sleep, a short dhikr through the day with its reference, and today's wird after Fajr. Notifications use the phone's usual sound (no adhan). Itqan sets one alarm at a time, for the nearest reminder, re-arms it after a restart or a time zone change, and asks for exact alarms so the prayer alert comes on time.
- A home screen widget with the Hijri date, the next prayer with its countdown and today's wird. It redraws only at the prayer times and at midnight.
- Navigation now has five tabs: Today, Recite, Prayer, Review, Progress.

## 1.2.6

- The Today screen now shows the Hijri date first, by the Umm al-Qura calendar used in Saudi Arabia (for example "Sunday, 4 Rajab 1448 AH"), with the Gregorian date under it in smaller type. It changes at midnight by itself, also while Itqan stays open, and is checked again whenever you come back to the app. The official start of Ramadan, Shawwal and Dhu al-Hijjah is announced by moon sighting and can differ by a day from the calendar.
- Hold an ayah on the Mushaf page to copy it or share it with another app (WhatsApp, Facebook and others, through Android's share menu). The ayah is copied as text with its full tashkeel, in the same Uthmani spelling the app recites against, with the Mushaf's pause marks, its number between the ayah-end brackets, and the surah's name and the ayah's number under it, for example "[سورة الملك، الآية ١]". Tapping an ayah still offers to recite or listen from there.
- A more accurate tashkeel check. Testing showed that the accurate check (Quran Muaalem) finds every changed haraka when it hears a whole ayah, but when it checked a word the fast check had flagged, it decided on under half of them: it heard only 2.5 seconds, it threw away a slice that started inside a word, and it used the wrong length for its model's time steps (20 ms instead of the real 40 ms), so it ignored the end of what it heard. All three are fixed, and the check of a flagged word now hears up to 4 seconds. On three ayahs of Husary with a haraka changed in each word in turn, it now confirms all 32 changed words (28 at its first try, the rest within 1.4 seconds), against 13 before, and still marks no word read right as wrong.
- A mark is cleared only when the accurate check heard the word clearly read right. Before, a word the accurate check didn't hear well enough could also clear a correct mark, and in the speed test one real mistake was cleared that way. A word it isn't sure of now keeps its mark.
- New tests on GitHub: the Today screen must show the Hijri date of the day, and again after the emulator's clock passes midnight; and a diagnosis tool that measures how the accurate check judges each word of three ayahs, used to choose the new settings.

## 1.2.5

- The two tashkeel checks now work together. The fast check listens while you recite and, when it hears a haraka read differently, marks the word lightly at once (a dashed line under it, with no alert). The accurate check (Quran Muaalem) then listens to a short stretch around that word straight away and either confirms it, and the mistake shows as usual, or clears the mark when it hears the word read right. Between those, the accurate check also listens now and then to the rest of the recitation, to catch what the fast check missed. A word the accurate check has already judged follows its answer.
- Faster answers. The accurate check of a flagged word listens only to that word, the one before it and what came after (at most 2.5 seconds of audio), a sampling check in progress stops at once so the flagged word goes first, and the fast check pauses during that answer to leave it the processor. The fast check now listens every fifth of a second instead of every third.
- On a phone where the accurate check is slow, the light mark doesn't wait long: after about one and a half accurate checks on that phone (between 1.5 and 4 seconds) the mistake shows on the fast check's finding alone, and is taken off again if the accurate check then hears the word read right.
- The accurate check is on by default. Before its model is downloaded the first time, Itqan shows its size (372 MB) and the model's notice, and downloads only once you agree. The Recite screen shows a note with a Download button while the model isn't on the phone.
- The "Help improve Tilawa" section is gone, and Itqan sends nothing about your recitation anywhere.
- A cut-off download of the accurate model resumes from where it stopped (on the next try or the next launch), instead of starting over.
- Much less memory for the accurate check. On the test emulator it grew to almost 2 GB after long ayahs and the app was closed by Android; it now frees its working memory after each check, hears at most the last 12 seconds once an ayah ends (the checks during the ayah heard the rest), and the model itself is freed when Itqan goes to the background.
- Android's automatic backup now saves only Itqan's settings and progress, not the downloaded models, which are too large for it.
- On narrow phones, the Recite title no longer breaks over two lines, and the Mushaf's Listen and Recite buttons no longer cut their labels.
- New checks on GitHub for every change: an emulator opens every screen in Arabic and English, light, dark and landscape, takes screenshots, and measures start time and memory; the speed test now measures each tashkeel check alone and the two linked.
- This release was built and tested on GitHub. It was not tried on a phone before release.

## 1.2.4

- New optional accurate tashkeel check (in Settings, under the tashkeel check, off by default). After each ayah it listens to the ayah again with Quran Muaalem, a large open model trained on Quran recitation, and marks any haraka it finds read differently, beside the fast check that runs while you recite. It is slower and is downloaded once (372 MB); Settings shows the size and a notice before anything is downloaded, and the model can be deleted from the same place.
- Quran Muaalem was converted to run on the phone and compressed: its weights are stored in 4 bits (in blocks of 128), which brings the download from 652 MB with 8-bit weights to 372 MB, with exactly the same output as the full model on 36 test recitations (four reciters, 1,940 phonemes, 644 vowels). On GitHub's computers it needs about 0.4 seconds per second of recitation with two threads, against 0.27 for the 8-bit model, so it is a little slower in exchange for being much smaller. Dropping layers to make it smaller still was tried and broke the output, so it was not used.
- The model's license asks every app that uses it to show this notice, which Itqan shows before the download and in About: "This Quranic Teacher is an artificial-intelligence model that may make mistakes. It is intended for assistance only and must not be relied upon. It is not a replacement for a proficient, authorized teacher, because the Quran is only received through oral transmission (mushafahah)."
- Itqan now downloads its models from copies kept with the app's own source on GitHub (the recitation model and its reference from Tilawa, the tashkeel model from HisnLabs, the accurate model and the Mushaf fonts), each checked against its SHA-256, and falls back to the original sites if a copy can't be reached.
- A notebook for Google Colab (training/distill.ipynb, with step-by-step instructions in Arabic in training/README.md) trains a much smaller model that learns from Quran Muaalem, for a future accurate check that is light enough to run while reciting.
- This release was built and tested on GitHub. It was not tried on a phone before release; the accurate check's speed was measured on GitHub's computers, and a phone is likely two to three times slower.

## 1.2.3

- Reciting goes on across pages. When the last ayah of the page is recited, the page turns by itself (or the two facing pages, in landscape) and the recitation goes on with the next page without stopping, through the end of a surah into the next one. The microphone keeps listening the whole time, so the words said while the page turns are heard too. The summary at the end counts every page of the take. A switch in Settings (Mushaf) turns this off; review rounds keep their own order.
- Pages turn by swiping left and right while reciting too, as in the reading view, in the Mushaf's direction. A swiped page becomes the passage to recite. While listening, the page follows the reciter and can't be swiped away by mistake.
- Faster tashkeel check. It now listens every third of a second to the last few seconds of the recitation, a little past the word the recognition engine has reached, instead of waiting for the engine to place the reader on each word (the engine is about a second behind the voice). It uses three processor threads on phones with eight cores. It judges each vowel against the one written: a haraka counts as wrong only when the model clearly prefers another one, which also lets it catch a wrong haraka read less loudly.
- A status line under the page while reciting says whether the tashkeel check is running in this take, how many checks ran and how long the last one took. When the tashkeel model isn't downloaded yet, a note with a Download button says so before you start.
- Listen and repeat plays the ayahs one after another with no break when an ayah is played once: each next ayah is ready before the current one ends. A short pause is kept before a repeat and between rounds.
- New reciters: Ali Abdullah Jaber, Yasser Al-Dosari, Nasser Al-Qatami and Saud Al-Shuraim, from EveryAyah (one file per ayah). Muhammad Ayyub was already there. Bader Al-Turki has no per-ayah recording on an open source, so he isn't included.
- Word mistakes: the time they take is set by the recognition engine, which waits to hear enough of the next sounds to be sure. No open on-phone model was found that is both faster and as accurate.
- This release was built and tested on GitHub. It was not tried on a phone before release, and the new reciters' audio couldn't be tried from the build machine.

## 1.2.2

- The first signed release of Itqan. It installs as its own app, "إتقان" / "Itqan", beside the preview builds, and from now on updates itself from Settings > Updates to each new signed release. The preview ("إتقان (تجريبي)") can be uninstalled once this one is installed; its progress and downloads stay with it, so the Mushaf and the models download again once in the signed app.
- Faster tashkeel alerts. A word read with another haraka is now checked about a third of a second after it is said, instead of waiting until the next word is finished, and each check listens only to the newest words instead of the whole ayah so far, so it takes about a quarter of the time and leaves the processor to the recitation engine. On an Android emulator with real recitation (Al-Husary, Surat Al-Mulk), a tashkeel mistake now shows 0.5 to 0.9 seconds after the word, down from 1.5 to 2.9 seconds, with no false alarms on correct recitation before or after. Long ayahs, which were too long to check whole, are now checked too.
- Word mistakes: on the same test a wrong word shows 2 to 3.7 seconds after it starts. Nearly all of that is the recognition engine making sure; the app adds a few hundredths of a second. A clear wrong word that waits for a second look now waits 0.2 seconds instead of 0.35.
- A smaller mistake note: one line under the page with a coloured dot, the mistake, a short "retry" button and a close button, and it hides itself after six seconds. Tap the coloured word for the full explanation and the listen button.
- Dark mode: every text and icon is readable on dark screens, including Settings, and the green used for text is lighter in dark mode.
- Night reading for the Mushaf, on its own switch (Settings, and the moon button above the page): a black page with white text, an orange surah frame, green ayah markers and a light gray page number, whatever the app's own theme. The red and violet mistake colours stay clear on it.
- Downloads are kept through updates: the Mushaf, the recitation model and the tashkeel model already were, and reciter audio now moves from the phone's cache (which Android may clear) to the app's own storage. An older tashkeel model file or a half-finished download is removed. After each update a short note says everything was kept, or lists what still needs downloading and its size, with a button to download it now.
- Backup: Settings > Backup saves your progress, plan, mistake history and settings to a file you choose, and restores them from one, for a new phone or a reinstall.
- A new speed test runs on an Android emulator on GitHub for each change to recognition, with the figures shown on the run. A phone's figures differ from an emulator's.
- This release was built and tested on GitHub. It was not tried on a phone before release.

## 1.2.1

- Update popup: Itqan now checks for a new version each time it is opened (and again when you come back to it after six hours), and shows "Update available" with the choice to update now or later.
- The downloaded update is kept in the app's own storage. When Android asks you to allow installing apps from Itqan and you come back from Settings, the file is still there and the install continues by itself, even if Android closed the app meanwhile. A kept file is checked against its SHA-256 again before it is used.
- The install no longer stays on "opening the install package". Android was blocking Itqan from opening its install screen from the background; the screen is now opened from the app itself. If it still doesn't appear after a few seconds, a new button installs the update with Android's own package installer instead.
- Tashkeel mistakes are now checked during the ayah, on the words heard so far, instead of only when the ayah ends. A wrong haraka is shown about one word after it, plus the moment the on-phone model takes to check it. Word mistakes show as soon as the recognition engine is sure of them, and a left-out word shows once the next word is recited.
- Two colours for mistakes, readable in light and dark: red for a mistake in the word, violet for a mistake in the tashkeel, with a small legend under the page while there are mistakes.
- Tap a coloured mistake, on the Mushaf page or in the text, to see what went wrong: the word as in the Mushaf, what was heard instead when the engine gives it, or which haraka was read on which letter and the right one, with a button to listen to the ayah by your reciter (after you stop reciting, so the microphone doesn't hear it).
- Builds 1.2.0 and older can't update to this version reliably from inside the app (that is the problem fixed here): install 1.2.1 once from the releases page, and later versions arrive through the in-app updater.
- This release was built and tested on GitHub. It was not tried on a phone before release.

## 1.2.0

- Dark mode. By default Itqan now follows the phone's own dark mode setting. A new "Appearance" choice in Settings picks System, Light or Dark, and the app switches at once.
- In dark mode every screen turns dark, the Mushaf pages included: a near-black page, the Quran text in a soft light colour, the surah frames in gold, and the same green, gold and red highlights while reciting, lifted so they stay easy to read. The status and navigation bars follow.
- A new test checks that the text, the mistake colours and the gold frames keep enough contrast in both light and dark.
- This release was built and tested on GitHub. It was not tried on a phone before release.

## 1.1.0

- In-app update fixed. "Check for updates" said the releases page could not be reached, because the app asked GitHub only for the latest full release, and every Itqan build so far is a preview (a GitHub prerelease), which that address leaves out. The app now reads the list of releases and takes the newest preview, so a preview updates itself to the next preview. The signed app, once released, will take only signed releases.
- If GitHub's API can't be reached or limits requests from the network, the app reads the release feed on github.com instead and downloads the APK from its usual address, still checked against its SHA-256.
- When an update fails, the message now says why (no internet, timed out, secure connection failed, GitHub asking to wait, or the server's answer code), and a new button opens the releases page in the browser to download the APK by hand.
- Builds 1.0.12 and older can't update to this version from inside the app (that is the problem fixed here): install 1.1.0 once from the releases page, and later versions arrive through the in-app updater.
- This release was built and tested on GitHub, and the release list was checked against the repository's real releases. It was not tried on a phone before release.

## 1.0.12

- Landscape and tablets: the Mushaf pages now fill their width instead of shrinking to the screen's low height, in reading and in recitation. The text is about three times larger in landscape reading on a phone (about the size it has in portrait), with the exact 15-line page as printed. A tall page scrolls up and down, and it follows by itself the ayah being played, the word being recited, or the covered ayah due next in Hide mode.
- A magnifier button in the Mushaf's top row and in the recitation controls switches between filling the width and seeing the whole page at once. The same choice is in Settings ("Large pages in landscape"), on by default.
- Mushaf in landscape: the title, juz and hizb now share one low row with the listen, recite, zoom and go-to buttons, and the two big buttons at the bottom are gone, so the pages get almost the whole height.
- Recite in landscape: the control column is narrower (280 dp instead of 340), the mode switch sits on its own row, and the column folds into a thin strip (microphone, listen, hint in Hide mode, and a button to open it) while you recite, then opens again with the result when you stop. It can also be folded or opened by hand.
- Landscape: the tabs (Today, Recite, Review, Progress) move to a strip at the side instead of the bottom, to keep the height for the pages.
- This release was built and tested on GitHub, and the page sizes were checked on a drawing of a 2400 by 978 screen like a Galaxy M52 in landscape. It was not tried on a phone before release.

## 1.0.11

- Every screen (Today, Recite, Hide, Free mode, Review, Progress, the Mushaf, Settings and the other full screens) now sits below the phone's status bar: the clock, signal, network and battery icons no longer cover the top of the app. The system now lays the app out between the status bar and the navigation bar itself, instead of the app padding each screen, which didn't work on every phone.
- Mushaf download: the whole Mushaf now comes in 8 zip packs (about 130 MB in all) instead of 604 separate files, three packs at a time. A pack that stops halfway resumes from where it stopped, also after the app is closed. Every font is still checked against its exact size and SHA-256 before it is kept, and any page a pack didn't bring is then fetched on its own as before.
- Mushaf download: the card now shows the download speed and the percentage, and when something goes wrong it says why in plain words (no internet, the connection timed out or dropped, a damaged file, the server's answer code, or not enough free space).
- This release was built and tested on GitHub, and the packs were checked to download, resume and match every font from GitHub's servers. It was not tried on a phone before release: the screen top on a Galaxy and the download speed on a mobile network still need checking.

## 1.0.10

- Recite: recitation now happens on the Mushaf page itself, exactly as printed: the whole page in portrait, and two facing pages in landscape or on a tablet (with the controls in a column beside the pages in landscape), instead of the page split into portions. The words light up green as you recite them, the current word is shaded gold, a mistake turns red with a red line under it and a short red flash, and tajweed notes get a dotted gold line. The Mushaf turns to the next page by itself as you go on. Words outside the passage are dimmed.
- Hide mode on the page: each ayah of the passage is covered by a box on its own lines until you recite it from memory; the next ayah due is the gold box with a dashed edge, and a hint shows its first words (or, after too many tries, the words up to the mistake) in gold in their place on the page. Ayah-end markers stay visible.
- Recite: the passage chips are now the surah's pages (or two-page spreads), so you recite a page at a time. Choosing a surah starts at its first page. "Recite the page" in the Mushaf takes both facing pages in two-page mode.
- Until a page's font is on the phone, recitation shows the ayahs as text as before, and switches to the page once it is ready. Free recitation keeps the text view.
- Mushaf download: the whole Mushaf (604 page fonts, about 198 MB) now downloads once, on the first launch, with a progress bar on the Today screen, in the Mushaf and in Settings. It can be paused and resumed, and it continues where it stopped after a dropped connection or the next time the app opens. Fonts already downloaded in 1.0.9 are kept.
- Mushaf download: each font is now tried from three places in turn, this app's own GitHub release, GitHub's raw file server and the jsDelivr CDN, so one address that is blocked or slow on a network no longer stops the page. Every file is checked against its exact size and SHA-256 before it is kept, and a failed download now says why (for example the HTTP status).
- Mushaf and other full screens (Settings, About, Mistake history): the top no longer runs under the phone's status bar, and the bottom stays clear of the navigation bar.
- This release was built and tested on GitHub, but it was not tried on a phone before release: the download on a mobile network, the page view while reciting, and the screen edges on a real device still need checking.

## 1.0.9

- Mushaf: every page now matches the printed Madinah Mushaf (King Fahd Complex, 1421 H): the same 15 lines, each with the same words, in the Complex's own calligraphy font for that page, with the ornamented surah titles and the basmala as printed. Pages 1 and 2 sit in the middle of the page as in print. The page is scaled to fit the screen, and tapping an ayah and the shading of the ayah being played work as before. The two facing pages in landscape or on a tablet use the new pages too.
- Mushaf: each page's font (about 340 KB) downloads the first time the page opens and then stays on the phone; the next pages download in the background. Without the internet, a page that hasn't downloaded yet shows its ayahs in the app's font with a button to try again.
- Mushaf: page boundaries now follow the 1421 H print everywhere in the app (Go to, Listen to the page, Recite the page). 25 pages, most of them in Juz 29 and 30, start an ayah or a few earlier or later than in 1.0.8.
- This release was built and tested on GitHub, and the page drawing was checked in pictures made on a computer with the same fonts, but it was not tried on a phone before release.

## 1.0.8

- Mushaf: a new page view of the Madani Mushaf, 604 pages, each with the same ayahs as the printed page, with surah titles, the basmala, juz and hizb. Swipe to turn pages, Go to a surah or juz, and the last page opens again next time. Tap an ayah to recite or listen from it. The text is set in the app's font and fitted to the screen, so the lines don't match the printed Mushaf line for line.
- Mushaf: two facing pages, like an open Mushaf, in landscape or on a tablet, with the odd page on the right. It's on by default and can be turned off in Settings.
- Listen and repeat: play an ayah or a range in a reciter's voice, each ayah 1, 3, 5 or 10 times and the whole range up to 5 times, with the ayah playing highlighted. Ten reciters to choose from. Each ayah needs the internet the first time it plays, then stays on the phone. Playback stops when you start reciting or leave the screen.
- Mistake history: every ayah with a mistake is kept, the most missed first, until you recite it correctly 3 times. One tap starts a review of the most missed ayahs in Hide mode, passage by passage.
- Memorization goal: choose a juz or the whole Quran and a time (1 month to 2 years). Itqan works out the words to memorize each day and lists today's portions on the Today screen.
- Streak: Today shows the days in a row with a recitation and the longest run, and the daily reminder mentions the streak. If the reminder is off, Today offers to turn it on.
- Harakat check: now on by default, also for those who had it off in 1.0.7 (it can be turned off in Settings). Its model (about 23 MB) downloads in the background on first launch; reciting works normally until it's ready, and the Recite screen shows the download.
- This release was built and tested on GitHub, but the new screens, the audio and the two-page view were not tried on a phone before release.

## 1.0.7

- Recite: an experimental harakat check, off by default (Settings, "Harakat check (experimental)"). After each ayah, an on-device model (HisnLabs Tajweed v2, Apache 2.0) listens to that ayah again and compares the short vowel on each letter (fatha, damma, kasra) with the Mushaf. A letter read clearly with another haraka counts as a real mistake: the same vibration and tone, the word underlined, and the ayah doesn't count as clean.
- Hide mode: a haraka mistake covers the ayah again and counts as a failed try, with the hint after three tries, like other mistakes. The take doesn't end by itself while one is showing.
- The model (about 23 MB) downloads the first time the check is turned on, then works offline. Settings shows the download and a Try again button if it fails.
- Limits: the check runs once the ayah is over (when you start the next ayah, or at the end), not mid-word. It judges only clear vowel changes, not madd, ghunna or letters (the tajweed notes still cover those). The last letter of an ayah is not judged, since stopping changes it. Ayahs longer than about 28 seconds are not checked yet. The model can still mark a correct word now and then.
- This release was built and tested on GitHub, but the model itself was not run on a phone before release.

## 1.0.6

- Hide mode: a mistake no longer uncovers the ayah. You get the usual vibration and tone and a short note that there is a mistake in this ayah, without naming the word, so you can try again from memory.
- Hide mode: after three failed tries at the same ayah, the next mistake shows a hint automatically: the ayah up to the word where it went wrong. If you already tapped Hint, it stays as you set it. The note says which try it was.

## 1.0.5

- Recite: a new "Mistake detection speed" setting with three choices. Instant (the new default) shows a wrong or added word the moment the engine's sound-by-sound comparison with the expected text clearly goes off, with no extra wait. Balanced is the 1.0.4 behaviour: a less clear suspicion waits one model step (about a third of a second). After confirmation is the older, slower path that waits until you start the next word; choose it if marks appear and then go away too often.
- In Instant mode, a suspicion that is less clear still waits one step, so a passing sound doesn't flag a correct word.
- The hidden speed screen now groups alerts by detection speed, with the average time from the start of the word and from the first suspicion, and counts the marks that appeared and were taken back, so the modes can be compared on the same phone.
- The app already runs Tilawa's smallest int8 (compressed) model on phones; this release does not change the model.

## 1.0.4

- Recite: a wrong or added word is now flagged as soon as the engine suspects it and the suspicion holds for about a third of a second, instead of waiting until you start the next word. If the engine changes its mind, the mark comes off and doesn't count.
- Recite: stronger alerts. A new "Alert strength" setting (soft, medium, strong; strong by default). Strong is two long full-strength vibration pulses and a loud double beep on the alarm volume, so it is heard even with the media volume down.
- Recite: a newly caught mistake flashes red on the word before settling to the usual red marking.
- A hidden speed screen (tap the version in Settings seven times) shows how far the engine trails the microphone on this phone and how long each mistake alert took, in milliseconds. Nothing is saved or sent.

## 1.0.3

- Recite: an experimental tajweed check, off by default (Settings, "Tajweed check (experimental)"). It uses Tilawa's pronunciation mode to give gentle notes on harakat, letter articulation (makharij) for commonly confused letters, madd that is too short, an unclear shadda, ghunna, tafkheem and qalqalah.
- Tajweed notes are hints only: a dotted gold line under the word and a soft note card. They never count as mistakes, never vibrate or sound, and never stop or change the recitation. The take summary shows how many notes there were.

## 1.0.2

- Recite: faster recognition. The model now runs on several processor cores, is loaded when the app opens and warmed up once, and the microphone sends audio in smaller pieces, so words turn green sooner and the delay no longer builds up during a long recitation.
- Recite: mistakes are caught sooner and more strictly. A mistake is confirmed as soon as you start the next word (it used to wait 2.5 seconds), the confidence bar is lower, and a mistake you correct yourself still counts against the ayah.
- Recite: skipping words or a whole ayah inside the passage is shown at once, instead of an ayah or two later.
- Recite: a short vibration and a soft tone the moment a mistake is caught, or when you start reciting from outside the passage. Both can be turned off in Settings.
- Recite: the text now glides to the ayah you are reciting, words change colour smoothly, and the screen no longer redraws the whole Mushaf with every movement of the sound level.

## 1.0.1

- Recite: recitation from outside the chosen passage is now recognised. The app shows the ayah you actually recited, says it isn't from the passage, and lets you start again from where you were.
- Recite: a new Free mode recognises any ayah from anywhere in the Quran and follows it word by word.
- Recite: words turn green as you recite them, a cleanly recited ayah gets a green background, and a mistake is shown in red with a plain message (wrong, missing or added word) and a "try again from this ayah" button.
- Recite: clear status while listening: starting the microphone, a live sound level, finding your place, following you in ayah N, and a warning when no sound reaches the microphone. Errors now say what went wrong instead of failing silently.
- The screen stays on while you recite.
- Preview builds are signed with one fixed test key, so later previews install over this one.

## 1.0.0

- First release of Itqan.
- Today: daily wird and today's reviews.
- Recite: the Mushaf text follows your recitation word by word and marks mistakes, on the phone, with Tilawa.
- Hide mode for reciting from memory, with a first-word hint.
- Review with spaced repetition, and a progress screen for the 30 juz.
- Daily reminder, Arabic and English interface, adjustable Mushaf text size.
- Built-in updater: checks GitHub releases, downloads, verifies the SHA-256 and installs.
