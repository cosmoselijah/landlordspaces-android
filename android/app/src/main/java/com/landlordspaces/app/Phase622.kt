package com.landlordspaces.app

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// v3.27.0 (website phase 622): Phase 2 native screens.
//  - GalleryLightboxScreen: every photo full screen, swipe, pinch or double-tap to zoom.
//  - Smart Finder: DiscoverScreen (rails from the website's Discover), AskPlainWordsScreen (the website's plain-words search,
//    with the tags it understood, each removable), RelocationGuideScreen (the website's five steps, services and your requests).
//  - My Listings: ListingPerformanceScreen (views, saves, enquiries, viewing requests per listing), BoostPromoteScreen
//    (Feature 7/14/30 days: plan credit, Wallet, Split-Pay or card; featured only once the payment is confirmed),
//    OwnershipDocsScreen (documents for the Verified badge, kept private).
// Every figure comes from the website; nothing is estimated on the phone.

data class GalleryRoute(val photos: List<String>, val start: Int, val title: String) : Screen
data object DiscoverRoute : Screen
data class AskWordsRoute(val q: String = "") : Screen
data object RelocGuideRoute : Screen
data class PerfRoute(val id: Int) : Screen
data class BoostRoute(val id: Int) : Screen
data class DocsRoute(val id: Int) : Screen

// ===================================================================== Gallery lightbox
@Composable
fun GalleryLightboxScreen(photos: List<String>, start: Int, title: String, onBack: () -> Unit) {
    StatusBar(darkBackground = true)
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (photos.size - 1).coerceAtLeast(0)), pageCount = { photos.size })
    var zoomed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed, key = { photos[it] }) { i ->
            if (Drafts.isVideo(photos[i])) { FilmPage(photos[i], pager.settledPage == i); return@HorizontalPager }
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            LaunchedEffect(pager.currentPage) { if (pager.currentPage != i) { scale = 1f; offset = Offset.Zero } }
            AsyncImage(photos[i], "$title, photo ${i + 1} of ${photos.size}", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(i) {
                        detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f; zoomed = scale > 1f })
                    }
                    .pointerInput(i) {
                        // pinch to zoom; a one-finger swipe at normal size is left to the pager (next photo)
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val ev = awaitPointerEvent()
                                if (ev.changes.size > 1 || scale > 1f) {
                                    scale = (scale * ev.calculateZoom()).coerceIn(1f, 5f)
                                    offset = if (scale > 1f) offset + ev.calculatePan() else Offset.Zero
                                    zoomed = scale > 1f
                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (ev.changes.any { it.pressed })
                        }
                    }
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y))
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Outlined.Close, "Close gallery", tint = Color.White) }
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text("${pager.currentPage + 1} / ${photos.size}", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp))
        }
        if (!Drafts.isVideo(photos.getOrElse(pager.currentPage) { "" })) Text("Pinch or double-tap to zoom", color = Color(0xB3FFFFFF), fontSize = 12.sp, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
    }
}

// ===================================================================== Smart Finder
@Composable
private fun FinderCard(img: String, title: String, price: String, line: String, verified: Boolean, why: List<String>, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(130.dp).background(Brand.MintSoft)) {
            if (img.isNotEmpty()) AsyncImage(img(img), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (verified) Text("Verified", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(8.dp).clip(RoundedCornerShape(99.dp)).background(Brand.Primary).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(price, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 1)
            Text(title, color = Brand.Ink, fontSize = 13.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (line.isNotEmpty()) Text(line, color = Brand.Muted, fontSize = 12.sp, maxLines = 1)
            why.take(3).forEach { w -> Text("✓ $w", color = Brand.PrimaryDark, fontSize = 12.sp, maxLines = 2) }
        }
    }
}

private fun metaLine(o: JSONObject): String = listOfNotNull(
    if (!o.isNull("bedrooms") && o.optInt("bedrooms") > 0) o.optInt("bedrooms").toString() + " bed" else null,
    if (!o.isNull("bathrooms") && o.optInt("bathrooms") > 0) o.optInt("bathrooms").toString() + " bath" else null,
    o.str("city").ifEmpty { null }).joinToString(" · ")

private fun JSONObject.whys(): List<String> = optJSONArray("why")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()

@Composable
fun DiscoverScreen(repo: Repo, onBack: () -> Unit, openListing: (Int) -> Unit, openAsk: () -> Unit, openReloc: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rails by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.callSite("GET", "/api/discover") }.onSuccess { rails = it.optJSONArray("rails").objects(); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Smart Finder", onBack, busy, { load() }) {
        Text("Homes picked for you, trending and new properties, and trusted Listers.", color = Brand.Muted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple(Icons.Outlined.AutoAwesome, "Ask in plain words", openAsk), Triple(Icons.Outlined.LocalShipping, "Relocation", openReloc)).forEach { (ic, t, go) ->
                Row(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).clickable(onClick = go).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(ic, null, tint = Brand.Primary); Text(t, fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 14.sp)
                }
            }
        }
        val r = rails
        when {
            r == null && error.isNotEmpty() -> StateLine(error, true) { load() }
            r == null -> StateLine("Loading…")
            r.isEmpty() -> StateLine("Nothing to show yet. Try Ask in plain words.")
            else -> r.filter { it.optJSONArray("items").objects().isNotEmpty() }.forEach { rail ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(rail.str("title"), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
                    if (rail.str("sub").isNotEmpty()) Text(rail.str("sub"), color = Brand.Muted, fontSize = 12.5.sp)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(rail.optJSONArray("items").objects(), key = { rail.str("key") + it.optInt("id") }) { o ->
                            FinderCard(o.str("img"), o.str("title"), o.str("price"), metaLine(o), o.optBoolean("verified"), o.whys(), Modifier.width(220.dp)) { openListing(o.optInt("id")) }
                        }
                    }
                }
            }
        }
    }
}

/** The tags the website understood map to the filters they set (as on the website's Ask page). */
private val ASK_KEYS = mapOf("market" to listOf("market"), "type" to listOf("type"), "bedrooms" to listOf("bedrooms"), "bathrooms" to listOf("bathrooms"), "city" to listOf("city"),
    "area" to listOf("area", "areaOf"), "budget" to listOf("min_price", "max_price", "currency"), "furnishing" to listOf("furnishing"))

@Composable
fun AskPlainWordsScreen(repo: Repo, q0: String, onBack: () -> Unit, openListing: (Int) -> Unit, openSearch: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(q0) }
    var prev by remember { mutableStateOf<JSONObject?>(null) }
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun run(t: String) {
        if (busy) return; busy = true; error = ""
        scope.launch {
            val url = "/api/nl-search?q=" + Uri.encode(t) + (prev?.let { "&prev=" + Uri.encode(it.toString()) } ?: "")
            online { repo.session.callSite("GET", url) }.onSuccess { r -> d = r; prev = r.optJSONObject("filters"); text = "" }.onFailure { error = friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (q0.isNotBlank()) run(q0) }
    ScreenTemplate("Ask in plain words", onBack) {
        Text(if (d == null) "Describe the property you want in your own words. Landlordspaces searches real, available properties and explains each match." else "Add more, or remove a tag to widen the search.", color = Brand.Muted, fontSize = 13.sp)
        OutlinedTextField(text, { text = it.take(400) }, Modifier.fillMaxWidth(), minLines = 2, placeholder = { Text(if (d == null) "e.g. 2 bedroom flat in Lekki under ₦3m, with parking" else "e.g. furnished, near a school") },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { if (text.isNotBlank()) run(text.trim()) }))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(if (busy) "Searching…" else "Search", { if (text.isNotBlank()) run(text.trim()) }, Modifier.weight(1f), enabled = text.isNotBlank() && !busy, loading = busy)
            if (d != null) OutlineButton("Start over", { d = null; prev = null; text = "" }, Modifier.weight(1f))
        }
        if (d == null) listOf("3 bedroom house to rent in GRA Port Harcourt", "Land for sale in Abuja under ₦20m", "Furnished flat in Lekki, monthly").forEach { eg ->
            Text("“$eg”", color = Brand.PrimaryDark, fontSize = 13.5.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { text = eg; run(eg) }.padding(vertical = 4.dp))
        }
        if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.5.sp)
        val r = d ?: return@ScreenTemplate
        val tags = r.optJSONArray("understood").objects()
        if (tags.isNotEmpty()) Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tags.forEach { c ->
                Text(c.str("label") + "  ×", color = Brand.PrimaryDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Brand.MintSoft).clickable(onClickLabel = "Remove " + c.str("label")) {
                        val p = JSONObject((prev ?: JSONObject()).toString()); (ASK_KEYS[c.str("key")] ?: listOf(c.str("key"))).forEach { p.remove(it) }; prev = p; run("")
                    }.padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        val res = r.optJSONArray("results").objects()
        val relaxed = r.optJSONArray("relaxed")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        val msg = when {
            r.str("empty").isNotEmpty() -> r.str("empty")
            res.isEmpty() -> "Nothing available matches that right now. Try removing a tag above, or widening your budget."
            r.optBoolean("overBudget") -> "Nothing is available within that budget. These are the closest, and each card shows how far above your budget it is."
            relaxed.isNotEmpty() -> "No property matched everything, so I set aside " + relaxed.joinToString(", ") + ". Each card shows exactly what it does match."
            else -> ""
        }
        if (msg.isNotEmpty()) Card621 { Text(msg, color = Brand.Ink, fontSize = 13.5.sp) }
        res.forEach { o -> FinderCard(o.str("cover"), o.str("title"), o.str("price"), metaLine(o), o.optBoolean("verified"), o.whys(), Modifier.fillMaxWidth()) { openListing(o.optInt("id")) } }
        if (r.optInt("total") > 0 && r.str("browseUrl").isNotEmpty()) OutlineButton("See all " + r.optInt("total") + " in search", { openSearch(r.str("browseUrl")) }, Modifier.fillMaxWidth())
    }
}

@Composable
fun RelocationGuideScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/relocation/guide") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Relocation", onBack, busy, { load() }, sticky = { PrimaryButton("Start my request", { openWeb("Request relocation", "/relocate/start") }, Modifier.fillMaxWidth()) }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text("One team, from the first viewing to your first night. The request is free and takes about two minutes.", color = Brand.Muted, fontSize = 13.sp)
        val mine = x.optJSONArray("mine").objects()
        if (mine.isNotEmpty()) {
            Text("Your requests", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            mine.forEach { m -> Card621(Modifier.clickable { openWeb("My relocation", m.str("url")) }) {
                Text(m.str("ref") + " · " + m.str("status"), fontWeight = FontWeight.Bold, color = Brand.Ink); if (m.str("status_text").isNotEmpty()) Text(m.str("status_text"), color = Brand.Muted, fontSize = 12.5.sp) } }
        }
        Text("How it works", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        x.optJSONArray("steps").objects().forEachIndexed { i, s ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold) }
                Column(Modifier.weight(1f)) { Text(s.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink); Text(s.str("text"), color = Brand.Muted, fontSize = 13.sp) }
            }
        }
        val sv = x.optJSONArray("services").objects()
        if (sv.isNotEmpty()) {
            Text("What we can do for you", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            Text("Choose only what you need. Your quote lists a clear price for every job you pick, and you approve it before any work starts.", color = Brand.Muted, fontSize = 12.5.sp)
            Card621 { sv.forEach { s -> Text("• " + s.str("name"), color = Brand.Ink, fontSize = 13.5.sp) } }
        }
        if (!x.isNull("deposit_pct")) Text("When you accept the quote you pay a " + x.optInt("deposit_pct") + "% deposit; the rest when the work is done.", color = Brand.Muted, fontSize = 12.5.sp)
    }
}

// ===================================================================== My Listings: performance, Feature, ownership documents
@Composable
fun ListingPerformanceScreen(repo: Repo, id: Int, onBack: () -> Unit, openBoost: () -> Unit, openDocs: () -> Unit) {
    val scope = rememberCoroutineScope()
    var days by remember { mutableIntStateOf(30) }
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/listings/$id/performance?days=$days") }.onSuccess { d = it.optJSONObject("performance"); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(days) { load() }
    ScreenTemplate("Property performance", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text(x.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90).forEach { n -> val on = n == days
                Text("$n days", color = if (on) Color.White else Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Brand.MintSoft).clickable { days = n }.padding(horizontal = 14.dp, vertical = 8.dp))
            }
        }
        val kpis = listOf("Views" to x.optInt("views"), "Saves" to x.optInt("saves"), "Enquiries" to x.optInt("enquiries"), "Viewing requests" to x.optInt("viewings"))
        kpis.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (k, v) ->
            Card621(Modifier.weight(1f)) { Text("$v", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Brand.Ink); Text(k, color = Brand.Muted, fontSize = 12.5.sp) } } } }
        Text("Of people who opened it, " + x.optDouble("conversion") + "% sent an enquiry · " + x.optInt("total_views") + " views since it was listed", color = Brand.Muted, fontSize = 12.5.sp)
        val series = x.optJSONArray("series").objects().map { it.optInt("n") }
        Card621 {
            Text("Views per day", fontWeight = FontWeight.Bold, color = Brand.Ink)
            val top = (series.maxOrNull() ?: 0).coerceAtLeast(1)
            val bar = Brand.Primary
            Canvas(Modifier.fillMaxWidth().height(120.dp).semanticsLabel("Views per day, highest " + top)) {
                if (series.isEmpty()) return@Canvas
                val w = size.width / series.size
                series.forEachIndexed { i, n -> val h = size.height * n / top; drawRect(bar, Offset(i * w + w * 0.15f, size.height - h), Size(w * 0.7f, h)) }
            }
        }
        x.optJSONArray("tips")?.let { a -> if (a.length() > 0) Card621 { Text("Suggestions", fontWeight = FontWeight.Bold, color = Brand.Ink); for (i in 0 until a.length()) Text("• " + a.optString(i), color = Brand.Ink, fontSize = 13.sp) } }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton(if (x.optBoolean("featured")) "Featured · extend" else "Feature this property", openBoost, Modifier.weight(1f))
            OutlineButton("Ownership documents", openDocs, Modifier.weight(1f))
        }
    }
}

private fun Modifier.semanticsLabel(t: String): Modifier = this.semantics { contentDescription = t }

@Composable
fun BoostPromoteScreen(repo: Repo, id: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var days by remember { mutableIntStateOf(7) }
    var how by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var waiting by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/listings/$id/boost") }.onSuccess { d = it.optJSONObject("boost"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    // after a card or Split-Pay payment, the listing shows Featured once the provider confirms
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        val before = d?.str("featured_until") ?: ""
        repeat(40) { delay(3000); online { repo.session.fresh("GET", "/listings/$id/boost") }.onSuccess { r -> val b = r.optJSONObject("boost"); if (b != null && b.optBoolean("featured") && b.str("featured_until") != before) { d = b; msg = "Payment confirmed. Featured until " + b.str("featured_until").take(16) + "."; waiting = false; return@LaunchedEffect } } }
        msg = "We are still waiting for the payment. The property shows Featured as soon as it is confirmed."; waiting = false
    }
    val x = d
    val opt = x?.optJSONArray("options").objects().firstOrNull { it.optInt("days") == days }
    val amount = opt?.optDouble("amount") ?: 0.0
    val cur = opt?.str("currency") ?: ""
    val avail = x?.optDouble("available") ?: 0.0
    val ways = buildList {
        if ((x?.optInt("credits") ?: 0) > 0) add("credit" to "Plan credit · " + x!!.optInt("credits") + " left this month")
        if (opt != null && avail >= amount) add("wallet" to "Wallet · " + money2(amount, cur))
        if (opt != null && x?.optBoolean("card_ok") == true && avail > 0 && avail < amount) add("split" to "Split-Pay · " + money2(avail, cur) + " from wallet + " + money2(amount - avail, cur) + " by card, bank or USSD")
        if (opt != null && x?.optBoolean("card_ok") == true) add("card" to "Card, bank or USSD · " + money2(amount, cur))
    }
    LaunchedEffect(ways.map { it.first }) { if (how !in ways.map { it.first }) how = ways.firstOrNull()?.first ?: "" }
    ScreenTemplate("Feature this property", onBack, sticky = if (x != null && x.optBoolean("published")) ({
        PrimaryButton(if (waiting) "Waiting for the payment…" else if (busy) "Starting…" else if (how == "credit") "Use 1 credit for $days days" else "Pay " + money2(amount, cur), {
            busy = true; msg = ""
            scope.launch {
                online { repo.session.fresh("POST", "/listings/$id/boost", JSONObject().put("days", days).put("how", how)) }
                    .onSuccess { r -> if (r.str("redirect").isNotEmpty()) { openTab(ctx, r.str("redirect")); waiting = true } else { msg = r.str("message"); load() } }
                    .onFailure { msg = friendly(it) }
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = how.isNotEmpty() && !busy && !waiting, loading = busy)
    }) else null) {
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text(x.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2)
        Text(x.str("what"), color = Brand.Muted, fontSize = 13.sp)
        if (x.optBoolean("featured")) Card621 { Text("Featured until " + x.str("featured_until").take(16), color = Brand.PrimaryDark, fontWeight = FontWeight.Bold); Text("Featuring again adds the new days after this date.", color = Brand.Muted, fontSize = 12.5.sp) }
        if (!x.optBoolean("published")) { StateLine("Only published properties can be featured. Publish it first."); return@ScreenTemplate }
        Text("How long", fontWeight = FontWeight.Bold, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            x.optJSONArray("options").objects().forEach { o -> val on = o.optInt("days") == days
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp)).clickable { days = o.optInt("days") }.padding(10.dp)) {
                    Text(o.optInt("days").toString() + " days", fontWeight = FontWeight.Bold, color = Brand.Ink); Text(money2(o.optDouble("amount"), o.str("currency")), color = Brand.Muted, fontSize = 12.5.sp)
                }
            }
        }
        Text("How to pay", fontWeight = FontWeight.Bold, color = Brand.Ink)
        if (ways.isEmpty()) StateLine("Your wallet does not hold enough and card payments are not on for your currency yet. Add money to your wallet first.")
        ways.forEach { (k, l) ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (how == k) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp)).selectable(how == k, role = Role.RadioButton) { how = k }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(how == k, null); Spacer(Modifier.width(8.dp)); Text(l, color = Brand.Ink, fontSize = 14.sp)
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun OwnershipDocsScreen(repo: Repo, id: Int, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(DOC_TYPES622.first()) }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/listings/$id/docs") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        busy = true; msg = ""
        scope.launch {
            var sent = 0
            for (u in uris.take(5)) {
                val path = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Drafts.keepDoc(ctx, u) } ?: continue
                val f = java.io.File(path)
                online { repo.session.siteUpload("/api/mobile/v1/listings/$id/docs", "doc", f, if (path.endsWith(".pdf")) "application/pdf" else if (path.endsWith(".png")) "image/png" else "image/jpeg", type) }
                    .onSuccess { sent++ }.onFailure { msg = friendly(it) }
                f.delete()
            }
            if (sent > 0) msg = if (sent == 1) "Document received. Our team reviews it and updates the property." else "$sent documents received. Our team reviews them and updates the property."
            busy = false; load()
        }
    }
    ScreenTemplate("Ownership documents", onBack, sticky = { PrimaryButton(if (busy) "Sending…" else "Add $type", { pick.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")) }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy) }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val st = x.str("status")
        Card621 {
            Text(when (st) { "verified" -> "Verified property"; "pending" -> "Documents under review"; "rejected" -> "Documents not accepted"; else -> "Not verified yet" }, fontWeight = FontWeight.Bold, color = if (st == "verified") Brand.Success else Brand.Ink)
            Text("Documents are private: only our verification team sees them. Verification confirms the documents were reviewed; it is not a legal guarantee, so visitors should still inspect in person.", color = Brand.Muted, fontSize = 12.5.sp)
        }
        Text("Document type", fontWeight = FontWeight.Bold, color = Brand.Ink)
        Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DOC_TYPES622.forEach { t -> val on = t == type
                Text(t, color = if (on) Color.White else Brand.Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Brand.MintSoft).clickable { type = t }.padding(horizontal = 10.dp, vertical = 7.dp))
            }
        }
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        val items = x.optJSONArray("items").objects()
        Text("Sent", fontWeight = FontWeight.Bold, color = Brand.Ink)
        if (items.isEmpty()) StateLine("Nothing sent yet.")
        items.forEach { o ->
            Card621 {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(o.str("doc_type"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    val (bg, fg) = when (o.str("status")) { "approved" -> Color(0xFFDCFCE7) to Color(0xFF15803D); "rejected" -> Color(0xFFFEE2E2) to Color(0xFFB91C1C); else -> Color(0xFFFEF3C7) to Color(0xFF92400E) }
                    Chip621(when (o.str("status")) { "approved" -> "Accepted"; "rejected" -> "Not accepted"; else -> "In review" }, bg, fg)
                }
                Text(o.str("created_at").take(16) + (if (o.str("review_note").isNotEmpty()) " · " + o.str("review_note") else ""), color = Brand.Muted, fontSize = 12.sp)
            }
        }
    }
}
