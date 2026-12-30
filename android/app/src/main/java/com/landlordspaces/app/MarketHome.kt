package com.landlordspaces.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** The phone's last known position, if location was allowed. Never asks and never waits: Home must open instantly. */
fun lastKnownPoint(c: Context): Pair<Double, Double>? {
    val fine = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null
    return try {
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm.getProviders(true).mapNotNull { p -> try { lm.getLastKnownLocation(p) } catch (e: SecurityException) { null } }
            .maxByOrNull { it.time }?.let { Pair(it.latitude, it.longitude) }
    } catch (e: Exception) { null }
}

@Composable
private fun Tag(text: String, bg: Color, fg: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 7.dp, vertical = 3.dp)) { Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
}

/** The approved property card: photo, tags, save, price, title, place, beds and baths. Thin border, no heavy shadow. */
@Composable
fun HomeCard(l: Listing, onClick: () -> Unit, onSave: () -> Unit, modifier: Modifier = Modifier) {
    Surface(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).background(Brand.Bg)) {
                CardMedia(l, Modifier.fillMaxSize())
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (l.verified) Tag("Verified", Brand.SuccessSoft, Brand.Success)
                    if (l.featured) Tag("Featured", Color(0xFFEDE9FE), Color(0xFF6D28D9))
                    Tag(if (l.market == "rent") "To rent" else "For sale", Color(0xB80F172A), Color.White)
                }
                Surface(onClick = onSave, shape = CircleShape, color = Color.White.copy(alpha = 0.94f), modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(if (l.saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (l.saved) "Saved" else "Save", Modifier.size(18.dp), tint = if (l.saved) Brand.Danger else Brand.Ink) }
                }
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(l.fromText + l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink, maxLines = 1)
                    if (l.periodText.isNotEmpty()) Text(" " + l.periodText.removePrefix("/").let { "/ $it" }, fontSize = 12.sp, color = Brand.Muted, maxLines = 1)
                }
                if (l.feeNote.isNotEmpty()) Text(l.feeNote, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.PrimaryDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(l.title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Brand.Ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(14.dp), tint = Brand.Muted)
                    Text(l.area, fontSize = 12.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    l.bedrooms?.let { Spec(Icons.Outlined.Bed, "$it bed" + if (it == 1) "" else "s") }
                    l.bathrooms?.let { Spec(Icons.Outlined.Bathtub, "$it bath" + if (it == 1) "" else "s") }
                    if (l.size > 0) Spec(Icons.Outlined.SquareFoot, sizeText(l))
                }
            }
        }
    }
}

fun sizeText(l: Listing): String {
    val n = if (l.size % 1.0 == 0.0) l.size.toLong().toString() else String.format("%.1f", l.size)
    val u = l.sizeUnit.lowercase()
    return n + " " + when (u) { "", "sqm", "m2", "m²" -> "m²"; "sqft", "ft2" -> "ft²"; else -> l.sizeUnit }
}

/** A Home shortcut. Each one opens a real screen: a native one where it exists, otherwise the signed-in website page. */
private class HomeCat(val icon: ImageVector, val label: String, val tint: Color, val go: () -> Unit)

@Composable
private fun CatTile(c: HomeCat, modifier: Modifier = Modifier) {
    Column(modifier.glass(RoundedCornerShape(16.dp)).clickable(onClickLabel = c.label) { c.go() }.padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.92f)), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, Modifier.size(22.dp), tint = c.tint)
        }
        Text(c.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun QuickCard(icon: ImageVector, title: String, sub: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.glass(RoundedCornerShape(16.dp)).clickable { onClick() }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color(0x335EEAD4)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(19.dp), tint = Glass.Mint) }
        Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Glass.Text, maxLines = 1)
        Text(sub, fontSize = 11.5.sp, color = Glass.Text2, maxLines = 2, lineHeight = 14.sp)
    }
}

private fun Context.say(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()

/** Marketplace Home, Glass design. Everything shown comes from the server or the phone's own cache; nothing is invented.
 *  Phones: one column with the floating bar. Tablets and unfolded foldables: a wider page next to the sidebar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarketHome(
    repo: Repo, wide: Boolean, hinge: Hinge?, env: String, onEnv: (String) -> Unit, openListing: (Int) -> Unit, openSearch: (String, String, String) -> Unit, openWeb: (String, String) -> Unit,
    openNotifications: () -> Unit, openMessages: () -> Unit, openMap: () -> Unit, openWallet: () -> Unit,
    openDeals: () -> Unit = { openWeb("Deals & deposits", "/account/deals") }, openListProperty: () -> Unit = { openWeb("List a property", "/account/listings") }, openProfile: () -> Unit = {},
    openFilters: () -> Unit = { openSearch("", "", "") }, openSavings: () -> Unit = { openWeb("Rent Finance", "/account/rent-savings") }, openConnect: () -> Unit = { openWeb("Landlordspaces Connect", "/connect") },
    openWanted: () -> Unit = { openWeb("Property Requests", "/wanted") }, openPerson: (Int) -> Unit = {}, openGuide: (String) -> Unit = {}, openSaved: () -> Unit = {}, openMortgage: () -> Unit = { openWeb("Mortgage calculator", "/tools/mortgage-calculator") }, openPrefs: () -> Unit = { openWeb("Language & currency", "app:prefs") },
) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var point by remember { mutableStateOf(LocationSync.areaPoint(ctx) ?: lastKnownPoint(ctx)) }
    // v3.11.0: Home follows the shared location state (Near me, or the place being explored).
    val version by LocationContext.version.collectAsState()
    val browse by LocationContext.browse.collectAsState()
    val device by LocationContext.device.collectAsState()
    val placeNow by LocationContext.place.collectAsState()
    val locStatus by LocationContext.status.collectAsState()
    val liveOn by LocationContext.live.collectAsState()
    var switching by remember { mutableStateOf(false) }
    val scopeQ = remember(version, browse) { LocationContext.scopeQuery() }
    val featuredPath = "/listings?page=1&per=12&sort=relevance$scopeQ"
    val nearPath = if (browse.explore) "/listings?page=1&per=12&sort=newest$scopeQ" else (device?.let { d -> Pair(d.lat, d.lng) } ?: point).let { p -> if (p != null) "/listings?near=" + p.first + "," + p.second else "/listings?page=1&per=12&sort=newest" }
    fun fromCache(path: String): List<Listing> = try { repo.session.cacheGet("hm:$path")?.let { JSONObject(it).optJSONArray("listings").objects().map { o -> Listing.from(o) } } ?: emptyList() } catch (e: Exception) { emptyList() }
    var featured by remember { mutableStateOf(fromCache(featuredPath)) }
    var near by remember(nearPath) { mutableStateOf(fromCache(nearPath)) }
    var place by remember { mutableStateOf(LocationSync.area(ctx).ifEmpty { repo.session.cacheGet("hm:place") ?: "" }) }
    var picking by remember { mutableStateOf(false) }
    var unread by remember { mutableIntStateOf(0) }
    var msgs by remember { mutableIntStateOf(0) }
    var balance by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(featured.isEmpty() && near.isEmpty()) }
    var error by remember { mutableStateOf("") }
    var more by remember { mutableStateOf(false) }
    val verifiedPath = "/listings?page=1&per=10&verified=1&sort=relevance$scopeQ"
    var verified by remember { mutableStateOf(fromCache(verifiedPath)) }
    var me by remember { mutableStateOf(repo.session.cacheGet("hm:me") ?: "") }
    var feed by remember { mutableStateOf(repo.session.cacheGet("hm:feed")?.let { try { JSONObject(it) } catch (e: Exception) { null } }) }
    var saved by remember { mutableIntStateOf(0) }
    var myListings by remember { mutableIntStateOf(-1) }
    var avatar by remember { mutableStateOf(repo.session.cacheGet("hm:avatar") ?: "") }

    fun fetch(path: String): List<Listing> {
        val j = repo.session.open("GET", path)
        repo.session.cachePut("hm:$path", j.toString())
        return j.optJSONArray("listings").objects().map { Listing.from(it) }
    }
    fun loadPlace() {
        // The website's location engine names the place and decides the area (a place chosen on the app or the website wins).
        scope.launch { val a = LocationSync.sync(ctx, repo.session); if (a.isNotEmpty()) { place = a; repo.session.cachePut("hm:place", a) }; point = LocationSync.areaPoint(ctx) ?: lastKnownPoint(ctx) }
    }
    fun load() {
        error = ""
        scope.launch { online { fetch(featuredPath) }.onSuccess { featured = it }.onFailure { if (featured.isEmpty() && near.isEmpty()) error = friendly(it) }; loading = false }
        scope.launch { online { fetch(verifiedPath) }.onSuccess { verified = it } }
        scope.launch { online { repo.me() }.onSuccess { u -> me = u.str("name"); avatar = img(u.str("avatar")); repo.session.cachePut("hm:me", me); repo.session.cachePut("hm:avatar", avatar) } }
        scope.launch { online { repo.home() }.onSuccess { h -> val k = h.optJSONObject("kpi"); unread = k?.optInt("unread_notifications") ?: 0; msgs = k?.optInt("unread_messages") ?: 0; saved = k?.optInt("saved") ?: 0; myListings = k?.optInt("my_listings") ?: -1 } }
        scope.launch { online { repo.session.open("GET", "/home/feed?x=1" + LocationContext.countryQuery()) }.onSuccess { f -> feed = f; repo.session.cachePut("hm:feed", f.toString()) } }
        // The balance is shown only as the ledger gives it; if the wallet cannot be read, the card is not shown at all.
        scope.launch {
            online { repo.wallet() }.onSuccess { w ->
                val b = w.optJSONArray("balances").objects().let { l -> l.firstOrNull { it.str("currency") == "NGN" } ?: l.firstOrNull() }
                balance = if (b == null) null else money2(b.optDouble("available", 0.0), b.str("currency").ifEmpty { "NGN" })
            }.onFailure { balance = null }
        }
        loadPlace()
    }
    LaunchedEffect(Unit) { load() }
    val pulse = rememberMarketPulse(repo.session) // v3.30.14: a listing went live, closed or changed
    LaunchedEffect(pulse) { if (pulse > 0) { load(); online { fetch(nearPath) }.onSuccess { near = it } } }
    LaunchedEffect(version) { if (version > 0) { featured = fromCache(featuredPath); verified = fromCache(verifiedPath); load() } }
    LaunchedEffect(nearPath) { online { fetch(nearPath) }.onSuccess { near = it; error = "" }.onFailure { if (featured.isEmpty() && near.isEmpty()) error = friendly(it) } }
    fun toggle(l: Listing) {
        l.saved = !l.saved; featured = featured.toList(); near = near.toList(); verified = verified.toList()
        scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; featured = featured.toList(); near = near.toList(); verified = verified.toList() } }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) load()
        else ctx.say("Location was not allowed. You can still search any area.")
    }
    val locate: () -> Unit = {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) { load(); ctx.say("Updating your location") }
        else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    // v3.12.0: the pin button finds the phone's location; Home never asks on its own (v3.30.16).
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) scope.launch { LocationContext.onForeground(ctx, repo.session, force = true) }
    }
    val askAuto = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) scope.launch {
            if (!LocationSync.servicesOn(ctx)) LocationContext.turnOnRequest(ctx)?.let { turnOn.launch(it) }
            LocationContext.onForeground(ctx, repo.session, force = true)
        }
    }
    val detect: (Boolean) -> Unit = { force ->
        scope.launch {
            when {
                !LocationSync.granted(ctx) -> askAuto.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                !LocationSync.servicesOn(ctx) -> { val r = LocationContext.turnOnRequest(ctx); if (r != null) turnOn.launch(r) else LocationContext.onForeground(ctx, repo.session, force) }
                else -> LocationContext.onForeground(ctx, repo.session, force)
            }
        }
    }
    LaunchedEffect(locStatus) { if (locStatus == "unavailable" && LocationSync.granted(ctx)) { delay(12_000); LocationContext.onForeground(ctx, repo.session, force = true) } }
    LaunchedEffect(Unit) {
        if (LocationSync.granted(ctx)) // never asks by itself
            LocationContext.onForeground(ctx, repo.session)
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (said.isNotEmpty()) openSearch("", "", said)
    }
    val speak: () -> Unit = {
        try { voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a place or the property you want")) }
        catch (e: ActivityNotFoundException) { ctx.say("Voice search is not available on this phone.") }
    }

    val cats = listOf(
        HomeCat(Icons.Outlined.Home, "For Sale", Color(0xFFDC2626)) { openSearch("sell", "", "") },
        HomeCat(Icons.Outlined.Key, "To Rent", Color(0xFF2563EB)) { openSearch("rent", "", "") },
        HomeCat(Icons.Outlined.Explore, "Discover", Brand.Success) { openMap() },
        HomeCat(Icons.Outlined.TrackChanges, "Requests", Color(0xFFEA580C)) { openWanted() },
        HomeCat(Icons.Outlined.Groups, "Connect", Color(0xFF2563EB)) { openConnect() },
        HomeCat(Icons.Outlined.Shield, "Deals", Color(0xFFD97706)) { openDeals() },
        HomeCat(Icons.Outlined.Savings, "Rent Finance", Color(0xFF7C3AED)) { openSavings() },
        HomeCat(Icons.Outlined.GridView, "More", Brand.Primary) { more = true },
    )
    val moreItems = listOf(
        HomeCat(Icons.Outlined.TrackChanges, "Property Requests", Brand.Primary) { openWanted() },
        HomeCat(Icons.Outlined.Groups, "Connect services", Brand.Primary) { openConnect() },
        HomeCat(Icons.Outlined.PhotoLibrary, "Portfolios", Brand.Primary) { Nav621.open(PortfoliosRoute()) },
        HomeCat(Icons.Outlined.AddPhotoAlternate, "My portfolio", Brand.Primary) { Nav621.open(MyPortfolioRoute) },
        HomeCat(Icons.Outlined.Savings, "Rent Finance", Brand.Primary) { openSavings() },
        HomeCat(Icons.Outlined.Calculate, "Mortgage calculator", Brand.Primary) { openMortgage() },
        HomeCat(Icons.Outlined.Landscape, "Land", Brand.Primary) { openSearch("", "land", "") },
        HomeCat(Icons.Outlined.Storefront, "Commercial", Brand.Primary) { openSearch("", "commercial", "") },
        HomeCat(Icons.Outlined.AddHome, "List a property", Brand.Primary) { openListProperty() },
        HomeCat(Icons.Outlined.AccountBalanceWallet, "Wallet", Brand.Primary) { openWallet() },
        HomeCat(Icons.Outlined.VerifiedUser, "Verify document", Brand.Primary) { Nav621.open(DocCheckRoute()) },
        HomeCat(Icons.Outlined.Architecture, "Floor Plan Studio", Brand.Primary) { Nav621.open(FloorPlansRoute) },
        HomeCat(Icons.Outlined.Insights, "Reports", Brand.Primary) { openWeb("Property Analytics", "/account/analytics") },
        HomeCat(Icons.Outlined.Translate, "Language & currency", Brand.Primary) { openPrefs() },
        HomeCat(Icons.Outlined.CardGiftcard, "Referral", Brand.Primary) { openWeb("Referral", "app:referral") },
        HomeCat(Icons.Outlined.Notifications, "Notifications", Brand.Primary) { openNotifications() },
    )

    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LsBrand(38.dp, 21.sp, Glass.Text, tagline = true, taglineColor = Glass.Text2, modifier = Modifier.weight(1f))
            GlassIconButton(Icons.Outlined.AutoAwesome, "Ask Max", { Nav621.open(AiRoute) }) // v3.28.0: the assistant lives in the top bar, not a floating button
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Outlined.ChatBubbleOutline, "Messages", openMessages, msgs)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Outlined.Notifications, "Notifications", openNotifications, unread)
        }
    }
    val locationRow: @Composable (Modifier) -> Unit = { m ->
        Row(m.glass(RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.LocationOn, null, Modifier.size(20.dp), tint = Glass.Mint)
            Column(Modifier.weight(1f).clickable { picking = true }) {
                Text(if (LocationSync.areaKind(ctx) == "preferred") "Your chosen area" else if (point != null) "Current location" else "Your area", fontSize = 11.sp, color = Glass.Text2)
                Text(place.ifEmpty { "Set your location" }, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GlassIconButton(Icons.Outlined.MyLocation, "Use my location", locate)
        }
    }
    val search: @Composable (Modifier) -> Unit = { m ->
        Row(m.height(50.dp).glass(RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().clickable { openSearch("", "", "") }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = Glass.Text2)
                Text("Search properties, areas, agents…", color = Glass.Text2, fontSize = 13.5.sp, maxLines = 1)
            }
            Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClickLabel = "Search by voice") { speak() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Mic, "Search by voice", Modifier.size(21.dp), tint = Glass.Text) }
        }
    }
    // The banner shows real featured properties, each with its own photo and name, never a stock picture.
    val hero: @Composable (Modifier, Boolean) -> Unit = { m, big ->
        val slides = featured.filter { it.cover.isNotEmpty() }.take(3)
        val pager = rememberPagerState { maxOf(1, slides.size) }
        LaunchedEffect(slides.size) { if (slides.size > 1) while (true) { delay(5000); pager.animateScrollToPage((pager.currentPage + 1) % slides.size) } }
        Box(m.height(if (big) 220.dp else 186.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, Glass.Edge, RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Glass.E2, Glass.E1)))) {
            if (slides.isNotEmpty()) HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
                val l = slides[i]
                Box(Modifier.fillMaxSize().clickable { openListing(l.id) }) {
                    AsyncImage(model = l.cover, contentDescription = l.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xE6041F1C), Color(0x80041F1C), Color(0x1A041F1C)))))
                    Text(l.title + " · " + l.priceText, fontSize = 11.sp, color = Color(0xD9FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 12.dp).widthIn(max = 180.dp))
                }
            }
            Column(Modifier.fillMaxHeight().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Text("Find, Buy, Rent,\nInvest & Manage\nProperties", fontWeight = FontWeight.ExtraBold, fontSize = if (big) 27.sp else 23.sp, lineHeight = if (big) 31.sp else 27.sp, color = Color.White)
                Row(Modifier.clip(RoundedCornerShape(20.dp)).background(Brand.Primary).border(1.dp, Color(0x665EEAD4), RoundedCornerShape(20.dp)).clickable { openSearch("", "", "") }.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("On Landlordspaces", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp); Icon(Icons.Outlined.ArrowForward, null, Modifier.size(15.dp), tint = Color.White)
                }
            }
            if (slides.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(slides.size) { i -> Box(Modifier.size(if (i == pager.currentPage) 9.dp else 7.dp).clip(CircleShape).background(if (i == pager.currentPage) Color.White else Color(0x80FFFFFF))) }
            }
        }
    }
    val walletCard: @Composable () -> Unit = {
        val b = balance
        if (b != null) Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(listOf(Glass.E2, Glass.E1))).border(1.dp, Color(0x595EEAD4), RoundedCornerShape(16.dp))
                .clickable { openWallet() }.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Glass.Mint)
            Column(Modifier.weight(1f)) {
                Text("Wallet · available", fontSize = 11.5.sp, color = Color(0xFFB9DCD6))
                Text(b, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
            Icon(Icons.Outlined.ChevronRight, "Open wallet", tint = Color.White)
        }
    }
    val connectBanner: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF0B5953), Color(0xFF0F766E)))).border(1.dp, Color(0x665EEAD4), RoundedCornerShape(20.dp))
            .clickable { openConnect() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(46.dp).clip(CircleShape).background(Color(0x33FFFFFF)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Engineering, null, Modifier.size(24.dp), tint = Color.White) }
            Column(Modifier.weight(1f)) {
                Text("Landlordspaces Connect", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Color.White)
                Text("Inspectors, agents, professionals & more.", fontSize = 12.5.sp, color = Color(0xD9FFFFFF))
            }
            Box(Modifier.size(36.dp).clip(CircleShape).background(Brand.Gold), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.ChevronRight, "Open Connect", tint = Color(0xFF1F1300)) }
        }
    }
    val errorBox: @Composable () -> Unit = {
        if (error.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) {
            Text(error, color = Glass.Text, fontSize = 13.5.sp)
            PrimaryButton("Try again", { loading = true; load() })
        }
    }
    val nearRow: @Composable (Listing) -> Unit = { l ->
        Row(Modifier.fillMaxWidth().solid(RoundedCornerShape(14.dp)).clickable { openListing(l.id) }.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(model = l.cover, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(84.dp, 64.dp).clip(RoundedCornerShape(10.dp)).background(Brand.Bg))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(l.fromText + l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = Brand.Ink)
                    if (l.periodText.isNotEmpty()) Text(" / " + l.periodText.removePrefix("/"), fontSize = 11.5.sp, color = Brand.Muted)
                }
                if (l.feeNote.isNotEmpty()) Text(l.feeNote, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.PrimaryDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(l.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(l.area, fontSize = 11.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    // The badge and heading say "Verified" only when the website has verified those listings.
    val verifiedOnly = verified.isNotEmpty()
    val shown = if (verifiedOnly) verified else featured
    val nearTitle = if (point == null) "Recently added" else if (LocationSync.areaKind(ctx) == "preferred") "Near " + place.substringBefore(",") else "Near you"

    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) {
            // v3.8.0: the approved light homepage, top to bottom as in the reference design.
            RefreshBox(loading, { load() }) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = navSpace()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { Box(Modifier.statusBarsPadding()) { HomeHeader(msgs, unread, avatar, me.ifEmpty { repo.session.name }, openMessages, openNotifications, openProfile) } }
                item { Welcome(me.ifEmpty { repo.session.name }) }
                item { HomeSearchBar({ openSearch("", "", "") }, speak, openFilters) }
                item {
                    HomeLocationCard(if (browse.explore) (browse.flag + " " + browse.label).trim() else placeNow?.label?.ifEmpty { null } ?: place,
                        if (browse.explore) "Exploring" else when (locStatus) {
                            "locating", "idle", "denied", "off", "unavailable" -> "Detecting your location"
                            else -> (if (liveOn) "Live location" else "Current location") + (device?.takeIf { it.fresh }?.let { d -> " · within " + (if (d.accuracy < 1000) "${d.accuracy.toInt().coerceAtLeast(1)} m" else "%.1f km".format(d.accuracy / 1000)) } ?: "")
                        },
                        locStatus != "ready" && !browse.explore, !browse.explore,
                        { switching = true }, { if (browse.explore) scope.launch { LocationContext.useHere(ctx, repo.session) } else detect(true) })
                }
                item { PromoBanner(featured, { openSearch("", "", "") }, { openSearch("verified", "", "") }, openSavings, openConnect) }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            Triple(Icons.Outlined.Home, "For Sale") { openSearch("sell", "", "") },
                            Triple(Icons.Outlined.Key, "To Rent") { openSearch("rent", "", "") },
                            Triple(Icons.Outlined.Explore, "Discover") { openMap() },
                            Triple(Icons.Outlined.LocalOffer, "Deals") { openDeals() },
                            Triple(Icons.Outlined.GridView, "More") { more = true },
                        ).forEach { (icon, label, go) -> CategoryTile(icon, label, go, Modifier.weight(1f)) }
                    }
                }
                item { GlassEnvSwitch(env, onEnv, Modifier.fillMaxWidth()) }
                item { errorBox() }
                item { SectionTitle(if (verifiedOnly) "Verified Properties" else "Featured Properties", "See All") { openSearch(if (verifiedOnly) "verified" else "", "", "") } }
                if (loading && shown.isEmpty()) items(3) { RowCardSkeleton() }
                else if (shown.isEmpty() && error.isEmpty()) item { Text("No properties to show here yet. Try another area or search.", color = Glass.Text2, fontSize = 13.5.sp) }
                items(shown.take(4), key = { "v" + it.id }) { l -> RowCard(l, { openListing(l.id) }, { toggle(l) }) }
                // v3.9.0: the long home page. Every section is real website data and hides itself when it has nothing to show.
                item { ActivityStrip(msgs, unread, saved, myListings, openMessages, openNotifications, openSaved, openListProperty) }
                feed?.optJSONObject("market")?.let { m -> item { MarketSnapshot(m, { openSearch("", "", "") }, { openSearch("rent", "", "") }, { openSearch("sell", "", "") }, openWanted) } }
                item { ListingRail(repo, "New this week", "/listings?page=1&per=10&sort=newest&new_days=7$scopeQ", "See all", { openSearch("", "", "") }, openListing) }
                item { ServicesNear(repo, browse, device, placeNow, version, openConnect) }
                item { PeopleIn(repo, browse, placeNow, version, openPerson) }
                if (near.isNotEmpty()) item { StaticRail(nearTitle, near, "Map", openMap, openListing) { toggle(it) } }
                item { ListingRail(repo, "Price drops", "/listings?page=1&per=10&sort=newest&price_reduced=1$scopeQ", "See all", { openSearch("", "", "") }, openListing) }
                item { ListingRail(repo, "Homes to rent", "/listings?page=1&per=10&sort=relevance&market=rent$scopeQ", "See all", { openSearch("rent", "", "") }, openListing) }
                item { ListingRail(repo, "For sale", "/listings?page=1&per=10&sort=relevance&market=sell$scopeQ", "See all", { openSearch("sell", "", "") }, openListing) }
                feed?.optJSONArray("areas").objects().takeIf { it.isNotEmpty() }?.let { a -> item { AreasRail(a) { label -> openSearch("", "", label) } } }
                item { ListingRail(repo, "Land and plots", "/listings?page=1&per=10&sort=newest&cat=land$scopeQ", "See all", { openSearch("", "land", "") }, openListing) }
                item { ListingRail(repo, "Commercial spaces", "/listings?page=1&per=10&sort=newest&cat=commercial$scopeQ", "See all", { openSearch("", "commercial", "") }, openListing) }
                feed?.optJSONArray("listers").objects().takeIf { it.isNotEmpty() }?.let { l -> item { ListersRail(l, openPerson) } }
                item { ListingRail(repo, "Property Requests", "/listings?page=1&per=10&sort=newest&market=wanted$scopeQ", "See all", openWanted, openListing) }
                item { ServicesGrid(openConnect, openMortgage, openSavings, openWanted, { openWeb("Property valuation", "/tools/valuation") }, openDeals) }
                feed?.optJSONArray("guides").objects().takeIf { it.isNotEmpty() }?.let { g -> item { GuidesList(g, openGuide) } }
                item { DocCheckCard() } // v3.30.24: at the end of the page, above the footer
                item { HomeFooter(openListProperty) }
            } }
        } else {
            // Unfolded foldable or tablet: the flagship layout, one wide page beside the sidebar.
            LazyVerticalGrid(GridCells.Adaptive(220.dp), Modifier.fillMaxSize().statusBarsPadding(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        locationRow(Modifier.widthIn(max = 320.dp).weight(1f, fill = false))
                        Spacer(Modifier.weight(1f))
                        GlassIconButton(Icons.Outlined.Search, "Search", { openSearch("", "", "") })
                        GlassIconButton(Icons.Outlined.Mic, "Search by voice", speak)
                        GlassIconButton(Icons.Outlined.AutoAwesome, "Ask Max", { Nav621.open(AiRoute) })
                        GlassIconButton(Icons.Outlined.ChatBubbleOutline, "Messages", openMessages, msgs)
                        GlassIconButton(Icons.Outlined.Notifications, "Notifications", openNotifications, unread)
                        GlassIconButton(Icons.Outlined.AccountCircle, "Profile", openProfile)
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { hero(Modifier.fillMaxWidth(), true) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { (cats.take(6) + cats.last()).forEach { c -> CatTile(c, Modifier.weight(1f)) } }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Quick Actions", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Glass.Text) }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuickCard(Icons.Outlined.AddCircleOutline, "List Property", "Post a property in minutes", openListProperty, Modifier.weight(1f))
                        QuickCard(Icons.Outlined.PersonSearch, "Find a House", "Tell us what you need", { openWeb("Find a house", "/account/find/agent") }, Modifier.weight(1f))
                        QuickCard(Icons.Outlined.EventAvailable, "Book Inspection", "Pick a property, then a viewing time", { openSearch("", "", "") }, Modifier.weight(1f))
                        QuickCard(Icons.Outlined.AccountBalanceWallet, "My Wallet", balance ?: "Manage your funds", openWallet, Modifier.weight(1f))
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { errorBox() }
                item(span = { GridItemSpan(maxLineSpan) }) { GlassSectionHead("Featured Properties", "See All", { openSearch("", "", "") }) }
                if (loading && featured.isEmpty()) items(3) { Box(Modifier.height(250.dp).glass(RoundedCornerShape(16.dp))) }
                items(featured, key = { "f" + it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }) }
                item(span = { GridItemSpan(maxLineSpan) }) { connectBanner() }
                item(span = { GridItemSpan(maxLineSpan) }) { GlassSectionHead(nearTitle, "Map", openMap) }
                items(near, key = { "n" + it.id }) { l -> nearRow(l) }
                item(span = { GridItemSpan(maxLineSpan) }) { DocCheckCard() }
            }
        }
    }

    if (switching) CountrySwitcher(repo.session) { switching = false }
    if (picking) AreaPicker(repo.session) { changed -> picking = false; if (changed) { place = LocationSync.area(ctx); point = LocationSync.areaPoint(ctx) ?: lastKnownPoint(ctx); load() } }
    if (more) ModalBottomSheet(onDismissRequest = { more = false }, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("More", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink)
            moreItems.chunked(4).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { c -> CatTile(HomeCat(c.icon, c.label, c.tint) { more = false; c.go() }, Modifier.weight(1f)) } } }
        }
    }
}


// ---------------------------------------------------------------- v3.8.0 homepage parts (reference design)

@Composable
private fun HeaderIcon(icon: ImageVector, label: String, count: Int, dot: Boolean, onClick: () -> Unit) {
    // v3.17.0: the badge sits outside the rounded button, so it is never cut off
    Box(Modifier.size(46.dp), contentAlignment = Alignment.BottomStart) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFFF3F6F5)).clickable(onClickLabel = if (count > 0) "$label, $count new" else label) { onClick() }, contentAlignment = Alignment.Center) {
            if (label == "Ask Max") MaxFace(32.dp, label) else Icon(icon, label, Modifier.size(22.dp), tint = Brand.Ink)
            if (count <= 0 && dot) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).clip(CircleShape).background(Brand.Success))
        }
        if (count > 0) Box(Modifier.align(Alignment.TopEnd).defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(Color(0xFFDC2626)).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (count > 99) "99+" else "$count", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
private fun HomeHeader(msgs: Int, unread: Int, avatar: String, name: String, openMessages: () -> Unit, openNotifications: () -> Unit, openProfile: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LsLogo(42.dp)
            Column {
                LsWordmark(19.sp, Brand.Ink)
                Text("Find, list, rent and buy property you can trust.", fontSize = 11.sp, lineHeight = 14.sp, color = Glass.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        HeaderIcon(Icons.Outlined.AutoAwesome, "Ask Max", 0, false) { Nav621.open(AiRoute) }
        HeaderIcon(Icons.Outlined.ChatBubbleOutline, "Messages", msgs, false, openMessages)
        HeaderIcon(Icons.Outlined.Notifications, "Notifications", unread, false, openNotifications)
        Box(Modifier.size(40.dp).clip(CircleShape).border(2.dp, Brand.MintSoft, CircleShape).clickable(onClickLabel = "Profile") { openProfile() }, contentAlignment = Alignment.Center) {
            Avatar(avatar, name, 40.dp)
        }
    }
}

@Composable
private fun Welcome(name: String) {
    val first = name.trim().split(" ").firstOrNull().orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (first.isNotEmpty()) "Welcome back, $first" else "Welcome back", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Explore verified properties, opportunities and services.", fontSize = 13.5.sp, color = Glass.Text2)
    }
}

@Composable
private fun HomeSearchBar(open: () -> Unit, voice: () -> Unit, filters: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).shadow(3.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x22000000), spotColor = Color(0x22000000)).clip(RoundedCornerShape(18.dp)).background(Color.White)
        .border(1.dp, Glass.Edge, RoundedCornerShape(18.dp)), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).fillMaxHeight().clickable(onClickLabel = "Search") { open() }.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Search, null, Modifier.size(22.dp), tint = Brand.Primary)
            Text("Search properties, locations, agents...", color = Glass.Text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClickLabel = "Search by voice") { voice() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Mic, "Search by voice", Modifier.size(21.dp), tint = Brand.Ink) }
        Box(Modifier.fillMaxHeight().width(56.dp).background(Brand.MintSoft).clickable(onClickLabel = "Filters") { filters() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Tune, "Filters", Modifier.size(22.dp), tint = Brand.Primary) }
    }
}

@Composable
internal fun HomeLocationCard(place: String, label: String, locating: Boolean, beacon: Boolean, pick: () -> Unit, gps: () -> Unit) {
    // v3.15.0: in Near me mode the beacon pulses all the time while the app follows the phone live: fast while it is
    // still finding the position, slower and calmer once it has it.
    val pulse = rememberInfiniteTransition(label = "beacon")
    val period = if (locating) 1400 else 2400
    val wave by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(period, easing = LinearEasing)), label = "wave")
    val glow by pulse.animateFloat(0.55f, 1f, infiniteRepeatable(tween(period / 2, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val spin by pulse.animateFloat(0f, 360f, infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "spin")
    val dots by pulse.animateFloat(0f, 3.99f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "dots")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (beacon) Color(0xFFE8F5F1) else Color(0xFFF3F6F5)).padding(start = 8.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (beacon) {
                listOf(wave, (wave + 0.5f) % 1f).forEach { w ->
                    Box(Modifier.size(40.dp).graphicsLayer { scaleX = 0.35f + w * 0.75f; scaleY = 0.35f + w * 0.75f; alpha = (1f - w) * (if (locating) 0.55f else 0.42f) }
                        .clip(CircleShape).background(Brand.Primary))
                }
                Box(Modifier.size(26.dp).graphicsLayer { alpha = glow }.clip(CircleShape).background(Color(0x332DD4BF)))
            }
            Icon(Icons.Filled.LocationOn, null, Modifier.size(24.dp).graphicsLayer { if (beacon) { scaleX = 0.92f + glow * 0.12f; scaleY = 0.92f + glow * 0.12f } },
                tint = if (beacon) Color(0xFF0D9488) else Brand.Primary)
        }
        Column(Modifier.weight(1f).clickable(onClickLabel = "Choose a location") { pick() }) {
            Text(if (locating) label + ".".repeat(dots.toInt()) else label, fontSize = 11.5.sp, color = if (beacon) Brand.Primary else Glass.Text2,
                fontWeight = if (beacon) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(place.ifEmpty { if (locating) "Finding where you are" else "Set your location" }, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), tint = Brand.Ink)
            }
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (beacon) Brand.Primary.copy(alpha = 0.12f) else Color.Transparent).clickable(onClickLabel = "Use my GPS location") { gps() }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.MyLocation, "Use my GPS location", Modifier.size(21.dp).graphicsLayer { if (locating) rotationZ = spin; if (beacon) alpha = glow }, tint = Brand.Primary)
        }
        Text("Change", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { pick() }.padding(horizontal = 8.dp, vertical = 8.dp))
    }
}

/** Home asks for location by itself once per app run (the Android permission dialog shows only if it was never answered). */

private class Campaign(val title: String, val cta: String, val go: () -> Unit)

/** Four campaigns, each over a real property photo from the website (no stock pictures). */
@Composable
private fun PromoBanner(featured: List<Listing>, explore: () -> Unit, verified: () -> Unit, savings: () -> Unit, connect: () -> Unit) {
    val campaigns = listOf(
        Campaign("Find, Buy, Rent,\nInvest & Manage\nProperties", "Explore Properties", explore),
        Campaign("Verified homes\nyou can trust", "See verified", verified),
        Campaign("Save towards\nyour next rent", "Start saving", savings),
        Campaign("Inspectors, agents\nand professionals", "Get help", connect),
    )
    val photos = featured.filter { it.cover.isNotEmpty() }.map { it.cover }
    val pager = rememberPagerState { campaigns.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { delay(5500); pager.animateScrollToPage((pager.currentPage + 1) % campaigns.size) } }
    Box(Modifier.fillMaxWidth().height(178.dp).clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary)))) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            val c = campaigns[i]
            Box(Modifier.fillMaxSize()) {
                photos.getOrNull(i % maxOf(1, photos.size))?.let { AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xF2064E3B), 0.45f to Color(0xCC065F46), 1f to Color(0x10065F46))))
                Column(Modifier.fillMaxHeight().padding(18.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Text(c.title, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 25.sp, color = Color.White)
                    Row(Modifier.clip(RoundedCornerShape(22.dp)).background(Color.White).clickable(onClickLabel = c.cta) { c.go() }.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(c.cta, color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp); Icon(Icons.Outlined.ArrowForward, null, Modifier.size(16.dp), tint = Brand.Primary)
                    }
                }
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.9f)).padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(campaigns.size) { i ->
                Box(Modifier.size(9.dp).clip(CircleShape).background(if (i == pager.currentPage) Brand.Primary else Color.Transparent).border(1.5.dp, Brand.Primary, CircleShape)
                    .clickable(onClickLabel = "Show banner ${i + 1}") { scope.launch { pager.animateScrollToPage(i) } })
            }
        }
    }
}

@Composable
private fun CategoryTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.shadow(2.dp, RoundedCornerShape(16.dp), ambientColor = Color(0x1A000000), spotColor = Color(0x1A000000)).clip(RoundedCornerShape(16.dp)).background(Color(0xFFF1F8F5))
        .clickable(onClickLabel = label) { onClick() }.padding(vertical = 12.dp, horizontal = 2.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(26.dp), tint = Brand.Primary)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SectionTitle(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f))
        Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { onAction() }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(action, color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 14.sp); Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Brand.Primary)
        }
    }
}

@Composable
private fun SpecIcon(icon: ImageVector, n: Int, what: String) {
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "$n $what" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(17.dp), tint = Glass.Text2); Text("$n", fontSize = 13.sp, color = Brand.Ink, fontWeight = FontWeight.Medium)
    }
}

/** The reference listing card: photo left (Verified badge only when the website verified it, save heart), details right. */
@Composable
fun RowCard(l: Listing, onClick: () -> Unit, onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(138.dp).shadow(3.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x22000000), spotColor = Color(0x22000000)).clip(RoundedCornerShape(18.dp)).background(Color.White).clickable(onClickLabel = l.title) { onClick() }) {
        Box(Modifier.fillMaxHeight().weight(0.52f).clip(RoundedCornerShape(18.dp)).background(Brand.Bg)) {
            if (l.cover.isNotEmpty()) CardMedia(l, Modifier.fillMaxSize())
            else Icon(Icons.Outlined.HomeWork, null, Modifier.align(Alignment.Center).size(36.dp), tint = Glass.Text2)
            Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { // v3.30.3: Featured is labelled in words
                if (l.verified) Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF0B6B45)).padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.CheckCircle, null, Modifier.size(13.dp), tint = Color.White); Text("Verified", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            }
                if (l.featured) Text("Featured", color = Color(0xFF4C1D95), fontSize = 11.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFFEDE9FE)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape).background(Color.White).clickable(onClickLabel = if (l.saved) "Remove from Saved" else "Save") { onSave() }, contentAlignment = Alignment.Center) {
                Icon(if (l.saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (l.saved) "Saved" else "Save", Modifier.size(20.dp), tint = Color(0xFFDC2626))
            }
            Text(when (l.market) { "rent" -> "To Rent"; "buy" -> "Request"; else -> "For Sale" }, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xB30F172A)).padding(horizontal = 7.dp, vertical = 2.dp))
        }
        Column(Modifier.weight(0.48f).fillMaxHeight().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(l.title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 18.sp, color = Brand.Ink, maxLines = if (l.alsoListed > 0) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (l.alsoListed > 0) Text("Also listed by " + l.alsoListed + " other agent" + (if (l.alsoListed > 1) "s" else ""), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(l.fromText + l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color(0xFF0B6B45), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (l.periodText.isNotEmpty()) Text(" / " + l.periodText.removePrefix("/"), fontSize = 12.sp, color = Glass.Text2, maxLines = 1)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(Icons.Outlined.LocationOn, null, Modifier.size(15.dp), tint = Brand.Primary)
                Text(l.area.ifEmpty { "Location on request" }, fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                l.bedrooms?.let { SpecIcon(Icons.Outlined.Bed, it, "bedrooms") }
                l.bathrooms?.let { SpecIcon(Icons.Outlined.Bathtub, it, "bathrooms") }
                l.parking?.let { SpecIcon(Icons.Outlined.DirectionsCar, it, "parking spaces") }
            }
        }
    }
}

@Composable
private fun RowCardSkeleton() {
    val t = rememberInfiniteTransition(label = "sk")
    val a by t.animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Row(Modifier.fillMaxWidth().height(138.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)) {
        Box(Modifier.fillMaxHeight().weight(0.52f).background(Color(0xFFE7EEEC).copy(alpha = a)))
        Column(Modifier.weight(0.48f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { i -> Box(Modifier.fillMaxWidth(if (i == 2) 0.5f else 0.9f).height(14.dp).clip(RoundedCornerShape(7.dp)).background(Color(0xFFE7EEEC).copy(alpha = a))) }
        }
    }
}


// ---------------------------------------------------------------- v3.9.0 long home page sections

@Composable
private fun RailHead(title: String, action: String, onAction: () -> Unit) = SectionTitle(title, action, onAction)

/** A horizontal row of listings from one website search; hidden when the search has nothing. */
@Composable
private fun ListingRail(repo: Repo, title: String, path: String, action: String, onAction: () -> Unit, openListing: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember(path) { mutableStateOf<List<Listing>>(try { repo.session.cacheGet("hm:$path")?.let { JSONObject(it).optJSONArray("listings").objects().map { o -> Listing.from(o) } } ?: emptyList() } catch (e: Exception) { emptyList() }) }
    LaunchedEffect(path) { online { repo.session.open("GET", path) }.onSuccess { j -> repo.session.cachePut("hm:$path", j.toString()); rows = j.optJSONArray("listings").objects().map { Listing.from(it) } } }
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RailHead(title, action, onAction)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows, key = { it.id }) { l -> HomeCard(l, { openListing(l.id) }, { l.saved = !l.saved; rows = rows.toList(); scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; rows = rows.toList() } } }, Modifier.width(250.dp)) }
        }
    }
}

@Composable
private fun StaticRail(title: String, rows: List<Listing>, action: String, onAction: () -> Unit, openListing: (Int) -> Unit, onSave: (Listing) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RailHead(title, action, onAction)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(rows, key = { "s" + it.id }) { l -> HomeCard(l, { openListing(l.id) }, { onSave(l) }, Modifier.width(250.dp)) } }
    }
}

@Composable
private fun ActivityStrip(msgs: Int, unread: Int, saved: Int, mine: Int, openMessages: () -> Unit, openNotifications: () -> Unit, openSaved: () -> Unit, openList: () -> Unit) {
    if (mine < 0) return // signed out or not loaded: nothing personal to show
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Your activity", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple(Icons.Outlined.ChatBubbleOutline, "$msgs", "Unread messages") to openMessages, Triple(Icons.Outlined.Notifications, "$unread", "New alerts") to openNotifications,
                Triple(Icons.Outlined.FavoriteBorder, "$saved", "Saved") to openSaved, Triple(Icons.Outlined.HomeWork, "$mine", "My properties") to openList).forEach { (t, go) ->
                Column(Modifier.weight(1f).glass(RoundedCornerShape(16.dp)).clickable(onClickLabel = t.third) { go() }.padding(vertical = 12.dp, horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Icon(t.first, null, Modifier.size(20.dp), tint = Brand.Primary)
                    Text(t.second, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                    Text(t.third, fontSize = 10.5.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MarketSnapshot(m: JSONObject, all: () -> Unit, rent: () -> Unit, sale: () -> Unit, wanted: () -> Unit) {
    fun n(k: String) = java.text.NumberFormat.getIntegerInstance().format(m.optInt(k))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary))).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Market today", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text("Live count", color = Color(0xCCFFFFFF), fontSize = 11.5.sp)
        }
        Row(Modifier.fillMaxWidth()) {
            listOf(Triple(n("live"), "Live properties", all), Triple(n("new_week"), "New this week", all), Triple(n("verified"), "Verified", all)).forEach { (v, l, go) ->
                Column(Modifier.weight(1f).clickable { go() }) { Text(v, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold); Text(l, color = Color(0xD9FFFFFF), fontSize = 12.sp) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("To rent " + n("to_rent") to rent, "For sale " + n("for_sale") to sale, "Requests " + n("wanted") to wanted).forEach { (t, go) ->
                Text(t, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x26FFFFFF)).clickable { go() }.padding(horizontal = 8.dp, vertical = 8.dp))
            }
        }
        if (m.optInt("price_drops") > 0) Text(n("price_drops") + " properties have dropped their price", color = Color(0xD9FFFFFF), fontSize = 12.5.sp)
    }
}

@Composable
private fun AreasRail(areas: List<JSONObject>, open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Popular areas", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(areas, key = { it.str("label") + it.str("country") }) { a ->
                Box(Modifier.size(150.dp, 180.dp).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary))).clickable(onClickLabel = a.str("label")) { open(a.str("city")) }) {
                    if (a.str("cover").isNotEmpty()) AsyncImage(model = img(a.str("cover")), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color(0xD9000000))))
                    Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
                        Text(a.str("city"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${a.optInt("listings")} properties", color = Color(0xD9FFFFFF), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ListersRail(people: List<JSONObject>, open: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Top agents and landlords", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(people, key = { it.optInt("id") }) { p ->
                Column(Modifier.width(150.dp).glass(RoundedCornerShape(18.dp)).clickable(onClickLabel = p.str("name")) { open(p.optInt("id")) }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Avatar(img(p.str("avatar")), p.str("name"), 56.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.str("name"), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        if (p.optBoolean("verified")) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 3.dp).size(15.dp), tint = Brand.Primary)
                    }
                    Text(p.str("type_label"), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
                    Text("${p.optInt("listings")} properties", fontSize = 12.sp, color = Brand.Primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun ServicesGrid(connect: () -> Unit, mortgage: () -> Unit, savings: () -> Unit, wanted: () -> Unit, valuation: () -> Unit, deals: () -> Unit) {
    val items = listOf(
        Triple(Icons.Outlined.FactCheck, "Book an inspector", connect), Triple(Icons.Outlined.Engineering, "Hire a professional", connect),
        Triple(Icons.Outlined.PersonSearch, "Find a house for me", connect), Triple(Icons.Outlined.Calculate, "Mortgage calculator", mortgage),
        Triple(Icons.Outlined.QueryStats, "Property valuation", valuation), Triple(Icons.Outlined.Savings, "Rent Savings", savings),
        Triple(Icons.Outlined.Shield, "Deal Guard", deals), Triple(Icons.Outlined.TrackChanges, "Post a Property Request", wanted),
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Services", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        items.chunked(2).forEach { r ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                r.forEach { (icon, label, go) ->
                    Row(Modifier.weight(1f).glass(RoundedCornerShape(16.dp)).clickable(onClickLabel = label) { go() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(20.dp), tint = Brand.Primary) }
                        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun GuidesList(guides: List<JSONObject>, open: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Guides and help", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        guides.take(6).forEach { g ->
            Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(16.dp)).clickable(onClickLabel = g.str("title")) { open(g.str("slug")) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.MenuBook, null, tint = Brand.Primary)
                Column(Modifier.weight(1f)) {
                    Text(g.str("title"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (g.str("summary").isNotEmpty()) Text(g.str("summary"), fontSize = 12.5.sp, color = Glass.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
            }
        }
    }
}

@Composable
private fun HomeFooter(list: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.MintSoft).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Have a property to let or sell?", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
            Text("List it in minutes. You can write it with no internet and it sends when you are back online.", fontSize = 13.sp, color = Glass.Text2)
            PrimaryButton("List a property", list, Modifier.fillMaxWidth())
        }
        LsLogo(34.dp)
        Text("Landlordspaces · version " + BuildConfig.VERSION_NAME, fontSize = 11.5.sp, color = Glass.Text2)
    }
}


/** Service providers who cover where the person is (or the place they explore), by the areas each provider covers. */
@Composable
private fun ServicesNear(repo: Repo, browse: Browse, device: DeviceFix?, place: PlaceInfo?, version: Int, openConnect: () -> Unit) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val path = if (browse.explore) "/services/near?country=" + java.net.URLEncoder.encode(browse.country, "UTF-8") + (if (browse.city.isNotEmpty()) "&city=" + java.net.URLEncoder.encode(browse.city, "UTF-8") else "")
               else if (device != null) "/services/near?lat=" + device.lat + "&lng=" + device.lng
               else if (place != null && place.country.isNotEmpty()) "/services/near?country=" + java.net.URLEncoder.encode(place.country, "UTF-8") else ""
    LaunchedEffect(path, version) { if (path.isNotEmpty()) online { repo.session.open("GET", path) }.onSuccess { rows = it.optJSONArray("providers").objects() } }
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(if (browse.explore) "Services in " + browse.label.substringBefore(",") else "Services near you", "All", openConnect)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows.take(12), key = { it.optInt("provider_id") }) { p ->
                Column(Modifier.width(190.dp).glass(RoundedCornerShape(18.dp)).clickable { openConnect() }.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(if (p.optBoolean("available_now")) Brand.Success else Glass.Text2))
                        Text(p.str("availability"), fontSize = 11.5.sp, color = Glass.Text2)
                    }
                    Text(p.str("name"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p.optJSONArray("roles").strings().joinToString(", "), fontSize = 12.sp, color = Brand.Primary, maxLines = 1)
                    Text("Covers " + p.str("covers") + (if (!p.isNull("distance_km")) " · about " + p.optInt("distance_km") + " km" else ""), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 2)
                }
            }
        }
    }
}

/** Agents and landlords with live listings in the place being looked at. */
@Composable
private fun PeopleIn(repo: Repo, browse: Browse, place: PlaceInfo?, version: Int, openPerson: (Int) -> Unit) {
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val country = if (browse.explore) browse.country else place?.country ?: ""
    val city = if (browse.explore) browse.city else place?.city ?: ""
    val state = if (browse.explore) browse.state else ""
    LaunchedEffect(country, state, city, version) {
        if (country.isEmpty()) return@LaunchedEffect
        val p = "/people/in?country=" + java.net.URLEncoder.encode(country, "UTF-8") + (if (state.isNotEmpty()) "&state=" + java.net.URLEncoder.encode(state, "UTF-8") else "") + (if (city.isNotEmpty()) "&city=" + java.net.URLEncoder.encode(city, "UTF-8") else "")
        online { repo.session.open("GET", p) }.onSuccess { rows = it.optJSONArray("people").objects() }
    }
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Agents and landlords in " + (city.ifEmpty { state.ifEmpty { country } }), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(rows, key = { it.optInt("id") }) { p ->
                Column(Modifier.width(150.dp).glass(RoundedCornerShape(18.dp)).clickable { openPerson(p.optInt("id")) }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Avatar(img(p.str("avatar")), p.str("name"), 52.dp)
                    Text(p.str("name"), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(p.str("type_label") + (if (p.optBoolean("verified")) " · verified" else ""), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
                    Text("${p.optInt("listings")} properties", fontSize = 12.sp, color = Brand.Primary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
