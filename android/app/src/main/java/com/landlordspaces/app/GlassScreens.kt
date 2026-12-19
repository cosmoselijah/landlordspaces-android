package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.URLEncoder

@Composable
internal fun GChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Brand.Primary else Glass.Fill).border(1.dp, if (on) Brand.Primary else Glass.Edge, RoundedCornerShape(18.dp)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Glass.Text, maxLines = 1)
    }
}

@Composable
private fun GlassTitle(title: String, sub: String = "", action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.5.sp, color = Glass.Text2)
        }
        action()
    }
}

@Composable
private fun GlassMessage(title: String, text: String, button: String = "", onButton: () -> Unit = {}) {
    GlassPanel(Modifier.fillMaxWidth()) {
        Text(title, fontWeight = FontWeight.Bold, color = Glass.Text, fontSize = 15.sp)
        Text(text, color = Glass.Text2, fontSize = 13.sp)
        if (button.isNotEmpty()) PrimaryButton(button, onButton)
    }
}

// ================================================================ Search
/** Native search: words, market, property type and order, with results as the approved cards. Filters stay when the device folds or rotates. */
/** Recent searches, kept on this phone only. */
object RecentSearches {
    private const val P = "ls_recent_search"
    fun all(c: android.content.Context): List<String> = (c.getSharedPreferences(P, 0).getString("q", "") ?: "").split("\n").filter { it.isNotBlank() }
    fun add(c: android.content.Context, q: String) { val t = q.trim(); if (t.length < 2) return; val l = (listOf(t) + all(c).filter { !it.equals(t, true) }).take(8); c.getSharedPreferences(P, 0).edit().putString("q", l.joinToString("\n")).apply() }
    fun clear(c: android.content.Context) { c.getSharedPreferences(P, 0).edit().remove("q").apply() }
}

/** Search (v3.8.0): suggestions as you type (properties, places, agents and landlords, services), voice, recent searches,
 *  a full filter sheet, and results from the website's own search. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchGlass(repo: Repo, wide: Boolean, hinge: Hinge?, startMarket: String, startCat: String, startQuery: String, openListing: (Int) -> Unit,
                startFilters: Boolean = false, filtersShown: () -> Unit = {}, openWeb: (String, String) -> Unit = { _, _ -> }, openPerson: (Int) -> Unit = {}, openMap: () -> Unit = {}, startCity: String = "") {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf(startQuery) }
    var market by rememberSaveable { mutableStateOf(if (startMarket == "verified") "" else startMarket) }
    var verifiedOnly by rememberSaveable { mutableStateOf(startMarket == "verified") }
    var type by rememberSaveable { mutableStateOf(when (startCat.lowercase()) { "land" -> "Plot"; "commercial" -> "Commercial"; else -> startCat }) }
    var sort by rememberSaveable { mutableStateOf("relevance") }
    var beds by rememberSaveable { mutableIntStateOf(0) }
    var baths by rememberSaveable { mutableIntStateOf(0) }
    var minPrice by rememberSaveable { mutableStateOf("") }
    var maxPrice by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableStateOf("") }
    var types by remember { mutableStateOf<List<String>>(emptyList()) }
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var focused by remember { mutableStateOf(false) }
    var suggest by remember { mutableStateOf<JSONObject?>(null) }
    var recent by remember { mutableStateOf(RecentSearches.all(ctx)) }
    var sheet by remember { mutableStateOf(startFilters) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(startFilters) { if (startFilters) { sheet = true; filtersShown() } }
    LaunchedEffect(startCity) { if (startCity.isNotEmpty()) city = startCity } // v3.20.0: from a shared search link
    LaunchedEffect(startMarket, startCat, startQuery) { if (startMarket == "verified") { verifiedOnly = true; market = "" } else if (startMarket.isNotEmpty()) market = startMarket; if (startQuery.isNotEmpty()) query = startQuery }

    fun extra(): String {
        val b = StringBuilder()
        if (type.isNotEmpty()) b.append("&type=").append(URLEncoder.encode(type, "UTF-8"))
        if (verifiedOnly) b.append("&verified=1")
        if (beds > 0) b.append("&bedrooms=").append(beds)
        if (baths > 0) b.append("&bathrooms=").append(baths)
        minPrice.toLongOrNull()?.let { b.append("&min_price=").append(it) }
        maxPrice.toLongOrNull()?.let { b.append("&max_price=").append(it) }
        if (city.isEmpty()) b.append(LocationContext.scopeQuery()) // the place being explored (shared with Home and Map)
        return b.toString()
    }
    val activeFilters = listOf(type.isNotEmpty(), verifiedOnly, beds > 0, baths > 0, minPrice.isNotEmpty(), maxPrice.isNotEmpty(), city.isNotEmpty()).count { it }
    fun search(p: Int) {
        scope.launch {
            loading = true; error = ""
            online { repo.listings(query, market, "", sort, city, p, extra()) }
                .onSuccess { (list, j) -> rows = if (p == 1) list else rows + list; total = j.optInt("total", list.size); page = p; pages = j.optInt("pages", 1) }
                .onFailure { error = friendly(it) }
            loading = false
        }
    }
    fun submit() { RecentSearches.add(ctx, query); recent = RecentSearches.all(ctx); focus.clearFocus(); focused = false; search(1) }
    LaunchedEffect(Unit) { online { repo.meta() }.onSuccess { types = it.second } }
    val locVersion by LocationContext.version.collectAsState()
    val browse by LocationContext.browse.collectAsState()
    var switching by remember { mutableStateOf(false) }
    LaunchedEffect(market, type, sort, verifiedOnly, city, locVersion) { search(1) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { suggest = null; return@LaunchedEffect }
        delay(280)
        online { repo.session.open("GET", "/search/suggest?q=" + URLEncoder.encode(query.trim(), "UTF-8")) }.onSuccess { suggest = it }
    }
    fun toggle(l: Listing) { l.saved = !l.saved; rows = rows.toList(); scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; rows = rows.toList() } } }
    val voice = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val said = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.trim().orEmpty()
        if (said.isNotEmpty()) { query = said; submit() }
    }
    val speak: () -> Unit = {
        try { voice.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say a place, property or agent")) }
        catch (e: android.content.ActivityNotFoundException) { android.widget.Toast.makeText(ctx, "Voice search is not available on this phone.", android.widget.Toast.LENGTH_SHORT).show() }
    }
    fun service(screen: String) = when (screen) {
        "connect" -> openWeb("Landlordspaces Connect", "/connect")
        "mortgage" -> openWeb("Mortgage calculator", "/tools/mortgage-calculator")
        "rent_finance" -> openWeb("Rent Finance", "/account/rent-savings")
        "wanted" -> openWeb("Property Requests", "/requests")
        "deals" -> openWeb("Deals & deposits", "/account/deals")
        else -> openWeb("Property valuation", "/tools/valuation")
    }

    val field: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(54.dp).glass(RoundedCornerShape(18.dp)), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = Brand.Primary)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Properties, places, agents…", color = Glass.Text2, fontSize = 14.sp, maxLines = 1)
                    BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = Glass.Text, fontSize = 14.5.sp), cursorBrush = SolidColor(Glass.Mint),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { submit() }),
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused })
                }
                if (query.isNotEmpty()) Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClickLabel = "Clear search") { query = ""; suggest = null; search(1) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Clear search", Modifier.size(18.dp), tint = Glass.Text2) }
                Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Search by voice") { speak() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Mic, "Search by voice", Modifier.size(21.dp), tint = Glass.Text) }
            }
            Box(Modifier.fillMaxHeight().width(54.dp).clip(RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)).background(Brand.MintSoft).clickable(onClickLabel = "Filters") { sheet = true }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Tune, "Filters", Modifier.size(22.dp), tint = Brand.Primary)
                if (activeFilters > 0) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(16.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Text("$activeFilters", fontSize = 9.5.sp, color = Color.White, fontWeight = FontWeight.Bold) }
            }
        }
    }
    val quick: @Composable () -> Unit = {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "All", "sell" to "For sale", "rent" to "To rent").forEach { (k, t) -> GChip(t, market == k) { market = k } }
            GChip("Verified", verifiedOnly) { verifiedOnly = !verifiedOnly }
            GChip("📍 " + (if (browse.explore) browse.label.substringBefore(",") else "Near me"), browse.explore) { switching = true }
            GChip("Map", false) { openMap() }
            if (city.isNotEmpty()) GChip("$city  ✕", true) { city = "" }
        }
    }
    val suggestions: @Composable () -> Unit = {
        val sg = suggest
        Column(Modifier.fillMaxWidth().solid(RoundedCornerShape(16.dp)).padding(vertical = 6.dp)) {
            if (query.trim().length < 2) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent searches", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
                    if (recent.isNotEmpty()) Text("Clear", color = Brand.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { RecentSearches.clear(ctx); recent = emptyList() })
                }
                if (recent.isEmpty()) Text("Your searches will show here.", color = Glass.Text2, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                recent.forEach { r -> SuggestRow(Icons.Outlined.History, r, "") { query = r; submit() } }
            } else if (sg == null) {
                Text("Searching…", color = Glass.Text2, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
            } else {
                val props = sg.optJSONArray("properties").objects(); val places = sg.optJSONArray("places").objects()
                val people = sg.optJSONArray("people").objects(); val svc = sg.optJSONArray("services").objects()
                if (props.isEmpty() && places.isEmpty() && people.isEmpty() && svc.isEmpty()) Text("No suggestions. Press search to look through every listing.", color = Glass.Text2, fontSize = 13.sp, modifier = Modifier.padding(14.dp))
                if (places.isNotEmpty()) { SuggestHead("Locations"); places.forEach { x -> SuggestRow(Icons.Outlined.LocationOn, x.str("label"), "${x.optInt("listings")} listings") { query = ""; city = x.str("city"); RecentSearches.add(ctx, x.str("label")); focus.clearFocus(); focused = false } } }
                if (props.isNotEmpty()) { SuggestHead("Properties"); props.forEach { x -> SuggestRow(Icons.Outlined.HomeWork, x.str("title"), listOf(if (x.str("market") == "rent") "To rent" else if (x.str("market") == "buy") "Wanted" else "For sale", x.str("area")).filter { it.isNotEmpty() }.joinToString(" · ")) { RecentSearches.add(ctx, query); openListing(x.optInt("id")) } } }
                if (people.isNotEmpty()) { SuggestHead("Agents and landlords"); people.forEach { x -> SuggestRow(if (x.optBoolean("verified")) Icons.Outlined.Verified else Icons.Outlined.Person, x.str("name"), listOf(x.str("type_label"), x.str("area"), "${x.optInt("listings")} listings").filter { it.isNotEmpty() }.joinToString(" · ")) { openPerson(x.optInt("id")) } } }
                if (svc.isNotEmpty()) { SuggestHead("Services"); svc.forEach { x -> SuggestRow(Icons.Outlined.HomeRepairService, x.str("title"), "") { service(x.str("screen")) } } }
            }
        }
    }
    val results: @Composable (Modifier, Int) -> Unit = { m, minCell ->
        LazyVerticalGrid(GridCells.Adaptive(minCell.dp), m, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (loading && rows.isEmpty()) "Searching…" else "$total properties", color = Glass.Text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    if (total > 0) Text("Share search", color = Brand.Primary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable {
                        val qs = listOf("market" to market, "q" to query.trim(), "type" to type, "city" to city, "bedrooms" to (if (beds > 0) "$beds" else ""), "min_price" to minPrice, "max_price" to maxPrice, "verified" to (if (verifiedOnly) "1" else ""))
                            .filter { it.second.isNotBlank() }.joinToString("&") { it.first + "=" + android.net.Uri.encode(it.second) }
                        shareText(ctx, "Properties on Landlordspaces" + (if (query.isNotBlank()) ": " + query.trim() else "") + "\n" + SITE + "/search" + (if (qs.isEmpty()) "" else "?$qs"))
                    }.padding(4.dp))
                }
            }
            if (error.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("Search did not load", error, "Try again") { search(1) } }
            if (!loading && error.isEmpty() && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("No properties match", "Try another place, fewer filters or a different property type.") }
            items(rows, key = { it.id }) { l -> if (wide) HomeCard(l, { openListing(l.id) }, { toggle(l) }) else RowCard(l, { openListing(l.id) }, { toggle(l) }) }
            if (page < pages) item(span = { GridItemSpan(maxLineSpan) }) { TextButton({ search(page + 1) }, Modifier.fillMaxWidth(), enabled = !loading) { Text(if (loading) "Loading…" else "Show more", color = Glass.Mint, fontWeight = FontWeight.Bold) } }
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTitle("Search"); field()
            if (focused) Box(Modifier.weight(1f).verticalScroll2()) { suggestions() }
            else { quick(); results(Modifier.weight(1f), 300) }
        } else TwoPane(hinge, 0.36f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
            start = { Column(Modifier.fillMaxSize().verticalScroll2(), verticalArrangement = Arrangement.spacedBy(14.dp)) { GlassTitle("Search"); field(); if (focused) suggestions() else quick() } },
            end = { results(Modifier.fillMaxSize(), 220) })
    }
    if (switching) CountrySwitcher(repo.session) { switching = false }
    if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Filters", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
                Text("Reset", color = Brand.Primary, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { market = ""; type = ""; verifiedOnly = false; beds = 0; baths = 0; minPrice = ""; maxPrice = ""; city = ""; sort = "relevance" }.padding(6.dp))
            }
            FilterHead("Looking to")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("" to "Any", "sell" to "Buy", "rent" to "Rent").forEach { (k, t) -> GChip(t, market == k) { market = k } } }
            FilterHead("Property type")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (listOf("") + types).forEach { k -> GChip(if (k.isEmpty()) "Any" else k, type == k) { type = k } } }
            FilterHead("Bedrooms (at least)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (0..5).forEach { n -> GChip(if (n == 0) "Any" else "$n+", beds == n) { beds = n } } }
            FilterHead("Bathrooms (at least)")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (0..4).forEach { n -> GChip(if (n == 0) "Any" else "$n+", baths == n) { baths = n } } }
            FilterHead("Price")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LsField(minPrice, { v -> minPrice = v.filter { it.isDigit() } }, "Minimum", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                LsField(maxPrice, { v -> maxPrice = v.filter { it.isDigit() } }, "Maximum", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
            Row(Modifier.fillMaxWidth().clickable { verifiedOnly = !verifiedOnly }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Verified properties only", fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text("Checked by Landlordspaces", fontSize = 12.sp, color = Glass.Text2) }
                Switch(verifiedOnly, { verifiedOnly = it }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Primary))
            }
            FilterHead("Order")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("relevance" to "Best match", "newest" to "Newest", "price_asc" to "Lowest price", "price_desc" to "Highest price").forEach { (k, t) -> GChip(t, sort == k) { sort = k } }
            }
            PrimaryButton("Show results", { sheet = false; search(1) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable private fun FilterHead(t: String) = Text(t, color = Glass.Text2, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
@Composable private fun SuggestHead(t: String) = Text(t.uppercase(), color = Glass.Text2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 2.dp))
@Composable
private fun SuggestRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(horizontal = 14.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = Brand.Primary)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun Modifier.verticalScroll2(): Modifier = this.then(Modifier.verticalScroll(rememberScrollState()))

// ================================================================ Saved
@Composable
fun SavedGlass(repo: Repo, wide: Boolean, openListing: (Int) -> Unit, openSearch: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(repo.savedCopy()) }
    var loading by remember { mutableStateOf(rows.isEmpty()) }
    var error by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var offlineCopy by remember { mutableStateOf(false) }
    fun load() { scope.launch { loading = rows.isEmpty(); error = ""; online { repo.saved() }.onSuccess { rows = it; offlineCopy = repo.session.offline; if (!repo.session.offline) OfflineSaved.keep(ctx, repo, it) }.onFailure { error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { load() }
    fun unsave(l: Listing) { rows = rows.filter { it.id != l.id }; scope.launch { online { repo.toggleSave(l.id) } } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(loading, { load() }) { LazyVerticalGrid(GridCells.Adaptive(if (wide) 230.dp else 300.dp), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) { GlassTitle("Saved properties", if (loading) "Loading…" else "${rows.size} saved") }
            if (offlineCopy && rows.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                GlassPanel(Modifier.fillMaxWidth()) { Text("You are offline. These are the copies kept on this phone" + OfflineSaved.lastKept(ctx).let { if (it > 0) ", last updated " + android.text.format.DateUtils.getRelativeTimeSpanString(it) else "" } + ". Prices and availability may have changed.", color = Glass.Text, fontSize = 13.sp) }
            }
            if (!offlineCopy && rows.isNotEmpty() && !loading) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Saved properties open even with no connection.", color = Glass.Text2, fontSize = 12.sp)
            }
            if (loading && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("Saved properties did not load", error, "Try again") { load() } }
            if (!loading && error.isEmpty() && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("Nothing saved yet", "Tap the heart on any property to keep it here.", "Find properties", openSearch) }
            items(rows, key = { it.id }) { l -> HomeCard(l, { openListing(l.id) }, { unsave(l) }) }
        } }
    }
}

// ================================================================ Messages
@Composable
fun MessagesGlass(repo: Repo, wide: Boolean, openChat: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(repo.conversationsCopy()) }
    var loading by remember { mutableStateOf(rows.isEmpty()) }
    var error by remember { mutableStateOf("") }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    fun load() { scope.launch { loading = rows.isEmpty(); error = ""; online { repo.conversations() }.onSuccess { rows = it }.onFailure { if (rows.isEmpty()) error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { while (true) { load(); kotlinx.coroutines.delay(20000) } }
    val shown = if (unreadOnly) rows.filter { it.unread > 0 } else rows
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(loading, { load() }) { LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { GlassTitle("Messages", "Property enquiries, tenants and support") }
            item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GChip("All", !unreadOnly) { unreadOnly = false }; GChip("Unread", unreadOnly) { unreadOnly = true } } }
            if (loading) item { Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassMessage("Messages did not load", error, "Try again") { load() } }
            if (!loading && error.isEmpty() && shown.isEmpty()) item { GlassMessage(if (unreadOnly) "No unread messages" else "No conversations yet", "When you message a landlord or agent about a property, it shows here.") }
            items(shown, key = { it.id }) { c ->
                Row(Modifier.fillMaxWidth().solid(RoundedCornerShape(14.dp)).clickable { openChat(c.id) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(c.otherAvatar, c.otherName, 44.dp)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.otherName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                            if (c.verified) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 4.dp).size(15.dp), tint = Brand.Success)
                            Spacer(Modifier.weight(1f))
                            Text(shortTime(c.lastAt), fontSize = 11.5.sp, color = Brand.Muted)
                        }
                        if (c.propertyTitle.isNotEmpty()) Text(c.propertyTitle, fontSize = 12.sp, color = Brand.Primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(c.last, fontSize = 12.5.sp, color = if (c.unread > 0) Brand.Ink else Brand.Muted, fontWeight = if (c.unread > 0) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (c.unread > 0) Box(Modifier.defaultMinSize(22.dp, 22.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) {
                        Text("${c.unread}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                    }
                }
            }
        } }
    }
}

// ================================================================ Profile
/** Turns fingerprint sign-in on (after a successful fingerprint check) or off. The fingerprint never leaves the phone. */
@Composable
private fun FingerprintRow(session: Session) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var on by remember { mutableStateOf(session.bio) }
    var note by remember { mutableStateOf("") }
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.Fingerprint, null, Modifier.size(20.dp), tint = Brand.Primary)
            Column(Modifier.weight(1f)) {
                Text("Fingerprint sign-in", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Brand.Ink)
                Text(if (on) "The app opens with your fingerprint, and asks again after 5 minutes away." else "Open the app with your fingerprint instead of your password.", fontSize = 12.sp, color = Brand.Muted)
            }
            androidx.compose.material3.Switch(on, { want ->
                note = ""
                if (!want) { session.bio = false; on = false }
                else if (!Bio.available(ctx)) note = Bio.problem(ctx)
                else Bio.prompt(ctx, "Turn on fingerprint sign-in", "Touch the sensor to confirm", "Cancel", { session.bio = true; on = true; Launch.signedIn = true }, { kind, msg -> if (kind == 0 && msg.isNotEmpty()) note = msg })
            }, colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = Brand.Primary))
        }
        if (note.isNotEmpty()) Text(note, fontSize = 12.sp, color = Brand.Danger, modifier = Modifier.padding(start = 36.dp, bottom = 6.dp))
    }
}

@Composable
private fun ProfileRow(icon: ImageVector, label: String, onClick: () -> Unit, tint: Color = Brand.Primary, badge: Int = 0) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onClick() }.padding(vertical = 11.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = if (tint == Brand.Danger) Brand.Danger else Brand.Ink, modifier = Modifier.weight(1f))
        if (badge > 0) Box(Modifier.defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(Brand.Gold), contentAlignment = Alignment.Center) { Text("$badge", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1300), modifier = Modifier.padding(horizontal = 5.dp)) }
        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Brand.Muted)
    }
}

@Composable
fun ProfileGlass(
    repo: Repo, wide: Boolean, hinge: Hinge?, openWeb: (String, String) -> Unit, openProfile: () -> Unit, openSecurity: () -> Unit, openHelp: () -> Unit, openAi: () -> Unit,
    openSaved: () -> Unit, openNotifications: () -> Unit, openWallet: () -> Unit, onSignOut: () -> Unit, onDeleted: () -> Unit,
) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var acc by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var signingOut by remember { mutableStateOf(false) }
    fun load() { scope.launch { error = ""; online { repo.account() }.onSuccess { acc = it }.onFailure { if (acc == null) error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val u = acc?.optJSONObject("user")
    val sum = acc?.optJSONObject("summary")
    val completion = acc?.optInt("completion") ?: 0

    val head: @Composable () -> Unit = {
        GlassPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(img(u?.str("avatar") ?: ""), u?.str("name") ?: repo.session.name, 56.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(u?.str("name")?.ifEmpty { null } ?: repo.session.name, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Glass.Text, maxLines = 1)
                        if (u?.optBoolean("verified") == true) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 6.dp).size(17.dp), tint = Glass.Mint)
                    }
                    Text(u?.str("email") ?: "", fontSize = 12.5.sp, color = Glass.Text2, maxLines = 1)
                }
            }
            if (acc != null && completion < 100) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Profile $completion% complete", fontSize = 12.sp, color = Glass.Text2)
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Glass.Fill2)) { Box(Modifier.fillMaxWidth(completion / 100f).height(6.dp).background(Glass.Mint)) }
                }
            }
            if (sum != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(sum.optInt("active_listings") to "Live properties", sum.optInt("saved") to "Saved", sum.optInt("listing_views") to "Views").forEach { (v, l) ->
                    Column(Modifier.weight(1f).glass(RoundedCornerShape(12.dp)).padding(10.dp)) { Text("$v", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Glass.Text); Text(l, fontSize = 11.sp, color = Glass.Text2) }
                }
            }
        }
    }
    val account: @Composable () -> Unit = {
        SolidPanel(Modifier.fillMaxWidth(), 10.dp) {
            ProfileRow(Icons.Outlined.Person, "My profile", openProfile)
            ProfileRow(Icons.Outlined.Verified, "Verification", { openWeb("Verification", "/account/verify") })
            ProfileRow(Icons.Outlined.Security, "Security and sign-in", openSecurity)
            FingerprintRow(repo.session)
            ProfileRow(Icons.Outlined.Notifications, "Notifications", openNotifications, badge = sum?.optInt("unread_notifications") ?: 0)
        }
    }
    val money: @Composable () -> Unit = {
        SolidPanel(Modifier.fillMaxWidth(), 10.dp) {
            ProfileRow(Icons.Outlined.AccountBalanceWallet, "Wallet", openWallet)
            ProfileRow(Icons.Outlined.Shield, "Deals and protected deposits", { openWeb("Deals & deposits", "/account/deals") })
            ProfileRow(Icons.Outlined.Savings, "Rent Savings & loans", { openWeb("Rent Finance", "/account/rent-savings") })
            ProfileRow(Icons.Outlined.PersonSearch, "Property Requests", { openWeb("Property Requests", "/requests") })
            ProfileRow(Icons.Outlined.Calculate, "Mortgage calculator", { openWeb("Mortgage calculator", "/tools/mortgage-calculator") })
            ProfileRow(Icons.Outlined.Translate, "Country, language & currency", { openWeb("Language & currency", "app:prefs") })
            ProfileRow(Icons.Outlined.PinDrop, "Map pins & location checks", { openWeb("Map pins", "app:locations") })
            ProfileRow(Icons.Outlined.CardGiftcard, "Referral", { openWeb("Referral", "app:referral") })
            ProfileRow(Icons.Outlined.Storage, "Storage and data", { openWeb("Storage and data", "app:storage") })
            ProfileRow(Icons.Outlined.Event, "Viewings", { openWeb("Viewings", "app:viewings") })
            ProfileRow(Icons.Outlined.AutoStories, "Catalogues", { openWeb("Catalogues", "app:catalogues") })
            ProfileRow(Icons.Outlined.Storefront, "My showroom", { openWeb("Showroom", "app:showroom:me") })
            ProfileRow(Icons.Outlined.Verified, "Verification and badge", { openWeb("Verification", "app:verification") })
            ProfileRow(Icons.Outlined.Insights, "Property valuation", { openWeb("Valuations", "app:valuations") })
            ProfileRow(Icons.Outlined.Forum, "Community", { openWeb("Community", "app:community") })
            ProfileRow(Icons.Outlined.BusinessCenter, "Business suite", { openWeb("Business suite", "app:business") })
            ProfileRow(Icons.Outlined.FavoriteBorder, "Saved properties", openSaved)
        }
    }
    val support: @Composable () -> Unit = {
        SolidPanel(Modifier.fillMaxWidth(), 10.dp) {
            ProfileRow(Icons.Outlined.HelpOutline, "Help and support", openHelp)
            ProfileRow(Icons.Outlined.PlayCircleOutline, "Replay the introduction", { openWeb("Introduction", "app:intro") })
            ProfileRow(Icons.Outlined.SmartToy, "Ask the Landlordspaces assistant", openAi)
            ProfileRow(Icons.Outlined.Logout, "Sign out", { signingOut = true }, tint = Brand.Ink)
            ProfileRow(Icons.Outlined.DeleteOutline, "Delete my account", { deleting = true }, tint = Brand.Danger)
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { GlassTitle("Profile") }
            if (error.isNotEmpty()) item { GlassMessage("Your profile did not load", error, "Try again") { load() } }
            item { head() }; item { account() }; item { money() }; item { support() }
            item { Text("Landlordspaces " + BuildConfig.VERSION_NAME, fontSize = 11.5.sp, color = Glass.Text2, modifier = Modifier.padding(4.dp)) }
        } else TwoPane(hinge, 0.5f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
            start = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { GlassTitle("Profile") }; if (error.isNotEmpty()) item { GlassMessage("Your profile did not load", error, "Try again") { load() } }; item { head() }; item { account() } } },
            end = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { money() }; item { support() }; item { Text("Landlordspaces " + BuildConfig.VERSION_NAME, fontSize = 11.5.sp, color = Glass.Text2) } } })
    }
    if (signingOut) AlertDialog(onDismissRequest = { signingOut = false }, title = { Text("Sign out?", fontWeight = FontWeight.Bold) }, text = { Text("You can sign in again at any time.") },
        confirmButton = { TextButton({ signingOut = false; onSignOut() }) { Text("Sign out", color = Brand.Primary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ signingOut = false }) { Text("Cancel", color = Brand.Muted) } })
    if (deleting) DeleteAccountDialog(repo, { deleting = false }, onDeleted)
}

/** Delete account inside the app (a Google Play requirement). The server first checks nothing is owed or held; history of payments is never deleted. */
@Composable
private fun DeleteAccountDialog(repo: Repo, onClose: () -> Unit, onDeleted: () -> Unit) {
    val scope = rememberCoroutineScope()
    var checks by remember { mutableStateOf<JSONObject?>(null) }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/account/delete/check") }.onSuccess { checks = it }.onFailure { error = friendly(it) } }
    val blockers = checks?.optJSONArray("blockers").objects()
    AlertDialog(
        onDismissRequest = { if (!busy) onClose() },
        title = { Text("Delete my account", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    checks == null && error.isEmpty() -> Box(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
                    blockers.isNotEmpty() -> {
                        Text("Your account cannot be deleted yet:", fontWeight = FontWeight.SemiBold)
                        blockers.forEach { b -> Text("• " + b.str("message"), fontSize = 13.sp, color = Brand.Ink) }
                    }
                    checks != null -> {
                        Text("This removes your profile, properties, saved items and messages you wrote. Payment records are kept, without your name, as the law requires. This cannot be undone.", fontSize = 13.sp)
                        LsField(password, { password = it }, "Your password", password = true)
                        LsField(confirm, { confirm = it }, "Type DELETE to confirm", keyboard = KeyboardOptions(keyboardType = KeyboardType.Text))
                    }
                }
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            if (checks != null && blockers.isEmpty()) TextButton({
                busy = true; error = ""
                scope.launch {
                    online { repo.session.fresh("POST", "/account/delete", JSONObject().put("password", password).put("confirm", confirm)) }
                        .onSuccess { busy = false; onClose(); onDeleted() }
                        .onFailure { e -> busy = false; error = friendly(e) }
                }
            }, enabled = !busy && confirm.trim().uppercase() == "DELETE" && password.isNotEmpty()) { Text(if (busy) "Deleting…" else "Delete for good", color = Brand.Danger, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text(if (blockers.isNotEmpty()) "Close" else "Cancel", color = Brand.Muted) } },
    )
}
