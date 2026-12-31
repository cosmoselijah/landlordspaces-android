#!/usr/bin/env python3
"""v3.37.0: the build stops when a screen can no longer be opened, or when My Workspace, All tools or Explore holds an address the app does not know.
Reads the Kotlin source and the sample answers of the website (src/test/resources/shell702_*.json). No emulator needed."""
import json, pathlib, re, sys
here = pathlib.Path(__file__).resolve().parent.parent; src = here / 'app/src/main/java/com/landlordspaces/app'; res = here / 'app/src/test/resources'
code = {p.name: re.sub(r'^\s*//.*$', '', p.read_text(), flags=re.M) for p in src.glob('*.kt')}; every = '\n'.join(code.values()); bad = []
# 1. every screen has a door: it is opened somewhere, outside its own declaration, the list that draws it and the lists of quiet or open screens
routes = re.findall(r'^data (?:object|class) (\w+)(?:\(.*\))? : Screen', every, re.M); OLD = {'WorkspaceRoute', 'TmHomeRoute'} # never had a button; kept for old saved states
for r in routes:
    lines = [l for f, t in code.items() for l in t.split('\n') if re.search(r'\b' + r + r'\b', l)]
    opens = [l for l in lines if not re.match(r'^data ', l) and not re.match(r'^import ', l) and re.search(r'(push|open|add)\(\s*' + r + r'\b|-> ' + r + r'\b|let \{ ' + r + r'\b|\?: ' + r + r'\b|else ' + r + r'\b|DocCheckRoute\(|null -> ' + r, l)]
    if not opens and r not in OLD: bad.append('no door to ' + r)
main = code['MainActivity.kt']
for r in routes:
    if not re.search(r'(^|[\s,])(is )?' + r + r'(,[^>]*)? ->', main, re.M) and not re.search(r'is ' + r + r'\b', main): bad.append('not drawn: ' + r)
# 2. every address My Workspace, All tools and Explore can open is known to the app
known = '\n'.join(code[f] for f in ('MainActivity.kt', 'Hub603.kt', 'Services606.kt', 'Portfolio679.kt', 'DocCheck663.kt'))
PAGES = {'/account/enquiries', '/account/buildings', '/account/rent', '/account/reservations', '/account/analytics', '/agents', '/tools/investment-insights'} # drawn from the website's own description of the page
to = set()
for f in sorted(res.glob('shell702_*.json')):
    d = json.loads(f.read_text()); to |= {t['to'] for t in d['tools'] + d['quick']} | {t['to'] for s in d['sections'] for t in s['tools']} | ({d['gate']['to']} if d.get('gate') else set())
to |= set(re.findall(r'Door\("[^"]+", "[^"]*", Icons\.[\w.]+, "([^"]+)"', code['Shell702.kt']))
for t in sorted(to):
    p = t.split('?')[0].split('#')[0]; ok = p in PAGES or f'"{p}"' in known or (p.startswith('/portfolios') and '"portfolios"' in known) or (p == '/account/portfolio' and '"portfolio"' in known) or (p == '/verify' and 'docRoute' in known) or p in ('/for-sale', '/for-rent', '/search')
    if not ok: bad.append('address not known: ' + t)
if len(to) < 45: bad.append('too few addresses read: %d' % len(to))
# 3. one bottom bar, in the agreed order
if re.findall(r'NavDest\("(\w+)"', code['Shell702.kt']) != ['home', 'explore', 'map', 'saved', 'profile']: bad.append('the five tabs changed')
for d in ('"messages" ->', '"properties" ->', '"money" ->', '"overview" ->', '"search" ->'):
    if d not in main[main.index('fun go702'):main.index('fun go(e: String')]: bad.append('an earlier tab has no new place: ' + d)
print(f'{len(routes)} screens, {len(to)} addresses checked'); [print('FAIL', b) for b in bad]; sys.exit(1 if bad else 0)
