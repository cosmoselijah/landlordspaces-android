package com.landlordspaces.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.PathParser
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

// v3.38.0: the neighbourhood map. What it knows comes from /listings/:key/neighbourhood, the same service the website asks, so both always show the
// same places, distances, categories and dates. Nothing is worked out here except which places fall inside the chosen distance.

class Kind703(val k: String, val label: String, val argb: Int) { val color get() = Color(argb) }
class Spot703(val id: String, val k: String, val name: String, val named: Boolean, val sub: String, val lat: Double, val lng: Double, val m: Int, val addr: String, val phone: String, val web: String, val hours: String, val by: String)
class Home703(val lat: Double, val lng: Double, val kind: String, val blur: Int, val note: String)
class Leg703(val m: Int, val s: Int, val line: List<Pair<Double, Double>>, val traffic: Boolean)
class Legs703(val walk: Leg703?, val drive: Leg703?, val failed: Boolean = false)
class Route703(val id: String, val way: String, val line: List<Pair<Double, Double>>)

class Answer703(val raw: JSONObject, val saved: Boolean = false) {
    val state = raw.str("state"); val covers = raw.optInt("covers", 2000); val miles = raw.str("units") == "mi"; val again = raw.optInt("again", 4).coerceIn(2, 60)
    val checked = raw.str("checked"); val old = raw.optBoolean("old"); val credit = raw.str("credit")
    val kinds = raw.optJSONArray("kinds").objects().map { Kind703(it.str("k"), it.str("label"), argb(it.str("color"))) }
    val home = raw.optJSONObject("place")?.takeIf { okPoint(it.optDouble("lat"), it.optDouble("lng")) }?.let { Home703(it.getDouble("lat"), it.getDouble("lng"), it.str("kind"), it.optInt("blur"), it.str("note")) }
    val area get() = home != null && home.kind != "pin"
    val spots = raw.optJSONArray("items").objects().filter { okPoint(it.optDouble("la"), it.optDouble("lo")) }.map { Spot703(it.str("id"), it.str("k"), it.str("n"), it.optBoolean("named"), it.str("s"), it.getDouble("la"), it.getDouble("lo"), it.optInt("m"), it.str("a"), it.str("p"), it.str("w"), it.str("h"), it.str("o")) }.distinctBy { it.id }
    private val more = raw.optJSONObject("more")
    fun more(k: String) = more?.optBoolean(k) == true
    fun kind(k: String) = kinds.firstOrNull { it.k == k } ?: Kind703(k, "", 0xFF0F766E.toInt())
    val map: JSONObject? = raw.optJSONObject("map")
    val three: JSONObject? = map?.optJSONObject("three")

    companion object {
        fun okPoint(a: Double, b: Double) = !a.isNaN() && !b.isNaN() && a in -90.0..90.0 && b in -180.0..180.0 && !(a == 0.0 && b == 0.0)
        fun argb(hex: String): Int = try { android.graphics.Color.parseColor(hex) } catch (e: Exception) { 0xFF0F766E.toInt() }
    }
}

/** A numbered circle or one pin: places that would lie on top of each other on this screen. */
class Dot703(val x: Float, val y: Float, val all: MutableList<Spot703>, val alone: Boolean)

object Near703 {
    val RADII = listOf(500, 1000, 2000, 5000, 10000)
    /** The chosen distance is remembered while the app is open, for every property. */
    var radius = 2000
    /** Tests draw the page without the map engine and without endless movement. */
    var testing = false

    private val store = object : LinkedHashMap<String, Near703State>(8, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Near703State>?) = size > 4 }
    /** The same page state after a turn of the phone, after directions, and between the property page and the full map. */
    fun state(key: String): Near703State = store.getOrPut(key) { Near703State(key) }
    fun forget() = store.clear()

    fun rad(m: Int) = if (m < 1000) "$m m" else "${m / 1000} km"
    fun dist(m: Int, miles: Boolean): String {
        if (miles) { val x = m / 1609.344; return if (x < 0.19) "${maxOf(10, (m * 3.28084 / 10).roundToInt() * 10)} ft" else (if (x < 10) one(x) else x.roundToInt().toString()) + " mi" }
        return if (m < 995) "${maxOf(10, (m / 10.0).roundToInt() * 10)} m" else (if (m < 9950) one(m / 1000.0) else (m / 1000.0).roundToInt().toString()) + " km"
    }
    private fun one(x: Double) = java.math.BigDecimal(x).setScale(1, java.math.RoundingMode.HALF_UP).toPlainString()
    fun mins(s: Int): String { val m = maxOf(1, (s / 60.0).roundToInt()); return if (m < 60) "$m min" else "${m / 60} h" + (if (m % 60 > 0) " ${m % 60} min" else "") }
    fun day(iso: String): String = try { java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH)) } catch (e: Exception) { iso }

    /** Google's packed line format, which both route services use. */
    fun unpack(s: String): List<Pair<Double, Double>> {
        val out = mutableListOf<Pair<Double, Double>>(); var i = 0; var a = 0; var o = 0
        while (i < s.length) for (k in 0..1) { var r = 0; var sh = 0; var b: Int; do { if (i >= s.length) return out; b = s[i++].code - 63; r = r or ((b and 31) shl sh); sh += 5 } while (b >= 32); val d = if (r and 1 != 0) (r shr 1).inv() else r shr 1; if (k == 0) a += d else { o += d; out += Pair(a / 1e5, o / 1e5) } }
        return out
    }
    fun legs(d: JSONObject): Legs703 {
        fun one(k: String): Leg703? = d.optJSONObject(k)?.let { Leg703(it.optInt("m"), it.optInt("s"), unpack(it.str("line")), it.optBoolean("traffic")) }
        return Legs703(one("walk"), one("drive"))
    }

    /** The same grouping as the website: nearest first; a place joins the first group it would touch. Only what is on the screen is grouped. */
    fun group(spots: List<Spot703>, near: Float, w: Float, h: Float, alone: Set<String>, at: (Spot703) -> Pair<Float, Float>): List<Dot703> {
        val grid = HashMap<Long, MutableList<Dot703>>(); val out = mutableListOf<Dot703>(); fun key(a: Int, b: Int) = a.toLong() shl 32 xor (b.toLong() and 0xffffffffL)
        for (p in spots) {
            val (x, y) = at(p); if (x < -near || y < -near || x > w + near || y > h + near) continue
            val gx = floor(x / near).toInt(); val gy = floor(y / near).toInt(); var hit: Dot703? = null
            if (p.id !in alone) search@ for (a in -1..1) for (b in -1..1) for (d in grid[key(gx + a, gy + b)].orEmpty()) if (hypot(d.x - x, d.y - y) < near) { hit = d; break@search }
            if (hit != null) { hit.all += p; continue }
            val d = Dot703(x, y, mutableListOf(p), p.id in alone); out += d; if (!d.alone) grid.getOrPut(key(gx, gy)) { mutableListOf() } += d
        }
        return out
    }

    /** Points on the ground at [m] metres around a place. */
    fun ring(lat: Double, lng: Double, m: Double, n: Int = 72): List<Pair<Double, Double>> { val a = m / 111320.0; val b = a / cos(Math.toRadians(lat)).coerceAtLeast(0.05); return (0..n).map { val t = 2 * Math.PI * it / n; Pair(lat + a * cos(t), lng + b * kotlin.math.sin(t)) } }

    // the map's own flat projection, so the page can say exactly where the middle must be
    private fun mx(lng: Double) = (lng + 180) / 360
    private fun my(lat: Double) = Math.toRadians(lat.coerceIn(-85.0, 85.0)).let { (1 - kotlin.math.ln(kotlin.math.tan(it) + 1 / cos(it)) / Math.PI) / 2 }
    private fun world(zoom: Double, density: Float) = 512.0 * density * Math.pow(2.0, zoom)
    /** Latitude, longitude and zoom that put these points inside the free part of a [w] by [h] map; [pad] is what covers its left, top, right and bottom. */
    fun aim(p: List<Pair<Double, Double>>, w: Int, h: Int, pad: IntArray, density: Float, most: Double): DoubleArray {
        val x0 = p.minOf { mx(it.second) }; val x1 = p.maxOf { mx(it.second) }; val y0 = p.minOf { my(it.first) }; val y1 = p.maxOf { my(it.first) }; val fw = (w - pad[0] - pad[2]).coerceAtLeast(w / 5); val fh = (h - pad[1] - pad[3]).coerceAtLeast(h / 6)
        val z = (Math.log(minOf(fw / (x1 - x0).coerceAtLeast(1e-9), fh / (y1 - y0).coerceAtLeast(1e-9)) / (512.0 * density)) / Math.log(2.0)).coerceIn(8.5, most); val k = world(z, density)
        val cx = (x0 + x1) / 2 - (pad[0] + fw / 2.0 - w / 2.0) / k; val cy = (y0 + y1) / 2 - (pad[1] + fh / 2.0 - h / 2.0) / k
        return doubleArrayOf(Math.toDegrees(kotlin.math.atan(kotlin.math.sinh(Math.PI * (1 - 2 * cy)))), cx * 360 - 180, z)
    }
    fun project(p: List<Pair<Double, Double>>, aim: DoubleArray, w: Int, h: Int, density: Float): FloatArray { val k = world(aim[2], density); val cx = mx(aim[1]); val cy = my(aim[0]); return FloatArray(p.size * 2) { i -> val q = p[i / 2]; if (i % 2 == 0) ((mx(q.second) - cx) * k + w / 2.0).toFloat() else ((my(q.first) - cy) * k + h / 2.0).toFloat() } }

    fun geo(features: List<JSONObject>) = JSONObject().put("type", "FeatureCollection").put("features", JSONArray(features)).toString()
    fun lineOf(p: List<Pair<Double, Double>>, props: JSONObject = JSONObject()) = JSONObject().put("type", "Feature").put("properties", props).put("geometry", JSONObject().put("type", "LineString").put("coordinates", JSONArray(p.map { JSONArray(listOf(it.second, it.first)) })))

    /** The streets and satellite pictures the website uses, as a map style. */
    fun style(map: JSONObject, sat: Boolean): String {
        fun src(k: String): JSONObject { val x = map.getJSONObject(k); return JSONObject().put("type", "raster").put("tiles", x.getJSONArray("tiles")).put("tileSize", 256).put("maxzoom", x.optInt("max", 19)).put("attribution", x.str("by")) }
        fun lay(k: String, on: Boolean) = JSONObject().put("id", k).put("type", "raster").put("source", k).put("layout", JSONObject().put("visibility", if (on) "visible" else "none"))
        return JSONObject().put("version", 8).put("sources", JSONObject().put("road", src("road")).put("sat", src("sat")))
            .put("layers", JSONArray(listOf(JSONObject().put("id", "bg").put("type", "background").put("paint", JSONObject().put("background-color", "#e9efee")), lay("road", !sat), lay("sat", sat)))).toString()
    }

    // ---------------------------------------------------------------- pins, drawn once for each kind
    private val PIC = mapOf(
        "school" to "M12 4 1 9l11 5 9-4.1V16h2V9zM5 12.7V17c0 1.7 3.2 3 7 3s7-1.3 7-3v-4.3l-7 3.2z", "health" to "M9.5 3h5v6.5H21v5h-6.5V21h-5v-6.5H3v-5h6.5z",
        "shop" to "M3 3h3l.6 3H21l-2 9H8.2L6 5H3zM9.5 17a2 2 0 1 1 0 4 2 2 0 0 1 0-4zM17 17a2 2 0 1 1 0 4 2 2 0 0 1 0-4z", "bank" to "M12 2 2 7.5V10h20V7.5zM4 11.5h3V18H4zM10.5 11.5h3V18h-3zM17 11.5h3V18h-3zM2 19.5h20V22H2z",
        "transit" to "M5 3h14a2 2 0 0 1 2 2v12h-2v3h-3v-3H8v3H5v-3H3V5a2 2 0 0 1 2-2zm0 3v6h14V6z", "food" to "M5 2h2v7h1V2h2v7a3 3 0 0 1-2 2.8V22H6V11.8A3 3 0 0 1 4 9V2zM17 2c2 1 3 4 3 7v5h-2v8h-2V2z",
        "worship" to "M11 1.5h2V4h2v2h-2v2.2l5 4V21h-4.5v-4.5a1.5 1.5 0 0 0-3 0V21H6v-8.8l5-4V6H9V4h2z", "fuel" to "M4 3h10v18H4zM6 5v5h6V5zM16 8l3 3v7a1.5 1.5 0 0 1-3 0v-4h-1v-2h2v6h1v-6z",
        "safety" to "M12 2l8 3v6c0 5-3.4 9.2-8 11-4.6-1.8-8-6-8-11V5z", "leisure" to "M12 2a5.5 5.5 0 0 1 5 7.8A4.5 4.5 0 0 1 15.5 18H13.2v4h-2.4v-4H8.5A4.5 4.5 0 0 1 7 9.8 5.5 5.5 0 0 1 12 2z")
    fun icon(k: String): Path = (PathParser.createPathFromPathData(PIC[k] ?: PIC.getValue("leisure")) ?: Path()).apply { fillType = Path.FillType.EVEN_ODD }

    fun pin(d: Float, k: String, argb: Int, on: Boolean): Bitmap {
        val r = (if (on) 21f else 18f) * d; val w = (r * 2 + 10 * d).toInt(); val h = (r * 2.5f + 10 * d).toInt(); val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val c = Canvas(b); val cx = w / 2f; val cy = r + 5 * d; val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val drop = Path().apply { addArc(RectF(cx - r, cy - r, cx + r, cy + r), 135f, 270f); lineTo(cx, cy + r * 1.42f); close() }
        p.color = 0x44021E1B; c.save(); c.translate(0f, 2 * d); c.drawPath(drop, p); c.restore()
        p.color = argb; c.drawPath(drop, p); p.style = Paint.Style.STROKE; p.strokeJoin = Paint.Join.ROUND; p.strokeWidth = (if (on) 4f else 2.4f) * d; p.color = if (on) 0xFFFACC15.toInt() else android.graphics.Color.WHITE; c.drawPath(drop, p)
        p.style = Paint.Style.FILL; p.color = android.graphics.Color.WHITE; val s = (if (on) 23f else 20f) * d / 24f; c.translate(cx - 12 * s, cy - 12 * s); c.scale(s, s); c.drawPath(icon(k), p); return b
    }
    fun count(d: Float, n: Int, argb: Int?): Bitmap {
        val r = (if (n > 99) 24f else 21f) * d; val w = ((r + 4 * d) * 2).toInt(); val b = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888); val c = Canvas(b); val m = w / 2f; val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = 0x44021E1B; c.drawCircle(m, m + 1.5f * d, r, p); p.color = android.graphics.Color.WHITE; c.drawCircle(m, m, r, p)
        if (argb != null) p.color = argb else p.shader = LinearGradient(0f, 0f, w.toFloat(), w.toFloat(), 0xFF0F766E.toInt(), 0xFF0B5953.toInt(), Shader.TileMode.CLAMP); c.drawCircle(m, m, r - 3 * d, p); p.shader = null
        p.color = android.graphics.Color.WHITE; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = 14 * d; c.drawText("$n", m, m - (p.ascent() + p.descent()) / 2, p); return b
    }
}

/** Where the answers come from: the website, through the app's own signed-in or guest connection. */
class Net703(val get: (String) -> JSONObject, val save: (String, String) -> Unit, val read: (String) -> String?) {
    constructor(repo: Repo) : this({ repo.session.fresh("GET", it) }, { k, v -> repo.session.cachePut(k, v) }, { repo.session.cacheGet(it) })
}

/** Everything the page remembers about one property. Kept outside the screen, so a turn of the phone or a visit to directions changes nothing. */
class Near703State(val key: String) {
    var title = ""; var cover = ""; var price = ""; var areaName = ""
    var r by mutableIntStateOf(Near703.radius)
    var kind by mutableStateOf<String?>(null)
    var sel by mutableStateOf<String?>(null)
    var cmp by mutableStateOf<List<String>>(emptyList())
    var here by mutableStateOf<List<String>>(emptyList())
    var view by mutableStateOf("home")
    var find by mutableStateOf("")
    var mode by mutableStateOf("map")
    var sheet by mutableIntStateOf(1)
    var route by mutableStateOf<Route703?>(null)
    var data by mutableStateOf<Answer703?>(null)
    var trouble by mutableStateOf("")            // "", "reading", "offline", "down"
    var missing by mutableStateOf(false)         // this website version does not have the map yet: the earlier card is shown
    var ask by mutableIntStateOf(0)
    var legs by mutableStateOf<Map<String, Legs703>>(emptyMap())
    var me by mutableStateOf<Pair<Double, Double>?>(null)
    var shape = ""
    var camera: org.maplibre.android.camera.CameraPosition? = null
    private val answers = sortedMapOf<Int, Answer703>()

    val inside: List<Spot703> by derivedStateOf { data?.takeIf { it.state == "ok" && it.covers >= r }?.spots?.filter { it.m <= r } ?: emptyList() }
    val shown: List<Spot703> by derivedStateOf { val k = kind; if (k == null) inside else inside.filter { it.k == k } }
    val alone: Set<String> get() = (cmp + listOfNotNull(sel)).toSet()
    fun spot(id: String?) = inside.firstOrNull { it.id == id }
    fun about(m: Int) = (if (data?.area == true) "about " else "") + Near703.dist(m, data?.miles == true)

    fun best() = answers.entries.firstOrNull { it.key >= r && !it.value.saved }?.value
    fun put(a: Answer703) { if (a.state == "ok") answers[a.covers] = a; data = a; tidy() }
    private fun tidy() { if (sel != null && spot(sel) == null) { sel = null; route = null; if (view == "place") view = if (kind != null) "list" else "home" }; if (data?.state == "ok") cmp = cmp.filter { spot(it) != null } }
    fun choose(m: Int) { if (m == r) return; r = m; Near703.radius = m; sel = null; route = null; if (view == "place" || view == "here") view = if (kind != null) "list" else "home"; best()?.let { data = it }; if (data?.state == "ok" && data!!.covers >= r) tidy() }
    fun open(k: String) { kind = k; view = "list"; find = ""; sel = null; route = null; if (sheet == 0) sheet = 1 }
    fun pick(id: String) { sel = id; route = null; view = "place"; if (sheet != 1) sheet = 1 }
    fun group(all: List<Spot703>) { here = all.map { it.id }; view = "here"; sel = null; route = null; if (sheet == 0) sheet = 1 }
    /** One step back inside the page; false when there is nothing left to step back from. */
    fun back(): Boolean { when { view == "place" && kind != null -> { view = "list"; sel = null; route = null }; view != "home" -> { view = "home"; kind = null; sel = null; route = null; here = emptyList() }; sheet == 2 -> sheet = 1; else -> return false }; return true }
    fun compare(id: String): Boolean { if (id in cmp) cmp = cmp - id else if (cmp.size >= 4) return false else cmp = cmp + id; return true }
    fun way(w: String) { val id = sel ?: return; val l = legs[id]?.let { if (w == "walk") it.walk else it.drive } ?: return; route = if (route?.way == w || l.line.size < 2) null else Route703(id, w, l.line) }

    suspend fun travel(net: Net703, id: String) { if (legs[id]?.failed == false) return; legs = legs - id
        val x = online { Near703.legs(net.get("/listings/$key/neighbourhood/travel?place=" + java.net.URLEncoder.encode(id, "UTF-8"))) }.getOrElse { Legs703(null, null, true) }; legs = legs + (id to x) }

    /** Reads the answer for the chosen distance. Runs while the page is on the screen; the last answer is kept on the phone for when there is no connection. */
    suspend fun load(net: Net703, awake: () -> Boolean) {
        val again = ask > asked; asked = ask; best()?.let { if (!again) { data = it; trouble = ""; return } }
        trouble = "reading"; kotlinx.coroutines.delay(220); var n = 0
        while (n < 60) {
            if (!awake()) { kotlinx.coroutines.delay(1500); continue }
            val got = online { Answer703(net.get("/listings/$key/neighbourhood?radius=$r" + if (again && n == 0) "&retry=1" else "")) }; n++
            val a = got.getOrNull()
            if (a != null) { missing = false
                if (a.state == "ok") { put(a); trouble = ""; net.save("near703:$key:${a.covers}", a.raw.toString()); if (!a.old) return; kotlinx.coroutines.delay(20_000); continue }
                if (data?.home == null || a.home != null && data?.state != "ok") data = a; trouble = if (a.state == "pending") "reading" else "down"; kotlinx.coroutines.delay(a.again * 1000L); continue }
            val e = got.exceptionOrNull(); if (e is ApiError && e.status == 404) { missing = true; return }
            val keep = Near703.RADII.filter { it >= r }.mapNotNull { c -> net.read("near703:$key:$c") }.firstOrNull()?.let { try { Answer703(JSONObject(it), true) } catch (x: Exception) { null } }
            if (keep != null && (data == null || data!!.covers < r || data!!.state != "ok")) { data = keep; tidy() }
            trouble = "offline"; kotlinx.coroutines.delay(15_000)
        }
    }
    private var asked = 0
}
