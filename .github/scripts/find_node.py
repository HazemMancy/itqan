"""Prints the centre "x y" of the first node (or the Nth, with a third argument) in a uiautomator dump whose text or
content-desc equals the label."""
import re
import sys
import xml.etree.ElementTree as ET

path, label = sys.argv[1], sys.argv[2]
nth = int(sys.argv[3]) if len(sys.argv) > 3 else 1
root = ET.parse(path).getroot()
for node in root.iter("node"):
    if label in (node.get("text"), node.get("content-desc")):
        nth -= 1
        if nth > 0:
            continue
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
        if m:
            x1, y1, x2, y2 = map(int, m.groups())
            print((x1 + x2) // 2, (y1 + y2) // 2)
            sys.exit(0)
sys.exit(1)
