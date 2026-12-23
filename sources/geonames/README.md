# GeoNames (CC BY 4.0)

The inputs of Itqan's offline city list for prayer times (app/src/main/assets/salah/cities.tsv on main), downloaded
from https://download.geonames.org/export/dump/ on 23 Dec 2026 by the "Prayer cities" workflow:

- `cities1000.zip`: every place of 1,000 people or more, with its feature code (PPLC capital, PPLA seat of a
  first-order division).
- `admin1CodesASCII.txt`: the first-order divisions (governorates, provinces, emirates, states).
- `admin1-ar.tsv`: the preferred Arabic name of each division, cut from alternateNamesV2.zip.
- `ar-names.tsv.gz`: every Arabic name in alternateNamesV2.zip (geonameid, name, preferred, short, colloquial,
  historic).

`.github/scripts/cities.py` on main builds the list from these four files. GeoNames is licensed under the Creative
Commons Attribution 4.0 License (https://creativecommons.org/licenses/by/4.0/), credited in the app's About page.
