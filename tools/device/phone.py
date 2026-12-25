"""The phone on GitHub's machines: an emulator without a window. Used by pictures.py (the world) and screens.py (the app)."""
import os, re, subprocess, sys, time
SDK = (os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT']).rstrip('/') + '/'; SERIAL = 'emulator-5580'; APP = os.environ.get('APP') or 'com.revisitly.app.bench' # the build made for this: src/bench. A release is tried out as it is given away: com.revisitly.app
APK, OUT = sys.argv[1], sys.argv[2].rstrip('/') + '/'; os.makedirs(OUT, exist_ok=True); wrong = []

def adb(*a, raw=False, ok=True, t=90):
    for turn in range(3):
        r = subprocess.run([SDK + 'platform-tools/adb', '-s', SERIAL, *a], capture_output=True, timeout=t); said = r.stderr[:400].decode('utf-8', 'replace')
        gone = r.returncode and ('offline' in said or 'not found' in said and SERIAL in said or 'error: closed' in said and a[0] in ('exec-out', 'pull', 'push'))
        if not gone or turn == 2: break
        print(f'   the line to the phone broke off ({said.strip()}), once more', flush=True) # GitHub's machine stalls now and then; nothing was done on the phone
        try: subprocess.run([SDK + 'platform-tools/adb', '-s', SERIAL, 'wait-for-device'], capture_output=True, timeout=90)
        except subprocess.TimeoutExpired: pass
        time.sleep(3)
    if ok and r.returncode: raise RuntimeError(f'adb {a}: {(r.stderr or r.stdout)[:400]}')
    return r.stdout if raw else r.stdout.decode('utf-8', 'replace').strip()
def sh(c, **k): return adb('shell', c, **k)
def keep(name, text): open(OUT + name, 'w', encoding='utf-8').write(text + '\n')

def boot():
    p = subprocess.Popen([SDK + 'emulator/emulator', '-avd', os.environ.get('AVD', 'phone'), '-port', '5580', '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot', '-no-metrics', '-gpu', 'swiftshader_indirect', '-memory', os.environ.get('MEMORY') or '4096', '-cores', '4'], stdout=open(OUT + 'emulator.log', 'w'), stderr=subprocess.STDOUT)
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

def shot(name): open(OUT + name + '.png', 'wb').write(adb('exec-out', 'screencap', '-p', raw=True)); print(name, flush=True)
def done():
    """Ends the phone and says what went wrong."""
    crash = adb('logcat', '-d', '-b', 'crash', ok=False); keep('crash.txt', crash); errors = adb('logcat', '-d', '*:E', ok=False); keep('errors.txt', errors)
    if APP in crash: wrong.append('The app crashed: ' + crash[-1800:])
    if 'ANR in ' + APP in errors: wrong.append('The app stood still for more than five seconds ("not responding").')
    adb('emu', 'kill', ok=False)
    if wrong: sys.exit('\n'.join(wrong))
