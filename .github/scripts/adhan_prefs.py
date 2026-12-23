#!/usr/bin/env python3
"""The adhan check's helper: reads or changes the prayer settings in a copy of Itqan's shared_prefs/itqan.xml.

  adhan_prefs.py get FILE                    prints the prayer settings (JSON)
  adhan_prefs.py set FILE OUT KEY=JSON ...   writes OUT with those prayer settings changed (a JSON value; "-" removes)
"""
import json, sys
import xml.etree.ElementTree as ET


def load(path):
    tree = ET.parse(path)
    node = next(n for n in tree.getroot() if n.get('name') == 'data.v1')
    return tree, node, json.loads(node.text)


cmd, path = sys.argv[1], sys.argv[2]
tree, node, data = load(path)
salah = data.setdefault('settings', {}).setdefault('salah', {})
if cmd == 'get':
    print(json.dumps(salah, ensure_ascii=False, sort_keys=True))
elif cmd == 'set':
    out = sys.argv[3]
    for kv in sys.argv[4:]:
        k, v = kv.split('=', 1)
        if v == '-':
            salah.pop(k, None)
        else:
            salah[k] = json.loads(v)
    node.text = json.dumps(data, ensure_ascii=False, separators=(',', ':'))
    tree.write(out, encoding='utf-8', xml_declaration=True)
