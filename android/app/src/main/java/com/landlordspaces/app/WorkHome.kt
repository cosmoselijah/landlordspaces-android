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

/** My Workspace overview in the Glass UI. Every number comes from the platform (workspace, wallet ledger, verification); nothing is estimated. */
@Composable
fun WorkHome(
    repo: Repo, wide: Boolean, hinge: Hinge?, env: String, onEnv: (String) -> Unit,
    openListing: (Int) -> Unit, openProperties: () -> Unit, openWallet: () -> Unit, openMessages: () -> Unit, openNotifications: () -> Unit, openWeb: (String, String) -> Unit,
) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(repo.session.cacheGet("wh:workspace")?.let { try { JSONObject(it) } catch (e: Exception) { null } }) }
    var roles by remember { mutableStateOf<JSONObject?>(null) }
    var balance by remember { mutableStateOf<String?>(null) }
    var held by remember { mutableStateOf<String?>(null) }
    var w11 by remember { mutableStateOf<JSONObject?>(null) }          // v3.24.0: /wallet/summary (website phase 611+), local currency
    var recent by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var unread by remember { mutableIntStateOf(0) }
    var msgs by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var switching by remember { mutableStateOf(false) }

    fun load() {
        error = ""
        scope.launch { online { repo.workspace() }.onSuccess { data = it; repo.session.cachePut("wh:workspace", it.toString()) }.onFailure { if (data == null) error = friendly(it) } }
        scope.launch { online { repo.session.fresh("GET", "/workspaces") }.onSuccess { roles = it } }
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
            online { repo.session.fresh("GET", "/wallet/ledger?page=1") }.onSuccess { r -> recent = r.optJSONArray("rows").objects().take(2) }
        }
        scope.launch { online { repo.home() }.onSuccess { h -> unread = h.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0; msgs = h.optJSONObject("kpi")?.optInt("unread_messages") ?: 0 } }
    }
    LaunchedEffect(Unit) { load() }

    val st = data?.optJSONObject("stats")
    val listings = data?.optJSONArray("listings").objects()
    val list = roles?.optJSONArray("list").objects()
    val selectedKey = roles?.str("selected") ?: ""
    val sel = list.firstOrNull { it.str("key") == selectedKey }
    val nf = NumberFormat.getIntegerInstance(Locale.US)

    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("My Workspace", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text)
                Row(Modifier.padding(top = 6.dp).glass(RoundedCornerShape(12.dp)).clickable(enabled = list.isNotEmpty()) { picking = true }.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(if (sel?.optBoolean("locked") == true) Icons.Outlined.Lock else Icons.Outlined.Apartment, null, Modifier.size(15.dp), tint = Glass.Mint)
                    Text(sel?.str("label")?.ifEmpty { null } ?: "Workspace", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Glass.Text)
                    if (sel?.optBoolean("locked") == true) Text("· verify to open", fontSize = 12.sp, color = Brand.Gold)
                    Icon(Icons.Outlined.ExpandMore, "Switch workspace", Modifier.size(16.dp), tint = Glass.Text2)
                }
            }
            GlassIconButton(Icons.Outlined.ChatBubbleOutline, "Messages", openMessages, msgs)
            Spacer(Modifier.width(8.dp))
            GlassIconButton(Icons.Outlined.Notifications, "Notifications", openNotifications, unread)
        }
    }
    val kpis: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi(Icons.Outlined.Apartment, st?.let { nf.format(it.optInt("active")) } ?: "–", "Live properties", Modifier.weight(1f))
                Kpi(Icons.Outlined.Groups, st?.let { nf.format(it.optInt("tenants")) } ?: "–", "Tenants", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Kpi(Icons.Outlined.ChatBubbleOutline, st?.let { nf.format(it.optInt("enquiries")) } ?: "–", "Enquiries", Modifier.weight(1f))
                Kpi(Icons.Outlined.Visibility, st?.let { nf.format(it.optInt("views")) } ?: "–", "Property views", Modifier.weight(1f))
            }
        }
    }
    // v3.24.0: a richer wallet card: balance in the member's own currency, held in escrow and on the way, and the two latest entries
    val walletCard: @Composable () -> Unit = {
        val sm = w11; val bal = sm?.optJSONObject("balances"); val cur = sm?.str("currency")?.ifEmpty { null } ?: "NGN"
        val avail = bal?.let { money2(it.optDouble("available", 0.0), cur) } ?: balance
        if (avail != null) Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF052E2A), Color(0xFF0B5953), Brand.Primary)))
            .border(1.dp, Color(0x80F5C74A), RoundedCornerShape(22.dp)).clickable { openWallet() }) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 0.dp).size(150.dp).clip(RoundedCornerShape(75.dp)).background(Brush.radialGradient(listOf(Color(0x40F5C74A), Color(0x00F5C74A)))))
            Box(Modifier.align(Alignment.BottomStart).size(110.dp).clip(RoundedCornerShape(55.dp)).background(Brush.radialGradient(listOf(Color(0x335EEAD4), Color(0x005EEAD4)))))
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x26FFFFFF)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Color(0xFFF5C74A), modifier = Modifier.size(17.dp)) }
                    Text("Wallet", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(cur, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF2B1D00), modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Color(0xFFF5C74A)).padding(horizontal = 9.dp, vertical = 3.dp))
                }
                Text("Available balance", fontSize = 12.sp, color = Color(0xFFBFF0E2))
                Text(avail, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"), maxLines = 1)
                if (bal != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("In escrow" to bal.optDouble("held", 0.0), "On the way" to bal.optDouble("on_the_way", 0.0)).forEach { (l, v) ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Color(0x1FFFFFFF)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(l, fontSize = 11.sp, color = Color(0xFFBFF0E2)); Text(money2(v, cur), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                        }
                    }
                } else held?.let { Text("Held in escrow: $it", fontSize = 12.sp, color = Color(0xFFB9DCD6)) }
                if (recent.isNotEmpty()) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Recent activity", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF5C74A), modifier = Modifier.padding(vertical = 4.dp))
                    recent.forEach { t -> val a = t.optDouble("amount", 0.0)
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.str("label").ifEmpty { t.str("title") }, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.str("at").take(10) + " · " + t.str("channel"), fontSize = 10.5.sp, color = Color(0xFFB9DCD6), maxLines = 1)
                            }
                            Text((if (a > 0) "+" else if (a < 0) "−" else "") + money2(kotlin.math.abs(a), t.str("currency").ifEmpty { cur }), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (a > 0) Color(0xFF86EFAC) else Color.White)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Triple(Icons.Outlined.Add, "Add money", true), Triple(Icons.Outlined.ArrowUpward, "Withdraw", false), Triple(Icons.Outlined.Shield, "Escrow", false)).forEach { (ic, l, gold) ->
                        Row(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(99.dp)).background(if (gold) Color(0xFFF5C74A) else Color(0x26FFFFFF))
                            .clickable { if (l == "Escrow") openWeb("Escrow & Holds", "/account/escrow") else openWallet() }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(ic, null, Modifier.size(16.dp), tint = if (gold) Color(0xFF2B1D00) else Color.White); Spacer(Modifier.width(5.dp))
                            Text(l, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (gold) Color(0xFF2B1D00) else Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    // v3.24.0: every workspace tool as a square tile, four to a row, below the wallet
    val tools = listOf<Triple<ImageVector, String, () -> Unit>>(
        Triple(Icons.Outlined.AddCircleOutline, "List Property", openProperties),
        Triple(Icons.Outlined.Groups, "Tenants", { openWeb("Tenant Manager", "/pro/tenants") }),
        Triple(Icons.Outlined.Shield, "Deals", { openWeb("Deals & deposits", "/account/deals") }),
        Triple(Icons.Outlined.Verified, "Verify", { openWeb("Verification", "app:verification") }),
        Triple(Icons.Outlined.LocalAtm, "Escrow", { openWeb("Escrow & Holds", "/account/escrow") }),
        Triple(Icons.Outlined.Savings, "Rent Vault", { openWeb("Rent Vault", "/account/rent-vault") }),
        Triple(Icons.Outlined.Star, "Earnings", { openWeb("Rewards & Earnings", "/account/earnings") }),
        Triple(Icons.Outlined.PersonSearch, "Requests", { openWeb("Property Requests", "/requests") }),
        Triple(Icons.Outlined.Event, "Viewings", { openWeb("Viewings", "app:viewings") }),
        Triple(Icons.Outlined.AutoStories, "Catalogues", { openWeb("Catalogues", "app:catalogues") }),
        Triple(Icons.Outlined.Storefront, "Showroom", { openWeb("Showroom", "app:showroom:me") }),
        Triple(Icons.Outlined.Insights, "Valuation", { openWeb("Valuations", "app:valuations") }),
        Triple(Icons.Outlined.Calculate, "Mortgage", { openWeb("Mortgage calculator", "/tools/mortgage-calculator") }),
        Triple(Icons.Outlined.BusinessCenter, "Business", { openWeb("Business suite", "app:business") }),
        Triple(Icons.Outlined.Forum, "Community", { openWeb("Community", "app:community") }),
        Triple(Icons.Outlined.CardGiftcard, "Referral", { openWeb("Referral", "app:referral") }),
        Triple(Icons.Outlined.FavoriteBorder, "Saved", { openWeb("Saved properties", "/account/saved") }),
        Triple(Icons.Outlined.PinDrop, "Map pins", { openWeb("Map pins", "app:locations") }),
        Triple(Icons.Outlined.Translate, "Currency", { openWeb("Language & currency", "app:prefs") }),
        Triple(Icons.Outlined.Storage, "Storage", { openWeb("Storage and data", "app:storage") }),
    )
    val actions: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tools.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { (ic, l, go) -> SquareTile(ic, l, go, Modifier.weight(1f)) }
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
            RefreshBox(false, { load() }) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { Box(Modifier.statusBarsPadding()) { header() } }
                item { GlassEnvSwitch(env, onEnv, Modifier.fillMaxWidth()) }
                item { errorBox() }
                item { kpis() }
                item { walletCard() }
                item { GlassSectionHead("Tools") }
                item { actions() }
                item { portfolio() }
            } }
        } else {
            TwoPane(hinge, 0.5f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
                start = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { header() }; item { errorBox() }; item { kpis() }; item { portfolio() } } },
                end = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { walletCard() }; item { GlassSectionHead("Tools") }; item { actions() } } },
            )
        }
    }

    if (picking) AlertDialog(
        onDismissRequest = { if (!switching) picking = false },
        title = { Text("Switch workspace", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                list.filter { it.optBoolean("held") || it.optBoolean("locked") }.forEach { w ->
                    val on = w.str("key") == selectedKey
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (on) Brand.MintSoft else Color.Transparent)
                        .clickable(enabled = !switching && !on) {
                            switching = true
                            scope.launch {
                                online { repo.session.fresh("POST", "/workspaces/select", JSONObject().put("key", w.str("key"))) }.onSuccess { roles = it; load() }.onFailure { error = friendly(it) }
                                switching = false; picking = false
                            }
                        }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w.str("label"), fontWeight = FontWeight.SemiBold)
                            Text(if (w.optBoolean("locked")) "Locked until verified" else w.str("sub"), fontSize = 12.sp, color = Brand.Muted)
                        }
                        if (on) Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Primary)
                    }
                }
            }
        },
        confirmButton = { TextButton({ picking = false }, enabled = !switching) { Text("Close", color = Brand.Primary) } },
    )
}


/** A square tool tile (v3.24.0): icon in a soft tile, one-line label. */
@Composable
private fun SquareTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.aspectRatio(1f).glass(RoundedCornerShape(16.dp)).clickable(onClickLabel = label) { onClick() }.padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x1F14B8A6)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = Glass.Mint) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
