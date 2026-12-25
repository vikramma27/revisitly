"""The phone on GitHub's machines: an emulator without a window. Used by pictures.py (the world) and screens.py (the app)."""
import os, re, subprocess, sys, threading, time
SDK = (os.environ.get('ANDROID_HOME') or os.environ['ANDROID_SDK_ROOT']).rstrip('/') + '/'; SERIAL = 'emulator-5580'; APP = os.environ.get('APP') or 'com.revisitly.app.bench' # the build made for this: src/bench. A release is tried out as it is given away: com.revisitly.app
APK, OUT = sys.argv[1], sys.argv[2].rstrip('/') + '/'; os.makedirs(OUT, exist_ok=True); wrong = []; phone = None

def adb(*a, raw=False, ok=True, t=90):
    for turn in range(3):
        r = subprocess.run([SDK + 'platform-tools/adb', '-s', SERIAL, *a], capture_output=True, timeout=t); said = r.stderr[:400].decode('utf-8', 'replace')
        gone = r.returncode and ('offline' in said or 'not found' in said and SERIAL in said or 'error: closed' in said and a[0] in ('exec-out', 'pull', 'push'))
        if gone and phone and phone.poll() is not None: raise RuntimeError(f'The phone itself is gone, its program ended with {phone.returncode}.') # nothing to wait for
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
    global phone; p = phone = subprocess.Popen([SDK + 'emulator/emulator', '-avd', os.environ.get('AVD', 'phone'), '-port', '5580', '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot', '-no-metrics', '-gpu', os.environ.get('GPU') or 'swiftshader_indirect', '-memory', os.environ.get('MEMORY') or '4096', '-cores', '4'], stdout=open(OUT + 'emulator.log', 'w'), stderr=subprocess.STDOUT)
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

def run(c, t=60):
    """Something on GitHub's machine, not on the phone."""
    try: r = subprocess.run(c, shell=True, capture_output=True, timeout=t); return (r.stdout + r.stderr).decode('utf-8', 'replace').strip()
    except subprocess.TimeoutExpired: return f'(no answer in {t} s)'
def host(name):
    """How GitHub's machine is: is the program of the phone still there, is there memory left, did the system stop it, did it fall over by itself?"""
    keep(name + '.txt', '\n\n'.join([f'the phone: {"runs" if phone.poll() is None else f"ended with {phone.returncode}"}', run('lscpu | grep -i -e model -e vendor -e flags'), run('free -m'), run('ps -eo pid,rss,pcpu,nlwp,stat,etime,comm --sort=-rss | head -12'), run('sudo dmesg -T | grep -v audit | tail -40'), run('find /tmp -path "*emu-crash*" -ls 2>/dev/null'), run(f'tail -n 25 {OUT}emulator.log | cut -c1-300')]))
def gone(most=0):
    """Has the program of the phone ended? Waits so long for it."""
    end = time.time() + most
    while phone.poll() is None and time.time() < end: time.sleep(1)
    return phone.poll()
def follow():
    """From here on a debugger goes along with the phone's program: whenever it touches memory that is not its own, all functions that led there are noted, by their names only. The last one before the end is the one that counts."""
    run('sudo apt-get install -y gdb', 240); more = ' '.join('-ex "echo \\n=== it goes on\\n" -ex continue -ex "bt 40"' for _ in range(12))
    subprocess.Popen(f'sudo gdb -p {phone.pid} -batch -ex "set pagination off" -ex "set print frame-arguments none" -ex "handle SIGUSR1 SIGUSR2 SIGPIPE SIGALRM nostop noprint pass" {more} -ex "info sharedlibrary"', shell=True, stdout=open(OUT + 'stacks.txt', 'w'), stderr=subprocess.STDOUT)
    end = time.time() + 150
    while time.time() < end and '=== it goes on' not in open(OUT + 'stacks.txt', errors='replace').read(): time.sleep(2)
    print('the debugger goes along:', '=== it goes on' in open(OUT + 'stacks.txt', errors='replace').read(), flush=True); time.sleep(3)
def watch():
    """Notes four times a second how much memory the program of the phone holds and how long it has worked, until it is gone."""
    begun = time.time(); out = open(OUT + 'watch.tsv', 'w', buffering=1); out.write('s\tMB held\ts worked\tthreads\tMB free\n')
    def go():
        while phone.poll() is None:
            try: s = open(f'/proc/{phone.pid}/status').read(); w = open(f'/proc/{phone.pid}/stat').read().rsplit(')', 1)[1].split(); m = open('/proc/meminfo').read(); out.write(f"{time.time() - begun:.2f}\t{int(re.search(r'VmRSS:\s+(\d+)', s)[1]) // 1024}\t{(int(w[11]) + int(w[12])) / 100:.1f}\t{re.search(r'Threads:\s+(\d+)', s)[1]}\t{int(re.search(r'MemAvailable:\s+(\d+)', m)[1]) // 1024}\n")
            except Exception as e: out.write(f'{time.time() - begun:.2f}\t{e!r}\n')
            time.sleep(.25)
        out.write(f'{time.time() - begun:.2f}\tended with {phone.returncode}\n')
    threading.Thread(target=go, daemon=True).start(); return lambda what: out.write(f'{time.time() - begun:.2f}\t# {what}\n')

def shot(name): open(OUT + name + '.png', 'wb').write(adb('exec-out', 'screencap', '-p', raw=True)); print(name, flush=True)
def done():
    """Ends the phone and says what went wrong."""
    crash = adb('logcat', '-d', '-b', 'crash', ok=False); keep('crash.txt', crash); errors = adb('logcat', '-d', '*:E', ok=False); keep('errors.txt', errors)
    if APP in crash: wrong.append('The app crashed: ' + crash[-1800:])
    if 'ANR in ' + APP in errors: wrong.append('The app stood still for more than five seconds ("not responding").')
    adb('emu', 'kill', ok=False)
    if wrong: sys.exit('\n'.join(wrong))
