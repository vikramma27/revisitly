"""Uses the app on GitHub's phone as a person would, photographs every screen and measures what it costs: python3 tools/device/screens.py APK OUT PART
Parts: minute (the first minute), rooms (every page, by day and by night), things (every kind of file, opened), hands (saving, sharing, revisiting, leaving and coming back)."""
import json, xml.etree.ElementTree as ET, tempfile
from phone import *
PART = sys.argv[3]; MAIN = APP + '/com.revisitly.app.MainActivity'; SHARE = APP + '/com.revisitly.app.ShareActivity'; HOME = f'/data/data/{APP}/'; D = 86_400_000; THINGS = os.path.join(os.path.dirname(__file__), '../../tests/things/')

# ---------- looking and touching
def tree():
    for _ in range(4):
        r = adb('exec-out', 'uiautomator', 'dump', '/dev/tty', ok=False, t=60); a = r.find('<?xml'); b = r.rfind('</hierarchy>')
        if a >= 0 and b > 0: return [e.attrib for e in ET.fromstring(r[a:b + 12]).iter('node')]
        time.sleep(1)
    return []
def box(e): x, y, X, Y = map(int, re.findall(r'\d+', e['bounds'])); return x, y, X, Y
def find(words, nodes=None):
    """The smallest thing on the screen that says this."""
    hits = [e for e in (nodes or tree()) if words.lower() in (e.get('text', '') + ' ' + e.get('content-desc', '')).lower()]
    exact = [e for e in hits if words in (e.get('text'), e.get('content-desc'))] or hits
    return min(exact, key=lambda e: (box(e)[2] - box(e)[0]) * (box(e)[3] - box(e)[1]), default=None)
def wait(words, most=25):
    end = time.time() + most
    while time.time() < end:
        e = find(words)
        if e: return e
        time.sleep(.6)
    return None
def tap(words, most=20, need=True):
    e = wait(words, most)
    if not e:
        if need: wrong.append(f'Nothing on the screen says "{words}".'); print('   nothing says', words, '|', [x.get('text') or x.get('content-desc') for x in tree() if x.get('text') or x.get('content-desc')][:40], flush=True); shot('missing-' + re.sub(r'\W+', '-', words.lower()))
        return False
    x, y, X, Y = box(e); sh(f'input tap {(x + X) // 2} {(y + Y) // 2}'); return True
def scroll(n=1):
    for _ in range(n): sh('input swipe 360 1150 360 420 420'); time.sleep(.5)
    time.sleep(.7)
def write(text): sh('input text ' + "'" + text.replace(' ', '%s') + "'")
def keys(text):
    """Like a finger: on the letters of the keyboard on the screen (720 x 1560)."""
    rows = {**{c: (40 + 71 * k, 1125) for k, c in enumerate('qwertyuiop')}, **{c: (75 + 71 * k, 1221) for k, c in enumerate('asdfghjkl')}, **{c: (145 + 71 * k, 1315) for k, c in enumerate('zxcvbnm')}, ' ': (394, 1412), '.': (572, 1412)}
    for c in text: x, y = rows[c]; sh(f'input tap {x} {y}'); time.sleep(.12)
def said(): return next((x.get('text', '') for x in tree() if 'EditText' in x.get('class', '')), None)
def go(to, id='', pause=3.0): sh(f'am start -n {MAIN} --es go {to}' + (f' --es id {id}' if id else '')); time.sleep(pause)
def memory(name): t = sh('dumpsys meminfo ' + APP); keep('memory-' + name + '.txt', t); m = re.search(r'TOTAL PSS:\s+(\d+)', t); g = re.search(r'Graphics:\s+(\d+)', t); note(f'memory {name}: {int(m[1]) // 1024 if m else "?"} MB, of it for pictures {int(g[1]) // 1024 if g else "?"} MB')
def tidy(name):
    """What stays when the system collects what nobody needs any more, and which pictures are held."""
    pid = sh('pidof ' + APP, ok=False); sh(f'kill -10 {pid}', ok=False); time.sleep(2.5); memory(name + ', tidied up'); keep('bitmaps-' + name + '.txt', sh(f'am dumpbitmaps {pid}', ok=False))
def busy(name):
    pid = sh('pidof ' + APP, ok=False); l = [x for x in sh(f'top -b -n 2 -d 5 -p {pid}', ok=False).splitlines() if pid and x.strip().startswith(pid)]; note(f'chip {name}: {l[-1].split()[8] if l else "?"} % of one core over 5 s')
facts = []
def note(x): facts.append(x); print('  ', x, flush=True); keep('facts.txt', '\n'.join(facts))

# ---------- a library to look at
TOPICS = [('Piping stress', 3), ('Spanish', 1), ('Bread', 0), ('Birds', 4), ('The house', 5)]
ITEMS = [('link', 'https://en.wikipedia.org/wiki/Origami', 'Origami', 3, 'Where the crane comes from.', 9), ('note', '', 'Ser is what something is, estar is how it is right now', 1, '', 1), ('link', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ', 'Big Buck Bunny', 3, 'The timing of the fall is the whole joke.', 2),
    ('link', 'https://example.com/how-pipe-supports-work', 'How pipe supports really work, and why they fail', 0, 'Page 3 has the table for spring hangers.', 4), ('note', '', 'Call it a loop only when it can move', 0, 'If both ends are anchored it is just a longer way to break.', 3), ('note', '', 'Autolyse: flour and water rest first, salt comes later', 2, '', 8),
    ('note', '', 'The damp corner behind the shelf dries when the vent stays open', 4, '', 5), ('note', '', 'Quisiera is a polite quiero', 1, '', 7), ('note', '', 'A swift sleeps in the air', 3, '', 16), ('link', 'https://github.com/mozilla/pdf.js', 'pdf.js', 0, '', 20)]
FILES = [('hills.jpg', 'Hills behind the village', 3), ('screenshot.png', 'Opening hours of the library', 4), ('manual.pdf', 'The manual', 0), ('evening.mp4', 'Evening by the water', 3), ('tune.m4a', 'A tune to practise', 1), ('loads.xlsx', 'Loads on the supports', 0), ('trips.csv', 'Trips', 1), ('pipes.docx', 'Notes about pipes', 0), ('birds.epub', 'A small book of birds', 3), ('loops.pptx', 'Expansion loops', 0), ('notes.md', 'Notes on bread', 2), ('seeds.ods', 'Seeds', 4), ('garden.odt', 'Plan for the garden', 4), ('garden.odp', 'The garden in pictures', 4), ('stream.xlsx', 'Many rows', 0)]
def library(files):
    now = int(sh('date +%s')) * 1000; topics = {f't{k}': dict(id=f't{k}', at=now - (60 - k) * D, name=n, paper=p, t={}) for k, (n, p) in enumerate(TOPICS)}; items = {}
    for k, (kind, url, title, t, text, ago) in enumerate(ITEMS):
        at = now - ago * D - 3_600_000; log = [[at + D, 3]] + ([[at + 4 * D, 3 if k % 3 else 2]] if k % 2 else []) if k > 4 else []
        items[f'i{k}'] = dict(id=f'i{k}', at=at, topic=f't{t}', kind=kind, url=url, title=title, note=text, tags=['idea'] if k % 2 else [], log=[e for e in log if e[0] < now - 2 * D], returnAt=0, t={})
    for k, days in zip((7, 8, 9), (3, 12, 160)): items[f'i{k}'].update(returnAt=now + days * D, t={'returnAt': now})
    items['i3'].update(ask='Why does a spring hanger need a travel stop?', answer='So that it holds still during the water test.'); items['i4'].update(ask='When is a detour in a pipe not a loop?', answer='When it cannot move.')
    if files:
        for k, (f, title, t) in enumerate(FILES): items[f'f{k}'] = dict(id=f'f{k}', at=now - (k % 5) * D - 7_200_000, topic=f't{t}', kind='file', file=f, title=title, note='', log=[], returnAt=now + (2 + k * 5) * D, t={'returnAt': now})
    return dict(v=2, topics=topics, items=items)
def seed(files=False, **prefs):
    """Puts a library where the app keeps it."""
    sh('am force-stop ' + APP); owner = sh(f'stat -c %U:%G {HOME}'); sh(f'mkdir -p {HOME}files/things {HOME}shared_prefs'); d = tempfile.mkdtemp() + '/'
    json.dump(library(files), open(d + 'library.json', 'w')); p = dict(started=True, sound=False, sky='day', **prefs)
    open(d + 'revisitly.xml', 'w').write("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>" + ''.join(f'<boolean name="{k}" value="{str(v).lower()}"/>' if isinstance(v, bool) else f'<int name="{k}" value="{v}"/>' if isinstance(v, int) else f'<string name="{k}">{v}</string>' for k, v in p.items()) + '</map>')
    adb('push', d + 'library.json', HOME + 'files/library.json'); adb('push', d + 'revisitly.xml', HOME + 'shared_prefs/revisitly.xml')
    if files:
        for k, (f, _, _) in enumerate(FILES): adb('push', THINGS + f, f'{HOME}files/things/f{k}')
    sh(f'chown -R {owner} {HOME}files {HOME}shared_prefs; restorecon -R {HOME}')
def sky(v): sh('am force-stop ' + APP); sh(f"sed -i -E 's#(name=\"sky\">)[a-z]+#\\1{v}#' {HOME}shared_prefs/revisitly.xml")
def start(pause=6.0): r = sh(f'am start -W -n {MAIN}'); m = re.search(r'TotalTime: (\d+)', r); time.sleep(pause); return int(m[1]) if m else 0

# ---------- what a person does
def minute():
    note(f'first start: {start(0)} ms')
    for k in range(9): shot(f'opening-{k}'); time.sleep(.9)
    wait('Let one fly', 60); shot('opening-back'); tap('Let one fly'); time.sleep(1.6); shot('first-page'); e = next((x for x in tree() if 'EditText' in x.get('class', '')), None)
    if e: x, y, X, Y = box(e); sh(f'input tap {(x + X) // 2} {(y + Y) // 2}'); time.sleep(.8); time.sleep(1); keys('a swift sleeps in the air'); time.sleep(.8); shot('first-page-written'); got = said(); note(f'typed with a finger: {got}'); got == 'A swift sleeps in the air' or wrong.append(f'Typed "a swift sleeps in the air", the field says "{got}".')
    else: wrong.append('The first page has no field to write in.')
    tap('Fold it')
    for k in range(6): shot(f'first-fold-{k}')
    if not wait('Good', 25): wrong.append('It never said that the bird is back tomorrow.')
    shot('tomorrow'); tap('Good'); wait('At ', 10); time.sleep(.8); shot('hour'); sh('input swipe 360 640 560 560 700'); time.sleep(.8); shot('hour-moved'); tap('At ', need=False) ; time.sleep(1.5); shot('hour-asked'); tap('Allow', 6, need=False); time.sleep(3); shot('today-first'); memory('after the first minute')
def rooms():
    seed(); note(f'start with a library: {start(9)} ms'); shot('today'); memory('today'); tidy('today'); time.sleep(18); shot('today-asleep'); busy('while everybody sits'); memory('asleep')
    go('library'); shot('library'); scroll(); shot('library-down'); go('topic', 't0'); shot('topic'); scroll(); shot('topic-down'); go('item', 'i3'); shot('item'); scroll(); shot('item-down'); scroll(2); shot('item-end')
    go('item', 'i4'); shot('thought'); 
    if not find('On the back'): scroll()
    if tap('On the back'): shot('turning'); time.sleep(1.4); shot('item-back'); sh('input keyevent BACK'); time.sleep(1.4); shot('item-front-again')
    if not find('Origami'): go('item', 'i0')
    go('search'); shot('search'); e = next((x for x in tree() if 'EditText' in x.get('class', '')), None)
    if e: x, y, X, Y = box(e); sh(f'input tap {(x + X) // 2} {(y + Y) // 2}'); time.sleep(.8); write('pipe'); time.sleep(2.5); shot('search-pipe'); sh('input keyevent BACK'); time.sleep(1.5); shot('search-found')
    else: wrong.append('The search has no field.')
    sh('input keyevent BACK'); go('you'); shot('you'); scroll(); shot('you-down'); scroll(3); shot('you-end'); keep('pictures.txt', sh('dumpsys gfxinfo ' + APP)); memory('after all rooms'); tidy('after all rooms')
    sky('night'); start(9); shot('night-today'); go('library'); shot('night-library'); go('item', 'i3'); shot('night-item'); go('you'); shot('night-you')
    sh('settings put system font_scale 1.3'); start(6); go('today'); shot('large-today'); go('item', 'i3'); shot('large-item'); go('library'); shot('large-library'); sh('settings put system font_scale 1.0')
    sh('wm size 1560x720'); time.sleep(5); go('today'); shot('wide-today'); go('library'); shot('wide-library'); sh('wm size reset')
def things():
    seed(files=True); start(6); go('library', pause=9); shot('files-library'); scroll(); shot('files-library-down'); go('topic', 't0', 6); shot('files-topic')
    for k, (f, title, _) in enumerate(FILES):
        kind = f.split('.')[-1]; go('item', f'f{k}', 3.5); shot(f'{k:02d}-{kind}-item'); go('read', f'f{k}', 4.5); shot(f'{k:02d}-{kind}-open'); n = tree(); said = ' '.join((x.get('text', '') + ' ' + x.get('content-desc', '')) for x in n); note(f'{f}: {re.sub(chr(10), " ", said)[:240]}')
        if kind not in ('mp4', 'm4a', 'jpg', 'png'): scroll(); shot(f'{k:02d}-{kind}-down')
        if not sh('pidof ' + APP, ok=False): wrong.append(f'{f} ended the app.')
        sh('input keyevent BACK'); time.sleep(1)
    memory('after every kind of file'); go('today', pause=8); memory('after files, today'); go('search'); e = next((x for x in tree() if 'EditText' in x.get('class', '')), None)
    if e:
        x, y, X, Y = box(e); sh(f'input tap {(x + X) // 2} {(y + Y) // 2}'); time.sleep(.8)
        for word, title in (('bellows', 'Notes about pipes'), ('PS-007', 'Loads on the supports'), ('Patience', 'A small book of birds'), ('three pages', 'The manual')):
            write(word); time.sleep(2.2); ok = wait(title, 8) is not None; got = said(); note(f'search "{word}" (the field says "{got}") finds {title}: {ok}')
            if not ok: shot('search-missing-' + word.split('-')[0].replace(' ', '-'))
            if not ok: wrong.append(f'Searching for "{word}" does not find what is written inside "{title}".')
            if word == 'bellows': shot('search-inside')
            sh('input keyevent ' + ' '.join(['67'] * (len(got or word) + 1))); time.sleep(.6)
def hands():
    seed(); start(8); go('save', pause=2.5); shot('save'); write('Salt slows the yeast'); time.sleep(1.2); shot('save-thought'); sh('input keyevent BACK'); time.sleep(1); shot('save-thought-all'); tap('3 days', need=False); tap('In 3 days', 2, need=False); time.sleep(.8); shot('save-three-days'); tap('Fold it and let it fly')
    for k in range(6): shot(f'save-fold-{k}')
    time.sleep(3); shot('saved')
    go('save', pause=2.5); write('https://en.wikipedia.org/wiki/Swift'); time.sleep(7); shot('save-link'); sh('input keyevent BACK'); time.sleep(1); shot('save-link-all'); tap('Fold it and let it fly'); time.sleep(5)
    sh('input keyevent HOME'); time.sleep(2); memory('away'); sh(f"am start -n {SHARE} -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://www.youtube.com/watch?v=aqz-KE-bpKQ' --es android.intent.extra.SUBJECT 'Big\\ Buck\\ Bunny'"); time.sleep(7); shot('share-link'); tap('Fold it and let it fly')
    for k in range(4): shot(f'share-fly-{k}')
    sh(f'cp {HOME}files/library.json {HOME}cache/x; true'); adb('push', THINGS + 'manual.pdf', HOME + 'cache/manual.pdf'); sh(f'chown $(stat -c %U:%G {HOME}) {HOME}cache/manual.pdf {HOME}cache/x; restorecon -R {HOME}cache'); time.sleep(2)
    sh(f'am start -n {SHARE} -a android.intent.action.SEND -t application/pdf --eu android.intent.extra.STREAM file://{HOME}cache/manual.pdf'); time.sleep(5); shot('share-pdf'); tap('Fold it and let it fly'); time.sleep(5); kept = sh(f'cat {HOME}files/library.json')
    for w in ('Salt slows the yeast', 'wikipedia.org/wiki/Swift', 'manual.pdf'): note(f'kept "{w}": {w in kept}'); (w in kept) or wrong.append(f'"{w}" was not kept.')
    go('visit', pause=2.8); shot('visit-front'); n = 0
    while n < 12:
        nodes = tree()
        if find('Back to today', nodes): break
        if n < 2: shot(f'visit-{n}-front')
        if find('Show the answer', nodes): tap('Show the answer')
        elif find('Unfold it', nodes): tap('Unfold it'); shot(f'visit-{n}-flap')
        elif find('I know it', nodes): tap('I know it')
        elif find('Show it', nodes): tap('Show it')
        time.sleep(1.2); shot(f'visit-{n}-turned')
        if not tap(('Clear', 'Hazy', 'Forgotten')[n % 3], 8): break
        for k in range(4 if n < 3 else 1): shot(f'visit-{n}-flight-{k}')
        time.sleep(1.5); n += 1
    note(f'looked at {n} things')
    for k in range(7): shot(f'end-{k}')
    time.sleep(5); shot('end'); memory('after revisiting'); tap('Back to today'); time.sleep(4); shot('today-after')
    sh('settings put global animator_duration_scale 0'); sh('am force-stop ' + APP); start(5); shot('calm-today'); go('item', 'i4'); shot('calm-item'); sh('settings put global animator_duration_scale 1')
    sh('input keyevent HOME'); time.sleep(3); sh('am kill ' + APP); note(f'start again: {start(5)} ms'); shot('again')

boot(); adb('root', ok=False); time.sleep(4); adb('wait-for-device'); sh('settings put global auto_time 0'); sh("date $(date +%m%d)0940$(date +%Y).00", ok=False); adb('install', '-r', '-g' if PART != 'minute' else '-t', APK, t=300)
try: dict(minute=minute, rooms=rooms, things=things, hands=hands)[PART]()
except Exception as e:
    import traceback; traceback.print_exc(); wrong.append(f'The script stopped: {e!r}'); shot('stopped')
done()
