'use strict';
// Looks on landlordspaces.com for a newer app, asks, downloads it, checks the file's fingerprint and only then installs it.
const { app, dialog, net } = require('electron');
const fs = require('fs'), path = require('path'), crypto = require('crypto'), { spawn } = require('child_process');
const { newer } = require('./rules');
const FILE = 'Landlordspaces-Setup.exe';
let busy = false, later = '';
async function latest(origin) {
  const r = await net.fetch(origin + '/downloads/latest.json', { cache: 'no-store' }); if (!r.ok) throw new Error('HTTP ' + r.status);
  const f = ((await r.json()).files || {})[FILE];
  return f && /^\d+\.\d+\.\d+$/.test(f.version || '') && /^[a-f0-9]{64}$/.test(f.sha256 || '') && f.size > 1e6 ? f : null;
}
async function download(origin, f, onProgress) {
  const dir = fs.mkdtempSync(path.join(app.getPath('temp'), 'landlordspaces-')), file = path.join(dir, FILE), hash = crypto.createHash('sha256');
  const r = await net.fetch(origin + '/downloads/' + FILE, { cache: 'no-store' }); if (!r.ok) throw new Error('HTTP ' + r.status);
  const out = fs.openSync(file, 'w'); let n = 0;
  try { for await (const c of r.body) { n += c.length; if (n > f.size) break; hash.update(c); fs.writeSync(out, c); onProgress(n / f.size); } } finally { fs.closeSync(out); }
  if (n !== f.size || hash.digest('hex') !== f.sha256) { fs.rmSync(dir, { recursive: true, force: true }); throw new Error('The downloaded file did not match, so it was deleted.'); }
  return file;
}
async function check({ origin, win, manual, beforeQuit }) {
  if (busy) return; busy = true;
  try {
    const f = await latest(origin);
    if (!f || !newer(f.version, app.getVersion())) { if (manual) await dialog.showMessageBox(win, { type: 'info', message: 'You have the newest version', detail: 'Landlordspaces ' + app.getVersion() }); return; }
    if (!manual && later === f.version) return;
    const a = await dialog.showMessageBox(win, { type: 'info', message: 'A new version of Landlordspaces is ready', detail: `Version ${f.version} (${Math.round(f.size / 1048576)} MB). The app closes for a moment to install it, then opens again.`, buttons: ['Update now', 'Later'], defaultId: 0, cancelId: 1 });
    if (a.response !== 0) { later = f.version; return; }
    const file = await download(origin, f, p => win.setProgressBar(Math.min(1, p)));
    win.setProgressBar(-1); beforeQuit();
    spawn(file, ['--updated', '/S', '--force-run'], { detached: true, stdio: 'ignore' }).unref();
    app.quit();
  } catch (e) {
    win.setProgressBar(-1);
    if (manual) await dialog.showMessageBox(win, { type: 'warning', message: 'The update could not be completed', detail: 'Check your internet connection and try again.' });
  } finally { busy = false; }
}
module.exports = { check, latest };
