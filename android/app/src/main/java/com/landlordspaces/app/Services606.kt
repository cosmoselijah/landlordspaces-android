package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/* v3.21.0: P2P professional services in the app (Express Connect, Pick your pro, the order room and the Pro console).
   The website (the services API) does all matching, escrow and payment; the app shows what it answers and sends taps back.
   Money is described as held only when the server says it is. */

data object ServicesRoute : Screen
data class ServiceRequestRoute(val category: String, val mode: String) : Screen
data class ServiceOrderRoute(val ref: String) : Screen
data object ProConsoleRoute : Screen
data class NavToRoute(val lat: Double, val lng: Double, val title: String) : Screen

/** The native screen for a services address, or null (service companies stay a page). */
fun native606(path: String, category: String, mode: String): Screen? {
    val p = path.trimEnd('/').ifEmpty { "/" }
    return when {
        p == "/services" || p == "/connect" || p == "/services/orders" || p == "app:services" -> ServicesRoute
        p == "/services/request" -> ServiceRequestRoute(category, if (mode == "pick") "pick" else "express")
        p == "/services/pro" -> ProConsoleRoute
        p.startsWith("/services/orders/") -> ServiceOrderRoute(p.removePrefix("/services/orders/").substringBefore("/"))
        p == "/account/escrow" -> EscrowRoute // v3.23.0: Escrow & Service Holds
        p.startsWith("/account/escrow/") && !p.startsWith("/account/escrow/intent") -> EscrowRoomRoute(p.removePrefix("/account/escrow/").substringBefore("/"))
        else -> null
    }
}

private val Amber = Color(0xFFF5B301)
private val AmberInk = Color(0xFF3D2A00)
private fun svcIcon(key: String): ImageVector = when (key) {
    "inspection" -> Icons.Outlined.Search; "plumbing" -> Icons.Outlined.Plumbing; "electrical" -> Icons.Outlined.ElectricalServices
    "carpentry" -> Icons.Outlined.Carpenter; "painting" -> Icons.Outlined.FormatPaint; "cleaning" -> Icons.Outlined.CleaningServices
    "maintenance" -> Icons.Outlined.Handyman; "interior" -> Icons.Outlined.Chair; "architecture" -> Icons.Outlined.Architecture
    "surveying" -> Icons.Outlined.Straighten; "valuation" -> Icons.Outlined.Insights; "legal" -> Icons.Outlined.Gavel
    "relocation", "moving" -> Icons.Outlined.LocalShipping; else -> Icons.Outlined.MiscellaneousServices
}
private val PHASE = mapOf("matching" to "Finding your pro", "matched" to "Matched", "enroute" to "Pro on the way", "work" to "Work in progress", "done" to "Confirm and release", "released" to "Completed", "disputed" to "Disputed", "closed" to "Closed")
private fun mmss(s: Int): String = (maxOf(0, s) / 60).toString() + ":" + (maxOf(0, s) % 60).toString().padStart(2, '0')
private fun cur(j: JSONObject, k: String, c: String): String = if (j.isNull(k)) "" else money(j.optDouble(k), c.ifEmpty { "NGN" })

@SuppressLint("MissingPermission")
private fun oneFix(ctx: Context, done: (Pair<Double, Double>?) -> Unit) = locate(ctx) { f -> done(f.point) }

// ===================================================================== Services home
@Composable
fun ServicesScreen(repo: Repo, onBack: () -> Unit, openRequest: (String, String) -> Unit, openOrder: (String) -> Unit, openPro: () -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var cats by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var mine by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch {
        online { repo.session.callSite("GET", "/api/services/categories") }.onSuccess { cats = it.optJSONArray("categories").objects(); error = "" }.onFailure { if (cats.isEmpty()) error = friendly(it) }
        online { repo.session.callSite("GET", "/api/services/orders") }.onSuccess { mine = it }
    } }
    LaunchedEffect(Refresh6.tick) { load() }
    var work by remember { mutableStateOf<List<JSONObject>>(emptyList()) } // v3.31.0: portfolios
    LaunchedEffect(Unit) { online { repo.session.open("GET", "/portfolios?strip=1") }.onSuccess { work = it.optJSONArray("rows").objects().take(6) } }
    val stripAd = rememberAds(repo.session, "services_strip")
    val online = mine?.optJSONObject("stats")?.optInt("online") ?: 0
    val orders = mine?.optJSONArray("client").objects() + mine?.optJSONArray("pro").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { BackTitle("Services", "Trusted professionals, paid through escrow", onBack) }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0F766E)))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF22C55E)))
                            Text("$online " + (if (online == 1) "professional" else "professionals") + " online now", color = Brand.Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Text("Book a trusted professional in minutes", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, lineHeight = 27.sp)
                        Text("Your payment waits in Landlordspaces escrow until you confirm the job is done.", color = Color.White.copy(alpha = 0.88f), fontSize = 13.5.sp, lineHeight = 19.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ openRequest("", "express") }, colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk), shape = RoundedCornerShape(22.dp)) { Icon(Icons.Outlined.Bolt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Express", fontWeight = FontWeight.Bold) }
                            OutlinedButton({ openRequest("", "pick") }, shape = RoundedCornerShape(22.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)) { Icon(Icons.Outlined.Groups, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Pick your pro", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
                if (stripAd.isNotEmpty()) item { AdPlace(repo.session, "services_strip", ads = stripAd) { t, u -> openWeb(t, u) } }
                if (orders.isNotEmpty()) {
                    item { SectionHead("Your orders") }
                    items(orders, key = { it.str("who") + it.str("ref") }) { o ->
                        SolidPanel(Modifier.fillMaxWidth().clickable { openOrder(o.str("ref")) }) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(o.str("category"), fontWeight = FontWeight.Bold, color = Glass.Text)
                                    Text(o.str("ref") + (if (o.str("where").isNotEmpty()) " · " + o.str("where") else ""), fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Pill6(PHASE[o.str("phase")] ?: o.str("label"), if (o.str("phase") == "disputed") Color(0xFFFDECEA) else Brand.MintSoft, if (o.str("phase") == "disputed") Brand.Danger else Brand.PrimaryDark)
                                    if (!o.isNull("amount")) Text(cur(o, "amount", o.str("currency")), fontSize = 12.sp, color = Glass.Text2)
                                }
                            }
                        }
                    }
                }
                if (work.isNotEmpty()) {
                    item { SectionHead("See their work first", "View all") { Nav621.open(PortfoliosRoute()) } }
                    item { androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(work, key = { it.optInt("id") }) { PfCard(repo, it, Modifier.width(290.dp)) } } }
                }
                item { SectionHead("What do you need?") }
                item { LoadState(cats.isEmpty() && error.isEmpty(), error, false, "") { load() } }
                items(cats.chunked(2)) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { c ->
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Glass.Edge, RoundedCornerShape(16.dp)).clickable { openRequest(c.str("key"), "express") }.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(svcIcon(c.str("key")), null, Modifier.size(20.dp), tint = Brand.Primary) }
                                Text(c.str("name"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Glass.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Bigger job?", fontWeight = FontWeight.Bold, color = Glass.Text)
                        Text("For renovations and work that needs a site visit first, get quotes from several professionals or service companies.", fontSize = 13.sp, color = Glass.Text2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton({ openWeb("Get quotes", "/account/find/professional") }, shape = RoundedCornerShape(20.dp)) { Text("Get quotes") }
                            OutlinedButton({ openWeb("Service companies", "/services/companies") }, shape = RoundedCornerShape(20.dp)) { Text("Companies") }
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.MintSoft).clickable { openPro() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Work, null, tint = Brand.Primary)
                        Column(Modifier.weight(1f)) { Text(if (mine?.optBoolean("isPro") == true) "Open Pro console" else "Are you a professional?", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Go online, get instant jobs near you, get paid to your wallet.", fontSize = 12.5.sp, color = Glass.Text2) }
                        Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
                    }
                }
            }
        }
    }
}

// ===================================================================== Request: Express Connect / Pick your pro
@SuppressLint("MissingPermission")
@Composable
fun ServiceRequestScreen(repo: Repo, category0: String, mode0: String, onBack: () -> Unit, openOrder: (String) -> Unit, openWallet: () -> Unit, onSignIn: (() -> Unit)? = null) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val back = remember { SvcDraft.load(ctx) } // v3.30.11: filled in before signing in
    DisposableEffect(Unit) { onDispose { if (onSignIn == null) SvcDraft.clear(ctx) } }
    var cats by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var cat by rememberSaveable { mutableStateOf(category0) }
    var mode by rememberSaveable { mutableStateOf(mode0) }
    var point by remember { mutableStateOf<Pair<Double, Double>?>(back?.let { if (it.has("lat")) Pair(it.optDouble("lat"), it.optDouble("lng")) else null }) }
    var gpsNote by remember { mutableStateOf(if (point != null) "Location set" else "") }
    var city by rememberSaveable { mutableStateOf(back?.str("city").orEmpty()) }
    var address by rememberSaveable { mutableStateOf(back?.str("address").orEmpty()) }
    var desc by rememberSaveable { mutableStateOf(back?.str("description").orEmpty()) }
    val wanted = back?.optInt("provider_id") ?: 0
    var list by remember { mutableStateOf<JSONObject?>(null) }
    var listErr by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf("best") }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var needFunds by remember { mutableStateOf(false) }
    var fund by remember { mutableStateOf<Pair<JSONObject, Double>?>(null) } // v3.26.0: FundEscrowSheet when the wallet is short
    var lastBody by remember { mutableStateOf<JSONObject?>(null) }
    var scanning by remember { mutableStateOf(false) } // v3.30.29: Express Connect live scan
    var scanDone by remember { mutableStateOf<JSONObject?>(null) }
    val idem = remember { java.util.UUID.randomUUID().toString().take(18) }
    LaunchedEffect(Unit) { online { repo.session.callSite("GET", "/api/services/categories") }.onSuccess { cats = it.optJSONArray("categories").objects() } }
    // v3.30.13: the address and town are filled in from the position; words typed by hand are never replaced
    var autoAddr by rememberSaveable { mutableStateOf("") }
    var autoCity by rememberSaveable { mutableStateOf("") }
    fun fillHere(p: Pair<Double, Double>) { scope.launch {
        gpsNote = "Finding the address…"
        online { repo.session.open("GET", "/place/here?lat=" + p.first + "&lng=" + p.second) }.onSuccess { h ->
            if (h.optBoolean("found")) {
                if (h.str("address").isNotEmpty() && (address.isBlank() || address == autoAddr)) { address = h.str("address"); autoAddr = address }
                if (h.str("city").isNotEmpty() && (city.isBlank() || city == autoCity)) { city = h.str("city"); autoCity = city }
                gpsNote = "Address found. Change it if needed."
            } else gpsNote = "Location set. Add the address or a landmark."
        }.onFailure { gpsNote = "Location set. Add the address or a landmark." }
    } }
    fun gps() { gpsNote = "Finding you…"; oneFix(ctx) { p -> if (p != null) { point = p; fillHere(p) } else gpsNote = "We could not get your location. Type the city instead." } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) gps() else gpsNote = "Location is off. Type the city instead." }
    LaunchedEffect(Unit) { if (back == null && onSignIn == null) { if (LocationSync.granted(ctx)) gps() else ask.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) } }
    // the live list: refreshed every 15 seconds while the screen is open
    LaunchedEffect(cat, point, city) {
        while (true) {
            if (cat.isNotEmpty() && (point != null || city.isNotBlank())) {
                val q = "category=" + Uri.encode(cat) + (point?.let { "&lat=" + it.first + "&lng=" + it.second } ?: "") + (if (city.isNotBlank()) "&city=" + Uri.encode(city.trim()) else "")
                online { repo.session.callSite("GET", "/api/services/pros?$q") }.onSuccess { list = it; listErr = "" }.onFailure { listErr = friendly(it) }
            }
            delay(15000)
        }
    }
    val d = list; val c = d?.str("currency") ?: ""
    val pros = d?.optJSONArray("pros").objects().let { a -> when (sort) { "price" -> a.sortedBy { it.optDouble("price") }; "rating" -> a.sortedByDescending { if (it.isNull("rating")) 0.0 else it.optDouble("rating") }; "near" -> a.sortedBy { if (it.isNull("km")) 1e9 else it.optDouble("km") }; "fast" -> a.sortedBy { if (it.isNull("response_s")) 1e9 else it.optDouble("response_s") }; else -> a } }
    val range = d?.optJSONObject("range")
    fun body(extra: JSONObject.() -> Unit) = JSONObject().put("idem_key", idem + mode + System.currentTimeMillis() / 60000).put("category", cat).put("description", desc.trim()).put("address", address.trim()).put("city", city.trim())
        .apply { point?.let { put("lat", it.first).put("lng", it.second) } }.apply(extra)
    fun send(path: String, b: JSONObject) {
        val dept = cats.firstOrNull { it.str("key") == cat }?.str("dept") ?: "pro"
        if (dept == "pro" && desc.trim().length < 10) { notice = "Describe the work in a sentence or two."; return }
        if (onSignIn != null) { SvcDraft.save(ctx, JSONObject(b.toString()).put("mode", mode)); onSignIn(); return } // everything is filled in: signing in is the last step
        busy = true; notice = ""; needFunds = false; lastBody = b
        scope.launch { online { repo.session.callSite("POST", path, b) }.onSuccess { busy = false; SvcDraft.clear(ctx); openOrder(it.str("ref")) }.onFailure { busy = false; notice = friendly(it); needFunds = notice.contains("wallet needs", true) } }
    }
    // v3.30.29: tapping Express runs a live scan at the pin, shows the count, then connects to the best match.
    fun scanConnect() {
        if (cat.isEmpty()) { notice = "Choose a service first."; return }
        if (point == null && city.isBlank()) { notice = "Set the place: use your location or type the city."; return }
        val dept = cats.firstOrNull { it.str("key") == cat }?.str("dept") ?: "pro"
        if (dept == "pro" && desc.trim().length < 10) { notice = "Describe the work in a sentence or two."; return }
        scanDone = null; scanning = true
        scope.launch {
            val q = "category=" + Uri.encode(cat) + (point?.let { "&lat=" + it.first + "&lng=" + it.second } ?: "") + (if (city.isNotBlank()) "&city=" + Uri.encode(city.trim()) else "")
            delay(650) // let the radar breathe so the scan reads as real
            online { repo.session.callSite("GET", "/api/services/pros?$q") }.onSuccess { r ->
                list = r; listErr = ""
                if (r.optInt("online") > 0) { scanDone = r; delay(950); scanning = false; scanDone = null; send("/api/services/express", body { }) }
                else scanDone = r
            }.onFailure { scanning = false; scanDone = null; notice = friendly(it) }
        }
    }
    fund?.let { (draft, total) -> FundEscrowSheet(repo, draft, total, c.ifEmpty { "NGN" }, { ref -> fund = null; needFunds = false; openOrder(ref) }) { fund = null } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(cats.firstOrNull { it.str("key") == cat }?.str("name") ?: "Request a professional", "Money is held in escrow before anyone is contacted", onBack) }
            if (back != null && onSignIn == null) item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)).background(Brand.Line)) { Box(Modifier.fillMaxWidth(0.9f).height(8.dp).clip(RoundedCornerShape(9.dp)).background(Brush.horizontalGradient(listOf(Brand.Primary, Amber)))) }
                    Text("You are signed in. One tap left.", fontWeight = FontWeight.ExtraBold, color = Glass.Text)
                    Text(if (mode == "express") "Check the price range, then tap Express Connect." else if (wanted > 0 && list != null && pros.none { it.optInt("id") == wanted }) "The professional you chose is not online right now. Choose another, or use Express Connect." else "Tap Connect next to your professional, first in the list below.", fontSize = 13.5.sp, color = Glass.Text2)
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("1. Service", fontWeight = FontWeight.Bold, color = Glass.Text)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        cats.forEach { k -> val on = k.str("key") == cat
                            Row(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Brand.Primary else Color.White).border(1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(20.dp)).clickable { cat = k.str("key"); list = null }.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(svcIcon(k.str("key")), null, Modifier.size(16.dp), tint = if (on) Color.White else Brand.Primary); Text(k.str("name"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Brand.Ink) } }
                    }
                    Text("2. Where", fontWeight = FontWeight.Bold, color = Glass.Text)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton({ if (LocationSync.granted(ctx)) gps() else ask.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)) }, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.MyLocation, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Use my location") }
                        Text(gpsNote, fontSize = 12.sp, color = Glass.Text2)
                    }
                    OutlinedTextField(address, { address = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Address or landmark") }, singleLine = true)
                    OutlinedTextField(city, { city = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("City") }, singleLine = true)
                    Text("Your exact address is shared only with the professional who accepts.", fontSize = 12.sp, color = Glass.Text2)
                    Text("3. The job", fontWeight = FontWeight.Bold, color = Glass.Text)
                    OutlinedTextField(desc, { desc = it.take(1500) }, Modifier.fillMaxWidth(), label = { Text("What needs doing?") }, minLines = 3)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFFE9EFEE)).padding(4.dp)) {
                    listOf("express" to "Express Connect", "pick" to "Pick your pro").forEach { (k, l) -> val on = mode == k
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color.White else Color.Transparent).clickable { mode = k }.padding(vertical = 11.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (k == "express") Icons.Outlined.Bolt else Icons.Outlined.Groups, null, Modifier.size(17.dp), tint = Brand.Ink); Spacer(Modifier.width(6.dp)); Text(l, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink) } }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if ((d?.optInt("online") ?: 0) > 0) Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFF16A34A)))
                    Text(when { cat.isEmpty() -> "Choose a service to see who is online."; point == null && city.isBlank() -> "Set the place to see who is online."; d == null -> listErr.ifEmpty { "Loading…" }
                        (d.optInt("online")) > 0 -> d.optInt("online").toString() + (if (d.optInt("online") == 1) " professional is" else " professionals are") + " online near this place"; else -> "Nobody is online for this near this place right now." }, fontSize = 13.sp, color = Glass.Text2)
                }
            }
            if (notice.isNotEmpty()) item { NoticeBar(notice, true) { notice = "" } }
            if (needFunds) item {
                // the order costs more than Available: pay it with Split-Pay or Card/Bank through the Wallet Engine, or top up first
                val b = lastBody
                val total = if (b != null && b.has("provider_id")) pros.firstOrNull { it.optInt("id") == b.optInt("provider_id") }?.optDouble("price") ?: 0.0 else range?.optDouble("max") ?: 0.0
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (b != null && total > 0) PrimaryButton("Pay with Split-Pay or card", { fund = Pair(JSONObject(b.toString()).put("kind", "p2p").put("mode", mode), total); notice = "" }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Lock)
                    OutlineButton("Add money to my wallet", openWallet, Modifier.fillMaxWidth())
                }
            }
            if (mode == "express") {
                if (range != null) item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFF5D1)).border(1.dp, Color(0xFFF6DC7A), RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("PRICE RANGE RIGHT NOW", fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = AmberInk)
                        Text(if (range.optDouble("min") == range.optDouble("max")) money(range.optDouble("min"), c) else money(range.optDouble("min"), c) + " – " + money(range.optDouble("max"), c), fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = AmberInk)
                        Text(money(range.optDouble("max"), c) + " is set aside in escrow; the difference to your professional's price comes straight back.", fontSize = 12.5.sp, color = AmberInk, lineHeight = 17.sp)
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Your job goes to the best online professional first.", "Each has 45 seconds to accept; if not, it moves to the next one.", "Nobody accepts? All the money comes back.").forEach { Text("•  $it", fontSize = 13.sp, color = Glass.Text2) }
                    }
                }
                item { Button({ scanConnect() }, Modifier.fillMaxWidth().height(54.dp), enabled = !busy && !scanning && cat.isNotEmpty() && (point != null || city.isNotBlank()), shape = RoundedCornerShape(27.dp), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk)) {
                    if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = AmberInk, strokeWidth = 2.dp) else { Icon(Icons.Outlined.Bolt, null); Spacer(Modifier.width(8.dp)); Text("Express Connect", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) } } }
            } else {
                item { ChoiceRow(listOf("best" to "Best match", "price" to "Lowest price", "rating" to "Top rated", "near" to "Nearest", "fast" to "Fastest response"), sort, { sort = it }) }
                if (d != null && pros.isEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text("No professional is online for this right now. Check back soon, or get quotes.", color = Glass.Text2, fontSize = 13.5.sp) } }
                items(if (wanted > 0) pros.sortedByDescending { it.optInt("id") == wanted } else pros, key = { it.optInt("id") }) { p -> ProRow(p, c, "Connect", busy) { send("/api/services/connect", body { put("provider_id", p.optInt("id")) }) } }
            }
            if (d != null && !d.isNull("wallet")) item { Text("Wallet: " + money(d.optDouble("wallet"), c), fontSize = 13.sp, color = Glass.Text2) }
        }
        if (scanning) ServiceScanOverlay(found = scanDone, categoryName = cats.firstOrNull { it.str("key") == cat }?.str("name") ?: "this",
            onPick = { scanning = false; scanDone = null; mode = "pick" },
            onQuotes = { scanning = false; scanDone = null; Nav621.open(WebRoute("Get quotes", "/account/find/professional")) },
            onClose = { scanning = false; scanDone = null })
    }
}

/** v3.30.29: the Express Connect scanning wizard — a radar sweep, the live count, then connect; or a clear "nobody online" with next steps. */
@Composable
private fun ServiceScanOverlay(found: JSONObject?, categoryName: String, onPick: () -> Unit, onQuotes: () -> Unit, onClose: () -> Unit) {
    val none = found != null && found.optInt("online") == 0
    val pulse = rememberInfiniteTransition(label = "scan")
    val w1 by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "w1")
    val w2 by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, delayMillis = 730, easing = LinearEasing)), label = "w2")
    val w3 by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2200, delayMillis = 1460, easing = LinearEasing)), label = "w3")
    Box(Modifier.fillMaxSize().background(Color(0x8C041F1C)).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { if (none) onClose() }, contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 360.dp).fillMaxWidth().padding(24.dp).clip(RoundedCornerShape(24.dp)).background(Color.White).padding(26.dp)
            .clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
                if (!none) listOf(w1, w2, w3).forEach { w -> Box(Modifier.size(118.dp).graphicsLayer { val s = 0.42f + w * 0.58f; scaleX = s; scaleY = s; alpha = (1f - w) * 0.9f }.clip(CircleShape).background(Color.Transparent).border(2.dp, Amber, CircleShape)) }
                Box(Modifier.size(56.dp).clip(CircleShape).background(if (none) Color(0xFFFDE8E8) else Amber), contentAlignment = Alignment.Center) {
                    Icon(if (none) Icons.Outlined.SearchOff else Icons.Outlined.Bolt, null, Modifier.size(28.dp), tint = if (none) Color(0xFFB91C1C) else AmberInk)
                }
            }
            Text(if (none) "Nobody is online right now" else if (found != null) "Found " + found.optInt("online") + " " + (if (found.optInt("online") == 1) "professional" else "professionals") else "Scanning near you…",
                fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink, textAlign = TextAlign.Center)
            Text(if (none) "No professional is online for $categoryName near this place yet. Try picking a pro, or get quotes." else if (found != null) "Connecting you to the best match…" else "Checking which professionals are online for this job right now.",
                fontSize = 14.sp, lineHeight = 20.sp, color = Glass.Text2, textAlign = TextAlign.Center)
            if (none) Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onPick, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(24.dp), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk)) { Icon(Icons.Outlined.Groups, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Pick your pro", fontWeight = FontWeight.Bold) }
                OutlineButton("Get quotes", onQuotes, Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(22.dp)).clickable { onClose() }, contentAlignment = Alignment.Center) { Text("Close", fontWeight = FontWeight.Bold, color = Glass.Text2) }
            }
        }
    }
}

@Composable
private fun ProRow(p: JSONObject, c: String, label: String, busy: Boolean, onTap: () -> Unit) {
    SolidPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box { Avatar(p.str("avatar"), p.str("name"), 46.dp); Box(Modifier.align(Alignment.BottomEnd).size(12.dp).clip(CircleShape).background(Color.White).padding(2.dp).clip(CircleShape).background(Color(0xFF16A34A))) }
            Column(Modifier.weight(1f).clickable(onClickLabel = "View profile") { Nav621.open(ProProfileRoute(p.optInt("id"))) }, verticalArrangement = Arrangement.spacedBy(2.dp)) { // v3.28.0: tap for the Pro profile
                Row(verticalAlignment = Alignment.CenterVertically) { Text(p.str("name"), fontWeight = FontWeight.Bold, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); if (p.optBoolean("verified")) Icon(Icons.Filled.Verified, "Verified", Modifier.padding(start = 4.dp).size(15.dp), tint = Brand.Primary) }
                Text(p.optInt("jobs").toString() + (if (p.optInt("jobs") == 1) " job" else " jobs") + " · " + (if (p.isNull("completion")) "New" else p.optDouble("completion").toString() + "% completion") + " · " + p.str("response") + " response", fontSize = 11.5.sp, color = Glass.Text2)
                native679(p.str("portfolio"))?.let { r -> Text("See their work", color = Brand.Primary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { Nav621.open(r) }.padding(vertical = 4.dp)) } // v3.31.0
                Text((if (p.isNull("rating")) "No ratings yet" else "★ " + p.optDouble("rating") + " (" + p.optInt("ratings") + ")") + (if (p.isNull("km")) "" else " · " + p.optDouble("km") + " km · ~" + p.optInt("eta_min") + " min"), fontSize = 11.5.sp, color = Glass.Text2)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(money(p.optDouble("price"), c), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 15.sp)
                Text(p.str("price_label"), fontSize = 10.5.sp, color = Glass.Text2)
                Button(onTap, enabled = !busy, shape = RoundedCornerShape(18.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp), colors = ButtonDefaults.buttonColors(containerColor = Brand.Primary)) { Text(label, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

// ===================================================================== Order room
@SuppressLint("MissingPermission")
@Composable
fun ServiceOrderScreen(repo: Repo, ref: String, onBack: () -> Unit, navigate: (Double, Double, String) -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var left by remember { mutableIntStateOf(-1) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var askRelease by remember { mutableStateOf(false) }
    var askCancel by remember { mutableStateOf(false) }
    var askDispute by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf("") }
    var stars by remember { mutableIntStateOf(5) }
    var rated by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.callSite("GET", "/api/services/orders/" + Uri.encode(ref)) }.onSuccess { d = it.optJSONObject("order"); error = ""
        val o = d!!; left = o.optJSONObject("setoff")?.optInt("seconds_left") ?: o.optJSONObject("offer")?.optInt("seconds_left") ?: -1 }.onFailure { if (d == null) error = friendly(it) } } }
    fun act(path: String, b: JSONObject = JSONObject(), ok: String = "") { scope.launch { online { repo.session.callSite("POST", "/api/services/orders/" + Uri.encode(ref) + "/" + path, b) }.onSuccess { r -> if (ok.isNotEmpty()) notice = ok; if (r.str("ref").isNotEmpty() && r.str("ref") != ref) notice = "Started again as " + r.str("ref") + ". Open it from Services."; load() }.onFailure { notice = friendly(it); load() } } }
    LaunchedEffect(Unit) { while (true) { load(); delay(5000) } }
    LaunchedEffect(left) { if (left > 0) { delay(1000); left -= 1 } }
    val o = d
    // the professional shares their position with this client while on the way (every 10 seconds)
    val sharing = o != null && o.str("who") == "pro" && o.str("phase") == "enroute"
    DisposableEffect(sharing) {
        var l: LocationListener? = null
        if (sharing && LocationSync.granted(ctx)) {
            val lm = ctx.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            var last = 0L
            l = LocationListener { loc -> if (System.currentTimeMillis() - last > 10000) { last = System.currentTimeMillis(); scope.launch { online { repo.session.callSite("POST", "/api/services/orders/" + Uri.encode(ref) + "/loc", JSONObject().put("lat", loc.latitude).put("lng", loc.longitude)) } } } }
            try { lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000L, 10f, l!!); try { lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 10000L, 20f, l!!) } catch (e: Exception) { } } catch (e: Exception) { notice = "Turn on location so your client can follow you." }
            onDispose { try { lm.removeUpdates(l!!) } catch (e: Exception) { } }
        } else onDispose { }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u == null) return@rememberLauncherForActivityResult
        sending = true
        scope.launch {
            val f = try { Drafts.addPhoto(ctx, u)?.let { File(it) } } catch (e: Exception) { null }
            if (f == null) { notice = "That photo could not be read."; sending = false; return@launch }
            online { repo.session.siteUpload("/api/services/orders/" + Uri.encode(ref) + "/message", "files", f, "image/jpeg", text.trim()) }.onSuccess { text = ""; load() }.onFailure { notice = friendly(it) }
            try { f.delete() } catch (e: Exception) { }
            sending = false
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(o?.optJSONObject("category")?.str("name") ?: "Order", ref, onBack) }
            item { LoadState(o == null && error.isEmpty(), error, false, "") { load() } }
            if (o != null) {
                val esc = o.optJSONObject("escrow") ?: JSONObject(); val who = o.str("who"); val ph = o.str("phase"); val can = o.optJSONObject("can") ?: JSONObject()
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (esc.str("state") == "review") Color(0xFFFFF7ED) else Color(0xFFECFDF5)).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(Icons.Outlined.Shield, null, tint = Color(0xFF065F46))
                        Column { Text(cur(esc, "amount", esc.str("currency")), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color(0xFF065F46)); Text(esc.str("label"), fontSize = 12.sp, color = Color(0xFF065F46)) }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        o.optJSONArray("steps").objects().forEach { s -> val st = s.str("state")
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(when (st) { "done" -> Brand.Primary; "now" -> Amber; "bad" -> Brand.Danger; else -> Brand.Line }))
                                Text(s.str("label"), fontSize = 10.5.sp, lineHeight = 12.sp, fontWeight = if (st == "now" || st == "bad") FontWeight.Bold else FontWeight.Normal, color = if (st == "off") Glass.Text2 else Glass.Text)
                            } }
                    }
                }
                if (notice.isNotEmpty()) item { NoticeBar(notice) { notice = "" } }
                item {
                    val off = o.optJSONObject("offer"); val pro = o.optJSONObject("pro")
                    val msg = when (ph) {
                        "matching" -> if (off != null) (if (who == "pro") "You have an offer for this job." else "Waiting for " + off.str("to") + " to accept.") else if (o.str("mode") == "pick") "The professional did not accept. Your money is still in escrow. Pick another on the website list, or cancel for a full refund." else "Finding the next online professional…"
                        "matched" -> if (who == "pro") "Set off within the time shown, then tap \"I'm on my way\"." else (pro?.str("name") ?: "Your pro") + " accepted. They must set off in time, or the order is cancelled and refunded."
                        "enroute" -> if (who == "pro") "Your location is shared with this client until you start the work." else (pro?.str("name") ?: "Your pro") + " is on the way."
                        "work" -> if (who == "pro") "Work in progress. Mark the job done when you finish." else "Work in progress. When you are happy, release the payment."
                        "done" -> if (who == "pro") "The client releases the payment (or it is released automatically after " + o.optInt("autoHours") + " hours)." else "Your professional marked the job done. Release the payment, or raise a dispute."
                        "released" -> "Completed. The payment was released to the professional."
                        "disputed" -> "Disputed. The payment stays in escrow until our team decides."
                        else -> if (o.str("status") == "unfulfilled") "No professional accepted. Your money is back in your wallet." else "This order was closed. Any money held was returned to the client."
                    }
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text(PHASE[ph] ?: o.str("label"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Glass.Text)
                        Text(msg, fontSize = 13.5.sp, color = Glass.Text2, lineHeight = 19.sp)
                        if (left >= 0 && (ph == "matched" || off != null)) Text((if (ph == "matched") "Must set off within " else "Time to accept ") + mmss(left), fontWeight = FontWeight.Bold, color = AmberInk, fontSize = 16.sp)
                        val t = o.optJSONObject("tracking")
                        if (t != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Outlined.Navigation, null, Modifier.size(16.dp), tint = Color(0xFF2563EB)); Text(t.optDouble("km").toString() + " km away · about " + t.optInt("eta_min") + " min" + (if (t.optBoolean("live")) " (live traffic)" else " (estimate)"), fontSize = 13.sp, color = Glass.Text) }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val off = o.optJSONObject("offer")
                        if (who == "pro" && off != null && !off.isNull("invite_id")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ scope.launch { online { repo.session.callSite("POST", "/api/services/pro/offers/" + off.optInt("invite_id") + "/accept", JSONObject()) }.onFailure { notice = friendly(it) }; load() } }, Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk)) { Text("Accept", fontWeight = FontWeight.Bold) }
                            OutlinedButton({ scope.launch { online { repo.session.callSite("POST", "/api/services/pro/offers/" + off.optInt("invite_id") + "/decline", JSONObject()) }; load() } }, Modifier.weight(1f)) { Text("Decline") }
                        }
                        if (can.optBoolean("setoff")) PrimaryButton("I'm on my way", { act("setoff", ok = "On your way. Your client can follow you.") }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Navigation)
                        if (who == "pro" && !o.isNull("lat") && ph in listOf("matched", "enroute")) OutlinedButton({ navigate(o.optDouble("lat"), o.optDouble("lng"), o.str("address").ifEmpty { "Client" }) }, Modifier.fillMaxWidth()) { Icon(Icons.Outlined.Directions, null); Spacer(Modifier.width(6.dp)); Text("Navigate to the client") }
                        if (can.optBoolean("arrive")) PrimaryButton("I've arrived — start work", { act("arrive", ok = "Work started.") }, Modifier.fillMaxWidth())
                        if (can.optBoolean("report")) OutlinedButton({ Nav621.open(PageRoute("Inspection report", o.str("report_url"))) }, Modifier.fillMaxWidth()) { Text("Send the inspection report") }
                        if (can.optBoolean("finish")) PrimaryButton("Mark job done", { act("finish", ok = "Marked done. The client will release the payment.") }, Modifier.fillMaxWidth())
                        if (can.optBoolean("release")) Button({ askRelease = true }, Modifier.fillMaxWidth().height(52.dp), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk), shape = RoundedCornerShape(26.dp)) { Icon(Icons.Outlined.Check, null); Spacer(Modifier.width(6.dp)); Text("Job done — release payment", fontWeight = FontWeight.ExtraBold) }
                        if (can.optBoolean("dispute")) OutlinedButton({ askDispute = true }, Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand.Danger)) { Icon(Icons.Outlined.Report, null); Spacer(Modifier.width(6.dp)); Text("Raise dispute") }
                        if (can.optBoolean("cancel")) OutlinedButton({ askCancel = true }, Modifier.fillMaxWidth()) { Text("Cancel order (full refund)") }
                        // v3.28.0: report a problem with this job to the Report Center (no email)
                        Text("Report an issue", color = Glass.Text2, fontSize = 13.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                            modifier = Modifier.clickable { Nav621.open(ReportSubmitRoute("service", ref, ref)) }.padding(vertical = 8.dp))
                        if (can.optBoolean("again")) Button({ act("again", JSONObject().put("mode", "express")) }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk)) { Icon(Icons.Outlined.Bolt, null); Spacer(Modifier.width(6.dp)); Text("Try Express again", fontWeight = FontWeight.Bold) }
                        if (ph == "released" && who == "client" && !rated) SolidPanel(Modifier.fillMaxWidth()) {
                            Text("Rate your professional", fontWeight = FontWeight.Bold, color = Glass.Text)
                            Row { (1..5).forEach { n -> Icon(if (n <= stars) Icons.Outlined.Star else Icons.Outlined.StarBorder, "$n stars", Modifier.size(44.dp).clickable { stars = n }.padding(6.dp), tint = Color(0xFFA16207)) } }
                            PrimaryButton("Send rating", { act("rate", JSONObject().put("stars", stars), "Thank you for rating."); rated = true }, Modifier.fillMaxWidth())
                        }
                    }
                }
                val person = if (who == "client") o.optJSONObject("pro") else o.optJSONObject("client")
                if (person != null) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text(if (who == "client") "Your professional" else "Client", fontSize = 12.sp, color = Glass.Text2)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Avatar(person.str("avatar"), person.str("name"), 44.dp)
                            Column(Modifier.weight(1f)) {
                                Text(person.str("name"), fontWeight = FontWeight.Bold, color = Glass.Text)
                                if (who == "client") Text(person.optInt("jobs").toString() + " jobs · " + (if (person.isNull("completion")) "New" else person.optDouble("completion").toString() + "%") + (if (person.isNull("rating")) "" else " · ★ " + person.optDouble("rating")), fontSize = 12.sp, color = Glass.Text2)
                            }
                            if (person.str("phone").isNotEmpty()) IconButton({ ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + person.str("phone")))) }) { Icon(Icons.Outlined.Call, "Call", tint = Brand.Primary) }
                        }
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("The job", fontWeight = FontWeight.Bold, color = Glass.Text)
                        Text(o.str("description").ifEmpty { "No description." }, fontSize = 13.5.sp, color = Glass.Text)
                        if (o.str("address").isNotEmpty()) Text(o.str("address"), fontSize = 12.5.sp, color = Glass.Text2)
                    }
                }
                item { SectionHead("Chat") }
                val msgs = o.optJSONArray("messages").objects()
                if (msgs.isEmpty()) item { Text(if (can.optBoolean("chat")) "No messages yet." else "Chat opens once a professional accepts.", fontSize = 13.sp, color = Glass.Text2) }
                items(msgs, key = { it.optInt("id") }) { m -> val me = m.optBoolean("mine")
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (me) Alignment.End else Alignment.Start) {
                        Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(14.dp)).background(if (me) Brand.MintSoft else Color.White).padding(10.dp)) {
                            Text((if (me) "You" else m.str("name")) + " · " + m.str("at").drop(11).take(5), fontSize = 10.5.sp, color = Glass.Text2)
                            Text(m.str("body"), fontSize = 14.sp, color = Glass.Text)
                            m.optJSONArray("files").objects().forEach { f -> if (f.str("kind") == "image") AsyncImage(img(f.str("url")), f.str("name"), Modifier.padding(top = 6.dp).size(160.dp, 110.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) else Text("📄 " + f.str("name"), fontSize = 13.sp, color = Brand.Primary, modifier = Modifier.clickable { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SITE + f.str("url")))) }) }
                        }
                    }
                }
                if (can.optBoolean("chat")) item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        IconButton({ pick.launch("image/*") }, enabled = !sending) { Icon(Icons.Outlined.AttachFile, "Attach a photo") }
                        OutlinedTextField(text, { text = it.take(2000) }, Modifier.weight(1f), placeholder = { Text("Message") }, maxLines = 4)
                        IconButton({ if (text.isNotBlank()) { sending = true; val t = text.trim(); scope.launch { online { repo.session.callSite("POST", "/api/services/orders/" + Uri.encode(ref) + "/message", JSONObject().put("text", t)) }.onSuccess { text = ""; load() }.onFailure { notice = friendly(it) }; sending = false } } }, enabled = !sending) { Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = Brand.Primary) }
                    }
                }
            }
        }
    }
    if (askRelease && o != null) GlassRelease(repo, "Release the payment?", cur(o.optJSONObject("escrow") ?: JSONObject(), "amount", o.optJSONObject("escrow")?.str("currency") ?: "") + " goes to " + (o.optJSONObject("pro")?.str("name") ?: "your professional") + ". This cannot be undone.", "Release payment",
        { askRelease = false }, { askRelease = false; notice = "Payment released. Thank you!"; load() }) { p -> repo.session.callSite("POST", "/api/services/orders/" + Uri.encode(ref) + "/release", JSONObject().put("pin", p)) }
    if (askCancel) GlassAction("Cancel this order?", "The money held comes straight back to your wallet.", "Yes, cancel", { askCancel = false; act("cancel", ok = "Cancelled. Your money is back in your wallet.") }, { askCancel = false }, danger = true, cancel = "Keep it")
    if (askDispute) GlassAction("What is wrong?", "The payment stays in escrow until our team decides.", "Send dispute", { askDispute = false; act("dispute", JSONObject().put("reason", why.trim()), "Dispute sent. The payment stays in escrow until our team decides."); why = "" }, { askDispute = false },
        danger = true, icon = Gi.Flag, cancel = "Back", enabled = why.trim().length >= 10) { GlassField(why, { why = it.take(1000) }, "At least a sentence", lines = 3) }
}

// ===================================================================== Pro console
@SuppressLint("MissingPermission")
@Composable
fun ProConsoleScreen(repo: Repo, onBack: () -> Unit, openOrder: (String) -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var on by remember { mutableStateOf(false) }
    var here by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val seen = remember { HashSet<Int>() }
    fun load() { scope.launch { online { repo.session.callSite("GET", "/api/services/pro") }.onSuccess { j -> d = j; error = ""; j.optJSONObject("presence")?.let { if (it.has("stay")) ProOnline.follow(ctx, it.optBoolean("stay")) }; if (tick == 0) on = ProOnline.isOn(ctx)
        j.optJSONArray("offers").objects().forEach { if (seen.add(it.optInt("invite_id"))) { try { android.media.RingtoneManager.getRingtone(ctx, android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION))?.play() } catch (e: Exception) { } } } }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Unit) { while (true) { load(); delay(5000); tick++ } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    // v3.30.6: the switch stays on until the professional switches it off (a background service keeps them online, see OnlineService.kt)
    val askNotes = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { ProOnline.load(ctx); on = ProOnline.on.value }
    LaunchedEffect(ProOnline.on.value) { on = ProOnline.on.value; if (ProOnline.note.value.isNotEmpty()) notice = ProOnline.note.value }
    fun setOn(v: Boolean) {
        tick++
        if (v) {
            if (!LocationSync.granted(ctx)) ask.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
            if (android.os.Build.VERSION.SDK_INT >= 33) askNotes.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            ProOnline.goOnline(ctx); on = true
            scope.launch { online { repo.session.callSite("POST", "/api/services/pro/beat", JSONObject().put("online", true).put("sticky", true)) }.onSuccess { ProOnline.setTold(ctx) }.onFailure { if (it is ApiError && it.status == 400) { notice = friendly(it); ProOnline.goOffline(ctx, notice); on = false } else notice = "You will be online as soon as there is a connection." }; load() }
        } else { ProOnline.goOffline(ctx); on = false; scope.launch { delay(800); load() } }
    }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Pro console", j?.str("name") ?: "", onBack) }
            item { LoadState(j == null && error.isEmpty(), error, false, "") { load() } }
            if (notice.isNotEmpty()) item { NoticeBar(notice, true) { notice = "" } }
            if (j != null && !j.optBoolean("joined")) item {
                SolidPanel(Modifier.fillMaxWidth()) { Text("Join as a professional", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Set up your services, prices and areas, then go online here.", fontSize = 13.sp, color = Glass.Text2); PrimaryButton("Set up my profile", { openWeb("Professional profile", "/account/connect") }, Modifier.fillMaxWidth()) }
            }
            if (j != null && j.optBoolean("joined")) {
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (on) Color(0xFFECFDF5) else Color.White).border(1.dp, Glass.Edge, RoundedCornerShape(20.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(if (on) Color(0xFF16A34A) else Color(0xFF9CA3AF)))
                        Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(if (on) "Online" else "Offline", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Glass.Text); Text(if (on) "You stay online until you switch off, even with the app closed." else "Go online to receive instant jobs near you.", fontSize = 12.sp, color = Glass.Text2) }
                        Switch(on, { setOn(it) }, enabled = j.optBoolean("verified"))
                    }
                }
                if (!j.optBoolean("verified")) item { NoticeBar("Verify your identity to go online.", true) }
                item {
                    val f = j.optJSONObject("figures") ?: JSONObject()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(f.optInt("jobs").toString() to "Jobs", (if (f.isNull("completion")) "New" else f.optDouble("completion").toString() + "%") to "Completion", f.str("response") to "Response", (if (f.isNull("rating")) "—" else f.optDouble("rating").toString()) to "Rating").forEach { (v, l) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color.White).padding(10.dp)) { Text(v, fontWeight = FontWeight.ExtraBold, color = Glass.Text, fontSize = 15.sp, maxLines = 1); Text(l, fontSize = 11.sp, color = Glass.Text2) }
                        }
                    }
                }
                item { SectionHead("Incoming offers") }
                val offers = j.optJSONArray("offers").objects()
                if (offers.isEmpty()) item { Text(if (on) "You are online. New offers appear here with a sound." else "Go online to receive offers.", fontSize = 13.sp, color = Glass.Text2) }
                items(offers, key = { it.optInt("invite_id") }) { x ->
                    var s by remember(x.optInt("invite_id")) { mutableIntStateOf(x.optInt("seconds_left")) }
                    LaunchedEffect(x.optInt("invite_id")) { while (s > 0) { delay(1000); s-- } }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(2.dp, if (s > 0) Amber else Brand.Line, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(x.str("category"), fontWeight = FontWeight.ExtraBold, color = Glass.Text, modifier = Modifier.weight(1f))
                            Pill6(if (x.str("mode") == "pick") "Chose you" else "Express", if (x.str("mode") == "pick") Brand.SuccessSoft else Color(0xFFFFF4D6), if (x.str("mode") == "pick") Brand.Success else AmberInk)
                            Text("  " + mmss(s), fontWeight = FontWeight.Bold, color = AmberInk)
                        }
                        Text(x.str("where") + (if (x.isNull("km")) "" else " · " + x.optDouble("km") + " km · ~" + x.optInt("eta_min") + " min"), fontSize = 12.5.sp, color = Glass.Text2)
                        if (x.str("description").isNotEmpty()) Text(x.str("description"), fontSize = 13.5.sp, color = Glass.Text)
                        Text("Your price " + (if (x.isNull("your_price")) "not set" else money(x.optDouble("your_price"), x.str("currency"))) + " · escrow funded " + money(x.optDouble("escrow"), x.str("currency")), fontSize = 12.5.sp, color = Glass.Text2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button({ scope.launch { online { repo.session.callSite("POST", "/api/services/pro/offers/" + x.optInt("invite_id") + "/accept", JSONObject()) }.onSuccess { openOrder(it.str("ref")) }.onFailure { notice = friendly(it); load() } } }, Modifier.weight(1f), enabled = s > 0, colors = ButtonDefaults.buttonColors(containerColor = Amber, contentColor = AmberInk)) { Text("Accept", fontWeight = FontWeight.Bold) }
                            OutlinedButton({ scope.launch { online { repo.session.callSite("POST", "/api/services/pro/offers/" + x.optInt("invite_id") + "/decline", JSONObject()) }; load() } }, Modifier.weight(1f), enabled = s > 0) { Text("Decline") }
                        }
                    }
                }
                item { SectionHead("Active orders") }
                val jobs = j.optJSONArray("jobs").objects()
                if (jobs.isEmpty()) item { Text("No active orders.", fontSize = 13.sp, color = Glass.Text2) }
                items(jobs, key = { it.str("ref") }) { o ->
                    SolidPanel(Modifier.fillMaxWidth().clickable { openOrder(o.str("ref")) }) {
                        Text(o.str("category"), fontWeight = FontWeight.Bold, color = Glass.Text)
                        Text(o.str("label") + " · " + o.str("ref") + (if (o.str("where").isNotEmpty()) " · " + o.str("where") else ""), fontSize = 12.5.sp, color = Glass.Text2)
                    }
                }
                item { SectionHead("Your prices") }
                item { Text("Clients see this before they connect. You are paid it less the " + j.optInt("commission") + "% Landlordspaces fee. Only fixed prices and call-out fees appear in the live list.", fontSize = 12.5.sp, color = Glass.Text2) }
                items(j.optJSONArray("services").objects(), key = { it.str("key") }) { sv ->
                    var model by remember(sv.str("key")) { mutableStateOf(sv.str("model").let { if (it == "fixed" || it == "callout") it else "quote" }) }
                    var price by remember(sv.str("key")) { mutableStateOf(if (sv.isNull("price")) "" else sv.optDouble("price").toLong().toString()) }
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text(sv.str("name"), fontWeight = FontWeight.Bold, color = Glass.Text)
                        if (sv.str("key") == "inspection") Text("The inspection fee is set by Landlordspaces.", fontSize = 12.sp, color = Glass.Text2) else {
                            ChoiceRow(listOf("callout" to "Call-out fee", "fixed" to "Fixed price", "quote" to "By quote only"), model, { model = it })
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(price, { price = it.filter { ch -> ch.isDigit() }.take(9) }, Modifier.weight(1f), label = { Text("Price (" + j.str("currency") + ")") }, singleLine = true, enabled = model != "quote",
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                                Button({ scope.launch { online { repo.session.callSite("POST", "/api/services/pro/price", JSONObject().put("category", sv.str("key")).put("model", model).put("price", price)) }.onSuccess { notice = ""; load() }.onFailure { notice = friendly(it) } } }, shape = RoundedCornerShape(18.dp)) { Text("Save") }
                            }
                        }
                    }
                }
            }
        }
    }
}
