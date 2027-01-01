#!/usr/bin/env python3
"""The test feed of the self-update check: a release, a catalogue and made-up newer copies of some data, as files to serve.

  self-update-feed.py DIR BASE_URL release VERSION APK [badsum]   writes DIR/release.json (and copies the APK beside it)
  self-update-feed.py DIR BASE_URL data ADHKAR MUYASSAR_DB MUKHTASAR_DB ADHAN_MP3
  self-update-feed.py DIR BASE_URL stop VERSION                   puts VERSION on the catalogue's stop list

The copies only differ by "[v2] " in front of a text, and are never published anywhere.
"""
import gzip, hashlib, json, os, shutil, sqlite3, sys

d, base, cmd = sys.argv[1:4]
os.makedirs(d, exist_ok=True)
cat = os.path.join(d, 'catalog.json')


def sha(p):
    return hashlib.sha256(open(p, 'rb').read()).hexdigest()


def catalogue():
    return json.load(open(cat)) if os.path.exists(cat) else {'format': 1, 'app': {'waitHours': 0, 'stop': []}, 'items': {}}


if cmd == 'release':
    version, apk = sys.argv[4:6]
    name = f'itqan-{version}.apk'
    shutil.copy(apk, os.path.join(d, name))
    digest = sha(os.path.join(d, name)) if len(sys.argv) < 7 else '0' * 64
    open(os.path.join(d, name + '.sha256'), 'w').write(f'{digest}  {name}\n')
    json.dump({
        'tag_name': f'v{version}', 'draft': False, 'prerelease': False, 'published_at': '2027-01-01T12:00:00Z', 'body': 'test',
        'html_url': base, 'assets': [
            {'name': name, 'size': os.path.getsize(apk), 'browser_download_url': f'{base}/{name}'},
            {'name': name + '.sha256', 'size': 90, 'browser_download_url': f'{base}/{name}.sha256'},
        ]}, open(os.path.join(d, 'release.json'), 'w'))
    if not os.path.exists(cat):
        json.dump(catalogue(), open(cat, 'w'))
elif cmd == 'stop':
    c = catalogue()
    c['app']['stop'].append(sys.argv[4])
    json.dump(c, open(cat, 'w'))
elif cmd == 'data':
    adhkar, muyassar, mukhtasar, adhan = sys.argv[4:8]
    c = catalogue()

    def add(key, path, name, gz):
        it = {'schema': 1, 'version': 2, 'name': name, 'bytes': os.path.getsize(path), 'sha256': sha(path)}
        out = os.path.join(d, name)
        if gz:
            out += '.gz'
            with open(path, 'rb') as i, gzip.open(out, 'wb') as o:
                shutil.copyfileobj(i, o)
            it.update(gzBytes=os.path.getsize(out), gzSha256=sha(out))
        else:
            shutil.copy(path, out)
        it['urls'] = [f'{base}/{os.path.basename(out)}']
        c['items'][key] = it

    a = json.load(open(adhkar, encoding='utf-8'))
    first = a['groups'][0]['categories'][0]['items'][0]
    first['text'] = '[v2] ' + first['text']
    json.dump(a, open('/tmp/adhkar2.json', 'w', encoding='utf-8'), ensure_ascii=False)
    add('file:adhkar/adhkar.json', '/tmp/adhkar2.json', 'adhkar.json', True)

    shutil.copy(muyassar, '/tmp/m2.db')
    db = sqlite3.connect('/tmp/m2.db')
    db.execute("UPDATE t SET text = '[v2] ' || text WHERE k = 1001")
    db.commit(); db.close()
    add('tafsir/muyassar', '/tmp/m2.db', 'muyassar-v2.db', True)

    # A copy that is whole by its checksum and still wrong: most of the book is missing. The app must refuse it.
    shutil.copy(mukhtasar, '/tmp/k2.db')
    db = sqlite3.connect('/tmp/k2.db')
    db.execute("UPDATE t SET text = '[v2] ' || text WHERE k = 1001")
    db.execute('DELETE FROM t WHERE k > 2000')
    db.commit(); db.close()
    add('tafsir/mukhtasar', '/tmp/k2.db', 'mukhtasar-v2.db', True)

    add('adhan:salawat-v2', adhan, 'salawat-test.mp3', False)
    json.dump(c, open(cat, 'w'), ensure_ascii=False)
