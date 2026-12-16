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
    val walletCard: @Composable () -> Unit = {
        val b = balance
        if (b != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary))).border(1.dp, Color(0x595EEAD4), RoundedCornerShape(18.dp))
            .clickable { openWallet() }.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.AccountBalanceWallet, null, tint = Glass.Mint, modifier = Modifier.size(18.dp))
                Text("Wallet", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.Lock, null, tint = Color(0xFFB9DCD6), modifier = Modifier.size(13.dp)); Text("Live ledger", fontSize = 11.sp, color = Color(0xFFB9DCD6))
            }
            Text("Available", fontSize = 12.sp, color = Color(0xFFB9DCD6))
            Text(b, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            held?.let { Text("Held in Deal Guard: $it", fontSize = 12.sp, color = Color(0xFFB9DCD6)) }
        }
    }
    val actions: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTile(Icons.Outlined.AddCircleOutline, "List property", openProperties, Modifier.weight(1f))
            GlassTile(Icons.Outlined.Groups, "Tenants", { openWeb("Tenant Management", "/tenant-management") }, Modifier.weight(1f))
            GlassTile(Icons.Outlined.Shield, "Deals", { openWeb("Deals & deposits", "/account/deals") }, Modifier.weight(1f))
            GlassTile(Icons.Outlined.Verified, "Verify", { openWeb("Verification", "/account/verify") }, Modifier.weight(1f))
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
                item { actions() }
                item { portfolio() }
            } }
        } else {
            TwoPane(hinge, 0.5f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
                start = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { header() }; item { errorBox() }; item { kpis() }; item { portfolio() } } },
                end = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { walletCard() }; item { GlassSectionHead("Quick actions") }; item { actions() } } },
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
