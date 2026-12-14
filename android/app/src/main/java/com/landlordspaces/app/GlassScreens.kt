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
private fun GChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Color.White else Glass.Fill).border(1.dp, Glass.Edge, RoundedCornerShape(18.dp)).clickable { onClick() }.padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Brand.PrimaryDark else Glass.Text, maxLines = 1)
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
@Composable
fun SearchGlass(repo: Repo, wide: Boolean, hinge: Hinge?, startMarket: String, startCat: String, startQuery: String, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = true)
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf(startQuery) }
    var market by rememberSaveable { mutableStateOf(startMarket) }
    var type by rememberSaveable { mutableStateOf(when (startCat.lowercase()) { "land" -> "Plot"; "commercial" -> "Commercial"; else -> startCat }) }
    var sort by rememberSaveable { mutableStateOf("relevance") }
    var types by remember { mutableStateOf<List<String>>(emptyList()) }
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var total by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }

    fun search(p: Int) {
        scope.launch {
            loading = true; error = ""
            val extra = if (type.isNotEmpty()) "&type=" + URLEncoder.encode(type, "UTF-8") else ""
            online { repo.listings(query, market, "", sort, "", p, extra) }
                .onSuccess { (list, j) -> rows = if (p == 1) list else rows + list; total = j.optInt("total", list.size); page = p; pages = j.optInt("pages", 1) }
                .onFailure { error = friendly(it) }
            loading = false
        }
    }
    LaunchedEffect(Unit) { online { repo.meta() }.onSuccess { types = it.second } }
    LaunchedEffect(market, type, sort) { search(1) }
    fun toggle(l: Listing) { l.saved = !l.saved; rows = rows.toList(); scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; rows = rows.toList() } } }

    val field: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().height(48.dp).glass(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.Search, null, Modifier.size(19.dp), tint = Glass.Text2)
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Search properties, places or agents", color = Glass.Text2, fontSize = 14.sp)
                BasicTextField(query, { query = it }, singleLine = true, textStyle = TextStyle(color = Glass.Text, fontSize = 14.sp), cursorBrush = SolidColor(Glass.Mint),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { search(1) }), modifier = Modifier.fillMaxWidth())
            }
            if (query.isNotEmpty()) Icon(Icons.Outlined.Close, "Clear", Modifier.size(18.dp).clickable { query = ""; search(1) }, tint = Glass.Text2)
        }
    }
    val filters: @Composable (Boolean) -> Unit = { stacked ->
        val markets = listOf("" to "All", "rent" to "To rent", "sell" to "For sale")
        val sorts = listOf("relevance" to "Best match", "newest" to "Newest", "price_asc" to "Price: low to high", "price_desc" to "Price: high to low")
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Market", color = Glass.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { markets.forEach { (k, t) -> GChip(t, market == k) { market = k } } }
            Text("Property type", color = Glass.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { (listOf("") + types).chunked(3).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { r.forEach { k -> GChip(if (k.isEmpty()) "Any" else k, type == k) { type = k } } } } }
            Text("Order", color = Glass.Text2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { sorts.forEach { (k, t) -> GChip(t, sort == k) { sort = k } } }
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { markets.forEach { (k, t) -> GChip(t, market == k) { market = k } }; sorts.forEach { (k, t) -> GChip(t, sort == k) { sort = k } } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (listOf("") + types).forEach { k -> GChip(if (k.isEmpty()) "Any type" else k, type == k) { type = k } } }
        }
    }
    val results: @Composable (Modifier, Int) -> Unit = { m, minCell ->
        LazyVerticalGrid(GridCells.Adaptive(minCell.dp), m, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text(if (loading && rows.isEmpty()) "Searching…" else "$total properties", color = Glass.Text2, fontSize = 13.sp) }
            if (error.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("Search did not load", error, "Try again") { search(1) } }
            if (!loading && error.isEmpty() && rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { GlassMessage("No properties match", "Try another place, fewer filters or a different property type.") }
            items(rows, key = { it.id }) { l -> HomeCard(l, { openListing(l.id) }, { toggle(l) }) }
            if (page < pages) item(span = { GridItemSpan(maxLineSpan) }) { TextButton({ search(page + 1) }, Modifier.fillMaxWidth(), enabled = !loading) { Text(if (loading) "Loading…" else "Show more", color = Glass.Mint, fontWeight = FontWeight.Bold) } }
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) Column(Modifier.fillMaxSize().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassTitle("Search"); field(); filters(false); results(Modifier.weight(1f), 300)
        } else TwoPane(hinge, 0.36f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
            start = { Column(Modifier.fillMaxSize().verticalScroll2(), verticalArrangement = Arrangement.spacedBy(14.dp)) { GlassTitle("Search"); field(); filters(true) } },
            end = { results(Modifier.fillMaxSize(), 220) })
    }
}

@Composable
private fun Modifier.verticalScroll2(): Modifier = this.then(Modifier.verticalScroll(rememberScrollState()))

// ================================================================ Saved
@Composable
fun SavedGlass(repo: Repo, wide: Boolean, openListing: (Int) -> Unit, openSearch: () -> Unit) {
    StatusBar(darkBackground = true)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var offlineCopy by remember { mutableStateOf(false) }
    fun load() { scope.launch { loading = true; error = ""; online { repo.saved() }.onSuccess { rows = it; offlineCopy = repo.session.offline; if (!repo.session.offline) OfflineSaved.keep(ctx, repo, it) }.onFailure { error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { load() }
    fun unsave(l: Listing) { rows = rows.filter { it.id != l.id }; scope.launch { online { repo.toggleSave(l.id) } } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyVerticalGrid(GridCells.Adaptive(if (wide) 230.dp else 300.dp), Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp),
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
        }
    }
}

// ================================================================ Messages
@Composable
fun MessagesGlass(repo: Repo, wide: Boolean, openChat: (Int) -> Unit) {
    StatusBar(darkBackground = true)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<Convo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var unreadOnly by rememberSaveable { mutableStateOf(false) }
    fun load() { scope.launch { loading = rows.isEmpty(); error = ""; online { repo.conversations() }.onSuccess { rows = it }.onFailure { if (rows.isEmpty()) error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { while (true) { load(); kotlinx.coroutines.delay(20000) } }
    val shown = if (unreadOnly) rows.filter { it.unread > 0 } else rows
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
        }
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
    StatusBar(darkBackground = true)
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
            ProfileRow(Icons.Outlined.PersonSearch, "Wanted ads", { openWeb("Wanted ads", "/buy") })
            ProfileRow(Icons.Outlined.Calculate, "Mortgage calculator", { openWeb("Mortgage calculator", "/tools/mortgage-calculator") })
            ProfileRow(Icons.Outlined.Translate, "Country, language & currency", { openWeb("Language & currency", "app:prefs") })
            ProfileRow(Icons.Outlined.PinDrop, "Map pins & location checks", { openWeb("Map pins", "app:locations") })
            ProfileRow(Icons.Outlined.FavoriteBorder, "Saved properties", openSaved)
        }
    }
    val support: @Composable () -> Unit = {
        SolidPanel(Modifier.fillMaxWidth(), 10.dp) {
            ProfileRow(Icons.Outlined.HelpOutline, "Help and support", openHelp)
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
