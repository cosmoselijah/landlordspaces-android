'use strict';
// Google / Facebook sign-in: opens the normal browser, waits on this computer only (127.0.0.1) for the one-time code, then signs the app in.
const http = require('http');
const { secret, CODE } = require('./rules');
let open = null;
function stop() { if (open) { clearTimeout(open.timer); open.server.close(); open = null; } }
const page = t => `<!doctype html><meta charset="utf-8"><title>Landlordspaces</title><style>body{font:16px "Segoe UI",system-ui,sans-serif;display:grid;place-items:center;min-height:100vh;margin:0;background:#f6f8f7;color:#16302b;text-align:center}</style><div><h2>${t}</h2><p>You can close this tab and go back to the Landlordspaces app.</p></div>`;
function start({ origin, provider, next, openBrowser, finish }) {
  stop();
  const s = secret();
  const server = http.createServer((req, res) => {
    const u = new URL(req.url, 'http://127.0.0.1'), code = u.searchParams.get('code') || '';
    if (req.method !== 'GET' || u.pathname !== '/cb' || !CODE.test(code)) { res.writeHead(404); return res.end(); }
    res.writeHead(200, { 'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', Connection: 'close' }); res.end(page('You are signed in'));
    stop();
    finish(`${origin}/auth/app-handoff?code=${encodeURIComponent(code)}&verifier=${s.verifier}`);
  });
  server.on('error', () => stop());
  server.listen(0, '127.0.0.1', () => {
    const q = new URLSearchParams({ app: 'desktop', ch: s.challenge, port: String(server.address().port) }); if (next) q.set('next', next);
    openBrowser(`${origin}/auth/${provider}?${q}`);
  });
  open = { server, timer: setTimeout(stop, 10 * 60 * 1000) };
}
module.exports = { start, stop };
