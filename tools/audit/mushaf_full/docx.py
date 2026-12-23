"""Pages and lines of a KFGQPC Word file, read straight from word/document.xml (paragraphs, line breaks, page breaks)."""
import zipfile, re, html

TOK = re.compile(r'<w:p[ >]|<w:p/>|</w:p>|<w:br [^>]*w:type="page"[^>]*/>|<w:br/>|<w:t(?: [^>]*)?>([^<]*)</w:t>|<w:tab/>|<w:lastRenderedPageBreak/>')

def pages(path):
    x = zipfile.ZipFile(path).read('word/document.xml').decode('utf-8')
    body = x[x.index('<w:body>'):]
    pg, line = [[]], []
    def end():
        pg[-1].append(html.unescape(''.join(line)).strip()); line.clear()
    for m in TOK.finditer(body):
        t = m.group(0)
        if t.startswith('<w:t'):
            line.append(m.group(1))
        elif t == '<w:tab/>':
            line.append(' ')
        elif 'type="page"' in t:
            end(); pg.append([])
        elif t in ('<w:br/>', '</w:p>', '<w:p/>'):
            end()
    end()
    return pg
