package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// v3.29.0 (website phase 624): Phase 4 native screens, on the website's own rules and records.
//  - Rent Vault: a savings goal (progress, schedule, add money, pause, reminder, early withdrawal, landlord details, pay the
//    landlord, refund), Rent Loan apply (live quote from the website's formula) and repayment (pay an instalment, accept or
//    decline an offer).
//  - Rewards & Earnings: earnings by kind, Quick Earn and click bonuses.
//  - Investment calculator (your own figures only), Floor plans, Help Centre and Support tickets.

data class RentGoalRoute(val id: Int) : Screen
data object RentLoanApplyRoute : Screen
data class RentLoanRoute(val id: Int) : Screen
data object EarningsRoute : Screen
data object QuickEarnRoute : Screen
data object ClickBonusRoute : Screen
data object InvestCalcRoute : Screen
data object FloorPlansRoute : Screen
data object HelpCenterRoute : Screen
data object SupportTicketsRoute : Screen
data class SupportTicketRoute(val ref: String) : Screen

@Composable
private fun Kpi(v: String, k: String, modifier: Modifier) = Card621(modifier) { Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink, maxLines = 1); Text(k, color = Brand.Muted, fontSize = 12.sp, maxLines = 2) }

@Composable
private fun ProgressBar(pct: Int) {
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(99.dp)).background(Brand.MintSoft)) {
        Box(Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).fillMaxHeight().clip(RoundedCornerShape(99.dp)).background(Brand.Primary))
    }
}

// ===================================================================== Rent Vault: one savings goal
@Composable
fun RentSavingsPlanScreen(repo: Repo, id: Int, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var g by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf("") }
    var depositing by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/rent-vault/goals/$id") }.onSuccess { g = it.optJSONObject("goal"); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(a: String, b: JSONObject = JSONObject()) { busy = true; dialog = ""; scope.launch {
        val path = if (a == "pause" || a == "resume") "/rent-finance/goals/$id/$a" else "/rent-vault/goals/$id/$a"
        online { repo.session.fresh("POST", path, b) }.onSuccess { msg = it.str("message").ifEmpty { "Done." }; load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate(g?.str("title")?.ifEmpty { null } ?: "Rent Savings", onBack, busy, { load() }, sticky = if (g?.optJSONObject("can")?.optBoolean("deposit") == true) ({
        PrimaryButton("Add money", { depositing = true }, Modifier.fillMaxWidth())
    }) else null) {
        val x = g
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = x.str("currency"); val can = x.optJSONObject("can") ?: JSONObject()
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Card621 {
            Text(money2(x.optDouble("saved"), cur) + " of " + money2(x.optDouble("target"), cur), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink)
            ProgressBar(x.optInt("pct"))
            Text(x.optInt("pct").toString() + "% · " + x.str("status_text") + (if (x.str("track").isNotEmpty()) " · " + x.str("track") else "") + (if (x.optBoolean("paused")) " · paused" else ""), color = Brand.Muted, fontSize = 13.sp)
            Text("Rent due " + x.str("due_date") + " · " + money2(x.optDouble("left"), cur) + " to go", color = Brand.Ink, fontSize = 13.sp)
            Text("Plan: " + money2(x.optDouble("per_amount"), cur) + " " + x.str("frequency_text") + (if (x.optBoolean("auto_card")) " · automatic card payments on" else ""), color = Brand.Muted, fontSize = 12.5.sp)
            if (x.str("property").isNotEmpty()) Text("For " + x.str("property"), color = Brand.Muted, fontSize = 12.5.sp)
        }
        x.optJSONObject("withdrawal")?.let { w -> Card621 { Text("Withdrawal of " + money2(w.optDouble("amount"), cur) + " · " + w.str("status"), fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text("Our team reviews it before it is paid back to you.", color = Brand.Muted, fontSize = 12.5.sp)
            TextButton({ act("withdraw-cancel") }, enabled = !busy) { Text("Cancel the withdrawal", color = Brand.Danger) } } }
        Text("Manage", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (can.optBoolean("pause")) OutlineButton("Pause plan", { act("pause") }, Modifier.weight(1f))
            if (can.optBoolean("resume")) OutlineButton("Resume plan", { act("resume") }, Modifier.weight(1f))
            OutlineButton("Reminder", { dialog = "reminder" }, Modifier.weight(1f))
        }
        val l = x.optJSONObject("landlord") ?: JSONObject()
        Card621 {
            Text("Pay your landlord", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(if (l.str("account").isNotEmpty()) l.str("name") + " · " + l.str("bank") + " " + l.str("account") + " · " + l.str("account_name") else "Add your landlord's bank details so we can pay the rent from your savings.", color = Brand.Muted, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ dialog = "landlord" }, enabled = !busy) { Text(if (l.str("account").isEmpty()) "Add bank details" else "Change", color = Brand.Primary) }
                if (can.optBoolean("pay_landlord") && l.str("account").isNotEmpty()) TextButton({ dialog = "pay" }, enabled = !busy) { Text("Pay the landlord now", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (can.optBoolean("withdraw")) OutlineButton("Withdraw early", { dialog = "withdraw" }, Modifier.weight(1f))
            if (can.optBoolean("refund")) OutlineButton("Close and refund", { dialog = "refund" }, Modifier.weight(1f))
        }
        if (can.optBoolean("undo")) OutlineButton("Undo my request", { act("undo") }, Modifier.fillMaxWidth())
        val h = x.optJSONArray("history").objects()
        if (h.isNotEmpty()) {
            Text("History", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            h.take(20).forEach { t -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(t.str("at").take(10) + " · " + t.str("note").ifEmpty { t.str("type") }, Modifier.weight(1f), color = Brand.Ink, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (t.optDouble("amount") != 0.0) Text(money2(t.optDouble("amount"), cur), color = Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } }
        }
        OutlineButton("Statement (PDF)", { scope.launch { msg = savePdf(ctx, repo.session, x.str("statement_url"), "Landlordspaces-rent-savings-" + id + ".pdf") } }, Modifier.fillMaxWidth())
    }
    if (depositing) g?.let { GoalDepositFlow(repo, it) { m -> depositing = false; if (m.isNotEmpty()) msg = m; load() } }
    val x = g
    if (x != null) when (dialog) {
        "reminder" -> { var d by remember { mutableIntStateOf(x.optInt("remind_before", 1)) }
            AlertDialog({ dialog = "" }, title = { Text("Remind me before each payment") }, text = { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf(0, 1, 2, 3, 7).forEach { n -> Pill(if (n == 0) "Off" else "$n day" + (if (n > 1) "s" else ""), d == n, { d = n }) } } },
                confirmButton = { TextButton({ act("reminder", JSONObject().put("days", d)) }) { Text("Save") } }, dismissButton = { TextButton({ dialog = "" }) { Text("Cancel") } }) }
        "withdraw" -> { var amt by remember { mutableStateOf("") }; var why by remember { mutableStateOf("") }
            AlertDialog({ dialog = "" }, title = { Text("Withdraw early") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (x.str("terms").isNotEmpty()) Text(x.str("terms"), fontSize = 12.5.sp, color = Brand.Muted)
                OutlinedTextField(amt, { v -> amt = v.filter { it.isDigit() || it == '.' } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Amount (up to " + money2(x.optDouble("saved"), x.str("currency")) + ")") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(why, { why = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Why do you need it?") })
            } }, confirmButton = { TextButton({ act("withdraw", JSONObject().put("amount", amt).put("reason", why.trim())) }, enabled = (amt.toDoubleOrNull() ?: 0.0) > 0 && why.trim().length >= 3) { Text("Send request") } },
                dismissButton = { TextButton({ dialog = "" }) { Text("Cancel") } }) }
        "landlord" -> { val l = x.optJSONObject("landlord") ?: JSONObject(); var name by remember { mutableStateOf(l.str("name")) }; var bank by remember { mutableStateOf(l.str("bank")) }; var holder by remember { mutableStateOf(l.str("account_name")) }; var acct by remember { mutableStateOf("") }
            AlertDialog({ dialog = "" }, title = { Text("Landlord's bank details") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Landlord name") })
                OutlinedTextField(bank, { bank = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Bank") })
                OutlinedTextField(holder, { holder = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Account name") })
                OutlinedTextField(acct, { v -> acct = v.filter { it.isLetterOrDigit() || it == '-' }.take(34) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Account number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            } }, confirmButton = { TextButton({ act("landlord", JSONObject().put("landlord_name", name).put("bank_name", bank).put("account_name", holder).put("account_number", acct)) }, enabled = acct.length >= 6) { Text("Save") } },
                dismissButton = { TextButton({ dialog = "" }) { Text("Cancel") } }) }
        "pay" -> AlertDialog({ dialog = "" }, title = { Text("Pay the landlord?") }, text = { Text("We pay " + money2(x.optDouble("saved"), x.str("currency")) + " from this goal to your landlord's account and tell you when it is done.") },
            confirmButton = { TextButton({ act("pay") }) { Text("Send request", fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton({ dialog = "" }) { Text("Cancel") } })
        "refund" -> AlertDialog({ dialog = "" }, title = { Text("Close this goal?") }, text = { Text("Any money saved comes back to you and the plan stops billing.") },
            confirmButton = { TextButton({ act("refund") }) { Text("Close and refund", color = Brand.Danger) } }, dismissButton = { TextButton({ dialog = "" }) { Text("Keep saving") } })
    }
}

// ===================================================================== Rent Vault: Rent Loan
@Composable
fun RentLoanApplyScreen(repo: Repo, onBack: () -> Unit, done: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var o by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var rental by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var term by remember { mutableIntStateOf(6) }
    var freq by remember { mutableStateOf("monthly") }
    var bank by remember { mutableStateOf("") }
    var holder by remember { mutableStateOf("") }
    var acct by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var agree by remember { mutableStateOf(false) }
    var quote by remember { mutableStateOf<JSONObject?>(null) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/rent-loan/options") }.onSuccess { o = it; error = ""; it.optJSONArray("rentals").objects().firstOrNull()?.let { h -> rental = h.str("key"); if (!h.isNull("rent")) amount = h.optDouble("rent").toLong().toString() } }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(amount, term, freq) {
        val a = amount.toDoubleOrNull() ?: 0.0; if (a <= 0) { quote = null; return@LaunchedEffect }
        delay(350)
        online { repo.session.fresh("POST", "/rent-loan/quote", JSONObject().put("amount", a).put("term", term).put("frequency", freq)) }.onSuccess { quote = it }
    }
    val x = o
    ScreenTemplate("Rent Loan", onBack, sticky = if (x?.optBoolean("eligible") == true && !x.optBoolean("in_progress")) ({
        PrimaryButton(if (busy) "Sending…" else "Send request", {
            busy = true; msg = ""
            scope.launch {
                online { repo.session.fresh("POST", "/rent-loan", JSONObject().put("rental", rental).put("amount", amount).put("term", term).put("frequency", freq).put("currency", x?.str("currency") ?: "")
                    .put("bank_name", bank.trim()).put("account_name", holder.trim()).put("account_number", acct).put("rent_due_date", due).put("agree", if (agree) "1" else "")) }
                    .onSuccess { r -> done(r.optInt("id")) }.onFailure { msg = friendly(it) }
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = !busy && agree && rental.isNotEmpty() && quote != null && bank.isNotBlank() && holder.isNotBlank() && acct.length >= 6, loading = busy)
    }) else null) {
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = x.str("currency")
        Text("We pay your landlord now; you repay in instalments. A licensed partner decides on each request.", color = Brand.Muted, fontSize = 13.sp)
        if (!x.optBoolean("on")) { StateLine("Rent Loan is paused for now."); return@ScreenTemplate }
        if (x.optBoolean("in_progress")) { StateLine("You already have a Rent Loan request or loan in progress. Finish it before asking for another."); return@ScreenTemplate }
        if (!x.optBoolean("eligible")) {
            Card621 { Text("Before you can apply", fontWeight = FontWeight.Bold, color = Brand.Ink); x.optJSONArray("needs")?.let { a -> for (i in 0 until a.length()) Text("• " + a.optString(i), color = Brand.Ink, fontSize = 13.5.sp) } }
            return@ScreenTemplate
        }
        Text("Home", fontWeight = FontWeight.Bold, color = Brand.Ink)
        x.optJSONArray("rentals").objects().forEach { h -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).selectable(rental == h.str("key"), role = Role.RadioButton) { rental = h.str("key") }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(rental == h.str("key"), null); Text(" " + h.str("title") + (if (h.str("landlord").isNotEmpty()) " · " + h.str("landlord") else ""), fontSize = 13.5.sp) } }
        OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Rent to pay ($cur)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            supportingText = { Text("Between " + money2(x.optDouble("min"), cur) + " and " + money2(x.optDouble("max"), cur)) })
        Text("Repay over", fontWeight = FontWeight.Bold, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { x.optJSONArray("plans").objects().forEach { p -> Pill(p.optInt("months").toString() + " months · " + p.optInt("pct") + "%", term == p.optInt("months"), { term = p.optInt("months") }) } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Monthly", freq == "monthly", { freq = "monthly" }); Pill("Weekly", freq == "weekly", { freq = "weekly" }) }
        quote?.optJSONObject("quote")?.let { qt -> Card621 {
            Text("You repay " + money2(qt.optDouble("total"), cur), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink)
            Text(qt.optInt("installments").toString() + " " + (if (qt.str("frequency") == "weekly") "weekly" else "monthly") + " payments of " + money2(qt.optDouble("per"), cur) + " · interest " + qt.optInt("pct") + "% (" + money2(qt.optDouble("interest"), cur) + ")", color = Brand.Muted, fontSize = 13.sp)
        } }
        Text("Landlord's bank (we pay them)", fontWeight = FontWeight.Bold, color = Brand.Ink)
        OutlinedTextField(bank, { bank = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Bank") })
        OutlinedTextField(holder, { holder = it.take(100) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Account name") })
        OutlinedTextField(acct, { v -> acct = v.filter { it.isLetterOrDigit() }.take(34) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Account number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        OutlinedTextField(due, { due = it.take(10) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Rent due date (YYYY-MM-DD, optional)") })
        Row(Modifier.clickable { agree = !agree }, verticalAlignment = Alignment.CenterVertically) { Checkbox(agree, { agree = it }); Text("I understand I must repay the total on the schedule, and that late payments are recorded.", fontSize = 13.sp, color = Brand.Ink) }
        if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.5.sp)
    }
}

@Composable
fun RentLoanRepaymentScreen(repo: Repo, id: Int, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var l by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var waitRef by remember { mutableStateOf("") }
    var accepting by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/rent-vault") }.onSuccess { v -> l = v.optJSONArray("loans").objects().firstOrNull { it.optInt("id") == id }; error = if (l == null) "Loan not found." else "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(waitRef) {
        if (waitRef.isEmpty()) return@LaunchedEffect
        repeat(40) { delay(3000); val p = online { repo.session.fresh("GET", "/payments/" + android.net.Uri.encode(waitRef)) }.getOrNull()
            when (p?.str("status")) { "paid" -> { msg = "Payment confirmed. Thank you."; waitRef = ""; load(); return@LaunchedEffect }; "failed", "cancelled" -> { msg = "The payment was not completed. Nothing was taken."; waitRef = ""; return@LaunchedEffect } } }
        msg = "We are still waiting for the payment. It shows here as soon as it is confirmed."; waitRef = ""
    }
    fun act(a: String, b: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", "/rent-loan/$id/$a", b) }.onSuccess { msg = it.str("message").ifEmpty { "Done." }; load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate("Rent Loan", onBack, busy, { load() }) {
        val x = l
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = x.str("currency"); val can = x.optJSONObject("can") ?: JSONObject()
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Card621 {
            Text(money2(x.optDouble("amount"), cur) + " · " + x.str("status_text"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink)
            Text("Total to repay " + money2(x.optDouble("total"), cur) + " · paid " + money2(x.optDouble("paid"), cur) + " · left " + money2(x.optDouble("left"), cur), color = Brand.Muted, fontSize = 13.sp)
            if (x.optDouble("total") > 0) ProgressBar((x.optDouble("paid") * 100 / x.optDouble("total")).toInt())
        }
        x.optJSONObject("offer")?.let { of -> Card621 {
            Text("Offer from our lending partner", fontWeight = FontWeight.Bold, color = Brand.Ink)
            of.keys().asSequence().filter { it in listOf("amount", "rate", "fee", "total", "term", "expires_at", "note") }.forEach { k -> Text(k.replace('_', ' ').replaceFirstChar { it.uppercase() } + ": " + of.optString(k), fontSize = 13.sp, color = Brand.Ink) }
            Row { TextButton({ accepting = true }, enabled = !busy) { Text("Accept offer", color = Brand.Primary, fontWeight = FontWeight.Bold) }; TextButton({ act("decline-offer") }, enabled = !busy) { Text("Decline", color = Brand.Danger) } }
        } }
        Text("Repayments", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        val inst = x.optJSONArray("installments").objects()
        if (inst.isEmpty()) StateLine("The schedule appears once the loan is approved and paid to your landlord.")
        inst.forEach { i -> Card621 {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("#" + i.optInt("no") + " · " + money2(i.optDouble("amount"), cur), fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text("Due " + i.str("due") + " · " + i.str("status"), color = if (i.str("status") == "late") Brand.Danger else Brand.Muted, fontSize = 12.5.sp) }
                if (i.str("status") != "paid" && can.optBoolean("pay")) TextButton({
                    busy = true; msg = ""
                    scope.launch {
                        online { repo.session.fresh("POST", "/rent-loan/$id/pay/" + i.optInt("id"), JSONObject()) }
                            .onSuccess { r -> openTab(ctx, r.str("checkout_url")); waitRef = r.str("reference"); msg = "Finish the payment on the secure page. It shows here once it is confirmed." }
                            .onFailure { msg = friendly(it) }
                        busy = false
                    }
                }, enabled = !busy && waitRef.isEmpty()) { Text("Pay", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            }
        } }
        if (can.optBoolean("cancel")) OutlineButton("Cancel my request", { act("cancel") }, Modifier.fillMaxWidth())
        OutlineButton("Loan statement", { openWeb("Loan statement", x.str("statement_url")) }, Modifier.fillMaxWidth())
    }
    if (accepting) { var ok by remember { mutableStateOf(false) }
        AlertDialog({ accepting = false }, title = { Text("Accept this offer?") }, text = { Row(Modifier.clickable { ok = !ok }, verticalAlignment = Alignment.CenterVertically) { Checkbox(ok, { ok = it }); Text("I have read the offer and agree to repay on its schedule.", fontSize = 13.sp) } },
            confirmButton = { TextButton({ accepting = false; act("accept", JSONObject().put("agree", "1")) }, enabled = ok) { Text("Accept", fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton({ accepting = false }) { Text("Cancel") } }) }
}

// ===================================================================== Rewards & Earnings
@Composable
fun EarningsOverviewScreen(repo: Repo, onBack: () -> Unit, open: (Screen) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/earnings") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Rewards & Earnings", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = x.str("currency")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Kpi(money2(x.optDouble("total"), cur), "earned in total", Modifier.weight(1f)); Kpi(money2(x.optDouble("month"), cur), "this month", Modifier.weight(1f)) }
        if (x.optDouble("pending") > 0) Text(money2(x.optDouble("pending"), cur) + " is pending and becomes available once confirmed.", color = Brand.Muted, fontSize = 12.5.sp)
        Text("By kind", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        x.optJSONArray("parts").objects().forEach { p -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
            Text(p.str("label"), Modifier.weight(1f), color = Brand.Ink, fontSize = 14.sp); Text(money2(p.optDouble("total"), cur), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.sp) } }
        var bonus by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/property-bonus") }.onSuccess { bonus = it.optBoolean("visible") || it.optBoolean("manager") } }
        Text("Earnings go straight to your wallet's Available balance.", color = Brand.Muted, fontSize = 12.5.sp)
        Text("Ways to earn", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        listOf(Triple(Icons.Outlined.CardGiftcard, "Referral programme", ReferralRoute as Screen), Triple(Icons.Outlined.Bolt, "Quick Earn", QuickEarnRoute), Triple(Icons.Outlined.AdsClick, "Click bonuses", ClickBonusRoute)).plus(if (bonus) listOf(Triple(Icons.Outlined.AddHome, "Property bonus", PropertyBonusRoute as Screen)) else emptyList()).forEach { (ic, t, r) ->
            Card621(Modifier.clickable { open(r) }) { Row(verticalAlignment = Alignment.CenterVertically) { Icon(ic, null, tint = Brand.Primary); Text("  $t", Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Brand.Ink); Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted) } }
        }
    }
}

@Composable
fun QuickEarnScreen(repo: Repo, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var copied by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/earnings/quick") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Quick Earn", onBack, false, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        if (!x.optBoolean("on")) { StateLine("Quick Earn is paused for now."); return@ScreenTemplate }
        val r = x.optJSONObject("rules") ?: JSONObject()
        Text("Introduce people to Landlordspaces and earn when they join, list and close deals. Amounts are in Naira, converted to your currency when paid.", color = Brand.Muted, fontSize = 13.sp)
        Card621 {
            Text("Your link", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(x.str("link"), color = Brand.PrimaryDark, fontSize = 13.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton(if (copied) "Copied" else "Copy link", { (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Link", x.str("link"))); copied = true }, Modifier.weight(1f))
                OutlineButton("Share", { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "Join me on Landlordspaces: " + x.str("link")), "Share")) }, Modifier.weight(1f))
            }
        }
        Card621 {
            Text("What you earn", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text("• ₦" + r.optInt("join") + " when someone joins with your link", fontSize = 13.sp, color = Brand.Ink)
            Text("• ₦" + r.optInt("listing") + " when their first listing goes live", fontSize = 13.sp, color = Brand.Ink)
            Text("• " + r.optInt("dealPct") + "% of the platform fee on their first " + r.optInt("dealMax") + " deals", fontSize = 13.sp, color = Brand.Ink)
            Text("Up to " + r.optInt("daily") + " introductions count per day.", fontSize = 12.sp, color = Brand.Muted)
        }
        x.optJSONArray("balances").objects().forEach { b -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Kpi(money2(b.optDouble("available"), b.str("currency")), "available", Modifier.weight(1f)); Kpi(money2(b.optDouble("pending"), b.str("currency")), "pending", Modifier.weight(1f)); Kpi(money2(b.optDouble("paid"), b.str("currency")), "paid out", Modifier.weight(1f)) } }
        Text("People introduced: " + x.optInt("people"), color = Brand.Ink, fontSize = 13.5.sp)
        val lines = x.optJSONArray("lines").objects()
        Text("Activity", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        if (lines.isEmpty()) StateLine("Nothing yet. Share your link to start.")
        lines.forEach { c -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text(c.str("at").take(10) + " · " + c.str("label") + (if (c.str("person").isNotEmpty()) " · " + c.str("person") else ""), Modifier.weight(1f), fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(money2(c.optDouble("amount"), c.str("currency")) + " · " + c.str("status"), fontSize = 13.sp, color = Brand.Ink) } }
    }
}

@Composable
fun ClickBonusScreen(repo: Repo, onBack: () -> Unit, openListing: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/earnings/clicks") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Click bonuses", onBack, false, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text(x.str("per_1000").let { "Earn " + x.str("currency") + " " + it + " for every " + x.optInt("block_size") + " real visits to your listings." }, color = Brand.Muted, fontSize = 13.sp)
        if (!x.optBoolean("programme_on")) StateLine("Click bonuses are paused for now. Clicks are not counted until the programme reopens.")
        else if (!x.optBoolean("active")) StateLine("Click bonuses are not switched on for your account. Our team turns them on for eligible Listers.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Kpi(x.optInt("clicks").toString(), "counted clicks", Modifier.weight(1f)); Kpi(x.optInt("to_next").toString(), "to the next bonus", Modifier.weight(1f)) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Kpi(x.str("earned"), "earned", Modifier.weight(1f)); Kpi(x.str("paid"), "paid", Modifier.weight(1f)); Kpi(x.str("balance"), "to be paid", Modifier.weight(1f)) }
        val ls = x.optJSONArray("listings").objects()
        if (ls.isNotEmpty()) { Text("Top listings", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); ls.forEach { p -> Row(Modifier.fillMaxWidth().clickable { openListing(p.optInt("id")) }.padding(vertical = 4.dp)) { Text(p.str("title"), Modifier.weight(1f), fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(p.optInt("clicks").toString() + " clicks", fontSize = 13.sp, color = Brand.Muted) } } }
        val pays = x.optJSONArray("payouts").objects()
        if (pays.isNotEmpty()) { Text("Paid", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); pays.forEach { p -> Text(p.str("at").take(10) + " · " + p.str("amount") + (if (p.str("note").isNotEmpty()) " · " + p.str("note") else ""), fontSize = 13.sp, color = Brand.Ink) } }
    }
}

// ===================================================================== Investment calculator (your own figures; nothing estimated for you)
@Composable
fun InvestmentCalculatorScreen(onBack: () -> Unit) {
    var price by remember { mutableStateOf("") }
    var costs by remember { mutableStateOf("") }
    var rent by remember { mutableStateOf("") }
    var expenses by remember { mutableStateOf("") }
    var vacancy by remember { mutableStateOf("5") }
    var growth by remember { mutableStateOf("") }
    var years by remember { mutableStateOf("5") }
    fun n(s: String) = s.replace(",", "").toDoubleOrNull() ?: 0.0
    ScreenTemplate("Investment calculator", onBack) {
        Text("Enter your own figures. The results are simple arithmetic on them, not a valuation or advice.", color = Brand.Muted, fontSize = 13.sp)
        @Composable fun field(v: String, set: (String) -> Unit, label: String) = OutlinedTextField(v, { s -> set(s.filter { it.isDigit() || it == '.' || it == ',' }) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(label) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        field(price, { price = it }, "Purchase price")
        field(costs, { costs = it }, "Buying costs (legal, agency, survey)")
        field(rent, { rent = it }, "Rent per year")
        field(expenses, { expenses = it }, "Running costs per year (service charge, repairs, insurance)")
        field(vacancy, { vacancy = it }, "Months empty per 100 months (%)")
        field(growth, { growth = it }, "Your expected price change per year (%) — optional")
        field(years, { years = it }, "Years you plan to hold")
        val p = n(price); val total = p + n(costs)
        if (p > 0 && n(rent) > 0) {
            val effRent = n(rent) * (1 - n(vacancy) / 100.0); val net = effRent - n(expenses)
            val gross = n(rent) / p * 100; val netYield = net / total * 100
            val y = n(years).coerceIn(0.0, 50.0); val endPrice = p * Math.pow(1 + n(growth) / 100.0, y)
            val gain = endPrice - p; val totalReturn = net * y + gain; val roi = if (total > 0) totalReturn / total * 100 else 0.0
            val payback = if (net > 0) total / net else Double.NaN
            Card621 {
                Text("Results", fontWeight = FontWeight.Bold, color = Brand.Ink)
                listOf("Gross yield" to String.format(java.util.Locale.UK, "%.1f%%", gross), "Net yield (after costs and empty months)" to String.format(java.util.Locale.UK, "%.1f%%", netYield),
                    "Net income per year" to String.format(java.util.Locale.UK, "%,.0f", net), "Years to earn back the cost from rent" to (if (payback.isNaN()) "—" else String.format(java.util.Locale.UK, "%.1f", payback)),
                    "Price after " + y.toInt() + " years (your growth figure)" to String.format(java.util.Locale.UK, "%,.0f", endPrice), "Total return over " + y.toInt() + " years" to String.format(java.util.Locale.UK, "%,.0f (%.0f%%)", totalReturn, roi)).forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(k, Modifier.weight(1f), color = Brand.Muted, fontSize = 13.sp); Text(v, fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 13.5.sp) }
                }
            }
            Text("Taxes, loan interest and currency changes are not included.", color = Brand.Muted, fontSize = 12.sp)
        } else StateLine("Enter at least the purchase price and the yearly rent.")
    }
}

// ===================================================================== Floor plans
@Composable
fun FloorPlansGalleryScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, requestPlan: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/floor-plans") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Floor plans", onBack, busy, { load() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("Request a floor plan", requestPlan, Modifier.weight(1f)); OutlineButton("Floor Plan Studio", { openWeb("Floor Plan Studio", "/account/studio") }, Modifier.weight(1f))
        }
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text(x.str("note"), color = Brand.Muted, fontSize = 12.5.sp)
        val ds = x.optJSONArray("designs").objects()
        if (ds.isEmpty()) StateLine("No floor plans yet. Draw one in Floor Plan Studio on a computer or tablet, or request one from a professional.")
        val pics = ds.filter { it.str("thumb").isNotEmpty() }
        ds.forEach { p -> Card621(Modifier.clickable { val i = pics.indexOf(p); if (i >= 0) Nav621.open(GalleryRoute(pics.map { img(it.str("thumb")) }, i, "Floor plans")) }) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (p.str("thumb").isNotEmpty()) AsyncImage(img(p.str("thumb")), p.str("title"), Modifier.size(84.dp).clip(RoundedCornerShape(10.dp)).background(Color.White), contentScale = ContentScale.Fit)
                Column(Modifier.weight(1f)) {
                    Text(p.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2)
                    Text((if (!p.isNull("area")) String.format(java.util.Locale.UK, "%.0f %s² · ", p.optDouble("area"), p.str("unit")) else "") + (if (!p.isNull("rooms")) p.optInt("rooms").toString() + " rooms · " else "") + p.str("state"), color = Brand.Muted, fontSize = 12.5.sp)
                    val ls = p.optJSONArray("listings").objects(); if (ls.isNotEmpty()) Text("On: " + ls.joinToString(", ") { it.str("title") }, color = Brand.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        } }
    }
}

// ===================================================================== Help Centre and Support tickets
@Composable
fun HelpCenterScreen(repo: Repo, onBack: () -> Unit, openArticle: (String) -> Unit, openTickets: () -> Unit, openAi: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var term by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/help?q=" + android.net.Uri.encode(term.trim()) + "&cat=" + cat) }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(cat) { load() }
    ScreenTemplate("Help Centre", onBack) {
        OutlinedTextField(term, { term = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search the guides") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { load() }))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { OutlineButton("Ask the Assistant", openAi, Modifier.weight(1f)); OutlineButton("My support requests", openTickets, Modifier.weight(1f)) }
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("All", cat.isEmpty(), { cat = "" }); x.optJSONArray("categories").objects().forEach { c -> Pill(c.str("label") + " (" + c.optInt("count") + ")", cat == c.str("key"), { cat = c.str("key") }) }
        }
        @Composable fun list(t: String, rows: List<JSONObject>) { if (rows.isEmpty()) return; Text(t, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            rows.forEach { a -> Card621(Modifier.clickable { openArticle(a.str("slug")) }) { Text(a.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink); if (a.str("summary").isNotEmpty()) Text(a.str("summary"), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) } } }
        if (!x.isNull("results")) { val r = x.optJSONArray("results").objects(); if (r.isEmpty()) StateLine("No guide matches that. Try other words, ask the Assistant, or open a support request."); list("Results", r) }
        else { list("Popular guides", x.optJSONArray("popular").objects()); list("Frequently asked", x.optJSONArray("faq").objects()) }
    }
}

@Composable
fun SupportTicketsScreen(repo: Repo, onBack: () -> Unit, openTicket: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/support/tickets") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Support requests", onBack, busy, { load() }, sticky = { PrimaryButton("New request", { creating = true; msg = "" }, Modifier.fillMaxWidth()) }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        val ts = x.optJSONArray("tickets").objects()
        if (ts.isEmpty()) StateLine("No requests yet. Our team replies here and by notification.")
        ts.forEach { t -> Card621(Modifier.clickable { openTicket(t.str("ref")) }) {
            Row { Text(t.str("ref") + " · " + t.str("subject"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(t.str("status"), color = Brand.Primary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold) }
            Text("Updated " + t.str("updated_at").ifEmpty { t.str("created_at") }.take(16), color = Brand.Muted, fontSize = 12.sp)
        } }
    }
    if (creating) d?.let { x -> var subject by remember { mutableStateOf("") }; var body by remember { mutableStateOf("") }; var cat by remember { mutableStateOf("other") }; var retry by remember { mutableStateOf(false) }; var err by remember { mutableStateOf("") }; var sending by remember { mutableStateOf(false) }
        fun send(force: Boolean) { sending = true; err = ""; scope.launch {
            online { repo.session.fresh("POST", "/support/tickets", JSONObject().put("subject", subject.trim()).put("body", body.trim()).put("category", cat).put("force", force)) }
                .onSuccess { r -> creating = false; msg = r.str("message"); load(); openTicket(r.str("ref")) }
                .onFailure { e -> err = friendly(e); retry = (e as? ApiError)?.status == 400 }
            sending = false } }
        AlertDialog({ if (!sending) creating = false }, title = { Text("New support request") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { x.optJSONArray("categories").objects().forEach { c -> Pill(c.str("label"), cat == c.str("key"), { cat = c.str("key") }) } }
            OutlinedTextField(subject, { subject = it.take(140) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Subject") })
            OutlinedTextField(body, { body = it.take(4000) }, Modifier.fillMaxWidth(), minLines = 4, label = { Text("What happened?") })
            if (err.isNotEmpty()) Text(err, color = Brand.Danger, fontSize = 13.sp)
            if (retry) Text("If you already have an open request about this, you can reply there instead of opening a new one.", color = Brand.Muted, fontSize = 12.sp)
        } }, confirmButton = { TextButton({ send(retry) }, enabled = !sending && subject.trim().length >= 3 && body.trim().length >= 10) { Text(if (retry) "Send anyway" else "Send", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ creating = false }, enabled = !sending) { Text("Cancel") } })
    }
}

@Composable
fun SupportTicketScreen(repo: Repo, ref: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var t by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var rating by remember { mutableIntStateOf(0) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/support/tickets/" + android.net.Uri.encode(ref)) }.onSuccess { t = it.optJSONObject("ticket"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun act(a: String, b: JSONObject) { busy = true; scope.launch { online { repo.session.fresh("POST", "/support/tickets/" + android.net.Uri.encode(ref) + "/" + a, b) }.onSuccess { msg = it.str("message"); reply = ""; load() }.onFailure { msg = friendly(it) }; busy = false } }
    val x = t
    ScreenTemplate(ref, onBack, sticky = if (x?.optJSONObject("can")?.optBoolean("reply") == true) ({
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(reply, { reply = it.take(4000) }, Modifier.weight(1f), placeholder = { Text("Write a reply") }, maxLines = 4)
            PrimaryButton("Send", { act("reply", JSONObject().put("body", reply.trim())) }, enabled = reply.trim().isNotEmpty() && !busy, loading = busy)
        }
    }) else null) {
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Text(x.str("subject"), fontWeight = FontWeight.Bold, color = Brand.Ink); Text(x.str("status") + " · opened " + x.str("created_at").take(16), color = Brand.Muted, fontSize = 12.5.sp)
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        x.optJSONArray("events").objects().forEach { e ->
            val mine = e.str("who") == "You"
            if (e.str("kind") == "message" || e.str("kind") == "created") Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                Text(e.str("text"), color = if (mine) Color.White else Brand.Ink, fontSize = 14.sp, modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(14.dp)).background(if (mine) Brand.Primary else Color.White).border(1.dp, Brand.Line, RoundedCornerShape(14.dp)).padding(10.dp))
                Text(e.str("who") + " · " + e.str("at").take(16), color = Brand.Muted, fontSize = 11.sp)
            } else if (e.str("text").isNotEmpty()) Text("— " + e.str("text"), color = Brand.Muted, fontSize = 12.sp)
        }
        val can = x.optJSONObject("can") ?: JSONObject()
        if (can.optBoolean("close")) TextButton({ act("close", JSONObject()) }, enabled = !busy) { Text("My issue is solved · close", color = Brand.Primary) }
        if (can.optBoolean("rate")) Card621 {
            Text("How did we do?", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Row { (1..5).forEach { n -> Text(if (n <= rating) "★" else "☆", fontSize = 28.sp, color = Brand.Primary, modifier = Modifier.clickable { rating = n }.padding(4.dp)) } }
            TextButton({ act("rate", JSONObject().put("rating", rating)) }, enabled = rating > 0 && !busy) { Text("Send rating", color = Brand.Primary) }
        }
    }
}
