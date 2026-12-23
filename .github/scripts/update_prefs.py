import json, sys, time
import xml.etree.ElementTree as ET
def load(p):
    t = ET.parse(p); n = next(n for n in t.getroot() if n.get('name') == 'data.v1'); return t, n, json.loads(n.text)
if sys.argv[1] == 'seed':
    t, n, d = load(sys.argv[2]); day = int(time.time() // 86400); s = d['settings']
    s['goal'] = {'juz': 30, 'start': day - 20, 'end': day + 40}
    s.update(reminderOn=True, reminderHour=21, reminderMinute=15, lastMushafPage=583)
    s['salah'].update(wird=True, wirdMinutes=25, sounds=['adhan:fajr-v2', 'vibrate', 'adhan:salawat-v2', 'vibrate', 'adhan:salawat-v2'], countdownBefore=20, adhanWhenSilent=True); s['theme'] = 'DARK'; s['fontScale'] = 1.2
    d['portions'] = [{'id': '78:1-5', 'stage': 'REVIEW', 'solid': [1, 2, 3, 4, 5], 'interval': 6, 'ease': 2.4, 'reps': 3, 'due': day, 'last': day - 6, 'rating': 'EASY'},
                     {'id': '78:6-16', 'stage': 'NEW', 'solid': [6, 7], 'interval': 0, 'ease': 2.3, 'reps': 0, 'due': 0, 'last': day - 1}]
    d['goalDay'] = day; d['goalToday'] = ['78:1-5', '78:6-16']
    d['days'] = [day - 6, day - 2, day - 1]; d['recent'] = ['78:6-16', '78:1-5']
    d['ayahStats'] = {'78:3': [2, day - 6, 1]}
    if 'awrad' in d:  # 1.13.0 and later: awrad of the reader's own
        d['awrad'].update(reading={'start': day - 3, 'end': day + 27, 'page': 1, 'unit': 'PAGE', 'amount': 20}, revision={'cycle': 14, 'pages': 0},
            pages={str(day - 1): '1-20', str(day): '21-24'}, hidden={}, suggest=False)
        r = lambda m: {'on': True, 'prayer': 4, 'minutes': m, 'hour': 21, 'minute': 0, 'days': [1, 3, 5]}
        d['awrad']['reminders'] = {'HIFZ': r(25), 'READING': r(40)}
        d['awrad'].setdefault('tasks', []).append({'id': 'mine-1', 'title': 'ورد قبل النوم', 'icon': 'moon', 'color': 2, 'repeat': 'DAILY', 'days': [], 'prayer': 4, 'hour': -1, 'minute': 0, 'remind': True, 'link': '', 'note': '', 'added': day - 2})
        d['awrad']['done'] = {'mine-1': [day - 1, day]}
    n.text = json.dumps(d, ensure_ascii=False); t.write(sys.argv[3], encoding='utf-8', xml_declaration=True)
else:
    (o, a, b) = (load(p)[2] for p in sys.argv[2:5])
    assert len(o['portions']) == 2 and o['settings']['goal']['juz'] == 30, 'WRONG: the seed did not take'
    for name, x in (('update', a), ('second launch', b)):
        for k in ('portions', 'days', 'recent', 'ayahStats', 'goalDay', 'goalToday'):
            if o[k] != x[k]: print('WRONG', name, k, o[k], x[k])
        for part, p, q in (('settings', o['settings'], x['settings']), ('salah', o['settings']['salah'], x['settings']['salah'])):
            for k in p:
                if k != 'salah' and p[k] != q.get(k): print('changed' if k in ('wird', 'lastSeenVersion', 'lastUpdateCheck') else 'WRONG', name, part, k, p[k], '->', q.get(k))
        if 'awrad' in o:
            assert any(i['id'] == 'mine-1' for i in o['awrad']['tasks']) and o['awrad'].get('reading') and o['awrad']['reminders'].get('READING'), 'WRONG: the awrad seed did not take'
            for k in o['awrad']:
                if o['awrad'][k] != x['awrad'].get(k): print('WRONG', name, 'awrad', k, o['awrad'][k], '->', x['awrad'].get(k))
            print(name, 'compared:', len(o['awrad']['tasks']), 'tasks', json.dumps(x['awrad'], ensure_ascii=False)[:900]); continue
        r = x['awrad']['reminders'].get('HIFZ')
        if not r or (r['on'], r['prayer'], r['minutes']) != (True, 0, 25): print('WRONG', name, 'the reminder after Fajr', r)
        if [i['id'] for i in x['awrad']['tasks']] == []: print('WRONG', name, 'no memorizing task')
        print(name, 'compared:', len(o['portions']), 'portions, goal', x['settings']['goal'], 'awrad', json.dumps(x['awrad'], ensure_ascii=False)[:600])
