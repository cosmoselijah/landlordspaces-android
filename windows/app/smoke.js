'use strict';
// Used only by the build machine: opens the real site in the packaged app, records what happened and closes.
const fs = require('fs'), path = require('path');
exports.run = async ({ win, app, dir, R, ORIGIN, update }) => {
  const wait = ms => new Promise(r => setTimeout(r, ms)), out = { version: app.getVersion() };
  try {
    for (let i = 0; i < 40 && (win.webContents.isLoading() || !R.ours(win.webContents.getURL())); i++) await wait(1000);
    await wait(4000);
    out.url = win.webContents.getURL(); out.title = win.getTitle(); out.visible = win.isVisible();
    Object.assign(out, await win.webContents.executeJavaScript(`({ua:navigator.userAgent,bridge:typeof lsDesktop==='object'&&typeof lsDesktop.alert==='function',node:typeof require,google:!!document.querySelector('a[href^="/auth/google"]'),text:document.body.innerText.slice(0,300)})`));
    try { out.latest = await update.latest(ORIGIN); out.updateCheck = 'ok'; } catch (e) { out.updateCheck = e.message; }
    fs.writeFileSync(path.join(dir, 'window.png'), (await win.webContents.capturePage()).toPNG());
  } catch (e) { out.error = e.message; }
  fs.writeFileSync(path.join(dir, 'result.json'), JSON.stringify(out, null, 1)); app.exit(0);
};
