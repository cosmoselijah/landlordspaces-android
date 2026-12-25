'use strict';
// What the website can ask the app for: show a Windows alert, and (on landlordspaces.com only, after the member allows it) where this computer is.
const { contextBridge, ipcRenderer } = require('electron');
if (window === window.top) contextBridge.exposeInMainWorld('lsDesktop', {
  alert: a => ipcRenderer.send('ls-alert', { title: String((a && a.title) || '').slice(0, 120), body: String((a && a.body) || '').slice(0, 300), url: String((a && a.url) || '').slice(0, 500) }),
});
const home = (process.argv.find(a => a.startsWith('--ls-origin=')) || '').slice(12);
if (window === window.top && home && location.origin.replace('://www.', '://') === home) {
  const port = {
    locate: (maxAge, tapped) => ipcRenderer.invoke('ls-locate', { maxAge: Number(maxAge) || 0, tapped: !!tapped }),
    state: () => ipcRenderer.invoke('ls-locate-state'),
    changed: f => { ipcRenderer.on('ls-locate-state', (e, s) => f(String(s))); },
  };
  // The page keeps using the standard browser functions; only the answer now comes from Windows.
  contextBridge.executeInMainWorld({ args: [port], func: port => {
    const geo = navigator.geolocation; if (!geo) return;
    const position = r => ({ timestamp: r.at, coords: { latitude: r.lat, longitude: r.lng, accuracy: r.accuracy, altitude: null, altitudeAccuracy: null, heading: null, speed: null } });
    const problem = (code, message) => ({ code, message, PERMISSION_DENIED: 1, POSITION_UNAVAILABLE: 2, TIMEOUT: 3 });
    const once = (ok, no, o) => {
      const tapped = !!(navigator.userActivation && navigator.userActivation.isActive);
      let over = false; const limit = o && o.timeout > 0 && o.timeout < Infinity ? Math.max(o.timeout, 40000) : 0; // Windows can need longer than a phone, and the question to the member counts too
      const t = limit && setTimeout(() => { if (!over) { over = true; if (no) no(problem(3, 'Timeout')); } }, limit);
      port.locate(o && o.maximumAge, tapped).then(r => { if (over) return; over = true; clearTimeout(t); if (r && r.ok) ok(position(r)); else if (no) no(r && r.denied ? problem(1, 'Location is not allowed') : problem(2, r && r.off ? 'Location is switched off in Windows' : 'Position unavailable')); },
        () => { if (!over) { over = true; clearTimeout(t); if (no) no(problem(2, 'Position unavailable')); } });
    };
    let n = 0; const watches = new Map();
    const put = (k, v) => Object.defineProperty(geo, k, { value: v, configurable: true, writable: true });
    put('getCurrentPosition', (ok, no, o) => { if (typeof ok !== 'function') throw new TypeError('A callback is needed'); once(ok, no, o); });
    put('watchPosition', (ok, no, o) => { const id = ++n, run = () => once(p => watches.has(id) && ok(p), e => watches.has(id) && no && no(e), { ...o, maximumAge: 30000 }); watches.set(id, setInterval(() => { if (!document.hidden) run(); }, 60000)); run(); return id; });
    put('clearWatch', id => { clearInterval(watches.get(id)); watches.delete(id); });
    const P = navigator.permissions; if (!P) return;
    const query = P.query.bind(P); let shared = null;
    Object.defineProperty(P, 'query', { configurable: true, writable: true, value: d => {
      if (!d || d.name !== 'geolocation') return query(d);
      return port.state().then(s => {
        if (!shared) { shared = new EventTarget(); shared.onchange = null; shared.name = 'geolocation'; port.changed(x => { if (x === shared.state) return; shared.state = x; const e = new Event('change'); shared.dispatchEvent(e); if (typeof shared.onchange === 'function') shared.onchange(e); }); }
        shared.state = s; return shared;
      });
    } });
  } });
}
