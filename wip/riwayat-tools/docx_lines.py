import zipfile, re, sys, json
def pages(path):
    x = zipfile.ZipFile(path).read('word/document.xml').decode()
    body = x[x.index('<w:body>'):]
    tok = re.compile(r'<w:jc w:val="([a-z]+)"/>|<w:p[ >]|</w:p>|<w:br w:type="page"/>|<w:br [^>]*w:type="page"[^>]*/>|<w:br/>|<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:tab/>')
    pg = [[]]; line = []; jc = ['']; JC = [[]]
    def endline():
        nonlocal line
        s = ''.join(line).strip()
        pg[-1].append(s); JC[-1].append(jc[0]); line = []
    for m in tok.finditer(body):
        t = m.group(0)
        if t.startswith('<w:jc'):
            jc[0] = m.group(1); continue
        if t.startswith('<w:p') and not t.startswith('<w:pP'):
            jc[0] = ''
        if t.startswith('<w:t'):
            line.append(m.group(2))
        elif t == '<w:tab/>':
            line.append(' ')
        elif 'page' in t:
            endline(); pg.append([]); JC.append([])
        elif t == '<w:br/>':
            endline()
        elif t == '</w:p>':
            endline()
    endline()
    import html
    global ALIGN
    ALIGN = JC
    return [[html.unescape(l) for l in p] for p in pg]
if __name__ == '__main__':
    P = pages(sys.argv[1])
    print('pages', len(P))
    from collections import Counter
    print(Counter(len([l for l in p if l]) for p in P))
    for i in (0,1,2,3,603):
        if i < len(P): print(i+1, json.dumps(P[i], ensure_ascii=False)[:900])
