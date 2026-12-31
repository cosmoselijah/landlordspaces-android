package com.landlordspaces.app

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.offline.OfflineManager
import org.maplibre.android.offline.OfflineRegion
import org.maplibre.android.offline.OfflineRegionError
import org.maplibre.android.offline.OfflineRegionStatus
import org.maplibre.android.offline.OfflineTilePyramidRegionDefinition
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.VectorSource
import org.maplibre.geojson.LineString
import org.maplibre.geojson.MultiLineString

// v3.39.0: the navigation page, drawn by the phone itself. The map is MapLibre; the house, the arrow and the road names lie over it. No web page is used.

private val Route = Color(0xFF2F6BFF)

/** What lies over the map, in pixels of this screen. */
internal class Over704(val home: Offset?, val me: Offset?, val turn: Float, val next: Offset?, val area: FloatArray?, val ring: FloatArray?, val gap: FloatArray?, val bearing: Float, val names: List<Name704> = emptyList())
/** A street's name on a straight piece of that street. */
internal class Name704(val text: String, val a: Pair<Double, Double>, val b: Pair<Double, Double>, val x: Float = 0f, val y: Float = 0f, val turn: Float = 0f)

internal class Map704 {
    var view: MapView? = null; var map: MapLibreMap? = null; private var style: Style? = null; private var base = ""; private var no3 = false; private var opened = false; var density = 2f
    var over by mutableStateOf<Over704?>(null); var ready by mutableStateOf(false); var broken by mutableStateOf(false); var follow by mutableStateOf(true); var pad: () -> IntArray = { intArrayOf(40, 40, 40, 40) }; var tap: (Double, Double) -> Boolean = { _, _ -> false }; var tell: (String) -> Unit = {}
    // the arrow glides from the last position to the newest one, along the road
    private var was: Shown? = null; private var goal: Shown? = null; private var shown: Shown? = null; private var goalAt = 0L; private var stepAt = 0L; private var line: Line704? = null
    private var names = emptyList<Name704>(); private var namesAt = 0L; private var namesFor: CameraPosition? = null; private var asked = 0
    /** Reading the names costs time, so it is done when the picture really changed, never for every small step of the camera. */
    private fun stale(): Boolean { val c = map?.cameraPosition ?: return false; val o = namesFor ?: return true; val a = c.target ?: return false; val b = o.target ?: return true; val t = SystemClock.uptimeMillis() - namesAt; return t > 1500 && (Core704.dist(a.latitude, a.longitude, b.latitude, b.longitude) > 60 || abs(Core704.turnBy(o.bearing, c.bearing)) > 25 || abs(o.zoom - c.zoom) > .4 || (names.isEmpty() && t > 3000 && asked < 8)) }
    private class Shown(val at: Double?, val lat: Double, val lng: Double, val dir: Double)

    fun make(ctx: Context): android.view.View = try {
        if (BuildConfig.DEBUG) last = this
        density = ctx.resources.displayMetrics.density; MapLibre.getInstance(ctx.applicationContext); val e = Trip704.end; val p = Trip704.fix?.let { LatLng(it.lat, it.lng) } ?: LatLng(e?.lat ?: 0.0, e?.lng ?: 0.0)
        val o = MapLibreMapOptions.createFromAttributes(ctx).textureMode(true).logoEnabled(false).attributionEnabled(false).compassEnabled(false).camera(CameraPosition.Builder().target(p).zoom(if (Trip704.going) 16.5 else 13.0).build())
        MapView(ctx, o).also { v -> view = v; v.onCreate(null); v.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; if (Map703.lowRam(ctx)) v.setMaximumFps(30); v.addOnDidFailLoadingMapListener { if (drawn && !opened) v.post { plain() } }; v.getMapAsync { begin(it) } }
    } catch (e: Throwable) { broken = true; android.view.View(ctx) }

    private val drawn get() = base == "vec" || base == "3d"
    private fun begin(m: MapLibreMap) {
        map = m; m.setMinZoomPreference(4.0); m.setMaxZoomPreference(19.5); m.setMaxPitchPreference(60.0); m.addOnCameraMoveListener { lay() }; m.addOnCameraIdleListener { if (!Trip704.going || !follow) streets(); lay() }
        m.addOnCameraMoveStartedListener { why -> if (why == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE && Trip704.going) follow = false }; m.addOnMapClickListener { at -> tap(at.latitude, at.longitude) }; look()
    }
    /** With "my direction up", the picture map would show street names upside down, so guidance uses the drawn map, where names stay upright. */
    private fun want(): String { val v = Trip704.view; return if (v == "sat") "sat" else if (Trip704.map?.optJSONObject("three") != null && !no3 && (v == "3d" || (Trip704.going && Trip704.up))) (if (v == "3d") "3d" else "vec") else "map" }
    fun again() { no3 = false }
    fun look() {
        val m = map ?: return; val v = view ?: return; val cfg = Trip704.map ?: return; val k = want(); if (k == base) { heights(); return }; val both = drawn && (k == "vec" || k == "3d"); base = k; if (both) { heights(); return }
        style = null; ready = false; names = emptyList()
        if (k == "vec" || k == "3d") { opened = false; m.setStyle(Style.Builder().fromUri(cfg.optJSONObject("three")!!.str("style"))) { st -> if (drawn) { opened = true; dress(st) } }; v.postDelayed({ if (drawn && !opened) plain() }, 12_000) }
        else m.setStyle(Style.Builder().fromJson(Near703.style(cfg, k == "sat"))) { st -> if (!drawn) dress(st) }
    }
    private fun plain() { if (!drawn || opened) return; no3 = true; if (Trip704.view == "3d") view?.context?.let { Trip704.choose(it, view = "map"); tell("The 3D map could not be opened just now.") }; base = ""; look() }
    private fun heights() { style?.layers?.filterIsInstance<SymbolLayer>()?.forEach { it.setProperties(PropertyFactory.visibility(Property.NONE)) } // some graphics chips draw the engine's words as coloured blocks: the app writes the street names itself
        style?.layers?.filterIsInstance<FillExtrusionLayer>()?.forEach { it.setProperties(PropertyFactory.visibility(if (base == "3d") Property.VISIBLE else Property.NONE)) }; if (!Trip704.going) map?.let { it.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(it.cameraPosition).tilt(if (base == "3d") 52.0 else 0.0).build()), 500) } }
    private fun dress(st: Style) {
        style = st; for (i in listOf("nv-alt", "nv-route", "nv-slow")) st.addSource(GeoJsonSource(i, Near703.geo(emptyList())))
        fun add(id: String, src: String, color: String, w: Float) = st.addLayer(LineLayer(id, src).withProperties(PropertyFactory.lineColor(color), PropertyFactory.lineWidth(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(10, w * .6f), Expression.stop(16, w), Expression.stop(19, w * 2))), PropertyFactory.lineCap(Property.LINE_CAP_ROUND), PropertyFactory.lineJoin(Property.LINE_JOIN_ROUND)))
        add("nv-alt-c", "nv-alt", "#ffffff", 9f); add("nv-alt-l", "nv-alt", "#8a9bb0", 6f); add("nv-route-c", "nv-route", "#0b3fa8", 11f); add("nv-route-l", "nv-route", "#2f6bff", 7.5f); add("nv-slow-l", "nv-slow", "#f59e0b", 7.5f); (st.getLayer("nv-slow-l") as? LineLayer)?.setProperties(PropertyFactory.lineColor(Expression.get("c")))
        ready = true; heights(); paint(); lay()
    }
    private fun set(id: String, l: List<JSONObject>) { (style?.getSource(id) as? GeoJsonSource)?.setGeoJson(Near703.geo(l)) }
    private fun f(p: List<Pt704>, c: String? = null) = Near703.lineOf(p.map { Pair(it.lat, it.lng) }, JSONObject().apply { if (c != null) put("c", c) })
    fun paint() {
        if (style == null) return; val r = Trip704.routes.getOrNull(Trip704.sel); val go = Trip704.stage != "plan"; val at = if (go) Trip704.now?.at ?: 0.0 else 0.0
        set("nv-alt", if (go) emptyList() else Trip704.routes.filterIndexed { i, _ -> i != Trip704.sel }.map { f(it.line.p) }); set("nv-route", if (r == null || Trip704.stage == "there") emptyList() else listOf(f(r.line.rest(at))))
        set("nv-slow", if (r == null || Trip704.stage == "there") emptyList() else r.slow.filter { it.b < r.line.p.size && r.line.c[it.b] > at }.mapNotNull { s -> val from = if (go) max(s.a, r.line.point(at).i) else s.a; r.line.p.subList(min(from, s.b), s.b + 1).takeIf { it.size > 1 }?.let { f(it, if (s.jam) "#dc2626" else "#f59e0b") } })
    }
    private fun toScreen(p: List<Pair<Double, Double>>): FloatArray { val a = DoubleArray(p.size * 2); p.forEachIndexed { i, x -> a[i * 2] = x.first; a[i * 2 + 1] = x.second }; val o = DoubleArray(a.size); map?.projection?.toScreenLocations(a, o); return FloatArray(o.size) { o[it].toFloat() } }
    fun lay() { val m = map ?: return; compose(m.cameraPosition.bearing, ::toScreen) }
    fun compose(bearing: Double, at: (List<Pair<Double, Double>>) -> FloatArray) {
        fun one(p: Pair<Double, Double>?) = p?.let { at(listOf(it)) }?.let { Offset(it[0], it[1]) }
        val e = Trip704.end; val s = shown; val r = Trip704.routes.getOrNull(Trip704.sel); val go = Trip704.going; val n = Trip704.now
        val me = if (Trip704.stage == "plan") Trip704.from?.let { Pair(it.lat, it.lng) } else s?.let { Pair(it.lat, it.lng) } ?: n?.lat?.let { Pair(it, n.lng!!) } ?: r?.line?.p?.firstOrNull()?.let { Pair(it.lat, it.lng) }; val acc = Trip704.fix?.acc ?: 0.0
        over = Over704(one(e?.let { Pair(it.lat, it.lng) }), one(me), ((s?.dir ?: n?.dir ?: r?.line?.point(0.0)?.dir ?: 0.0) - bearing).toFloat(), if (go && n != null && r != null && n.next.road.isNotEmpty() && n.next.turn != "arrive") one(r.line.point(n.next.at).let { Pair(it.lat, it.lng) }) else null,
            e?.takeIf { it.approx && it.blur > 0 }?.let { at(Near703.ring(it.lat, it.lng, it.blur.toDouble(), 48)) }, if (go && acc > 20 && me != null) at(Near703.ring(me.first, me.second, acc, 36)) else null, if (e != null && r != null && r.gap > 20) r.line.p.lastOrNull()?.let { at(listOf(Pair(it.lat, it.lng), Pair(e.lat, e.lng))) } else null, bearing.toFloat(), if (style != null && drawn) placed() else emptyList())
    }
    private val rank = mapOf("motorway" to 0, "trunk" to 1, "primary" to 2, "secondary" to 3, "tertiary" to 4, "minor" to 5)
    /** Reads the names of the streets on this screen from the map's own data, and gives each a straight piece of its street to stand on. */
    fun streets() {
        val now = SystemClock.uptimeMillis(); if (now - namesAt < 700) return; namesAt = now; namesFor = map?.cameraPosition; val v = view ?: return; val st = style ?: return; Load704.names++; if (!drawn || !ready || v.width == 0 || (map?.cameraPosition?.zoom ?: 0.0) < 13.5) { names = emptyList(); return }
        try {
            class Piece(val text: String, val rank: Int, val a: Pair<Double, Double>, val b: Pair<Double, Double>); val all = ArrayList<Piece>(); val pts = ArrayList<Pair<Double, Double>>()
            for (s in st.sources.filterIsInstance<VectorSource>()) for (x in s.querySourceFeatures(arrayOf("transportation_name"), null)) {
                val n = x.getStringProperty("name:latin") ?: x.getStringProperty("name") ?: continue; val r = rank[x.getStringProperty("class") ?: ""] ?: continue; if (all.size > 3000) break
                val lines = when (val g = x.geometry()) { is LineString -> listOf(g.coordinates()); is MultiLineString -> g.coordinates(); else -> emptyList() }
                for (l in lines) for (i in 1 until l.size) { val a = Pair(l[i - 1].latitude(), l[i - 1].longitude()); val b = Pair(l[i].latitude(), l[i].longitude()); all += Piece(n, r, a, b); pts += a; pts += b }
            }
            if (all.isEmpty()) { asked++; names = emptyList(); return }; asked = 0; val q = toScreen(pts); val kept = names.associateBy { it.text }; val best = HashMap<String, Pair<Float, Name704>>(); val ranks = HashMap<String, Int>()
            all.forEachIndexed { i, p -> val x0 = q[i * 4]; val y0 = q[i * 4 + 1]; val x1 = q[i * 4 + 2]; val y1 = q[i * 4 + 3]; val mx = (x0 + x1) / 2; val my = (y0 + y1) / 2; val d = hypot(x1 - x0, y1 - y0); if (mx < 20 * density || my < 60 * density || mx > v.width - 20 * density || my > v.height - 80 * density || d < 26 * density) return@forEachIndexed
                val same = kept[p.text]?.let { it.a == p.a && it.b == p.b } == true; val w = min(d, 400 * density) + (if (same) 1000 * density else 0f); if (w > (best[p.text]?.first ?: 0f)) { best[p.text] = Pair(w, Name704(p.text, p.a, p.b, mx, my)); ranks[p.text] = p.rank } }
            val out = ArrayList<Name704>(); for ((_, n) in best.values.sortedWith(compareBy({ ranks[it.second.text] ?: 9 }, { -it.first }))) { if (out.size >= 14) break; if (out.none { hypot(it.x - n.x, (it.y - n.y) * 1.6f) < (it.text.length + n.text.length) * 3.6f * density + 14 * density }) out += n }; names = out
        } catch (e: Throwable) { names = emptyList() } finally { Load704.namesMs += SystemClock.uptimeMillis() - now }
    }
    private fun placed(): List<Name704> { val l = names; if (l.isEmpty()) return l; val q = toScreen(l.flatMap { listOf(it.a, it.b) }); return l.mapIndexed { i, n -> val x0 = q[i * 4]; val y0 = q[i * 4 + 1]; val x1 = q[i * 4 + 2]; val y1 = q[i * 4 + 3]; var t = Math.toDegrees(kotlin.math.atan2((y1 - y0).toDouble(), (x1 - x0).toDouble())).toFloat(); if (t > 90) t -= 180; if (t < -90) t += 180; Name704(n.text, n.a, n.b, (x0 + x1) / 2, (y0 + y1) / 2, t) } } // always readable, never upside down
    fun aim(p: List<Pair<Double, Double>>, move: Boolean = true, most: Double = 16.5) { val m = map ?: return; val v = view ?: return; if (p.isEmpty() || v.width == 0) return; val c = Near703.aim(p, v.width, v.height, pad(), density, most); val z = if (p.size > 1) c[2] else min(c[2], most)
        val to = CameraPosition.Builder().target(LatLng(c[0], c[1])).zoom(z).bearing(0.0).tilt(if (base == "3d") 45.0 else 0.0).padding(0.0, 0.0, 0.0, 0.0).build(); if (move) m.animateCamera(CameraUpdateFactory.newCameraPosition(to), 700) else m.moveCamera(CameraUpdateFactory.newCameraPosition(to)); lay() }
    fun fit(move: Boolean = true) { val e = Trip704.end ?: return; val r = Trip704.routes.getOrNull(Trip704.sel); val h = Pair(e.lat, e.lng); val l = when { Trip704.stage == "there" -> listOfNotNull(h, Trip704.fix?.let { Pair(it.lat, it.lng) }); r != null -> (if (Trip704.going) r.line.rest(Trip704.now?.at ?: 0.0) else Trip704.routes.flatMap { it.line.p }).map { Pair(it.lat, it.lng) } + h; e.blur > 0 -> Near703.ring(e.lat, e.lng, e.blur.toDouble(), 12); else -> listOfNotNull(h, Trip704.from?.let { Pair(it.lat, it.lng) }) }; aim(l, move) }
    fun see(lat: Double, lng: Double) { follow = false; aim(listOf(Pair(lat, lng)), most = 17.0) }

    /** A new position arrived: from here the arrow glides on. */
    fun next(n: Now704) { val lat = n.lat ?: return; val lng = n.lng ?: return; val l = Trip704.engine?.line; if (l !== line) shown = shown?.let { Shown(null, it.lat, it.lng, it.dir) }; line = l; val d = n.dir ?: shown?.dir ?: 0.0; goal = Shown(if (n.snap != null) n.at else null, lat, lng, d); was = shown ?: goal; goalAt = SystemClock.uptimeMillis() }
    fun forget() { shown = null; was = null; goal = null }
    /** One picture. The arrow and the map move in the same step, so the arrow stands still on the glass while the streets pass. */
    fun step(calm: Boolean) {
        if (drawn && stale()) streets(); Load704.frames++; val tick = SystemClock.uptimeMillis(); val dt = ((tick - stepAt).coerceIn(0, 1000)) / 1000.0; stepAt = tick; val m = map ?: return; val v = view ?: return; val g = goal ?: return; val w = was ?: return; val k = if (calm) 1.0 else ((SystemClock.uptimeMillis() - goalAt) / 1000.0).coerceIn(0.0, 1.0); val l = line; val s0 = shown
        val p = if (g.at != null && w.at != null && l != null && abs(g.at - w.at) < 400) { val a = w.at + (g.at - w.at) * k; val q = l.point(a); Shown(a, q.lat, q.lng, q.dir) } else Shown(if (k == 1.0) g.at else null, w.lat + (g.lat - w.lat) * k, w.lng + (g.lng - w.lng) * k, g.dir)
        val d0 = s0?.dir ?: p.dir; val s = Shown(p.at, p.lat, p.lng, d0 + Core704.turnBy(d0, p.dir) * (if (calm) 1.0 else 1 - Math.exp(-dt * 7))); val still = s0 != null && s0.lat == s.lat && s0.lng == s.lng && abs(s0.dir - s.dir) < .05; shown = s; if (!follow) { if (!still) lay(); return }
        val speed = Trip704.fix?.speed ?: 0.0; val c = m.cameraPosition; val up = Trip704.up; val z = if (Trip704.mode == "walk") 17.8 else if ((Trip704.now?.toStep ?: 999.0) < 150) 17.3 else max(15.0, 17.1 - speed / 14); val e = if (calm) 1.0 else 1 - Math.exp(-dt * 4); /* by the clock, so a slower phone turns the map just as quickly */ val tilt = if (base == "3d") 56.0 else if (up) 42.0 else 0.0; val b = if (up) s.dir else c.bearing + Core704.turnBy(c.bearing, 0.0) * min(1.0, e * 2)
        if (still && abs(z - c.zoom) < .01 && abs(tilt - c.tilt) < .2 && abs(Core704.turnBy(c.bearing, b)) < .1) return; val a = pad()
        m.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder().target(LatLng(s.lat, s.lng)).zoom(if (abs(z - c.zoom) < .01) z else c.zoom + (z - c.zoom) * e).bearing((b % 360 + 360) % 360).tilt(c.tilt + (tilt - c.tilt) * e).padding(a[0].toDouble(), a[1] + (if (up) v.height * .30 else 0.0), a[2].toDouble(), a[3].toDouble()).build())); lay()
    }
    fun north() { val m = map ?: return; m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).bearing(0.0).build()), 400) }
    fun zoom(by: Double) { map?.animateCamera(CameraUpdateFactory.zoomBy(by), 250) }
    /** Did the finger touch one of the other routes? */
    fun other(lat: Double, lng: Double): Int? { val q = toScreen(listOf(Pair(lat, lng))); return Trip704.routes.indices.filter { it != Trip704.sel }.map { i -> val l = Trip704.routes[i].line; val s = l.snap(lat, lng, 0.0, 1e12) ?: return@map Pair(i, 1e9f); val p = toScreen(listOf(Pair(s.lat, s.lng))); Pair(i, hypot(p[0] - q[0], p[1] - q[1])) }.filter { it.second < 22 * density }.minByOrNull { it.second }?.first }
    fun end() { map = null; style = null; ready = false; base = "" }

    // read by the test on a real Android system
    fun namesNow() = names.map { it.text }; fun baseNow() = base; fun layersNow() = style?.layers?.map { it.id }.orEmpty(); fun camera() = map?.cameraPosition
    companion object { var last: Map704? = null }
}

/** What the page costs the phone, read by the test: pictures, times the whole page was put together again, and the time spent on street names. */
internal object Load704 { @Volatile var frames = 0; @Volatile var pages = 0; @Volatile var names = 0; @Volatile var namesMs = 0L }

/** Keeps the drawn map around the route on the phone, in OpenFreeMap's own format, which allows this. */
internal object Keep704 {
    var note by mutableStateOf(""); private set; var busy by mutableStateOf(false); private set
    fun save(ctx: Context) {
        val url = Trip704.map?.optJSONObject("three")?.str("style").orEmpty(); val e = Trip704.end ?: return; if (busy || url.isEmpty()) return; val pts = (Trip704.routes.getOrNull(Trip704.sel)?.line?.p.orEmpty()).map { LatLng(it.lat, it.lng) } + Near703.ring(e.lat, e.lng, 1500.0, 8).map { LatLng(it.first, it.second) }
        val b = LatLngBounds.Builder().includes(pts).build(); val wide = Core704.dist(b.latitudeSouth, b.longitudeWest, b.latitudeNorth, b.longitudeEast); if (wide > 60_000) { note = "This route is too long to keep on the phone."; return }
        busy = true; note = "Saving the map\u2026 0%"
        try {
            MapLibre.getInstance(ctx.applicationContext); val m = OfflineManager.getInstance(ctx.applicationContext); m.createOfflineRegion(OfflineTilePyramidRegionDefinition(url, b, 9.0, 15.0, 1f), "nav704".toByteArray(), object : OfflineManager.CreateOfflineRegionCallback {
                override fun onCreate(offlineRegion: OfflineRegion) { offlineRegion.setObserver(object : OfflineRegion.OfflineRegionObserver {
                    override fun onStatusChanged(status: OfflineRegionStatus) { if (status.isComplete) { offlineRegion.setDownloadState(OfflineRegion.STATE_INACTIVE); busy = false; note = "Saved. The map around this route now opens without internet." } else if (status.requiredResourceCount > 0) note = "Saving the map\u2026 ${(status.completedResourceCount * 100 / status.requiredResourceCount).coerceAtMost(99)}%" }
                    override fun onError(error: OfflineRegionError) { stop(offlineRegion, "The map could not be saved. Check your internet and try again.") }
                    override fun mapboxTileCountLimitExceeded(limit: Long) { stop(offlineRegion, "This route is too long to keep on the phone.") } }); offlineRegion.setDownloadState(OfflineRegion.STATE_ACTIVE) }
                override fun onError(error: String) { busy = false; note = "The map could not be saved. Try again." } })
        } catch (x: Throwable) { busy = false; note = "The map could not be saved on this phone." }
    }
    private fun stop(r: OfflineRegion, t: String) { try { r.setDownloadState(OfflineRegion.STATE_INACTIVE) } catch (e: Exception) { }; busy = false; note = t }
}

// ---------------------------------------------------------------- small parts
@Composable internal fun TurnArt(s: Step704, size: Dp, color: Color, modifier: Modifier = Modifier) { val p = remember(s.turn) { PathParser().parsePathString(Turn704.data(s.turn)).toPath() }; val flip = Turn704.flip(s)
    Box(modifier.size(size), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxSize()) { val k = this.size.width / 24f; withTransform({ if (flip) { scale(-1f, 1f, Offset(this@Canvas.size.width / 2, 0f)) }; scale(k, k, Offset.Zero) }) { drawPath(p, color, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        if (s.turn == "roundabout" && s.exit > 0) Text("${s.exit}", fontSize = (size.value * .3f).sp, fontWeight = FontWeight.ExtraBold, color = Brand.Forest, modifier = Modifier.align(Alignment.BottomEnd).background(Color.White, CircleShape).padding(horizontal = 5.dp)) } }
@Composable private fun Knob(icon: ImageVector, label: String, modifier: Modifier = Modifier, on: Boolean = false, turn: (() -> Float)? = null, flat: Boolean = false, tap: () -> Unit) = Box(modifier.size(50.dp).then(if (flat) Modifier else Modifier.shadow(5.dp, CircleShape)).background(if (flat) Brand.Bg else Color.White, CircleShape).clip(CircleShape).clickable(onClick = tap), contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(23.dp).then(if (turn != null) Modifier.graphicsLayer { rotationZ = turn() } else Modifier), tint = if (on) Brand.Primary else Brand.Ink) }
@Composable private fun Pick704(items: List<Pair<String, String>>, now: String, tap: (String) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Bg).padding(3.dp)) { items.forEach { (k, t) -> val on = k == now; Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).then(if (on) Modifier.background(Brand.Cta) else Modifier).clickable { tap(k) }.semantics { selected = on }.padding(4.dp), contentAlignment = Alignment.Center) { Text(t, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = if (on) Color.White else Brand.Ink) } } }
@Composable private fun Note704(t: String, warn: Boolean) = Text(t, fontSize = 13.sp, lineHeight = 18.sp, color = if (warn) Color(0xFF7C2D12) else Brand.Ink, modifier = Modifier.fillMaxWidth().background(if (warn) Color(0xFFFFF7ED) else Brand.Bg, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 9.dp))
private fun saver704(c: Context) = try { (c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode } catch (e: Exception) { false }

/** The map with the route, the house of the destination, the person's arrow and the name of the next road. */
@Composable private fun NavMap704(m: Map704, modifier: Modifier, onHome: () -> Unit) {
    val ctx = LocalContext.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; val calm = Near703.testing || reducedMotion(ctx); val t = Trip704
    var phase by remember { mutableFloatStateOf(.5f) }; if (!calm && !saver704(ctx) && t.stage != "go") LaunchedEffect(Unit) { while (true) { phase = (SystemClock.uptimeMillis() % 2000) / 2000f; delay(50) } }
    Box(modifier.clipToBounds().background(Color(0xFFE9EFEE)).semantics { contentDescription = "Map with the route" + (t.target?.title?.let { " to $it" } ?: "") }) {
        if (Near703.testing) Paper704(m) else if (t.map != null && t.end != null) {
            AndroidView({ m.make(it) }, Modifier.fillMaxSize())
            DisposableEffect(owner, m) {
                val v = m.view; var started = false; var resumed = false
                val o = LifecycleEventObserver { _, e -> when (e) { Lifecycle.Event.ON_START -> { v?.onStart(); started = true }; Lifecycle.Event.ON_RESUME -> { v?.onResume(); resumed = true; Trip704.seen = true }; Lifecycle.Event.ON_PAUSE -> { v?.onPause(); resumed = false }; Lifecycle.Event.ON_STOP -> { v?.onStop(); started = false; Trip704.seen = false }; else -> {} } }
                val low = object : ComponentCallbacks2 { override fun onConfigurationChanged(c: Configuration) {}; @Deprecated("Deprecated in Java") override fun onLowMemory() { v?.onLowMemory() }; override fun onTrimMemory(level: Int) { if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) v?.onLowMemory() } }
                owner.lifecycle.addObserver(o); ctx.applicationContext.registerComponentCallbacks(low); onDispose { Trip704.seen = false; owner.lifecycle.removeObserver(o); ctx.applicationContext.unregisterComponentCallbacks(low); m.end(); if (resumed) v?.onPause(); if (started) v?.onStop(); v?.onDestroy() } }
            LaunchedEffect(m, m.ready, t.routes, t.sel, t.stage, t.now) { if (m.ready) { m.paint(); m.lay() } }; LaunchedEffect(m, t.stage, t.view, t.up) { m.look() }; LaunchedEffect(m, t.now) { t.now?.let { if (t.going) m.next(it) } }
            if (t.going) LaunchedEffect(m, m.ready) { while (true) { withFrameMillis { }; if (m.ready && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) m.step(calm); if (Map703.lowRam(ctx)) delay(24) else delay(8) } }
        }
        Canvas(Modifier.fillMaxSize()) { val o = m.over ?: return@Canvas; val dp = 1.dp.toPx(); fun path(a: FloatArray, close: Boolean) = Path().apply { for (i in 0 until a.size / 2) if (i == 0) moveTo(a[0], a[1]) else lineTo(a[i * 2], a[i * 2 + 1]); if (close) close() }
            if (o.names.isNotEmpty()) drawIntoCanvas { cv -> val c = cv.nativeCanvas; val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f * dp; textAlign = android.graphics.Paint.Align.CENTER; typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD); strokeJoin = android.graphics.Paint.Join.ROUND }
                o.names.forEach { n -> c.save(); c.translate(n.x, n.y); c.rotate(n.turn); p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = 3.5f * dp; p.color = android.graphics.Color.WHITE; c.drawText(n.text, 0f, 4.5f * dp, p); p.style = android.graphics.Paint.Style.FILL; p.color = 0xFF475569.toInt(); c.drawText(n.text, 0f, 4.5f * dp, p); c.restore() } }
            o.area?.let { drawPath(path(it, true), Color(0x2410B981)); drawPath(path(it, true), Brand.Primary, style = Stroke(2 * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * dp, 5 * dp)))) }; o.gap?.let { drawPath(path(it, false), Color(0xFF0B3FA8), style = Stroke(3 * dp, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 7 * dp)))) }; o.ring?.let { drawPath(path(it, true), Color(0x1F2563EB)); drawPath(path(it, true), Color(0x552563EB), style = Stroke(1.2f * dp)) }
            o.me?.let { c -> if (t.stage == "plan") { drawCircle(Color.White, 11 * dp, c); drawCircle(Color(0xFF1D5BFF), 8 * dp, c) } else { drawCircle(Color(0x33021E1B), 25 * dp, c + Offset(0f, 2 * dp)); drawCircle(Color.White, 23 * dp, c); rotate(o.turn, c) { drawPath(Path().apply { moveTo(c.x, c.y - 15 * dp); lineTo(c.x + 11 * dp, c.y + 12 * dp); lineTo(c.x, c.y + 6 * dp); lineTo(c.x - 11 * dp, c.y + 12 * dp); close() }, Color(0xFF1D5BFF)) } } }
            o.home?.let { c -> if (!calm) { drawCircle(Color(0xFF10B981).copy(alpha = .5f * (1 - phase)), (8 + 20 * phase) * dp, c) } } }
        // where things stand is read while they are placed, so a moving map does not put the page together again
        val hasHome by remember(m) { derivedStateOf { m.over?.home != null } }; val hasNext by remember(m) { derivedStateOf { m.over?.next != null } }
        if (hasHome) { Box(Modifier.offset { val c = m.over?.home ?: Offset(-9999f, -9999f); IntOffset(c.x.roundToInt() - 29.dp.roundToPx(), c.y.roundToInt() - 70.dp.roundToPx()) }.size(58.dp, 72.dp).clickable(onClickLabel = "Show the destination") { onHome() }, contentAlignment = Alignment.TopCenter) {
            Canvas(Modifier.fillMaxSize()) { val dp = 1.dp.toPx(); val r = 27 * dp; val x = size.width / 2; val y = 28 * dp; val drop = Path().apply { addArc(androidx.compose.ui.geometry.Rect(x - r, y - r, x + r, y + r), 135f, 270f); lineTo(x, y + r * 1.5f); close() }; withTransform({ translate(0f, 2 * dp) }) { drawPath(drop, Color(0x44021E1B)) }; drawPath(drop, Color.White); drawPath(drop, Brand.Primary, style = Stroke(3 * dp, join = StrokeJoin.Round)) }
            Image(painterResource(R.drawable.ls_logo), "Destination: " + (t.target?.title ?: ""), Modifier.padding(top = 11.dp).size(34.dp)) } }
        val nx = t.now?.next; if (hasNext) { if (nx != null && t.going) Text(nx.road, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.offset { val c = m.over?.next ?: Offset(-9999f, -9999f); IntOffset(c.x.roundToInt() - 50.dp.roundToPx(), c.y.roundToInt() - 40.dp.roundToPx()) }.widthIn(max = 200.dp).background(Color.White, RoundedCornerShape(13.dp)).padding(2.dp).background(Color(0xFF1D5BFF), RoundedCornerShape(11.dp)).padding(horizontal = 11.dp, vertical = 5.dp).clearAndSetSemantics { }) }
    }
}
/** For the picture tests only: paper instead of streets, because the map engine cannot run there. */
@Composable private fun Paper704(m: Map704) {
    val den = LocalDensity.current.density; var box by remember { mutableStateOf(IntSize.Zero) }; var l by remember { mutableStateOf<List<Pair<FloatArray, Color>>>(emptyList()) }; val t = Trip704
    LaunchedEffect(box, t.stage, t.sel, t.routes, t.now) { val e = t.end; if (e != null && box.width > 0) { m.density = den; val r = t.routes.getOrNull(t.sel); val pts = r?.line?.p?.map { Pair(it.lat, it.lng) }; val c = if (t.going && t.now?.lat != null) Near703.aim(listOf(Pair(t.now!!.lat!!, t.now!!.lng!!)), box.width, box.height, m.pad().also { it[1] += (box.height * .3).toInt() }, den, 16.0) else Near703.aim((pts ?: emptyList()) + Pair(e.lat, e.lng) + (if (e.blur > 0) Near703.ring(e.lat, e.lng, e.blur.toDouble(), 12) else emptyList()), box.width, box.height, m.pad(), den, 16.5)
        val at: (List<Pair<Double, Double>>) -> FloatArray = { Near703.project(it, c, box.width, box.height, den) }; l = if (t.stage == "there") emptyList() else t.routes.mapIndexedNotNull { i, x -> if (i == t.sel || t.going) null else Pair(at(x.line.p.map { Pair(it.lat, it.lng) }), Color(0xFF8A9BB0)) } + listOfNotNull(r?.let { x -> Pair(at(x.line.rest(if (t.going) t.now!!.at else 0.0).map { Pair(it.lat, it.lng) }), Route) }); m.compose(0.0, at) } }
    Canvas(Modifier.fillMaxSize().onSizeChanged { box = it }) { for (i in -8..24) { drawLine(Color.White, Offset(i * 90 * den, 0f), Offset(i * 90 * den + 60 * den, size.height), 7 * den); drawLine(Color.White, Offset(0f, i * 80 * den), Offset(size.width, i * 80 * den + 30 * den), 7 * den) }
        l.forEach { (a, c) -> val p = Path().apply { for (i in 0 until a.size / 2) if (i == 0) moveTo(a[0], a[1]) else lineTo(a[i * 2], a[i * 2 + 1]) }; drawPath(p, if (c == Route) Color(0xFF0B3FA8) else Color.White, style = Stroke(9 * den, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, c, style = Stroke(6 * den, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
}

// ---------------------------------------------------------------- the page
/** [go] starts the guidance as soon as the route is there (service orders and inspections, where the person already chose to go). */
@Composable
internal fun NavScreen704(net: Net704, t0: MapTarget?, hinge: Hinge?, ask: Boolean, go: Boolean, openProperty: (String) -> Unit, openInspections: () -> Unit, legacy: @Composable (MapTarget) -> Unit, onBack: () -> Unit) {
    StatusBar(darkBackground = false); SideEffect { Load704.pages++ }
    val ctx = LocalContext.current; val t = Trip704; val scope = rememberCoroutineScope(); val den = LocalDensity.current; val m = remember { Map704() }; val focus = LocalFocusManager.current; val view = LocalView.current
    var change by remember { mutableStateOf(false) }; var ready by remember { mutableStateOf(Near703.testing) }
    if (!Near703.testing) LaunchedEffect(t0) { if (t0 == null) { ready = true } else if (t.going && !t.same(t0)) change = true else { t.open(ctx, net, t0); ready = true } }
    if (change && t0 != null) GlassAction("Change your destination?", "You are navigating to ${t.target?.title ?: "another place"}. Going to ${t0.title} ends that journey.", "Change", { change = false; t.finish(ctx); t.open(ctx, net, t0); ready = true }, { change = false; onBack() }, icon = Icons.Outlined.Navigation, cancel = "Keep going")
    if (t.missing && t.target != null) { legacy(t.target!!); return }
    if (t.stage == "idle") { LaunchedEffect(ready) { if (ready) { delay(400); if (t.stage == "idle") onBack() } }; Box(Modifier.fillMaxSize().background(Color.White)); return }

    var why by remember { mutableStateOf("") }; var steps by remember { mutableStateOf(false) }; var gear by remember { mutableStateOf(false) }; var about by remember { mutableStateOf(false) }; var small by remember { mutableStateOf(false) }; var pick by remember { mutableStateOf(false) }; var typing by remember { mutableStateOf<String?>(null) }; var found by remember { mutableStateOf<List<Trip704.Found704>?>(null) }; var locating by remember { mutableStateOf(false) }; var wantGo by remember { mutableStateOf(go) }; var toast by remember { mutableStateOf("") }; var tall by remember { mutableIntStateOf(0) }; var bar by remember { mutableIntStateOf(0) }; var credit by remember { mutableStateOf(false) }; var head by remember { mutableIntStateOf(0) }
    LaunchedEffect(toast) { if (toast.isNotEmpty()) { delay(5000); toast = "" } }
    fun exact() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    // the position is asked for only after the person opened directions, with the reason first
    fun here() { if (locating) return; locating = true; t.tell("Finding your position\u2026"); locate(ctx) { f -> locating = false; val p = f.point; if (p != null) t.startAt(Pt704(p.first, p.second), "My location", true) else t.tell(f.error) } }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) here() else { wantGo = false; t.tell("Location was not allowed. You can still choose a starting point below and see the route.") } }
    val bell = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { t.start(ctx); m.follow = true; m.forget() }
    fun begin() {
        steps = false; gear = false; about = false; if (!exact()) { why = if (hasLocation(ctx)) "precise" else "start"; return }; if (!t.fromGps) { wantGo = true; here(); return }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !ctx.getSharedPreferences("ls_nav704", Context.MODE_PRIVATE).getBoolean("bell", false)) { ctx.getSharedPreferences("ls_nav704", Context.MODE_PRIVATE).edit().putBoolean("bell", true).apply(); bell.launch(Manifest.permission.POST_NOTIFICATIONS); return }
        t.start(ctx); m.follow = true; m.forget() }
    if (!Near703.testing) { LaunchedEffect(t.end != null, t.stage) { if (t.stage == "plan" && t.end != null && t.from == null && (ask || go)) { if (hasLocation(ctx)) here() else why = "start" } }; LaunchedEffect(t.routes, wantGo) { if (wantGo && t.stage == "plan" && t.routes.isNotEmpty() && t.fromGps && !t.saved) { wantGo = false; begin() } } }
    if (why.isNotEmpty()) GlassAction(if (why == "precise") "Precise location is needed" else "Use your location?", if (why == "precise") "Turn-by-turn guidance needs your precise location. Choose Precise on the next screen. It is used only while you navigate and is not saved." else "Landlordspaces uses your location to work out the route and to guide you while you navigate, also with the screen off, until you press End. It is not saved and not shared with the owner.", "Continue", { why = ""; permit.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, { why = "" }, icon = Gi.LocationOn, cancel = "Not now", onCancel = { why = ""; wantGo = false; t.tell("Choose a starting point below to see the route.") })
    val google = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringExtra(GoogleNavActivity.REASON)?.let { if (!it.startsWith("You chose")) toast = it } }

    m.tell = { toast = it }; m.tap = { la, ln -> about = false; gear = false; focus.clearFocus(); if (pick) { pick = false; t.startAt(Pt704(la, ln), "Point on the map", false); true } else if (t.stage == "plan") { m.other(la, ln)?.let { t.sel = it }; true } else false }
    DisposableEffect(t.going && t.awake) { view.keepScreenOn = t.going && t.awake; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(m.ready, t.routes, t.sel, t.stage, t.end) { if (m.ready && !t.going) { delay(80); m.fit() } }
    LaunchedEffect(t.stage) { if (t.stage == "there") { steps = false; gear = false } }
    fun leave() { if (t.stage != "go") t.finish(ctx); onBack() }
    BackHandler { when { steps -> steps = false; gear -> gear = false; about -> about = false; found != null -> found = null; pick -> pick = false; else -> leave() } }
    fun mode2() = if (t.mode == "bicycle") "bike" else t.mode
    fun pin() = Pair(t.end!!.lat, t.end!!.lng)

    val turned by remember(m) { derivedStateOf { abs(m.over?.bearing ?: 0f) > 1 } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFFE9EFEE))) { SideEffect { Load704.pages++ }
        val w = maxWidth; val h = maxHeight; val wide = w >= 600.dp || hinge != null; val side = hinge?.left?.minus(14.dp)?.coerceIn(280.dp, 460.dp) ?: min((w * .46f).value, 410f).dp; val low = h < 480.dp; val bars = WindowInsets.safeDrawing.asPaddingValues(); val top = bars.calculateTopPadding(); val bot = bars.calculateBottomPadding(); fun px(v: Dp) = with(den) { v.roundToPx() }
        m.pad = { when (t.stage) { "go" -> if (wide) intArrayOf(px(side * (if (low) 1f else .35f)), px(top + 30.dp), px(70.dp), px(bot + 60.dp)) else intArrayOf(px(20.dp), px(top + 120.dp), px(20.dp), px(bot + 90.dp)); "there" -> intArrayOf(px(60.dp), px(top + 100.dp), px(60.dp), tall + px(30.dp)); else -> if (wide) intArrayOf(px(side + 50.dp), px(top + 90.dp), px(84.dp), px(bot + 40.dp)) else intArrayOf(px(44.dp), px(top + 96.dp), px(84.dp), tall + px(26.dp)) } }
        val key = "${w.value.toInt()}x${h.value.toInt()}"; LaunchedEffect(key, tall) { if (m.ready && !t.going) { delay(260); m.fit() } }
        if (m.broken) Column(Modifier.align(Alignment.Center).padding(40.dp)) { Text("This phone cannot draw the map. The steps and the voice still work.", color = Brand.Ink, textAlign = TextAlign.Center) } else NavMap704(m, Modifier.fillMaxSize()) { about = !about }

        // ---- buttons on the map
        Column(Modifier.align(Alignment.TopEnd).padding(top = top + (if (t.going && !wide) maxOf(142.dp, with(den) { head.toDp() } + 20.dp) else 12.dp), end = 12.dp).padding(end = bars.calculateEndPadding(androidx.compose.ui.platform.LocalLayoutDirection.current)), verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 10.dp)) {
            if (t.going) Knob(if (t.voice) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, if (t.voice) "Voice is on. Turn it off" else "Voice is off. Turn it on", on = t.voice) { t.choose(ctx, voice = !t.voice) }
            Knob(Icons.Outlined.Layers, "Map and voice settings", on = gear) { gear = !gear; about = false }
            if (t.going || turned) Knob(Icons.Outlined.Navigation, if (t.going && t.up) "My direction is up. Turn the map to north" else if (t.going) "North is up. Turn the map to my direction" else "Turn the map to north", on = t.up && t.going, turn = { -(m.over?.bearing ?: 0f) }) { if (t.going) { t.choose(ctx, up = !t.up); m.follow = true } else m.north() }
            Knob(Icons.Outlined.ZoomOutMap, "See the whole route") { if (t.going) m.follow = false; m.fit() }
        }
        if (gear) Column(Modifier.align(Alignment.TopEnd).padding(top = top + (if (t.going && !wide) maxOf(142.dp, with(den) { head.toDp() } + 20.dp) else 12.dp), end = 72.dp, bottom = bot + 90.dp).width(276.dp).shadow(12.dp, RoundedCornerShape(20.dp)).background(Color.White, RoundedCornerShape(20.dp)).verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) { val lowRam = remember { Map703.lowRam(ctx) }
            @Composable fun head(s: String) = Text(s, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
            head("Map"); Pick704(listOfNotNull("map" to "Map", "sat" to "Satellite", if (t.map?.optJSONObject("three") != null && !lowRam) "3d" to "3D" else null), t.view) { m.again(); t.choose(ctx, view = it) }; head("Direction"); Pick704(listOf("1" to "My direction up", "0" to "North up"), if (t.up) "1" else "0") { t.choose(ctx, up = it == "1") }
            head("Voice"); Pick704(listOf("1" to "On", "0" to "Off"), if (t.voice) "1" else "0") { t.choose(ctx, voice = it == "1") }; if (t.voice) { head("Volume"); Slider(t.volume, { t.choose(ctx, volume = it) }, valueRange = .1f..1f, colors = SliderDefaults.colors(thumbColor = Brand.Primary, activeTrackColor = Brand.Primary), modifier = Modifier.semantics { contentDescription = "Voice volume" }) }
            val can = t.langs.filter { it.first in Voice704.can }; if (can.size > 1) { head("Language"); can.chunked(2).forEach { r -> Pick704(r, t.lang) { t.speakIn(ctx, it) } } }
            Row(verticalAlignment = Alignment.CenterVertically) { Text("Keep the screen on", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.weight(1f)); Switch(t.awake, { t.choose(ctx, awake = it) }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Primary)) }
            OutlineButton("Repeat the last instruction", { t.repeat() }, Modifier.fillMaxWidth()); if (t.credit.isNotEmpty()) Text(t.credit, fontSize = 11.sp, color = Brand.Muted) }

        // ---- on the way
        val o = t.now
        if (t.going && o != null) {
            Column(Modifier.align(Alignment.TopStart).padding(start = 12.dp + bars.calculateStartPadding(androidx.compose.ui.platform.LocalLayoutDirection.current), top = top + 10.dp, end = 12.dp).then(if (wide) Modifier.width(side) else Modifier.fillMaxWidth()).onSizeChanged { head = it.height }) { // the buttons at the side stand below everything that is said here
                Row(Modifier.fillMaxWidth().shadow(9.dp, RoundedCornerShape(20.dp)).background(Brush.verticalGradient(listOf(Brand.Primary, Brand.Forest)), RoundedCornerShape(20.dp)).heightIn(min = if (low) 64.dp else 88.dp).padding(horizontal = 16.dp, vertical = 10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TurnArt(o.next, if (low) 38.dp else 50.dp, Color.White); Column(Modifier.weight(1f)) { Text(t.dist(o.toStep), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (low) 21.sp else 28.sp, lineHeight = if (low) 24.sp else 32.sp); Text(if (o.next.turn == "arrive") "To your destination" else o.next.text, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = if (low) 14.sp else 17.sp, lineHeight = if (low) 18.sp else 22.sp, maxLines = 3, overflow = TextOverflow.Ellipsis) } }
                val a = o.after; if (a != null && o.next.turn != "arrive" && a.at - o.next.at < (if (t.mode == "walk") 40 else 200)) Row(Modifier.padding(start = 14.dp).background(Brand.Deep, RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)).padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Text("Then", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp); TurnArt(a, 20.dp, Color.White) }
                val b = t.better; if (b != null) Row(Modifier.padding(top = 8.dp).shadow(5.dp, RoundedCornerShape(18.dp)).background(Color.White, RoundedCornerShape(18.dp)).padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("A route that is ${Core704.minutes(b.first)} faster is available.", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.weight(1f, false)); TextButton({ t.useBetter(); m.forget() }) { Text("Use it", fontWeight = FontWeight.Bold, color = Brand.Primary) }; IconButton({ t.noBetter() }) { Icon(Icons.Outlined.Close, "No, thank you", tint = Brand.Muted) } }
                else if (t.status.isNotEmpty()) Text(t.status, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).shadow(5.dp, RoundedCornerShape(18.dp)).background(Color.White, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 9.dp).semantics { liveRegion = LiveRegionMode.Polite })
            }
            val sp = t.fix?.speed; val under = with(den) { bar.toDp() }.coerceAtLeast(68.dp) + bot + 28.dp
            Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp + bars.calculateStartPadding(androidx.compose.ui.platform.LocalLayoutDirection.current), bottom = under), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sp != null && t.mode != "walk" && !low && !gear) Column(Modifier.size(64.dp).shadow(5.dp, CircleShape).background(Color.White, CircleShape).border(3.dp, Brand.Primary, CircleShape).semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Text("${(sp * (if (t.miles) 2.23694 else 3.6)).roundToInt()}", fontSize = 20.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text(if (t.miles) "mph" else "km/h", fontSize = 10.sp, lineHeight = 11.sp, color = Brand.Muted) }
                if (!m.follow) Row(Modifier.heightIn(min = 48.dp).shadow(6.dp, CircleShape).background(Color(0xFF1D5BFF), CircleShape).clip(CircleShape).clickable { m.follow = true }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Navigation, null, Modifier.size(19.dp), tint = Color.White); Text("Re-centre", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp) } }
            if (m.follow && !gear && !steps && o.road.isNotEmpty()) Text(o.road, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(if (wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = if (wide) bot + 26.dp else under, start = if (wide) 0.dp else 90.dp, end = if (wide) 90.dp else 90.dp).shadow(4.dp, CircleShape).background(Color.White, CircleShape).padding(horizontal = 16.dp, vertical = 8.dp))
            Row(Modifier.align(Alignment.BottomStart).padding(start = 12.dp + bars.calculateStartPadding(androidx.compose.ui.platform.LocalLayoutDirection.current), end = 12.dp, bottom = bot + 10.dp).then(if (wide) Modifier.width(maxOf(side, 330.dp)) else Modifier.fillMaxWidth()).onSizeChanged { bar = it.height }.shadow(10.dp, RoundedCornerShape(22.dp)).background(Color.White, RoundedCornerShape(22.dp)).padding(start = 16.dp, end = 10.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) { Text(Core704.minutes(o.seconds), fontSize = 21.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Primary, maxLines = 1); Text(t.dist(o.left) + " \u00b7 arrive " + t.clock(o.seconds), fontSize = 13.sp, lineHeight = 17.sp, color = Brand.Muted, maxLines = 2) }
                Knob(Icons.AutoMirrored.Outlined.FormatListBulleted, "Show all steps", flat = true) { steps = true }; Knob(Icons.Outlined.KeyboardArrowDown, "Keep navigating and go back", flat = true) { onBack() }
                Box(Modifier.heightIn(min = 50.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFFB91C1C)).clickable { leaveNow(t, ctx, onBack) }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) { Text("End", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp) } }
        }

        // ---- choosing a route
        if (t.stage == "plan") Column(Modifier.then(if (wide) Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = top + 10.dp, bottom = bot + 10.dp).width(side) else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = if (small) 196.dp + bot else h * (if (h < 700.dp) .55f else .62f))).onSizeChanged { tall = it.height }.shadow(14.dp, if (wide) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color.White, if (wide) RoundedCornerShape(24.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).pointerInput(Unit) { detectVerticalDragGestures { _, _ -> } }) {
            if (!wide) Box(Modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) { detectVerticalDragGestures { _, d -> if (d > 6) small = true else if (d < -6) small = false } }.clickable(onClickLabel = if (small) "Make the panel bigger" else "Make the panel smaller") { small = !small }, contentAlignment = Alignment.Center) { Box(Modifier.size(46.dp, 5.dp).background(Color(0xFFCBD5D5), CircleShape)) }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = if (wide) 14.dp else 0.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                val c = t.card; val pic = c?.cover?.ifEmpty { null } ?: t.target?.cover.orEmpty(); if (pic.isNotEmpty()) AsyncImage(pic, null, Modifier.size(56.dp).clip(RoundedCornerShape(13.dp)).background(Brand.Line), contentScale = ContentScale.Crop)
                Column(Modifier.weight(1f)) { Text("Directions to", fontSize = 12.sp, color = Brand.Muted); Text(c?.title?.ifEmpty { null } ?: t.target?.title.orEmpty(), fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }); Text(listOf(c?.ref.orEmpty(), c?.area?.ifEmpty { null } ?: t.target?.address?.ifEmpty { t.target?.area.orEmpty() }.orEmpty(), c?.price.orEmpty()).filter { it.isNotEmpty() }.joinToString(" \u00b7 "), fontSize = 12.5.sp, lineHeight = 16.sp, color = Brand.Muted, maxLines = 2) }
                Knob(Icons.Outlined.Close, "Close directions", flat = true) { leave() } }
            Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                t.end?.note?.takeIf { it.isNotEmpty() }?.let { Note704(it, true) }; val c = t.card; if (c != null) { val l = listOfNotNull(c.inspection.takeIf { it.isNotEmpty() }?.let { "Your inspection: $it" }, c.landmarks.takeIf { it.isNotEmpty() }?.let { "Landmark from the owner: $it" }, c.nearby.takeIf { it.isNotEmpty() }?.let { n -> "Close by: " + n.joinToString(", ") { it.first + " (" + t.dist(it.second.toDouble()) + ")" } }); if (l.isNotEmpty()) Note704(l.joinToString("\n"), false) }
                if (t.end != null || t.busy) { Text("From", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
                    LaunchedEffect(typing) { val q = typing?.trim().orEmpty(); if (q.length < 3) { found = null; return@LaunchedEffect }; delay(400); found = online { t.find(net, q, t.from ?: t.end?.let { Pt704(it.lat, it.lng) }) }.getOrDefault(emptyList()) }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedTextField(typing ?: t.fromName, { typing = it }, Modifier.weight(1f), placeholder = { Text("Choose a starting point", fontSize = 14.sp) }, singleLine = true, shape = RoundedCornerShape(14.dp), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = Brand.Ink), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Primary, unfocusedBorderColor = Brand.Line))
                        Knob(Icons.Outlined.MyLocation, "Use my location", flat = true, on = t.fromGps && t.from != null) { typing = null; found = null; focus.clearFocus(); if (hasLocation(ctx)) here() else why = "start" }; Knob(Icons.Outlined.Place, "Choose the starting point on the map", flat = true, on = pick) { pick = !pick; if (pick) { small = true; t.tell("Tap the map where you are starting from.") } } }
                    found?.let { l -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Bg)) { if (l.isEmpty()) Text("No place found. Try another name, or choose on the map.", fontSize = 13.sp, color = Brand.Muted, modifier = Modifier.padding(13.dp)); l.take(5).forEach { f -> Column(Modifier.fillMaxWidth().clickable { focus.clearFocus(); found = null; typing = null; t.tell("Finding ${f.name}\u2026"); scope.launch { val p = online { t.place(net, f.id) }.getOrNull(); if (p != null) t.startAt(p, f.name, false) else t.tell("That place could not be opened. Choose another one.") } }.padding(horizontal = 13.dp, vertical = 9.dp)) { Text(f.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink); if (f.more.isNotEmpty()) Text(f.more, fontSize = 12.sp, color = Brand.Muted) } } } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Triple("drive", "Drive", Icons.Outlined.DirectionsCar), Triple("walk", "Walk", Icons.AutoMirrored.Outlined.DirectionsWalk), Triple("bicycle", "Cycle", Icons.AutoMirrored.Outlined.DirectionsBike)).forEach { (k, n, i) -> val on = t.mode == k; Row(Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(15.dp)).then(if (on) Modifier.background(Brand.Cta) else Modifier.border(1.dp, Brand.Line, RoundedCornerShape(15.dp))).clickable { t.travel(k) }.semantics { selected = on }.padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) { Icon(i, null, Modifier.size(21.dp), tint = if (on) Color.White else Brand.Ink); Column(Modifier.padding(start = 6.dp)) { Text(n, fontSize = 13.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Brand.Ink, maxLines = 1); t.times[k]?.let { Text(Core704.minutes(it), fontSize = 12.sp, lineHeight = 15.sp, color = if (on) Color.White else Brand.Muted, maxLines = 1) } } } } } }
                if (t.busy || locating) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(Modifier.size(20.dp), color = Brand.Primary, strokeWidth = 2.dp); Text(t.note.ifEmpty { "Loading\u2026" }, fontSize = 13.sp, color = Brand.Muted) } else if (t.note.isNotEmpty()) Text(t.note, fontSize = 13.sp, lineHeight = 18.sp, color = if (t.failed) Color(0xFF9A3412) else Brand.Muted)
                if (t.failed && !t.busy) OutlineButton("Try again", { if (t.end == null) t.info() else t.plan() }, Modifier.fillMaxWidth())
                t.routes.forEachIndexed { i, r -> val on = i == t.sel; Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) Color(0xFFF3F7FF) else Color.White).border(1.5.dp, if (on) Route else Brand.Line, RoundedCornerShape(16.dp)).clickable { t.sel = i }.semantics { selected = on }.padding(horizontal = 13.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(Core704.minutes(r.seconds), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Primary); Text(t.dist(r.meters), fontSize = 14.sp, color = Brand.Ink, modifier = Modifier.padding(bottom = 2.dp)) }
                    @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { @Composable fun tag(s: String, warn: Boolean) = Text(s, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (warn) Color(0xFF9A3412) else Brand.Forest, modifier = Modifier.background(if (warn) Color(0xFFFFEDD5) else Color(0xFFD7EBE8), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp))
                        r.tags.forEach { tag(it, false) }; r.delay?.let { if (it >= 60) tag("+" + Core704.minutes(it.toDouble()) + " traffic", true) else tag("Light traffic", false) } }
                    Text((if (r.roads.isNotEmpty()) "Via " + r.roads.joinToString(", ") + " \u00b7 " else "") + "arrive " + t.clock(r.seconds), fontSize = 12.5.sp, lineHeight = 17.sp, color = Brand.Muted); r.warnings.forEach { Text(it, fontSize = 12.sp, color = Color(0xFF92400E)) } } }
                if (t.end != null && !small) { val e = t.end!!
                    if (t.routes.isNotEmpty() && t.map?.optJSONObject("three") != null) OutlineButton(if (Keep704.busy) "Saving the map\u2026" else "Keep this map for use without internet", { Keep704.save(ctx) }, Modifier.fillMaxWidth()); if (Keep704.note.isNotEmpty()) Text(Keep704.note, fontSize = 12.5.sp, color = Brand.Muted)
                    @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) { @Composable fun link(s: String, f: () -> Unit) = TextButton(f, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(s, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) }
                        if (BuildConfig.GOOGLE_NAV) link("Google navigation") { google.launch(GoogleNavActivity.intent(ctx, e.lat, e.lng, t.target?.title.orEmpty(), mode2())) }; link("Open in Google Maps") { openGoogleMapsNav(ctx, pin(), mode2(), t.target?.title.orEmpty()) }; link("Public transport") { openDirections(ctx, pin(), "", "transit", if (t.fromGps) null else t.from?.let { Pair(it.lat, it.lng) }, false) }
                        if (!e.approx) link("Copy coordinates") { val s = String.format(java.util.Locale.US, "%.5f, %.5f", e.lat, e.lng); try { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("coordinates", s)); toast = "Coordinates copied: $s" } catch (x: Exception) { } } }
                    Text("Your location is used only to work out and follow the route, until you press End. It is not saved.", fontSize = 11.5.sp, lineHeight = 16.sp, color = Brand.Muted) }
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = if (wide) 14.dp else 10.dp + bot), horizontalArrangement = Arrangement.spacedBy(8.dp)) { val ok = t.routes.isNotEmpty(); PrimaryButton(if (t.fromGps) "Start" else "Start from my location", { begin() }, Modifier.weight(1f), enabled = ok, icon = Icons.Outlined.Navigation); if (ok) OutlineButton("Steps", { steps = true }, Modifier.width(96.dp)) }
        }

        // ---- arrived
        if (t.stage == "there") { val c = t.card; val e = t.end; val approx = e?.approx == true; val r = t.routes.getOrNull(t.sel)
            Column(Modifier.align(if (wide) Alignment.BottomCenter else Alignment.BottomCenter).then(if (wide) Modifier.padding(bottom = bot + 16.dp).width(440.dp) else Modifier.fillMaxWidth()).heightIn(max = h * (if (low) .9f else .78f)).onSizeChanged { tall = it.height }.shadow(16.dp, RoundedCornerShape(26.dp)).background(Color.White, if (wide) RoundedCornerShape(26.dp) else RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).verticalScroll(rememberScrollState()).padding(18.dp).padding(bottom = if (wide) 0.dp else bot), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(68.dp).background(Brand.MintSoft, CircleShape), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ls_logo), null, Modifier.size(42.dp)) }
                Text(if (approx) "You have reached the area of this property." else "You have arrived at your Landlordspaces destination.", fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Assertive })
                if (!c?.cover.isNullOrEmpty()) AsyncImage(c!!.cover, null, Modifier.fillMaxWidth().height(if (low) 90.dp else 150.dp).clip(RoundedCornerShape(18.dp)).background(Brand.Line), contentScale = ContentScale.Crop)
                Text(c?.title?.ifEmpty { null } ?: t.target?.title.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Brand.Ink, textAlign = TextAlign.Center); if (c != null) Text(listOf(c.ref, c.address.ifEmpty { c.area }).filter { it.isNotEmpty() }.joinToString(" \u00b7 "), fontSize = 13.sp, color = Brand.Muted, textAlign = TextAlign.Center)
                if (approx) Note704(e!!.note, true) else if (r != null && r.gap > 30) Note704("The property is about ${t.dist(r.gap.toDouble())} from the road where the route ends. Look for the house logo on the map.", true)
                if (!c?.landmarks.isNullOrEmpty()) Note704("Landmark from the owner: " + c!!.landmarks, false); if (!c?.inspection.isNullOrEmpty()) Note704("Your inspection: " + c!!.inspection, false)
                if (c != null && c.phone.isNotEmpty()) PrimaryButton("Call " + c.who.ifEmpty { "the contact" }, { try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + c.phone.filter { it.isDigit() || it == '+' }))) } catch (x: Exception) { toast = "This device cannot make calls." } }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Call)
                if (c != null) OutlineButton(if (c.phone.isNotEmpty()) "View property and message" else "View property and contact", { val k = c.id.toString(); t.finish(ctx); openProperty(k) }, Modifier.fillMaxWidth()); if (!c?.inspection.isNullOrEmpty()) OutlineButton("Inspection details", { t.finish(ctx); openInspections() }, Modifier.fillMaxWidth())
                if (c != null && c.phone.isNotEmpty()) OutlineButton("End navigation", { leave() }, Modifier.fillMaxWidth()) else PrimaryButton("End navigation", { leave() }, Modifier.fillMaxWidth()) } }

        // ---- the steps
        if (steps) t.routes.getOrNull(t.sel)?.let { r -> Column(Modifier.then(if (wide) Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = top + 10.dp, bottom = bot + 10.dp).width(side).fillMaxHeight() else Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = h * .74f)).shadow(16.dp, RoundedCornerShape(24.dp)).background(Color.White, RoundedCornerShape(24.dp)).pointerInput(Unit) { detectVerticalDragGestures { _, _ -> } }) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text("Steps", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f).semantics { heading() }); Knob(Icons.Outlined.Close, "Close the steps", flat = true) { steps = false } }
            Column(Modifier.weight(1f, false).verticalScroll(rememberScrollState()).padding(horizontal = 8.dp).padding(bottom = 14.dp + if (wide) 0.dp else bot)) { val at = if (t.going) t.now?.step ?: 0 else -1; r.steps.forEachIndexed { i, s -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (i == at) Brand.MintSoft else Color.White).clickable(onClickLabel = "Show this step on the map") { r.line.point(s.at).let { m.see(it.lat, it.lng) }; if (!wide) steps = false }.alpha(if (at > 0 && i < at - 1) .45f else 1f).padding(horizontal = 10.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { TurnArt(s, 26.dp, Brand.Primary); Text(s.text, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, modifier = Modifier.weight(1f)); if (s.m > 0) Text(t.dist(s.m.toDouble()), fontSize = 13.sp, color = Brand.Muted) } } } } }

        // ---- about the destination, and short messages
        if (about) Column(Modifier.align(Alignment.Center).width(260.dp).shadow(14.dp, RoundedCornerShape(20.dp)).background(Color.White, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))) { val c = t.card; Box { if (!c?.cover.isNullOrEmpty()) AsyncImage(c!!.cover, null, Modifier.fillMaxWidth().height(120.dp).background(Brand.Line), contentScale = ContentScale.Crop) else Spacer(Modifier.fillMaxWidth().height(46.dp)); Knob(Icons.Outlined.Close, "Close", Modifier.align(Alignment.TopEnd).padding(6.dp)) { about = false } }
            Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(c?.title?.ifEmpty { null } ?: t.target?.title.orEmpty(), fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 19.sp, color = Brand.Ink); if (c != null) { Text(c.price, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Brand.Primary); Text(listOf(c.ref, c.address.ifEmpty { c.area }).filter { it.isNotEmpty() }.joinToString(" \u00b7 "), fontSize = 12.sp, color = Brand.Muted); if (c.who.isNotEmpty()) Text("Contact: " + c.who, fontSize = 12.sp, color = Brand.Muted) }; t.end?.note?.takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 11.5.sp, lineHeight = 15.sp, color = Brand.Muted) }; if (c != null) TextButton({ about = false; openProperty(c.id.toString()) }, contentPadding = PaddingValues(0.dp)) { Text("View property", fontWeight = FontWeight.Bold, color = Brand.Primary) } } }
        if (toast.isNotEmpty()) Text(toast, color = Color.White, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center).padding(30.dp).background(Color(0xF00B3B38), RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 11.dp))
        if (pick) Text("Tap the map where you are starting from", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopCenter).padding(top = top + 14.dp, start = if (wide) side else 16.dp, end = 76.dp).background(Brand.Forest, CircleShape).padding(horizontal = 16.dp, vertical = 10.dp))
        val by = t.map?.let { x -> (if (m.baseNow() == "sat") x.optJSONObject("sat") else if (m.baseNow() == "vec" || m.baseNow() == "3d") x.optJSONObject("three") else x.optJSONObject("road"))?.str("by") }.orEmpty(); if (t.stage != "there" && m.ready && by.isNotEmpty() && !steps && !gear) Row(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, start = 12.dp, bottom = when { wide -> bot + 4.dp; t.going -> with(den) { bar.toDp() } + bot + 12.dp; else -> with(den) { tall.toDp() } + 4.dp }), verticalAlignment = Alignment.CenterVertically) { // the map's credit stays one tap away, as its licence asks, and is not written over the map
            if (credit) Text(by, fontSize = 10.sp, lineHeight = 13.sp, color = Brand.Ink, modifier = Modifier.weight(1f, false).background(Color(0xF2FFFFFF), RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 4.dp)); Box(Modifier.size(40.dp).clip(CircleShape).clickable { credit = !credit }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Info, "Map credit", Modifier.size(20.dp).background(Color(0xCCFFFFFF), CircleShape), tint = Brand.Muted) } }
    }
}
private fun leaveNow(t: Trip704, c: Context, back: () -> Unit) { t.finish(c); back() }

/** The small bar over every other page while a journey is running, and the offer to go on with one that Android stopped. */
@Composable internal fun NavBar704(modifier: Modifier, open: (MapTarget?) -> Unit) {
    val ctx = LocalContext.current; val t = Trip704; LaunchedEffect(Unit) { t.recall(ctx) }; val o = t.now; val w = t.waiting; val go = t.going && o != null; if (!go && (w == null || t.stage != "idle")) return
    Row(modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(12.dp, RoundedCornerShape(20.dp)).background(Brand.Forest, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).clickable(onClickLabel = "Back to navigation") { open(if (go) null else w) }.padding(start = 14.dp).heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (go) TurnArt(o!!.next, 30.dp, Color.White) else Box(Modifier.size(38.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ls_logo), null, Modifier.size(26.dp)) }
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Text(if (go) t.dist(o!!.toStep) + " \u00b7 " + (if (o.next.turn == "arrive") "To your destination" else o.next.text) else "Continue navigation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (go) Core704.minutes(o!!.seconds) + " \u00b7 " + t.dist(o.left) + " \u00b7 arrive " + t.clock(o.seconds) else w!!.title.ifEmpty { "To your destination" }, color = Color(0xE6FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        IconButton({ if (go) t.finish(ctx) else t.dropWaiting() }, Modifier.size(54.dp)) { Icon(Icons.Outlined.Close, "End navigation", tint = Color.White) } }
}
