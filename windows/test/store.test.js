const test = require('node:test'), assert = require('node:assert'), fs = require('fs'), path = require('path'), S = require('../scripts/store'), R = f => fs.readFileSync(path.join(__dirname, '..', f), 'utf8');
test('the Store identity: empty builds a test package, half filled is refused, a real one is used as it is', () => {
  assert.equal(S.identity({}).test, true); assert.throws(() => S.identity({ identityName: '12345Landlordspaces.Landlordspaces' })); assert.throws(() => S.identity({ identityName: 'A.B', publisher: 'Landlordspaces', publisherDisplayName: 'L' }));
  const v = { identityName: '12345Landlordspaces.Landlordspaces', publisher: 'CN=AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE', publisherDisplayName: 'Landlordspaces' }, x = S.appx(S.identity(v)); for (const k in v) assert.equal(x[k], v[k]);
  assert(!/TEST/.test(x.artifactName)); assert(/TEST/.test(S.appx(S.identity({})).artifactName)); });
test('the Store copy never updates itself and asks Windows for only what it uses', () => {
  assert(/store\.on \? \(manual \? store\.openUpdates\(\) : null\) : update\.check/.test(R('app/main.js'))); assert.deepEqual(S.appx(S.identity({})).capabilities, ['runFullTrust', 'internetClient', 'location', 'microphone', 'webcam']); });
test('every picture the Store needs is there', () => { const L = fs.readdirSync(path.join(__dirname, '..', 'build/appx')); for (const n of ['StoreLogo', 'Square44x44Logo', 'Square150x150Logo', 'Wide310x150Logo', 'SmallTile', 'LargeTile']) for (const s of [100, 125, 150, 200, 400]) assert(L.includes(`${n}.scale-${s}.png`), n + s); });
