"""Photographs the world on an emulator without a window and measures what it costs. Only for GitHub's machines: python3 tools/device/pictures.py APK OUT"""
import os, re, subprocess, sys, time
SDK = (os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT']).rstrip('/') + '/'; SERIAL = 'emulator-5580'; APP = 'com.revisitly.app.bench'; SCREEN = APP + '/com.revisitly.app.Bench' # the build made for this: src/bench
APK, OUT = sys.argv[1], sys.argv[2].rstrip('/') + '/'; os.makedirs(OUT, exist_ok=True); wrong = []

def adb(*a, raw=False, ok=True, t=90):
    r = subprocess.run([SDK + 'platform-tools/adb', '-s', SERIAL, *a], capture_output=True, timeout=t)
    if ok and r.returncode: raise RuntimeError(f'adb {a}: {(r.stderr or r.stdout)[:400]}')
    return r.stdout if raw else r.stdout.decode('utf-8', 'replace').strip()
def sh(c, **k): return adb('shell', c, **k)
def keep(name, text): open(OUT + name, 'w', encoding='utf-8').write(text + '\n')

def boot():
    p = subprocess.Popen([SDK + 'emulator/emulator', '-avd', os.environ.get('AVD', 'phone'), '-port', '5580', '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot', '-no-metrics', '-gpu', 'swiftshader_indirect', '-memory', '4096', '-cores', '4'], stdout=open(OUT + 'emulator.log', 'w'), stderr=subprocess.STDOUT)
    end = time.time() + 600
    while time.time() < end and p.poll() is None:
        try:
            if sh('getprop sys.boot_completed', ok=False, t=10) == '1': break
        except Exception: pass
        time.sleep(4)
    else: print(open(OUT + 'emulator.log').read()[-2000:]); sys.exit('The phone did not start.')
    for c in ('settings put global window_animation_scale 0', 'settings put system screen_off_timeout 1800000', 'svc power stayon true', 'settings put secure immersive_mode_confirmations confirmed', 'wm dismiss-keyguard'): sh(c, ok=False)
    end = time.time() + 240; calm = 0 # a phone that has just started is busy with itself for minutes
    while time.time() < end and calm < 3:
        idle = re.findall(r'(\d+)%idle', sh('top -b -n 1 -d 3 | head -8', ok=False)); calm = calm + 1 if idle and int(idle[-1]) > 240 else 0; time.sleep(2)
    print('started, calm:', calm >= 3, sh('wm size'), sh('wm density'), flush=True)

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
def shot(name): open(OUT + name + '.png', 'wb').write(adb('exec-out', 'screencap', '-p', raw=True)); print(name, flush=True)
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
    crash = adb('logcat', '-d', '-b', 'crash', ok=False); keep('crash.txt', crash); keep('errors.txt', adb('logcat', '-d', '*:E', ok=False)); keep('start.txt', f'ms until the first picture: {first}'); print('ms until the first picture', first)
    if APP in crash: wrong.append('The app crashed: ' + crash[-1500:])
    for f in ('memory-flying', 'memory-asleep', 'memory-after-fold', 'memory-away'): print(f, [l.strip() for l in open(OUT + f + '.txt') if 'TOTAL PSS' in l or 'Graphics:' in l])
    adb('emu', 'kill', ok=False)
    if wrong: sys.exit('\n'.join(wrong))
main()
