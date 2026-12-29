package com.landlordspaces.app

// v3.22.0 (website phase 610): the redesigned wallet. Same data as the website's wallet (GET /api/mobile/v1/wallet/summary):
// balance card with hide/show and currency, Add Money / Withdraw / Rent Vault, the four balances (Available, Held, On the Way,
// Total Withdrawn) with their breakdowns, Earnings and Rent Vault cards, a filtered ledger with receipts, and the withdrawal
// sheet with the live Instant / Manual Review answer, the daily instant meter and the Wallet PIN (or fingerprint, which unlocks
// a PIN kept encrypted on this phone; the server always checks the PIN). Teal and gold, light and dark.

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/** Light and dark palettes for the wallet, from the website's tokens (teal #0f766e, gold). */
internal class W10P(val bg: Color, val card: Color, val ink: Color, val muted: Color, val line: Color, val soft: Color, val teal: Color,
                   val ok: Color, val okBg: Color, val wait: Color, val waitBg: Color, val bad: Color, val badBg: Color, val act: Color, val actBg: Color)
internal val W10Light = W10P(Color(0xFFF6F8F8), Color.White, Color(0xFF0F172A), Color(0xFF5A6A80), Color(0xFFE2E8E6), Color(0xFFEEF3F2), Color(0xFF0F766E),
    Color(0xFF15803D), Color(0xFFDCFCE7), Color(0xFF92400E), Color(0xFFFEF3C7), Color(0xFFB91C1C), Color(0xFFFEE2E2), Color(0xFF1D4ED8), Color(0xFFDBEAFE))
internal val W10Dark = W10P(Color(0xFF07130F), Color(0xFF0F1F1B), Color(0xFFE7F2EF), Color(0xFF94A8A3), Color(0xFF1F3330), Color(0xFF16302B), Color(0xFF5EEAD4),
    Color(0xFF4ADE80), Color(0x2922C55E), Color(0xFFFBBF24), Color(0x29F59E0B), Color(0xFFF87171), Color(0x29EF4444), Color(0xFF93C5FD), Color(0x2E3B82F6))
internal val Gold1 = Color(0xFFF5C74A)
internal val Gold2 = Color(0xFFD9A521)
internal val Tnum = TextStyle(fontFeatureSettings = "tnum")

private fun w10Prefs(c: Context) = c.getSharedPreferences("ls_wallet610", Context.MODE_PRIVATE)

@Composable
fun Wallet610Screen(repo: Repo, openWeb: (String, String) -> Unit, openSavings: () -> Unit, openDeals: () -> Unit, openReferral: () -> Unit, openNotifications: () -> Unit, openOrder: (String) -> Unit = {}, openEscrow: () -> Unit = {}, onBack: (() -> Unit)? = null) {
    val P = if (isSystemInDarkTheme()) W10Dark else W10Light
    StatusBar(darkBackground = isSystemInDarkTheme())
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var cur by rememberSaveable { mutableStateOf("") }
    var s by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var hidden by remember { mutableStateOf(w10Prefs(ctx).getBoolean("hide", false)) }
    var drawer by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("all") }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var adding by remember { mutableStateOf(false) }
    var withdrawing by remember { mutableStateOf(false) }
    var pinOpen by remember { mutableStateOf(false) }
    var receiptRef by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var vaultOpen by remember { mutableStateOf(false) }
    var claiming by remember { mutableStateOf(false) }
    var retryAmount by remember { mutableStateOf(0.0) }   // v3.25.0: Retry on a failed withdrawal opens the sheet with the same amount and bank
    var retryBank by remember { mutableIntStateOf(0) }

    fun load() { scope.launch { online { repo.session.fresh("GET", "/wallet/summary" + (if (cur.isNotEmpty()) "?currency=$cur" else "")) }
        .onSuccess { s = it; error = ""; if (cur.isEmpty()) cur = it.str("currency") }
        .onFailure { e -> error = if (e is ApiError && e.status == 404) "The new wallet needs the latest website update. Please try again later." else friendly(e) } } }
    fun loadRows(more: Boolean) { if (s?.optJSONObject("id_rule")?.optBoolean("need") == true) return; scope.launch {
        val pg = if (more) page + 1 else 1
        online { repo.session.fresh("GET", "/wallet/ledger?filter=$filter&page=$pg&q=" + java.net.URLEncoder.encode(query, "UTF-8") + (if (cur.isNotEmpty()) "&currency=$cur" else "")) }.onSuccess { r ->
            val list = r.optJSONArray("rows").objects(); rows = if (more) rows + list else list; page = r.optInt("page", pg); pages = r.optInt("pages", 1) } } }
    LaunchedEffect(cur) { load(); loadRows(false) }
    LaunchedEffect(filter, query) { if (query.isNotEmpty()) delay(300); loadRows(false) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); load() } }

    val sum = s
    val B = sum?.optJSONObject("balances")
    val c = sum?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
    val frozen = sum?.optBoolean("frozen") == true; val idNeed = sum?.optJSONObject("id_rule")?.optBoolean("need") == true
    LaunchedEffect(Refresh6.tick) { if (s != null) load() }
    LaunchedEffect(idNeed) { if (s != null && !idNeed) loadRows(false) }
    fun m(v: Double) = if (hidden) "••••••" else money2(v, c)

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = P.ink) }
            Text("Wallet", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = P.ink, modifier = Modifier.weight(1f))
            IconButton({ Nav621.open(AskAiRoute("wallet", label = "Your wallet")) }) { MaxFace(32.dp, "Ask Max about your wallet") }
            IconButton({ load(); loadRows(false) }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = P.muted) }
        }
        if (error.isNotEmpty() && sum == null) { W10Card(P) { Text(error, color = P.bad, fontSize = 14.sp); TextButton({ load() }) { Text("Try again", color = P.teal) } } }
        if (sum == null && error.isEmpty()) Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = P.teal) }
        if (idNeed) WalletIdCard(sum?.optJSONObject("id_rule")) // v3.34.0: the wallet opens after the BVN
        else if (sum != null) {
            // ---------------------------------------------------------------- hero
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0B5953), Color(0xFF0F766E)))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Available balance", color = Color(0xFFBFF0E2), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    val curs = sum.optJSONArray("currencies")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: listOf(c)
                    curs.forEach { k -> Text(k, color = if (k == c) Color(0xFF2B1D00) else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp).clip(RoundedCornerShape(99.dp)).background(if (k == c) Gold1 else Color(0x26FFFFFF)).clickable { cur = k }.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    IconButton({ hidden = !hidden; w10Prefs(ctx).edit().putBoolean("hide", hidden).apply() }) {
                        Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, if (hidden) "Show balance" else "Hide balance", tint = if (hidden) Gold1 else Color.White) }
                }
                Text(m(B?.optDouble("available", 0.0) ?: 0.0), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Lock, null, Modifier.size(13.dp), tint = Color(0xFFCDEEE6))
                    Text(if (frozen) "Wallet paused while our team checks your account" else "Live from the Landlordspaces ledger", color = if (frozen) Color(0xFFFDE68A) else Color(0xFFCDEEE6), fontSize = 11.5.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    W10Act(Icons.Outlined.Add, "Add Money", true, Modifier.weight(1f), !frozen) { if (idNeed) Nav621.open(WalletIdRoute) else adding = true }
                    W10Act(Icons.Outlined.ArrowUpward, "Withdraw", false, Modifier.weight(1f), !frozen) { if (idNeed) Nav621.open(WalletIdRoute) else withdrawing = true }
                    W10Act(Icons.Outlined.Shield, "Escrow", false, Modifier.weight(1f), true) { openEscrow() } // v3.25.0: Split-Pay now happens by itself at checkout when the order is more than Available
                }
                val pay = sum.optJSONObject("pay")
                val ch = pay?.optJSONArray("choices")?.let { a -> (0 until a.length()).map { a.optString(it).replaceFirstChar { x -> x.uppercase() } } } ?: emptyList()
                Text(if (pay?.optBoolean("on") == true) "Add money by card, bank transfer or USSD" + (if (ch.isNotEmpty()) " through " + ch.joinToString(", ") else "") + "." else "Online payments are being set up.", color = Color(0xFFCDEEE6), fontSize = 11.5.sp)
            }
            if (notice.isNotEmpty()) W10Card(P) { Text(notice, color = P.teal, fontSize = 13.5.sp) }
            // ---------------------------------------------------------------- four balances
            val escCount = sum.optJSONObject("escrow")?.optInt("count") ?: 0
            val payouts = sum.optJSONArray("payouts").objects()
            val moving = payouts.count { it.str("status") in listOf("review", "approved", "queued", "sending") }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                W10Tile(P, Modifier.weight(1f), "Available", m(B?.optDouble("available", 0.0) ?: 0.0), "Spend or withdraw", P.teal, false) { drawer = "" }
                W10Tile(P, Modifier.weight(1f), "Held in Escrow", m(B?.optDouble("held", 0.0) ?: 0.0), "$escCount active hold" + (if (escCount == 1) "" else "s") + " · open →", Gold2, false) { openEscrow() }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                W10Tile(P, Modifier.weight(1f), "On the Way", m(B?.optDouble("on_the_way", 0.0) ?: 0.0), "$moving bank payout" + (if (moving == 1) "" else "s") + " pending", Color(0xFF3B82F6), drawer == "way") { drawer = if (drawer == "way") "" else "way" }
                W10Tile(P, Modifier.weight(1f), "Total Withdrawn", m(B?.optDouble("withdrawn", 0.0) ?: 0.0), "To your bank so far", Color(0xFF94A3B8), false) { filter = "withdrawals" }
            }
            if (drawer == "way") W10Card(P) {
                Row { Text("On the way to your bank", fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.weight(1f)); Text(m(B?.optDouble("on_the_way", 0.0) ?: 0.0), fontWeight = FontWeight.ExtraBold, color = P.ink, style = Tnum) }
                if (payouts.isEmpty()) Text("No withdrawals in progress.", color = P.muted, fontSize = 13.sp)
                payouts.forEach { p ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (p.optBoolean("failed")) P.badBg else P.soft).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(m(p.optDouble("amount", 0.0)), color = P.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, style = Tnum)
                        Text(p.str("bank") + " · " + p.str("reference"), color = P.muted, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            p.optJSONArray("steps").objects().forEach { st ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(9.dp)).background(if (st.optBoolean("done")) P.teal else if (st.optBoolean("now")) Gold2 else P.line))
                                    Text(st.str("label"), fontSize = 11.sp, color = if (st.optBoolean("done") || st.optBoolean("now")) P.ink else P.muted, fontWeight = if (st.optBoolean("now")) FontWeight.ExtraBold else FontWeight.Normal)
                                }
                            }
                        }
                        if (p.str("note").isNotEmpty()) Text(p.str("note"), color = P.muted, fontSize = 12.sp)
                    }
                }
            }
            // ---------------------------------------------------------------- earnings (v3.25.0: cleared earnings are credited automatically; zero rows collapse)
            val E = sum.optJSONObject("earnings")
            W10Card(P) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rewards & Earnings", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink, modifier = Modifier.weight(1f))
                    Text("This month " + m(E?.optDouble("month", 0.0) ?: 0.0), color = P.muted, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(P.soft).padding(horizontal = 10.dp, vertical = 4.dp))
                }
                val auto = sum.optBoolean("auto_earnings", false)
                val ready = sum.optDouble("ready_total", 0.0)
                if (auto) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.CheckCircle, null, Modifier.size(15.dp), tint = P.ok)
                    Text("Cleared earnings are added to your Available balance automatically.", color = P.muted, fontSize = 12.5.sp)
                }
                if (!auto && ready > 0) Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.soft).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ready to move", color = P.muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(m(ready), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = P.ink, style = Tnum)
                        Text(sum.optJSONArray("ready").objects().joinToString(" · ") { it.str("label") }, color = P.muted, fontSize = 11.5.sp)
                    }
                    Button({ claiming = true; scope.launch { online { repo.session.fresh("POST", "/wallet/earnings/claim", JSONObject()) }.onSuccess { notice = it.str("message"); load(); loadRows(false) }.onFailure { notice = friendly(it) }; claiming = false } },
                        enabled = !claiming, shape = RoundedCornerShape(99.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold2, contentColor = Color(0xFF2B1D00))) { Text("Move to Available", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                }
                // only what is still inside a check window is held, each with its release date
                E?.optJSONArray("holding").objects().forEach { h ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.waitBg).padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(h.str("label"), color = P.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(h.str("why"), color = P.wait, fontSize = 11.5.sp) }
                        Text(m(h.optDouble("amount", 0.0)), color = P.ink, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, style = Tnum)
                    }
                }
                val parts = E?.optJSONArray("parts").objects().filter { it.optDouble("total", 0.0) > 0.0 }
                if (E?.optBoolean("zero") == true || parts.isEmpty()) Text("No earnings yet. Commissions, Quick Earn, referral rewards and service income will show here.", color = P.muted, fontSize = 13.sp)
                else {
                    Text("Earned into this wallet: " + m(E?.optDouble("total", 0.0) ?: 0.0), fontSize = 13.sp, color = P.muted, style = Tnum)
                    val mx = (parts.maxOfOrNull { it.optDouble("total", 0.0) } ?: 0.0).coerceAtLeast(1.0)
                    parts.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(p.str("label"), color = P.ink, fontSize = 13.sp, modifier = Modifier.width(118.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(9.dp)).background(P.soft)) {
                                Box(Modifier.fillMaxWidth((p.optDouble("total", 0.0) / mx).toFloat().coerceIn(0f, 1f)).height(8.dp).clip(RoundedCornerShape(9.dp)).background(Brush.horizontalGradient(listOf(P.teal, Gold2))))
                            }
                            Text(m(p.optDouble("total", 0.0)), color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = Tnum)
                        }
                    }
                }
                TextButton({ openReferral() }) { Text("Referral rewards →", color = P.teal) }
            }
            // ---------------------------------------------------------------- Rent Vault
            val V = sum.optJSONObject("vault")
            W10Card(P) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rent Vault", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink, modifier = Modifier.weight(1f))
                    if (V?.optJSONArray("goals").objects().isNotEmpty() || V?.optJSONObject("loan")?.optJSONObject("next") != null) Text("Top up", color = P.teal, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 12.dp).clickable { vaultOpen = true })
                    Text("Rent Savings ›", color = P.teal, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { openSavings() })
                }
                val goals = V?.optJSONArray("goals").objects()
                if (goals.isEmpty()) Text("Save towards your next rent a little at a time, and get it paid on the due date.", color = P.muted, fontSize = 13.sp)
                goals.forEach { g ->
                    Column(Modifier.fillMaxWidth().clickable { openSavings() }.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row { Text(g.str("title"), color = P.ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Text("${g.optInt("pct")}%", color = P.teal, fontWeight = FontWeight.ExtraBold) }
                        Text(m(g.optDouble("saved", 0.0)) + " of " + m(g.optDouble("target", 0.0)) + (if (g.str("due").isNotEmpty()) " · due " + g.str("due") else ""), color = P.muted, fontSize = 12.sp, style = Tnum)
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)).background(P.soft)) {
                            Box(Modifier.fillMaxWidth(g.optInt("pct") / 100f).height(8.dp).clip(RoundedCornerShape(9.dp)).background(Brush.horizontalGradient(listOf(P.teal, Gold1))))
                        }
                    }
                }
                val loan = V?.optJSONObject("loan")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.soft).clickable { openWeb("Rent Loan", V?.str("loanUrl")?.ifEmpty { "/account/rent-loan" } ?: "/account/rent-loan") }.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (loan != null) "Rent Loan · " + loan.str("status").replace("_", " ") else "Rent Loan", color = P.ink, fontWeight = FontWeight.Bold)
                        Text(if (loan != null) "Balance " + m((loan.optDouble("total", 0.0) - loan.optDouble("paid", 0.0)).coerceAtLeast(0.0)) + " · repaid " + m(loan.optDouble("paid", 0.0)) + (loan.optJSONObject("next")?.let { " · next " + it.str("due_date") } ?: "")
                             else "Spread your rent into monthly payments.", color = P.muted, fontSize = 12.sp)
                    }
                    Text(if (loan != null) "Open ›" else "Check ›", color = P.teal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
            // ---------------------------------------------------------------- ledger
            W10Card(P) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Transactions", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink, modifier = Modifier.weight(1f))
                    Text("Statements ›", color = P.teal, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { openWeb("Statements", "/account/wallet/statements") })
                }
                OutlinedTextField(query, { query = it.take(60) }, Modifier.fillMaxWidth(), placeholder = { Text("Search reference, amount or description") }, singleLine = true)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to "All", "deposits" to "Deposits", "withdrawals" to "Withdrawals", "escrow" to "Escrow Entries", "earnings" to "Earnings", "rent" to "Rent").forEach { (k, l) ->
                        val on = filter == k
                        Text(l, color = if (on) Color.White else P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) P.teal else P.card).border(1.5.dp, if (on) P.teal else P.line, RoundedCornerShape(99.dp)).clickable { filter = k }.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
                if (rows.isEmpty()) Text(if (query.isNotEmpty()) "Nothing matches “$query”." else "Nothing here yet.", color = P.muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp))
                rows.forEach { t -> W10Row(P, t, hidden, { receiptRef = t.str("ref") }, { openWeb("Bank accounts", "/account/wallet/banks") },
                    { amt, bank -> if (t.str("type") == "withdrawal") { retryAmount = amt; retryBank = bank; withdrawing = true } else adding = true }) }
                if (page < pages) TextButton({ loadRows(true) }, Modifier.fillMaxWidth()) { Text("Show more", color = P.teal) }
            }
            // ---------------------------------------------------------------- security
            val pin = sum.optJSONObject("pin")
            val pinSet = pin?.optBoolean("set") == true
            val bioOn = w10Prefs(ctx).getString("pin_enc", null) != null
            W10Card(P) {
                Text("Security", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(P.soft), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Key, null, tint = P.teal) }
                    Column(Modifier.weight(1f)) {
                        Text("Wallet PIN", fontWeight = FontWeight.Bold, color = P.ink)
                        Text(if (pinSet) "Set. Every withdrawal needs it." + (if (bioOn) " Fingerprint is on for this phone." else "") else "Not set yet. You need it to withdraw.", color = P.muted, fontSize = 12.5.sp)
                    }
                    TextButton({ pinOpen = true }) { Text(if (pinSet) "Change" else "Set PIN", color = P.teal, fontWeight = FontWeight.Bold) }
                }
                if (bioOn) TextButton({ w10Prefs(ctx).edit().remove("pin_enc").apply(); notice = "Fingerprint for withdrawals is off on this phone." }) { Text("Turn off fingerprint for withdrawals", color = P.muted, fontSize = 12.5.sp) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.waitBg).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.WarningAmber, null, Modifier.size(18.dp), tint = P.wait)
                    Text("Landlordspaces staff will never ask for your PIN, a one-time code or a \"release fee\", \"activation fee\" or \"tax\" to free your money. Anyone who does is a scammer: do not pay, and report it.", color = P.wait, fontSize = 12.5.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton({ openWeb("Bank accounts", "/account/wallet/banks") }) { Text("Bank accounts", color = P.teal) }
                    TextButton({ openDeals() }) { Text("Deals & deposits", color = P.teal) }
                    TextButton({ openNotifications() }) { Text("Alerts", color = P.teal) }
                }
            }
            if (withdrawing) W10Withdraw(P, repo, sum, { msg -> withdrawing = false; retryAmount = 0.0; retryBank = 0; if (msg.isNotEmpty()) { notice = msg; drawer = "way"; load(); loadRows(false) } }, { withdrawing = false; pinOpen = true }, retryAmount, retryBank, { withdrawing = false; openWeb("Bank accounts", "/account/wallet/banks") })
        }
    }
    if (adding) AddMoneyFlow(repo, c) { msg -> adding = false; if (msg.isNotEmpty()) notice = msg; load(); loadRows(false) }
    receiptRef?.let { ref -> W10Receipt(P, repo, ref, hidden) { receiptRef = null } }
    if (vaultOpen) s?.let { sm -> W10Vault(P, repo, sm) { msg -> vaultOpen = false; if (msg.isNotEmpty()) { notice = msg; load(); loadRows(false) } } }
    if (pinOpen) W10Pin(P, repo) { msg -> pinOpen = false; if (msg.isNotEmpty()) { notice = msg; w10Prefs(ctx).edit().remove("pin_enc").apply(); load() } }
}

@Composable
internal fun W10Card(P: W10P, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(P.card).border(1.5.dp, P.line, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
}

@Composable
private fun W10Act(icon: ImageVector, label: String, gold: Boolean, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color(0x1AFFFFFF)).border(1.dp, Color(0x2EFFFFFF), RoundedCornerShape(16.dp))
        .clickable(enabled = enabled, onClickLabel = label) { onClick() }.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(38.dp).clip(CircleShape).background(if (gold) Brush.linearGradient(listOf(Gold1, Gold2)) else Brush.linearGradient(listOf(Color(0x29FFFFFF), Color(0x29FFFFFF)))), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(19.dp), tint = if (gold) Color(0xFF2B1D00) else Color.White)
        }
        Text(label, color = Color.White.copy(alpha = if (enabled) 1f else 0.45f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun W10Tile(P: W10P, modifier: Modifier, label: String, value: String, sub: String, dot: Color, on: Boolean, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(P.card).border(1.5.dp, if (on) P.teal else P.line, RoundedCornerShape(18.dp)).clickable(onClickLabel = label) { onClick() }.padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = P.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1)
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        }
        Text(value, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = P.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun W10Badge(P: W10P, text: String, tone: String) {
    val (fg, bg) = when (tone) { "ok" -> P.ok to P.okBg; "bad" -> P.bad to P.badBg; "act" -> P.act to P.actBg; "mut" -> P.muted to P.soft; else -> P.wait to P.waitBg }
    Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))
}

private val W10St = mapOf("successful" to "Successful", "failed" to "Failed", "failed_returned" to "Failed · returned", "reversed" to "Reversed", "cancelled" to "Cancelled",
    "under_review" to "Under review", "pending" to "Pending", "processing" to "Processing", "initiated" to "Started")
private fun w10Tone(st: String) = when (st) { "successful" -> "ok"; "failed", "failed_returned", "reversed" -> "bad"; "cancelled", "initiated" -> "mut"; else -> "wait" }
private fun w10Glyph(type: String) = when (type) { "deposit" -> "+"; "withdrawal" -> "↑"; "earnings" -> "★"; "escrow_refund" -> "↺"; "escrow_lock" -> "⊝"; "escrow_release" -> "→"; "rent" -> "⌂"; "adjustment" -> "±"; else -> "•" }
private fun w10Signed(a: Double, cur: String) = (if (a > 0) "+" else if (a < 0) "−" else "") + money2(kotlin.math.abs(a), cur)

/** One financial entry (phase 611): type, title, signed amount, channel, reference. A release from escrow is shown but does not change Available.
 *  v3.25.0: a failed, returned or cancelled entry is void: muted, amount struck through, its real effect (0.00), the gateway's reason and
 *  the action that helps (Change bank, Retry), never in the normal credit or debit colours. */
@Composable
private fun W10Row(P: W10P, t: JSONObject, hidden: Boolean, onClick: () -> Unit, changeBank: () -> Unit = {}, retry: (Double, Int) -> Unit = { _, _ -> }) {
    val st = t.str("status"); val type = t.str("type"); val a = t.optDouble("amount", 0.0); val affects = t.optBoolean("affects_available", true)
    val o = t.optJSONObject("outcome"); val cur = t.str("currency").ifEmpty { "NGN" }
    if (o != null && o.optBoolean("void")) {
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(14.dp)).background(P.soft).clickable { onClick() }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(P.line), contentAlignment = Alignment.Center) { Text("×", color = P.muted, fontWeight = FontWeight.ExtraBold) }
                Column(Modifier.weight(1f)) {
                    Text(t.str("label") + " · " + t.str("title"), color = P.muted, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(t.str("at").take(16).replace("T", " ") + " · " + t.str("channel") + " · " + t.str("ref"), color = P.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (hidden) "••••" else w10Signed(a, cur), color = P.muted, fontWeight = FontWeight.Bold, fontSize = 14.sp, style = Tnum.copy(textDecoration = TextDecoration.LineThrough),
                        modifier = Modifier.semantics { contentDescription = "Not applied: " + w10Signed(a, cur) })
                    Text(if (o.optBoolean("returning")) o.str("impact_text") else money2Fixed(0.0, cur) + " impact", color = P.muted, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    W10Badge(P, W10St[st] ?: st, w10Tone(st))
                }
            }
            Text("Why: " + o.str("reason"), color = P.muted, fontSize = 12.5.sp)
            if (o.str("gateway").isNotEmpty()) Text("Gateway said: “" + o.str("gateway") + "”", color = P.muted, fontSize = 11.5.sp)
            val acts = o.optJSONArray("actions").objects()
            if (acts.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                acts.forEach { x ->
                    Text(x.str("label"), color = P.teal, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).border(1.5.dp, P.teal, RoundedCornerShape(99.dp))
                            .clickable(onClickLabel = x.str("label")) { if (x.str("k") == "bank") changeBank() else retry(x.optDouble("amount", 0.0), x.optInt("bank_id", 0)) }
                            .padding(horizontal = 14.dp, vertical = 9.dp))
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val good = type in listOf("deposit", "earnings", "escrow_refund")
        val lockish = type in listOf("escrow_lock", "escrow_release")
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(if (good) P.okBg else if (lockish) P.waitBg else if (type == "withdrawal") P.actBg else P.soft), contentAlignment = Alignment.Center) {
            Text(w10Glyph(type), color = if (good) P.ok else if (lockish) P.wait else if (type == "withdrawal") P.act else P.teal, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f)) {
            Text(t.str("label") + " · " + t.str("title"), color = P.ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.str("at").take(16).replace("T", " ") + " · " + t.str("channel") + " · " + t.str("ref"), color = P.muted, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(if (hidden) "••••" else w10Signed(a, cur), color = if (!affects) P.muted else if (a > 0) P.ok else P.ink, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, style = Tnum)
            if (!affects) Text("from escrow", color = P.muted, fontSize = 10.5.sp)
            if (st != "successful") W10Badge(P, W10St[st] ?: st, w10Tone(st))
        }
    }
}
/** Always two decimals (v3.25.0: "₦0.00 impact"). */
internal fun money2Fixed(v: Double, cur: String): String = try {
    val f = java.text.NumberFormat.getCurrencyInstance(Locale.US).apply { currency = java.util.Currency.getInstance(cur); minimumFractionDigits = 2; maximumFractionDigits = 2 }
    f.format(v).replace("NGN", "₦").replace("GHS", "GH₵").replace("KES", "KSh ")
} catch (e: Exception) { cur + " " + String.format(Locale.US, "%.2f", v) }

@Composable
private fun W10Receipt(P: W10P, repo: Repo, ref: String, hidden: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var r by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    LaunchedEffect(ref) { online { repo.session.fresh("GET", "/wallet/receipt/" + java.net.URLEncoder.encode(ref, "UTF-8")) }.onSuccess { r = it.optJSONObject("receipt") }.onFailure { err = friendly(it) } }
    AlertDialog(onDismissRequest = onClose, containerColor = P.card,
        confirmButton = { TextButton(onClose) { Text("Close", color = P.teal) } },
        dismissButton = { r?.let { x -> Row {
            ReceiptButton(repo, ref)
            TextButton({ val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Landlordspaces receipt $ref: " + x.str("share"))
                try { ctx.startActivity(Intent.createChooser(i, "Share receipt")) } catch (e: Exception) { /* no app to share with */ } }) { Text("Share", color = P.teal) }
        } } },
        title = { Text(r?.str("label") ?: "Receipt", color = P.ink, fontWeight = FontWeight.ExtraBold) },
        text = {
            val x = r
            if (x == null) { if (err.isNotEmpty()) Text(err, color = P.bad) else CircularProgressIndicator(color = P.teal) }
            else Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val a = x.optDouble("amount", 0.0)
                val xo = x.optJSONObject("outcome")
                Text(if (hidden) "••••" else w10Signed(a, x.str("currency").ifEmpty { "NGN" }), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = if (xo != null) P.muted else if (a > 0) P.ok else P.ink,
                    style = if (xo != null) Tnum.copy(textDecoration = TextDecoration.LineThrough) else Tnum)
                if (xo != null) Text("Effect on your wallet: " + (if (xo.optBoolean("returning")) xo.str("impact_text") else money2Fixed(0.0, x.str("currency").ifEmpty { "NGN" }) + " (nothing was taken)"), color = P.muted, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                W10Badge(P, W10St[x.str("status")] ?: x.str("status"), w10Tone(x.str("status")))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Reference ID", color = P.muted, fontSize = 13.sp, modifier = Modifier.width(100.dp)); Text(x.str("ref"), color = P.ink, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    TextButton({ (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("Reference", x.str("ref"))) }) { Text("Copy", color = P.teal, fontSize = 12.sp) }
                }
                listOf("Description" to x.str("title"), "Date" to x.str("at").take(16).replace("T", " "), "Channel" to x.str("channel"), "Linked to" to x.str("source"),
                    "Why" to x.str("failure"), "Gateway said" to (x.optJSONObject("outcome")?.str("gateway") ?: ""), "Status" to x.str("status_text")).filter { it.second.isNotEmpty() }.forEach { (k, v) ->
                    Row { Text(k, color = P.muted, fontSize = 13.sp, modifier = Modifier.width(100.dp)); Text(v, color = P.ink, fontSize = 13.sp) }
                }
                if (x.str("note").isNotEmpty()) Text(x.str("note"), color = P.muted, fontSize = 12.sp)
                val tl = x.optJSONArray("timeline").objects()
                if (tl.isNotEmpty()) {
                    Text("Status history", fontWeight = FontWeight.Bold, color = P.ink)
                    tl.forEach { e -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(P.teal))
                        Column { Text(W10St[e.str("status")] ?: e.str("label"), color = P.ink, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(e.str("at").take(16).replace("T", " "), color = P.muted, fontSize = 11.5.sp) }
                    } }
                }
                Text("Save the PDF to print it. Anyone you share it with can check it is genuine; it never shows your balance or full account number.", color = P.muted, fontSize = 11.5.sp)
            }
        })
}

@Composable
private fun W10Vault(P: W10P, repo: Repo, sum: JSONObject, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val c = sum.str("currency").ifEmpty { "NGN" }
    val V = sum.optJSONObject("vault"); val goals = V?.optJSONArray("goals").objects(); val loan = V?.optJSONObject("loan"); val next = loan?.optJSONObject("next")
    var to by remember { mutableStateOf(goals.firstOrNull()?.let { "goal:" + it.optInt("id") } ?: (loan?.let { "loan:" + it.optInt("id") } ?: "")) }
    var amount by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { onDone("") }, containerColor = P.card,
        title = { Text("Top up Rent Vault", color = P.ink, fontWeight = FontWeight.ExtraBold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Move money from your Available balance.", color = P.muted, fontSize = 13.sp)
            goals.forEach { g -> Row(Modifier.fillMaxWidth().clickable { to = "goal:" + g.optInt("id") }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(to == "goal:" + g.optInt("id"), { to = "goal:" + g.optInt("id") }); Column { Text(g.str("title"), color = P.ink, fontWeight = FontWeight.Bold); Text(money2((g.optDouble("target", 0.0) - g.optDouble("saved", 0.0)).coerceAtLeast(0.0), c) + " to go", color = P.muted, fontSize = 12.sp) } } }
            if (loan != null && next != null) Row(Modifier.fillMaxWidth().clickable { to = "loan:" + loan.optInt("id") }, verticalAlignment = Alignment.CenterVertically) {
                RadioButton(to.startsWith("loan:"), { to = "loan:" + loan.optInt("id") }); Column { Text("Rent Loan payment", color = P.ink, fontWeight = FontWeight.Bold); Text(money2(next.optDouble("amount", 0.0), c) + " due " + next.str("due_date"), color = P.muted, fontSize = 12.sp) } }
            if (to.startsWith("goal:")) OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } }, label = { Text("Amount ($c)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (msg.isNotEmpty()) Text(msg, color = P.bad, fontSize = 13.sp)
        } },
        confirmButton = { TextButton({
            busy = true
            val body = if (to.startsWith("loan:")) JSONObject().put("loan_id", to.removePrefix("loan:").toInt()) else JSONObject().put("goal_id", to.removePrefix("goal:").toIntOrNull() ?: 0).put("amount", amount.toDoubleOrNull() ?: 0.0)
            scope.launch { online { repo.session.fresh("POST", "/wallet/rent-vault", body) }.onSuccess { onDone(it.str("message").ifEmpty { "Done." }) }.onFailure { msg = friendly(it) }; busy = false }
        }, enabled = !busy && to.isNotEmpty()) { Text("Move money", color = P.teal, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ onDone("") }) { Text("Cancel", color = P.muted) } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun W10Withdraw(P: W10P, repo: Repo, sum: JSONObject, onDone: (String) -> Unit, setPin: () -> Unit, startAmount: Double = 0.0, startBank: Int = 0, changeBank: () -> Unit = {}) {
    // v3.30.7: the same calm sheet as the website, from the same server data (/wallet/withdraw/sheet and /summary): balance, accounts with
    // ONE status line each, one channel notice, amount with 25% / 50% / All, a live summary (fee, you receive, arrival), a full-width PIN.
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = sum.str("currency").ifEmpty { "NGN" }
    var sh by remember { mutableStateOf<JSONObject?>(null) }
    var loadErr by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/wallet/withdraw/sheet?currency=$c") }.onSuccess { sh = it }.onFailure { loadErr = friendly(it) } }
    val accounts = sh?.optJSONArray("accounts").objects()
    val pinObj = sh?.optJSONObject("pin") ?: sum.optJSONObject("pin")
    val pinSet = pinObj?.optBoolean("set") == true
    val pinNeeded = pinObj?.optBoolean("required", true) != false
    val avail = sh?.optDouble("available", 0.0) ?: (sum.optJSONObject("balances")?.optDouble("available", 0.0) ?: 0.0)
    var bankId by remember { mutableIntStateOf(0) }
    LaunchedEffect(sh) { if (bankId == 0 && accounts.isNotEmpty()) bankId = accounts.firstOrNull { it.optInt("id") == startBank }?.optInt("id") ?: (accounts.firstOrNull { it.optBoolean("is_default") } ?: accounts.first()).optInt("id") }
    var amount by remember { mutableStateOf(if (startAmount > 0) (if (startAmount % 1.0 == 0.0) startAmount.toLong().toString() else startAmount.toString()) else "") }
    var pfBad by remember { mutableStateOf(setOf<Int>()) }      // accounts the bank says cannot receive money right now
    var pfName by remember { mutableStateOf(setOf<Int>()) }     // accounts whose name differs at the bank
    var asking by remember { mutableStateOf(false) }
    var summ by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var keep by remember { mutableStateOf(false) }
    val key = remember { "w" + UUID.randomUUID().toString().replace("-", "") }
    val stored = w10Prefs(ctx).getString("pin_enc", null)
    val bioReady = stored != null && Bio.available(ctx)
    val amt = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    LaunchedEffect(amt, bankId) {
        summ = null
        if (amt <= 0 || bankId == 0) return@LaunchedEffect
        delay(300)
        online { repo.session.fresh("POST", "/wallet/withdraw/summary", JSONObject().put("amount", amt).put("bank_id", bankId).put("currency", c).put("pin_ok", true)) }
            .onSuccess { summ = it }.onFailure { e -> summ = JSONObject().put("can", false).put("button", friendly(e)) }
    }
    LaunchedEffect(bankId) {
        if (bankId == 0) return@LaunchedEffect
        val id = bankId
        online { repo.session.fresh("POST", "/wallet/withdraw/check", JSONObject().put("bank_id", id)) }.onSuccess { r ->
            if (!r.optBoolean("valid", true)) pfBad = pfBad + id
            else if ((r.optJSONArray("warnings")?.length() ?: 0) > 0) pfName = pfName + id
        }
    }
    fun send(p: String) {
        busy = true; msg = ""
        scope.launch {
            online { repo.session.fresh("POST", "/wallet/withdraw", JSONObject().put("amount", amt).put("currency", c).put("bank_id", bankId).put("pin", p).put("idempotency_key", key)) }
                .onSuccess { r ->
                    if (keep && !bioReady && Bio.available(ctx)) SecureStore.encrypt(p)?.let { e -> w10Prefs(ctx).edit().putString("pin_enc", e).apply() }
                    onDone(r.str("message").ifEmpty { "Withdrawal requested." })
                }
                .onFailure { e -> msg = friendly(e); if (e is ApiError && e.code == "wallet_pin" && stored != null) w10Prefs(ctx).edit().remove("pin_enc").apply() }
            busy = false
        }
    }
    // v3.30.14: the PIN is asked for in the shared glass dialog once the amount is right; a wrong PIN is shown there
    if (asking) {
        val b = accounts.firstOrNull { it.optInt("id") == bankId }; val line = money2(amt, c) + " to " + (b?.str("bank") ?: "") + " " + (b?.str("account") ?: "") + "."
        if (pinNeeded) GlassPin("Enter your Wallet PIN", line, "Withdraw " + money2(amt, c), busy, msg, { asking = false; msg = "" }, extra = if (!bioReady && Bio.available(ctx)) ({
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Switch(keep, { keep = it }, colors = SwitchDefaults.colors(checkedTrackColor = P.teal)); Spacer(Modifier.width(8.dp)); Text("Use fingerprint next time", color = LocalGc.current.ink, fontSize = 13.sp)
            }
        }) else null) { send(it) }
        else GlassAction("Withdraw " + money2(amt, c) + "?", line, "Withdraw", { send("") }, { asking = false; msg = "" }, icon = Gi.Payments, busy = busy, error = msg)
    }
    ModalBottomSheet(onDismissRequest = { onDone("") }, containerColor = P.card, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 1. header + available
            Column {
                Text("Withdraw to your bank", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = P.ink)
                Text(buildString { append("Available: "); append(money2(avail, c)) }, color = P.muted, fontSize = 14.sp, style = Tnum)
            }
            if (loadErr.isNotEmpty()) Text(loadErr, color = P.bad, fontSize = 13.sp)
            sh?.optJSONObject("notice")?.let { n -> Text(n.str("text"), color = P.wait, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.waitBg).padding(10.dp)) }
            // 2. accounts, one status line each
            if (sh != null && accounts.isEmpty()) Text("Add a bank account in your own name to withdraw.", color = P.muted)
            accounts.forEach { a ->
                val id = a.optInt("id"); val on = id == bankId
                val mono = a.optJSONObject("mono")
                val status = if (id in pfBad) "Cannot receive money right now · change account" else if (id in pfName) "Name differs at the bank · 1-day review" else a.str("status")
                val tone = if (id in pfBad) "bad" else if (id in pfName) "wait" else a.str("tone")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (on) P.teal else P.line, RoundedCornerShape(14.dp)).clickable { bankId = id }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RadioButton(on, { bankId = id })
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(runCatching { Color(android.graphics.Color.parseColor(mono?.str("color") ?: "#0f766e")) }.getOrDefault(P.teal)), contentAlignment = Alignment.Center) {
                        Text(mono?.str("text")?.ifEmpty { null } ?: a.str("bank").take(2).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(a.str("bank"), color = P.ink, fontWeight = FontWeight.Bold)
                        Text(a.str("account") + " · " + a.str("holder"), color = P.muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(status, color = when (tone) { "ok" -> P.ok; "bad" -> P.bad; else -> P.wait }, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Text("+ Add another bank", color = P.teal, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.clickable { changeBank() }.padding(vertical = 2.dp))
            // 3. amount + live summary
            OutlinedTextField(amount, { amount = it.filter { ch -> ch.isDigit() || ch == '.' } }, Modifier.fillMaxWidth(), label = { Text("Amount ($c)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, textStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFeatureSettings = "tnum", color = P.ink))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50, 100).forEach { pc -> Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(10.dp)).background(P.soft).clickable { amount = String.format(java.util.Locale.US, "%.2f", Math.floor(avail * pc / 100.0 * 100) / 100) }, contentAlignment = Alignment.Center) {
                    Text(if (pc == 100) "All" else "$pc%", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold) } }
            }
            val sel = accounts.firstOrNull { it.optInt("id") == bankId }
            val sm = summ
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.soft).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val fee = sm?.optDouble("fee", 0.0) ?: 0.0
                (if (fee > 0) listOf("Fee" to money2(fee, c)) else emptyList<Pair<String, String>>()).plus(listOf(
                    "You receive" to (if (sm?.optBoolean("can") == true) money2(sm.optDouble("receive", 0.0), c) else "—"),
                    "Arrival" to (sm?.str("arrival")?.ifEmpty { null } ?: if (sel?.str("payoutSpeed") == "manual_review") "Up to 1 working day · Security check" else "Minutes · Instant"))).forEach { (k, v) ->
                    Row { Text(k, color = P.muted, fontSize = 13.sp, modifier = Modifier.weight(1f)); Text(v, color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, style = Tnum) }
                }
            }
            val lim = sm?.optJSONObject("limits") ?: sh?.optJSONObject("limits")
            val max = lim?.optDouble("max", 0.0) ?: 0.0; val used = lim?.optDouble("used", 0.0) ?: 0.0
            if (max > 0) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(9.dp)).background(P.soft)) {
                    val x = (used / max).toFloat().coerceIn(0f, 1f); val y = ((used + amt) / max).toFloat().coerceIn(0f, 1f) - x
                    if (x > 0f) Box(Modifier.weight(x).height(6.dp).background(P.teal))
                    if (y > 0f) Box(Modifier.weight(y).height(6.dp).background(if (used + amt > max) P.bad else Gold1))
                    if (1f - x - y > 0.001f) Spacer(Modifier.weight(1f - x - y))
                }
                Text(money2(used, c) + " / " + money2(max, c) + " used today", color = P.muted, fontSize = 12.sp, style = Tnum)
            }
            sel?.str("helper")?.takeIf { it.isNotEmpty() }?.let { Text(it, color = P.muted, fontSize = 12.sp) }
            // 4. full-width PIN, fingerprint, one anti-scam note
            if (pinNeeded && !pinSet) {
                Text("Set your 4-digit Wallet PIN first. You need it for every withdrawal.", color = P.wait, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.waitBg).padding(10.dp))
                TextButton(setPin) { Text("Set PIN", color = P.teal, fontWeight = FontWeight.Bold) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Outlined.Shield, null, Modifier.size(15.dp), tint = P.muted)
                Text(sh?.str("scam")?.ifEmpty { null } ?: "Never share your PIN or OTP.", color = P.muted, fontSize = 12.sp)
            }
            if (msg.isNotEmpty()) Text(msg, color = P.bad, fontSize = 13.sp)
            // 5. the button says what is missing, or the exact amount
            val bad = bankId in pfBad
            val ready = sm?.optBoolean("can") == true && !busy && !bad && sh?.optBoolean("frozen") != true
            val label = when {
                sel == null -> "Choose an account"
                bad -> "Choose another account"
                pinNeeded && !pinSet -> "Set your Wallet PIN first"
                amt <= 0 -> "Enter amount"
                sm != null && !sm.optBoolean("can") -> sm.str("button").ifEmpty { "Check the amount" }
                else -> sm?.str("button")?.ifEmpty { null } ?: ("Withdraw " + money2(amt, c))
            }
            if (bioReady && pinNeeded) Button({
                Bio.prompt(ctx, "Confirm withdrawal", money2(amt, c), "Use PIN", { SecureStore.decrypt(stored ?: "")?.let { send(it) } ?: run { asking = true } }, { _, e -> if (e.isNotEmpty()) msg = e })
            }, Modifier.fillMaxWidth().height(52.dp), enabled = ready, shape = RoundedCornerShape(10.dp), colors = ButtonDefaults.buttonColors(containerColor = P.teal)) {
                Icon(Icons.Outlined.Fingerprint, null); Spacer(Modifier.width(8.dp)); Text("Use fingerprint", fontWeight = FontWeight.Bold)
            }
            Button({ msg = ""; asking = true }, Modifier.fillMaxWidth().height(52.dp), enabled = ready && (!pinNeeded || pinSet), shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = P.teal, contentColor = Color.White)) {
                if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp) else Text(label, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun W10Box(bg: Color, fg: Color, title: String, body: String) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        if (body.isNotEmpty()) Text(body, color = fg, fontSize = 13.sp)
    }
}

@Composable
private fun W10Pin(P: W10P, repo: Repo, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var sent by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var p1 by remember { mutableStateOf("") }
    var p2 by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { onDone("") }, containerColor = P.card,
        title = { Text("Wallet PIN", color = P.ink, fontWeight = FontWeight.ExtraBold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (!sent) "For your safety we first send you a one-time code." else "Enter the code and choose a 4-digit PIN that is not easy to guess.", color = P.muted, fontSize = 13.sp)
            if (sent) {
                OutlinedTextField(code, { code = it.trim().take(10) }, label = { Text("Code") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(p1, { p1 = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("New 4-digit PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                OutlinedTextField(p2, { p2 = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Repeat the PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            }
            if (msg.isNotEmpty()) Text(msg, color = if (sent && msg.startsWith("Code sent")) P.teal else P.bad, fontSize = 13.sp)
        } },
        confirmButton = { TextButton({
            busy = true
            scope.launch {
                if (!sent) online { repo.session.fresh("POST", "/wallet/pin/code", JSONObject()) }.onSuccess { r -> sent = true; msg = "Code sent" + (if (r.str("sent_to").isNotEmpty()) " to " + r.str("sent_to") else "") + "." }.onFailure { msg = friendly(it) }
                else online { repo.session.fresh("POST", "/wallet/pin", JSONObject().put("code", code).put("pin", p1).put("pin2", p2)) }.onSuccess { onDone("Wallet PIN saved.") }.onFailure { msg = friendly(it) }
                busy = false
            }
        }, enabled = !busy && (!sent || (code.isNotEmpty() && p1.length == 4 && p2.length == 4))) { Text(if (!sent) "Send me a code" else "Save PIN", color = P.teal, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ onDone("") }) { Text("Cancel", color = P.muted) } })
}
