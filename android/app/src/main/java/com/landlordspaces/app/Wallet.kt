package com.landlordspaces.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
private fun StatusChip(text: String, status: String) {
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

/** Wallet: balances straight from the Landlordspaces ledger, the history with each step, and withdrawals that can never be sent twice. */
@Composable
fun WalletScreen(repo: Repo, wide: Boolean, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var withdrawing by remember { mutableStateOf(false) }
    var openRef by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            loading = true; error = ""
            online { Pair(repo.wallet(), repo.walletTxns(1)) }
                .onSuccess { (w, t) -> data = w; rows = t.optJSONArray("rows").objects(); page = 1; pages = t.optInt("pages", 1) }
                .onFailure { e -> error = if (e is ApiError && e.status == 404) "The wallet needs the latest website update. Please try again later." else friendly(e) }
            loading = false
        }
    }
    fun more() { scope.launch { online { repo.walletTxns(page + 1) }.onSuccess { t -> rows = rows + t.optJSONArray("rows").objects(); page += 1; pages = t.optInt("pages", pages) } } }
    LaunchedEffect(Unit) { load() }

    val bal = data?.optJSONArray("balances").objects().let { l -> l.firstOrNull { it.str("currency") == "NGN" } ?: l.firstOrNull() }
    val cur = bal?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
    val frozen = data?.optBoolean("frozen") == true
    val banks = data?.optJSONArray("banks").objects()
    val open = data?.optJSONArray("open_withdrawals").objects()

    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        Row(Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Wallet", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Brand.Ink)
                Text("Balances from the Landlordspaces ledger", fontSize = 12.sp, color = Brand.Muted)
            }
            IconButton({ load() }) { Icon(Icons.Outlined.Refresh, "Refresh", tint = Brand.Ink) }
        }
        Loadable(loading && data == null, error, { load() }) {
            val card: @Composable () -> Unit = {
                Surface(shape = RoundedCornerShape(16.dp), color = Brand.Deep) {
                    Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Column(Modifier.weight(1f)) {
                                Text("Available balance", color = Color(0xFFB9DCD6), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(if (hidden) "••••••" else money2(bal?.optDouble("available", 0.0) ?: 0.0, cur), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            IconButton({ hidden = !hidden }) { Icon(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (hidden) "Show balance" else "Hide balance", tint = Color.White) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Column { Text("Held in Deal Guard", color = Color(0xFFB9DCD6), fontSize = 12.sp); Text(if (hidden) "••••" else money2(bal?.optDouble("held", 0.0) ?: 0.0, cur), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                            Column { Text("Withdrawals in progress", color = Color(0xFFB9DCD6), fontSize = 12.sp); Text(if (hidden) "••••" else money2(bal?.optDouble("pending", 0.0) ?: 0.0, cur), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                        }
                        Row {
                            WalletAction(Icons.Outlined.Add, "Add money", Modifier.weight(1f), enabled = !frozen) { openWeb("Add money", "/account/wallet/add") }
                            WalletAction(Icons.Outlined.ArrowUpward, "Withdraw", Modifier.weight(1f), enabled = !frozen) { if (banks.isEmpty()) openWeb("Bank accounts", "/account/wallet/withdraw") else withdrawing = true }
                            WalletAction(Icons.Outlined.Description, "Statement", Modifier.weight(1f)) { openWeb("Statements", "/account/wallet/statements") }
                            WalletAction(Icons.Outlined.AccountBalance, "Banks", Modifier.weight(1f)) { openWeb("Bank accounts", "/account/wallet/withdraw") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Lock, null, Modifier.size(14.dp), tint = Color(0xFFB9DCD6))
                            Text(if (frozen) "Your wallet is paused while our team checks your account." else "Read live from the Landlordspaces ledger", color = Color(0xFFB9DCD6), fontSize = 11.5.sp)
                        }
                    }
                }
            }
            val side: @Composable () -> Unit = {
                if (notice.isNotEmpty()) Surface(shape = RoundedCornerShape(10.dp), color = Brand.MintSoft) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp, modifier = Modifier.padding(12.dp)) }
                open.forEach { p ->
                    Surface(shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Withdrawal to " + p.str("bank"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Ref " + p.str("reference"), fontSize = 12.sp, color = Brand.Muted)
                                if (p.str("review_reason").isNotEmpty()) Text(p.str("review_reason"), fontSize = 12.sp, color = Brand.Warn)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money2(p.optDouble("amount", 0.0), p.str("currency")), fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                StatusChip(if (p.str("status") == "review") "Being checked" else "Processing", "processing")
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(onClick = { openWeb("Protected Deposits", "/account/deals") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Shield, null, tint = Brand.Primary); Text("Deals & deposits", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    }
                    Surface(onClick = { openWeb("Rent Finance", "/account/rent-savings") }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.AccountBalance, null, tint = Brand.Primary); Text("Rent Finance", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    }
                }
            }
            val list: @Composable (Modifier) -> Unit = { m ->
                LazyColumn(m, contentPadding = PaddingValues(bottom = 24.dp)) {
                    item { Text("Transactions", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.padding(vertical = 8.dp)) }
                    if (rows.isEmpty()) item { EmptyState("No transactions yet", "Money in and out of your wallet will show here.") }
                    items(rows, key = { it.str("ref") }) { t -> TxRow(t) { openRef = t.str("ref") } }
                    if (page < pages) item { TextButton({ more() }, Modifier.fillMaxWidth()) { Text("Show more", color = Brand.Primary, fontWeight = FontWeight.SemiBold) } }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    Column(Modifier.width(360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) { card(); side() }
                    Surface(Modifier.weight(1f).fillMaxSize(), shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line)) { list(Modifier.padding(horizontal = 16.dp)) }
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { card() }
                    item { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { side() } }
                    item { Text("Transactions", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
                    if (rows.isEmpty()) item { EmptyState("No transactions yet", "Money in and out of your wallet will show here.") }
                    items(rows, key = { it.str("ref") }) { t -> Surface(shape = RoundedCornerShape(12.dp), color = Color.White) { Box(Modifier.padding(horizontal = 12.dp)) { TxRow(t) { openRef = t.str("ref") } } } }
                    if (page < pages) item { TextButton({ more() }, Modifier.fillMaxWidth()) { Text("Show more", color = Brand.Primary, fontWeight = FontWeight.SemiBold) } }
                }
            }
        }
    }

    if (withdrawing && data != null) WithdrawDialog(repo, cur, bal?.optDouble("available", 0.0) ?: 0.0, data?.optDouble("min_withdrawal", 0.0) ?: 0.0, banks,
        onClose = { msg -> withdrawing = false; if (msg.isNotEmpty()) { notice = msg; load() } })
    openRef?.let { ref -> TxDialog(repo, ref) { openRef = null } }
}

@Composable
private fun TxRow(t: JSONObject, onClick: () -> Unit) {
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
private fun TxDialog(repo: Repo, ref: String, onClose: () -> Unit) {
    var tx by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(ref) { online { repo.walletTx(ref) }.onSuccess { tx = it }.onFailure { error = friendly(it) } }
    AlertDialog(
        onDismissRequest = onClose, confirmButton = { TextButton(onClose) { Text("Close", color = Brand.Primary) } },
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
private fun WithdrawDialog(repo: Repo, currency: String, available: Double, min: Double, banks: List<JSONObject>, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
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
                scope.launch {
                    online { repo.withdraw(value, currency, bankId, key) }
                        .onSuccess { r -> sending = false; onClose(r.optString("message", "Withdrawal requested.")) }
                        .onFailure { e -> sending = false; error = if (e is ApiError) friendly(e) else "No connection. Tap Withdraw again: the same request is used, so it can never be sent twice." }
                }
            }, enabled = !sending) { if (sending) CircularProgressIndicator(Modifier.size(18.dp), color = Brand.Primary, strokeWidth = 2.dp) else Text("Withdraw", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton({ if (confirm) confirm = false else onClose("") }, enabled = !sending) { Text(if (confirm) "Back" else "Cancel", color = Brand.Muted) } },
    )
}
