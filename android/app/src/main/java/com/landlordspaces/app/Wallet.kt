package com.landlordspaces.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

/** Money with kobo/cents, as the ledger records it. */
fun money2(v: Double, currency: String): String {
    val sym = when (currency) { "NGN" -> "₦"; "USD" -> "$"; "GBP" -> "£"; "EUR" -> "€"; "GHS" -> "GH₵"; "KES" -> "KSh "; "ZAR" -> "R"; else -> "$currency " }
    val nf = NumberFormat.getNumberInstance(Locale.US).apply { minimumFractionDigits = 2; maximumFractionDigits = 2 }
    return sym + nf.format(v)
}

private fun statusColors(status: String): Pair<Color, Color> = when (status) {
    "successful", "completed", "paid", "released" -> Brand.SuccessSoft to Brand.Success
    "failed", "reversed", "cancelled", "declined" -> Color(0xFFFEE2E2) to Brand.Danger
    "held" -> Brand.MintSoft to Brand.PrimaryDark
    else -> Brand.WarnSoft to Brand.Warn
}

@Composable
internal fun StatusChip(text: String, status: String) {
    val (bg, fg) = statusColors(status)
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun WalletAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = enabled) { onClick() }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = if (enabled) 0.14f else 0.06f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(21.dp), tint = Color.White.copy(alpha = if (enabled) 1f else 0.5f))
        }
        Text(label, color = Color(0xFFE6F4F2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Wallet & Finance in the Glass UI: balances straight from the ledger, money in and out per month, Rent Savings and Rent Loan,
 *  the history with each step, adding money through the payment provider's own checkout, and withdrawals that can never be sent twice. */
@Composable
fun WalletScreen(repo: Repo, wide: Boolean, openWeb: (String, String) -> Unit, hinge: Hinge? = null,
                 openNotifications: () -> Unit = {}, openProfile: () -> Unit = {}, openDeals: () -> Unit = { openWeb("Deals & deposits", "/account/deals") },
                 openSavings: () -> Unit = { openWeb("Rent Finance", "/account/rent-savings") }, openListingKey: (String) -> Unit = {}, openReferral: () -> Unit = {}) {
    // v3.8.0: phones get the dark emerald wallet; tablets and unfolded foldables keep the two-pane wallet below.
    if (!wide) { DarkWallet(repo, openWeb, openNotifications, openProfile, openDeals, openSavings, openListingKey, openReferral); return }
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var monthly by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var finance by remember { mutableStateOf<JSONObject?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var filter by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var withdrawing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var openRef by rememberSaveable { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf("") }

    fun loadTx() { scope.launch { online { repo.walletTxns(1, filter) }.onSuccess { t -> rows = t.optJSONArray("rows").objects(); page = 1; pages = t.optInt("pages", 1) } } }
    fun load() {
        scope.launch {
            loading = true; error = ""
            online { repo.wallet() }
                .onSuccess { w -> data = w }
                .onFailure { e -> error = if (e is ApiError && e.status == 404) "The wallet needs the latest website update. Please try again later." else friendly(e) }
            loading = false
        }
        loadTx()
        scope.launch { online { repo.session.fresh("GET", "/wallet/monthly") }.onSuccess { monthly = it.optJSONArray("months").objects() } }
        scope.launch { online { repo.session.fresh("GET", "/rent-finance") }.onSuccess { finance = it } }
    }
    fun more() { scope.launch { online { repo.walletTxns(page + 1, filter) }.onSuccess { t -> rows = rows + t.optJSONArray("rows").objects(); page += 1; pages = t.optInt("pages", pages) } } }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(filter) { loadTx() }

    val bal = data?.optJSONArray("balances").objects().let { l -> l.firstOrNull { it.str("currency") == "NGN" } ?: l.firstOrNull() }
    val cur = bal?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
    val frozen = data?.optBoolean("frozen") == true; val idNeed = data?.optJSONObject("id_rule")?.optBoolean("need") == true
    LaunchedEffect(Refresh6.tick) { if (data != null) load() }
    val banks = data?.optJSONArray("banks").objects()
    val open = data?.optJSONArray("open_withdrawals").objects()
    // A withdrawal on its way: look again every 5 seconds (for up to 5 minutes) so "Paid" shows as soon as the bank confirms.
    val moving = open.any { it.str("status") in listOf("queued", "approved", "sending") }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        repeat(60) {
            delay(5000)
            online { repo.wallet() }.onSuccess { w -> data = w }
            if (data?.optJSONArray("open_withdrawals").objects().none { it.str("status") in listOf("queued", "approved", "sending") }) { loadTx(); return@LaunchedEffect }
        }
    }

    val card: @Composable () -> Unit = {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Glass.E2, Glass.E1)))
            .border(1.dp, Color(0x595EEAD4), RoundedCornerShape(20.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text("Available balance", color = Color(0xFFB9DCD6), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (hidden) "••••••" else money2(bal?.optDouble("available", 0.0) ?: 0.0, cur), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                }
                IconButton({ hidden = !hidden }) { Icon(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (hidden) "Show balance" else "Hide balance", tint = Color.White) }
            }
            Row {
                WalletAction(Icons.Outlined.Add, "Add money", Modifier.weight(1f), enabled = !frozen) { if (idNeed) Nav621.open(WalletIdRoute) else adding = true }
                WalletAction(Icons.Outlined.ArrowUpward, "Withdraw", Modifier.weight(1f), enabled = !frozen) { if (idNeed) Nav621.open(WalletIdRoute) else if (banks.isEmpty()) openWeb("Bank accounts", "/account/wallet/withdraw") else withdrawing = true }
                WalletAction(Icons.Outlined.Description, "Statement", Modifier.weight(1f)) { openWeb("Statements", "/account/wallet/statements") }
                WalletAction(Icons.Outlined.AccountBalance, "Banks", Modifier.weight(1f)) { openWeb("Bank accounts", "/account/wallet/withdraw") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = Color(0xFFB9DCD6))
                Text(if (frozen) "Your wallet is paused while our team checks your account." else "Read live from the Landlordspaces ledger", color = Color(0xFFB9DCD6), fontSize = 11.5.sp)
            }
        }
    }
    val small: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SolidPanel(Modifier.weight(1f), 12.dp) {
                Text("Held in Deal Guard", fontSize = 11.5.sp, color = Brand.Muted)
                Text(if (hidden) "••••" else money2(bal?.optDouble("held", 0.0) ?: 0.0, cur), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            }
            SolidPanel(Modifier.weight(1f), 12.dp) {
                Text("Withdrawals in progress", fontSize = 11.5.sp, color = Brand.Muted)
                Text(if (hidden) "••••" else money2(bal?.optDouble("pending", 0.0) ?: 0.0, cur), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            }
        }
    }
    val notes: @Composable () -> Unit = {
        WalletIdCard(data?.optJSONObject("id_rule")) // v3.32.0
        if (notice.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) }
        open.forEach { p ->
            SolidPanel(Modifier.fillMaxWidth(), 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Withdrawal to " + p.str("bank"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = Brand.Ink)
                        Text("Ref " + p.str("reference"), fontSize = 12.sp, color = Brand.Muted)
                        if (p.str("review_reason").isNotEmpty()) Text(p.str("review_reason"), fontSize = 12.sp, color = Brand.Warn)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money2(p.optDouble("amount", 0.0), p.str("currency")), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink)
                        StatusChip(p.str("status_text").ifEmpty { if (p.str("status") == "review") "Being checked" else "Processing" }, "processing")
                    }
                }
            }
        }
    }
    val chart: @Composable () -> Unit = {
        if (monthly.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Money in and out", fontWeight = FontWeight.ExtraBold, fontSize = 14.5.sp, color = Brand.Ink, modifier = Modifier.weight(1f))
                Text("From the ledger", fontSize = 11.sp, color = Brand.Muted)
            }
            val top = monthly.maxOf { maxOf(it.optDouble("money_in", 0.0), it.optDouble("money_out", 0.0)) }.coerceAtLeast(1.0)
            Row(Modifier.fillMaxWidth().height(120.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                monthly.forEach { m ->
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Box(Modifier.width(9.dp).fillMaxHeight((m.optDouble("money_in", 0.0) / top).toFloat().coerceIn(0.02f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(Brand.Primary))
                            Box(Modifier.width(9.dp).fillMaxHeight((m.optDouble("money_out", 0.0) / top).toFloat().coerceIn(0.02f, 1f)).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(Brand.Gold))
                        }
                        val mm = m.str("month")
                        val names = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                        Text(mm.takeLast(2).toIntOrNull()?.let { names.getOrNull(it - 1) } ?: mm, fontSize = 10.5.sp, color = Brand.Muted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Brand.Primary)); Text("Money in", fontSize = 11.5.sp, color = Brand.Muted)
                Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(Brand.Gold)); Text("Money out", fontSize = 11.5.sp, color = Brand.Muted)
            }
        }
    }
    val financeCards: @Composable () -> Unit = {
        val f = finance
        if (f != null) {
            f.optJSONArray("goals").objects().firstOrNull { it.str("status") == "saving" || it.str("status") == "ready" }?.let { g ->
                val target = g.optDouble("target", 0.0); val saved = g.optDouble("saved", 0.0)
                SolidPanel(Modifier.fillMaxWidth().clickable { openWeb("Rent Savings", "/account/rent-savings") }, 12.dp) {
                    Text("Rent Savings · " + g.str("title"), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink)
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Brand.MintSoft)) {
                        Box(Modifier.fillMaxWidth(if (target > 0) (saved / target).toFloat().coerceIn(0f, 1f) else 0f).fillMaxHeight().background(Brand.Primary))
                    }
                    Text(money2(saved, g.str("currency")) + " of " + money2(target, g.str("currency")), fontSize = 12.sp, color = Brand.Muted)
                }
            }
            f.optJSONArray("loans").objects().firstOrNull { it.str("status") == "active" || it.str("status") == "approved" }?.let { l ->
                val inst = l.optJSONArray("installments").objects()
                val paid = inst.count { it.str("status") == "paid" }
                val next = inst.firstOrNull { it.str("status") != "paid" }
                SolidPanel(Modifier.fillMaxWidth().clickable { openWeb("Rent Loan", "/account/rent-loan") }, 12.dp) {
                    Text("Rent Loan · " + l.str("status_text"), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink)
                    Text("$paid of ${inst.size} instalments paid" + (next?.let { " · next " + money2(it.optDouble("amount", 0.0), l.str("currency")) + " on " + it.str("due") } ?: ""), fontSize = 12.sp, color = Brand.Muted)
                }
            }
        }
    }
    val txPanel: @Composable (Modifier) -> Unit = { m ->
        Column(m.solid()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf("" to "All", "deposit" to "Money in", "withdrawal" to "Withdrawals", "payment" to "Payments").forEach { (k, t) ->
                    val on = filter == k
                    Text(t, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, color = if (on) Brand.PrimaryDark else Brand.Muted,
                        modifier = Modifier.clickable { filter = k }.padding(vertical = 12.dp))
                }
            }
            LazyColumn(Modifier.weight(1f).padding(horizontal = 14.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
                if (rows.isEmpty()) item { Text("No transactions yet. Money in and out of your wallet will show here.", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(vertical = 16.dp)) }
                items(rows, key = { it.str("ref") }) { t -> TxRow(t) { openRef = t.str("ref") } }
                if (page < pages) item { TextButton({ more() }, Modifier.fillMaxWidth()) { Text("Show more", color = Brand.Primary, fontWeight = FontWeight.SemiBold) } }
            }
        }
    }

    Box(Modifier.fillMaxSize().glassBackground()) {
        if (loading && data == null) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) }
        else if (data == null) Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            GlassPanel(Modifier.fillMaxWidth()) { Text(error.ifEmpty { "The wallet could not be loaded." }, color = Glass.Text); PrimaryButton("Try again", { load() }) }
        } else if (idNeed) Column(Modifier.fillMaxSize().statusBarsPadding().padding(24.dp).widthIn(max = 640.dp)) { Text("Wallet & Finance", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text, modifier = Modifier.padding(bottom = 16.dp)); WalletIdCard(data?.optJSONObject("id_rule")) } // v3.34.0: the wallet opens after the BVN
        else if (!wide) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(Modifier.statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Wallet & Finance", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text, modifier = Modifier.weight(1f))
                        GlassIconButton(Icons.Outlined.Refresh, "Refresh", { load() })
                    }
                }
                item { card() }
                item { small() }
                item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { notes(); financeCards(); chart() } }
                item { GlassSectionHead("Transactions") }
                item { txPanel(Modifier.fillMaxWidth().height(520.dp)) }
            }
        } else {
            TwoPane(hinge, 0.48f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
                start = {
                    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item { Text("Wallet & Finance", fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, color = Glass.Text) }
                        item { card() }
                        item { small() }
                        item { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { notes(); financeCards(); chart() } }
                    }
                },
                end = { txPanel(Modifier.fillMaxSize()) },
            )
        }
    }

    if (withdrawing && data != null) WithdrawDialog(repo, cur, bal?.optDouble("available", 0.0) ?: 0.0, data?.optDouble("min_withdrawal", 0.0) ?: 0.0, banks,
        onClose = { msg -> withdrawing = false; if (msg.isNotEmpty()) { notice = msg; load() } })
    if (adding) AddMoneyFlow(repo, cur) { msg -> adding = false; if (msg.isNotEmpty()) { notice = msg; load() } }
    openRef?.let { ref -> TxDialog(repo, ref) { openRef = null } }
}

/** Add money: amount here, then the payment provider's own secure checkout inside the app, then the server asks the provider whether it was paid.
 *  The app never says the money arrived unless the server confirms it. */
@Composable
internal fun AddMoneyFlow(repo: Repo, currency: String, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var amount by remember { mutableStateOf("") }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var checkout by remember { mutableStateOf<Triple<String, String, String>?>(null) } // url, return prefix, reference
    var checking by remember { mutableStateOf(false) }
    val key = remember { "t" + UUID.randomUUID().toString().replace("-", "") }
    val value = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    fun confirm(ref: String) {
        checking = true
        scope.launch {
            online { repo.session.fresh("GET", "/wallet/topup/" + ref) }
                .onSuccess { r -> checking = false; onClose(r.optString("message", "We are checking the payment.")) }
                .onFailure { checking = false; onClose("We could not reach the server to confirm the payment. Your wallet will update when it is confirmed.") }
        }
    }
    val c = checkout
    if (c == null) {
        AlertDialog(
            onDismissRequest = { if (!starting) onClose("") },
            title = { Text("Add money", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    LsField(amount, { v -> amount = v.filter { it.isDigit() || it == '.' } }, "Amount ($currency)", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("You pay on the payment provider's secure page. The money shows in your wallet once the provider confirms it.", fontSize = 12.5.sp, color = Brand.Muted)
                    if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
                }
            },
            confirmButton = {
                TextButton({
                    starting = true; error = ""
                    scope.launch {
                        online { repo.session.fresh("POST", "/wallet/topup", JSONObject().put("amount", value).put("currency", currency).put("idempotency_key", key)) }
                            .onSuccess { r -> starting = false; checkout = Triple(r.str("checkout_url"), r.str("return_prefix"), r.str("reference")) }
                            .onFailure { e -> starting = false; error = friendly(e) }
                    }
                }, enabled = value > 0 && !starting) { if (starting) CircularProgressIndicator(Modifier.size(18.dp), color = Brand.Primary, strokeWidth = 2.dp) else Text("Continue to payment", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton({ onClose("") }, enabled = !starting) { Text("Cancel", color = Brand.Muted) } },
        )
    } else {
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirm(c.third) }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.White)) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, null, Modifier.padding(start = 8.dp).size(16.dp), tint = Brand.Success)
                    Text("Secure payment · " + money2(value, currency), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    TextButton({ confirm(c.third) }) { Text("Close", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
                }
                if (checking) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(color = Brand.Primary); Text("Confirming the payment…", color = Brand.Muted) }
                } else androidx.compose.ui.viewinterop.AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        // Fill the space Compose gives it: without this the page's own height is 0 and maps draw nothing.
                        layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): Boolean {
                                val u = request.url.toString()
                                if (c.second.isNotEmpty() && u.startsWith(c.second)) { confirm(c.third); return true }
                                return false
                            }
                        }
                        loadUrl(c.first)
                    }
                })
            }
        }
    }
}

@Composable
internal fun TxRow(t: JSONObject, onClick: () -> Unit) {
    val inflow = t.str("direction") == "in"
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(if (inflow) Brand.SuccessSoft else Brand.Bg), contentAlignment = Alignment.Center) {
            Icon(if (inflow) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward, null, Modifier.size(18.dp), tint = if (inflow) Brand.Success else Brand.Ink)
        }
        Column(Modifier.weight(1f)) {
            Text(t.str("title"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(shortTime(t.str("occurred_at")) + (if (t.str("counterparty").isNotEmpty()) " · " + t.str("counterparty") else ""), fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text((if (inflow) "+" else "−") + money2(t.optDouble("amount", 0.0), t.str("currency")), fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = if (inflow) Brand.Success else Brand.Ink)
            StatusChip(t.str("status").replace('_', ' ').replaceFirstChar { it.uppercase() }, t.str("status"))
        }
    }
}

@Composable
internal fun TxDialog(repo: Repo, ref: String, onClose: () -> Unit) {
    var tx by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(ref) { online { repo.walletTx(ref) }.onSuccess { tx = it }.onFailure { error = friendly(it) } }
    AlertDialog(
        onDismissRequest = onClose, confirmButton = { TextButton(onClose) { Text("Close", color = Brand.Primary) } },
        dismissButton = { if (tx != null) ReceiptButton(repo, ref) },
        title = { Text(tx?.str("title") ?: "Transaction", fontWeight = FontWeight.Bold) },
        text = {
            val t = tx
            when {
                error.isNotEmpty() -> Text(error, color = Brand.Danger)
                t == null -> Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
                else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(money2(t.optDouble("amount", 0.0), t.str("currency")), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text(t.str("status_text"), color = Brand.Muted, fontSize = 13.sp)
                    Text("Reference " + t.str("ref"), fontSize = 12.5.sp)
                    if (t.str("counterparty").isNotEmpty()) Text(t.str("counterparty"), fontSize = 12.5.sp)
                    if (t.str("failure").isNotEmpty()) Text(t.str("failure"), fontSize = 12.5.sp, color = Brand.Danger)
                    Spacer(Modifier.height(4.dp))
                    t.optJSONArray("timeline").objects().forEach { e ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.padding(top = 5.dp).size(8.dp).clip(RoundedCornerShape(4.dp)).background(Brand.Primary))
                            Column {
                                Text(e.str("status").replace('_', ' ').replaceFirstChar { it.uppercase() }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(shortTime(e.str("at")) + (if (e.str("note").isNotEmpty()) " · " + e.str("note") else ""), fontSize = 12.sp, color = Brand.Muted)
                            }
                        }
                    }
                }
            }
        },
    )
}

/** Withdraw to a saved bank account. The request key is made once and reused on every retry of this attempt. */
@Composable
internal fun WithdrawDialog(repo: Repo, currency: String, available: Double, min: Double, banks: List<JSONObject>, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var amount by remember { mutableStateOf("") }
    var bankId by remember { mutableIntStateOf(banks.firstOrNull()?.optInt("id") ?: 0) }
    var sending by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val key = remember { "a" + UUID.randomUUID().toString().replace("-", "") }
    val value = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    val problem = when {
        amount.isBlank() -> ""
        value <= 0.0 -> "Enter an amount."
        min > 0 && value < min -> "The smallest withdrawal is " + money2(min, currency) + "."
        value > available -> "You have " + money2(available, currency) + " available."
        else -> ""
    }
    val bank = banks.firstOrNull { it.optInt("id") == bankId }
    AlertDialog(
        onDismissRequest = { if (!sending) onClose("") },
        title = { Text(if (confirm) "Confirm withdrawal" else "Withdraw", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!confirm) {
                    Text("Available: " + money2(available, currency), color = Brand.Muted, fontSize = 13.sp)
                    LsField(amount, { v -> amount = v.filter { it.isDigit() || it == '.' } }, "Amount", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    if (problem.isNotEmpty()) Text(problem, color = Brand.Danger, fontSize = 12.5.sp)
                    Text("To", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    banks.forEach { b ->
                        val on = b.optInt("id") == bankId
                        Surface(onClick = { bankId = b.optInt("id") }, shape = RoundedCornerShape(10.dp), color = if (on) Brand.MintSoft else Color.White, border = BorderStroke(if (on) 1.5.dp else 1.dp, if (on) Brand.Primary else Brand.Line)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp)) {
                                Text(b.str("bank_name") + " " + b.str("account"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                                Text(b.str("account_name") + (if (!b.optBoolean("confirmed")) " · not yet confirmed with the bank" else ""), fontSize = 12.sp, color = Brand.Muted)
                            }
                        }
                    }
                } else {
                    Text("Send " + money2(value, currency) + " to " + (bank?.str("bank_name") ?: "") + " " + (bank?.str("account") ?: "") + "?", fontSize = 15.sp)
                    Text(bank?.str("account_name") ?: "", color = Brand.Muted, fontSize = 13.sp)
                    Text("Some withdrawals get one quick check by our team before they are paid.", color = Brand.Muted, fontSize = 12.5.sp)
                }
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            if (!confirm) TextButton({ confirm = true; error = "" }, enabled = amount.isNotBlank() && problem.isEmpty() && bank != null) { Text("Continue", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            else TextButton({
                sending = true; error = ""
                val go = { scope.launch {
                    online { repo.withdraw(value, currency, bankId, key) }
                        .onSuccess { r -> sending = false; onClose(r.optString("message", "Withdrawal requested.")) }
                        .onFailure { e -> sending = false; error = if (e is ApiError) friendly(e) else "No connection. Tap Withdraw again: the same request is used, so it can never be sent twice." }
                } }
                // The phone's own fingerprint check confirms it is the owner before money leaves (when the phone has one set up).
                if (Bio.available(ctx)) Bio.prompt(ctx, "Confirm withdrawal", money2(value, currency) + " to " + (bank?.str("bank_name") ?: "your bank"), "Cancel", { go() }) { _, m -> sending = false; if (m.isNotEmpty()) error = m }
                else go()
            }, enabled = !sending) { if (sending) CircularProgressIndicator(Modifier.size(18.dp), color = Brand.Primary, strokeWidth = 2.dp) else Text("Withdraw", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton({ if (confirm) confirm = false else onClose("") }, enabled = !sending) { Text(if (confirm) "Back" else "Cancel", color = Brand.Muted) } },
    )
}
