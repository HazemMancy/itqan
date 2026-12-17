"""Prints the centre "x y" of the first node whose text or content-desc equals the label and that lies below the
node whose text equals the anchor, in a uiautomator dump."""
import re
import sys
import xml.etree.ElementTree as ET

path, anchor, label = sys.argv[1], sys.argv[2], sys.argv[3]
nodes = []
for node in ET.parse(path).getroot().iter("node"):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    if m:
        nodes.append((node.get("text"), node.get("content-desc"), tuple(map(int, m.groups()))))
top = next((b[3] for t, d, b in nodes if anchor in (t, d)), None)
if top is None:
    sys.exit(1)
for t, d, (x1, y1, x2, y2) in nodes:
    if label in (t, d) and y1 >= top:
        print((x1 + x2) // 2, (y1 + y2) // 2)
        sys.exit(0)
sys.exit(1)
