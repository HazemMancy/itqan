"""Builds narrator-years-review.xlsx: every year phrase in the narrator books that is left without a number, with why.

Usage: review_sheet.py taqrib_review.json rijal-more.db isnad.db out.xlsx
"""
import json
import os
import sqlite3
import sys

from openpyxl import Workbook
from openpyxl.styles import Alignment, Font, PatternFill

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from arnum import phrases  # noqa: E402

FONT = Font(name='Arial', size=11)
HEAD = Font(name='Arial', size=11, bold=True, color='FFFFFF')
FILL = PatternFill('solid', fgColor='1F6B4A')
WRAP = Alignment(wrap_text=True, vertical='top', horizontal='right')

NOTES = [
    'لم يُضف رقم بجوار أي سنة في هذين الجدولين؛ تبقى كما كتبها المصنف.',
    'التقريب: السنة بلا مئة تُقرأ بقاعدة ابن حجر في مقدمته (الطبقتان 1-2 قبل المئة، 3-8 بعد المئة، 9-12 بعد المئتين)، '
    'ولا يُعرض الرقم إلا إذا وافق الكاشف أو تهذيب التهذيب أو تهذيب الكمال القرنَ نفسه للراوي نفسه في حدود 15 سنة. '
    'وإذا ذكر الكاشف أو تهذيب التهذيب أو تهذيب الكمال السنة كاملة بآحادها وعشراتها نفسها في قرن آخر غير قرن القاعدة '
    '(مثل سعيد بن جبير، من الثالثة، قتل سنة 95) عُرضت تلك السنة.',
    'التقريب: السنة المكتوبة آحادًا فقط ("مات سنة سبع") لا تُعرض إلا إذا ذكر مصدر آخر السنة نفسها تمامًا، '
    'وإذا جاءت بعد سنة أخرى ("مات سنة خمس وثمانين وقيل سنة ست") أخذت عشراتها.',
    'عمود "السنة على قاعدة ابن حجر" تطبيق آلي للقاعدة وليس قراءة مؤكدة؛ والرقم 200 فيه من الطبقة (9-12)، لا من كلمة "مات".',
    'الأعمدة "ما وُجد في المصادر" تذكر ما قرأه البرنامج في الكاشف وتهذيب التهذيب وتهذيب الكمال لهذا الراوي.',
    'تهذيب التهذيب وتهذيب الكمال: لا يُعرض رقم إلا لعبارة مكتوبة فيها المئة صراحة، وليست آحادًا تأتي عشراتها بعد "أو".',
    'أداة البناء في المستودع: tools/rijal-years.',
]


def sheet(wb, title, head, rows, widths):
    ws = wb.create_sheet(title)
    ws.sheet_view.rightToLeft = True
    ws.append(head)
    for c in ws[1]:
        c.font, c.fill, c.alignment = HEAD, FILL, WRAP
    for r in rows:
        ws.append(r)
    for row in ws.iter_rows(min_row=2):
        for c in row:
            c.font, c.alignment = FONT, WRAP
    for col, w in zip('ABCDEFG', widths):
        ws.column_dimensions[col].width = w
    ws.freeze_panes = 'A2'
    return ws


def main(review_json, more, isnad, out):
    review = json.load(open(review_json, encoding='utf-8'))
    wb = Workbook()
    wb.remove(wb.active)
    sheet(wb, 'التقريب',
          ['رقم الترجمة في التقريب', 'الاسم', 'الطبقة', 'نص الوفاة كما في الكتاب', 'العبارة',
           'السنة على قاعدة ابن حجر (غير مؤكدة)', 'سبب تركها بلا رقم وما وُجد في المصادر'],
          [[str(num), name, tab, died, ph, val if val != '' else None, why]
           for nid, num, name, tab, died, ph, val, why in review],
          [12, 40, 8, 35, 18, 14, 60])
    rows = []
    books = [('تهذيب التهذيب', sqlite3.connect(more).execute("select num, text from entry where book = 'tahdhib' order by narrator")),
             ('تهذيب الكمال', sqlite3.connect(isnad).execute("select num, text from kamal order by id"))]
    for book, cur in books:
        for num, text in cur:
            for a, b, v, has_h, ok, parts in phrases(text):
                if has_h and ok:
                    continue
                why = 'جزء من مدى بين سنتين أو أكثر' if not ok else 'المئة غير مكتوبة في العبارة'
                rows.append([book, num, text[:120], text[a:b], text[max(0, a - 50):b + 40], why])
    sheet(wb, 'تهذيب التهذيب والكمال', ['الكتاب', 'رقم الترجمة', 'الاسم', 'العبارة', 'السياق', 'سبب تركها بلا رقم'],
          rows, [14, 10, 40, 18, 60, 30])
    ws = wb.create_sheet('ملاحظات')
    ws.sheet_view.rightToLeft = True
    for n in NOTES:
        ws.append([n])
    for row in ws.iter_rows():
        for c in row:
            c.font, c.alignment = FONT, WRAP
    ws.column_dimensions['A'].width = 120
    wb.save(out)
    print('taqrib rows:', len(review), 'tahdhib/kamal rows:', len(rows))


if __name__ == '__main__':
    main(*sys.argv[1:5])
