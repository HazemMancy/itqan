#!/usr/bin/env python3
"""Adds one officially announced Hijri month start to app/src/main/assets/hijri/months.json.

    python3 tools/hijri/add_month.py EG 1448 8 2027-01-09 https://www.dar-alifta.org/ar/articles/details/NNNNN/

COUNTRY is EG (Dar al-Ifta's crescent statement) or SA (the Umm al-Qura gazette: Umm al-Qura calendar months and the
Supreme Court's sighting statements). The month must be 29 or 30 days after the country's previous announced month
(or 29-30 days per month when months are skipped), the link https. The file's "updated" time is set to now, so phones
that read the file from the repository take the new copy. Nothing is written if a check fails. With --check it only
checks the file as it stands.
"""
import datetime
import json
import os
import re
import sys

PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "app", "src", "main", "assets", "hijri", "months.json")


def check(data):
    assert data.get("format") == 1, "format"
    assert re.fullmatch(r"\d{4}-\d\d-\d\dT\d\d:\d\d:\d\dZ", data.get("updated", "")), "updated"
    for country, months in data["countries"].items():
        assert re.fullmatch(r"[A-Z]{2}", country), country
        prev = None
        for m in months:
            assert set(m) == {"year", "month", "start", "source"}, m
            assert 1400 <= m["year"] <= 1600 and 1 <= m["month"] <= 12, m
            assert m["source"].startswith("https://"), m
            start = datetime.date.fromisoformat(m["start"])
            if prev:
                n = (m["year"] * 12 + m["month"]) - (prev[0]["year"] * 12 + prev[0]["month"])
                days = (start - prev[1]).days
                assert n >= 1, f"{country} {m['year']}/{m['month']} out of order"
                assert 29 * n <= days <= 30 * n, f"{country} {prev[0]['year']}/{prev[0]['month']} to {m['year']}/{m['month']}: {days} days"
            prev = (m, start)


def main(argv):
    with open(PATH, encoding="utf-8") as f:
        data = json.load(f)
    if argv[1:] == ["--check"]:
        check(data)
        print("ok")
        return
    if len(argv) != 6:
        sys.exit(__doc__)
    country, year, month, start, source = argv[1], int(argv[2]), int(argv[3]), argv[4], argv[5]
    assert country in ("EG", "SA"), "country must be EG or SA"
    datetime.date.fromisoformat(start)
    months = data["countries"].setdefault(country, [])
    old = next((m for m in months if m["year"] == year and m["month"] == month), None)
    entry = {"year": year, "month": month, "start": start, "source": source}
    if old == entry:
        print("already there")
        return
    if old:
        months.remove(old)
    months.append(entry)
    months.sort(key=lambda m: (m["year"], m["month"]))
    data["updated"] = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    check(data)
    text = "{\n  \"format\": 1,\n  \"updated\": \"%s\",\n  \"countries\": {\n" % data["updated"]
    parts = []
    for c in sorted(data["countries"]):
        rows = ",\n".join("      " + json.dumps(m, ensure_ascii=False) for m in data["countries"][c])
        parts.append("    \"%s\": [\n%s\n    ]" % (c, rows))
    text += ",\n".join(parts) + "\n  }\n}\n"
    check(json.loads(text))
    with open(PATH + ".part", "w", encoding="utf-8") as f:
        f.write(text)
    os.replace(PATH + ".part", PATH)
    print(("replaced" if old else "added"), country, year, month, start)


if __name__ == "__main__":
    main(sys.argv)
