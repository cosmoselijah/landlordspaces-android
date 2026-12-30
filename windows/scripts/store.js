'use strict';
// Builds the Microsoft Store package (dist/Landlordspaces-Store.appx) with the identity in store.json.
// While store.json is empty it builds a TEST package that the Store does not accept, so everything else can be checked first.
const fs = require('fs'), path = require('path'), ROOT = path.join(__dirname, '..'), pkg = require('../package.json');
/** The identity to build with. Throws when only some values are filled in, or when one cannot be right. */
function identity(s) {
  const v = { identityName: String(s.identityName || '').trim(), publisher: String(s.publisher || '').trim(), publisherDisplayName: String(s.publisherDisplayName || '').trim() }, n = Object.values(v).filter(Boolean).length;
  if (!n) return { test: true, identityName: 'Landlordspaces.Test', publisher: 'CN=Landlordspaces Test', publisherDisplayName: 'Landlordspaces (test)' };
  if (n < 3) throw new Error('store.json needs all three values from Partner Center.');
  if (!/^[A-Za-z0-9.-]{3,50}$/.test(v.identityName)) throw new Error('identityName does not look like a Package/Identity/Name.');
  if (!/^CN=.{3,}/.test(v.publisher)) throw new Error('publisher must start with CN=, exactly as Partner Center shows it.');
  return { test: false, ...v };
}
/** The manifest settings. The version ends in .0 because the Store keeps the last number for itself. */
function appx(id) {
  return { identityName: id.identityName, publisher: id.publisher, publisherDisplayName: id.publisherDisplayName, applicationId: 'Landlordspaces', displayName: id.test ? 'Landlordspaces (test)' : 'Landlordspaces', backgroundColor: 'transparent',
    languages: ['en-US'], // one Store page to write; the website inside still offers every language
    capabilities: ['runFullTrust', 'internetClient', 'location', 'microphone', 'webcam'], minVersion: '10.0.17763.0', maxVersionTested: '10.0.26100.0',
    artifactName: id.test ? 'Landlordspaces-Store-TEST.${ext}' : 'Landlordspaces-Store.${ext}' };
}
module.exports = { identity, appx };
if (require.main === module) {
  const id = identity(JSON.parse(fs.readFileSync(path.join(ROOT, 'store.json'), 'utf8'))), { build, Platform, Arch } = require('electron-builder');
  build({ projectDir: ROOT, publish: 'never', targets: Platform.WINDOWS.createTarget('appx', Arch.x64), config: { ...pkg.build, appx: appx(id) } })
    .then(f => { console.log((id.test ? 'TEST PACKAGE (fill in store.json for the real one): ' : 'STORE PACKAGE: ') + f.join(', ')); }, e => { console.error(e.message); process.exit(1); });
}
