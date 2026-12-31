package com.landlordspaces.app

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

// v3.39.0: the navigation "brain". No Android and no map in here: it is given positions and says what is true now. These are the same rules, with the same numbers, as the
// website's navcore704.js; both are tested with the same journeys (nav704_journeys.json), and must say the same words at the same moments.

class Pt704(val lat: Double, val lng: Double)
class Fix704(val lat: Double, val lng: Double, val acc: Double, val speed: Double?, val heading: Double?, val t: Long)
class Step704(val turn: String, val exit: Int, val road: String, val at: Double, val m: Int, val s: Double, val text: String, val leftSide: Boolean, val names: List<Pair<Double, String>> = emptyList())
class Slow704(val a: Int, val b: Int, val jam: Boolean)

class Path704(val raw: JSONObject) {
    val seconds = raw.optDouble("seconds", 0.0); val meters = raw.optDouble("meters", 0.0); val gap = raw.optInt("gap"); val best = raw.optBoolean("best")
    val line = Line704(Core704.decode(raw.optString("poly")))
    val steps = list(raw.optJSONArray("steps")) { Step704(it.optString("turn"), it.optInt("exit"), it.optString("road"), it.optDouble("at", 0.0), it.optInt("m"), it.optDouble("s", 0.0), it.optString("text"), it.optString("side") == "left", it.optJSONArray("names")?.let { n -> (0 until n.length()).mapNotNull { k -> n.optJSONArray(k) }.map { x -> Pair(x.optDouble(0, 0.0), x.optString(1)) } } ?: emptyList()) }
    val tags = words(raw.optJSONArray("tags")); val roads = words(raw.optJSONArray("roads")); val warnings = words(raw.optJSONArray("warnings"))
    val delay: Int? = if (raw.isNull("delay")) null else raw.optInt("delay")
    val slow = list(raw.optJSONArray("traffic")) { Slow704(it.optInt("a"), it.optInt("b"), it.optString("sp") == "TRAFFIC_JAM").takeIf { x -> it.optString("sp") != "NORMAL" && it.optString("sp") != "" && x.b > x.a } }.filterNotNull()
    companion object {
        fun <T> list(a: JSONArray?, f: (JSONObject) -> T): List<T> = (0 until (a?.length() ?: 0)).mapNotNull { a!!.optJSONObject(it) }.map(f)
        fun words(a: JSONArray?): List<String> = (0 until (a?.length() ?: 0)).map { a!!.optString(it) }.filter { it.isNotEmpty() }
    }
}

class Snap704(val lat: Double, val lng: Double, val off: Double, val at: Double, val dir: Double)
class On704(val lat: Double, val lng: Double, val dir: Double, val i: Int)

class Line704(val p: List<Pt704>) {
    val c = DoubleArray(max(1, p.size)); init { for (i in 1 until p.size) c[i] = c[i - 1] + Core704.dist(p[i - 1].lat, p[i - 1].lng, p[i].lat, p[i].lng) }
    val length get() = c[c.size - 1]
    /** The nearest place on the line, looking only between two distances along it. */
    fun snap(lat: Double, lng: Double, from: Double, to: Double): Snap704? {
        var best: Snap704? = null
        for (i in 1 until p.size) {
            if (c[i] < from || c[i - 1] > to) continue
            val a = p[i - 1]; val b = p[i]; val k = cos(a.lat * D); val bx = (b.lng - a.lng) * k; val by = b.lat - a.lat; val px = (lng - a.lng) * k; val py = lat - a.lat; val l = bx * bx + by * by
            val t = if (l != 0.0) max(0.0, min(1.0, (px * bx + py * by) / l)) else 0.0; val nl = a.lat + (b.lat - a.lat) * t; val ng = a.lng + (b.lng - a.lng) * t; val m = Core704.dist(lat, lng, nl, ng)
            if (best == null || m < best.off - 0.01) best = Snap704(nl, ng, m, c[i - 1] + (c[i] - c[i - 1]) * t, Core704.bearing(a.lat, a.lng, b.lat, b.lng))
        }
        return best
    }
    fun point(want: Double): On704 {
        val at = max(0.0, min(length, want)); for (i in 1 until p.size) if (c[i] >= at) { val s = c[i] - c[i - 1]; val t = if (s != 0.0) (at - c[i - 1]) / s else 0.0; val a = p[i - 1]; val b = p[i]; return On704(a.lat + (b.lat - a.lat) * t, a.lng + (b.lng - a.lng) * t, Core704.bearing(a.lat, a.lng, b.lat, b.lng), i) }
        val e = p.lastOrNull() ?: Pt704(0.0, 0.0); return On704(e.lat, e.lng, 0.0, p.size - 1)
    }
    fun rest(at: Double): List<Pt704> { val x = point(at); val o = mutableListOf(Pt704(x.lat, x.lng)); for (i in max(0, x.i) until p.size) if (c[i] > at) o += p[i]; return o }
    private val D get() = PI / 180
}

/** What is true at this moment. */
class Now704(val step: Int, val toStep: Double, val next: Step704, val after: Step704?, val road: String, val left: Double, val seconds: Double, val at: Double, val snap: Snap704?, val lat: Double?, val lng: Double?, val dir: Double?, val acc: Double?, val say: String?, val off: Boolean, val arrived: Boolean, val weak: Boolean, val used: Boolean)

object Core704 {
    private const val R = 6371008.8; private const val D = PI / 180
    class Set(val off: Double, val near: Double, val early: Double, val close: Double, val now: Double, val pace: Double)
    val SET = mapOf("drive" to Set(45.0, 40.0, 400.0, 120.0, 35.0, 11.0), "bicycle" to Set(35.0, 30.0, 200.0, 70.0, 22.0, 4.5), "walk" to Set(30.0, 25.0, 0.0, 45.0, 14.0, 1.35))
    const val GOOD = 60.0; const val USABLE = 100.0; val COOL = longArrayOf(8000, 16000, 32000, 60000)

    fun dist(a: Double, b: Double, c: Double, d: Double): Double { val x = (d - b) * D * cos((a + c) / 2 * D); val y = (c - a) * D; return sqrt(x * x + y * y) * R }
    fun bearing(a: Double, b: Double, c: Double, d: Double): Double { val y = sin((d - b) * D) * cos(c * D); val x = cos(a * D) * sin(c * D) - sin(a * D) * cos(c * D) * cos((d - b) * D); return (atan2(y, x) / D + 360) % 360 }
    fun turnBy(a: Double, b: Double) = ((b - a) % 360 + 540) % 360 - 180
    fun decode(s: String): List<Pt704> { val p = mutableListOf<Pt704>(); var i = 0; var a = 0; var o = 0
        while (i < s.length) for (k in 0..1) { var h = 0; var r = 0; var b: Int; do { if (i >= s.length) return p; b = s[i++].code - 63; r = r or ((b and 31) shl h); h += 5 } while (b >= 32); val d = if (r and 1 != 0) (r shr 1).inv() else r shr 1; if (k == 1) { o += d; p += Pt704(a / 1e5, o / 1e5) } else a += d }
        return p }

    private fun r(x: Double) = floor(x + 0.5).toLong()
    private fun one(x: Double) = String.format(java.util.Locale.US, "%.1f", x)
    fun meters(m: Double, mi: Boolean): String {
        if (mi) { val f = m * 3.28084; return if (f < 1000) "${max(0, r(f / 50) * 50)} ft" else (if (m / 1609.344 < 10) one(r(m / 160.9344) / 10.0) else "${r(m / 1609.344)}") + " mi" }
        if (m < 20) return "${max(0, r(m))} m"; if (m < 1000) return "${r(m / 10) * 10} m"; return (if (m < 10000) one(r(m / 100) / 10.0) else "${r(m / 1000)}") + " km"
    }
    fun minutes(s: Double): String { val m = max(1, r(s / 60)); return if (m < 60) "$m min" else "${m / 60} h" + (if (m % 60 > 0) " ${m % 60} min" else "") }
    fun spoken(m: Double, w: JSONObject, mi: Boolean): String {
        fun n(q: Double) = if (q >= 10) "${r(q)}" else if (q % 1 != 0.0) one(q) else "${q.toLong()}"
        if (mi) { val f = m * 3.28084; val q = r(m / 160.9344) / 10.0; return if (f < 1000) w.optString("ft").replace("{n}", "${max(50, r(f / 50) * 50)}") else if (q == 1.0) w.optString("mi1") else w.optString("mi").replace("{n}", n(q)) }
        if (m < 1000) { val u = if (m < 100) 10 else 50; return w.optString("m").replace("{n}", "${max(10, r(m / u) * u)}") }
        val k = r(m / 100) / 10.0; return if (k == 1.0) w.optString("km1") else w.optString("km").replace("{n}", n(k))
    }
    fun low(t: String) = if (t.isEmpty()) t else t.substring(0, 1).lowercase() + t.substring(1)
}

class Engine704(route: Path704, mode: String, var words: JSONObject, val miles: Boolean) {
    val mode = if (mode in Core704.SET) mode else "drive"; private val s = Core704.SET.getValue(this.mode); private val walk = this.mode == "walk"
    var route = route; private set; var line = route.line; private set; var steps = route.steps; private set
    var at = 0.0; private set; var idx = 1; private set; var arrived = false; private set; var reroutes = 0; private set; var last: Fix704? = null; private set
    private val said = HashSet<String>(); private var bad = 0; private var badAt = 0L; private var back = 0L; private var ends = 0; private var first = true; private var jumped = false; private var lastRe = -1_000_000_000_000L; private var snapAt: Snap704? = null
    /** The share of the time left compared with the route's own sum: changes when live traffic changes. */
    var seconds = route.seconds

    init { use(route) }
    fun use(r: Path704) { route = r; line = r.line; steps = r.steps; seconds = r.seconds; at = 0.0; said.clear(); bad = 0; badAt = 0; back = 0; ends = 0; last = null; first = true; snapAt = null; idx = min(1, steps.size - 1) }
    fun reroute(r: Path704, t: Long) { reroutes++; lastRe = t; use(r) }
    fun failed(t: Long) { reroutes++; lastRe = t; bad = 0 }

    fun update(f: Fix704): Now704 {
        val acc = max(3.0, if (f.acc > 0) f.acc else 25.0); val v = f.speed?.takeIf { it >= 0 && it.isFinite() }
        if (acc > Core704.USABLE || !f.lat.isFinite() || !f.lng.isFinite()) return state(weak = f.acc > Core704.USABLE)
        val prev = last; val dt = if (prev != null) max(0.2, (f.t - prev.t) / 1000.0) else 1.0; val jump = if (prev != null) Core704.dist(prev.lat, prev.lng, f.lat, f.lng) else 0.0
        if (prev != null && jump / dt > 70 && jump > 150 && !jumped) { jumped = true; return state() }; jumped = false // one impossible leap is ignored; a second one is believed
        last = Fix704(f.lat, f.lng, acc, v, f.heading, f.t); val good = acc <= Core704.GOOD
        val ahead = max(250.0, (v ?: 0.0).let { if (it == 0.0) s.pace else it } * dt * 3 + 150); var hit = if (first) line.snap(f.lat, f.lng, 0.0, min(line.length, 2000.0)) else line.snap(f.lat, f.lng, at - 60, at + ahead)
        if (hit == null || hit.off > s.off) { val all = line.snap(f.lat, f.lng, 0.0, 1e12); if (all != null && all.off < max(s.off * 0.6, 20.0) && (hit == null || all.off < hit.off * 0.5) && good && (all.at > at || first)) hit = all }
        val lim = max(s.off, 1.5 * acc); val moving = if (v == null) jump / dt > 1.2 else v > (if (walk) 0.4 else 1.5)
        val way = f.heading?.takeIf { it.isFinite() && it >= 0 } ?: if (prev != null && jump > 8) Core704.bearing(prev.lat, prev.lng, f.lat, f.lng) else null; var off = false
        if (hit != null && hit.off <= lim) {
            val wrong = !walk && good && moving && way != null && abs(Core704.turnBy(hit.dir, way)) > 130 && hit.at < at + 5 && line.length - hit.at > 60 // the other way on the same road
            if (wrong) { if (back == 0L) back = f.t; if (f.t - back > 6000) off = count(f) } else { back = 0; bad = 0; at = if (hit.at < at && at - hit.at < 25) at else hit.at; first = false }
            snapAt = hit
        } else { snapAt = null; if (good) off = count(f) }
        while (idx < steps.size - 1 && steps[idx].at <= at + (if (walk) 2 else 5)) idx++; while (idx > 1 && steps[idx - 1].at > at + 40) idx--
        val left = max(0.0, line.length - at); val end = line.p.last(); if (good && acc <= 50 && left <= 80 && Core704.dist(f.lat, f.lng, end.lat, end.lng) <= max(s.near, min(acc, 50.0))) ends++ else ends = 0
        var say: String? = null
        if (ends >= 2 && !arrived) { arrived = true; say = words.optString("arrive"); off = false } else if (!arrived && !off && snapAt != null) say = speak(v)
        return state(say = say, off = off, used = true)
    }
    private fun count(f: Fix704): Boolean { if (bad == 0) badAt = f.t; bad++; var wait = if (reroutes > 0) Core704.COOL[min(reroutes - 1, Core704.COOL.size - 1)] else 0L; if (reroutes > 0 && f.t - lastRe > 180000) { reroutes = 0; wait = 0 }; return bad >= 3 && f.t - badAt >= 4000 && f.t - lastRe >= wait && !arrived }

    private fun speak(v: Double?): String? {
        val w = words; val i = idx; val st = steps.getOrNull(i) ?: return null; val nx = steps.getOrNull(i + 1); val d = st.at - at; val fast = max(1.0, (v ?: 0.0).let { if (it == 0.0) s.pace else it } / s.pace)
        val follow = nx?.takeIf { it.turn != "arrive" && it.at - st.at < (if (walk) 25 else 90) }; val text = if (follow != null) w.optString("then").replace("{t}", st.text).replace("{u}", Core704.low(follow.text)) else st.text
        fun soon(t: String) = w.optString("in").replace("{d}", Core704.spoken(d, w, miles)).replace("{t}", Core704.low(t))
        if (st.turn == "arrive") { if (d <= s.close * fast && said.add("${i}c") && d > s.near) return soon(st.text); return null }
        if (d <= s.now * fast) { if ("${i}n" !in said) { said += listOf("${i}n", "${i}c", "${i}e"); return text } }
        else if (d <= s.close * fast * 1.15) { if ("${i}c" !in said) { said += listOf("${i}c", "${i}e"); return soon(text) } }
        else if (s.early > 0 && d <= s.early * fast * 1.2 && d > s.close * fast * 2) { if (said.add("${i}e")) return soon(st.text) }
        else if (d > s.early * 2.5 && said.add("${i}g") && i > 1) { val road = steps[i - 1].road; return (if (road.isNotEmpty()) w.optString("goOn").replace("{r}", road) else w.optString("go")).replace("{d}", Core704.spoken(d, w, miles)) }
        return null
    }
    fun state(say: String? = null, off: Boolean = false, weak: Boolean = false, used: Boolean = false): Now704 {
        val st = steps[idx]; val cur = steps.getOrNull(idx - 1) ?: st; val left = max(0.0, line.length - at); var sec = 0.0; for (i in idx until steps.size) sec += steps[i].s; val part = st.at - cur.at; if (cur !== st && part > 0) sec += cur.s * max(0.0, min(1.0, (st.at - at) / part))
        val tot = steps.sumOf { it.s }; val ratio = if (tot > 0 && seconds > 0) seconds / tot else 1.0; val len = if (line.length > 0) line.length else 1.0; val sn = snapAt; val f = last
        return Now704(idx, max(0.0, st.at - at), st, steps.getOrNull(idx + 1), cur.names.lastOrNull { it.first <= at }?.second ?: cur.road, if (arrived) 0.0 else left * (route.meters / len), if (arrived) 0.0 else if (tot > 0) sec * ratio else seconds * left / len, at, sn, sn?.lat ?: f?.lat, sn?.lng ?: f?.lng, sn?.dir ?: f?.heading?.takeIf { it >= 0 }, f?.acc, say, off, arrived, weak, used)
    }
    /** The sentence for "say it again" and after a new route; the same stage is then not said a second time by itself. */
    fun now(): String { val st = steps[idx]; val d = st.at - at; if (!arrived) said += (if (d <= s.now) listOf("${idx}n", "${idx}c", "${idx}e") else if (d <= s.close * 1.5) listOf("${idx}c", "${idx}e") else if (s.early > 0 && d <= s.early * 1.3) listOf("${idx}e") else listOf("${idx}g")); return if (arrived) words.optString("arrive") else if (d > s.now) words.optString("in").replace("{d}", Core704.spoken(d, words, miles)).replace("{t}", Core704.low(st.text)) else st.text }
    fun begin(name: String): String = words.optString("begin").replace("{p}", name).replace("{d}", steps.firstOrNull()?.text ?: "")
}
