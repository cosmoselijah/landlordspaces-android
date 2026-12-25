'use strict';
// Where this computer is, from Windows itself (Settings > Privacy & security > Location). The window's built-in location needs a paid
// Google key and never answered. Windows is asked through its own PowerShell with a fixed script: nothing from a page is ever put into it.
const { execFile } = require('child_process'), path = require('path');
const SCRIPT = `
$ProgressPreference='SilentlyContinue'; $ErrorActionPreference='Stop'
function Say($o){ [Console]::Out.WriteLine(($o | ConvertTo-Json -Compress)) }
$why=''
try {
  Add-Type -AssemblyName System.Runtime.WindowsRuntime
  $null=[Windows.Devices.Geolocation.Geolocator,Windows.Devices.Geolocation,ContentType=WindowsRuntime]
  $as=([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation\`1' })[0]
  function Wait-For($op,$type,$ms){ $t=$as.MakeGenericMethod($type).Invoke($null,@($op)); if(-not $t.Wait($ms)){ throw 'timeout' }; $t.Result }
  $a='Unspecified'; try { $a=[string](Wait-For ([Windows.Devices.Geolocation.Geolocator]::RequestAccessAsync()) ([Windows.Devices.Geolocation.GeolocationAccessStatus]) 20000) } catch { }
  if($a -eq 'Denied'){ Say @{off=$true}; exit 0 }
  $g=New-Object Windows.Devices.Geolocation.Geolocator; $g.DesiredAccuracy=[Windows.Devices.Geolocation.PositionAccuracy]::High
  $c=(Wait-For ($g.GetGeopositionAsync()) ([Windows.Devices.Geolocation.Geoposition]) 15000).Coordinate
  Say @{lat=[double]$c.Point.Position.Latitude; lng=[double]$c.Point.Position.Longitude; accuracy=[double]$c.Accuracy; from='windows'}; exit 0
} catch { $why=[string]$_.Exception.Message; if($_.Exception.InnerException){ $why+=' / '+$_.Exception.InnerException.Message } }
try {
  Add-Type -AssemblyName System.Device
  $w=New-Object System.Device.Location.GeoCoordinateWatcher([System.Device.Location.GeoPositionAccuracy]::High); $w.Start($true)
  $end=(Get-Date).AddSeconds(10); while((Get-Date) -lt $end -and $w.Position.Location.IsUnknown -and $w.Permission -ne 'Denied'){ Start-Sleep -Milliseconds 250 }
  if($w.Permission -eq 'Denied'){ Say @{off=$true}; exit 0 }
  $l=$w.Position.Location; if(-not $l.IsUnknown){ Say @{lat=[double]$l.Latitude; lng=[double]$l.Longitude; accuracy=[double]$l.HorizontalAccuracy; from='sensor'}; exit 0 }
} catch { $why+=' | '+[string]$_.Exception.Message }
Say @{none=$why}
`;
/** What Windows answered, checked: {ok,lat,lng,accuracy} or {ok:false, off:true when location is switched off in Windows}. */
function parse(text) {
  let j = null; try { j = JSON.parse(String(text || '').trim().split(/\r?\n/).pop()); } catch (e) { return { ok: false, why: 'no answer' }; }
  if (j && j.off) return { ok: false, off: true };
  const lat = j && j.lat, lng = j && j.lng;
  if (typeof lat !== 'number' || typeof lng !== 'number' || Math.abs(lat) > 90 || Math.abs(lng) > 180 || (lat === 0 && lng === 0)) return { ok: false, why: String((j && j.none) || 'no position').slice(0, 300) };
  return { ok: true, lat, lng, accuracy: Number.isFinite(j.accuracy) && j.accuracy > 0 ? j.accuracy : 5000, from: j.from || '' };
}
function ask() {
  if (process.platform !== 'win32') return Promise.resolve({ ok: false, why: 'not Windows' });
  const exe = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32', 'WindowsPowerShell', 'v1.0', 'powershell.exe');
  return new Promise(done => execFile(exe, ['-NoProfile', '-NonInteractive', '-NoLogo', '-EncodedCommand', Buffer.from(SCRIPT, 'utf16le').toString('base64')], { timeout: 50000, windowsHide: true, maxBuffer: 65536 },
    (e, out) => { const r = parse(out); done(r.ok || r.off || !e ? r : { ok: false, why: String(e.message).slice(0, 120) }); }));
}
/** One question to Windows at a time; a recent answer is reused. */
function make(source = ask, clock = Date.now) {
  let last = null, busy = null;
  return {
    last: () => last, forget: () => { last = null; },
    get(maxAge) {
      if (last && clock() - last.at <= Math.max(30000, Math.min(Number(maxAge) || 0, 3600000))) return Promise.resolve(last);
      if (!busy) busy = source().then(r => { if (r.ok) last = { ...r, at: clock() }; return r.ok ? last : r; }, () => ({ ok: false })).finally(() => { busy = null; });
      return busy;
    },
  };
}
module.exports = { make, ask, parse, SCRIPT };
