package com.landlordspaces.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

/* phase 596 / v3.10.0: the member's own Referral page. Everything comes from the referral programme on the website:
 * code and invite link, earnings, the people referred, every reward, link visits and payout requests. */

data object ReferralRoute : Screen

private fun copy(ctx: Context, text: String) {
    try { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Landlordspaces", text)); Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show() } catch (e: Exception) { }
}
private fun shareLink(ctx: Context, link: String) {
    try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join me on Landlordspaces, the property marketplace you can trust: $link"), "Share your invite link")) } catch (e: Exception) { }
}

@Composable
fun ReferralScreen(repo: Repo, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("activity") }
    var payout by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    fun load() { error = ""; scope.launch { online { repo.session.fresh("GET", "/referral") }.onSuccess { d = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val x = d
    val cur = x?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Referral", "Invite people and earn when they list on Landlordspaces", onBack) }
            if (x == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (x != null && x.str("code").isEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text(x.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink); Text(x.str("message"), color = Glass.Text2, fontSize = 13.sp) } }
            if (x != null && x.str("code").isNotEmpty()) {
                if (!x.optBoolean("open")) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text("The programme is paused: new sign-ups are not linked for now. Your earnings and history stay here.", color = Brand.Warn, fontSize = 13.sp) } }
                item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Your referral code", color = Color(0xD9FFFFFF), fontSize = 13.sp)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(x.str("code"), color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                            IconButton({ copy(ctx, x.str("code")) }) { Icon(Icons.Outlined.ContentCopy, "Copy code", tint = Color.White) }
                        }
                        Text(x.str("link"), color = Color(0xD9FFFFFF), fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button({ shareLink(ctx, x.str("link")) }, Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand.Primary)) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Text("  Share link", fontWeight = FontWeight.Bold) }
                            OutlinedButton({ copy(ctx, x.str("link")) }, Modifier.weight(1f).height(46.dp), shape = RoundedCornerShape(14.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x80FFFFFF))) { Text("Copy link", color = Color.White, fontWeight = FontWeight.SemiBold) }
                        }
                        Text("People who sign up with your link get your code filled in and locked.", color = Color(0xCCFFFFFF), fontSize = 12.sp)
                    }
                }
                if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) } }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("Earned" to "earned", "Pending" to "pending", "Paid" to "paid", "Available" to "available").forEach { (l, k) ->
                            Column(Modifier.weight(1f).solid(RoundedCornerShape(16.dp)).padding(10.dp)) {
                                Text(l, fontSize = 11.5.sp, color = Glass.Text2)
                                Text(money2(x.optDouble(k, 0.0), cur), fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (k == "available") Brand.Primary else Brand.Ink, maxLines = 1)
                            }
                        }
                    }
                }
                item {
                    val min = x.optDouble("min_withdrawal", 0.0); val avail = x.optDouble("available", 0.0)
                    val pendingReq = x.optJSONArray("withdrawals").objects().any { it.str("status") == "pending" }
                    PrimaryButton(if (pendingReq) "Payout request in review" else "Request a payout", { payout = true }, Modifier.fillMaxWidth(), enabled = !pendingReq && avail >= min && avail > 0, icon = Icons.Outlined.Payments)
                    Text(if (pendingReq) "You have a request waiting. You can ask again once it is finished." else if (avail < min) "You can request a payout from " + money2(min, cur) + "." else x.str("processing_note"), fontSize = 12.sp, color = Glass.Text2, modifier = Modifier.padding(top = 6.dp))
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            val v = x.optJSONObject("visits")
                            listOf("${x.optInt("referred")}" to "People joined", "${v?.optInt("total") ?: 0}" to "Link visits", "${v?.optInt("today") ?: 0}" to "Visits today").forEach { (n, l) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(n, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text(l, fontSize = 11.5.sp, color = Glass.Text2) }
                            }
                        }
                        val series = x.optJSONObject("visits")?.optJSONArray("series").objects()
                        if (series.isNotEmpty()) {
                            Text("Link visits, last 14 days", fontSize = 12.sp, color = Glass.Text2, modifier = Modifier.padding(top = 6.dp))
                            val max = maxOf(1, series.maxOf { it.optInt("visits") })
                            Canvas(Modifier.fillMaxWidth().height(70.dp)) {
                                val w = size.width / series.size
                                series.forEachIndexed { i, p ->
                                    val h = (p.optInt("visits").toFloat() / max) * (size.height - 4f)
                                    drawRoundRect(Brand.Primary, Offset(i * w + w * 0.18f, size.height - maxOf(2f, h)), Size(w * 0.64f, maxOf(2f, h)), CornerRadius(4f, 4f))
                                }
                            }
                            Row(Modifier.fillMaxWidth()) { Text(series.first().str("date").takeLast(5), fontSize = 10.5.sp, color = Glass.Text2, modifier = Modifier.weight(1f)); Text("Today", fontSize = 10.5.sp, color = Glass.Text2) }
                        }
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Where your rewards came from", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        val b = x.optJSONObject("breakdown")
                        listOf("verified" to "Verified properties", "unverified" to "Other properties", "visits" to "Visits from your link").forEach { (k, l) ->
                            val o = b?.optJSONObject(k)
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(l + " (" + (o?.optInt("count") ?: 0) + ")", fontSize = 13.5.sp, color = Brand.Ink, modifier = Modifier.weight(1f)); Text(money2(o?.optDouble("amount", 0.0) ?: 0.0, cur), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink) }
                        }
                        val rates = x.optJSONArray("rates").objects()
                        if (rates.isNotEmpty()) {
                            HorizontalDivider(color = Brand.Line, modifier = Modifier.padding(vertical = 4.dp))
                            Text("How you earn", fontWeight = FontWeight.Bold, color = Brand.Ink)
                            rates.forEach { r -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { Text(r.str("label"), fontSize = 13.sp, color = Glass.Text2, modifier = Modifier.weight(1f)); Text(money2(r.optDouble("amount", 0.0), cur), fontSize = 13.sp, color = Brand.Primary, fontWeight = FontWeight.SemiBold) } }
                        }
                    }
                }
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("activity" to "All activity", "people" to "People (" + x.optJSONArray("people").objects().size + ")", "payouts" to "Payout requests").forEach { (k, t) -> GChip(t, tab == k) { tab = k } }
                    }
                }
                when (tab) {
                    "people" -> {
                        val people = x.optJSONArray("people").objects()
                        if (people.isEmpty()) item { Text("Nobody has joined with your link yet. Share it to get started.", color = Glass.Text2, fontSize = 13.sp) }
                        items(people) { p ->
                            Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Avatar("", p.str("name"), 38.dp)
                                Column(Modifier.weight(1f)) { Text(p.str("name"), fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text("Joined " + shortTime(p.str("joined")), fontSize = 12.sp, color = Glass.Text2) }
                                Text(p.optInt("live_listings").let { if (it == 1) "1 property" else "$it properties" }, fontSize = 12.5.sp, color = Brand.Primary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    "payouts" -> {
                        val ws = x.optJSONArray("withdrawals").objects()
                        if (ws.isEmpty()) item { Text("No payout requests yet.", color = Glass.Text2, fontSize = 13.sp) }
                        items(ws) { w ->
                            Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(money2(w.optDouble("amount", 0.0), w.str("currency")), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, modifier = Modifier.weight(1f))
                                    StatusTag(when (w.str("status")) { "paid" -> "Paid"; "rejected" -> "Declined"; else -> "In review" }, when (w.str("status")) { "paid" -> "completed"; "rejected" -> "failed"; else -> "pending" })
                                }
                                Text(w.str("method") + " · " + w.str("bank") + " · " + shortTime(w.str("at")) + " · Ref " + w.str("id"), fontSize = 12.sp, color = Glass.Text2)
                                if (w.str("reason").isNotEmpty()) Text("Reason: " + w.str("reason"), fontSize = 12.5.sp, color = Brand.Danger)
                                w.optJSONArray("history").objects().forEach { h -> Text("• " + shortTime(h.str("at")) + "  " + h.str("action").replace('_', ' ') + (if (h.str("note").isNotEmpty()) ": " + h.str("note") else ""), fontSize = 11.5.sp, color = Glass.Text2) }
                            }
                        }
                    }
                    else -> {
                        val act = x.optJSONArray("activity").objects()
                        if (act.isEmpty()) item { Text("No rewards yet. They appear here as soon as they are earned.", color = Glass.Text2, fontSize = 13.sp) }
                        items(act) { a ->
                            Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Icon(when (a.str("type")) { "signup" -> Icons.Outlined.PersonAdd; "catalog_visit" -> Icons.Outlined.Visibility; "listing_verified", "listing_upgrade" -> Icons.Outlined.Verified; else -> Icons.Outlined.HomeWork }, null, tint = Brand.Primary)
                                Column(Modifier.weight(1f)) { Text(a.str("note").ifEmpty { a.str("type").replace('_', ' ') }, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 2); Text(shortTime(a.str("at")), fontSize = 11.5.sp, color = Glass.Text2) }
                                Text("+" + money2(a.optDouble("amount", 0.0), cur), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Primary)
                            }
                        }
                    }
                }
            }
        }
    }
    if (payout && x != null) PayoutDialog(repo, x, { m -> payout = false; if (m.isNotEmpty()) { notice = m; load() } })
}

@Composable
private fun PayoutDialog(repo: Repo, x: JSONObject, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cur = x.str("currency").ifEmpty { "NGN" }
    val methods = x.optJSONArray("methods").strings()
    var amount by remember { mutableStateOf(Math.floor(x.optDouble("available", 0.0)).toLong().toString()) }
    var method by remember { mutableStateOf(methods.firstOrNull() ?: "") }
    var bankName by remember { mutableStateOf("") }
    var acct by remember { mutableStateOf("") }
    var acctName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val key = remember { "rw" + UUID.randomUUID().toString().replace("-", "") }
    AlertDialog(onDismissRequest = { if (!busy) onClose("") }, title = { Text("Request a payout", fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Available: " + money2(x.optDouble("available", 0.0), cur), fontSize = 13.sp, color = Brand.Muted)
            LsField(amount, { v -> amount = v.filter { it.isDigit() || it == '.' } }, "Amount ($cur)", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (methods.size > 1) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { methods.forEach { m -> FilterChip(method == m, { method = m }, { Text(m) }) } }
            LsField(bankName, { bankName = it }, "Bank name")
            LsField(acct, { v -> acct = v.filter { it.isLetterOrDigit() }.take(34) }, "Account number", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
            LsField(acctName, { acctName = it }, "Account name")
            Text("Our team reviews each request before paying. " + x.str("processing_note"), fontSize = 12.sp, color = Brand.Muted)
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
        }
    }, confirmButton = {
        TextButton({
            busy = true; error = ""
            scope.launch {
                online { repo.session.fresh("POST", "/referral/withdraw", JSONObject().put("amount", amount).put("method", method).put("bank_name", bankName).put("account_number", acct).put("account_name", acctName).put("idempotency_key", key)) }
                    .onSuccess { busy = false; onClose(it.optString("message", "Request sent.")) }.onFailure { e -> busy = false; error = friendly(e) }
            }
        }, enabled = !busy && amount.isNotEmpty() && bankName.isNotBlank() && acct.isNotBlank() && acctName.isNotBlank()) { Text(if (busy) "Sending…" else "Send request", color = Brand.Primary, fontWeight = FontWeight.Bold) }
    }, dismissButton = { TextButton({ onClose("") }, enabled = !busy) { Text("Cancel", color = Brand.Muted) } })
}
