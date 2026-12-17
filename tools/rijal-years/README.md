# Narrator years in numbers

The narrator pages show a year written in words ("سنة إحدى ومائة") with its number beside it ("(١٠١ هـ)"), without
changing the book's words, and only where the reading is certain.

- `arnum.py` reads every "سنة <number>" in a text. The app's reader (`hadith/HijriYears.kt`) is the same, and
  `RijalYearsTest` holds the two to the same answers.
- Tahdhib al-Tahdhib and Tahdhib al-Kamal: the app reads them on the phone and shows a number only where the hundreds
  are written out and the phrase isn't half of "this year or that one".
- Taqrib al-Tahdhib: most years are written without their hundreds. Ibn Hajar's rule in his introduction puts the
  1st-2nd generations before 100, the 3rd-8th after 100 and the 9th-12th after 200, but he doesn't always say where a
  man breaks it (Sa'id ibn Jubayr, 3rd generation, died 95). So `taqrib_years.py` keeps a year read by the rule only
  when al-Kashif, Tahdhib al-Tahdhib or Tahdhib al-Kamal puts the same man's death in the same century and within 15
  years. Where one of them gives the whole year ending in the very units and tens the Taqrib wrote, in another century
  or for a man with no generation in the pack, that year is used (Sa'id ibn Jubayr: 95). A bare unit ("مات سنة سبع")
  needs the very same year in another book, and after another year ("مات سنة خمس وثمانين وقيل سنة ست") it keeps that
  year's tens (186). Tahdhib al-Tahdhib's printed text gives many years in digits ("مات سنة 284"); three-digit years
  after a word for death count too. The result is `app/src/main/assets/rijal/taqrib_years.json`, made for the narrator
  pack it names.
- A bare unit before "or" ("سنة سبع أو ثمان وثلاثين") is half of a range and gets no number; a whole number before
  "or" ("سنة سبع عشرة أو بعدها") is read as written.

```
python3 taqrib_years.py rijal-v2.db rijal-more-v2.db isnad-v2.db taqrib_years.json taqrib_review.json
python3 review_sheet.py taqrib_review.json rijal-more-v2.db isnad-v2.db narrator-years-review.xlsx
```

Everything left as written goes on the review sheet (narrator-years-review.xlsx) with the reason.
