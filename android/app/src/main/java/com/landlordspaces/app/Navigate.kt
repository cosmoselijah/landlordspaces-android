package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.speech.tts.TextToSpeech
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

/** One manoeuvre of the route: what to do, where it happens, and the road length after it. */
private class NavStep(val type: String, val mod: String, val text: String, val lat: Double, val lng: Double, val after: Double)
private class NavRoute(val steps: List<NavStep>, val line: List<Pair<Double, Double>>, val coords: String, val meters: Double, val seconds: Double)

/** v3.21.0: the signed-in session, so navigation can ask the website for Google routes (live traffic). Set by the main shell. */
object NavGoogle { @Volatile var session: Session? = null }

private fun decodePoly(str: String): List<Pair<Double, Double>> {
    val out = ArrayList<Pair<Double, Double>>(); var i = 0; var lat = 0; var lng = 0
    while (i < str.length) {
        var b: Int; var sh = 0; var r = 0
        do { b = str[i++].code - 63; r = r or ((b and 31) shl sh); sh += 5 } while (b >= 32)
        lat += if (r and 1 != 0) (r shr 1).inv() else r shr 1
        sh = 0; r = 0
        do { b = str[i++].code - 63; r = r or ((b and 31) shl sh); sh += 5 } while (b >= 32)
        lng += if (r and 1 != 0) (r shr 1).inv() else r shr 1
        out.add(Pair(lat / 1e5, lng / 1e5))
    }
    return out
}

/** Google route through the website (/api/maps/route keeps the Google key on the server). Null when Google directions are off or fail. */
private fun loadGoogleRoute(mode: String, from: Pair<Double, Double>, to: Pair<Double, Double>): NavRoute? {
    val s = NavGoogle.session ?: return null
    val gm = when (mode) { "walk" -> "walk"; "bike" -> "bicycle"; else -> "drive" }
    val j = try { s.callSite("POST", "/api/maps/route", JSONObject().put("from", JSONObject().put("lat", from.first).put("lng", from.second)).put("to", JSONObject().put("lat", to.first).put("lng", to.second)).put("mode", gm).put("alternatives", false)) } catch (e: Exception) { return null }
    if (!j.optBoolean("ok")) return null
    val r = j.optJSONArray("routes")?.optJSONObject(0) ?: return null
    val line = decodePoly(r.optString("poly")); if (line.size < 2) return null
    val steps = ArrayList<NavStep>(); var at = from
    val st = r.optJSONArray("steps") ?: JSONArray()
    for (i in 0 until st.length()) {
        val o = st.getJSONObject(i); val man = o.optString("man")
        val (type, mod) = when {
            i == 0 || man == "DEPART" -> "depart" to ""
            man.startsWith("ROUNDABOUT") -> "roundabout" to (if (man.contains("LEFT") || man.contains("COUNTER")) "left" else "right")
            man.startsWith("UTURN") -> "turn" to "uturn"
            man.contains("SHARP_LEFT") -> "turn" to "sharp left"; man.contains("SHARP_RIGHT") -> "turn" to "sharp right"
            man.contains("SLIGHT_LEFT") || man == "RAMP_LEFT" || man == "FORK_LEFT" -> "turn" to "slight left"
            man.contains("SLIGHT_RIGHT") || man == "RAMP_RIGHT" || man == "FORK_RIGHT" -> "turn" to "slight right"
            man.contains("LEFT") -> "turn" to "left"; man.contains("RIGHT") -> "turn" to "right"
            else -> "continue" to "straight"
        }
        steps.add(NavStep(type, mod, o.optString("text").ifEmpty { "Continue" }, at.first, at.second, o.optDouble("m", 0.0)))
        o.optJSONObject("end")?.let { e -> at = Pair(e.optDouble("lat"), e.optDouble("lng")) }
    }
    steps.add(NavStep("arrive", "", "Arrive at your destination", to.first, to.second, 0.0))
    val coords = JSONArray(); line.forEach { coords.put(JSONArray().put(it.second).put(it.first)) }
    return NavRoute(steps, line, coords.toString(), r.optDouble("meters", 0.0), r.optDouble("seconds", 0.0))
}

private fun loadNavRoute(mode: String, from: Pair<Double, Double>, to: Pair<Double, Double>): NavRoute {
    loadGoogleRoute(mode, from, to)?.let { return it } // v3.21.0: Google with live traffic when it is switched on; the OpenStreetMap router otherwise
    val profile = when (mode) { "walk" -> "routed-foot"; "bike" -> "routed-bike"; else -> "routed-car" }
    val j = JSONObject(httpGet("https://routing.openstreetmap.de/" + profile + "/route/v1/driving/" + from.second + "," + from.first + ";" + to.second + "," + to.first + "?overview=full&geometries=geojson&steps=true"))
    if (j.optString("code") != "Ok") throw Exception("No route")
    val r = j.getJSONArray("routes").getJSONObject(0)
    val steps = ArrayList<NavStep>()
    val legs = r.optJSONArray("legs") ?: JSONArray()
    for (li in 0 until legs.length()) {
        val st = legs.getJSONObject(li).optJSONArray("steps") ?: continue
        for (si in 0 until st.length()) {
            val o = st.getJSONObject(si); val m = o.optJSONObject("maneuver") ?: continue
            val loc = m.optJSONArray("location") ?: continue
            val type = m.optString("type"); val mod = m.optString("modifier")
            // v3.25.0: the road's name, or its number (A3, Expressway) when it has no name, so the banner never says a bare "Turn left"
            val road = o.optString("name").ifBlank { o.optString("ref") }.ifBlank { if (type in listOf("on ramp", "off ramp", "fork")) o.optString("destinations") else "" }
            val text = stepText(type, mod, road, m.optInt("exit", 0), 0.0).substringBefore("  ·  ")
            steps.add(NavStep(type, mod, text, loc.getDouble(1), loc.getDouble(0), o.optDouble("distance", 0.0)))
        }
    }
    val c = r.getJSONObject("geometry").getJSONArray("coordinates")
    val line = (0 until c.length()).map { val p = c.getJSONArray(it); Pair(p.getDouble(1), p.getDouble(0)) }
    return NavRoute(steps, line, c.toString(), r.getDouble("distance"), r.getDouble("duration"))
}

private fun meters(a: Double, b: Double, c: Double, d: Double): Double { val out = FloatArray(1); Location.distanceBetween(a, b, c, d, out); return out[0].toDouble() }

/** Shortest distance in metres from the phone to the route line. */
private fun offRoute(p: Pair<Double, Double>, line: List<Pair<Double, Double>>): Double {
    if (line.size < 2) return 0.0
    val k = 111320.0 * Math.cos(Math.toRadians(p.first))
    var best = Double.MAX_VALUE
    for (i in 0 until line.size - 1) {
        val ax = (line[i].second - p.second) * k; val ay = (line[i].first - p.first) * 111320.0
        val bx = (line[i + 1].second - p.second) * k; val by = (line[i + 1].first - p.first) * 111320.0
        val dx = bx - ax; val dy = by - ay; val len = dx * dx + dy * dy
        val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
        val x = ax + t * dx; val y = ay + t * dy
        best = minOf(best, Math.sqrt(x * x + y * y))
    }
    return best
}

private fun turnIcon(s: NavStep?): ImageVector = when {
    s == null -> Icons.Outlined.Navigation
    s.type == "arrive" -> Icons.Outlined.Flag
    s.type.startsWith("roundabout") || s.type == "rotary" -> Icons.Outlined.RotateRight
    s.mod == "uturn" -> Icons.Outlined.UTurnLeft
    s.mod.contains("left") -> Icons.Outlined.TurnLeft
    s.mod.contains("right") -> Icons.Outlined.TurnRight
    else -> Icons.Outlined.Straight
}

private fun spoken(m: Double): String = when {
    m >= 1000 -> String.format(Locale.US, "%.1f kilometres", m / 1000).replace(".0 ", " ")
    m >= 100 -> ((m / 50).toInt() * 50).toString() + " metres"
    else -> ((m / 10).toInt() * 10).coerceAtLeast(10).toString() + " metres"
}

/** In-app turn-by-turn navigation with voice. Follows the phone's GPS, speaks each turn ahead of time and again at the turn,
 *  and finds a new route when the driver leaves this one. Routes come from the OpenStreetMap routing service. */
@SuppressLint("MissingPermission")
@Composable
fun TurnByTurn(dest: Pair<Double, Double>, title: String, mode: String, onClose: () -> Unit) {
    StatusBar(darkBackground = false) // v3.25.0: the map behind the status bar is light, so the clock, signal and battery are dark
    val ctx = LocalContext.current
    val view = LocalView.current
    var bearing by remember { mutableStateOf<Float?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf<NavRoute?>(null) }
    var next by remember { mutableIntStateOf(1) }
    var here by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var toNext by remember { mutableStateOf(0.0) }
    var left by remember { mutableStateOf(0.0) }
    var status by remember { mutableStateOf("Finding your position…") }
    var arrived by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var rerouteAsk by remember { mutableIntStateOf(0) }
    val said = remember { HashSet<String>() }
    var offCount by remember { mutableIntStateOf(0) }
    var lastRoute by remember { mutableStateOf(0L) }
    val far = if (mode == "drive") 400.0 else 120.0
    val near = if (mode == "drive") 45.0 else 18.0

    val tts = remember { mutableStateOf<TextToSpeech?>(null) }
    DisposableEffect(Unit) {
        var t: TextToSpeech? = null
        t = TextToSpeech(ctx.applicationContext) { ok -> if (ok == TextToSpeech.SUCCESS) { t?.language = if (Locale.getDefault().language == "en") Locale.getDefault() else Locale.UK; tts.value = t } }
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false; t?.stop(); t?.shutdown() }
    }
    fun say(key: String, text: String) { if (said.add(key) && !muted) tts.value?.speak(text, TextToSpeech.QUEUE_ADD, null, key) }

    // Route from where the phone is now. Called at the start and whenever the driver leaves the route.
    LaunchedEffect(rerouteAsk, here != null) {
        val from = here ?: return@LaunchedEffect
        if (route != null && rerouteAsk == 0) return@LaunchedEffect
        lastRoute = System.currentTimeMillis()
        status = if (route == null) "Finding the route…" else "Finding a new route…"
        val r = withContext(Dispatchers.IO) { runCatching { loadNavRoute(mode, from, dest) } }.getOrNull()
        if (r == null) { status = "No route could be loaded. Check your connection; trying again as you move."; return@LaunchedEffect }
        route = r; next = if (r.steps.size > 1) 1 else 0; said.clear(); offCount = 0; status = ""
        // show the distance and time at once (not only after the phone moves)
        r.steps.getOrNull(next)?.let { s0 -> toNext = meters(from.first, from.second, s0.lat, s0.lng); left = toNext + r.steps.drop(next).sumOf { it.after } }
        web?.evaluateJavascript("setRouteQuiet(" + r.coords + ")", null)
        if (rerouteAsk == 0) say("start", "Starting navigation to " + title.ifBlank { "the property" } + ". " + spoken(r.meters) + ".") else say("re$rerouteAsk", "New route found.")
    }
    LaunchedEffect(ready, route) { val r = route; if (ready && r != null) web?.evaluateJavascript("setRouteQuiet(" + r.coords + ")", null) }

    // GPS: every fix moves the map, measures the distance to the next turn and checks the driver is still on the route.
    DisposableEffect(Unit) {
        val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val l = LocationListener { loc ->
            val p = Pair(loc.latitude, loc.longitude); here = p
            // heading arrow on the blue dot: the GPS bearing while moving, the last one kept while standing still
            if (loc.hasBearing() && (!loc.hasSpeed() || loc.speed > 0.7f)) bearing = loc.bearing
            web?.evaluateJavascript("followNav(" + p.first + "," + p.second + "," + (bearing?.toString() ?: "null") + ")", null)
            val r = route ?: return@LocationListener
            if (meters(p.first, p.second, dest.first, dest.second) < (if (mode == "drive") 35.0 else 20.0)) {
                if (!arrived) { arrived = true; say("arrive", "You have arrived at " + title.ifBlank { "the property" } + ".") }
                return@LocationListener
            }
            var n = next
            while (n < r.steps.size - 1 && meters(p.first, p.second, r.steps[n].lat, r.steps[n].lng) < near * 0.5) n++
            val s = r.steps.getOrNull(n)
            if (s != null) {
                val d = meters(p.first, p.second, s.lat, s.lng)
                toNext = d
                left = d + r.steps.drop(n).sumOf { it.after }
                if (d < far && d > near * 1.5) say("far$n", "In " + spoken(d) + ", " + s.text.replaceFirstChar { it.lowercase() } + ".")
                if (d <= near) { say("now$n", s.text + "."); if (n < r.steps.size - 1) n++ }
            }
            next = n
            val off = offRoute(p, r.line)
            offCount = if (off > (if (mode == "drive") 60.0 else 35.0) && loc.accuracy < 40f) offCount + 1 else 0
            if (offCount >= 3 && System.currentTimeMillis() - lastRoute > 15000) { offCount = 0; rerouteAsk += 1; say("off$rerouteAsk", "Rerouting.") }
        }
        try {
            lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)?.let { here = Pair(it.latitude, it.longitude) }
            if (here == null) lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)?.let { here = Pair(it.latitude, it.longitude) }
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 2f, l)
            try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 10f, l) } catch (e: Exception) { /* GPS alone is enough */ }
        } catch (e: Exception) { status = "Location is off. Turn on location to navigate." }
        onDispose { lm.removeUpdates(l) }
    }
    BackHandler { onClose() }

    val r = route
    val s = r?.steps?.getOrNull(next)
    Box(Modifier.fillMaxSize().background(Color(0xFF041F1C)).pointerInput(Unit) { detectTapGestures { } }) {
        LeafletMap(dest.first, dest.second, true, Modifier.fillMaxSize(), onWeb = { web = it }, onReady = { ready = true; here?.let { p -> web?.evaluateJavascript("followNav(" + p.first + "," + p.second + "," + (bearing?.toString() ?: "null") + ",17)", null) } })
        // Next manoeuvre
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp).clip(RoundedCornerShape(20.dp)).background(Color(0xF00B3B37)).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(if (arrived) Icons.Outlined.Flag else turnIcon(s), null, Modifier.size(34.dp), tint = Color.White) }
            Column(Modifier.weight(1f)) {
                when {
                    arrived -> { Text("You have arrived", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color.White); Text(title, color = Color(0xCCFFFFFF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    s != null && status.isEmpty() -> { Text(fmtDistance(toNext), fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = Color.White); Text(s.text, color = Color.White, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    else -> Text(status, color = Color.White, fontSize = 15.sp)
                }
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x33FFFFFF)).clickable { muted = !muted; if (muted) tts.value?.stop() }, contentAlignment = Alignment.Center) {
                Icon(if (muted) Icons.Outlined.VolumeOff else Icons.Outlined.VolumeUp, if (muted) "Turn voice on" else "Mute voice", tint = Color.White)
            }
        }
        // Remaining trip and the end button
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                if (r != null && !arrived) {
                    val secs = if (r.meters > 0) r.seconds * (left / r.meters) else 0.0
                    Text(fmtTime(secs), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Success)
                    Text(fmtDistance(left) + " · " + when (mode) { "walk" -> "walking"; "bike" -> "cycling"; else -> "driving" }, fontSize = 13.sp, color = Brand.Muted)
                } else Text(if (arrived) "Trip complete" else "Getting ready…", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Brand.Ink)
            }
            // v3.25.0: for anyone who prefers it, the same trip in the Google Maps app
            Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Brand.MintSoft).clickable(onClickLabel = "Open in Google Maps") { openGoogleMapsNav(ctx, dest, mode, title) }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Outlined.Map, null, Modifier.size(18.dp), tint = Brand.Primary)
                Text("Google Maps", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(if (arrived) Brand.Primary else Brand.Danger).clickable { onClose() }.padding(horizontal = 20.dp, vertical = 12.dp)) {
                Text(if (arrived) "Done" else "End", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** v3.25.0: hand the trip to the Google Maps app (turn-by-turn), or any maps app when Google Maps is not installed. */
internal fun openGoogleMapsNav(ctx: Context, dest: Pair<Double, Double>, mode: String, title: String) {
    val m = when (mode) { "walk" -> "w"; "bike" -> "b"; else -> "d" }
    val nav = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("google.navigation:q=" + dest.first + "," + dest.second + "&mode=" + m)).setPackage("com.google.android.apps.maps")
    val geo = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("geo:" + dest.first + "," + dest.second + "?q=" + dest.first + "," + dest.second + "(" + android.net.Uri.encode(title.ifBlank { "Property" }) + ")"))
    for (i in listOf(nav, geo)) { try { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (e: Exception) { /* next */ } }
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + dest.first + "," + dest.second)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { /* no browser */ }
}
