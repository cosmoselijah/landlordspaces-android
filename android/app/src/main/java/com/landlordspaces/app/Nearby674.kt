package com.landlordspaces.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.json.JSONObject

private val Line = Color(0xFFEAB308)
private fun kindIcon(k: String): ImageVector = when (k) {
    "school" -> Icons.Outlined.School; "health" -> Icons.Outlined.LocalHospital; "shop" -> Icons.Outlined.ShoppingCart; "bank" -> Icons.Outlined.AccountBalance
    "transit", "transport" -> Icons.Outlined.DirectionsBus; "food" -> Icons.Outlined.Restaurant; "worship" -> Icons.Outlined.Church; "fuel" -> Icons.Outlined.LocalGasStation
    "safety" -> Icons.Outlined.LocalPolice; "leisure", "park" -> Icons.Outlined.Park; else -> Icons.Outlined.Place
}
private fun col(hex: String): Color = try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { Brand.Primary }

/** One place found near the home. [x] and [y] are its spot on the circle, from -1 to 1 (0,0 is the home, 1 is the edge). */
data class NearPlace(val kind: String, val index: Int, val name: String, val sub: String, val km: Double, val dir: Int?, val x: Float, val y: Float)

/** v3.30.36: the same rules as the website's card, so both show the same thing. */
object Near674 {
    private val WAY = listOf("north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west")
    fun way(deg: Int): String = WAY[Math.round(deg / 45.0).toInt() % 8]
    fun dist(km: Double): String = if (km < 1) "${Math.round(km * 1000 / 10) * 10} m" else java.math.BigDecimal(km).setScale(2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + " km"
    /** The true distance always; the true direction only when the server gives one (a public pin). Otherwise the points are only spread out. */
    fun places(d: JSONObject): List<NearPlace> {
        val radius = d.optDouble("radius_km", 1.5).takeIf { it > 0 } ?: 1.5; var seq = 0; val out = mutableListOf<NearPlace>()
        d.optJSONArray("groups").objects().forEach { g ->
            g.optJSONArray("items").objects().forEachIndexed { i, p ->
                val km = p.optDouble("km", 0.0); val dir = if (p.has("dir") && !p.isNull("dir")) p.optInt("dir") else null
                val a = Math.toRadians((dir?.toDouble() ?: (seq++ * 137.5)) - 90); val r = (km / radius).coerceIn(0.2, 1.0)
                out += NearPlace(g.str("k"), i, p.str("name"), p.str("sub"), km, dir, (r * cos(a)).toFloat(), (r * sin(a)).toFloat())
            }
        }
        return out
    }
}

/** Nearby infrastructure, read from the website's own engine. While the property is on the screen it is checked again every few seconds,
 *  so a new scan, a moved pin or a hidden location on the website shows here by itself, without reopening the page. */
@Composable
fun NearbyPanel(repo: Repo, key: String) {
    var data by remember(key) { mutableStateOf<JSONObject?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    var waiting by remember(key) { mutableStateOf(true) }
    var tries by remember(key) { mutableIntStateOf(0) }
    val activity = LocalContext.current.findFragmentActivity()
    LaunchedEffect(key, tries) {
        waiting = true; var n = 0
        while (true) {
            if (activity == null || activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                val r = online { repo.session.fresh("GET", "/listings/$key/nearby" + (if (n == 0 && tries > 0) "?retry=1" else "")) }
                r.onSuccess { failed = false; if (it.toString() != data?.toString()) data = it }.onFailure { failed = true }
                n++
            }
            val looking = !failed && data?.str("state") == "pending" && n < 14
            waiting = looking
            kotlinx.coroutines.delay(if (looking) (if (n <= 3) 2500L else 5000L) else if (failed) 20_000L else 15_000L)
        }
    }
    if (data == null && !failed) return
    NearbyCard(data, waiting, failed) { tries += 1 }
}

@Composable
fun NearbyCard(d: JSONObject?, waiting: Boolean, failed: Boolean, first: String? = null, firstPick: Int? = null, retry: () -> Unit) {
    var open by remember { mutableStateOf(first) }
    var pick by remember { mutableStateOf(firstPick) }
    val groups = remember(d) { d?.optJSONArray("groups").objects() }
    val places = remember(d) { if (d != null) Near674.places(d) else emptyList() }
    LaunchedEffect(d) { if (open != null && places.none { it.kind == open }) { open = null; pick = null } else if (pick != null && places.none { it.kind == open && it.index == pick }) pick = null }
    BackHandler(enabled = open != null) { open = null; pick = null }
    SolidPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Place, null, Modifier.size(20.dp), tint = Brand.Primary)
            Text("Nearby infrastructure", fontWeight = FontWeight.ExtraBold, fontSize = 15.5.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
            if (d != null && d.str("state") == "ok") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(if (failed) Brand.Muted else Brand.Success)); Text(if (failed) "Offline" else "Live", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = if (failed) Brand.Muted else Brand.Success)
            }
        }
        if (d == null) { Text("Nearby places could not be loaded. Check your connection.", fontSize = 13.sp, color = Brand.Muted); TextButton(retry) { Text("Try again", color = Brand.Primary, fontWeight = FontWeight.Bold) }; return@SolidPanel }
        if (d.str("state") != "ok" || groups.isEmpty()) {
            Text(if (waiting) "Finding schools, hospitals, shops, banks and transport nearby. This can take up to a minute." else if (d.str("state") == "ok") "No places are on the map near this property." else "The map service did not answer this time. The places will show here once it does.", fontSize = 13.sp, color = Brand.Muted)
            if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand.Primary, trackColor = Brand.Line)
            else if (d.str("state") != "ok") TextButton(retry) { Text("Try again", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            return@SolidPanel
        }
        val note = d.str("note"); val about = if (note.contains("rounded", true)) "about " else ""
        Text("Places within " + d.optDouble("radius_km", 1.5).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } + " km of this home. Tap a category to see them.", fontSize = 12.5.sp, color = Brand.Muted)
        val tapKind: (String) -> Unit = { open = it; pick = null }
        val tapPlace: (NearPlace) -> Unit = { p -> pick = if (open == p.kind && pick == p.index) null else p.index; open = p.kind }
        val list: @Composable () -> Unit = {
            val g = groups.firstOrNull { it.str("k") == open }
            if (g == null) KindGrid(groups, about, tapKind) else PlaceList(g, places.filter { it.kind == open }, pick, about, tapPlace) { open = null; pick = null }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 600.dp) Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { NearCircle(groups, places, open, pick, Modifier.width(290.dp), tapPlace); Box(Modifier.weight(1f)) { list() } }
            else Column(verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) { NearCircle(groups, places, open, pick, Modifier.widthIn(max = 300.dp).fillMaxWidth(), tapPlace); list() }
        }
        val spread = places.any { it.dir == null }
        Text(note + (if (places.isEmpty()) "" else if (spread) " Points show distance, not direction." else " North is at the top.") + " Map data © OpenStreetMap contributors" + (if (d.str("scanned").isNotEmpty()) ", checked " + d.str("scanned") else "") + ".", fontSize = 11.sp, lineHeight = 15.sp, color = Brand.Muted)
    }
}

/** The home in the middle, rings at 0.5, 1 and 1.5 km, and a point for each place. */
@Composable
private fun NearCircle(groups: List<JSONObject>, places: List<NearPlace>, open: String?, pick: Int?, modifier: Modifier, tap: (NearPlace) -> Unit) {
    val still = reducedMotion(LocalContext.current)
    val grow = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val colors = remember(groups) { groups.associate { it.str("k") to col(it.str("color")) } }
    val seen = places.filter { if (open == null) it.index < 3 else it.kind == open }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).semantics { contentDescription = "The home in the middle of a 1.5 kilometre circle, with ${places.size} places found" }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().pointerInput(seen) {
                detectTapGestures { at ->
                    val c = Offset(size.width / 2f, size.height / 2f); val r = size.width / 2f - 12.dp.toPx()
                    seen.minByOrNull { hypot(c.x + it.x * r - at.x, c.y + it.y * r - at.y) }?.takeIf { hypot(c.x + it.x * r - at.x, c.y + it.y * r - at.y) < 24.dp.toPx() }?.let(tap)
                }
            }) {
                val r = (size.minDimension / 2 - 12.dp.toPx()); val g = grow.value; val c = center
                drawCircle(Brand.Primary.copy(alpha = 0.09f), r * g, c)
                drawCircle(Brand.Primary, r * g, c, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()))))
                drawCircle(Brand.Primary.copy(alpha = 0.28f), r * g / 3, c, style = Stroke(1.dp.toPx())); drawCircle(Brand.Primary.copy(alpha = 0.28f), r * g * 2 / 3, c, style = Stroke(1.dp.toPx()))
                val on = seen.firstOrNull { open != null && it.index == pick }
                if (open != null) places.filter { it.kind != open && it.index < 3 }.forEach { drawCircle(Brand.Muted.copy(alpha = 0.16f), 5.dp.toPx(), Offset(c.x + it.x * r * g, c.y + it.y * r * g)) }
                if (on != null) drawLine(Line, c, Offset(c.x + on.x * r, c.y + on.y * r), 3.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 7.dp.toPx())))
                seen.forEach { p ->
                    val at = Offset(c.x + p.x * r * g, c.y + p.y * r * g); val hit = p == on; val size = (if (hit) 10.dp else 7.dp).toPx()
                    drawCircle(if (hit) Line else Color.White, size + 2.dp.toPx(), at); drawCircle(colors[p.kind] ?: Brand.Primary, size, at)
                }
            }
            Box(Modifier.size(38.dp).clip(CircleShape).background(Color.White).padding(3.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Home, null, Modifier.size(20.dp), tint = Color.White) }
        }
        Text("Rings: 0.5 km, 1 km and 1.5 km", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Brand.Muted)
    }
}

@Composable
private fun KindIconBox(g: JSONObject, size: Int = 38) { Box(Modifier.size(size.dp).clip(RoundedCornerShape(12.dp)).background(col(g.str("color"))), contentAlignment = Alignment.Center) { Icon(kindIcon(g.str("k")), null, Modifier.size((size * 0.56f).dp), tint = Color.White) } }

@Composable
private fun KindGrid(groups: List<JSONObject>, about: String, tap: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        groups.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { g ->
                    val count = g.optInt("count"); val n = g.optJSONArray("items").objects().firstOrNull(); val shape = RoundedCornerShape(18.dp)
                    Column(Modifier.weight(1f).fillMaxHeight().clip(shape).background(Brand.Bg).border(1.dp, Brand.Line, shape).clickable(enabled = n != null, onClickLabel = "Show " + g.str("label")) { tap(g.str("k")) }.padding(11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(if (n == null) Modifier.alpha(0.5f) else Modifier) { KindIconBox(g) }
                        Text(g.str("label"), fontWeight = FontWeight.Bold, fontSize = 13.sp, lineHeight = 16.sp, color = if (n == null) Brand.Muted else Brand.Ink)
                        if (count > 0) Text("$count" + (if (g.optBoolean("more")) "+" else "") + " nearby", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Primary)
                        Text(if (n == null) "None mapped nearby" else "Nearest: " + n.str("name") + ", " + about + Near674.dist(n.optDouble("km")), fontSize = 11.5.sp, lineHeight = 15.sp, color = Brand.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PlaceList(g: JSONObject, items: List<NearPlace>, pick: Int?, about: String, tap: (NearPlace) -> Unit, back: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(Brand.Card).border(1.dp, Brand.Line, shape).padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KindIconBox(g); Text(g.str("label"), fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
            Text("All categories", fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = Brand.Primary, modifier = Modifier.clip(RoundedCornerShape(50)).border(1.dp, Brand.Line, RoundedCornerShape(50)).clickable { back() }.padding(horizontal = 13.dp, vertical = 12.dp))
        }
        items.forEach { p ->
            val on = pick == p.index; val s = RoundedCornerShape(14.dp)
            Row(Modifier.fillMaxWidth().clip(s).background(Brand.Bg).border(if (on) 2.dp else 1.dp, if (on) Line else Color.Transparent, s).clickable(onClickLabel = "Show on the circle") { tap(p) }.semantics { selected = on }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    val more = listOfNotNull(p.sub.ifEmpty { null }, p.dir?.let { Near674.way(it) + " of the home" }).joinToString(" · "); if (more.isNotEmpty()) Text(more, fontSize = 11.5.sp, color = Brand.Muted)
                }
                Text(about + Near674.dist(p.km), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary)
            }
        }
        val count = g.optInt("count"); if (count > items.size) Text("The ${items.size} nearest of $count" + (if (g.optBoolean("more")) "+" else "") + ".", fontSize = 11.5.sp, color = Brand.Muted)
    }
}
