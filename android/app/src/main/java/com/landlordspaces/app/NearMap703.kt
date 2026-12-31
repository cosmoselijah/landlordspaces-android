package com.landlordspaces.app

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.RectF
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.sources.GeoJsonSource

// v3.38.0: Nearby infrastructure on a real map, drawn by the phone itself (MapLibre), not by a web page. The data and the rules are in Near703.kt.

data class NearMapRoute(val key: String) : Screen

/** One picture of what lies over the map: every point is already in pixels of this screen. */
internal class Frame703(val centre: Offset, val edge: FloatArray, val blur: FloatArray?, val lines: List<FloatArray>, val way: FloatArray?, val walk: Boolean, val me: Offset?, val pins: List<Pin703>)
internal class Pin703(val bmp: android.graphics.Bitmap, val x: Float, val y: Float, val round: Boolean, val on: Boolean)

/** The map engine for one screen. It draws the streets, the satellite picture, the 3D buildings and the ring. Pins, lines, waves and the house are drawn over it by the app
 *  (on some graphics chips the engine showed pins and dashed lines in wrong colours or not at all), and follow the ground while the map moves. */
internal class Map703(val s: Near703State, val inline: Boolean) {
    var view: MapView? = null; var map: MapLibreMap? = null; private var style: Style? = null; private var three = false; private val made = HashMap<String, android.graphics.Bitmap>()
    var frame by mutableStateOf<Frame703?>(null); val edge get() = frame?.edge; val centre get() = frame?.centre; var bearing by mutableFloatStateOf(0f); var tilted by mutableStateOf(false)
    var note by mutableStateOf(""); var broken by mutableStateOf(false); var ready by mutableStateOf(false)
    var pad: () -> IntArray = { intArrayOf(40, 40, 40, 40) }; var tap: (Dot703) -> Unit = {}; var tapMap: () -> Unit = {}
    private var dots = emptyList<Dot703>(); var density = 2f; private var size = IntSize.Zero

    fun make(ctx: Context): android.view.View = try {
        if (BuildConfig.DEBUG) last = this
        density = ctx.resources.displayMetrics.density; MapLibre.getInstance(ctx.applicationContext)
        val h = s.data?.home; val o = MapLibreMapOptions.createFromAttributes(ctx).textureMode(true).logoEnabled(false).attributionEnabled(false).compassEnabled(false)
        o.camera((if (inline) null else s.camera) ?: CameraPosition.Builder().target(LatLng(h?.lat ?: 0.0, h?.lng ?: 0.0)).zoom(12.5).build())
        MapView(ctx, o).also { v -> view = v; v.onCreate(null); v.importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS; // the page describes the map itself, in plain words
            if (lowRam(ctx)) v.setMaximumFps(30); v.addOnDidFailLoadingMapListener { if (s.mode == "3d" && !three) v.post { flat("The 3D map could not be opened just now. The normal map is back.") } }; v.getMapAsync { begin(it) } }
    } catch (e: Throwable) { broken = true; android.view.View(ctx) } // a phone the map engine does not support: the earlier card is shown

    private fun begin(m: MapLibreMap) {
        map = m; m.setMinZoomPreference(8.5); m.setMaxZoomPreference(19.0); m.setMaxPitchPreference(60.0)
        m.uiSettings.apply { isScrollGesturesEnabled = !inline; isRotateGesturesEnabled = !inline; isTiltGesturesEnabled = !inline; isQuickZoomGesturesEnabled = !inline }
        m.addOnCameraMoveListener { follow() }; m.addOnCameraIdleListener { if (!inline) s.camera = m.cameraPosition; follow(); draw() }
        m.addOnMapClickListener { at -> val p = m.projection.toScreenLocation(at); val pins = frame?.pins.orEmpty(); val i = pins.indices.minByOrNull { middle(pins[it]).let { q -> hypot(q.x - p.x, q.y - p.y) } }
            if (i != null && i < dots.size && middle(pins[i]).let { q -> hypot(q.x - p.x, q.y - p.y) } < 30 * density) tap(dots[i]) else tapMap(); true }
        dress(s.mode)
    }
    /** A pin points at its place from above, a numbered circle lies on it. */
    fun middle(p: Pin703) = Offset(p.x, if (p.round) p.y else p.y - 25 * density)

    fun dress(mode: String) {
        val m = map ?: return; val cfg = s.data?.map ?: return; val v = view ?: return; note = ""
        if (mode == "3d" && s.data?.three != null) {
            three = false; note = "Opening the 3D map\u2026"; style = null; m.setStyle(Style.Builder().fromUri(s.data!!.three!!.str("style"))) { st -> if (s.mode != "3d") return@setStyle; three = true; on(st); m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).tilt(52.0).bearing(-18.0).zoom(maxOf(15.0, m.cameraPosition.zoom)).build()), 900)
                v.postDelayed({ if (s.mode == "3d" && map != null) { val n = try { m.queryRenderedFeatures(RectF(0f, 0f, size.width.toFloat(), size.height.toFloat()), "building-3d").size } catch (e: Throwable) { 0 }; say(if (n > 0) s.data?.three?.str("note").orEmpty() else "No buildings are mapped in 3D here yet.") } }, 4500) }
            v.postDelayed({ if (s.mode == "3d" && !three) flat("The 3D map could not be opened just now. The normal map is back.") }, 15_000)
        } else if (style != null && !three && style?.getLayer("sat") != null) { val sat = mode == "sat"; style?.getLayer("road")?.setProperties(PropertyFactory.visibility(if (sat) Property.NONE else Property.VISIBLE)); style?.getLayer("sat")?.setProperties(PropertyFactory.visibility(if (sat) Property.VISIBLE else Property.NONE)) }
        else { val was = three; three = false; style = null; m.setStyle(Style.Builder().fromJson(Near703.style(cfg, mode == "sat"))) { st -> on(st); if (was || m.cameraPosition.tilt > 1) m.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(m.cameraPosition).tilt(0.0).bearing(0.0).build()), 600) } }
    }
    private fun flat(why: String) { if (s.mode != "3d") return; s.mode = "map"; three = false; dress("map"); say(why) }
    private fun say(t: String) { note = t; view?.postDelayed({ if (note == t) note = "" }, 6000) }

    private fun on(st: Style) {
        style = st
        st.addSource(GeoJsonSource("n7-ring", Near703.geo(emptyList()))); st.addLayer(LineLayer("n7-ring-l", "n7-ring").withProperties(PropertyFactory.lineColor("#0f766e"), PropertyFactory.lineWidth(Expression.get("w")), PropertyFactory.lineOpacity(Expression.get("o"))))
        ready = true; paint(); val x = s.spot(s.sel); if (inline) fit(false) else if (s.camera == null) { if (x != null) see(listOf(Pair(x.lat, x.lng))) else fit(false) }
    }

    private fun set(id: String, json: String) { (style?.getSource(id) as? GeoJsonSource)?.setGeoJson(json) }
    /** Everything that depends on what was chosen; called when a choice or the answer changes. */
    fun paint() {
        val h = s.data?.home ?: return; if (style == null) return
        set("n7-ring", Near703.geo(listOf(1.0 to (2.4 to .95), .75 to (1.0 to .4), .5 to (1.0 to .45), .25 to (1.0 to .4)).map { (f, w) -> Near703.lineOf(Near703.ring(h.lat, h.lng, s.r * f), JSONObject().put("w", w.first).put("o", w.second)) }))
        draw()
    }
    /** Which pins and numbers are on this screen. Runs when the map comes to rest, never while it moves. */
    fun draw() { val m = map ?: return; val v = view ?: return; if (v.width == 0) return; size = IntSize(v.width, v.height); place(size, if (m.cameraPosition.zoom >= 17) 15f else 46f, ::toScreen); bearing = m.cameraPosition.bearing.toFloat(); tilted = m.cameraPosition.tilt > 1 }
    /** The waves, the pins, the lines and the house stay on their spot on the ground while the map moves. */
    fun follow() { val m = map ?: return; compose(::toScreen); bearing = m.cameraPosition.bearing.toFloat(); tilted = m.cameraPosition.tilt > 1 }
    private fun toScreen(p: List<Pair<Double, Double>>): FloatArray { val a = DoubleArray(p.size * 2); p.forEachIndexed { i, x -> a[i * 2] = x.first; a[i * 2 + 1] = x.second }; val o = DoubleArray(a.size); map?.projection?.toScreenLocations(a, o); return FloatArray(o.size) { o[it].toFloat() } }

    fun place(box: IntSize, near: Float, at: (List<Pair<Double, Double>>) -> FloatArray) {
        val l = s.shown; val xy = at(l.map { Pair(it.lat, it.lng) }); val n = HashMap<String, Int>(l.size * 2); l.forEachIndexed { i, p -> n[p.id] = i }
        dots = Near703.group(l, near * density, box.width.toFloat(), box.height.toFloat(), s.alone) { val i = n.getValue(it.id); Pair(xy[i * 2], xy[i * 2 + 1]) }; compose(at)
    }
    private fun compose(at: (List<Pair<Double, Double>>) -> FloatArray) {
        val d = s.data ?: return; val h = d.home ?: return; val a = s.alone; val c = at(listOf(Pair(h.lat, h.lng))); val q = at(dots.map { Pair(it.all[0].lat, it.all[0].lng) })
        val pins = dots.mapIndexed { i, x -> val p = x.all[0]; val k = d.kind(p.k); val n = x.all.size; val on = p.id in a
            Pin703(made.getOrPut(if (n > 1) "c$n" + (s.kind ?: "") else "p${p.k}$on") { if (n > 1) Near703.count(density, n, if (s.kind != null) k.argb else null) else Near703.pin(density, p.k, k.argb, on) }, q[i * 2], q[i * 2 + 1], n > 1, on) }
        frame = Frame703(Offset(c[0], c[1]), at(Near703.ring(h.lat, h.lng, s.r.toDouble(), 48)), if (h.blur > 0) at(Near703.ring(h.lat, h.lng, h.blur.toDouble(), 48)) else null,
            a.filter { it != s.route?.id }.mapNotNull { s.spot(it) }.map { at(listOf(Pair(h.lat, h.lng), Pair(it.lat, it.lng))) }, s.route?.let { at(it.line) }, s.route?.way == "walk", s.me?.let { at(listOf(it)) }?.let { Offset(it[0], it[1]) }, pins)
    }
    /** Brings places into the part of the map that nothing covers: beside the buttons and above the sheet. */
    private fun go(p: List<Pair<Double, Double>>, most: Double, move: Boolean = true, pins: Boolean = false) {
        val m = map ?: return; val v = view ?: return; if (p.isEmpty() || v.width == 0) return; val f = pad().let { a -> if (pins) intArrayOf(a[0] + (26 * density).toInt(), a[1] + (40 * density).toInt(), a[2] + (26 * density).toInt(), a[3] + (8 * density).toInt()) else a }; val c = Near703.aim(p, v.width, v.height, f, density, most)
        val to = CameraPosition.Builder().target(LatLng(c[0], c[1])).zoom(c[2]).bearing(if (s.mode == "3d") m.cameraPosition.bearing else 0.0).tilt(if (s.mode == "3d") m.cameraPosition.tilt else 0.0).padding(0.0, 0.0, 0.0, 0.0).build()
        if (move) m.animateCamera(CameraUpdateFactory.newCameraPosition(to), 650) else { m.moveCamera(CameraUpdateFactory.newCameraPosition(to)); draw() }
    }
    fun fit(move: Boolean = true) { val h = s.data?.home ?: return; go(Near703.ring(h.lat, h.lng, s.r * 1.02, 16), 17.5, move) }
    fun see(p: List<Pair<Double, Double>>, home: Boolean = true) { val h = s.data?.home ?: return; go(if (home) p + Pair(h.lat, h.lng) else p, if (home) 16.5 else 18.0, true, true) }
    val zoom get() = map?.cameraPosition?.zoom ?: 0.0
    fun zoom(by: Double) { map?.animateCamera(CameraUpdateFactory.zoomBy(by), 250) }
    fun north() { map?.let { it.animateCamera(CameraUpdateFactory.newCameraPosition(CameraPosition.Builder(it.cameraPosition).bearing(0.0).tilt(if (s.mode == "3d") 52.0 else 0.0).build()), 400) } }
    fun end() { if (!inline) map?.let { s.camera = it.cameraPosition }; map = null; style = null; ready = false }

    // read by the test on a real Android system
    fun shownNow() = dots.sumOf { it.all.size }; fun dotsNow() = dots; fun isThree() = three; fun layersNow() = style?.layers?.map { it.id }.orEmpty()
    companion object { var last: Map703? = null; fun lowRam(c: Context) = (c.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice }
}

/** Counts the drawn pictures, so a test can see that the waves really stop. */
internal object Waves703 { @Volatile var count = 0 }
private fun saver(c: Context) = try { (c.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager).isPowerSaveMode } catch (e: Exception) { false }

/** The map with the waves and the house. The waves stop in the background, in battery saver and for people who turned animations off. */
@Composable
internal fun NearMap703(s: Near703State, m: Map703, modifier: Modifier, onHome: () -> Unit) {
    val ctx = LocalContext.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; val d = LocalDensity.current
    val still = Near703.testing || reducedMotion(ctx) || saver(ctx); var phase by remember { mutableFloatStateOf(0.55f) }
    if (!still) LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { phase = (android.os.SystemClock.uptimeMillis() % 6000) / 6000f; Waves703.count++; delay(40) } } } // 25 pictures a second, not 120
    Box(modifier.clipToBounds().background(Color(0xFFE9EFEE)).semantics { contentDescription = "Map of the area around this property, with ${s.shown.size} places. The same places are in the list." }) {
        if (Near703.testing) Stage703(s, m) else if (s.data?.home != null && s.data?.map != null) {
            AndroidView({ m.make(it) }, Modifier.fillMaxSize())
            DisposableEffect(owner, m) {
                val v = m.view; var started = false; var resumed = false
                val o = LifecycleEventObserver { _, e -> when (e) { Lifecycle.Event.ON_START -> { v?.onStart(); started = true }; Lifecycle.Event.ON_RESUME -> { v?.onResume(); resumed = true }; Lifecycle.Event.ON_PAUSE -> { v?.onPause(); resumed = false }; Lifecycle.Event.ON_STOP -> { v?.onStop(); started = false }; else -> {} } }
                val low = object : ComponentCallbacks2 { override fun onConfigurationChanged(c: Configuration) {}; @Deprecated("Deprecated in Java") override fun onLowMemory() { v?.onLowMemory() }; override fun onTrimMemory(level: Int) { if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) v?.onLowMemory() } }
                owner.lifecycle.addObserver(o); ctx.applicationContext.registerComponentCallbacks(low)
                onDispose { owner.lifecycle.removeObserver(o); ctx.applicationContext.unregisterComponentCallbacks(low); m.end(); if (resumed) v?.onPause(); if (started) v?.onStop(); v?.onDestroy() }
            }
            LaunchedEffect(m, m.ready, s.data, s.r, s.kind, s.sel, s.cmp, s.route, s.me) { if (m.ready) m.paint() }
        }
        Canvas(Modifier.fillMaxSize()) {
            val fr = m.frame ?: return@Canvas; val e = fr.edge; val c = fr.centre; val reach = hypot(e[0] - c.x, e[1] - c.y); val now = phase; val dp = 1.dp.toPx()
            fun path(a: FloatArray, close: Boolean) = Path().apply { for (i in 0 until a.size / 2) if (i == 0) moveTo(a[0], a[1]) else lineTo(a[i * 2], a[i * 2 + 1]); if (close) close() }
            fr.blur?.let { val p = path(it, true); drawPath(p, Color(0x14F59E0B)); drawPath(p, Color(0xFFD97706), style = Stroke(2 * dp, pathEffect = PathEffect.dashPathEffect(floatArrayOf(7 * dp, 5 * dp)))) }
            if (reach >= 4f && c.x > -reach && c.y > -reach && c.x < size.width + reach && c.y < size.height + reach) {
                fun ring(f: Float) = Path().apply { for (i in 0 until e.size / 2) { val x = c.x + (e[i * 2] - c.x) * f; val y = c.y + (e[i * 2 + 1] - c.y) * f; if (i == 0) moveTo(x, y) else lineTo(x, y) }; close() }
                val soft = (size.minDimension / 2 / reach).coerceIn(.22f, 1f); drawPath(ring(1f), Brush.radialGradient(0f to Color(0x3810B981), .6f to Color(0x1210B981), 1f to Color(0x080F766E), center = c, radius = reach.coerceAtLeast(1f)), alpha = soft) // zoomed in, the streets stay clear
                for (k in 0..2) { val f = (now + k / 3f) % 1f; val a = if (f < .12f) f / .12f else 1f - (f - .12f) / .88f; val p = ring(f.coerceAtLeast(.02f)); drawPath(p, Color(0xFF10B981).copy(alpha = .08f * a * soft)); drawPath(p, Color(0xFF10B981).copy(alpha = .75f * a), style = Stroke(2 * dp)) }
            }
            fr.lines.forEach { drawPath(path(it, false), Color(0xFFB45309), style = Stroke(2.6f * dp, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * dp, 6 * dp)))) } // as a path: older Android draws a dashed line solid
            fr.way?.let { val p = path(it, false); drawPath(p, Color.White, style = Stroke(9 * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)); drawPath(p, if (fr.walk) Color(0xFFD97706) else Color(0xFF0F766E), style = Stroke(5.5f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = if (fr.walk) PathEffect.dashPathEffect(floatArrayOf(1f, 9 * dp)) else null)) }
            drawIntoCanvas { cv -> for (up in listOf(false, true)) for (i in fr.pins.indices.reversed()) { val p = fr.pins[i]; if (p.on == up) cv.nativeCanvas.drawBitmap(p.bmp, p.x - p.bmp.width / 2f, p.y - if (p.round) p.bmp.height / 2f else p.bmp.height - 5 * dp, null) } }
            fr.me?.let { drawCircle(Color(0x380EA5A0), 16 * dp, it); drawCircle(Color.White, 10 * dp, it); drawCircle(Color(0xFF0EA5A0), 7 * dp, it) }
        }
        m.edge?.let { e -> m.centre?.let { c -> // how far the rings are
            listOf(1f to s.r, .5f to s.r / 2).forEach { (f, r) -> val x = c.x + (e[24 * 2] - c.x) * f; val y = c.y + (e[24 * 2 + 1] - c.y) * f; if (f == 1f || abs(e[24 * 2 + 1] - c.y) > with(d) { 130.dp.toPx() }) Box(Modifier.offset { IntOffset(x.roundToInt() - 40.dp.roundToPx(), y.roundToInt() - 10.dp.roundToPx()) }.width(80.dp), contentAlignment = Alignment.Center) { Text(Near703.rad(r), fontSize = 10.5.sp, lineHeight = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Forest, modifier = Modifier.background(Color(0xE0FFFFFF), CircleShape).padding(horizontal = 7.dp, vertical = 3.dp)) } }
        } }
        m.centre?.let { c ->
            Box(Modifier.offset { IntOffset(c.x.roundToInt() - 38.dp.roundToPx(), c.y.roundToInt() - 38.dp.roundToPx()) }.size(76.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) { val f = (phase * 2.4f) % 1f; drawCircle(Brush.radialGradient(listOf(Color(0x9010B981), Color(0x0010B981))), size.minDimension / 2); if (!still) drawCircle(Color(0xFF10B981).copy(alpha = .5f * (1 - f)), 27.dp.toPx() * (1f + f * .4f)) }
                Box(Modifier.size(52.dp).shadow(5.dp, CircleShape).background(Color.White, CircleShape).border(3.dp, Color(0x4815B21C), CircleShape).clip(CircleShape).clickable(onClickLabel = "Show the property") { onHome() }, contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ls_logo), if (s.data?.area == true) "The area of this property" else "This property", Modifier.size(34.dp)) }
            }
        }
    }
}

/** For the picture tests only: plain paper instead of streets, because the map engine cannot run there. Everything over the map is the real thing. */
@Composable
private fun Stage703(s: Near703State, m: Map703) {
    val den = LocalDensity.current.density; var box by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(box, s.data, s.r, s.kind, s.sel, s.cmp, s.route) { val h = s.data?.home; if (h != null && box.width > 0) { m.density = den; val c = Near703.aim(Near703.ring(h.lat, h.lng, s.r * 1.02, 16), box.width, box.height, m.pad(), den, 17.5); m.place(box, 46f) { Near703.project(it, c, box.width, box.height, den) } } }
    Canvas(Modifier.fillMaxSize().onSizeChanged { box = it }) { for (i in -8..24) { drawLine(Color.White, Offset(i * 90 * den, 0f), Offset(i * 90 * den + 60 * den, size.height), 7 * den); drawLine(Color.White, Offset(0f, i * 80 * den), Offset(size.width, i * 80 * den + 30 * den), 7 * den) } }
}

// ---------------------------------------------------------------- the panel: the same words as the website
@Composable private fun Chip703(text: String, on: Boolean = false, solid: Boolean = false, modifier: Modifier = Modifier, icon: ImageVector? = null, tap: () -> Unit) {
    val shape = CircleShape; val fg = if (solid) Color.White else if (on) Color(0xFF7C2D12) else Brand.Primary
    Row(modifier.heightIn(min = 46.dp).clip(shape).then(if (solid) Modifier.background(Brand.Cta) else Modifier.background(if (on) Brand.WarnSoft else Color.White).border(1.dp, if (on) Color(0xFFD97706) else Brand.Line, shape)).clickable(onClick = tap).semantics { if (on) selected = true }.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        if (icon != null) Icon(icon, null, Modifier.size(18.dp), tint = fg); Text(text, color = fg, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
    }
}
@Composable private fun Kind703Icon(k: Kind703, size: Int = 38) { val p = remember(k.k) { Near703.icon(k.k) }; Canvas(Modifier.size(size.dp).clip(RoundedCornerShape((size * .32f).dp)).background(k.color)) { val u = this.size.width / 24f * .56f; translate(center.x - 12 * u, center.y - 12 * u) { drawIntoCanvas { c -> c.nativeCanvas.scale(u, u); c.nativeCanvas.drawPath(p, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE }) } } } }

@Composable private fun Card703(s: Near703State, k: Kind703, modifier: Modifier, tap: () -> Unit) {
    val l = s.inside.filter { it.k == k.k }; val shape = RoundedCornerShape(18.dp); val n = l.firstOrNull()
    Column(modifier.clip(shape).background(Brand.Bg).border(1.dp, Brand.Line, shape).clickable(enabled = n != null, onClickLabel = "Show " + k.label, onClick = tap).padding(11.dp).alpha(if (n == null) .6f else 1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Kind703Icon(k); Text("${l.size}" + if (n != null && s.data?.more(k.k) == true) "+" else "", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink, modifier = Modifier.weight(1f)); if (n != null) Icon(Icons.Outlined.ChevronRight, null, Modifier.size(20.dp), tint = Brand.Muted) }
        Text(k.label, fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp, color = Brand.Ink)
        Text(if (n == null) "None mapped" else "Nearest: ${n.name}, ${s.about(n.m)}", fontSize = 11.5.sp, lineHeight = 15.sp, color = Brand.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}
private fun kinds(s: Near703State) = s.data?.kinds.orEmpty().sortedBy { k -> if (s.inside.any { it.k == k.k }) 0 else 1 }

@Composable private fun Row703(s: Near703State, p: Spot703, tap: () -> Unit) {
    val k = s.data?.kind(p.k) ?: return; val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(Brand.Bg).clickable(onClickLabel = "Open", onClick = tap).padding(horizontal = 11.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Kind703Icon(k, 36); Column(Modifier.weight(1f)) { Text(p.name, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text(listOf(p.sub.ifEmpty { if (p.named) k.label else "No name on the map" }, p.addr).filter { it.isNotEmpty() }.joinToString(" \u00b7 "), fontSize = 12.sp, lineHeight = 15.sp, color = Brand.Muted) }
        Text(s.about(p.m), fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Primary)
    }
}
@Composable private fun Fact703(a: String, b: String, c: String = "") = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg).padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text(a, fontSize = 13.sp, color = Brand.Muted, modifier = Modifier.weight(1f)); Text(b + if (c.isEmpty()) "" else " \u00b7 $c", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink) }
@Composable private fun Info703(a: String, b: String, tap: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth().then(if (tap != null) Modifier.heightIn(min = 44.dp).clickable(onClick = tap) else Modifier).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Text(a, fontSize = 13.sp, color = Brand.Muted, modifier = Modifier.width(84.dp)); Text(b, fontSize = 13.sp, lineHeight = 18.sp, color = if (tap != null) Brand.Primary else Brand.Ink, fontWeight = if (tap != null) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f)) }
private fun leg(l: Legs703?, x: Leg703?, miles: Boolean): Pair<String, String> = if (l == null) Pair("\u2026", "") else if (x == null) Pair("Not available now", "") else Pair(Near703.dist(x.m, miles), Near703.mins(x.s))

/** One line that says where the page is; it is also what the closed sheet shows. */
internal fun line703(s: Near703State): String { val d = s.data; val all = s.inside
    return if (d == null || (all.isEmpty() && s.trouble == "reading")) "Reading the map\u2026" else if (all.isEmpty() && s.trouble == "offline") "Not loaded" else if (all.isEmpty() && s.trouble == "down") "No answer yet"
    else when (s.view) { "list" -> "${s.shown.size}" + (if (d.more(s.kind.orEmpty())) "+" else "") + " \u00b7 " + d.kind(s.kind.orEmpty()).label; "here" -> "${s.here.size} places at this spot"; "place" -> s.spot(s.sel)?.let { it.name + " \u00b7 " + s.about(it.m) } ?: ""; "cmp" -> "Comparing ${s.cmp.size}"
        else -> if (all.isEmpty()) "No places mapped within ${Near703.rad(s.r)}" else "${all.size}" + (if (d.kinds.any { d.more(it.k) }) "+" else "") + " places within ${Near703.rad(s.r)} \u00b7 nearest ${s.about(all[0].m)}" } }

private fun LazyListScope.panel703(s: Near703State, act: (String, String) -> Unit) {
    val d = s.data; val all = s.inside
    val head: (String) -> Unit = { t -> item("head") { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.size(46.dp).clip(CircleShape).border(1.dp, Brand.Line, CircleShape).clickable { act("back", "") }, contentAlignment = Alignment.Center) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to the categories", Modifier.size(21.dp), tint = Brand.Primary) }; Text(t, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f).semantics { heading() }) } } }
    if (all.isEmpty() && (d == null || s.trouble.isNotEmpty())) { item("wait") { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Bg).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(when (s.trouble) { "offline" -> "Nearby places could not be loaded. Check your connection."; "down" -> "The map service did not answer for ${Near703.rad(s.r)}. It is asked again by itself."; else -> "Reading the map within ${Near703.rad(s.r)} of this property. " + if (s.r > 2000) "A wide area can take up to a minute the first time." else "The first time takes a few seconds." }, fontSize = 13.5.sp, lineHeight = 19.sp, color = Brand.Muted)
        if (s.trouble == "offline" || s.trouble == "down") Chip703("Try again", solid = true) { act("again", "") } else LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand.Primary, trackColor = Brand.Line) } }; return }
    if (d == null) return
    if (d.saved || (s.trouble == "offline" && all.isNotEmpty())) item("off") { Text("No connection. These are the places read on ${Near703.day(d.checked)}.", fontSize = 12.5.sp, color = Brand.Warn, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.WarnSoft).padding(10.dp)) }
    val sel = s.spot(s.sel)
    when {
        s.view == "list" && s.kind != null -> { val l = s.shown; val f = s.find.trim(); val v = if (f.isEmpty()) l else l.filter { (it.name + " " + it.sub + " " + it.addr).contains(f, true) }; head(d.kind(s.kind!!).label)
            if (l.size > 10) item("find") { OutlinedTextField(s.find, { s.find = it }, Modifier.fillMaxWidth(), placeholder = { Text("Find in this list") }, singleLine = true, shape = RoundedCornerShape(14.dp), leadingIcon = { Icon(Icons.Outlined.Search, null) }) }
            items(v, key = { it.id }) { p -> Row703(s, p) { act("pick", p.id) } }; if (v.isEmpty()) item("none") { Text("Nothing in this list has that name.", fontSize = 13.sp, color = Brand.Muted) } }
        s.view == "here" -> { head("Places at this spot"); items(s.here.mapNotNull { s.spot(it) }, key = { it.id }) { p -> Row703(s, p) { act("pick", p.id) } } }
        s.view == "place" && sel != null -> { val l = s.legs[sel.id]; val k = d.kind(sel.k); head(sel.name)
            item("tag") { Text("From OpenStreetMap \u00b7 not checked by us", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7C2D12), modifier = Modifier.clip(CircleShape).background(Color(0xFFFFF7ED)).border(1.dp, Color(0xFFFDBA74), CircleShape).padding(horizontal = 11.dp, vertical = 5.dp)) }
            item("facts") { Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Fact703("Straight line", s.about(sel.m)); leg(l, l?.walk, d.miles).let { Fact703("Walking", it.first, it.second) }; leg(l, l?.drive, d.miles).let { Fact703("Driving", it.first, it.second) } } }
            item("do") { @OptIn(ExperimentalLayoutApi::class) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Chip703("Directions", solid = true, icon = Icons.Outlined.Directions) { act("go", sel.id) }
                if ((l?.walk?.line?.size ?: 0) > 1) Chip703("Show walk", s.route?.way == "walk") { act("way", "walk") }; if ((l?.drive?.line?.size ?: 0) > 1) Chip703("Show drive", s.route?.way == "drive") { act("way", "drive") }; Chip703(if (sel.id in s.cmp) "In comparison" else "Compare", sel.id in s.cmp) { act("cmp", sel.id) } } }
            item("info") { Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Info703("Type", k.label + if (sel.sub.isEmpty()) "" else " \u00b7 " + sel.sub); Info703("Address", sel.addr.ifEmpty { "Not on the map" }); Info703("Hours", if (sel.hours.isEmpty()) "Not known" else sel.hours + " (as mapped, please confirm)"); Info703("Phone", sel.phone.ifEmpty { "Not known" }, if (sel.phone.isEmpty()) null else ({ act("call", sel.phone) })); if (sel.web.isNotEmpty()) Info703("Website", sel.web.replace(Regex("^https?://(www\\.)?"), "").trimEnd('/'), { act("web", sel.web) }); if (sel.by.isNotEmpty()) Info703("Run by", sel.by); Info703("Position", "%.5f, %.5f".format(java.util.Locale.ENGLISH, sel.lat, sel.lng)) } }
            if (l != null && (l.walk != null || l.drive != null)) item("from") { Text("Walking and driving start " + (if (d.area) "from the middle of the area shown, not from the home" else "at the property") + ". " + if (l.drive?.traffic == true) "Driving time includes traffic now." else "Times do not include traffic.", fontSize = 12.sp, lineHeight = 16.sp, color = Brand.Muted) } }
        s.view == "cmp" -> { head("Compare places"); val z = s.cmp.mapNotNull { s.spot(it) }.sortedBy { it.m }; if (z.size < 2) item("few") { Text("Open a place and press Compare to add it. You can compare up to four.", fontSize = 13.sp, color = Brand.Muted) }
            items(z, key = { it.id }) { p -> val l = s.legs[p.id]; val best = z.size > 1 && p.id == z[0].id; val shape = RoundedCornerShape(16.dp)
                Column(Modifier.fillMaxWidth().clip(shape).border(if (best) 2.dp else 1.dp, if (best) Brand.Primary else Brand.Line, shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Kind703Icon(d.kind(p.k), 34); Column(Modifier.weight(1f)) { Text(p.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink); if (best) Text("Closest", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) }; IconButton({ act("cmp", p.id) }) { Icon(Icons.Outlined.Close, "Remove ${p.name}", tint = Brand.Muted) } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(Triple("Straight line", s.about(p.m), ""), leg(l, l?.walk, d.miles).let { Triple("Walking", it.first, it.second) }, leg(l, l?.drive, d.miles).let { Triple("Driving", it.first, it.second) }).forEach { (a, b, c) -> Column(Modifier.weight(1f)) { Text(a, fontSize = 11.5.sp, color = Brand.Muted); Text(b, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink); if (c.isNotEmpty()) Text(c, fontSize = 12.sp, color = Brand.Muted) } } } } } }
        else -> { item("sum") { Row(verticalAlignment = Alignment.CenterVertically) { Text("Around this property", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f).semantics { heading() }); Text("within " + Near703.rad(s.r), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) } }
            if (all.isEmpty()) item("no") { Text("Nothing is mapped within ${Near703.rad(s.r)} yet. Try a wider distance.", fontSize = 13.5.sp, color = Brand.Muted) }
            items(kinds(s).chunked(2), key = { it[0].k }) { p -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { p.forEach { k -> Card703(s, k, Modifier.weight(1f).fillMaxHeight()) { act("kind", k.k) } }; if (p.size == 1) Spacer(Modifier.weight(1f)) } } }
    }
    if (s.cmp.isNotEmpty() && s.view != "cmp") item("bar") { Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) { Text("${s.cmp.size} to compare", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Forest, modifier = Modifier.weight(1f)); Chip703(if (s.cmp.size < 2) "Pick one more" else "Compare", solid = true) { act(if (s.cmp.size < 2) "more" else "compare", "") } } }
    item("foot") { Foot703(s) }
}
@Composable private fun Foot703(s: Near703State) { val d = s.data ?: return; val now = if (s.mode == "3d") d.three?.str("by") else d.map?.optJSONObject(if (s.mode == "sat") "sat" else "road")?.str("by")
    Text((d.home?.note?.plus(" ") ?: "") + "Distances are in a straight line unless they say walking or driving. " + (if (d.checked.isEmpty()) "" else "Places read from the map on ${Near703.day(d.checked)}" + (if (d.old) "; a newer reading is on its way" else "") + ". ") + "Places \u00a9 OpenStreetMap contributors, not checked by Landlordspaces. A place that is not on the map yet is not listed." + (if (now.isNullOrEmpty()) "" else " Map: $now."), fontSize = 11.5.sp, lineHeight = 16.sp, color = Brand.Muted) }

// ---------------------------------------------------------------- what is on the map: view, distance, zoom
@Composable internal fun Modes703(s: Near703State, m: Map703, modifier: Modifier = Modifier) { val ctx = LocalContext.current; val three = s.data?.three != null && !Map703.lowRam(ctx)
    Row(modifier.shadow(5.dp, RoundedCornerShape(16.dp)).background(Color.White, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) { listOfNotNull("map" to "Map", "sat" to "Satellite", if (three) "3d" to "3D" else null).forEach { (k, t) -> val on = s.mode == k; Box(Modifier.heightIn(min = 46.dp).then(if (on) Modifier.background(Brand.Cta) else Modifier).clickable(enabled = s.data?.map != null) { if (!on) { s.mode = k; m.dress(k) } }.semantics { selected = on }.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Brand.Ink) } } } }
@Composable internal fun Radii703(s: Near703State, modifier: Modifier = Modifier, side: Boolean, tap: (Int) -> Unit) { val shape = RoundedCornerShape(16.dp)
    val one: @Composable (Int, Modifier) -> Unit = { r, w -> val on = s.r == r; Box(w.heightIn(min = if (side) 44.dp else 46.dp).then(if (on) Modifier.background(Brand.Cta) else Modifier).clickable(onClickLabel = "Search within " + Near703.rad(r)) { tap(r) }.semantics { selected = on; contentDescription = "Within " + Near703.rad(r) }, contentAlignment = Alignment.Center) { Text(Near703.rad(r), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Brand.Ink, maxLines = 1) } }
    if (side) Column(modifier.shadow(5.dp, shape).background(Color.White, shape).clip(shape).width(62.dp)) { Near703.RADII.reversed().forEach { one(it, Modifier.fillMaxWidth()) } } else Row(modifier.fillMaxWidth().clip(shape).background(Brand.Bg).border(1.dp, Brand.Line, shape)) { Near703.RADII.forEach { one(it, Modifier.weight(1f)) } } }
@Composable private fun Tool703(icon: ImageVector, label: String, turn: Float = 0f, tap: () -> Unit) = Box(Modifier.size(48.dp).clickable(onClick = tap), contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(22.dp).rotate(turn), tint = Brand.Ink) }
@Composable private fun Preview703(s: Near703State, modifier: Modifier, close: () -> Unit) { val shape = RoundedCornerShape(18.dp)
    Column(modifier.width(236.dp).shadow(10.dp, shape).background(Color.White, shape).clip(shape)) { Box { if (s.cover.isNotEmpty()) AsyncImage(s.cover, null, Modifier.fillMaxWidth().height(112.dp).background(Brand.Line), contentScale = ContentScale.Crop); Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(40.dp).clip(CircleShape).background(Color(0xEEFFFFFF)).clickable { close() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Close", Modifier.size(19.dp), tint = Brand.Ink) } }
        Column(Modifier.padding(12.dp).padding(end = if (s.cover.isEmpty()) 34.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(s.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, color = Brand.Ink); Text(s.price, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Brand.Primary); Text(s.areaName, fontSize = 12.sp, color = Brand.Muted); s.data?.home?.let { Text(it.note, fontSize = 11.5.sp, lineHeight = 15.sp, color = Brand.Muted) } } } }

/** The big map: full width with a sheet that has three heights on a phone; map and list side by side on a tablet or an open foldable. */
@Composable
internal fun NearMapScreen(net: Net703?, key: String, hinge: Hinge?, directions: (MapTarget) -> Unit, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val s = remember(key) { Near703.state(key) }; val m = remember(key) { Map703(s, false) }; val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val den = LocalDensity.current; val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var card by remember { mutableStateOf(false) }; var why by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var toast by remember { mutableStateOf("") }; val list = rememberLazyListState()
    if (net != null) LaunchedEffect(s, s.r, s.ask) { s.load(net) { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) } }
    LaunchedEffect(s.view, s.sel, s.kind) { list.scrollToItem(0) }
    LaunchedEffect(s.view, s.sel, s.cmp) { if (net != null) { if (s.view == "place") s.sel?.let { s.travel(net, it) }; if (s.view == "cmp") s.cmp.forEach { s.travel(net, it) } } }
    LaunchedEffect(toast) { if (toast.isNotEmpty()) { delay(4500); toast = "" } }
    BackHandler { if (card) card = false else if (!s.back()) onBack() else if (s.view == "home") m.fit() }
    fun look(id: String) { val p = s.spot(id) ?: return; m.see(listOf(Pair(p.lat, p.lng))) }
    val act: (String, String) -> Unit = { a, x -> when (a) {
        "back" -> { s.back(); if (s.view == "home") m.fit() }; "kind" -> { s.open(x); m.fit() }; "pick" -> { s.pick(x); scope.launch { delay(60); look(x) } }; "again" -> s.ask++
        "cmp" -> if (!s.compare(x)) toast = "You can compare up to four places."; "more" -> { s.view = if (s.kind != null) "list" else "home"; s.sel = null }; "compare" -> { s.view = "cmp"; s.sel = null; s.route = null; m.see(s.cmp.mapNotNull { s.spot(it) }.map { Pair(it.lat, it.lng) }) }
        "way" -> { s.way(x); s.route?.let { m.see(it.line) } }; "go" -> s.spot(x)?.let { directions(MapTarget(it.name, it.addr.ifEmpty { s.data?.kind(it.k)?.label.orEmpty() }, s.areaName, "", it.lat, it.lng)) }
        "call" -> try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + x.filter { it.isDigit() || it == '+' }))) } catch (e: Exception) { toast = "This device cannot make calls." }; "web" -> try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(x))) } catch (e: Exception) { toast = "The page could not be opened." } } }
    m.tapMap = { card = false }; m.tap = { g -> card = false; if (g.all.size == 1) act("pick", g.all[0].id) else { val a = g.all; val apart = a.maxOf { it.lat } - a.minOf { it.lat } > 1e-4 || a.maxOf { it.lng } - a.minOf { it.lng } > 1e-4; if (m.zoom < 17 && apart) m.see(a.map { Pair(it.lat, it.lng) }, false) else s.group(a) } }
    // the phone's own position: only after a tap, with the reason first, never in the background
    fun mine() { if (busy) return; busy = true; locate(ctx) { f -> busy = false; val p = f.point; if (p != null) { s.me = p; m.see(listOf(p)) } else toast = f.error } }
    val permit = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) mine() else toast = "Location was not allowed. The map works without it." }
    if (why) GlassAction("Show where you are?", "Landlordspaces uses your location only to show your position on this map. It is not saved or shared. The map works without it.", "Allow", { why = false; permit.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }, { why = false }, icon = Gi.LocationOn, cancel = "Not now", onCancel = { why = false })

    val stage: @Composable BoxScope.(Boolean) -> Unit = { wide ->
        NearMap703(s, m, Modifier.fillMaxSize()) { card = !card }
        Modes703(s, m, Modifier.align(Alignment.TopStart).padding(10.dp)); Radii703(s, Modifier.align(Alignment.TopStart).padding(start = 10.dp, top = 68.dp), true) { s.choose(it); m.fit() }
        Column(Modifier.align(Alignment.TopEnd).padding(10.dp).shadow(5.dp, RoundedCornerShape(16.dp)).background(Color.White, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp))) { Tool703(Icons.Outlined.Add, "Zoom in") { m.zoom(1.0) }; Tool703(Icons.Outlined.Remove, "Zoom out") { m.zoom(-1.0) }; Tool703(Icons.Outlined.Home, "Back to the property") { m.fit() }; Tool703(Icons.Outlined.MyLocation, "Show my position") { if (hasLocation(ctx)) mine() else why = true }; if (abs(m.bearing) > 1 || m.tilted) Tool703(Icons.Outlined.Navigation, "Turn the map to north", -m.bearing) { m.north() } }
        val t = toast.ifEmpty { if (busy) "Finding your position\u2026" else m.note }; if (t.isNotEmpty()) Text(t, color = Color.White, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.TopCenter).padding(start = 82.dp, end = 68.dp, top = 74.dp).background(Color(0xF00B3B38), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 9.dp))
        if (card) m.centre?.let { c -> BoxWithConstraints(Modifier.fillMaxSize()) { val x = with(den) { c.x.toDp() } - 118.dp; val y = with(den) { c.y.toDp() } + 36.dp; Preview703(s, Modifier.offset(x.coerceIn(8.dp, (maxWidth - 244.dp).coerceAtLeast(8.dp)), y.coerceIn(8.dp, (maxHeight - 250.dp).coerceAtLeast(8.dp)))) { card = false } } }
    }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        TopBar("Nearby infrastructure", { if (card) card = false else onBack() }) { Image(painterResource(R.drawable.ls_logo), null, Modifier.padding(end = 14.dp).size(28.dp)) }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val shape = "${maxWidth.value.toInt()}x${maxHeight.value.toInt()}"; LaunchedEffect(shape) { val was = s.shape; s.shape = shape; if (was.isNotEmpty() && was != shape) { delay(350); s.spot(s.sel)?.let { m.see(listOf(Pair(it.lat, it.lng))) } ?: m.fit() } } // turned, unfolded or resized: the circle finds its place again
            val wide = maxWidth >= 600.dp || hinge != null; val part = (1f - 310f / maxWidth.value).coerceIn(.5f, .68f); val h = with(den) { maxHeight.toPx() }; fun px(v: Int) = with(den) { v.dp.roundToPx() }
            if (m.broken) Column(Modifier.fillMaxSize().padding(16.dp)) { Text("This phone cannot draw the map. The places are listed here.", fontSize = 13.sp, color = Brand.Muted); LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { panel703(s, act) } }
            else if (wide) {
                m.pad = { intArrayOf(px(84), px(70), px(70), px(30)) }
                TwoPane(hinge, part, Modifier, start = { stage(true) }, end = { LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), state = list, contentPadding = PaddingValues(end = 14.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) { item("line") { Text(line703(s), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) }; panel703(s, act) } })
            } else {
                val low = with(den) { 74.dp.toPx() } + WindowInsets.navigationBars.getBottom(den); val stops = listOf(low, h * .46f, h - with(den) { 64.dp.toPx() }).let { a -> listOf(a[0], a[1].coerceAtLeast(a[0] + 1), a[2].coerceAtLeast(a[1] + 2)) }
                // one height, moved either by the finger (held) or by the page, never by both
                var y by remember { mutableFloatStateOf(stops[s.sheet]) }; var held by remember { mutableStateOf(false) }; var turn by remember { mutableIntStateOf(0) }
                LaunchedEffect(s.sheet, h, low, held, turn) { if (!held && abs(y - stops[s.sheet]) > .5f) animate(y, stops[s.sheet], animationSpec = tween(240)) { v, _ -> y = v } }
                m.pad = { intArrayOf(px(84), px(70), px(70), px(26) + stops[minOf(1, s.sheet)].roundToInt()) }
                fun settle(v: Float) { val aim = y - v * .16f; val near = stops.indices.minByOrNull { abs(stops[it] - aim) } ?: 1 // where the hand was heading: a flick is one step, a long push goes all the way
                    s.sheet = if (v < -900) maxOf(near, stops.indexOfFirst { it > y + 1 }.let { if (it < 0) 2 else it }) else if (v > 900) minOf(near, stops.indexOfLast { it < y - 1 }.coerceAtLeast(0)) else near; held = false; turn++ }
                val nest = remember(h, low) { object : NestedScrollConnection { // the list pulls the sheet up first and pushes it down when it is at its top
                    fun by(d: Float): Offset { val to = (y - d).coerceIn(stops[0], stops[2]); val used = y - to; if (used != 0f) { held = true; y = to }; return Offset(0f, used) }
                    override fun onPreScroll(a: Offset, source: NestedScrollSource): Offset = if (a.y < 0 && y < stops[2] && source == NestedScrollSource.UserInput) by(a.y) else Offset.Zero
                    override fun onPostScroll(c: Offset, a: Offset, source: NestedScrollSource): Offset = if (a.y > 0 && source == NestedScrollSource.UserInput) by(a.y) else Offset.Zero
                    override suspend fun onPreFling(v: Velocity): Velocity { if (held) { settle(v.y); return v }; return Velocity.Zero } } }
                stage(false)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(with(den) { y.toDp() }).shadow(14.dp, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(Color.White, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).nestedScroll(nest)) {
                    Column(Modifier.fillMaxWidth().draggable(rememberDraggableState { dy -> y = (y - dy).coerceIn(stops[0], stops[2]) }, Orientation.Vertical, onDragStarted = { held = true }, onDragStopped = { v -> settle(v) }).clickable(onClickLabel = if (s.sheet == 2) "Make the list smaller" else "Make the list bigger") { s.sheet = when (s.sheet) { 0 -> 1; 1 -> 2; else -> 0 } }.semantics { stateDescription = listOf("Closed", "Half open", "Open")[s.sheet] }.heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(9.dp)) { Box(Modifier.size(46.dp, 5.dp).background(Color(0xFFCBD5D5), CircleShape)); Text(line703(s), fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 24.dp + with(den) { WindowInsets.navigationBars.getBottom(den).toDp() }), verticalArrangement = Arrangement.spacedBy(9.dp)) { panel703(s, act) }
                }
            }
        }
    }
}

/** The section on the property page: a real map with the same places, the distance, the ten categories, and the way into the big map. */
@Composable
internal fun NearSection703(repo: Repo?, key: String, target: MapTarget, price: String, net: Net703? = remember(repo) { repo?.let { Net703(it) } }) {
    val s = remember(key) { Near703.state(key) }; s.title = target.title; s.cover = target.cover; s.price = price; s.areaName = target.area
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; val m = remember(key) { Map703(s, true) }; val den = LocalDensity.current
    if (net != null) LaunchedEffect(s, s.r, s.ask) { s.load(net) { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) } }
    if ((s.missing || m.broken) && repo != null) { NearbyPanel(repo, key); return } // a website without the new map, or a phone that cannot draw it
    fun big() { if (s.sheet == 0) s.sheet = 1; s.camera = null; Nav621.open(NearMapRoute(key)) }
    m.pad = { with(den) { intArrayOf(26.dp.roundToPx(), 26.dp.roundToPx(), 26.dp.roundToPx(), 26.dp.roundToPx()) } }
    m.tap = { g -> if (g.all.size == 1) s.pick(g.all[0].id) else s.back(); big() }
    LaunchedEffect(s.r, m.ready) { if (m.ready) m.fit(false) }
    SolidPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Place, null, Modifier.size(21.dp), tint = Brand.Primary); Text("Nearby infrastructure", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink, modifier = Modifier.weight(1f).semantics { heading() }) }
        Text("Schools, hospitals, markets, banks and more around this property.", fontSize = 12.5.sp, lineHeight = 17.sp, color = Brand.Muted)
        Box(Modifier.fillMaxWidth().height(300.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xFFE9EFEE))) {
            if (s.data?.home != null && s.data?.map != null) { NearMap703(s, m, Modifier.fillMaxSize()) { big() }
                Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(48.dp).shadow(5.dp, RoundedCornerShape(16.dp)).background(Brand.Cta, RoundedCornerShape(16.dp)).clip(RoundedCornerShape(16.dp)).clickable { big() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Fullscreen, "Open the big map", Modifier.size(26.dp), tint = Color.White) }
                if (m.note.isNotEmpty()) Text(m.note, color = Color.White, fontSize = 12.5.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).background(Color(0xF00B3B38), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 7.dp)) }
            else Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { if (s.trouble == "offline") { Text("The map could not be loaded. Check your connection.", fontSize = 13.sp, color = Brand.Muted); Chip703("Try again", solid = true) { s.ask++ } } else { CircularProgressIndicator(color = Brand.Primary); Text("Opening the map\u2026", fontSize = 13.sp, color = Brand.Muted) } }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { Modes703(s, m) }
        Radii703(s, side = false) { s.choose(it) }
        Text(line703(s), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary)
        val all = kinds(s); BoxWithConstraints { val n = if (maxWidth >= 560.dp) 3 else 2; Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { all.chunked(n).forEach { p -> Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) { p.forEach { k -> Card703(s, k, Modifier.weight(1f).fillMaxHeight()) { s.open(k.k); big() } }; repeat(n - p.size) { Spacer(Modifier.weight(1f)) } } } } }
        PrimaryButton("Open the big map", { big() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Map)
        Foot703(s)
    }
}
