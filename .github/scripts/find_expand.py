"""Prints the centre "x y" of the notification expand button nearest (by height) to the node whose resource-id ends
with the given id, in a uiautomator dump. Exits 1 if either is missing."""
import re
import sys
import xml.etree.ElementTree as ET

path, rid = sys.argv[1], sys.argv[2]


def box(node):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    return tuple(map(int, m.groups())) if m else None


nodes = list(ET.parse(path).getroot().iter("node"))
anchor = next((box(n) for n in nodes if n.get("resource-id", "").endswith(":id/" + rid) and box(n)), None)
if anchor is None:
    sys.exit(1)
ay = (anchor[1] + anchor[3]) / 2
best = None
for n in nodes:
    if n.get("resource-id") == "android:id/expand_button" and box(n):
        b = box(n)
        d = abs((b[1] + b[3]) / 2 - ay)
        if best is None or d < best[0]:
            best = (d, b)
if best is None or best[0] > 200:
    sys.exit(1)
x1, y1, x2, y2 = best[1]
print((x1 + x2) // 2, (y1 + y2) // 2)
