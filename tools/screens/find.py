import sys, re, xml.etree.ElementTree as ET
# find.py ui.xml "label" [last] -> prints "x y" of the node whose text or content-desc matches
want = sys.argv[2]; last = len(sys.argv) > 3
hits = []
for n in ET.parse(sys.argv[1]).iter('node'):
    if n.get('text') == want or n.get('content-desc') == want:
        x1, y1, x2, y2 = map(int, re.findall(r'\d+', n.get('bounds')))
        hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
if hits:
    x, y = hits[-1] if last else hits[0]
    print(x, y)
