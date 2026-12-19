"""Prints "on" or "off" for the switch on the row whose text or content-desc equals the label, in a uiautomator dump:
the label's own checkable ancestor, or else a checkable node on the same line. Exits 1 when none is found."""
import re
import sys
import xml.etree.ElementTree as ET

path, label = sys.argv[1], sys.argv[2]
root = ET.parse(path).getroot()
parent = {c: p for p in root.iter() for c in p}


def box(n):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    return tuple(map(int, m.groups())) if m else None


hit = next((n for n in root.iter("node") if label in (n.get("text"), n.get("content-desc"))), None)
if hit is None:
    sys.exit(1)
n = hit
while n is not None:
    if n.get("checkable") == "true":
        print("on" if n.get("checked") == "true" else "off")
        sys.exit(0)
    n = parent.get(n)
# A row whose description runs over several lines centres its switch on the whole row, below the label's line: look in
# the label's row (its ancestors, up to three levels) for the one switch it holds.
n = parent.get(hit)
for _ in range(3):
    if n is None:
        break
    sw = [c for c in n.iter("node") if c.get("checkable") == "true"]
    if len(sw) == 1:
        print("on" if sw[0].get("checked") == "true" else "off")
        sys.exit(0)
    if len(sw) > 1:
        break
    n = parent.get(n)
b = box(hit)
for n in root.iter("node"):
    o = box(n)
    if n.get("checkable") == "true" and b and o and o[1] < b[3] and o[3] > b[1]:
        print("on" if n.get("checked") == "true" else "off")
        sys.exit(0)
sys.exit(1)
