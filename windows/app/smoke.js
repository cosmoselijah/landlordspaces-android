'use strict';
// Used only by the build machine: opens the real site in the packaged app, records what happened and closes.
const fs = require('fs'), path = require('path');
exports.run = async ({ win, app, dir, R, ORIGIN, update, setLocation, locate }) => {
  const wait = ms => new Promise(r => setTimeout(r, ms)), out = { version: app.getVersion(), store: require('./store').on };
  try {
    for (let i = 0; i < 40 && (win.webContents.isLoading() || !R.ours(win.webContents.getURL())); i++) await wait(1000);
    await wait(4000);
    out.url = win.webContents.getURL(); out.title = win.getTitle(); out.visible = win.isVisible();
    Object.assign(out, await win.webContents.executeJavaScript(`({ua:navigator.userAgent,bridge:typeof lsDesktop==='object'&&typeof lsDesktop.alert==='function',node:typeof require,google:!!document.querySelector('a[href^="/auth/google"]'),text:document.body.innerText.slice(0,300)})`));
    try { out.latest = await update.latest(ORIGIN); out.updateCheck = 'ok'; } catch (e) { out.updateCheck = e.message; }
    // location: the page's own standard call must be answered by Windows (a position, or a clear "switched off")
    const js = s => win.webContents.executeJavaScript(s);
    out.locBefore = await js("navigator.permissions.query({name:'geolocation'}).then(p=>p.state)"); setLocation(true); await wait(500);
    out.locAfter = await js("navigator.permissions.query({name:'geolocation'}).then(p=>p.state)"); out.windows = await locate.ask();
    out.page = await js("new Promise(r=>navigator.geolocation.getCurrentPosition(p=>r({lat:p.coords.latitude,lng:p.coords.longitude,accuracy:p.coords.accuracy}),e=>r({code:e.code,message:e.message}),{timeout:8000,maximumAge:600000}))");
    fs.writeFileSync(path.join(dir, 'window.png'), (await win.webContents.capturePage()).toPNG());
  } catch (e) { out.error = e.message; }
  fs.writeFileSync(path.join(dir, 'result.json'), JSON.stringify(out, null, 1)); app.exit(0);
};
