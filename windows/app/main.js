'use strict';
const { app, BrowserWindow, Menu, Tray, Notification, dialog, ipcMain, nativeImage, screen, session, shell } = require('electron');
const fs = require('fs'), path = require('path');
const rules = require('./rules'), social = require('./social'), update = require('./update'), locate = require('./locate'), store = require('./store');

const ORIGIN = (!app.isPackaged && process.env.LS_ORIGIN) || 'https://landlordspaces.com';
const R = rules.make(ORIGIN), ID = 'com.landlordspaces.desktop', SMOKE = process.env.LS_SMOKE || (process.argv.find(a => a.startsWith('--ls-smoke=')) || '').slice(11);
const asset = f => path.join(__dirname, 'assets', f);
let win = null, splash = null, tray = null, quitting = false, retry = null, wanted = ORIGIN + '/';

if (!store.on) app.setAppUserModelId(ID); // the Store gives its copy a name of its own
if (SMOKE) app.setPath('userData', path.join(SMOKE, 'profile'));
if (!app.requestSingleInstanceLock()) { app.quit(); return; }
app.on('second-instance', () => show());
app.userAgentFallback = app.userAgentFallback.replace(/ (landlordspaces-desktop|Landlordspaces|Electron)\/\S+/gi, '') + ` LandlordspaceDesktop/${app.getVersion()} (${process.platform})`;

// ---- small settings file
const SF = () => path.join(app.getPath('userData'), 'settings.json');
let S = {}; const save = p => { Object.assign(S, p); try { fs.writeFileSync(SF(), JSON.stringify(S)); } catch (e) { /* not critical */ } };

function show() { if (!win) return; if (win.isMinimized()) win.restore(); win.show(); win.focus(); }
const go = url => { wanted = url; return win.loadURL(url).catch(() => {}); }; // failures are handled by did-fail-load
// the marketplace homepage: the referrer tells the site this is a click inside the app, not a new launch
const home = () => { wanted = ORIGIN + '/'; return win.loadURL(ORIGIN + '/', { httpReferrer: ORIGIN + '/' }).catch(() => {}); };
const openOutside = url => { if (rules.external(url)) shell.openExternal(url).catch(() => {}); };
function signIn(s) { social.start({ origin: ORIGIN, provider: s.provider, next: s.next, openBrowser: openOutside, finish: url => { show(); go(url); } }); }

// ---- camera, microphone and location: ask once, remember the answer. Everything is refused to any other site.
const ASK = { media: 'use your camera and microphone', geolocation: 'see where you are' }, FREE = new Set(['notifications', 'fullscreen', 'clipboard-sanitized-write']);
function permissions(ses) {
  ses.setPermissionCheckHandler((wc, p, origin) => R.ours(origin) && (FREE.has(p) || (!!ASK[p] && S['allow_' + p] === true)));
  ses.setPermissionRequestHandler(async (wc, p, cb, d) => {
    if (!R.ours(d.requestingUrl || wc.getURL())) return cb(false);
    if (FREE.has(p)) return cb(true);
    if (!ASK[p]) return cb(false);
    if (p === 'geolocation') return cb(await allowLocation());
    if (S['allow_' + p] === undefined) {
      const a = await dialog.showMessageBox(win, { type: 'question', message: `Allow Landlordspaces to ${ASK[p]}?`, detail: 'You can change this later from the Landlordspaces icon near the clock.', buttons: ['Allow', 'Do not allow'], defaultId: 0, cancelId: 1 });
      save({ ['allow_' + p]: a.response === 0 }); trayMenu();
    }
    cb(S['allow_' + p] === true);
  });
}

// ---- location: asked once, then read from Windows (locate.js)
const where = locate.make(!app.isPackaged && process.env.LS_FAKE_LOCATION ? async () => locate.parse(process.env.LS_FAKE_LOCATION) : undefined);
const locState = () => (S.allow_geolocation === undefined ? 'prompt' : S.allow_geolocation ? 'granted' : 'denied');
function tellLocation() { for (const w of BrowserWindow.getAllWindows()) if (R.ours(w.webContents.getURL())) w.webContents.send('ls-locate-state', locState()); }
function setLocation(on) { save({ allow_geolocation: on }); if (!on) where.forget(); trayMenu(); tellLocation(); }
let asking = null;
function allowLocation() {
  if (S.allow_geolocation !== undefined) return Promise.resolve(S.allow_geolocation === true);
  if (!asking) asking = dialog.showMessageBox(win, { type: 'question', message: 'Show homes and professionals near you?', detail: 'Landlordspaces can read where this computer is from Windows. You can change this later from the Landlordspaces icon near the clock.', buttons: ['Allow location', 'Not now'], defaultId: 0, cancelId: 1 })
    .then(a => { setLocation(a.response === 0); return a.response === 0; }).finally(() => { asking = null; });
  return asking;
}
let offTold = 0;
async function switchedOff() { // Windows' own switch is off: say where it is, and open it on request
  if (Date.now() - offTold < 60000 || !win) return; offTold = Date.now();
  const a = await dialog.showMessageBox(win, { type: 'info', message: 'Location is switched off in Windows', detail: 'Turn on "Location services" and "Let desktop apps access your location", then press the location button again.', buttons: ['Open Windows settings', 'Close'], defaultId: 0, cancelId: 1 });
  if (a.response === 0) shell.openExternal('ms-settings:privacy-location').catch(() => {});
}
ipcMain.handle('ls-locate-state', e => (e.senderFrame && R.ours(e.senderFrame.url) ? locState() : 'denied'));
ipcMain.handle('ls-locate', async (e, o) => {
  if (!e.senderFrame || !R.ours(e.senderFrame.url)) return { ok: false, denied: true };
  if (S.allow_geolocation === false && o && o.tapped) save({ allow_geolocation: undefined }); // pressing a location button after "Not now" asks again
  if (!(await allowLocation())) return { ok: false, denied: true };
  const r = await where.get(o && o.maxAge); if (r.off && o && o.tapped) switchedOff();
  return r;
});
async function firstLocation() { // once, after the first page is up; later starts only refresh the position when it was allowed
  if (process.platform !== 'win32' && !process.env.LS_FAKE_LOCATION) return;
  if (S.allow_geolocation === undefined) { if (!win || !win.isVisible() || !R.ours(win.webContents.getURL())) return void setTimeout(firstLocation, 15000); if (!(await allowLocation())) return; }
  if (S.allow_geolocation) where.get(600000);
}

// ---- rules for every window the app opens
const PREFS = { preload: path.join(__dirname, 'preload.js'), additionalArguments: ['--ls-origin=' + R.origin], partition: 'persist:landlordspaces', contextIsolation: true, sandbox: true, nodeIntegration: false, plugins: true, spellcheck: true };
app.on('web-contents-created', (e, wc) => {
  const guard = (ev, to) => {
    const d = R.decide(wc.getURL(), to); if (d === 'inside') return;
    ev.preventDefault();
    if (d === 'social') signIn(R.social(to)); else if (d === 'browser') openOutside(to);
  };
  wc.on('will-navigate', ev => { if (ev.isMainFrame !== false) guard(ev, ev.url); });
  wc.on('will-redirect', ev => { if (ev.isMainFrame !== false) guard(ev, ev.url); });
  wc.on('will-attach-webview', ev => ev.preventDefault());
  wc.setWindowOpenHandler(({ url }) => {
    if (R.social(url)) { signIn(R.social(url)); return { action: 'deny' }; }
    if (url === 'about:blank' || R.ours(url) || url.startsWith('blob:' + ORIGIN)) return { action: 'allow', overrideBrowserWindowOptions: { width: 1100, height: 800, autoHideMenuBar: true, icon: asset('icon.png'), webPreferences: PREFS } };
    openOutside(url); return { action: 'deny' };
  });
  wc.on('will-prevent-unload', ev => { // the page has something unsaved
    const w = BrowserWindow.fromWebContents(wc) || win;
    if (dialog.showMessageBoxSync(w, { type: 'question', message: 'Leave this page?', detail: 'What you typed here may not be saved.', buttons: ['Leave', 'Stay'], defaultId: 1, cancelId: 1 }) === 0) ev.preventDefault();
  });
  wc.on('context-menu', (ev, p) => {
    const t = [];
    for (const w of p.dictionarySuggestions.slice(0, 4)) t.push({ label: w, click: () => wc.replaceMisspelling(w) });
    if (t.length) t.push({ type: 'separator' });
    if (p.isEditable) t.push({ role: 'cut', enabled: p.editFlags.canCut }, { role: 'copy', enabled: p.editFlags.canCopy }, { role: 'paste', enabled: p.editFlags.canPaste }, { role: 'selectAll' });
    else if (p.selectionText) t.push({ role: 'copy' });
    if (!t.length) t.push({ label: 'Back', enabled: wc.navigationHistory.canGoBack(), click: () => wc.navigationHistory.goBack() }, { label: 'Reload', click: () => wc.reload() }, { label: 'Print', click: () => wc.print() });
    Menu.buildFromTemplate(t).popup();
  });
});

// ---- alerts: the website hands over the ones it would show, and the app shows them in Windows when it is not in front
ipcMain.on('ls-alert', (e, a) => {
  if (!e.senderFrame || !R.ours(e.senderFrame.url) || !a || typeof a.title !== 'string' || !a.title || !win || (win.isVisible() && win.isFocused()) || !Notification.isSupported()) return;
  const n = new Notification({ title: a.title, body: String(a.body || ''), icon: asset('icon.png') });
  n.on('click', () => { show(); if (!a.url) return; try { const u = new URL(a.url, ORIGIN).href; if (R.ours(u)) go(u); } catch (x) { /* not an address */ } });
  n.show(); if (win.isVisible()) win.flashFrame(true);
});

function offline() { // no internet, or the site is restarting: a friendly page that keeps trying
  clearTimeout(retry); win.loadFile(path.join(__dirname, 'offline.html')).catch(() => {});
  retry = setTimeout(() => { if (win && win.webContents.getURL().startsWith('file:')) go(wanted); }, 8000);
}
function createWindow() {
  const b = S.bounds, ok = b && screen.getAllDisplays().some(d => b.x < d.workArea.x + d.workArea.width - 80 && b.x + b.width > d.workArea.x + 80 && b.y >= d.workArea.y - 10 && b.y < d.workArea.y + d.workArea.height - 80);
  win = new BrowserWindow({ width: 1280, height: 820, ...(ok ? b : {}), minWidth: 420, minHeight: 560, show: false, backgroundColor: '#ffffff', autoHideMenuBar: true, icon: asset('icon.png'), title: 'Landlordspaces', webPreferences: { ...PREFS, backgroundThrottling: false } });
  if (S.maximized !== false && !process.argv.includes('--hidden')) win.maximize(), win.hide();
  const wc = win.webContents; let first = true;
  const ready = () => { if (!first) return; first = false; if (splash) { splash.destroy(); splash = null; } if (!process.argv.includes('--hidden')) show(); };
  wc.on('did-finish-load', ready); setTimeout(ready, 12000);
  wc.on('did-fail-load', (e, code, desc, url, main) => { if (main && code !== -3 && !url.startsWith('file:')) { if (R.ours(url)) wanted = url; offline(); } });
  wc.on('did-navigate', (e, url, status) => { if (R.ours(url)) { if ([502, 503, 504].includes(status)) { wanted = url; offline(); } else { clearTimeout(retry); wanted = url; } } });
  wc.on('page-title-updated', (e, t) => { if (!R.ours(wc.getURL())) { e.preventDefault(); let h = ''; try { h = new URL(wc.getURL()).hostname; } catch (x) { /* none */ } win.setTitle(h ? `${h} - Landlordspaces` : 'Landlordspaces'); } }); // on payment pages the real address is always visible
  wc.on('render-process-gone', (e, d) => { if (d.reason !== 'clean-exit') go(wanted); });
  win.on('focus', () => win.flashFrame(false));
  const keep = () => { if (!win.isMinimized() && win.isVisible()) save({ maximized: win.isMaximized(), ...(win.isMaximized() ? {} : { bounds: win.getBounds() }) }); };
  win.on('close', e => {
    keep(); if (quitting || S.background === false) { quitting = true; return; }
    e.preventDefault(); win.hide();
    if (!S.told) { save({ told: true }); new Notification({ title: 'Landlordspaces is still running', body: 'You will keep getting messages and alerts. To close it fully, right-click the house near the clock and choose Quit.', icon: asset('icon.png') }).show(); }
  });
  win.on('closed', () => { win = null; app.quit(); });
  win.loadURL(ORIGIN + '/', { httpReferrer: '' }).catch(() => {}); // no referrer: the site then opens the member's preferred start page
}

function trayMenu() {
  if (!tray) return;
  const login = app.getLoginItemSettings({ args: ['--hidden'] }).openAtLogin, perm = (k, label) => (S['allow_' + k] === undefined ? [] : [{ label, type: 'checkbox', checked: S['allow_' + k], click: i => save({ ['allow_' + k]: i.checked }) }]);
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Open Landlordspaces', click: show },
    { label: 'Marketplace', click: () => { show(); home(); } }, { label: 'My dashboard', click: () => { show(); go(ORIGIN + '/account/dashboard'); } },
    { label: 'Messages', click: () => { show(); go(ORIGIN + '/messages'); } }, { type: 'separator' },
    { label: 'Keep running when I close the window', type: 'checkbox', checked: S.background !== false, click: i => save({ background: i.checked }) },
    ...(store.on ? [] : [{ label: 'Open when Windows starts', type: 'checkbox', checked: login, click: i => app.setLoginItemSettings({ openAtLogin: i.checked, args: ['--hidden'] }) }]),
    ...perm('media', 'Allow camera and microphone'), { label: 'Allow location', type: 'checkbox', checked: S.allow_geolocation === true, click: i => { setLocation(i.checked); if (i.checked) where.get(0).then(r => { if (r.off) switchedOff(); }); } }, { type: 'separator' },
    { label: 'Check for updates', click: () => { show(); checkUpdate(true); } }, { label: 'Version ' + app.getVersion(), enabled: false }, { type: 'separator' },
    { label: 'Quit', click: () => { quitting = true; app.quit(); } },
  ]));
}
const checkUpdate = manual => win && (store.on ? (manual ? store.openUpdates() : null) : update.check({ origin: ORIGIN, win, manual, beforeQuit: () => { quitting = true; } }));
function appMenu() {
  const nav = f => () => { const w = BrowserWindow.getFocusedWindow(); if (w) f(w.webContents); };
  Menu.setApplicationMenu(Menu.buildFromTemplate([
    { label: 'Landlordspaces', submenu: [{ label: 'Home', accelerator: 'Alt+Home', click: () => home() }, { label: 'My dashboard', accelerator: 'Alt+D', click: () => go(ORIGIN + '/account/dashboard') }, { label: 'Print…', accelerator: 'Ctrl+P', click: nav(w => w.print()) }, { label: 'Check for updates', click: () => checkUpdate(true) }, { type: 'separator' }, { label: 'Quit', accelerator: 'Ctrl+Q', click: () => { quitting = true; app.quit(); } }] },
    { label: 'Edit', submenu: [{ role: 'undo' }, { role: 'redo' }, { type: 'separator' }, { role: 'cut' }, { role: 'copy' }, { role: 'paste' }, { role: 'selectAll' }] },
    { label: 'View', submenu: [{ label: 'Back', accelerator: 'Alt+Left', click: nav(w => w.navigationHistory.canGoBack() && w.navigationHistory.goBack()) }, { label: 'Forward', accelerator: 'Alt+Right', click: nav(w => w.navigationHistory.canGoForward() && w.navigationHistory.goForward()) }, { role: 'reload' }, { role: 'reload', accelerator: 'F5', visible: false }, { type: 'separator' }, { role: 'zoomIn' }, { role: 'zoomIn', accelerator: 'Ctrl+=', visible: false }, { role: 'zoomOut' }, { role: 'resetZoom' }, { role: 'togglefullscreen' }] },
  ]));
}

app.on('before-quit', () => { quitting = true; social.stop(); });
app.whenReady().then(() => {
  try { S = JSON.parse(fs.readFileSync(SF(), 'utf8')) || {}; } catch (e) { S = {}; }
  const ses = session.fromPartition('persist:landlordspaces'); ses.setUserAgent(app.userAgentFallback); permissions(ses);
  if (store.on) ses.on('will-download', (e, item) => { if (/^Landlordspaces?-Setup.*\.exe$/i.test(item.getFilename())) { e.preventDefault(); store.openUpdates(); } }); // the Store copy is updated by the Store only
  appMenu();
  if (!process.argv.includes('--hidden')) { splash = new BrowserWindow({ width: 420, height: 300, frame: false, resizable: false, skipTaskbar: true, backgroundColor: '#04211d', icon: asset('icon.png'), webPreferences: { sandbox: true } }); splash.loadFile(path.join(__dirname, 'splash.html')).catch(() => {}); }
  createWindow();
  tray = new Tray(nativeImage.createFromPath(asset(process.platform === 'win32' ? 'icon.ico' : 'tray.png'))); tray.setToolTip('Landlordspaces'); tray.on('click', show); trayMenu();
  if (SMOKE) return require('./smoke').run({ win, app, dir: SMOKE, R, ORIGIN, update, setLocation, locate });
  setTimeout(firstLocation, 7000);
  setTimeout(() => checkUpdate(false), 20000); setInterval(() => checkUpdate(false), 4 * 3600 * 1000);
});
