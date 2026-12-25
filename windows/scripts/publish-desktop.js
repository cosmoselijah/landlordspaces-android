// Puts the Windows installer on the Downloads page and tells installed apps about it.
//   node scripts/publish-desktop.js /root/Landlordspaces-Setup.exe
// The version is read from the file itself. The new file is put in place only when it is complete.
const fs = require('fs'), path = require('path'), crypto = require('crypto');
const NAME = 'Landlordspaces-Setup.exe', DIR = process.env.LS_DOWNLOADS || path.join(__dirname, '..', 'public', 'downloads');
const stop = m => { console.error('NOT PUBLISHED: ' + m); process.exit(1); };
const src = process.argv[2]; if (!src || !fs.existsSync(src)) stop('the installer was not found. Check the path: ' + (src || '(none given)'));
const buf = fs.readFileSync(src);
if (buf.length < 30e6 || buf.toString('latin1', 0, 2) !== 'MZ') stop('this is not a complete Windows installer (' + buf.length + ' bytes).');
const field = k => { const key = Buffer.from(k + '\0', 'utf16le'), i = buf.indexOf(key); if (i < 0) return ''; let p = i + key.length; while (buf[p] === 0 && buf[p + 1] === 0) p += 2; let s = ''; for (let c; (c = buf.readUInt16LE(p)) && s.length < 60; p += 2) s += String.fromCharCode(c); return s; };
if (field('ProductName') !== 'Landlordspaces') stop('this installer is not the Landlordspaces app.');
const version = (/^\d+\.\d+\.\d+/.exec(field('ProductVersion')) || [''])[0]; if (!version) stop('the version could not be read from the installer.');
fs.mkdirSync(DIR, { recursive: true });
const sha256 = crypto.createHash('sha256').update(buf).digest('hex'), json = path.join(DIR, 'latest.json');
let meta = {}; try { meta = JSON.parse(fs.readFileSync(json, 'utf8')); } catch (e) { /* first time */ }
const files = { ...(meta.files || {}) }; delete files['Landlordspace-Setup.exe']; files[NAME] = { size: buf.length, sha256, version };
const put = (f, d) => { fs.writeFileSync(f + '.new', d); fs.renameSync(f + '.new', f); };
put(path.join(DIR, NAME), buf); put(json, JSON.stringify({ version, built: new Date().toISOString(), files }, null, 2));
console.log('PUBLISHED: Landlordspaces for Windows ' + version + ' (' + Math.round(buf.length / 1048576) + ' MB)\nSHA-256 ' + sha256);
