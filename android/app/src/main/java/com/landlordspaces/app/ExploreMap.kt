package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Short price for a map pin: ₦4.5m, ₦850k. */
fun pinPrice(price: Double, currency: String): String {
    val sym = when (currency) { "NGN" -> "₦"; "USD" -> "$"; "GBP" -> "£"; "EUR" -> "€"; "GHS" -> "GH₵"; else -> "" }
    fun one(v: Double): String { val r = Math.round(v * 10) / 10.0; return if (r % 1.0 == 0.0) r.toLong().toString() else r.toString() }
    return sym + when {
        price >= 1_000_000_000 -> one(price / 1_000_000_000) + "bn"
        price >= 1_000_000 -> one(price / 1_000_000) + "m"
        price >= 1_000 -> one(price / 1_000) + "k"
        else -> price.toLong().toString()
    }
}

private fun exploreHtml(js: String, css: String): String = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
<style>__CSS__</style>
<style>
html,body,#m{height:100%;margin:0;background:#e8efe9;font-family:sans-serif}
.pp{display:inline-block;transform:translate(-50%,-100%);white-space:nowrap;background:#0f766e;color:#fff;font-weight:700;font-size:12px;padding:4px 9px;border-radius:14px;border:2px solid #fff;box-shadow:0 2px 6px rgba(15,23,42,.3)}
.pp.on{background:#f59e0b;color:#1f1300;font-size:13px;padding:5px 11px}
.cl{border-radius:50%;background:rgba(15,118,110,.92);color:#fff;font-weight:800;font-size:13px;text-align:center;border:3px solid rgba(255,255,255,.9);box-shadow:0 2px 8px rgba(15,23,42,.35)}
.leaflet-control-attribution{font-size:9px}
</style></head><body><div id="m"></div>
<script>__JS__</script>
<script>
var map=null,street=null,sat=null,isSat=false,layer=null,pins={},sel=null,quiet=0;
function icon(t,on){return L.divIcon({className:'',html:'<div class="pp'+(on?' on':'')+'">'+t+'</div>',iconSize:null,iconAnchor:[0,0]});}
function init(){
  map=L.map('m',{zoomControl:false,tap:false}).setView([9.08,8.68],6);
  street=L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',{maxZoom:19,attribution:'&copy; OpenStreetMap'});
  sat=L.tileLayer('https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',{maxZoom:19,maxNativeZoom:18,attribution:'Imagery &copy; Esri'});
  __watch(street);__watch(sat);street.addTo(map);
  layer=L.layerGroup().addTo(map);
  map.on('moveend',function(){
    if(quiet>0){quiet--;return;}
    var b=map.getBounds();
    if(window.LS){LS.onMove(b.getSouth().toFixed(5)+','+b.getWest().toFixed(5)+','+b.getNorth().toFixed(5)+','+b.getEast().toFixed(5)+','+map.getZoom());}
  });
  if(window.LS){LS.onReady();}
}
function setPins(a,fit){
  if(cl){cl.clearLayers();}layer.clearLayers();pins={};var b=[];
  a.forEach(function(p){
    var m=L.marker([p.lat,p.lng],{icon:icon(p.t,p.id===sel)}).addTo(layer);
    m.on('click',function(){if(window.LS){LS.onPin(String(p.id));}});
    pins[p.id]={m:m,t:p.t};b.push([p.lat,p.lng]);
  });
  if(fit&&b.length){quiet++;map.fitBounds(b,{padding:[60,60],maxZoom:15});}
}
var cl=null,me=null;
function setClusters(a){if(!cl){cl=L.layerGroup().addTo(map);}cl.clearLayers();layer.clearLayers();pins={};
  a.forEach(function(c){var s=c.count>999?'1k+':String(c.count);var d=Math.min(64,30+Math.log(c.count)*6);
    var m=L.marker([c.lat,c.lng],{icon:L.divIcon({className:'',html:'<div class="cl" style="width:'+d+'px;height:'+d+'px;line-height:'+d+'px">'+s+'</div>',iconSize:[d,d],iconAnchor:[d/2,d/2]})}).addTo(cl);
    m.on('click',function(){map.fitBounds([[c.bbox[0],c.bbox[1]],[c.bbox[2],c.bbox[3]]],{padding:[40,40],maxZoom:17});});});}
function setView(a,b,z){map.setView([a,b],z);}
function fitBox(s,w,n,e){map.fitBounds([[s,w],[n,e]],{padding:[20,20]});}
function showMe(a,b,r){if(me){map.removeLayer(me);}me=L.layerGroup([L.circle([a,b],{radius:r,color:'#1a73e8',weight:1,fillOpacity:0.1}),L.circleMarker([a,b],{radius:7,color:'#fff',weight:2,fillColor:'#1a73e8',fillOpacity:1})]).addTo(map);}
function select(id,pan){
  if(sel!==null&&pins[sel]){pins[sel].m.setIcon(icon(pins[sel].t,false));pins[sel].m.setZIndexOffset(0);}
  sel=id;
  if(pins[id]){pins[id].m.setIcon(icon(pins[id].t,true));pins[id].m.setZIndexOffset(1000);if(pan){quiet++;map.panTo(pins[id].m.getLatLng());}}
}
function setSat(on){if(!map||on===isSat){return;}isSat=on;if(on){map.removeLayer(street);sat.addTo(map);}else{map.removeLayer(sat);street.addTo(map);}}
function zoom(d){map.setZoom(map.getZoom()+d);}
var __errs=0,__tok=0;
function __show(t){var d=document.getElementById('lserr');if(!d){d=document.createElement('div');d.id='lserr';d.style.cssText='position:absolute;left:8px;right:8px;bottom:8px;z-index:9999;background:rgba(15,23,42,.88);color:#fff;font:12px sans-serif;padding:8px 10px;border-radius:10px';document.body.appendChild(d);}d.textContent=t;}
window.onerror=function(m,s,l,c){__show('Map problem: '+m+' (line '+l+')');if(window.LS&&LS.onError){try{LS.onError(String(m));}catch(e){}}return false;};
function __watch(t){t.on('tileerror',function(){__errs++;if(__errs>=6&&__tok===0){__show('Map pictures could not be downloaded. Check the internet connection; the map fills in when it returns.');}});t.on('tileload',function(){__tok++;var d=document.getElementById('lserr');if(d&&__tok>2){d.remove();}});}
function __sized(f,n){var el=document.getElementById('m');if((el.clientWidth>0&&el.clientHeight>0)||n>25){f();setTimeout(function(){if(map){map.invalidateSize();}},250);setTimeout(function(){if(map){map.invalidateSize();}},1200);}else{setTimeout(function(){__sized(f,(n||0)+1);},100);}}
window.addEventListener('resize',function(){if(map){map.invalidateSize();}});
if(typeof L==='undefined'){__show('Map could not start (map library missing).');if(window.LS){LS.onFail();}}else{__sized(init,0);}
</script></body></html>
""".replace("__CSS__", css).replace("__JS__", js)

private class ExploreBridge(private val view: WebView, val ready: () -> Unit, val pin: (Int) -> Unit, val moved: (String) -> Unit, val failed: () -> Unit) {
    @JavascriptInterface fun onReady() { view.post { ready() } }
    @JavascriptInterface fun onPin(id: String) { view.post { id.toIntOrNull()?.let(pin) } }
    @JavascriptInterface fun onMove(b: String) { view.post { moved(b) } }
    @JavascriptInterface fun onFail() { view.post { failed() } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun ExploreWebMap(modifier: Modifier, onWeb: (WebView) -> Unit, onReady: () -> Unit, onPin: (Int) -> Unit, onMove: (String) -> Unit, onFailed: () -> Unit) {
    AndroidView(modifier = modifier, factory = { ctx: Context ->
        val appCtx = ctx.applicationContext
        WebView(ctx).apply {
            // Fill the space Compose gives it: without this the page's own height is 0 and maps draw nothing.
            layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
            settings.javaScriptEnabled = true
            setBackgroundColor(0xFFE8EFE9.toInt())
            setOnTouchListener { v, _ -> v.parent?.requestDisallowInterceptTouchEvent(true); false }
            addJavascriptInterface(ExploreBridge(this, onReady, onPin, onMove, onFailed), "LS")
            webViewClient = object : WebViewClient() {
                // Map pictures are kept on the phone (shared with the property map), so places seen before open without internet.
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val u = request.url.toString()
                    if (!MapTiles.isTile(u)) return null
                    val bytes = MapTiles.load(appCtx, u) ?: return null
                    val type = if (u.contains("arcgisonline")) "image/jpeg" else "image/png"
                    return WebResourceResponse(type, null, 200, "OK", mapOf("Access-Control-Allow-Origin" to "*"), java.io.ByteArrayInputStream(bytes))
                }
            }
            onWeb(this)
            loadDataWithBaseURL("https://landlordspaces.com/", exploreHtml(MapAssets.js(appCtx), MapAssets.css(appCtx)), "text/html", "utf-8", null)
        }
    })
}

@Composable
private fun MapChip(text: String, on: Boolean, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = if (on) Color.White else Glass.Night, border = BorderStroke(1.dp, Glass.Edge)) {
        Text(text, color = if (on) Brand.PrimaryDark else Glass.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}

@Composable
private fun MapButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    GlassIconButton(icon, label, onClick, size = 44.dp, night = true)
}

/** A compact property row used beside the map and in the bottom strip. */
@Composable
fun MapPropertyRow(l: Listing, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp), color = if (selected) Brand.MintSoft else Color.White,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) Brand.Primary else Brand.Line)) {
        Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(model = l.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(104.dp, 84.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Bg))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(buildString { append(l.priceText); append(l.periodText) }, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink, maxLines = 1)
                Text(l.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(l.area, fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(l.bedrooms?.let { "$it bed" + (if (it == 1) "" else "s") }, l.bathrooms?.let { "$it bath" + (if (it == 1) "" else "s") }).joinToString(" · "), fontSize = 12.sp, color = Brand.Muted)
            }
        }
    }
}

/** Native map of properties: price pins, "Search this area", street or satellite view. No website page inside the app. */
@Composable
fun ExploreMapScreen(repo: Repo, wide: Boolean, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = wide)
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var market by rememberSaveable { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var total by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Int?>(null) }
    var moved by remember { mutableStateOf<String?>(null) }
    var area by rememberSaveable { mutableStateOf<String?>(null) }
    var sat by rememberSaveable { mutableStateOf(false) }
    val strip = rememberLazyListState()

    val ctx = LocalContext.current
    val version by LocationContext.version.collectAsState()
    val browse by LocationContext.browse.collectAsState()
    var verifiedOnly by rememberSaveable { mutableStateOf(false) }
    var mode by remember { mutableStateOf("pins") }
    var lastBox by remember { mutableStateOf<String?>(null) }
    var switching by remember { mutableStateOf(false) }
    fun pushPins(fit: Boolean) {
        val a = JSONArray()
        rows.forEach { l -> if (l.lat != null && l.lng != null) a.put(JSONObject().put("id", l.id).put("lat", l.lat).put("lng", l.lng).put("t", pinPrice(l.price, l.currency))) }
        web?.evaluateJavascript("setPins(" + a.toString() + "," + (if (fit) "true" else "false") + ");", null)
    }
    fun filters(): String = (if (market.isNotEmpty()) "&market=$market" else "") + (if (verifiedOnly) "&verified=1" else "") + LocationContext.countryQuery()
    /** The list under the map: properties in the visible area (or the chosen place), newest first. */
    fun loadList(bbox: String?, fit: Boolean) {
        scope.launch {
            loading = true; error = ""
            val p = StringBuilder("/listings?per=30&page=1&sort=newest").append(filters())
            if (bbox != null) p.append("&bbox=").append(bbox) else p.append(LocationContext.scopeQuery().replace(LocationContext.countryQuery(), ""))
            online { repo.session.open("GET", p.toString()) }
                .onSuccess { j -> rows = j.optJSONArray("listings").objects().map { Listing.from(it) }; total = j.optInt("total", rows.size); selected = null; if (bbox == null || mode == "pins") pushPins(fit) }
                .onFailure { error = friendly(it) }
            loading = false
        }
    }
    /** Markers for the visible area: single pins when zoomed in, grouped bubbles with counts when zoomed out. */
    fun loadArea(box: String) {
        val parts = box.split(","); if (parts.size < 5) return
        val bbox = parts.take(4).joinToString(","); val zoom = parts[4]
        lastBox = box
        scope.launch {
            online { repo.session.open("GET", "/map/pins?bbox=$bbox&zoom=$zoom" + filters()) }.onSuccess { j ->
                mode = j.str("mode")
                if (mode == "clusters") web?.evaluateJavascript("setClusters(" + j.optJSONArray("clusters").toString() + ");", null)
                total = j.optInt("total")
            }
            loadList(bbox, false)
        }
    }
    fun load(bbox: String?, fit: Boolean) = if (bbox != null && lastBox != null) loadArea(lastBox!!) else loadList(bbox, fit)
    fun pick(id: Int, pan: Boolean) {
        selected = id
        web?.evaluateJavascript("select($id," + (if (pan) "true" else "false") + ");", null)
        val i = rows.indexOfFirst { it.id == id }
        if (i >= 0) scope.launch { strip.animateScrollToItem(i) }
    }
    // Start: "Near me" centres on the phone; "Exploring" shows the chosen place. Both follow the shared location state.
    LaunchedEffect(ready, version) {
        if (!ready) return@LaunchedEffect
        val d = LocationContext.device.value
        val b = LocationContext.browse.value
        if (!b.explore && d != null) {
            web?.evaluateJavascript("showMe(${d.lat},${d.lng},${d.accuracy});setView(${d.lat},${d.lng},14);", null)
        } else if (b.explore && b.bbox.split(",").size == 4 && b.state.isEmpty() && b.city.isEmpty()) {
            // v3.17.0: exploring a whole country: the map moves to it, and the move loads its properties
            web?.evaluateJavascript("fitBox(${b.bbox});", null)
        } else loadList(null, true)
    }
    // v3.15.0: the blue "you are here" dot follows the live position (without moving the map under the person's finger).
    LaunchedEffect(ready) { if (ready) LocationContext.device.collect { d -> if (d != null && d.fresh) web?.evaluateJavascript("showMe(${d.lat},${d.lng},${d.accuracy});", null) } }
    // Moving or zooming the map loads that area by itself (after a short pause, so a drag is one request).
    LaunchedEffect(moved) { val b = moved ?: return@LaunchedEffect; delay(650); loadArea(b); moved = null }
    LaunchedEffect(market, verifiedOnly) { if (ready) { val b = lastBox; if (b != null) loadArea(b) else loadList(null, true) } }

    val hinge = rememberHinge()
    val mapUi: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(if (wide) 22.dp else 0.dp))) {
                ExploreWebMap(Modifier.fillMaxSize(), { web = it }, { ready = true }, { id -> pick(id, false) }, { b -> moved = b }, { failed = true })
                Column(Modifier.fillMaxWidth().then(if (wide) Modifier else Modifier.statusBarsPadding()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MapChip("All", market == "") { market = "" }
                        MapChip("To rent", market == "rent") { market = "rent" }
                        MapChip("For sale", market == "sell") { market = "sell" }
                        MapChip("Verified", verifiedOnly) { verifiedOnly = !verifiedOnly }
                        MapChip("📍 " + (if (browse.explore) browse.label else "Near me"), false) { switching = true }
                    }
                    if (loading) Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(18.dp), color = Glass.Night, border = BorderStroke(1.dp, Glass.Edge)) {
                            Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(16.dp), color = Glass.Mint, strokeWidth = 2.dp); Text("Loading properties…", fontSize = 13.sp, color = Glass.Text)
                            }
                        }
                    }
                    if (error.isNotEmpty()) Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
                        Text(error + " Tap to try again.", color = Brand.Danger, fontSize = 13.sp, modifier = Modifier.clickable { val b = lastBox; if (b != null) loadArea(b) else loadList(null, true) }.padding(12.dp))
                    }
                    if (failed) Surface(shape = RoundedCornerShape(10.dp), color = Color.White) {
                        Text("The map could not start on this phone.", color = Brand.Danger, fontSize = 13.sp, modifier = Modifier.padding(12.dp))
                    }
                }
                Column(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MapButton(Icons.Outlined.Layers, if (sat) "Street map" else "Satellite view") { sat = !sat; web?.evaluateJavascript("setSat(" + (if (sat) "true" else "false") + ");", null) }
                    MapButton(Icons.Outlined.Add, "Zoom in") { web?.evaluateJavascript("zoom(1);", null) }
                    MapButton(Icons.Outlined.Remove, "Zoom out") { web?.evaluateJavascript("zoom(-1);", null) }
                    MapButton(Icons.Outlined.MyLocation, "My location") {
                        val d = LocationContext.device.value
                        if (d != null) web?.evaluateJavascript("showMe(${d.lat},${d.lng},${d.accuracy});setView(${d.lat},${d.lng},15);", null)
                        else scope.launch { LocationContext.onForeground(ctx, repo.session, force = true) }
                    }
                }
                if (!wide && rows.isNotEmpty()) {
                    LazyRow(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = LocalNavPad.current + 12.dp), state = strip, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(rows, key = { it.id }) { l -> MapPropertyRow(l, l.id == selected, { if (l.id == selected) openListing(l.id) else pick(l.id, true) }, Modifier.width(300.dp)) }
                    }
                }
            }
    }
    if (wide) {
        TwoPane(hinge, 0.58f, Modifier.fillMaxSize().glassBackground().statusBarsPadding().navigationBarsPadding().padding(14.dp),
            start = { mapUi() },
            end = {
            Column(Modifier.fillMaxSize()) {
                Text("Map Centre", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Glass.Text)
                Text(if (loading) "Loading properties…" else "$total properties in view", fontSize = 13.sp, color = Glass.Text2, modifier = Modifier.padding(bottom = 10.dp))
                LazyColumn(Modifier.weight(1f), state = strip, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!loading && rows.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No properties here", color = Glass.Text, fontWeight = FontWeight.Bold); Text("Move the map or zoom out to see more.", color = Glass.Text2, fontSize = 13.sp) } }
                    items(rows, key = { it.id }) { l -> MapPropertyRow(l, l.id == selected, { if (l.id == selected) openListing(l.id) else pick(l.id, true) }) }
                }
            }
            },
        )
    } else {
        Box(Modifier.fillMaxSize()) { mapUi() }
    }
    if (switching) CountrySwitcher(repo.session) { switching = false }
}
