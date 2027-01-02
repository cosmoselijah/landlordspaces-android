#!/usr/bin/env python3
"""v3.40.0: walks the real release file (the optimised one) as a visitor on a running emulator. Nobody signs in and nothing is sent.
   A page that closes the app, a page with no words and the memory used are written down."""
import glob, os, re, subprocess, sys, time, xml.etree.ElementTree as ET
P = 'com.landlordspaces.app'; D = '/tmp/walk'; os.makedirs(D, exist_ok=True); log = open(D + '/steps.txt', 'w'); fails = []; n = 0
def sh(*a, t=60):
    try: return subprocess.run(['adb', 'shell', *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ''
def say(s): print(s, flush=True); log.write(s + '\n'); log.flush()
def nodes():
    for _ in range(4):
        sh('rm', '-f', '/sdcard/w.xml'); sh('uiautomator', 'dump', '/sdcard/w.xml', t=40); x = sh('cat', '/sdcard/w.xml')
        if '<hierarchy' in x:
            try: r = ET.fromstring(x[x.index('<hierarchy'):])
            except ET.ParseError: continue
            o = []
            for e in r.iter('node'):
                w = (e.get('text') or e.get('content-desc') or '').strip(); b = list(map(int, re.findall(r'\d+', e.get('bounds') or '0'))) 
                if w and len(b) == 4 and b[2] > b[0] and b[3] > b[1]: o.append((w, b, e.get('package')))
            return o
        time.sleep(2)
    return []
def crash(): return subprocess.run(['adb', 'logcat', '-d', '-b', 'crash'], capture_output=True, text=True).stdout
def step(name, wait=6, need=None):
    global n; n += 1; time.sleep(wait); ns = nodes(); words = [w for w, _, p in ns if p == P]; alive = sh('pidof', P).strip(); c = crash()
    with open(f'{D}/{n:02d}-{name}.png', 'wb') as f: f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
    ok = bool(alive) and P not in c and len(words) > 1 and (need is None or any(need.lower() in w.lower() for w in words))
    say(f"{'ok  ' if ok else 'FAIL'} {n:02d} {name}: {len(words)} texts: {' | '.join(words)[:420]}")
    if P in c: say(c[-6000:]); subprocess.run(['adb', 'logcat', '-b', 'crash', '-c'])
    if not ok: fails.append(name)
    return ns
def tap(*labels, last=False, exact=False):
    ns = nodes()
    for l in labels:
        m = [b for w, b, p in ns if (w.lower() == l.lower() if exact else l.lower() in w.lower())]
        if m: b = m[-1 if last else 0]; sh('input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); return True
    say('      not on the screen: ' + ' / '.join(labels)); return False
def up(k=1):
    for _ in range(k): sh('input', 'swipe', '540', '1700', '540', '700', '350'); time.sleep(1.2)
def link(path): sh('am', 'start', '-W', '-a', 'android.intent.action.VIEW', '-d', 'https://landlordspaces.com' + path, P)
def memory(name):
    pid = sh('pidof', P).strip().split(' ')[0]; s = sh('cat', f'/proc/{pid}/status'); v = {k: int(x) for k, x in re.findall(r'(RssAnon|VmSwap|VmRSS):\s+(\d+)', s)}
    g = re.findall(r'(Graphics|Native Heap|Java Heap):\s+(\d+)', sh('dumpsys', 'meminfo', P)); say(f"MEMORY {name}: {(v.get('RssAnon', 0) + v.get('VmSwap', 0)) / 1024:.0f} MB (anonymous + swap) · {' · '.join(f'{a} {int(b) / 1024:.0f} MB' for a, b in g)}")
subprocess.run(['adb', 'root'], capture_output=True); time.sleep(3); subprocess.run(['adb', 'wait-for-device'])
r = subprocess.run(['adb', 'install', '-r', '-t', glob.glob(sys.argv[1] + '/**/*.apk', recursive=True)[0]], capture_output=True, text=True); say('install: ' + (r.stdout + r.stderr).strip()[-200:])
say('Android ' + sh('getprop', 'ro.build.version.sdk').strip()); sh('settings', 'put', 'global', 'animator_duration_scale', '0'); sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); subprocess.run(['adb', 'logcat', '-b', 'all', '-c'])
sh('am', 'start', '-W', '-n', P + '/.MainActivity'); step('welcome', 14)
if tap('Browse homes without an account'): time.sleep(4); tap('Skip')
step('home', 14); up(3); step('home-lower', 4); memory('home')
for t in ('Explore', 'Map', 'Saved', 'Profile'): tap(t, last=True, exact=True); step('tab-' + t.lower(), 12 if t != 'Saved' else 5)
memory('after the map'); tap('Home', last=True, exact=True); step('tab-home', 5)
link('/search'); step('search', 12)
ns = nodes(); homes = [b for w, b, p in ns if p == P and '₦' in w and b[1] > 500]
if homes: b = homes[0]; sh('input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); step('property', 14)
else: say('      no home with a price on the search page')
for _ in range(16):
    if any('nearby infrastructure' in w.lower() for w, _, _ in nodes()): break
    up()
up(); step('nearby', 14); memory('the neighbourhood map'); sh('input', 'keyevent', '4'); step('back', 5)
for p in ('/help', '/inspections', '/verify-certificate', '/blog'): link(p); step('link' + p.replace('/', '-'), 9)
link('/account/wallet'); step('needs-sign-in', 8)
sh('input', 'keyevent', '3'); time.sleep(8); memory('in the background'); sh('am', 'start', '-W', '-n', P + '/.MainActivity'); step('back-to-the-app', 8)
say('EVERY PAGE OPENED' if not fails else f'{len(fails)} FAILED: ' + ', '.join(fails))
errs = subprocess.run("adb logcat -d | grep -E 'ClassNotFound|NoSuchMethod|NoClassDef|NoSuchField|UnsatisfiedLink|AbstractMethod|VerifyError' | grep -v ' zygote' | sort | uniq -c | sort -rn | head -25", shell=True, capture_output=True, text=True).stdout; say('missing code in the log:\n' + (errs or 'none'))
