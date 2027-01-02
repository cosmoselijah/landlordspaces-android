#!/usr/bin/env python3
"""v3.40.0: does this build meet Google Play's rules? Run after the release build; stops the build when it does not.
   Android version aimed at, size of the code, how much of it is optimised (the figures Play itself reads from r8.json), 16 KB memory pages."""
import glob, json, os, re, struct, subprocess, sys, zipfile
bad = []; out = []
def say(s): out.append(s); print(s)
def dex(z): return sum(i.file_size for i in z.infolist() if i.filename.endswith('.dex'))
def aligned(b):  # every loadable part of a 64-bit library must start on a 16 KB step
    if b[:4] != b'\x7fELF' or b[4] != 2: return None
    off, size, n = struct.unpack_from('<Q', b, 32)[0], *struct.unpack_from('<HH', b, 54)
    return all(struct.unpack_from('<Q', b, off + k * size + 48)[0] >= 16384 for k in range(n) if struct.unpack_from('<I', b, off + k * size)[0] == 1)
apk = glob.glob('app/build/outputs/apk/release/*.apk')[0]; aab = glob.glob('app/build/outputs/bundle/release/*.aab')[0]
aapt = sorted(glob.glob(os.environ['ANDROID_HOME'] + '/build-tools/*/aapt2'))[-1]
info = subprocess.run([aapt, 'dump', 'badging', apk], capture_output=True, text=True).stdout
ver = re.search(r"versionCode='(\d+)' versionName='([^']+)'", info); target = int(re.search(r"targetSdkVersion:'(\d+)'", info).group(1))
say(f"## Landlordspaces {ver.group(2)} ({ver.group(1)}) and Google Play")
say(f"- Android version aimed at: {target}"); target >= 36 or bad.append('the app must aim at Android 16 (36) or higher')
for f in (apk, aab): say(f"- {os.path.basename(f)}: {os.path.getsize(f) / 1e6:.1f} MB, code {dex(zipfile.ZipFile(f)) / 1e6:.1f} MB")
z = zipfile.ZipFile(aab); size = dex(z); meta = [n for n in z.namelist() if n.endswith('r8.json')]
if not meta: bad.append('the bundle has no r8.json: code optimisation is off')
else:
    j = json.loads(z.read(meta[0])); st = j.get('stats') or {}; op = j.get('options') or {}
    print('r8.json stats', json.dumps(st), 'options', json.dumps({k: v for k, v in op.items() if not isinstance(v, (dict, list))}))
    for name, key in (('shrinking', 'noShrinkingPercentage'), ('optimisation', 'noOptimizationPercentage'), ('obfuscation', 'noObfuscationPercentage')):
        if key not in st: bad.append(f'{name}: no figure in r8.json'); continue
        v = 100 - float(st[key]); say(f"- {name}: {v:.1f}% (Play asks for 25%)"); v >= 25 or size <= 10e6 or bad.append(f'{name} is under 25%')
libs = [n for n in z.namelist() if n.endswith('.so') and ('/arm64-v8a/' in n or '/x86_64/' in n)]
off = [n for n in libs if aligned(z.read(n)) is False]; say(f"- 16 KB memory pages: {len(libs) - len(off)} of {len(libs)} libraries ready")
if off: bad.append('not ready for 16 KB pages: ' + ', '.join(off))
say('**Ready for Google Play**' if not bad else '**NOT ready:** ' + '; '.join(bad))
if os.environ.get('GITHUB_STEP_SUMMARY'): open(os.environ['GITHUB_STEP_SUMMARY'], 'a').write('\n'.join(out) + '\n')
sys.exit(1 if bad else 0)
