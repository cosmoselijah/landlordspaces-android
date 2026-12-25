package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.util.Locale
import kotlin.coroutines.resume

/* v3.7.0: exact map pins and location verification. A pin is only what the owner chose: their phone's GPS at the property,
 * the spot they moved the map to, or a search result they picked and then checked. The website decides every level. */

data object MyLocationsRoute : Screen
data class LocationRoute(val id: Int) : Screen

/** One fresh GPS reading from the satellites: older stored positions and positions from fake-location apps are never used. */
class GpsReading(val lat: Double, val lng: Double, val accuracy: Double)

@SuppressLint("MissingPermission")
suspend fun freshGps(ctx: Context, maxWaitMs: Long = 30_000, goodEnough: Float = 12f, onProgress: (Float) -> Unit = {}): Result<GpsReading> = suspendCancellableCoroutine { cont ->
    val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val granted = ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    if (!granted) { cont.resume(Result.failure(Exception("Allow precise location for Landlordspaces, then try again."))); return@suspendCancellableCoroutine }
    if (!(try { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) } catch (e: Exception) { false })) { cont.resume(Result.failure(Exception("Turn on location (GPS) on your phone, then try again."))); return@suspendCancellableCoroutine }
    val started = System.currentTimeMillis()
    var best: Location? = null
    var mock = false
    val handler = Handler(Looper.getMainLooper())
    lateinit var listener: LocationListener
    fun finish() {
        if (!cont.isActive) return
        try { lm.removeUpdates(listener) } catch (e: Exception) { }
        handler.removeCallbacksAndMessages(null)
        val b = best
        cont.resume(when {
            mock -> Result.failure(Exception("A fake-location app is active on this phone. Turn it off to verify a property."))
            b == null -> Result.failure(Exception("No GPS signal yet. Go outside or near a window, wait a few seconds and try again."))
            else -> Result.success(GpsReading(b.latitude, b.longitude, b.accuracy.toDouble()))
        })
    }
    listener = LocationListener { l ->
        val isMock = if (Build.VERSION.SDK_INT >= 31) l.isMock else @Suppress("DEPRECATION") l.isFromMockProvider
        if (isMock) { mock = true; finish(); return@LocationListener }
        if (l.time < started - 2000) return@LocationListener
        if (best == null || l.accuracy < best!!.accuracy) { best = l; onProgress(l.accuracy) }
        if (l.accuracy <= goodEnough) finish()
    }
    try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 500L, 0f, listener, Looper.getMainLooper()) }
    catch (e: Exception) { cont.resume(Result.failure(Exception("The phone could not start GPS. Try again."))); return@suspendCancellableCoroutine }
    handler.postDelayed({ finish() }, maxWaitMs)
    cont.invokeOnCancellation { try { lm.removeUpdates(listener) } catch (e: Exception) { }; handler.removeCallbacksAndMessages(null) }
}

private fun coord(v: Double) = String.format(Locale.US, "%.6f", v)

private class PinBridge(private val view: WebView, private val onMoveCb: (Double, Double, Boolean) -> Unit) {
    @JavascriptInterface fun onMove(lat: Double, lng: Double, byApp: Boolean) { view.post { onMoveCb(lat, lng, byApp) } }
}

private fun pinHtml(lat: Double, lng: Double, z: Int, js: String, css: String): String = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>__CSS__</style>
<style>html,body,#m{height:100%;margin:0;background:#dfe7e3}
#c{position:absolute;left:50%;top:50%;width:30px;height:30px;margin:-30px 0 0 -15px;z-index:999;pointer-events:none}
#c div{width:30px;height:30px;border-radius:50% 50% 50% 0;background:#d93025;transform:rotate(-45deg);border:2px solid #fff;box-shadow:0 2px 8px rgba(0,0,0,.5)}
#d{position:absolute;left:50%;top:50%;width:6px;height:6px;margin:-3px 0 0 -3px;border-radius:50%;background:#fff;border:1px solid #000;z-index:998;pointer-events:none}
.leaflet-control-attribution{font-size:9px}</style></head><body><div id="m"></div><div id="c"><div></div></div><div id="d"></div>
<script>__JS__</script>
<script>
var map=null,street,sat,acc=null,prog=true;
function init(){
 map=L.map('m',{zoomControl:false}).setView([$lat,$lng],$z);
 street=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:20,maxNativeZoom:19,attribution:'&copy; OpenStreetMap'});
 sat=L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',{maxZoom:20,maxNativeZoom:18,attribution:'Imagery &copy; Esri'});
 sat.addTo(map);
 map.on('moveend',function(){var c=map.getCenter();if(window.LS){LS.onMove(c.lat,c.lng,prog);}prog=false;});
 var c=map.getCenter();if(window.LS){LS.onMove(c.lat,c.lng,true);}prog=false;
}
function setSat(on){if(on){map.removeLayer(street);sat.addTo(map);}else{map.removeLayer(sat);street.addTo(map);}}
function go(a,b,z,r){prog=true;map.setView([a,b],z||map.getZoom());if(acc){map.removeLayer(acc);acc=null;}if(r){acc=L.circle([a,b],{radius:r,color:'#1a73e8',weight:1,fillOpacity:0.12}).addTo(map);}}
function zoom(d){map.setZoom(map.getZoom()+d);}
function sized(n){var el=document.getElementById('m');if((el.clientWidth>0&&el.clientHeight>0)||n>25){init();setTimeout(function(){map.invalidateSize();},300);}else{setTimeout(function(){sized((n||0)+1);},100);}}
window.addEventListener('resize',function(){if(map){map.invalidateSize();}});
sized(0);
</script></body></html>
""".replace("__CSS__", css).replace("__JS__", js)

/** The map the owner moves under a fixed pin, satellite by default so the actual roof can be found. */
@Composable
private fun PinMap(lat: Double, lng: Double, zoom: Int, modifier: Modifier, onWeb: (WebView) -> Unit, onMove: (Double, Double, Boolean) -> Unit) {
    AndroidView(modifier = modifier, factory = { ctx ->
        val appCtx = ctx.applicationContext
        WebView(ctx).apply {
            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
            addJavascriptInterface(PinBridge(this, onMove), "LS")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val u = request.url.toString()
                    if (!MapTiles.isTile(u)) return null
                    val bytes = MapTiles.load(appCtx, u) ?: return null
                    return WebResourceResponse(if (u.contains("arcgisonline")) "image/jpeg" else "image/png", null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), java.io.ByteArrayInputStream(bytes))
                }
            }
            onWeb(this)
            loadDataWithBaseURL("https://landlordspaces.com/", pinHtml(lat, lng, zoom, MapAssets.js(appCtx), MapAssets.css(appCtx)), "text/html", "utf-8", null)
        }
    })
}

class PickedPin(val lat: Double, val lng: Double, val source: String, val accuracy: Double?)

@Composable
internal fun PlaceRow(r: JSONObject, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(if (r.str("source") == "map") Icons.Outlined.PinDrop else Icons.Outlined.Verified, null, Modifier.size(20.dp), tint = Brand.Primary)
        Column(Modifier.weight(1f)) {
            Text(r.str("main"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOf(when (r.str("source")) { "yours" -> "Your address"; "landlordspaces" -> "On Landlordspaces"; else -> "" }, r.str("secondary")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Full-screen pin placement: search an address, stand at the property, or move the map until the pin sits on the roof. */
@Composable
fun PinPicker(session: Session, startLat: Double?, startLng: Double?, hintAddress: String, onDone: (PickedPin?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val home = LocationSync.areaPoint(ctx)
    val lat0 = startLat ?: home?.first ?: 6.5244
    val lng0 = startLng ?: home?.second ?: 3.3792
    var web by remember { mutableStateOf<WebView?>(null) }
    var at by remember { mutableStateOf(Pair(lat0, lng0)) }
    var source by remember { mutableStateOf(if (startLat != null) "map" else "none") }
    var accuracy by remember { mutableStateOf<Double?>(null) }
    var sat by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf(hintAddress) }
    var results by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var note by remember { mutableStateOf(if (startLat == null) "Move the map until the red pin sits on the property's roof, or use one of the buttons." else "") }
    var gpsBusy by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    // v3.30.13: the first three matching places appear while typing: Landlordspaces addresses first, then the map
    var typed by remember { mutableStateOf(false) }
    var picks by remember { mutableIntStateOf(0) }
    val sess = remember { java.util.UUID.randomUUID().toString() }
    val askLoc = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { }
    fun go(a: Double, b: Double, z: Int, r: Double?) { web?.evaluateJavascript("go($a,$b,$z,${r ?: 0})", null) }
    fun useGps() {
        if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askLoc.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)); return
        }
        gpsBusy = true; note = "Getting a GPS reading. Stand outside, close to the building…"
        scope.launch {
            freshGps(ctx, onProgress = { a -> note = "GPS accurate to about ${Math.round(a)} m so far…" }).onSuccess { g ->
                gpsBusy = false
                if (g.accuracy > 100) { note = "GPS is only accurate to about ${Math.round(g.accuracy)} m here, which is too rough for a pin. Move outside and try again, or place the pin on the map." }
                else { go(g.lat, g.lng, 19, g.accuracy); at = Pair(g.lat, g.lng); source = "gps"; accuracy = g.accuracy; note = "Pin set from GPS (accurate to about ${Math.round(g.accuracy)} m). If the roof is a little off, move the map to correct it." }
            }.onFailure { gpsBusy = false; note = it.message ?: "No GPS reading." }
        }
    }
    fun near() = "&lat=" + String.format(Locale.US, "%.2f", at.first) + "&lng=" + String.format(Locale.US, "%.2f", at.second) + "&st=" + sess
    fun choose(x: JSONObject) {
        typed = false; results = emptyList(); picks += 1; val mine = picks
        fun place(la: Double, ln: Double, exact: Boolean) {
            go(la, ln, if (exact) 18 else 16, null); at = Pair(la, ln); source = "search"; accuracy = null
            note = if (x.str("source") == "yours") "This is the pin you saved for this address." else if (exact) "The pin is on " + x.str("main") + ". Move the map a little if the building is not exactly there." else "The pin is in the area of " + x.str("main") + ". Move the map until it sits on the building."
        }
        query = x.str("main") + (if (x.str("secondary").isNotEmpty()) ", " + x.str("secondary") else "")
        if (!x.isNull("lat") && x.has("lat")) { place(x.optDouble("lat"), x.optDouble("lng"), x.optBoolean("exact", true)); return }
        searching = true
        scope.launch {
            online { session.fresh("GET", "/place/resolve?id=" + java.net.URLEncoder.encode(x.str("place_id"), "UTF-8") + "&st=" + sess) }
                .onSuccess { r -> searching = false; val p = r.optJSONObject("place"); if (mine == picks && p != null) place(p.optDouble("lat"), p.optDouble("lng"), true) }
                .onFailure { searching = false; note = friendly(it) }
        }
    }
    /** Search: moves the pin to the best match at once and leaves the other matches to tap. */
    fun search() {
        val q = query.trim(); if (q.length < 3 || searching) return
        typed = false; searching = true; results = emptyList(); picks += 1; val mine = picks
        scope.launch {
            online { session.fresh("GET", "/place/suggest?full=1&q=" + java.net.URLEncoder.encode(q, "UTF-8") + near()) }.onSuccess { r ->
                searching = false; if (mine != picks) return@onSuccess
                val l = r.optJSONArray("items").objects()
                if (l.isEmpty()) note = "Nothing found for that address. Check the spelling, or move the map to the property." else { choose(l[0]); results = l.drop(1) }
            }.onFailure { searching = false; note = friendly(it) }
        }
    }
    LaunchedEffect(query, typed) {
        if (!typed) return@LaunchedEffect
        val q = query.trim(); if (q.length < 3) { results = emptyList(); return@LaunchedEffect }
        kotlinx.coroutines.delay(350)
        online { session.fresh("GET", "/place/suggest?q=" + java.net.URLEncoder.encode(q, "UTF-8") + near()) }.onSuccess { if (typed) results = it.optJSONArray("items").objects() }
    }
    // v3.30.6: the picker window now receives the system bar and keyboard sizes (decorFitsSystemWindows = false), so the
    // buttons always sit above the navigation bar and the keyboard instead of being cut off at the bottom.
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone(null) }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        Column(Modifier.fillMaxSize().background(Color.White).windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton({ onDone(null) }) { Icon(Icons.Outlined.Close, "Close", tint = Brand.Ink) }
                Text("Place the map pin", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                LsField(query, { query = it.take(120); typed = true }, "Search the address or place", Modifier.weight(1f), icon = Icons.Outlined.Search)
                FilledIconButton({ focus.clearFocus(); search()
                }, enabled = query.trim().length >= 3 && !searching, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Brand.Primary)) {
                    if (searching) CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Outlined.Search, "Search", tint = Color.White)
                }
            }
            if (results.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF3FAF8))) {
                results.take(3).forEach { r -> PlaceRow(r) { focus.clearFocus(); choose(r) } }
            }
            Box(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                PinMap(lat0, lng0, if (startLat != null) 19 else 15, Modifier.fillMaxSize(), { web = it }) { a, b, byApp ->
                    at = Pair(a, b)
                    // Only the owner moving the map makes it "placed on the map"; the starting view is never saved as a pin.
                    if (!byApp && source != "map") { source = "map"; accuracy = null; if (note.startsWith("Move the map")) note = "" }
                }
                Column(Modifier.align(Alignment.TopEnd).padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallFloatingActionButton({ sat = !sat; web?.evaluateJavascript("setSat($sat)", null) }, containerColor = Color.White) { Icon(if (sat) Icons.Outlined.Map else Icons.Outlined.Satellite, if (sat) "Street map" else "Satellite", tint = Brand.Ink) }
                    SmallFloatingActionButton({ web?.evaluateJavascript("zoom(1)", null) }, containerColor = Color.White) { Icon(Icons.Outlined.Add, "Zoom in", tint = Brand.Ink) }
                    SmallFloatingActionButton({ web?.evaluateJavascript("zoom(-1)", null) }, containerColor = Color.White) { Icon(Icons.Outlined.Remove, "Zoom out", tint = Brand.Ink) }
                }
            }
            // The action panel: never squeezed by the map (the map takes what is left), always above the system bars.
            Surface(Modifier.fillMaxWidth(), color = Color.White, shadowElevation = 10.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (note.isNotEmpty()) Text(note, fontSize = 12.5.sp, color = Brand.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(coord(at.first) + ", " + coord(at.second) + "  ·  " + when (source) { "gps" -> "from GPS at the property"; "search" -> "from address search (check it)"; "map" -> "placed on the map"; else -> "not placed yet" },
                        fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    PrimaryButton(if (source == "none") "Move the map to the property first" else "Use this position", { onDone(PickedPin(at.first, at.second, source, accuracy)) },
                        Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = !gpsBusy && source != "none")
                    OutlinedButton({ useGps() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !gpsBusy) {
                        if (gpsBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Brand.Primary) else Icon(Icons.Outlined.MyLocation, null, tint = Brand.Primary)
                        Text("  I'm at the property (use GPS)", color = Brand.Primary, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

/** The pin section of the listing form. */
@Composable
fun PinSection(session: Session, lat: Double?, lng: Double?, address: String, privacy: String, confirmed: Boolean,
               onPin: (PickedPin) -> Unit, onPrivacy: (String) -> Unit, onConfirm: (Boolean) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Map pin", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (lat != null) Brand.MintSoft else Brand.WarnSoft).clickable { picking = true }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.PinDrop, null, tint = if (lat != null) Brand.Primary else Brand.Warn)
            Column(Modifier.weight(1f)) {
                Text(if (lat != null && lng != null) coord(lat) + ", " + coord(lng) else "No pin yet", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 14.sp)
                Text(if (lat != null) "Tap to move it" else "Listings with an exact pin rank higher and can be verified. Best placed while standing at the property.", fontSize = 12.sp, color = Brand.Muted)
            }
            Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
        }
        Text("On the public map, show:", fontSize = 13.sp, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("exact" to "Exact spot", "area" to "Approximate area", "city" to "City only").forEach { (k, v) -> FilterChip(privacy == k, { onPrivacy(k) }, { Text(v, fontSize = 12.sp) }) }
        }
        if (lat != null) Row(Modifier.fillMaxWidth().clickable { onConfirm(!confirmed) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(confirmed, { onConfirm(it) }, colors = CheckboxDefaults.colors(checkedColor = Brand.Primary))
            Text("I confirm this pin is the exact property and is current.", fontSize = 13.sp, color = Brand.Ink)
        }
    }
    if (picking) PinPicker(session, lat, lng, address) { p -> picking = false; if (p != null) onPin(p) }
}

/** Every listing of mine and whether its map position is placed and checked. */
@Composable
fun MyLocationsGlass(repo: Repo, onBack: () -> Unit, open: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { error = ""; scope.launch { online { repo.session.fresh("GET", "/my/locations") }.onSuccess { data = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val rows = data?.optJSONArray("listings").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Map pins & location checks", "Exact positions of your properties, checked by Landlordspaces", onBack) }
            if (data == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            val needs = data?.optInt("needs_pin") ?: 0
            if (needs > 0) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text("$needs " + (if (needs == 1) "listing has" else "listings have") + " no map pin. Open each one and place it, ideally while standing at the property.", color = Brand.Warn, fontSize = 13.sp) } }
            if (data != null && rows.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("You have no listings yet.", color = Glass.Text) } }
            items(rows, key = { it.optInt("id") }) { x ->
                Row(Modifier.fillMaxWidth().solid(RoundedCornerShape(14.dp)).clickable { open(x.optInt("id")) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(if (x.optBoolean("has_pin")) Icons.Outlined.PinDrop else Icons.Outlined.WrongLocation, null, tint = if (x.optBoolean("has_pin")) Brand.Primary else Brand.Warn)
                    Column(Modifier.weight(1f)) {
                        Text(x.str("title"), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (!x.optBoolean("has_pin")) "No map pin" else listOf(x.str("level_label"), x.str("location_label")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Brand.Muted, maxLines = 2)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
                }
            }
        }
    }
}

/** One listing's position: the pin, its level, why, and every way to prove it. */
@Composable
fun LocationGlass(repo: Repo, id: Int, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var offerMove by remember { mutableStateOf<GpsReading?>(null) }
    val askLoc = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { }
    fun load() { error = ""; scope.launch { online { repo.session.fresh("GET", "/listings/$id/location") }.onSuccess { d = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun post(what: String, body: JSONObject, after: (JSONObject) -> Unit = {}) {
        busy = what; notice = ""
        scope.launch {
            online { repo.session.fresh("POST", "/listings/$id/location/$what", body) }
                .onSuccess { r -> busy = ""; notice = r.optString("message"); r.optJSONObject("location")?.let { d = it }; after(r) }
                .onFailure { e -> busy = ""; notice = friendly(e) }
        }
    }
    fun verifyGps() {
        if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askLoc.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)); return
        }
        busy = "gps"; notice = "Getting a GPS reading. Stand at the property, outside if you can…"
        scope.launch {
            freshGps(ctx, onProgress = { a -> notice = "GPS accurate to about ${Math.round(a)} m so far…" }).onSuccess { g ->
                online { repo.session.fresh("POST", "/listings/$id/location/gps", JSONObject().put("lat", g.lat).put("lng", g.lng).put("accuracy", g.accuracy)) }
                    .onSuccess { r -> busy = ""; notice = r.optString("message"); r.optJSONObject("location")?.let { d = it } }
                    .onFailure { e -> busy = ""; notice = friendly(e); if ((e.message ?: "").contains("from the map pin")) offerMove = g }
            }.onFailure { busy = ""; notice = it.message ?: "No GPS reading." }
        }
    }
    val x = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BackTitle("Property location", x?.str("title") ?: "", onBack)
            if (x == null && error.isEmpty()) Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) }
            if (error.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) }
            if (notice.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) }
            if (x != null) {
                val has = !x.isNull("lat")
                if (has) key(x.optDouble("lat"), x.optDouble("lng")) {
                    LeafletMap(x.optDouble("lat"), x.optDouble("lng"), false, Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(16.dp)))
                }
                SolidPanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (x.str("level") == "gps" || x.str("level") == "inspected") Icons.Outlined.Verified else Icons.Outlined.PinDrop, null, tint = Brand.Primary)
                        Text(x.str("level_label").ifEmpty { "No map pin yet" }, fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.weight(1f))
                        if (has) Text("${x.optInt("confidence")}/100", fontWeight = FontWeight.ExtraBold, color = Brand.Primary)
                    }
                    if (has) Text(coord(x.optDouble("lat")) + ", " + coord(x.optDouble("lng")), fontSize = 12.5.sp, color = Brand.Muted)
                    if (x.str("level_text").isNotEmpty()) Text(x.str("level_text"), fontSize = 13.sp, color = Brand.Ink)
                    StatusTag(x.str("status_label"), if (x.str("status") == "confirmed") "completed" else if (x.str("status") == "unverified") "failed" else "pending")
                    Text(x.str("status_why"), fontSize = 12.5.sp, color = Brand.Muted)
                    if (x.optBoolean("under_review")) Text("Under review by Landlordspaces staff.", fontSize = 12.5.sp, color = Brand.Warn, fontWeight = FontWeight.SemiBold)
                }
                val flags = x.optJSONArray("flags").objects()
                if (flags.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth()) {
                    Text("What the checks found", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    flags.forEach { f -> Text("• " + f.str("text"), fontSize = 13.sp, color = if (f.str("severity") == "high") Brand.Danger else Brand.Ink) }
                }
                if (has) SolidPanel(Modifier.fillMaxWidth()) {
                    Text("How the score is made", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    x.optJSONArray("parts").objects().forEach { p ->
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) { Text(p.str("label"), fontSize = 13.sp, color = Brand.Ink); Text(p.str("note"), fontSize = 11.5.sp, color = Brand.Muted) }
                            Text((if (p.optInt("pts") > 0) "+" else "") + p.optInt("pts"), fontWeight = FontWeight.SemiBold, color = if (p.optInt("pts") < 0) Brand.Danger else Brand.Ink)
                        }
                    }
                }
                val rules = x.optJSONObject("rules")
                PrimaryButton(if (has) "Verify at the property (GPS)" else "Place the map pin", { if (has) verifyGps() else picking = true }, Modifier.fillMaxWidth(), loading = busy == "gps", enabled = busy.isEmpty(), icon = if (has) Icons.Outlined.MyLocation else Icons.Outlined.PinDrop)
                if (has && rules != null) Text("Stand at the property. Your phone must be within ${rules.optInt("gps_max_distance_m")} m of the pin, with GPS accurate to ${rules.optInt("gps_max_accuracy_m")} m or better. Fake-location apps are refused.", fontSize = 12.sp, color = Glass.Text2)
                if (has) OutlinedButton({ picking = true }, Modifier.fillMaxWidth().height(48.dp), enabled = busy.isEmpty()) { Text("Move the pin", color = Glass.Text) }
                if (has && !x.optBoolean("confirmed")) OutlinedButton({ post("confirm", JSONObject()) }, Modifier.fillMaxWidth().height(48.dp), enabled = busy.isEmpty()) { Text("Confirm the pin is exact and current", color = Glass.Text) }
                if (has && x.isNull("inspected_at")) {
                    val v = x.optJSONObject("visit")
                    if (v != null) Text("Field visit: " + v.str("status").replace('_', ' '), color = Glass.Text2, fontSize = 13.sp)
                    else OutlinedButton({ post("visit", JSONObject()) }, Modifier.fillMaxWidth().height(48.dp), enabled = busy.isEmpty()) { Text("Request a field visit by an agent", color = Glass.Text) }
                }
                if (has) GlassPanel(Modifier.fillMaxWidth()) {
                    Text("On the public map", fontWeight = FontWeight.Bold, color = Glass.Text)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("exact" to "Exact spot", "area" to "Approximate", "city" to "City only").forEach { (k, v) ->
                            FilterChip(x.str("privacy") == k, { if (busy.isEmpty() && x.str("privacy") != k) post("pin", JSONObject().put("lat", x.optDouble("lat")).put("lng", x.optDouble("lng")).put("source", "map").put("privacy", k)) }, { Text(v, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(labelColor = Glass.Text, selectedContainerColor = Glass.Mint, selectedLabelColor = Brand.Ink))
                        }
                    }
                    Text("The exact pin is always kept and checked; this only changes what visitors see.", fontSize = 12.sp, color = Glass.Text2)
                }
            }
        }
    }
    if (picking) PinPicker(repo.session, x?.takeIf { !it.isNull("lat") }?.optDouble("lat"), x?.takeIf { !it.isNull("lng") }?.optDouble("lng"), listOfNotNull(x?.str("address"), x?.str("city")).filter { it.isNotEmpty() }.joinToString(", ")) { p ->
        picking = false
        if (p != null) post("pin", JSONObject().put("lat", p.lat).put("lng", p.lng).put("source", p.source).apply { if (p.accuracy != null) put("accuracy", p.accuracy) })
    }
    offerMove?.let { g ->
        AlertDialog(onDismissRequest = { offerMove = null }, title = { Text("Move the pin to where you are?", fontWeight = FontWeight.Bold) },
            text = { Text("Your phone is not near the pin. If you are standing at the property now, the pin can move to your position (GPS accurate to about ${Math.round(g.accuracy)} m). This resets earlier checks and runs them again.") },
            confirmButton = { TextButton({ offerMove = null; post("gps", JSONObject().put("lat", g.lat).put("lng", g.lng).put("accuracy", g.accuracy).put("use_position", true)) }) { Text("Yes, I'm at the property", color = Brand.Primary, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ offerMove = null }) { Text("No", color = Brand.Muted) } })
    }
}

/** On a property page: the location level, and a way for people who visited to report a wrong pin. */
@Composable
fun LocationStatusRow(repo: Repo, id: Int, own: Boolean, openOwner: () -> Unit) {
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf<JSONObject?>(null) }
    var reporting by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    LaunchedEffect(id) { online { repo.session.fresh("GET", "/listings/$id/location-status") }.onSuccess { s = it } }
    val x = s ?: return
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).then(if (own) Modifier.clickable { openOwner() } else Modifier).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(if (x.optBoolean("strong")) Icons.Outlined.Verified else if (x.optBoolean("has_pin")) Icons.Outlined.PinDrop else Icons.Outlined.WrongLocation, null, tint = if (x.str("status") == "unverified") Color(0xFFFCA5A5) else Glass.Mint)
            Text(if (!x.optBoolean("has_pin")) "No map position yet" else x.str("level_label").ifEmpty { x.str("status_label") }, fontWeight = FontWeight.Bold, color = Glass.Text, modifier = Modifier.weight(1f))
            if (own) Text("Manage", color = Glass.Mint, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        if (x.optBoolean("has_pin")) Text(x.str("status_label") + (if (x.optBoolean("approximate")) " · map shows the approximate area" else ""), fontSize = 12.5.sp, color = Glass.Text2)
        if (x.optBoolean("under_review")) Text("Location under review", fontSize = 12.5.sp, color = Color(0xFFFCD34D))
        if (msg.isNotEmpty()) Text(msg, fontSize = 12.5.sp, color = Glass.Mint)
        if (x.optBoolean("can_report")) Text("Visited? Tell us if the pin is right", color = Glass.Mint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { reporting = true }.padding(top = 4.dp))
    }
    if (reporting) {
        var kind by remember { mutableStateOf("wrong") }
        var note by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { reporting = false }, title = { Text("Is the map pin right?", fontWeight = FontWeight.Bold) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(kind == "ok", { kind = "ok" }, { Text("Pin is right") }); FilterChip(kind == "wrong", { kind = "wrong" }, { Text("Pin is wrong") })
                }
                LsField(note, { note = it.take(300) }, "What did you find? (optional)", singleLine = false, minLines = 2)
                Text("Only report what you saw in person. Reports from people who booked a viewing count more.", fontSize = 12.sp, color = Brand.Muted)
            }
        }, confirmButton = {
            TextButton({
                reporting = false
                scope.launch { online { repo.session.fresh("POST", "/listings/$id/location/report", JSONObject().put("kind", kind).put("note", note)) }.onSuccess { msg = it.optString("message", "Thank you.") }.onFailure { msg = friendly(it) } }
            }) { Text("Send", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        }, dismissButton = { TextButton({ reporting = false }) { Text("Cancel", color = Brand.Muted) } })
    }
}
