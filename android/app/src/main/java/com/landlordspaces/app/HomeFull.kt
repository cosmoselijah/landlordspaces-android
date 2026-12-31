package com.landlordspaces.app

// v3.30.12 (website phase 649): the website's homepage, drawn natively from top to bottom in the same order with the same words, photos,
// listings and adverts (GET /home/full). The website footer stays on the website. Open to visitors; signing in is asked only when needed.

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

private val HGold = Color(0xFFFBBF24)
private fun hIcon(k: String): ImageVector = when (k) {
    "home", "House" -> Icons.Outlined.Home; "Apartment", "building" -> Icons.Outlined.Apartment; "Commercial", "office" -> Icons.Outlined.Storefront; "Land", "map" -> Icons.Outlined.Landscape
    "Luxury", "award" -> Icons.Outlined.WorkspacePremium; "Dev", "crane" -> Icons.Outlined.Construction; "Estate", "trees" -> Icons.Outlined.Park; "Off", "ruler" -> Icons.Outlined.Straighten
    "Agent", "user" -> Icons.Outlined.Person; "Landlord", "key" -> Icons.Outlined.Key; "Invest", "trending" -> Icons.AutoMirrored.Outlined.TrendingUp; "More", "grid" -> Icons.Outlined.GridView
    "search" -> Icons.Outlined.Search; "users" -> Icons.Outlined.Groups; "wallet" -> Icons.Outlined.AccountBalanceWallet; "dollar" -> Icons.Outlined.Payments; "send" -> Icons.Outlined.Send
    "target" -> Icons.Outlined.TrackChanges; "layers" -> Icons.Outlined.Layers; "chart" -> Icons.Outlined.BarChart; "eye" -> Icons.Outlined.Visibility; "settings", "tool" -> Icons.Outlined.Handyman
    "briefcase" -> Icons.Outlined.WorkOutline; "truck" -> Icons.Outlined.LocalShipping; "star" -> Icons.Outlined.AutoAwesome; "shield", "file" -> Icons.Outlined.Shield; "bolt" -> Icons.Outlined.Bolt
    else -> Icons.Outlined.Handyman
}

/** @param open opens any address from the homepage in the app (search, listing, tool, service)
 *  @param dashboard the member's main dashboard, or null for a visitor */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeFull(repo: Repo, wide: Boolean, open: (String, String) -> Unit, openListing: (Int) -> Unit, signIn: () -> Unit, dashboard: (() -> Unit)?, notifications: () -> Unit, bare: Boolean = false) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    // v3.30.14: the homepage follows the phone (or the place being explored) and reloads when the market changes
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val detect = rememberDetect(repo.session)
    val version by LocationContext.version.collectAsState()
    val browse by LocationContext.browse.collectAsState()
    val device by LocationContext.device.collectAsState()
    val placeNow by LocationContext.place.collectAsState()
    val locStatus by LocationContext.status.collectAsState()
    val pulse = rememberMarketPulse(repo.session)
    var switching by remember { mutableStateOf(false) }
    val path = remember(version, browse, device == null) { "/home/full?x=1" + LocationContext.homeQuery() } // a new address only after a real move (300 m)
    var d by remember { mutableStateOf(repo.session.cacheGet("home649")?.let { runCatching { JSONObject(it) }.getOrNull() }) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    var cards by remember { mutableIntStateOf(0) }
    var featured by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(path, tick, pulse) {
        busy = true
        online { repo.session.open("GET", path) }.onSuccess { d = it; error = ""; repo.session.cachePut("home649", it.toString()) }.onFailure { if (d == null) error = if (it is ApiError && it.status == 404) "The homepage needs the latest website update. Please try again later." else friendly(it) }
        busy = false
    }
    // v3.30.19: a failed first load tries again by itself, at growing pauses and at once when the phone gets its connection back
    val back by Net.back.collectAsState()
    LaunchedEffect(back) { if (d == null && error.isNotEmpty()) tick += 1 }
    LaunchedEffect(error.isNotEmpty(), d == null) { var w = 3_000L; while (d == null && error.isNotEmpty()) { delay(w); if (!busy) tick += 1; w = minOf(w * 2, 30_000L) } }
    fun save(o: JSONObject) { scope.launch { online { repo.toggleSave(o.optInt("id")) }.onSuccess { o.put("saved", it); cards += 1 } } }
    val carousel = rememberAds(repo.session, "app_carousel"); val feedAd = rememberAds(repo.session, "home_feed") // v3.30.16: sponsored places
    val h = d
    if (switching) CountrySwitcher(repo.session) { switching = false }
    val side = if (wide) 24.dp else 16.dp; val narrow = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        if (!bare) Row(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LsLogo(36.dp); LsWordmark(17.sp, Brand.Ink); Spacer(Modifier.weight(1f))
            Box(Modifier.size(42.dp).clip(CircleShape).clickable { Nav621.open(AiRoute) }, contentAlignment = Alignment.Center) { MaxFace(34.dp, "Ask Max, the AI assistant") } // v3.30.16
            if (dashboard == null) {
                Text("Sign in", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(20.dp)).border(1.5.dp, Brand.Primary, RoundedCornerShape(20.dp)).clickable { signIn() }.padding(horizontal = 16.dp, vertical = 9.dp))
            } else {
                Box(Modifier.size(42.dp).clip(CircleShape).clickable { notifications() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Notifications, "Notifications", tint = Brand.Ink) }
                Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Brand.Primary).clickable { dashboard() }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Dashboard, "Dashboard", Modifier.size(if (narrow) 20.dp else 17.dp), tint = Color.White); if (!narrow) Text("Dashboard", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false) // v3.30.32: small phones show the icon only
                }
            }
        }
        RefreshBox(busy && h != null, { tick += 1 }) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = navSpace()), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                if (h == null) { item { if (error.isEmpty()) Box(Modifier.fillMaxWidth().padding(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) } else Box(Modifier.padding(16.dp)) { StateLine(error + if (busy) "\nTrying again…" else "", true) { tick += 1 } } }; return@LazyColumn }
                val pad = Modifier.fillMaxWidth().padding(horizontal = side)
                val ads = h.optJSONObject("ads") ?: JSONObject()
                item(key = "where") { Box(pad.padding(top = 10.dp)) {
                    HomeLocationCard(if (browse.explore) (browse.flag + " " + browse.label).trim() else placeNow?.label.orEmpty(),
                        if (browse.explore) "Exploring" else if (locStatus == "locating") "Finding you" else if (device != null) "Near you" else "Homes near you",
                        !browse.explore && locStatus == "locating", !browse.explore && device != null, { switching = true }, { if (browse.explore) scope.launch { LocationContext.useHere(ctx, repo.session) } else detect(true) })
                } }
                item(key = "hero") { Hero(h, wide, open) }
                // categories
                item(key = "cats") {
                    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(h.optJSONArray("categories").objects()) { c ->
                            Column(Modifier.width(82.dp).clip(RoundedCornerShape(16.dp)).clickable { open(c.str("url"), c.str("label")) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(50.dp).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(hIcon(c.str("key")), null, tint = Brand.Primary) }
                                Text(c.str("label"), fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                // for tenants, landlords, developers
                item(key = "banners") {
                    LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(h.optJSONArray("banners").objects()) { b -> Banner(b, open) } }
                }
                if (carousel.isNotEmpty()) item(key = "carousel653") { AdPlace(repo.session, "app_carousel", Modifier.padding(horizontal = side), carousel) { t, u -> open(u, t) } }
                ad("top", ads, pad, open)
                val feat = h.optJSONArray("featured").objects()
                if (feat.firstOrNull()?.optJSONArray("rows").objects().isNotEmpty()) item(key = "featured") {
                    val f = feat.getOrElse(featured) { feat[0] }; val rows = f.optJSONArray("rows").objects()
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Head("Featured Properties", "View more", pad) { open("/search", "Properties") }
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = side), horizontalArrangement = Arrangement.spacedBy(8.dp)) { feat.forEachIndexed { i, t -> Pill(t.str("label"), i == featured, { featured = i }) } }
                        if (rows.isEmpty()) Text("No " + f.str("label").lowercase() + " properties in your country yet.", fontSize = 14.sp, color = Brand.Muted, modifier = pad)
                        else Rail(rows, cards, side, openListing, ::save) { if (featured == 0 && h.optBoolean("reloc")) RelocCard(open) }
                    }
                }
                if (feedAd.isNotEmpty()) item(key = "feed653") { AdPlace(repo.session, "home_feed", Modifier.padding(horizontal = side), feedAd) { t, u -> open(u, t) } }
                // latest, two or four to a row, with the middle advert after the first rows
                val latest = h.optJSONArray("latest").objects(); val per = if (wide) 4 else 2
                item(key = "lh") { Head("Latest Properties", if (latest.isEmpty()) "" else "View all", pad) { open("/search?sort=newest", "Properties") } }
                if (latest.isEmpty()) item(key = "le") {
                    Column(pad, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.max_full), "Agent Max, holding a tablet that says For Rent", Modifier.height(230.dp))
                        Text("No homes here yet", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Ink); Text("Look at a nearby region, or be the first to list.", fontSize = 14.sp, color = Brand.Muted, textAlign = TextAlign.Center)
                        h.optJSONArray("near").objects().forEach { n -> Text(n.str("label"), color = Brand.Primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { open(n.str("url"), n.str("label")) }.padding(vertical = 6.dp)) }
                        OutlineButton("List a property", { open("/list-property", "List a property") }, Modifier.fillMaxWidth())
                    }
                }
                latest.chunked(per).forEachIndexed { ri, row ->
                    if (ri == 2) ad("mid", ads, pad, open)
                    item(key = "l$ri") { Row(pad, horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { o -> Card(o, cards, openListing, ::save, Modifier.weight(1f)) }; repeat(per - row.size) { Spacer(Modifier.weight(1f)) } } }
                }
                if (latest.size <= per * 2) ad("mid", ads, pad, open)
                h.optJSONObject("connect")?.let { c -> item(key = "connect") { Connect(c, pad, open) } }
                val wanted = h.optJSONArray("wanted").objects()
                if (wanted.isNotEmpty()) item(key = "wanted") {
                    Panel("Property Wanted", "View more", pad, { open("/requests", "Property Requests") }) {
                        wanted.forEach { w ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column(Modifier.weight(1f).clickable { open("/property/" + w.str("slug"), w.str("title")) }, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(w.str("kind") + " · " + w.str("ago"), fontSize = 11.5.sp, color = Brand.Primary, fontWeight = FontWeight.Bold)
                                    Text(w.str("title"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(listOf(w.str("place"), "Budget: " + money(w.optDouble("price", 0.0), w.str("currency")) + (if (w.str("period").isNotEmpty()) " / " + w.str("period") else "")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Brand.Muted)
                                }
                                Text("Match", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(16.dp)).border(1.dp, Brand.Primary, RoundedCornerShape(16.dp)).clickable { open(w.str("match"), "Match a property") }.padding(horizontal = 14.dp, vertical = 9.dp))
                            }
                        }
                    }
                }
                val agents = h.optJSONArray("agents").objects()
                if (agents.isNotEmpty()) item(key = "agents") {
                    Panel("Top Agents & Landlords", "View more", pad, { open("/agents", "Agents & landlords") }) {
                        agents.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { a ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Brand.Bg).clickable { open("person:" + a.optInt("id"), a.str("name")) }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Avatar(img(a.str("avatar")), a.str("name"), 58.dp)
                                    Row(verticalAlignment = Alignment.CenterVertically) { Text(a.str("name"), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); if (a.optBoolean("verified")) Icon(Icons.Filled.Verified, "Verified", Modifier.padding(start = 4.dp).size(14.dp), tint = Brand.Primary) }
                                    Text(a.str("type").replaceFirstChar { it.uppercase() } + " · " + a.optInt("listings") + (if (a.optInt("listings") == 1) " property" else " properties"), fontSize = 12.sp, color = Brand.Muted)
                                    if (a.optInt("reviews") > 0) Text("★ " + a.optDouble("rating") + " (" + a.optInt("reviews") + ")", fontSize = 12.sp, color = Color(0xFF92400E))
                                }
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        } }
                    }
                }
                ad("a", ads, pad, open); ad("b", ads, pad, open)
                val estates = h.optJSONArray("estates").objects()
                if (estates.isNotEmpty()) item(key = "estates") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Head("Estate & Development Projects", "View more", pad) { open("/search?type=Development&type=Estate", "Projects") }
                        LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(estates) { e ->
                            Column(Modifier.width(220.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable { open("/property/" + e.str("slug"), e.str("title")) }) {
                                AsyncImage(img(e.str("cover")), e.str("title"), Modifier.fillMaxWidth().height(130.dp).background(Brand.MintSoft), contentScale = ContentScale.Crop)
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(e.str("title"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(e.str("place"), fontSize = 12.sp, color = Brand.Muted); Text("From " + money(e.optDouble("price", 0.0), e.str("currency")), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) }
                            } } }
                    }
                }
                val places = h.optJSONArray("locations").objects()
                if (places.isNotEmpty()) item(key = "places") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Head("Explore by Location", "View map", pad) { open("/search?view=map", "Map") }
                        LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(places) { l ->
                            Column(Modifier.width(130.dp).clip(RoundedCornerShape(14.dp)).clickable { open("/search?city=" + android.net.Uri.encode(l.str("name")), l.str("name")) }, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft)) { if (l.str("image").isNotEmpty()) AsyncImage(img(l.str("image")), l.str("name"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                                Text(l.str("name"), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink); Text(l.optInt("listings").toString() + (if (l.optInt("listings") == 1) " property" else " properties"), fontSize = 12.sp, color = Brand.Muted)
                            } } }
                        if (places.any { it.str("credit").isNotEmpty() }) Text("City photos from Wikimedia Commons · Photo credits", fontSize = 11.5.sp, color = Brand.Muted, modifier = pad.clickable { open("/photo-credits", "Photo credits") })
                    }
                }
                item(key = "services") { Panel("Property & Home Services Marketplace", "View more", pad, { open("/services", "Services") }) { Icons3(h.optJSONArray("services").objects().map { Triple(it.str("icon"), it.str("name"), "/services") }, open) } }
                item(key = "tools") { Panel("Tools & Resources", "", pad, {}) { Icons3(h.optJSONArray("tools").objects().map { Triple(it.str("icon"), it.str("label"), it.str("url")) }, open) } }
                ad("bottom", ads, pad, open)
                item(key = "apps") {
                    Column(pad.clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color.White, Brand.MintSoft))).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Take Landlordspaces With You Anywhere", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text("Search, list, manage and close deals on the go, across all your devices.", fontSize = 14.sp, color = Brand.Muted)
                        Text("Get it on your other devices", fontWeight = FontWeight.Bold, color = Brand.Primary, modifier = Modifier.clickable { open("/downloads", "Downloads") }.padding(vertical = 8.dp))
                    }
                }
                h.optJSONObject("map")?.let { m -> item(key = "map") { MapCard(m, pad, open) } }
                item(key = "verify") { DocCheckCard(pad) } // v3.30.24: the document check closes the page
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.ad(k: String, ads: JSONObject, m: Modifier, open: (String, String) -> Unit) {
    val a = ads.optJSONObject(k) ?: return
    if (a.str("image").isEmpty() && a.str("head").isEmpty()) return
    item(key = "ad$k") {
        Column(m.clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable(enabled = a.str("url").isNotEmpty()) { open(a.str("url"), a.str("head")) }) {
            if (a.str("image").isNotEmpty()) Box {
                AsyncImage(img(a.str("image")), a.str("head"), Modifier.fillMaxWidth().height(150.dp).background(Brand.MintSoft), contentScale = ContentScale.Crop)
                Text(if (a.optBoolean("house")) "Landlordspaces" else "Sponsored", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xB3062823)).padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) { if (a.str("by").isNotEmpty()) Text(a.str("by"), fontSize = 12.sp, color = Brand.Muted); Text(a.str("head"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink); if (a.str("sub").isNotEmpty()) Text(a.str("sub"), fontSize = 13.sp, color = Brand.Muted) }
                if (a.str("url").isNotEmpty()) Text(a.str("cta"), color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Head(t: String, more: String, m: Modifier, go: () -> Unit) {
    Row(m, verticalAlignment = Alignment.CenterVertically) {
        Text(t, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f))
        if (more.isNotEmpty()) Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable { go() }.padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) { Text(more, color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 4.dp).size(16.dp), tint = Brand.Primary) }
    }
}

@Composable
private fun Panel(t: String, more: String, m: Modifier, go: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    Column(m.clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Head(t, more, Modifier.fillMaxWidth(), go); body() }
}

@Composable
private fun Icons3(l: List<Triple<String, String, String>>, open: (String, String) -> Unit) {
    if (l.isEmpty()) Text("Service partners are being added.", fontSize = 14.sp, color = Brand.Muted)
    l.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { (ic, label, url) -> Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { open(url, label) }.padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(hIcon(ic), null, tint = Brand.Primary) }
            Text(label, fontSize = 12.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, textAlign = TextAlign.Center) } }
        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
    } }
}

@Composable
private fun Card(o: JSONObject, tick: Int, openListing: (Int) -> Unit, save: (JSONObject) -> Unit, m: Modifier) {
    val l = remember(o, tick) { Listing.from(o) }
    ListingCard(l, { openListing(l.id) }, { save(o) }, m, compact = true)
}

@Composable
private fun Rail(rows: List<JSONObject>, tick: Int, side: androidx.compose.ui.unit.Dp, openListing: (Int) -> Unit, save: (JSONObject) -> Unit, first: @Composable () -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = side), horizontalArrangement = Arrangement.spacedBy(12.dp)) { item { first() }; items(rows) { o -> Card(o, tick, openListing, save, Modifier.width(210.dp)) } }
}

@Composable
private fun RelocCard(open: (String, String) -> Unit) {
    Column(Modifier.width(210.dp).heightIn(min = 200.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0F766E)))).clickable { open("/relocate", "Relocation") }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.LocalShipping, null, Modifier.size(30.dp), tint = HGold); Text("Relocation service", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text("We match homes in Port Harcourt, Lagos and Abuja, prepare the one you choose and move you in.", fontSize = 13.sp, lineHeight = 18.sp, color = Color(0xFFBFF0E2)); Text("Start here", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = HGold)
    }
}

@Composable
private fun Banner(b: JSONObject, open: (String, String) -> Unit) {
    val (bg, fg) = when (b.str("tone")) { "l" -> Color(0xFFFFF4E8) to Color(0xFFC2410C); "d" -> Color(0xFFEAF1FF) to Color(0xFF1D4ED8); else -> Color(0xFFE6FAF3) to Brand.PrimaryDark }
    Column(Modifier.width(280.dp).clip(RoundedCornerShape(20.dp)).background(bg).clickable { open(b.str("url"), b.str("title")) }.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(fg), contentAlignment = Alignment.Center) { Icon(hIcon(b.str("icon")), null, Modifier.size(18.dp), tint = Color.White) }; Text(b.str("eyebrow"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = fg) }
        Text(b.str("title"), fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF0F172A)); Text(b.str("text"), fontSize = 13.5.sp, lineHeight = 19.sp, color = Color(0xFF475569))
        b.optJSONArray("points").strings().forEach { p -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Check, null, Modifier.size(15.dp), tint = fg); Text(p, fontSize = 13.sp, color = Color(0xFF334155)) } }
        Text(b.str("cta") + "  →", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = fg)
    }
}

@Composable
private fun Connect(c: JSONObject, m: Modifier, open: (String, String) -> Unit) {
    Column(m.clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0B5953)))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Landlordspaces Connect", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = HGold); Text("One request. Verified people who are free to help.", fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
        Text("Tell us what you need and where. We send it only to verified providers who cover your area and are available, and you choose who to book." + (if (c.optInt("done") > 0) " " + c.optInt("done") + (if (c.optInt("done") == 1) " request" else " requests") + " completed so far." else ""), fontSize = 13.5.sp, lineHeight = 19.sp, color = Color(0xFFBFF0E2))
        c.optJSONArray("items").objects().forEach { x -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x1FFFFFFF)).clickable { open(x.str("url"), x.str("title")) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(hIcon(x.str("icon")), null, tint = HGold); Column(Modifier.weight(1f)) { Text(x.str("title"), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White); Text(x.str("text"), fontSize = 12.5.sp, color = Color(0xFFBFF0E2)); Text(x.str("note"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HGold) } } }
    }
}

@Composable
private fun MapCard(m: JSONObject, mod: Modifier, open: (String, String) -> Unit) {
    val c = m.optJSONObject("card")
    Column(mod.clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Explore properties", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Brand.Primary)
        Text(buildAnnotatedString { append("Find Your Next Property "); withStyle(SpanStyle(color = Brand.Primary)) { append("on the Map") } }, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Text("Explore available properties by location, compare nearby options and discover opportunities around you.", fontSize = 13.5.sp, lineHeight = 19.sp, color = Brand.Muted)
        if (c != null) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.Bg).clickable { open("/property/" + c.str("slug"), c.str("title")) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AsyncImage(img(c.str("cover")), null, Modifier.size(72.dp, 58.dp).clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) { Text(c.str("title"), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(c.str("place"), fontSize = 12.sp, color = Brand.Muted); Text(m.optInt("total").toString() + (if (m.optInt("total") == 1) " property" else " properties") + " on the map", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Brand.Primary) }
        }
        PrimaryButton("Explore Properties on Map", { open("/search?view=map", "Map") }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Map)
    }
}

@OptIn(ExperimentalFoundationApi::class)
/** v3.30.32: Agent Max stands on the search panel, on a soft light, and sways a little unless the phone has animations off. Decoration only. */
@Composable
private fun MaxInHero(m: Modifier, tall: androidx.compose.ui.unit.Dp) {
    val still = reducedMotion(androidx.compose.ui.platform.LocalContext.current)
    val turn = if (still) null else androidx.compose.animation.core.rememberInfiniteTransition(label = "max").animateFloat(-0.5f, 0.7f, androidx.compose.animation.core.infiniteRepeatable(androidx.compose.animation.core.tween(3_000), androidx.compose.animation.core.RepeatMode.Reverse), label = "sway")
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.max_hero), null, m.height(tall).drawBehind { drawCircle(Brush.radialGradient(listOf(Color(0x669EE2D3), Color(0x009EE2D3)), radius = size.height * 0.6f), size.height * 0.6f) }.graphicsLayer { rotationZ = turn?.value ?: 0f; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) })
}

@Composable
private fun Hero(h: JSONObject, wide: Boolean, open: (String, String) -> Unit) {
    val slides = h.optJSONArray("slides").objects(); if (slides.isEmpty()) return
    val small = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 400
    val pager = rememberPagerState { slides.size }
    LaunchedEffect(slides.size) { while (true) { delay(20_000); pager.animateScrollToPage((pager.currentPage + 1) % slides.size) } }
    Column {
        Box(Modifier.fillMaxWidth().height(if (wide) 400.dp else 420.dp).background(Color(0xFF062823))) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { i -> val s = slides[i]
                Box(Modifier.fillMaxSize()) {
                    AsyncImage(img(s.str("image")), s.str("alt"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99041F1C), Color(0xE6041F1C)))))
                    Column(Modifier.fillMaxSize().widthIn(max = 620.dp).padding(horizontal = 20.dp).padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(h.str("pill"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(Color(0x33FFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp))
                        Text(buildAnnotatedString { s.optJSONArray("head").objects().forEach { p -> if (p.optBoolean("em")) withStyle(SpanStyle(color = HGold)) { append(p.str("t")) } else append(p.str("t")) } }, fontSize = if (small) 26.sp else 30.sp, lineHeight = if (small) 31.sp else 36.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Text(s.str("text"), fontSize = 15.sp, lineHeight = 21.sp, color = Color(0xFFE2F3EF))
                        PrimaryButton(s.str("cta"), { open(s.str("url"), s.str("cta")) })
                    }
                }
            }
            MaxInHero(Modifier.align(Alignment.BottomEnd).padding(end = if (wide) 48.dp else 14.dp, bottom = 40.dp), if (wide) 330.dp else if (small) 128.dp else 158.dp) // v3.30.32
            Row(Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 62.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { repeat(slides.size) { i -> Box(Modifier.width(if (i == pager.currentPage) 34.dp else 18.dp).height(4.dp).clip(RoundedCornerShape(4.dp)).background(if (i == pager.currentPage) HGold else Color(0x80FFFFFF))) } }
        }
        SearchPanel(h, Modifier.padding(horizontal = if (wide) 24.dp else 12.dp).offset(y = (-42).dp), open)
        Column(Modifier.padding(horizontal = if (wide) 24.dp else 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            h.optJSONArray("actions").objects().chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { a ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0B3B35)).clickable { open(a.str("url"), a.str("title")) }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(hIcon(a.str("icon")), null, tint = HGold); Text(a.str("title"), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White); Text(a.str("text"), fontSize = 12.sp, lineHeight = 15.sp, color = Color(0xFFBFF0E2)) } } } }
        }
    }
}

@Composable
private fun SearchPanel(h: JSONObject, m: Modifier, open: (String, String) -> Unit) {
    val tabs = listOf("buy" to "Buy", "rent" to "Rent", "com" to "Commercial", "land" to "Land", "agents" to "Agents", "proj" to "Projects")
    var tab by rememberSaveable { mutableStateOf("buy") }; var city by rememberSaveable { mutableStateOf("") }; var type by rememberSaveable { mutableStateOf("") }; var lo by rememberSaveable { mutableStateOf("") }; var hi by rememberSaveable { mutableStateOf("") }; var menu by remember { mutableStateOf(false) }
    val types = listOf("House", "Apartment", "Flat", "Duplex", "Detached House", "Semi-Detached", "Bungalow", "Penthouse", "Room")
    fun go() {
        val base = when (tab) { "rent" -> "/for-rent?"; "com" -> "/search?type=Commercial&"; "land" -> "/search?type=Land&"; "agents" -> "/agents?"; "proj" -> "/search?type=Development&"; else -> "/for-sale?" }
        val q = listOf("city" to city, "type" to (if (tab in listOf("buy", "rent")) type else ""), "min_price" to (if (tab == "agents") "" else lo), "max_price" to (if (tab == "agents") "" else hi)).filter { it.second.isNotBlank() }.joinToString("&") { it.first + "=" + android.net.Uri.encode(it.second.trim()) }
        open((base + q).trimEnd('?', '&'), "Search")
    }
    Column(m.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { tabs.forEach { (k, l) -> Pill(l, tab == k, { tab = k }) } }
        LsField(city, { city = it.take(80) }, "Enter your preferred location", icon = Icons.Outlined.LocationOn)
        if (tab == "buy" || tab == "rent") Box {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.dp, Brand.Line, RoundedCornerShape(14.dp)).clickable { menu = true }.padding(horizontal = 14.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(type.ifEmpty { "Property type" }, color = if (type.isEmpty()) Brand.Muted else Brand.Ink, modifier = Modifier.weight(1f)); Icon(Icons.Outlined.ExpandMore, null, tint = Brand.Muted) }
            DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text("Any type") }, { type = ""; menu = false }); types.forEach { t -> DropdownMenuItem({ Text(t) }, { type = t; menu = false }) } }
        }
        if (tab != "agents") Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { LsField(lo, { v -> lo = v.filter { it.isDigit() } }, "Min price", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)); LsField(hi, { v -> hi = v.filter { it.isDigit() } }, "Max price", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
        PrimaryButton(if (tab == "agents") "Search Agents" else "Search Properties", { go() }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Search)
    }
}
