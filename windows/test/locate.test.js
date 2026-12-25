const test = require('node:test'), assert = require('node:assert'), L = require('../app/locate');
test('Windows answers are checked', () => {
  assert.deepEqual(L.parse('noise\r\n{"lat":4.81,"lng":7.05,"accuracy":90,"from":"windows"}\r\n'), { ok: true, lat: 4.81, lng: 7.05, accuracy: 90, from: 'windows' });
  assert.equal(L.parse('{"off":true}').off, true); for (const x of ['', 'x', '{"none":"t"}', '{"lat":0,"lng":0}', '{"lat":95,"lng":1}', '{"lat":"4","lng":"7"}', 'null']) assert.equal(L.parse(x).ok, false, x); });
test('one question at a time, a recent answer is reused, a failure is not remembered', async () => {
  let n = 0, now = 1e6, fail = true; const w = L.make(async () => { n++; return fail ? { ok: false, off: true } : { ok: true, lat: 4.8, lng: 7, accuracy: 50 }; }, () => now);
  assert.equal((await w.get(0)).off, true); fail = false; const [a, b] = await Promise.all([w.get(0), w.get(0)]); assert.equal(n, 2); assert.equal(a.lat, b.lat);
  now += 20000; await w.get(0); assert.equal(n, 2); now += 300000; await w.get(600000); assert.equal(n, 2); await w.get(0); assert.equal(n, 3); w.forget(); await w.get(600000); assert.equal(n, 4); });
test('nothing from a page can reach the script', () => { assert(!/\$\{/.test(L.SCRIPT)); });
