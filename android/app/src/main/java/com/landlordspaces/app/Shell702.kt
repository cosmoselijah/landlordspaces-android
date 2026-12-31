package com.landlordspaces.app

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

// v3.37.0 (website phase 702): one app with two experiences. The bottom bar is always Home, Explore, Map, Saved and Profile. Home shows the
// Marketplace or My Workspace; My Workspace shows the sections and quick actions of the member's role, which come from the website in one answer.
// The earlier layout stays in the app: Admin -> Settings on the website puts all phones back on it.

data object MessagesRoute : Screen
data object MyPropertiesRoute : Screen
data object AllToolsRoute : Screen

/** Which layout this phone uses. Read once when the app starts, so nothing moves while somebody is using it. */
object Layout702 {
    private fun p(c: Context) = c.getSharedPreferences("ls_shell", Context.MODE_PRIVATE)
    @Volatile private var now: Boolean? = null
    fun classic(c: Context): Boolean = now ?: p(c).getBoolean("classic702", false).also { now = it }
    /** Asks the website for the next start. A website without this update has no answer yet: then the earlier layout is used. Not on the main thread. */
    fun learn(c: Context) {
        val v = try { Api.request("GET", "/shell/layout").optBoolean("classic") } catch (e: ApiError) { if (e.status == 404) true else return } catch (e: Exception) { return }
        p(c).edit().putBoolean("classic702", v).apply()
    }
    /** The opening film: the first time, and after signing out. People who already used the app have seen it. */
    fun filmDue(c: Context): Boolean = classic(c) || !p(c).getBoolean("film702", OnboardingSeen.done(c))
    fun filmSeen(c: Context, v: Boolean) { p(c).edit().putBoolean("film702", v).apply() }
}

val TABS702 = listOf(
    NavDest("home", "Home", MARKET_DESTS[0].on, MARKET_DESTS[0].off),
    NavDest("explore", "Explore", Icons.Filled.Explore, Icons.Outlined.Explore),
    NavDest("map", "Map", MARKET_DESTS[2].on, MARKET_DESTS[2].off),
    NavDest("saved", "Saved", MARKET_DESTS[3].on, MARKET_DESTS[3].off),
    NavDest("profile", "Profile", MARKET_DESTS[4].on, MARKET_DESTS[4].off),
)

fun icon702(k: String): ImageVector = when (k) {
    "home" -> Icons.Outlined.Home; "plus" -> Icons.Outlined.AddHome; "chart" -> Icons.Outlined.BarChart; "pin" -> Icons.Outlined.PinDrop; "target" -> Icons.Outlined.MyLocation; "gift" -> Icons.Outlined.CardGiftcard
    "users" -> Icons.Outlined.Groups; "receipt" -> Icons.Outlined.Receipt; "building" -> Icons.Outlined.Apartment; "chat" -> Icons.Outlined.ChatBubbleOutline; "inbox" -> Icons.Outlined.Inbox; "calendar" -> Icons.Outlined.Event
    "check" -> Icons.Outlined.FactCheck; "layers" -> Icons.Outlined.Layers; "book" -> Icons.Outlined.AutoStories; "store" -> Icons.Outlined.Storefront; "image" -> Icons.Outlined.PhotoLibrary; "tool" -> Icons.Outlined.Build
    "list" -> Icons.Outlined.ListAlt; "briefcase" -> Icons.Outlined.BusinessCenter; "wallet" -> Icons.Outlined.AccountBalanceWallet; "bank" -> Icons.Outlined.AccountBalance; "shield" -> Icons.Outlined.Shield
    "handshake" -> Icons.Outlined.Handshake; "bookmark" -> Icons.Outlined.BookmarkBorder; "alert" -> Icons.Outlined.Gavel; "key" -> Icons.Outlined.Key; "money" -> Icons.Outlined.Payments; "truck" -> Icons.Outlined.LocalShipping
    "search" -> Icons.Outlined.PersonSearch; "heart" -> Icons.Outlined.FavoriteBorder; "calc" -> Icons.Outlined.Calculate; "star" -> Icons.Outlined.StarBorder; "bolt" -> Icons.Outlined.Bolt; "eye" -> Icons.Outlined.Visibility
    "file" -> Icons.Outlined.Description; "badge" -> Icons.Outlined.VerifiedUser; "flag" -> Icons.Outlined.Flag; "help" -> Icons.Outlined.HelpOutline; else -> Icons.Outlined.Apps
}

// ---------------------------------------------------------------- the same header and the same switch on both experiences
@Composable
private fun HeadIcon(icon: ImageVector, label: String, badge: Int, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = label) { onClick() }, contentAlignment = Alignment.Center) {
        Icon(icon, if (badge > 0) "$label, $badge new" else label, Modifier.size(23.dp), tint = Brand.Ink)
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).padding(top = 2.dp, end = 1.dp).defaultMinSize(17.dp, 17.dp).clip(CircleShape).background(Color(0xFFDC2626)).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (badge > 99) "99+" else "$badge", fontSize = 9.5.sp, lineHeight = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** The name stays whole on small phones and with very large phone text. */
@Composable
private fun nameScale702(): Float { val c = androidx.compose.ui.platform.LocalConfiguration.current; val fs = c.fontScale.coerceAtLeast(1f); return (if (c.screenWidthDp < 400) 0.94f else 1f) / fs * minOf(fs, if (c.screenWidthDp < 400) 1f else 1.1f) }

@Composable
fun Header702(guest: Boolean, name: String, avatar: String, msgs: Int, alerts: Int, onMax: () -> Unit, onMessages: () -> Unit, onAlerts: () -> Unit, onProfile: () -> Unit, onSignIn: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        LsLogo(32.dp); Box(Modifier.weight(1f).padding(start = 8.dp)) { LsWordmark(16.sp * nameScale702(), Brand.Ink) }
        Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Ask Max, the AI assistant") { onMax() }, contentAlignment = Alignment.Center) { MaxFace(29.dp, "Ask Max, the AI assistant") }
        if (guest) Text("Sign in", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(20.dp)).border(1.5.dp, Brand.Primary, RoundedCornerShape(20.dp)).clickable { onSignIn() }.padding(horizontal = 16.dp, vertical = 10.dp))
        else {
            HeadIcon(Icons.Outlined.ChatBubbleOutline, "Messages", msgs, onMessages); HeadIcon(Icons.Outlined.Notifications, "Notifications", alerts, onAlerts)
            Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClickLabel = "Profile") { onProfile() }, contentAlignment = Alignment.Center) { Avatar(if (avatar.isEmpty() || avatar.endsWith(".svg")) "" else img(avatar), name.ifEmpty { "Profile" }, 32.dp) }
        }
    }
}

@Composable
fun Switch702(env: String, onEnv: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brand.Bg).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Triple(Env.MARKET, "Marketplace", Icons.Outlined.Storefront), Triple(Env.WORK, "My Workspace", Icons.Outlined.BusinessCenter)).forEach { (k, label, ic) ->
            val on = env == k; val fg = if (on) Color.White else Brand.Muted
            Row(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Brand.Primary else Color.Transparent).semantics { selected = on; role = Role.Tab }.clickable { if (!on) onEnv(k) }.padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(ic, null, Modifier.size(18.dp), tint = fg); Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 7.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- My Workspace
private val CARD = RoundedCornerShape(18.dp)
@Composable
private fun Card702(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().clip(CARD).background(Color.White).border(1.dp, Brand.Line, CARD), content = content)

@Composable
private fun Row702(icon: ImageVector, label: String, sub: String, strong: Boolean = false, tag: String = "", end: ImageVector = Icons.Outlined.ChevronRight, small: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClickLabel = label) { onClick() }.heightIn(min = if (small) 56.dp else 68.dp).padding(horizontal = 14.dp, vertical = if (small) 8.dp else 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(if (small) 36.dp else 42.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(if (small) 19.dp else 22.dp), tint = Brand.Primary) }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, fontSize = if (small) 14.sp else 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
            if (sub.isNotEmpty()) Text(sub, fontSize = 13.sp, lineHeight = 17.sp, color = if (strong) Brand.Primary else Brand.Muted, fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal)
        }
        if (tag.isNotEmpty()) Text(tag, fontSize = 11.5.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF7A4A00), textAlign = TextAlign.Center, modifier = Modifier.padding(end = 6.dp).widthIn(max = 104.dp).clip(RoundedCornerShape(8.dp)).background(Brand.WarnSoft).padding(horizontal = 8.dp, vertical = 4.dp))
        Icon(end, null, Modifier.size(20.dp), tint = Brand.Muted)
    }
}
@Composable private fun Rule702() = Box(Modifier.fillMaxWidth().padding(start = 68.dp).height(1.dp).background(Brand.Line))

/** The Home tab in My Workspace. Everything on it comes from the member's own records; open() takes a name and an address the app knows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Workspace702(repo: Repo, wide: Boolean, open: (String, String) -> Unit, push: (Screen) -> Unit) {
    val scope = rememberCoroutineScope(); val ctx = LocalContext.current
    remember { ProOnline.load(ctx) }
    var b by remember { mutableStateOf(repo.session.cacheGet("shell702")?.let { runCatching { JSONObject(it) }.getOrNull() }) }
    var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var roles by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf(false) } // the balance is covered every time this page opens
    var openKey by rememberSaveable { mutableStateOf("") }
    fun take(j: JSONObject) { b = j; error = ""; repo.session.cachePut("shell702", j.toString()) }
    fun load() { scope.launch { busy = true; online { repo.session.fresh("GET", "/shell") }.onSuccess { take(it) }.onFailure { if (b == null) error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun choose(key: String, add: Boolean) {
        note = ""; busy = true
        scope.launch {
            online { repo.session.fresh("POST", "/shell/role", JSONObject().put("key", key).put("add", add)) }.onSuccess { take(it); roles = false; openKey = "" }.onFailure { note = friendly(it) }
            busy = false
        }
    }
    val d = b
    val top: @Composable () -> Unit = { if (d != null) RoleBar702(d) { note = ""; roles = true } }
    val attention: @Composable () -> Unit = { if (d != null) Attention702(d, open) }
    val money: @Composable () -> Unit = { if (d != null) Balance702(d.str("wallet"), shown, { shown = !shown }) { open("Wallet", "/account/wallet") } }
    val pro: @Composable () -> Unit = { d?.optJSONObject("online")?.let { o -> Online702(repo, o) { load() } } }
    val quick: @Composable () -> Unit = { if (d != null) Quick702(d, open) }
    val list: @Composable () -> Unit = { if (d != null) Sections702(d, openKey, { openKey = if (openKey == it) "" else it }, open) }
    val all: @Composable () -> Unit = { if (d != null) Card702 { Row702(Icons.Outlined.Search, "All tools", "Search every tool by name") { push(AllToolsRoute) } } }
    val wait: @Composable () -> Unit = { if (d == null) { if (error.isEmpty()) Box(Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(color = Brand.Primary) } else StateLine(error, true) { load() } } }
    if (!wide) RefreshBox(busy && d != null, { load() }) {
        LazyColumn(Modifier.fillMaxSize().background(Brand.Bg), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = navSpace()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (d == null) item { wait() } else { item { top() }; if (needs702(d)) item { attention() }; item { money() }; if (d.optJSONObject("online") != null) item { pro() }; item { quick() }; item { list() }; item { all() } }
        }
    } else TwoPane(null, 0.44f, Modifier.background(Brand.Bg).navigationBarsPadding().padding(16.dp),
        start = { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) { if (d == null) wait() else { top(); if (needs702(d)) attention(); money(); if (d.optJSONObject("online") != null) pro(); quick() } } },
        end = { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) { list(); all() } })
    if (roles && d != null) ModalBottomSheet(onDismissRequest = { roles = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 30.dp)) { Roles702(d.optJSONArray("roles").objects(), busy, note, { k, add -> choose(k, add) }) { roles = false; open("Pro Console", "/services/pro") } }
    }
}

@Composable
internal fun RoleBar702(d: JSONObject, pick: () -> Unit) {
    val on = d.optJSONArray("roles").objects().firstOrNull { it.optBoolean("on") }; val label = on?.str("label").orEmpty()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            val first = d.str("name").trim().substringBefore(" ")
            Text(if (first.isEmpty()) "Hello" else "Hello, $first", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(on?.str("sub").orEmpty(), fontSize = 13.5.sp, color = Brand.Muted)
        }
        Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(Color.White).border(1.5.dp, Brand.Primary, RoundedCornerShape(22.dp)).semantics { contentDescription = "Role: $label. Change role" }.clickable { pick() }.padding(start = 14.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.Primary, maxLines = 1); Icon(Icons.Outlined.KeyboardArrowDown, null, Modifier.size(20.dp), tint = Brand.Primary)
        }
    }
}

private fun needs702(d: JSONObject) = d.optJSONObject("gate") != null || d.optJSONArray("actions").objects().isNotEmpty()

/** The step a professional role still waits for, and only the things that need the member now. Nothing here when all is well. */
@Composable
internal fun Attention702(d: JSONObject, open: (String, String) -> Unit) {
    val gate = d.optJSONObject("gate"); val acts = d.optJSONArray("actions").objects(); if (gate == null && acts.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        @Composable fun one(title: String, text: String, cta: String, bad: Boolean, to: String) = Column(Modifier.fillMaxWidth().clip(CARD).background(if (bad) Color(0xFFFEF2F2) else Color(0xFFFFFAEB)).border(1.dp, if (bad) Color(0xFFFECACA) else Color(0xFFFDE7B0), CARD).clickable(onClickLabel = cta.ifEmpty { title }) { open(title, to) }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink); Text(text, fontSize = 13.5.sp, lineHeight = 18.sp, color = Brand.Muted)
            if (cta.isNotEmpty()) Text("$cta ›", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (bad) Brand.Danger else Color(0xFF8A5A00), modifier = Modifier.padding(top = 3.dp))
        }
        if (gate != null) one(gate.str("title"), gate.str("text"), gate.str("cta"), false, gate.str("to"))
        acts.filter { gate == null || it.str("key") != "docs" }.forEach { a -> one(a.str("title"), a.str("text"), a.str("cta"), a.str("tone") == "bad", a.str("to")) }
    }
}

@Composable
internal fun Balance702(balance: String, shown: Boolean, toggle: () -> Unit, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(CARD).background(Brush.linearGradient(listOf(Color(0xFF0B4F4A), Brand.Primary))).clickable(onClickLabel = "Open wallet") { open() }.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(26.dp), tint = Color(0xFFF5C74A))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text("Wallet balance", fontSize = 13.sp, color = Color(0xFFD5F0EB))
            Text(if (shown) balance.ifEmpty { "Open wallet" } else "••••••", fontSize = 21.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, modifier = Modifier.semantics { if (!shown) contentDescription = "Balance is covered" })
        }
        Box(Modifier.size(48.dp).clip(CircleShape).clickable { toggle() }, contentAlignment = Alignment.Center) { Icon(if (shown) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (shown) "Cover balance" else "Show balance", Modifier.size(22.dp), tint = Color.White) }
        Icon(Icons.Outlined.ChevronRight, null, tint = Color.White)
    }
}

/** Service professionals: the same Online switch as in the Pro Console. It stays on until it is switched off. */
@Composable
private fun Online702(repo: Repo, o: JSONObject, reload: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val on = ProOnline.on.value; val verified = o.optBoolean("verified")
    var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }
    Card702 { Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.PowerSettingsNew, null, Modifier.size(22.dp), tint = if (on) Color(0xFF15803D) else Brand.Muted)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(if (on) "Online" else "Offline", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(if (!verified) "Verify your identity to go online" else note.ifEmpty { if (on) "Getting job offers" else "Not getting offers" }, fontSize = 13.sp, lineHeight = 17.sp, color = Brand.Muted)
        }
        Switch(on, { want ->
            busy = true; note = ""; if (want) ProOnline.goOnline(ctx) else ProOnline.goOffline(ctx)
            scope.launch {
                online { repo.session.fresh("POST", "/workspace616/online", JSONObject().put("online", want).put("sticky", true)) }.onSuccess { note = it.str("note"); reload() }
                    .onFailure { e -> note = friendly(e); if (want && e is ApiError && e.status == 400) ProOnline.goOffline(ctx, note) else if (want) note = "You will be online as soon as there is a connection." }
                busy = false
            }
        }, enabled = verified && !busy, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF15803D), uncheckedTrackColor = Color(0xFFE2E8EE), uncheckedThumbColor = Color(0xFF64748B), uncheckedBorderColor = Color(0xFF64748B)), modifier = Modifier.semantics { contentDescription = "Online for jobs"; stateDescription = if (on) "On" else "Off" })
    } }
}

@Composable
internal fun Quick702(d: JSONObject, open: (String, String) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        d.optJSONArray("quick").objects().take(4).forEachIndexed { i, t ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = t.str("label")) { open(t.str("label"), t.str("to")) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(if (i == 0) Brand.Primary else Color.White).border(1.dp, if (i == 0) Brand.Primary else Brand.Line, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) { Icon(icon702(t.str("icon")), null, Modifier.size(25.dp), tint = if (i == 0) Color.White else Brand.Primary) }
                Text(t.str("label"), fontSize = 12.sp, lineHeight = 15.sp, minLines = 2, maxLines = 2, fontWeight = FontWeight.SemiBold, color = Brand.Ink, textAlign = TextAlign.Center, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** One card, one line for each part of the work. A line with several tools opens underneath; a line with one tool goes straight there. */
@Composable
internal fun Sections702(d: JSONObject, openKey: String, toggle: (String) -> Unit, open: (String, String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Manage", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Card702 {
            d.optJSONArray("sections").objects().forEachIndexed { i, s ->
                val tools = s.optJSONArray("tools").objects(); val one = tools.size == 1; val isOpen = !one && openKey == s.str("key")
                if (i > 0) Rule702()
                Row702(icon702(s.str("icon")), s.str("label"), s.str("live").ifEmpty { s.str("sub") }, strong = s.str("live").isNotEmpty(), end = if (one) Icons.Outlined.ChevronRight else if (isOpen) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown) {
                    if (one) open(tools[0].str("label"), tools[0].str("to")) else toggle(s.str("key"))
                }
                AnimatedVisibility(isOpen) { Column(Modifier.fillMaxWidth().background(Color(0xFFF3FAF8)).padding(vertical = 4.dp)) { tools.forEach { t -> Row702(icon702(t.str("icon")), t.str("label"), t.str("sub"), small = true) { open(t.str("label"), t.str("to")) } } } }
            }
        }
    }
}

/** One account, several roles. A role that is not held yet is added only after a clear yes. */
@Composable
internal fun Roles702(list: List<JSONObject>, busy: Boolean, note: String, choose: (String, Boolean) -> Unit, apply: () -> Unit) {
    var ask by remember { mutableStateOf("") }
    Text("Your role", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
    Text("Choose what My Workspace shows. Your account, wallet and messages stay the same.", fontSize = 13.5.sp, lineHeight = 18.sp, color = Brand.Muted, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
    if (note.isNotEmpty()) Text(note, fontSize = 13.5.sp, color = Brand.Danger, modifier = Modifier.padding(bottom = 8.dp))
    list.forEach { r ->
        val k = r.str("key"); val on = r.optBoolean("on"); val held = r.optBoolean("held")
        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(14.dp)).background(if (on) Brand.MintSoft else Color.White).border(1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp))) {
            Row(Modifier.fillMaxWidth().semantics { selected = on; role = Role.RadioButton }.clickable(enabled = !busy) { if (held) { if (!on) choose(k, false) } else if (k == "pro") apply() else ask = if (ask == k) "" else k }.heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.str("label"), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
                    Text(if (r.optBoolean("locked")) "Waiting for our check" else r.str("sub"), fontSize = 13.sp, color = Brand.Muted)
                }
                if (on) Icon(Icons.Outlined.Check, "Chosen", tint = Brand.Primary) else if (!held) Text(if (k == "pro") "Apply" else "Add", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) else if (r.optBoolean("locked")) Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = Brand.Muted)
            }
            if (ask == k) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (r.optBoolean("checked")) "Our team checks your details before the ${r.str("label")} tools open. You can go back to your other role at any time." else "This adds ${r.str("label")} to your account. You can change back at any time.", fontSize = 13.5.sp, lineHeight = 18.sp, color = Brand.Ink)
                PrimaryButton("Add ${r.str("label")}", { choose(k, true) }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
            }
        }
    }
}

// ---------------------------------------------------------------- every tool, by name
@Composable
fun AllTools702Screen(repo: Repo, onBack: () -> Unit, open: (String, String) -> Unit, start: String = "") {
    StatusBar(darkBackground = false)
    var b by remember { mutableStateOf(repo.session.cacheGet("shell702")?.let { runCatching { JSONObject(it) }.getOrNull() }) }
    var q by rememberSaveable { mutableStateOf(start) }; var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/shell") }.onSuccess { b = it; repo.session.cachePut("shell702", it.toString()) }.onFailure { if (b == null) error = friendly(it) } }
    val words = q.trim().lowercase().split(" ").filter { it.isNotEmpty() }
    val hit = b?.optJSONArray("tools").objects().filter { t -> val hay = (t.str("label") + " " + t.str("sub") + " " + t.str("words")).lowercase(); words.all { it in hay } }
    val (mine, other) = hit.partition { it.str("for").isEmpty() }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("All tools", onBack)
        Row(Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = Brand.Primary)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) { if (q.isEmpty()) Text("What do you want to do?", fontSize = 15.sp, color = Brand.Muted); BasicTextField(q, { q = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Search tools" }, singleLine = true, textStyle = TextStyle(fontSize = 15.sp, color = Brand.Ink), cursorBrush = SolidColor(Brand.Primary)) }
            if (q.isNotEmpty()) Box(Modifier.size(44.dp).clip(CircleShape).clickable { q = "" }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Clear", Modifier.size(19.dp), tint = Brand.Muted) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (error.isNotEmpty()) item { StateLine(error, true) }
            if (b != null && hit.isEmpty()) item { Text("No tool has that name. Try a shorter word, or ask Max.", fontSize = 14.sp, color = Brand.Muted) }
            if (mine.isNotEmpty()) item { Card702 { mine.forEachIndexed { i, t -> if (i > 0) Rule702(); Row702(icon702(t.str("icon")), t.str("label"), t.str("sub"), small = true) { open(t.str("label"), t.str("to")) } } } }
            if (other.isNotEmpty()) item { Text("For other roles", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink) }
            if (other.isNotEmpty()) item { Card702 { other.forEachIndexed { i, t -> if (i > 0) Rule702(); Row702(icon702(t.str("icon")), t.str("label"), t.str("sub"), tag = t.str("for").substringBefore(","), small = true) { open(t.str("label"), t.str("to")) } } } }
        }
    }
}

// ---------------------------------------------------------------- Explore: the organised shop window
private class Door(val label: String, val sub: String, val icon: ImageVector, val to: String, val tone: Color = Brand.MintSoft)
private val KINDS = listOf(
    Door("For sale", "", Icons.Outlined.Home, "/for-sale", Color(0xFFE6F4F2)), Door("To rent", "", Icons.Outlined.Key, "/for-rent", Color(0xFFFFF4DE)), Door("Apartments", "", Icons.Outlined.Apartment, "/search?type=Apartment", Color(0xFFEAF1FF)),
    Door("Land", "", Icons.Outlined.Landscape, "/search?type=Land&type=Plot&type=Farm", Color(0xFFEAF6E4)), Door("Commercial", "", Icons.Outlined.Storefront, "/search?type=Commercial&type=Office&type=Shop&type=Warehouse&type=Business&type=Building", Color(0xFFFFEDE6)), Door("New projects", "", Icons.Outlined.Construction, "/search?type=Development&type=Estate", Color(0xFFF1EDFF)),
)
private val DOORS = listOf(
    "People and services" to listOf(Door("Agents and landlords", "Find who lists in your area", Icons.Outlined.Groups, "/agents"), Door("Professionals and their work", "Portfolios with finished projects", Icons.Outlined.PhotoLibrary, "/portfolios"), Door("Book a service", "Repairs, cleaning, inspection and more", Icons.Outlined.Build, "/services")),
    "Move, request and invest" to listOf(Door("Relocation", "Port Harcourt, Lagos and Abuja", Icons.Outlined.LocalShipping, "/relocate"), Door("Property Requests", "Say what you need, owners answer", Icons.Outlined.PersonSearch, "/requests"), Door("Smart Finder", "A few questions, then matching homes", Icons.Outlined.AutoAwesome, "app:discover"),
        Door("Property valuation", "Find out what a property is worth", Icons.Outlined.BarChart, "/tools/property-valuation"), Door("Investment insights", "Areas and prices to compare", Icons.Outlined.QueryStats, "/tools/investment-insights"), Door("Investment calculator", "Return on a property", Icons.Outlined.TrendingUp, "app:invest"), Door("Mortgage calculator", "Monthly payments for a loan", Icons.Outlined.Calculate, "/tools/mortgage-calculator"), Door("Rent Vault", "Save towards your next rent", Icons.Outlined.Savings, "/rent-savings")),
    "Check, plan and learn" to listOf(Door("Verify a document", "Check a receipt or agreement", Icons.Outlined.VerifiedUser, "/verify"), Door("Floor plans", "Plans to look at and present", Icons.Outlined.Layers, "/floor-plans"), Door("Community", "Questions, answers and events", Icons.Outlined.Forum, "/community"), Door("Help and guides", "How things work", Icons.Outlined.HelpOutline, "/help")),
)
/** Every address Explore opens (the reach check reads them). */
val EXPLORE702: List<String> get() = KINDS.map { it.to } + DOORS.flatMap { it.second }.map { it.to }

@Composable
fun Explore702(wide: Boolean, open: (String, String) -> Unit, search: () -> Unit, ask: () -> Unit) {
    StatusBar(darkBackground = false)
    val groups: @Composable (Pair<String, List<Door>>) -> Unit = { (t, l) ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            Card702 { l.forEachIndexed { i, x -> if (i > 0) Rule702(); Row702(x.icon, x.label, x.sub) { open(x.label, x.to) } } }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(Brand.Bg).statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = navSpace()), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Explore", fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable(onClickLabel = "Search") { search() }.heightIn(min = 54.dp).padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = Brand.Primary); Text("Properties, places, agents…", fontSize = 15.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 10.dp))
                }
                Row(Modifier.padding(end = 6.dp).clip(RoundedCornerShape(20.dp)).background(Brand.MintSoft).clickable(onClickLabel = "Ask Max, the AI assistant") { ask() }.heightIn(min = 42.dp).padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) { MaxFace(28.dp, null); Text("Ask Max", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary, modifier = Modifier.padding(start = 6.dp)) }
            }
        } }
        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Properties", fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            KINDS.chunked(if (wide) 6 else if (androidx.compose.ui.platform.LocalConfiguration.current.fontScale > 1.15f) 2 else 3).forEach { row -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { x ->
                Column(Modifier.weight(1f).clip(CARD).background(x.tone).clickable(onClickLabel = x.label) { open(x.label, x.to) }.heightIn(min = 96.dp).padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) { Icon(x.icon, null, Modifier.size(27.dp), tint = Brand.PrimaryDark); Text(x.label, fontSize = 13.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.padding(top = 12.dp)) }
            } } }
        } }
        if (!wide) items(DOORS) { groups(it) }
        else item { Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) { groups(DOORS[0]); groups(DOORS[2]) }; Column(Modifier.weight(1f)) { groups(DOORS[1]) } } }
    }
}
