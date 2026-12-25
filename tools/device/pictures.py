"""Photographs the world on an emulator without a window and measures what it costs. Only for GitHub's machines: python3 tools/device/pictures.py APK OUT"""
import re, time
from phone import *
SCREEN = APP + '/com.revisitly.app.Bench'

def said(word, most=90):
    """Waits until the app has written this down."""
    end = time.time() + most
    while time.time() < end:
        l = [x for x in adb('logcat', '-d', '-s', 'World:I', ok=False).splitlines() if word in x]
        if l: return l[-1]
        if not sh('pidof ' + APP, ok=False): break
        time.sleep(.5)
    print('   it never said', word, adb('logcat', '-d', '-b', 'crash', ok=False)[-1500:], flush=True); return ''
def start(**extras):
    adb('logcat', '-c', ok=False); e = ''.join(f" --ef {k} {v}" if isinstance(v, (int, float)) else f" --es {k} {v}" for k, v in extras.items()); r = sh(f'am start -W -S -n {SCREEN}{e}'); m = re.search(r'TotalTime: (\d+)', r); return int(m[1]) if m else 0
def picture(name, **extras):
    start(**extras); l = said('set:', 40); print(l); shot(name)
    if not l: wrong.append(name + ' never came to stand still.')

def main():
    boot(); adb('install', '-r', APK, t=300)
    for h in (6.4, 11, 18.2, 22): picture(f'hour-{h:g}', hour=h, at=0)
    for at in (.02, .09, .18, .27, .36, .45, .54, .63, .72, .81, 1.03, 1.25, 1.47, 1.69): picture(f'fold-{at:.2f}', hour=9, do='fold', at=at)
    for at in (.02, .2, .4, .6, .8, .95): picture(f'unfold-{at:.2f}', hour=9, do='unfold', at=at)
    for how in ('drop', 'waver'): picture(f'{how}-1.25', hour=11, do='fold', at=1.25, how=how)
    # Everybody sits: is nothing drawn any more?
    start(hour=16, do='roost'); print(said('set:', 180)); shot('roost'); adb('logcat', '-c'); time.sleep(16); drawn = [x for x in adb('logcat', '-d', '-s', 'World:I').splitlines() if 'in 5 s' in x]; keep('asleep.txt', '\n'.join(drawn)); print('\n'.join(drawn)); keep('memory-asleep.txt', sh('dumpsys meminfo ' + APP)); keep('processor-asleep.txt', sh(f'top -b -n 2 -d 5 -p $(pidof {APP}) | tail -3', ok=False))
    picture('stir', hour=16, do='stir', at=1.2)
    # As it is used: it flies, a page folds and unfolds at its own speed.
    first = [start(), start(), start()]; time.sleep(12); shot('live'); keep('memory-flying.txt', sh('dumpsys meminfo ' + APP))
    adb('logcat', '-c'); start(hour=9, do='fold')
    for k in range(8): shot(f'live-fold-{k}')
    time.sleep(6); keep('memory-after-fold.txt', sh('dumpsys meminfo ' + APP)); keep('pictures.txt', sh('dumpsys gfxinfo ' + APP)); keep('live.txt', adb('logcat', '-d', '-s', 'World:I'))
    start(hour=9, do='unfold'); print(said('set:')); time.sleep(5); shot('live-unfold')
    sh('input keyevent HOME'); time.sleep(4); keep('memory-away.txt', sh('dumpsys meminfo ' + APP)); sh(f'am start -n {SCREEN}'); time.sleep(4); shot('back-again')
    start(do='check', hour=9); print(said('check end', 60)); checks = adb('logcat', '-d', '-s', 'World:I'); keep('checks.txt', checks); print(checks)
    if 'check library: true' not in checks or 'check end: true' not in checks: wrong.append('The checks of the app did not pass.')
    keep('start.txt', f'ms until the first picture: {first}'); print('ms until the first picture', first)
    for f in ('memory-flying', 'memory-asleep', 'memory-after-fold', 'memory-away'): print(f, [l.strip() for l in open(OUT + f + '.txt') if 'TOTAL PSS' in l or 'Graphics:' in l])
    done()
main()
