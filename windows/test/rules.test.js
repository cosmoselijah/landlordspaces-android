const test = require('node:test'), assert = require('node:assert'), http = require('http'), crypto = require('crypto');
const rules = require('../app/rules'), social = require('../app/social'), R = rules.make('https://landlordspaces.com'), H = 'https://landlordspaces.com/account';
test('only the real site counts as ours', () => { for (const u of ['https://landlordspaces.com/x', 'https://www.landlordspaces.com/']) assert(R.ours(u)); for (const u of ['http://landlordspaces.com/', 'https://landlordspaces.com.evil.com/', 'https://evil.com/landlordspaces.com', 'https://landlordspaces.com:8443/', 'file:///c:/x', 'nonsense', 'https://landlordspaces.com@evil.com/']) assert(!R.ours(u), u); });
test('links go to the right place', () => {
  assert.equal(R.decide(H, 'https://landlordspaces.com/search'), 'inside'); assert.equal(R.decide(H, 'https://checkout.flutterwave.com/v3/x'), 'inside'); assert.equal(R.decide(H, 'https://notflutterwave.com/'), 'browser');
  assert.equal(R.decide('https://checkout.paystack.com/x', 'https://bank.example/3ds'), 'inside'); assert.equal(R.decide(H, 'https://wa.me/234'), 'browser');
  for (const u of ['file:///c:/windows', 'javascript:alert(1)', 'ms-settings:', 'data:text/html,x']) assert.equal(R.decide(H, u), 'block', u); });
test('Google and Facebook use the browser, their return pages do not', () => { assert.equal(R.decide(H, 'https://landlordspaces.com/auth/google?next=%2Fsaved'), 'social'); assert.equal(R.social('https://landlordspaces.com/auth/google?next=%2Fsaved').next, '/saved'); assert.equal(R.decide(H, 'https://landlordspaces.com/auth/app-handoff?code=1'), 'inside'); });
test('versions compare as numbers', () => { assert(rules.newer('2.0.10', '2.0.9')); assert(!rules.newer('2.0.0', '2.0.0')); assert(!rules.newer('1.9.9', '2.0.0')); });
test('browser sign-in accepts one valid code on this computer only', async () => {
  const get = u => new Promise((ok, no) => http.get(u, r => { r.resume(); r.on('end', () => ok(r.statusCode)); }).on('error', no)); let opened, done;
  const o = new Promise(r => { opened = r; }), d = new Promise(r => { done = r; });
  social.start({ origin: 'https://landlordspaces.com', provider: 'google', next: '/saved', openBrowser: opened, finish: done });
  const u = new URL(await o), p = u.searchParams.get('port'), code = 'a'.repeat(43); assert.equal(u.searchParams.get('app'), 'desktop'); assert.equal(u.searchParams.get('next'), '/saved');
  assert.equal(await get(`http://127.0.0.1:${p}/cb?code=bad`), 404); assert.equal(await get(`http://127.0.0.1:${p}/cb?code=${code}`), 200);
  const f = new URL(await d); assert.equal(f.pathname, '/auth/app-handoff'); assert.equal(crypto.createHash('sha256').update(f.searchParams.get('verifier')).digest('hex'), u.searchParams.get('ch'));
  await assert.rejects(get(`http://127.0.0.1:${p}/cb?code=${code}`)); });
