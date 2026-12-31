package com.landlordspaces.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.30.16 (website phase 653): one queue for everything that may interrupt a person in the app. The server decides and remembers, so what was
 * closed on the website does not come back here. Order: force notification, first sign-in of the day, full-screen banner; one per visit.
 * While somebody lists, pays, withdraws, signs in or reports, only a force notification may appear. */
internal object Comms {
    val bar = MutableStateFlow<JSONObject?>(null)
    /** A random number that stands for a visitor who is not signed in, so a banner is not shown again and again. It names nobody. */
    fun visitor(c: Context): String {
        val p = c.getSharedPreferences("ls_comms", Context.MODE_PRIVATE)
        return p.getString("vid", null) ?: java.util.UUID.randomUUID().toString().replace("-", "").also { p.edit().putString("vid", it).apply() }
    }
    private fun here(): String { val d = LocationContext.device.value; val b = LocationContext.browse.value; val p = LocationContext.place.value
        val town = if (b.explore) b.city else p?.city.orEmpty()
        return (if (d != null && !b.explore) "&plat=%.2f&plng=%.2f".format(java.util.Locale.UK, d.lat, d.lng) else "") + (if (town.isNotEmpty()) "&town=" + java.net.URLEncoder.encode(town, "UTF-8") else "") }
    fun get(c: Context, s: Session, path: String): JSONObject { val p = path + (if (path.contains("?")) "&" else "?") + "vid=" + visitor(c) + here(); return if (s.signedIn()) s.fresh("GET", p) else Api.request("GET", p, null) }
    fun post(c: Context, s: Session, path: String, b: JSONObject): JSONObject { b.put("vid", visitor(c)); return if (s.signedIn()) s.fresh("POST", path, b) else Api.request("POST", path, b) }

    /** Screens where nothing but a force notification may appear. */
    fun quiet(s: Screen?): Boolean = when (s) {
        null -> false
        is NewListingRoute, is DraftRoute, is ServiceRequestRoute, is ServiceOrderRoute, is EscrowRoomRoute, is DealRoute, is ReportSubmitRoute, is ReportDoneRoute, is ReportDetailRoute, is RentLoanRoute, is RentGoalRoute,
        is DocsRoute, is LocationRoute, is WebRoute, is PageRoute, is ChatRoute, is MapRoute, is NavNowRoute, is NearMapRoute, is NavToRoute, is InspectJobRoute, is SupportTicketRoute, is NewValuationRoute, is CatalogueEditRoute, is BoostRoute, is AskAiRoute, is PfEditRoute, is PfConfirmRoute, is PfChatRoute, PfProfileRoute, WalletIdRoute, IdNinRoute, IdCompanyRoute -> true
        else -> s in listOf(WalletRoute, EscrowRoute, BanksRoute, SecurityRoute, RentLoanApplyRoute, VerifyApplyRoute, VerificationRoute, EmailVerifyRoute, ProConsoleRoute, SupportTicketsRoute, DisputesRoute, AiRoute, ProfileRoute, IntroRoute, MessagesRoute)
    }
}

/** Asks the server what may be shown, shows it, and reports what the person did. */
@Composable
internal fun CampaignHost(session: Session, screen: Screen?, open: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var item by remember { mutableStateOf<JSONObject?>(null) }
    var waiting by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val quiet = Comms.quiet(screen)
    fun tell(id: Int, e: String) { scope.launch { online { Comms.post(ctx, session, "/comms/event", JSONObject().put("id", id).put("e", e)) } } }
    LaunchedEffect(session) {
        delay(3500) // the page first
        while (true) {
            if (owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED) && item == null) online { Comms.get(ctx, session, "/comms/state") }.onSuccess { r ->
                Comms.bar.value = r.optJSONObject("bar"); waiting = r.optJSONObject("item")
            }
            delay(120_000)
        }
    }
    LaunchedEffect(waiting, quiet) {
        val w = waiting ?: return@LaunchedEffect
        if (item != null || (quiet && w.str("kind") != "force")) return@LaunchedEffect
        waiting = null; done = false; error = ""; item = w; tell(w.optInt("id"), "open")
    }
    val c = item ?: return
    val force = c.str("kind") == "force"
    fun close(e: String) { if (force && !done) return; if (e.isNotEmpty() && !force) tell(c.optInt("id"), e); item = null }
    fun follow() { if (c.str("url").isNotEmpty()) { tell(c.optInt("id"), "click"); item = null; if (c.str("url").startsWith("https:")) openInBrowser(ctx, c.str("url")) else open(c.str("title").ifEmpty { "Landlordspaces" }, c.str("url")) } }
    GlassWindow(busy, { close("dismiss") }) {
        CampaignCard(c, busy, done, error, { close("dismiss") }, ::follow) {
            if (!force) close("ack") else if (!busy) { busy = true; error = ""; scope.launch {
                online { Comms.post(ctx, session, "/comms/event", JSONObject().put("id", c.optInt("id")).put("e", "ack")) }
                    .onSuccess { if (it.optBoolean("ok")) { Comms.bar.value = null; done = true; if (c.str("url").isEmpty() || c.str("cta").isEmpty()) item = null } else error = it.str("message").ifEmpty { "That was not saved. Please try again." } }
                    .onFailure { error = friendly(it) }
                busy = false
            } }
        }
    }
}

/** The card itself: the same frosted glass as every confirmation. [done] = a force notification that was acknowledged. */
@Composable
internal fun CampaignCard(c: JSONObject, busy: Boolean, done: Boolean, error: String, onClose: () -> Unit, onCta: () -> Unit, onOk: () -> Unit) {
    val g = LocalGc.current; val kind = c.str("kind"); val force = kind == "force"; val hero = kind == "hero"
    val pic = c.str("image"); val shape = RoundedCornerShape(if (hero) 20.dp else 16.dp); val cta = c.str("cta"); val link = cta.isNotEmpty() && c.str("url").isNotEmpty()
    Box(Modifier.widthIn(max = if (hero) 560.dp else 400.dp).fillMaxWidth().then(if (hero && pic.isNotEmpty()) Modifier.fillMaxHeight() else Modifier).clip(shape).background(g.card).border(1.dp, g.line, shape)) {
        Column(Modifier.fillMaxWidth().then(if (hero) Modifier else Modifier.verticalScroll(rememberScrollState())), horizontalAlignment = Alignment.CenterHorizontally) {
            if (pic.isNotEmpty()) AsyncImage(if (pic.startsWith("/")) SITE + pic else pic, c.str("alt").ifEmpty { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().then(if (hero) Modifier.weight(1f) else Modifier.heightIn(max = 260.dp).aspectRatio(1.6f)).background(g.tint(false)))
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = if (pic.isEmpty()) 28.dp else 20.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (pic.isEmpty()) { Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(if (force) Color(0x29D97706) else g.tint(false)), contentAlignment = Alignment.Center) { Icon(if (force) Icons.Outlined.WarningAmber else Icons.Outlined.NotificationsNone, null, Modifier.size(24.dp), tint = if (force) (if (g.dark) Color(0xFFFCD34D) else Color(0xFFB45309)) else g.link) }; Spacer(Modifier.height(14.dp)) }
                if (c.str("title").isNotEmpty()) Text(c.str("title"), color = g.ink, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
                c.str("body").split("\n").filter { it.isNotBlank() }.forEach { Spacer(Modifier.height(6.dp)); Text(it.trim(), color = g.muted, fontSize = 14.5.sp, lineHeight = 21.sp, textAlign = TextAlign.Center) }
                if (error.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(error, color = g.bad, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(18.dp))
                if (force && !done) { CampaignButton(if (busy) "Please wait…" else "Acknowledge", !busy, onOk); Spacer(Modifier.height(10.dp)); Text("Please confirm that you have read this.", color = g.muted, fontSize = 12.5.sp) }
                else { if (link) CampaignButton(cta, true, onCta); val second = if (force) "Close" else "Got it"
                    if (!link && !force) CampaignButton(second, true, onOk) else if (!hero) Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { if (force) onClose() else onOk() }, contentAlignment = Alignment.Center) { Text(second, color = g.muted, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold) } }
            }
        }
        if (!force) Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(CircleShape).background(if (pic.isNotEmpty()) Color(0x9E020617) else Color.Transparent).clickable(role = Role.Button) { onClose() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Close", Modifier.size(20.dp), tint = if (pic.isNotEmpty()) Color.White else g.muted) }
    }
}

@Composable
private fun CampaignButton(text: String, enabled: Boolean, onClick: () -> Unit) =
    Box(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).background(LocalGc.current.teal.copy(alpha = if (enabled) 1f else 0.5f)).clickable(enabled = enabled, role = Role.Button) { onClick() }.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { Text(text, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }

/** Stays at the top of every tab until a force notification is acknowledged. */
@Composable
internal fun ForceBar(top: Boolean = true) {
    val b by Comms.bar.collectAsState()
    val x = b ?: return
    if (top) DarkTopBar()
    Row(Modifier.fillMaxWidth().background(Color(0xFF7C2D12)).then(if (top) Modifier.statusBarsPadding() else Modifier).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.WarningAmber, null, Modifier.size(20.dp), tint = Color.White); Text(x.str("title"), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- adverts, always labelled Sponsored
/** The advert running in a named place, or nothing at all. [slot]: home_feed, search_inline, listing_sidebar, services_strip or app_carousel. */
@Composable
internal fun rememberAds(session: Session, slot: String): List<JSONObject> {
    val ctx = LocalContext.current
    var ads by remember(slot) { mutableStateOf<List<JSONObject>>(emptyList()) }
    LaunchedEffect(slot) { online { Comms.get(ctx, session, "/comms/ads?slots=$slot") }.onSuccess { ads = it.optJSONObject("slots")?.optJSONArray(slot).objects() } }
    return ads
}

@Composable
internal fun AdPlace(session: Session, slot: String, modifier: Modifier = Modifier, ads: List<JSONObject> = rememberAds(session, slot), open: (String, String) -> Unit) {
    if (ads.isEmpty()) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun send(a: JSONObject, e: String) { scope.launch { online { Comms.post(ctx, session, "/comms/ads/event", JSONObject().put("id", a.optInt("id")).put("slot", slot).put("e", e)) } } }
    fun tap(a: JSONObject) { send(a, "click"); val u = a.str("url"); if (u.startsWith("https:")) openInBrowser(ctx, u) else if (u.isNotEmpty()) open(a.str("title").ifEmpty { "Sponsored" }, u) }
    if (slot == "app_carousel" && ads.size > 1) LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(ads, key = { it.optInt("id") }) { a -> AdCard(a, Modifier.width(290.dp), { send(a, "view") }) { tap(a) } } }
    else AdCard(ads[0], modifier.fillMaxWidth(), { send(ads[0], "view") }) { tap(ads[0]) }
}

@Composable
internal fun AdCard(a: JSONObject, modifier: Modifier, onSeen: () -> Unit, onTap: () -> Unit) {
    val shape = RoundedCornerShape(16.dp); val pic = a.str("image")
    var onScreen by remember(a) { mutableStateOf(false) }
    val screen = LocalContext.current.resources.displayMetrics.heightPixels
    LaunchedEffect(a, onScreen) { if (onScreen) { delay(1000); onSeen() } } // counted once at least half of it was on screen for a second; the server ignores repeats
    Column(modifier.onGloballyPositioned { val r = it.boundsInWindow(); if (!onScreen && it.size.height > 0 && (minOf(r.bottom, screen.toFloat()) - maxOf(r.top, 0f)) >= it.size.height / 2f) onScreen = true }
        .clip(shape).background(Color.White).border(1.dp, Brand.Line, shape).clickable(role = Role.Button) { onTap() }) {
        if (pic.isNotEmpty()) AsyncImage(if (pic.startsWith("/")) SITE + pic else pic, a.str("alt").ifEmpty { null }, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(2.4f).background(Brand.MintSoft))
        Row(Modifier.padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Sponsored" + (if (a.str("advertiser").isNotEmpty()) " · " + a.str("advertiser") else ""), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (a.str("title").isNotEmpty()) Text(a.str("title"), fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (a.str("body").isNotEmpty()) Text(a.str("body"), fontSize = 13.sp, lineHeight = 18.sp, color = Brand.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (a.str("cta").isNotEmpty()) Text(a.str("cta"), color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(Brand.Primary).padding(horizontal = 12.dp, vertical = 9.dp))
        }
    }
}

// ---------------------------------------------------------------- Ask Max, where it helps
/** What the person is looking at when they ask. [type]: property, wallet, calculator, support or search. */
data class AskAiRoute(val type: String, val id: String = "", val label: String = "", val q: String = "", val values: Map<String, String> = emptyMap()) : Screen

/** A quiet "Ask Max" button that belongs to the page; nothing floats over it. */
@Composable
internal fun AskAiButton(text: String, route: AskAiRoute, modifier: Modifier = Modifier) =
    Row(modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable(role = Role.Button) { Nav621.open(route) }.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        MaxFace(26.dp); Text(text, color = Brand.PrimaryDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }

/** Help guides that match a problem being typed, shown before a support request is sent. */
@Composable
internal fun HelpFirst(session: Session, text: String, openGuide: (String) -> Unit) {
    var found by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    val q = text.trim()
    LaunchedEffect(q) { if (q.length < 12) { found = emptyList(); return@LaunchedEffect }; delay(700); online { Api.request("GET", "/help/match?q=" + java.net.URLEncoder.encode(q.take(300), "UTF-8"), null) }.onSuccess { found = it.optJSONArray("articles").objects() } }
    if (found.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("This may already answer it", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink)
        found.forEach { a -> Text(a.str("title"), color = Brand.PrimaryDark, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, modifier = Modifier.fillMaxWidth().clickable { openGuide(a.str("url").removePrefix("/help/")) }.padding(vertical = 7.dp)) }
    }
}
