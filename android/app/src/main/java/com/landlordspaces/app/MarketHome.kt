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
                AsyncImage(model = l.cover, contentDescription = l.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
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
                    Text(l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink, maxLines = 1)
                    if (l.periodText.isNotEmpty()) Text(" " + l.periodText.removePrefix("/").let { "/ $it" }, fontSize = 12.sp, color = Brand.Muted, maxLines = 1)
                }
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
) {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var point by remember { mutableStateOf(LocationSync.areaPoint(ctx) ?: lastKnownPoint(ctx)) }
    val featuredPath = "/listings?page=1&per=12&sort=relevance"
    val nearPath = point.let { p -> if (p != null) "/listings?near=" + p.first + "," + p.second else "/listings?page=1&per=12&sort=newest" }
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
        scope.launch { online { repo.home() }.onSuccess { h -> unread = h.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0; msgs = h.optJSONObject("kpi")?.optInt("unread_messages") ?: 0 } }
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
    LaunchedEffect(nearPath) { online { fetch(nearPath) }.onSuccess { near = it; error = "" }.onFailure { if (featured.isEmpty() && near.isEmpty()) error = friendly(it) } }
    fun toggle(l: Listing) {
        l.saved = !l.saved; featured = featured.toList(); near = near.toList()
        scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; featured = featured.toList(); near = near.toList() } }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) load()
        else ctx.say("Location was not allowed. You can still search any area.")
    }
    val locate: () -> Unit = {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) { load(); ctx.say("Updating your location") }
        else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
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
        HomeCat(Icons.Outlined.TrackChanges, "Wanted", Color(0xFFEA580C)) { openWeb("Wanted", "/wanted") },
        HomeCat(Icons.Outlined.Groups, "Connect", Color(0xFF2563EB)) { openWeb("Landlordspaces Connect", "/connect") },
        HomeCat(Icons.Outlined.Shield, "Deals", Color(0xFFD97706)) { openDeals() },
        HomeCat(Icons.Outlined.Savings, "Rent Finance", Color(0xFF7C3AED)) { openWeb("Rent Finance", "/account/rent-savings") },
        HomeCat(Icons.Outlined.GridView, "More", Brand.Primary) { more = true },
    )
    val moreItems = listOf(
        HomeCat(Icons.Outlined.Landscape, "Land", Brand.Primary) { openSearch("", "land", "") },
        HomeCat(Icons.Outlined.Storefront, "Commercial", Brand.Primary) { openSearch("", "commercial", "") },
        HomeCat(Icons.Outlined.AddHome, "List a property", Brand.Primary) { openListProperty() },
        HomeCat(Icons.Outlined.PersonSearch, "Find a house for me", Brand.Primary) { openWeb("Find a house", "/account/find/agent") },
        HomeCat(Icons.Outlined.AccountBalanceWallet, "Wallet", Brand.Primary) { openWallet() },
        HomeCat(Icons.Outlined.Architecture, "Floor Plan Studio", Brand.Primary) { openWeb("Floor Plan Studio", "/account/studio") },
        HomeCat(Icons.Outlined.Insights, "Reports & analytics", Brand.Primary) { openWeb("Property Analytics", "/account/analytics") },
        HomeCat(Icons.Outlined.Notifications, "Notifications", Brand.Primary) { openNotifications() },
    )

    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LsLogo(38.dp)
            Column(Modifier.padding(start = 10.dp).weight(1f)) {
                Text("Landlordspaces", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Glass.Text)
                Text("Real estate marketplace", fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
            }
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
            .clickable { openWeb("Landlordspaces Connect", "/connect") }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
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
                    Text(l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = Brand.Ink)
                    if (l.periodText.isNotEmpty()) Text(" / " + l.periodText.removePrefix("/"), fontSize = 11.5.sp, color = Brand.Muted)
                }
                Text(l.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(l.area, fontSize = 11.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val nearTitle = if (point == null) "Recently added" else if (LocationSync.areaKind(ctx) == "preferred") "Near " + place.substringBefore(",") else "Near you"

    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { Box(Modifier.statusBarsPadding()) { header() } }
                item { locationRow(Modifier.fillMaxWidth()) }
                item { search(Modifier.fillMaxWidth()) }
                item { hero(Modifier.fillMaxWidth(), false) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        cats.chunked(4).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { c -> CatTile(c, Modifier.weight(1f)) } } }
                    }
                }
                item { GlassEnvSwitch(env, onEnv, Modifier.fillMaxWidth()) }
                item { walletCard() }
                item { errorBox() }
                item { GlassSectionHead("Featured Properties", "See All", { openSearch("", "", "") }) }
                item {
                    if (loading && featured.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { Box(Modifier.width(270.dp).height(250.dp).glass(RoundedCornerShape(16.dp))) } }
                    else LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(featured, key = { it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }, Modifier.width(270.dp)) } }
                }
                item { connectBanner() }
                item { GlassSectionHead(nearTitle, "Map", openMap) }
                items(near, key = { "n" + it.id }) { l -> nearRow(l) }
            }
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
            }
        }
    }

    if (picking) AreaPicker(repo.session) { changed -> picking = false; if (changed) { place = LocationSync.area(ctx); point = LocationSync.areaPoint(ctx) ?: lastKnownPoint(ctx); load() } }
    if (more) ModalBottomSheet(onDismissRequest = { more = false }, containerColor = Color(0xFF0B3B37)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("More", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
            moreItems.chunked(4).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { r.forEach { c -> CatTile(HomeCat(c.icon, c.label, c.tint) { more = false; c.go() }, Modifier.weight(1f)) } } }
        }
    }
}
