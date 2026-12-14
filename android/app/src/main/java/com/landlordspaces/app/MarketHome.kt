package com.landlordspaces.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Bathtub
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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

private class HomeCat(val icon: ImageVector, val label: String, val go: (search: (String, String, String) -> Unit, web: (String, String) -> Unit) -> Unit)

private val HOME_CATS = listOf(
    HomeCat(Icons.Outlined.Home, "For sale") { s, _ -> s("sell", "", "") },
    HomeCat(Icons.Outlined.Key, "To rent") { s, _ -> s("rent", "", "") },
    HomeCat(Icons.Outlined.Landscape, "Land") { s, _ -> s("", "land", "") },
    HomeCat(Icons.Outlined.Storefront, "Commercial") { s, _ -> s("", "commercial", "") },
    HomeCat(Icons.Outlined.Handshake, "Connect") { _, w -> w("Landlordspaces Connect", "/connect") },
    HomeCat(Icons.Outlined.Shield, "Deals") { _, w -> w("Deals & deposits", "/account/deals") },
    HomeCat(Icons.Outlined.Savings, "Rent Finance") { _, w -> w("Rent Finance", "/account/rent-savings") },
    HomeCat(Icons.Outlined.TravelExplore, "Wanted") { _, w -> w("Wanted", "/wanted") },
)

@Composable
private fun CatButton(c: HomeCat, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) {
            Icon(c.icon, null, Modifier.size(24.dp), tint = Brand.Primary)
        }
        Text(c.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 1)
    }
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
                }
            }
        }
    }
}

@Composable
private fun HeadIcon(icon: ImageVector, label: String, badge: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(10.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line), modifier = Modifier.size(42.dp)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, Modifier.size(21.dp), tint = Brand.Ink)
            if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = (-3).dp, y = 3.dp).defaultMinSize(16.dp, 16.dp).clip(CircleShape).background(Brand.Gold), contentAlignment = Alignment.Center) {
                Text(if (badge > 99) "99+" else "$badge", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1300), modifier = Modifier.padding(horizontal = 4.dp))
            }
        }
    }
}

/** Marketplace Home (v2.0). Shows what the phone already has at once, then refreshes in the background with two calls in parallel. */
@Composable
fun MarketHome(
    repo: Repo, wide: Boolean, openListing: (Int) -> Unit, openSearch: (String, String, String) -> Unit, openWeb: (String, String) -> Unit,
    openNotifications: () -> Unit, openMessages: () -> Unit, openMap: () -> Unit,
) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val point = remember { lastKnownPoint(ctx) }
    val featuredPath = "/listings?page=1&per=12&sort=relevance"
    val nearPath = if (point != null) "/listings?near=" + point.first + "," + point.second else "/listings?page=1&per=12&sort=newest"
    fun fromCache(path: String): List<Listing> = try { repo.session.cacheGet("hm:$path")?.let { JSONObject(it).optJSONArray("listings").objects().map { o -> Listing.from(o) } } ?: emptyList() } catch (e: Exception) { emptyList() }
    var featured by remember { mutableStateOf(fromCache(featuredPath)) }
    var near by remember { mutableStateOf(fromCache(nearPath)) }
    var place by remember { mutableStateOf(repo.session.cacheGet("hm:place") ?: "") }
    var placeKind by remember { mutableStateOf("Current location") }
    var unread by remember { mutableIntStateOf(0) }
    var msgs by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(featured.isEmpty() && near.isEmpty()) }
    var error by remember { mutableStateOf("") }

    fun fetch(path: String): List<Listing> {
        val j = repo.session.open("GET", path)
        repo.session.cachePut("hm:$path", j.toString())
        return j.optJSONArray("listings").objects().map { Listing.from(it) }
    }
    fun load() {
        scope.launch {
            error = ""
            online { fetch(featuredPath) }.onSuccess { featured = it }.onFailure { if (featured.isEmpty() && near.isEmpty()) error = friendly(it) }
            loading = false
        }
        scope.launch {
            online { fetch(nearPath) }.onSuccess { near = it; error = "" }.onFailure { if (featured.isEmpty() && near.isEmpty()) error = friendly(it) }
        }
        scope.launch {
            online { repo.home() }.onSuccess { h -> unread = h.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0; msgs = h.optJSONObject("kpi")?.optInt("unread_messages") ?: 0 }
        }
        scope.launch {
            val q = if (point != null) "?lat=" + point.first + "&lng=" + point.second else ""
            online { repo.session.fresh("GET", "/location/state$q") }.onSuccess { j ->
                val area = j.optJSONObject("area")
                if (area != null) {
                    place = area.str("label").ifEmpty { listOf(area.str("city"), area.str("country")).filter { it.isNotEmpty() }.joinToString(", ") }
                    placeKind = if (area.str("kind") == "preferred") "Preferred location" else "Current location"
                    repo.session.cachePut("hm:place", place)
                }
            }
        }
    }
    LaunchedEffect(Unit) { load() }
    fun toggle(l: Listing) {
        l.saved = !l.saved; featured = featured.toList(); near = near.toList()
        scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; featured = featured.toList(); near = near.toList() } }
    }

    val nearTitle = if (point != null) "Near you" else "Latest properties"
    LazyVerticalGrid(
        columns = if (wide) GridCells.Adaptive(240.dp) else GridCells.Fixed(1),
        modifier = Modifier.fillMaxSize().background(if (wide) Brand.Bg else Color.White),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(if (wide) 14.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.background(Color.White).then(if (wide) Modifier.statusBarsPadding() else Modifier).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LsLogo(32.dp)
                    Text("Landlordspaces", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink, modifier = Modifier.padding(start = 10.dp).weight(1f))
                    HeadIcon(Icons.Outlined.ChatBubbleOutline, "Messages", msgs, openMessages)
                    Spacer(Modifier.width(8.dp))
                    HeadIcon(Icons.Outlined.Notifications, "Notifications", unread, openNotifications)
                }
                if (place.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(20.dp), tint = Brand.Primary)
                    Column { Text(placeKind, fontSize = 11.5.sp, color = Brand.Muted); Text(place, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Brand.Ink) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(onClick = { openSearch("", "", "") }, modifier = Modifier.weight(1f).height(48.dp), shape = RoundedCornerShape(10.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) {
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Search, null, Modifier.size(20.dp), tint = Brand.Muted)
                            Text("Search properties, places or agents", color = Brand.Muted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Surface(onClick = { openSearch("", "", "") }, shape = RoundedCornerShape(10.dp), color = Brand.Primary, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Tune, "Filters", tint = Color.White) }
                    }
                }
                if (wide) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { HOME_CATS.forEach { c -> Box(Modifier.weight(1f)) { CatButton(c) { c.go(openSearch, openWeb) } } } }
                else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HOME_CATS.chunked(4).forEach { row -> Row { row.forEach { c -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { CatButton(c) { c.go(openSearch, openWeb) } } } } }
                }
            }
        }
        if (error.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(error, color = Brand.Muted, fontSize = 14.sp); PrimaryButton("Try again", { loading = true; load() })
            }
        }
        if (!wide) {
            item { SectionHead("Featured", "See all") { openSearch("", "", "") } }
            item {
                if (loading && featured.isEmpty()) LoadingStrip() else LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(featured, key = { it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }, Modifier.width(264.dp)) }
                }
            }
            item { SectionHead(nearTitle, "See on map", openMap) }
            items(near, key = { "n" + it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) }
        } else {
            item(span = { GridItemSpan(maxLineSpan) }) { SectionHead(nearTitle, "Map view", openMap) }
            items(near, key = { "n" + it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }) }
            if (featured.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { SectionHead("Featured", "See all") { openSearch("", "", "") } }
            items(featured, key = { "f" + it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }) }
        }
    }
}

@Composable
private fun SectionHead(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
        Text(action, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Brand.Primary, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onAction() }.padding(6.dp))
    }
}

@Composable
private fun LoadingStrip() {
    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        repeat(2) { Box(Modifier.width(264.dp).height(250.dp).clip(RoundedCornerShape(12.dp)).background(Brand.Bg)) }
    }
}
