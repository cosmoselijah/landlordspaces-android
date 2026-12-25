package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.LocalAtm
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale

@Composable
private fun Kpi(icon: ImageVector, value: String, label: String, modifier: Modifier, tone: Color = Glass.Mint) {
    Column(modifier.glass().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = tone)
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Glass.Text, maxLines = 1)
        Text(label, fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
    }
}

private fun statusOf(s: String): Triple<String, Color, Color> = when (s) {
    "published" -> Triple("Live", Brand.SuccessSoft, Brand.Success)
    "pending", "review" -> Triple("In review", Brand.WarnSoft, Brand.Warn)
    "draft" -> Triple("Draft", Color(0xFFEEF2F2), Brand.Muted)
    "rejected" -> Triple("Needs changes", Color(0xFFFEE2E2), Brand.Danger)
    "rented", "sold", "let" -> Triple(s.replaceFirstChar { it.uppercase() }, Brand.MintSoft, Brand.PrimaryDark)
    else -> Triple(s.replaceFirstChar { it.uppercase() }, Color(0xFFEEF2F2), Brand.Muted)
}

/** My Workspace in the Glass UI (v3.25.0: by role). Every number comes from the platform (website phase 616 brief, wallet ledger); nothing is estimated.
 *  - The switcher at the top: Buyer, Landlord/Agent, Service Pro. Figures and quick tools follow it.
 *  - "Action required" shows only when something needs the member now (a failed payout, escrow to confirm, documents, unread replies).
 *  - Six role-matched tools (five for Service Pro) and a "More tools" sheet with the rest. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkHome(
    repo: Repo, wide: Boolean, hinge: Hinge?, env: String, onEnv: (String) -> Unit,
    openListing: (Int) -> Unit, openProperties: () -> Unit, openWallet: () -> Unit, openMessages: () -> Unit, openNotifications: () -> Unit, openWeb: (String, String) -> Unit,
) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    remember { ProOnline.load(ctx) } // v3.30.6: the saved Online switch, before the first frame
    var data by remember { mutableStateOf<JSONObject?>(repo.session.cacheGet("wh:workspace")?.let { try { JSONObject(it) } catch (e: Exception) { null } }) }
    var brief by remember { mutableStateOf<JSONObject?>(repo.session.cacheGet("wh:brief616")?.let { try { JSONObject(it) } catch (e: Exception) { null } }) }
    var balance by remember { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf<String?>(null) }
    var w11 by remember { mutableStateOf<JSONObject?>(null) }          // /wallet/summary (website phase 611+), local currency
    var recent by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var unread by remember { mutableIntStateOf(0) }
    var msgs by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var switching by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var onlineBusy by remember { mutableStateOf(false) }
    var onlineNote by remember { mutableStateOf("") }

    fun load() {
        error = ""
        scope.launch { online { repo.session.fresh("GET", "/workspace616") }.onSuccess { brief = it; repo.session.cachePut("wh:brief616", it.toString()) }.onFailure { if (brief == null && data == null) error = friendly(it) } }
        scope.launch { online { repo.workspace() }.onSuccess { data = it; repo.session.cachePut("wh:workspace", it.toString()) } }
        scope.launch {
            online { repo.wallet() }.onSuccess { w ->
                val b = w.optJSONArray("balances").objects().let { l -> l.firstOrNull { it.str("currency") == "NGN" } ?: l.firstOrNull() }
                val cur = b?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
                balance = b?.let { money2(it.optDouble("available", 0.0), cur) }
                held = b?.let { if (it.optDouble("held", 0.0) > 0) money2(it.optDouble("held", 0.0), cur) else null }
            }
        }
        scope.launch {
            online { repo.session.fresh("GET", "/wallet/summary") }.onSuccess { w11 = it }
            online { repo.session.fresh("GET", "/wallet/ledger?page=1") }.onSuccess { r -> recent = r.optJSONArray("rows").objects().take(1) }
        }
        scope.launch { online { repo.home() }.onSuccess { h -> unread = h.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0; msgs = h.optJSONObject("kpi")?.optInt("unread_messages") ?: 0 } }
    }
    LaunchedEffect(Unit) { load() }
    fun setMode(m: String) {
        if (switching || brief?.str("mode") == m) return
        switching = true
        scope.launch { online { repo.session.fresh("POST", "/workspace616/mode", JSONObject().put("mode", m)) }.onSuccess { brief = it; repo.session.cachePut("wh:brief616", it.toString()) }.onFailure { error = friendly(it) }; switching = false }
    }
    // a tool or an action: the app's own screen where it has one, otherwise the page inside the app
    fun open(label: String, app: String, href: String) {
        when (app) {
            "app:wallet" -> openWallet()
            "app:messages" -> openMessages()
            "app:properties", "app:list" -> openProperties()
            "app:saved" -> openWeb(label, "/account/saved")
            "app:escrow" -> openWeb(label, href.ifEmpty { "/account/escrow" })
            "" -> if (href.isNotEmpty()) openWeb(label, href)
            else -> openWeb(label, app)
        }
    }

    val B = brief
    val mode = B?.str("mode") ?: ""
    val listings = data?.optJSONArray("listings").objects()
    val nf = NumberFormat.getIntegerInstance(Locale.US)

    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("My Workspace", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text, modifier = Modifier.weight(1f))
            GlassIconButton(Icons.Outlined.ChatBubbleOutline, "Messages", openMessages, msgs)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Outlined.Notifications, "Notifications", openNotifications, unread)
        }
    }
    // the role switcher: Buyer, Landlord/Agent, Service Pro
    val modes: @Composable () -> Unit = {
        val list = B?.optJSONArray("modes").objects().ifEmpty { listOf(JSONObject().put("key", "buyer").put("label", "Buyer"), JSONObject().put("key", "landlord").put("label", "Landlord/Agent"), JSONObject().put("key", "pro").put("label", "Service Pro")) }
        Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(99.dp)).padding(4.dp).semantics { contentDescription = "Workspace mode" }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            list.forEach { m ->
                val on = m.str("key") == mode
                Box(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, enabled = !switching) { setMode(m.str("key")) }, contentAlignment = Alignment.Center) {
                    Text(m.str("label"), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    // Action required: only when something needs the member now
    val actions: @Composable () -> Unit = {
        val acts = B?.optJSONArray("actions").objects()
        if (acts.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth(), 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.WarningAmber, null, Modifier.size(16.dp), tint = Brand.Danger)
                Text("ACTION REQUIRED", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Danger, letterSpacing = 0.6.sp)
            }
            acts.forEach { a ->
                val (bg, fg) = when (a.str("tone")) { "bad" -> Color(0xFFFEE2E2) to Brand.Danger; "wait" -> Brand.WarnSoft to Brand.Warn; else -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).clickable(onClickLabel = a.str("cta")) { open(a.str("title"), a.str("app"), a.str("href")) }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(a.str("title"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink)
                        Text(a.str("text"), fontSize = 12.5.sp, color = Brand.Muted)
                        Text(a.str("cta") + " ›", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = fg)
                    }
                }
            }
        }
    }
    val kpis: @Composable () -> Unit = {
        val ks = B?.optJSONArray("kpis").objects()
        val join = ks.firstOrNull { it.optBoolean("join") }
        if (join != null) GlassPanel(Modifier.fillMaxWidth().clickable { openWeb("Pro Console", join.str("href").ifEmpty { "/services/pro" }) }) {
            Icon(Icons.Outlined.Build, null, Modifier.size(20.dp), tint = Glass.Mint)
            Text("Become a Service Pro", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Glass.Text)
            Text("Offer cleaning, repairs, inspections and more. You are paid through escrow.", fontSize = 12.5.sp, color = Glass.Text2)
        } else if (ks.isEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { repeat(2) { Kpi(Icons.Outlined.Apartment, "–", "Loading", Modifier.weight(1f)) } }
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            ks.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { k ->
                        if (k.optBoolean("toggle")) {
                            val on = ProOnline.on.value; val verified = k.optBoolean("verified")
                            Column(Modifier.weight(1f).glass().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Outlined.PowerSettingsNew, null, Modifier.size(18.dp), tint = if (on) Color(0xFF16A34A) else Glass.Text2)
                                    Spacer(Modifier.weight(1f))
                                    Switch(on, { want ->
                                        onlineBusy = true; onlineNote = ""
                                        if (want) ProOnline.goOnline(ctx) else ProOnline.goOffline(ctx) // v3.30.6: stays on until switched off
                                        scope.launch { online { repo.session.fresh("POST", "/workspace616/online", JSONObject().put("online", want).put("sticky", true)) }
                                            .onSuccess { r -> onlineNote = r.str("note"); online { repo.session.fresh("GET", "/workspace616?mode=pro") }.onSuccess { brief = it } }
                                            .onFailure { e -> onlineNote = friendly(e); if (want) ProOnline.goOffline(ctx, onlineNote) }; onlineBusy = false }
                                    }, enabled = verified && !onlineBusy, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF16A34A)))
                                }
                                Text(if (on) k.str("text").ifEmpty { "Online" } else "Offline", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Glass.Text)
                                Text(if (!verified) "Verify your identity to go online" else if (onlineNote.isNotEmpty()) onlineNote else if (on) "Getting job offers" else "Not getting offers", fontSize = 11.sp, color = Glass.Text2, maxLines = 2)
                            }
                        } else {
                            val v = if (k.isNull("value")) k.str("empty").ifEmpty { "–" } else if (k.optBoolean("money")) money2(k.optDouble("value", 0.0), k.str("currency").ifEmpty { "NGN" })
                                else nf.format(k.optDouble("value", 0.0)) + k.str("suffix")
                            Kpi(kpiIcon(k.str("key")), v, k.str("label"), Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable(onClickLabel = k.str("label")) { open(k.str("label"), k.str("app"), k.str("href")) })
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
    // v3.30.2: the wallet card sits first, under the role switch: one clear balance, held and incoming money on one line,
    // the latest ledger entry with its full title, and three actions. Every figure comes from the wallet ledger.
    val walletCard: @Composable () -> Unit = {
        val sm = w11; val bal = sm?.optJSONObject("balances"); val cur = sm?.str("currency")?.ifEmpty { null } ?: "NGN"
        val avail = bal?.let { money2(it.optDouble("available", 0.0), cur) } ?: balance
        val mint = Color(0xFFBFF0E2); val gold = Color(0xFFF5C74A)
        if (avail != null) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF052E2A), Color(0xFF0B5953), Brand.Primary)))
            .border(1.dp, Color(0x4DF5C74A), RoundedCornerShape(22.dp))
            .semantics(mergeDescendants = false) { contentDescription = "Wallet, available balance $avail" }) {
            Box(Modifier.align(Alignment.TopEnd).size(160.dp).clip(RoundedCornerShape(80.dp)).background(Brush.radialGradient(listOf(Color(0x33F5C74A), Color(0x00F5C74A)))))
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { openWallet() }, verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccountBalanceWallet, null, tint = gold, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                    Text("WALLET", color = mint, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp, modifier = Modifier.weight(1f))
                    Text(cur, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B1D00), modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(gold).padding(horizontal = 9.dp, vertical = 3.dp))
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Open wallet", tint = mint, modifier = Modifier.padding(start = 4.dp).size(20.dp))
                }
                Spacer(Modifier.height(10.dp))
                Text("Available balance", fontSize = 12.sp, color = mint)
                Text(avail, fontSize = 31.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (bal != null) Text("In escrow " + money2(bal.optDouble("held", 0.0), cur) + "   ·   On the way " + money2(bal.optDouble("on_the_way", 0.0), cur),
                    fontSize = 12.sp, color = mint, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFeatureSettings = "tnum"))
                else held?.let { Text("In escrow $it", fontSize = 12.sp, color = mint) }
                recent.firstOrNull()?.let { t ->
                    val a = t.optDouble("amount", 0.0); val void = t.optJSONObject("outcome")?.optBoolean("void") == true; val tc = t.str("currency").ifEmpty { cur }
                    Spacer(Modifier.height(12.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0x26FFFFFF)))
                    Row(Modifier.fillMaxWidth().clickable { openWallet() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Latest", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = gold)
                            // the exact title from the ledger ("Rent Savings returned", never shortened)
                            Text(t.str("title").ifEmpty { t.str("label") }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (void) mint else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (void) "Not completed. Your balance did not change." else t.str("at").take(10) + " · " + t.str("channel"), fontSize = 10.5.sp, color = Color(0xFFB9DCD6), maxLines = 1)
                        }
                        Text((if (void) "" else if (a > 0) "+" else if (a < 0) "−" else "") + money2(kotlin.math.abs(a), tc), fontSize = 13.5.sp, fontWeight = FontWeight.Bold,
                            color = if (void) Color(0xFF9CC9C1) else if (a > 0) Color(0xFF86EFAC) else Color.White,
                            style = TextStyle(fontFeatureSettings = "tnum"))
                    }
                } ?: Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(Icons.Outlined.Add, "Add money", true), Triple(Icons.Outlined.ArrowUpward, "Withdraw", false), Triple(Icons.Outlined.Shield, "Escrow", false)).forEach { (ic, l, g) ->
                        Row(Modifier.weight(1f).height(42.dp).clip(RoundedCornerShape(99.dp)).background(if (g) gold else Color(0x26FFFFFF))
                            .clickable { if (l == "Escrow") openWeb("Escrow & Holds", "/account/escrow") else openWallet() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(ic, null, Modifier.size(16.dp), tint = if (g) Color(0xFF2B1D00) else Color.White); Spacer(Modifier.width(5.dp))
                            Text(l, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (g) Color(0xFF2B1D00) else Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    // six role-matched tools (five for Service Pro), then "More tools"
    val quick: @Composable () -> Unit = {
        val qs = B?.optJSONArray("quick").objects()
        val tiles: List<Triple<ImageVector, String, () -> Unit>> = qs.map { t -> Triple(toolIcon(t.str("key")), t.str("label")) { open(t.str("label"), t.str("app"), t.str("href")) } } +
            listOf(Triple(Icons.Outlined.Apps, "More tools") { moreOpen = true })
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (ic, l, go) -> SquareTile(ic, l, go, Modifier.weight(1f), accent = l == "More tools") }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
    val portfolio: @Composable () -> Unit = {
        SolidPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Portfolio", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
                Text("All", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = Brand.Primary, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { openProperties() }.padding(4.dp))
            }
            if (data != null && listings.isEmpty()) Text("No properties yet. List your first one.", color = Brand.Muted, fontSize = 13.sp)
            listings.take(6).forEach { p ->
                val (label, bg, fg) = statusOf(p.str("status"))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { if (p.str("status") == "published") openListing(p.optInt("id")) else openProperties() }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = img(p.str("cover")), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(58.dp, 46.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Bg))
                    Column(Modifier.weight(1f)) {
                        Text(p.str("title"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(p.str("area"), money(p.optDouble("price", 0.0), p.str("currency").ifEmpty { "NGN" }), nf.format(p.optInt("views")) + " views").filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 11.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = fg) }
                }
            }
        }
    }
    val errorBox: @Composable () -> Unit = { if (error.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }

    Box(Modifier.fillMaxSize().glassBackground()) {
        if (!wide) {
            // bottom padding keeps the last tiles and portfolio rows clear of the + button and the tab bar
            // v3.30.2: the title bar stays fixed below the phone's status bar, so the clock and icons never sit on top of it
            Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp)) { header() }
            RefreshBox(false, { load() }) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { GlassEnvSwitch(env, onEnv, Modifier.fillMaxWidth()) }
                item { modes() }
                item { errorBox() }
                item { walletCard() } // v3.30.2: wallet first, above Action required
                item { actions() }
                item { kpis() }
                item { GlassSectionHead("Quick tools") }
                item { quick() }
                if (mode == "landlord") item { portfolio() }
            } }
            }
        } else {
            TwoPane(hinge, 0.5f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
                start = { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { header() }; item { modes() }; item { errorBox() }; item { walletCard() }; item { actions() }; item { kpis() }; if (mode == "landlord") item { portfolio() } } },
                end = { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { GlassSectionHead("Quick tools") }; item { quick() } } },
            )
        }
    }

    if (moreOpen) ModalBottomSheet(onDismissRequest = { moreOpen = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("More tools", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink)
            val more = B?.optJSONArray("more").objects()
            more.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { t -> SquareTile(toolIcon(t.str("key")), t.str("label"), { moreOpen = false; open(t.str("label"), t.str("app"), t.str("href")) }, Modifier.weight(1f), solid = true) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private fun kpiIcon(k: String): ImageVector = when (k) {
    "saved" -> Icons.Outlined.FavoriteBorder; "viewings" -> Icons.Outlined.Event; "requests" -> Icons.Outlined.PersonSearch; "escrow" -> Icons.Outlined.Shield
    "live" -> Icons.Outlined.Apartment; "tenants" -> Icons.Outlined.Groups; "enquiries" -> Icons.Outlined.ChatBubbleOutline; "views" -> Icons.Outlined.Visibility
    "jobs" -> Icons.Outlined.Build; "completion" -> Icons.Outlined.CheckCircle; "month" -> Icons.Outlined.AccountBalanceWallet; else -> Icons.Outlined.Apartment
}
private fun toolIcon(k: String): ImageVector = when (k) {
    "saved" -> Icons.Outlined.FavoriteBorder; "viewings" -> Icons.Outlined.Event; "requests" -> Icons.Outlined.PersonSearch; "escrow" -> Icons.Outlined.Shield
    "vault" -> Icons.Outlined.Savings; "mortgage" -> Icons.Outlined.Calculate; "list" -> Icons.Outlined.AddCircleOutline; "tenants" -> Icons.Outlined.Groups
    "enquiries" -> Icons.Outlined.ChatBubbleOutline; "deals" -> Icons.Outlined.Handshake; "agency" -> Icons.Outlined.BusinessCenter; "verify" -> Icons.Outlined.Verified
    "console" -> Icons.Outlined.Build; "jobs" -> Icons.Outlined.ListAlt; "earnings" -> Icons.Outlined.Star; "wallet" -> Icons.Outlined.AccountBalanceWallet
    "catalogues" -> Icons.Outlined.AutoStories; "showroom" -> Icons.Outlined.Storefront; "valuation" -> Icons.Outlined.Insights; "business" -> Icons.Outlined.Apartment
    "community" -> Icons.Outlined.Forum; "referral" -> Icons.Outlined.CardGiftcard; "pins" -> Icons.Outlined.PinDrop; "studio" -> Icons.Outlined.Layers
    "services" -> Icons.Outlined.Build; else -> Icons.Outlined.Apps
}

/** A square tool tile (v3.24.0): icon in a soft tile, one-line label. v3.25.0: "More tools" is accented; tiles in the sheet are solid. */
@Composable
private fun SquareTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, accent: Boolean = false, solid: Boolean = false) {
    Column((if (solid) modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Brand.Bg) else modifier.aspectRatio(1f).glass(RoundedCornerShape(16.dp)))
        .clickable(onClickLabel = label) { onClick() }.padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (accent) Brand.Primary else Color(0x1F14B8A6)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = if (accent) Color.White else if (solid) Brand.Primary else Glass.Mint) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (solid) Brand.Ink else Glass.Text, maxLines = 2, textAlign = TextAlign.Center, lineHeight = 13.sp, overflow = TextOverflow.Ellipsis)
    }
}
