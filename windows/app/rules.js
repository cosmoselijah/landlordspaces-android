'use strict';
// Which addresses belong inside the app, which go to the normal browser. Kept free of Electron so it can be tested.
const crypto = require('crypto');
const PAY = ['flutterwave.com', 'ravepay.co', 'paystack.com', 'paystack.co', 'stripe.com', 'monnify.com']; // payment pages must finish in the window that started them
const parse = u => { try { return new URL(u); } catch (e) { return null; } };
const under = (host, d) => host === d || host.endsWith('.' + d);

function make(origin) {
  const home = new URL(origin), bare = home.hostname.replace(/^www\./, '');
  const ours = u => { const x = parse(u); return !!x && x.protocol === home.protocol && x.port === home.port && (x.hostname === bare || x.hostname === 'www.' + bare); };
  const pay = u => { const x = parse(u); return !!x && x.protocol === 'https:' && PAY.some(d => under(x.hostname, d)); };
  // Google and Facebook refuse sign-in inside app windows: these two addresses open the normal browser instead
  const social = u => { const x = parse(u); const m = ours(u) && x.pathname.match(/^\/auth\/(google|facebook)\/?$/); return m ? { provider: m[1], next: x.searchParams.get('next') || '' } : null; };
  // from = the page shown now. While a payment is in progress the bank's own https page is allowed too.
  function decide(from, to) {
    if (social(to)) return 'social';
    if (ours(to) || pay(to)) return 'inside';
    const t = parse(to), f = parse(from);
    if (t && t.protocol === 'https:' && f && f.protocol === 'https:' && !ours(from)) return 'inside';
    return external(to) ? 'browser' : 'block';
  }
  return { origin: home.origin, ours, pay, social, decide };
}
const external = u => { const x = parse(u); return !!x && ['https:', 'http:', 'tel:', 'mailto:', 'whatsapp:'].includes(x.protocol); };
function newer(a, b) { // is version a newer than version b
  const n = v => String(v || '').split('.').map(x => parseInt(x, 10) || 0), x = n(a), y = n(b);
  for (let i = 0; i < 3; i++) { if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) > (y[i] || 0); }
  return false;
}
// a one-time secret for browser sign-in: only its fingerprint leaves the app, so a stolen code is useless without the secret
function secret() { const verifier = crypto.randomBytes(32).toString('hex'); return { verifier, challenge: crypto.createHash('sha256').update(verifier).digest('hex') }; }
const CODE = /^[\w-]{20,100}$/;
module.exports = { make, external, newer, secret, CODE };
