package com.landlordspaces.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.18.0: Property Valuation Intelligence in the app. Every estimate, range, confidence and comparable is worked out by the
   server's valuation model from real Landlordspaces evidence; the app never estimates anything itself. */

private fun confLook(c: String): Pair<Color, Color> = when (c.lowercase()) { "high" -> Color(0xFFE7F6EF) to Color(0xFF087D59); "medium" -> Color(0xFFFFF4D6) to Color(0xFF9A6700); else -> Color(0xFFFDECEA) to Color(0xFFB42318) }

@Composable
fun ValuationsScreen(repo: Repo, onBack: () -> Unit, open: (Int) -> Unit, create: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/valuations")) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", "/valuations") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Refresh6.tick) { load() }
    val rows = d?.optJSONArray("valuations").objects(); val reqs = d?.optJSONArray("requests").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { BackTitle("Valuations", "What a property is worth, from real evidence", onBack) }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF1D3A6B), Color(0xFF0F766E)))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("VALUATION INTELLIGENCE", color = Brand.Mint, fontSize = 11.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                        Text("An estimate with its evidence", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                        Text("Each figure comes with a range, a confidence level and the comparable sales and rents behind it.", color = Color.White.copy(alpha = 0.88f), fontSize = 13.5.sp, lineHeight = 19.sp)
                        Button(create, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF1D3A6B)), shape = RoundedCornerShape(22.dp)) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text(" Value a property", fontWeight = FontWeight.Bold) }
                    }
                }
                item { LoadState(d == null && error.isEmpty(), error, d != null && rows.isEmpty(), "No valuations yet. Value one of your listings, or any property by its type and location.") { load() } }
                items(rows, key = { it.optInt("id") }) { v ->
                    val (cb, cf) = confLook(v.str("confidence"))
                    SolidPanel(Modifier.fillMaxWidth().clickable { open(v.optInt("id")) }) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) {
                                if (v.str("photo").isNotEmpty()) AsyncImage(img(v.str("photo")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Icon(Icons.Outlined.Insights, null, tint = Brand.Primary)
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(v.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(v.str("central_text").ifEmpty { "Not enough evidence yet" }, fontWeight = FontWeight.ExtraBold, color = Brand.PrimaryDark, fontSize = 17.sp)
                                if (v.str("range_text").isNotEmpty()) Text(v.str("range_text"), fontSize = 12.sp, color = Glass.Text2)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (v.str("confidence").isNotEmpty()) Pill6(v.str("confidence").replaceFirstChar { it.uppercase() } + " confidence", cb, cf)
                            Pill6("${v.optInt("comps")} comparables", Color(0xFFF1F4F3), Glass.Text2)
                            if (v.optBoolean("stale")) Pill6("Needs refresh", Brand.WarnSoft, Brand.Warn)
                        }
                    }
                }
                if (reqs.isNotEmpty()) {
                    item { SectionHead("Professional valuations") }
                    items(reqs, key = { "r" + it.optInt("id") }) { r ->
                        SolidPanel(Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text(r.str("valuer").ifEmpty { "Valuer" }, fontWeight = FontWeight.Bold, color = Brand.Ink); Text(listOf(r.str("city"), shortDate(r.str("created_at"))).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2) }
                                Pill6(r.str("status_text"))
                            }
                            if (r.optDouble("fee", 0.0) > 0) Text("Fee: " + money(r.optDouble("fee"), r.str("currency")), fontSize = 13.sp, color = Brand.Ink)
                            if (r.optDouble("report_value", 0.0) > 0) Text("Reported value: " + money(r.optDouble("report_value"), r.str("currency")), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.PrimaryDark)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ValuationScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(repo.session.peek("/valuations/$id")?.optJSONObject("valuation")) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.call("GET", "/valuations/$id") }.onSuccess { d = it.optJSONObject("valuation"); error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    fun act(what: String, ok: String) { if (busy) return; busy = true; scope.launch { online { repo.session.fresh("POST", "/valuations/$id/$what") }.onSuccess { r -> note = r.str("message").ifEmpty { ok }; Refresh6.tick++; if (what == "delete") onBack() else load() }.onFailure { note = friendly(it) }; busy = false } }
    LaunchedEffect(id) { load() }
    val v = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(v?.str("title") ?: "Valuation", if (v != null) "Valued " + shortDate(v.str("recalc_at").ifEmpty { v.str("valued_at") }) else "", onBack) }
            if (v == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
            item { NoticeBar(note) { note = "" } }
            item {
                val (cb, cf) = confLook(v.str("confidence"))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ESTIMATED VALUE", fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, color = Glass.Text2)
                    Text(v.str("central_text").ifEmpty { "Not enough evidence yet" }, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp, color = Brand.Deep)
                    if (v.str("low_text").isNotEmpty() && v.str("high_text").isNotEmpty()) {
                        RangeBar(v.optDouble("low"), v.optDouble("central"), v.optDouble("high"))
                        Row { Text(v.str("low_text"), fontSize = 12.5.sp, color = Glass.Text2, modifier = Modifier.weight(1f)); Text(v.str("high_text"), fontSize = 12.5.sp, color = Glass.Text2) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (v.str("confidence").isNotEmpty()) Pill6(v.str("confidence").replaceFirstChar { it.uppercase() } + " confidence", cb, cf)
                        Pill6("${v.optInt("comps")} comparables · ${v.optInt("sales")} sales", Color(0xFFF1F4F3), Glass.Text2)
                    }
                    if (v.str("rent_text").isNotEmpty()) Text("Estimated rent: " + v.str("rent_text") + if (v.str("rent_range_text").isNotEmpty()) "  (" + v.str("rent_range_text") + ")" else "", fontSize = 14.sp, color = Brand.Ink)
                    if (v.str("per_sqm_text").isNotEmpty()) Text("About " + v.str("per_sqm_text") + " per m²", fontSize = 13.5.sp, color = Glass.Text2)
                    if (v.optBoolean("stale")) Text("Newer evidence is available. Recalculate to update this estimate.", fontSize = 13.sp, color = Brand.Warn)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ act("recalc", "Recalculated with the latest evidence.") }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Brand.Primary), shape = RoundedCornerShape(20.dp), enabled = !busy) { Icon(Icons.Outlined.Refresh, null, Modifier.size(17.dp)); Text(" Recalculate") }
                    OutlinedButton({ act("alert", "We will tell you when prices here change.") }, Modifier.weight(1f), shape = RoundedCornerShape(20.dp), enabled = !busy) { Icon(Icons.Outlined.NotificationsActive, null, Modifier.size(17.dp)); Text(" Alert me") }
                }
            }
            val reasons = v.optJSONArray("reasons").strings()
            if (reasons.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text("Why this figure", fontWeight = FontWeight.Bold, color = Brand.Ink); reasons.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text("•", color = Brand.Primary); Text(it, fontSize = 13.5.sp, color = Brand.Ink, lineHeight = 19.sp) } } } }
            val s = v.optJSONObject("subject") ?: JSONObject()
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("The property", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    val facts = listOf("Type" to listOf(s.str("category"), s.str("type")).filter { it.isNotEmpty() }.joinToString(" · "), "Location" to listOf(s.str("area"), s.str("city"), s.str("state"), s.str("country")).filter { it.isNotEmpty() }.joinToString(", "),
                        "Bedrooms" to (if (s.optInt("bedrooms") > 0) "${s.optInt("bedrooms")}" else ""), "Bathrooms" to (if (s.optInt("bathrooms") > 0) "${s.optInt("bathrooms")}" else ""), "Floor area" to (if (s.optDouble("size_sqm", 0.0) > 0) "${s.optDouble("size_sqm").toLong()} m²" else ""),
                        "Land" to (if (s.optDouble("land_sqm", 0.0) > 0) "${s.optDouble("land_sqm").toLong()} m²" else ""), "Condition" to s.str("cond"), "Finish" to s.str("quality"), "Built" to (if (s.optInt("year_built") > 0) "${s.optInt("year_built")}" else "")).filter { it.second.isNotEmpty() }
                    facts.forEach { (k, x) -> Row { Text(k, fontSize = 13.5.sp, color = Glass.Text2, modifier = Modifier.width(110.dp)); Text(x.replaceFirstChar { it.uppercase() }, fontSize = 13.5.sp, color = Brand.Ink) } }
                }
            }
            listOf("sale_comps" to "Comparable sales", "rent_comps" to "Comparable rents").forEach { (k, title) ->
                val cs = v.optJSONArray(k).objects()
                if (cs.isNotEmpty()) {
                    item { SectionHead(title) }
                    items(cs) { c ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).clickable(enabled = c.optInt("property_id") > 0) { openListing(c.optInt("property_id")) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.str("title").ifEmpty { listOf(c.str("area"), c.str("city")).filter { it.isNotEmpty() }.joinToString(", ") }, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(listOf(c.str("kind").replace('_', ' '), shortDate(c.str("date")), if (c.optDouble("distance_km", -1.0) >= 0) String.format("%.1f km away", c.optDouble("distance_km")) else "").filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Glass.Text2)
                            }
                            Text(c.str("price_text"), fontWeight = FontWeight.Bold, color = Brand.PrimaryDark)
                        }
                    }
                }
            }
            val hist = v.optJSONArray("history").objects()
            if (hist.size > 1) item { SolidPanel(Modifier.fillMaxWidth()) { Text("How the estimate has moved", fontWeight = FontWeight.Bold, color = Brand.Ink); Trend(hist.reversed().map { it.optDouble("central", 0.0) }.filter { it > 0 }); hist.take(4).forEach { h -> Text(shortDate(h.str("at")) + " · " + h.str("central_text") + if (h.str("why").isNotEmpty()) " · " + h.str("why") else "", fontSize = 12.5.sp, color = Glass.Text2) } } }
            item { TextButton({ deleting = true }) { Text("Delete this valuation", color = Brand.Danger) } }
            item { Text("This is an automated estimate from Landlordspaces evidence, not a certified valuation. For lending or legal use, book a professional valuer.", fontSize = 12.sp, color = Glass.Text2, lineHeight = 17.sp) }
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete this valuation?") }, text = { Text("It is removed from your valuations.") },
        confirmButton = { TextButton({ deleting = false; act("delete", "") }) { Text("Delete", color = Brand.Danger) } }, dismissButton = { TextButton({ deleting = false }) { Text("Keep") } })
}

@Composable
private fun RangeBar(low: Double, mid: Double, high: Double) {
    val f = if (high > low) ((mid - low) / (high - low)).toFloat().coerceIn(0f, 1f) else 0.5f
    BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
        Box(Modifier.align(Alignment.Center).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brush.horizontalGradient(listOf(Color(0xFFB9E5DD), Brand.Primary, Color(0xFFB9E5DD)))))
        Box(Modifier.offset(x = (maxWidth - 18.dp) * f).size(18.dp).clip(CircleShape).background(Brand.Deep))
    }
}

@Composable
private fun Trend(vals: List<Double>) {
    if (vals.size < 2) return
    val lo = vals.min(); val hi = vals.max(); val span = (hi - lo).takeIf { it > 0 } ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(90.dp)) {
        val p = Path()
        vals.forEachIndexed { i, x -> val px = size.width * i / (vals.size - 1); val py = size.height - (size.height * ((x - lo) / span)).toFloat(); if (i == 0) p.moveTo(px, py) else p.lineTo(px, py) }
        drawPath(p, Brand.Primary, style = Stroke(width = 5f))
        vals.forEachIndexed { i, x -> drawCircle(Brand.Deep, 6f, Offset(size.width * i / (vals.size - 1), size.height - (size.height * ((x - lo) / span)).toFloat())) }
    }
}

@Composable
fun NewValuationScreen(repo: Repo, propertyId: Int, onBack: () -> Unit, made: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/valuations")) }
    LaunchedEffect(Unit) { online { repo.session.call("GET", "/valuations") }.onSuccess { d = it } }
    var prop by remember { mutableStateOf(propertyId) }
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("house") }
    var country by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var beds by remember { mutableStateOf("") }
    var baths by remember { mutableStateOf("") }
    var size by remember { mutableStateOf("") }
    var cond by remember { mutableStateOf("good") }
    var quality by remember { mutableStateOf("standard") }
    var purpose by remember { mutableStateOf("sale") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(d) { if (country.isEmpty()) country = d?.str("country") ?: "" }
    val props = d?.optJSONArray("properties").objects()
    val opts = { k: String -> d?.optJSONArray(k).objects().map { it.str("key") to it.str("label") } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Value a property", "Pick one of your listings, or describe any property", onBack) }
            item { NoticeBar(error, true) { error = "" } }
            if (props.isNotEmpty()) item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("From my listings", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    ChoiceRow(listOf("0" to "Describe by hand") + props.map { it.optInt("id").toString() to it.str("title").take(34) }, prop.toString(), { prop = it.toInt() })
                    if (prop > 0) Text("Its type, size, location and condition come from the listing. Fill anything below to correct it for this valuation.", fontSize = 12.5.sp, color = Glass.Text2)
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("The property", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    LsField(title, { title = it.take(120) }, "Name for this valuation (optional)")
                    if (prop == 0) ChoiceRow(opts("cats"), category, { category = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.weight(1f)) { LsField(country, { country = it.take(40) }, "Country" + if (prop == 0) " *" else "") }; Box(Modifier.weight(1f)) { LsField(state, { state = it.take(40) }, "State") } }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.weight(1f)) { LsField(city, { city = it.take(60) }, "City" + if (prop == 0) " *" else "") }; Box(Modifier.weight(1f)) { LsField(area, { area = it.take(60) }, "Area / estate") } }
                    val num = KeyboardOptions(keyboardType = KeyboardType.Number)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { LsField(beds, { beds = it.filter { c -> c.isDigit() }.take(2) }, "Beds", keyboard = num) }
                        Box(Modifier.weight(1f)) { LsField(baths, { baths = it.filter { c -> c.isDigit() }.take(2) }, "Baths", keyboard = num) }
                        Box(Modifier.weight(1.3f)) { LsField(size, { size = it.filter { c -> c.isDigit() }.take(6) }, "Size m²", keyboard = num) }
                    }
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Condition", fontWeight = FontWeight.Bold, color = Brand.Ink); ChoiceRow(opts("conds"), cond, { cond = it })
                    Text("Finish", fontWeight = FontWeight.Bold, color = Brand.Ink); ChoiceRow(opts("quals"), quality, { quality = it })
                    Text("What is it for?", fontWeight = FontWeight.Bold, color = Brand.Ink); ChoiceRow(opts("purposes"), purpose, { purpose = it })
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.96f)).navigationBarsPadding().imePadding().padding(16.dp)) {
            PrimaryButton("Work out the value", {
                if (busy) return@PrimaryButton
                if (prop == 0 && (country.isBlank() || city.isBlank())) { error = "Please give the country and city."; return@PrimaryButton }
                busy = true; error = ""
                val b = JSONObject().put("title", title.trim()).put("cond", cond).put("quality", quality).put("purpose", purpose)
                if (prop > 0) b.put("property_id", prop) else b.put("category", category)
                listOf("country" to country, "state" to state, "city" to city, "area" to area, "bedrooms" to beds, "bathrooms" to baths, "size_sqm" to size).forEach { (k, x) -> if (x.isNotBlank()) b.put(k, x.trim()) }
                scope.launch { online { repo.session.fresh("POST", "/valuations", b) }.onSuccess { Refresh6.tick++; made(it.optInt("id")) }.onFailure { error = friendly(it) }; busy = false }
            }, enabled = !busy, loading = busy)
        }
    }
}
