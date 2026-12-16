package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

private fun tone(status: String): Pair<Color, Color> = when (status) {
    "released", "auto_released" -> Brand.SuccessSoft to Brand.Success
    "disputed" -> Color(0xFFFEE2E2) to Brand.Danger
    "refunded", "cancelled" -> Color(0xFFEEF2F2) to Brand.Muted
    "held", "visited" -> Brand.MintSoft to Brand.PrimaryDark
    else -> Brand.WarnSoft to Brand.Warn
}

@Composable
internal fun StatusTag(text: String, status: String) {
    val (bg, fg) = tone(status)
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) { Text(text, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
internal fun BackTitle(title: String, sub: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Glass.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, fontSize = 12.5.sp, color = Glass.Text2)
        }
    }
}

/** Deals and protected deposits: every status comes from the records; nothing is shown as held, paid or released unless the server says so. */
@Composable
fun DealsGlass(repo: Repo, onBack: () -> Unit, openDeal: (Int) -> Unit, openDeposit: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { error = ""; online { repo.session.fresh("GET", "/deals") }.onSuccess { data = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val paying = data?.optJSONArray("paying").objects()
    val receiving = data?.optJSONArray("receiving").objects()
    val deposits = data?.optJSONArray("deposits").objects()
    val row: @Composable (String, String, String, String, () -> Unit) -> Unit = { title, sub, amount, status, click ->
        Row(Modifier.fillMaxWidth().solid(RoundedCornerShape(14.dp)).clickable { click() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sub, fontSize = 12.sp, color = Brand.Muted, maxLines = 1)
                Box(Modifier.padding(top = 4.dp)) { StatusTag(statusWord(status), status) }
            }
            Text(amount, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Brand.Ink)
            Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Deals & deposits", "Deal Guard holds the money until the deal is done", onBack) }
            if (data == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (data != null && paying.isEmpty() && receiving.isEmpty() && deposits.isEmpty()) item {
                GlassPanel(Modifier.fillMaxWidth()) { Text("No deals yet", fontWeight = FontWeight.Bold, color = Glass.Text); Text("When you pay for a property through Deal Guard, or hold a protected deposit, it shows here with every step.", color = Glass.Text2, fontSize = 13.sp) }
            }
            if (paying.isNotEmpty()) { item { GlassSectionHead("You are paying") }; items(paying, key = { "p" + it.optInt("id") }) { d -> row(d.str("title"), d.str("city"), money2(d.optDouble("amount", 0.0), d.str("currency")), d.str("status")) { openDeal(d.optInt("id")) } } }
            if (receiving.isNotEmpty()) { item { GlassSectionHead("You are receiving") }; items(receiving, key = { "r" + it.optInt("id") }) { d -> row(d.str("title"), d.str("city"), money2(d.optDouble("amount", 0.0), d.str("currency")), d.str("status")) { openDeal(d.optInt("id")) } } }
            if (deposits.isNotEmpty()) { item { GlassSectionHead("Protected deposits") }; items(deposits, key = { "e" + it.optInt("id") }) { e -> row(e.str("title").ifEmpty { "Deposit" }, if (e.str("role") == "owner") "You are the owner" else "You are the tenant", money2(e.optDouble("amount", 0.0), e.str("currency")), e.str("status")) { openDeposit(e.optInt("id")) } } }
        }
    }
}

private fun statusWord(s: String) = when (s) {
    "awaiting_payment", "pending" -> "Waiting for payment"; "held" -> "Held"; "visited" -> "Visit done"; "released" -> "Released"; "auto_released" -> "Released"
    "disputed" -> "Disputed"; "refunded" -> "Refunded"; "cancelled" -> "Cancelled"; else -> s.replace('_', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
private fun Step(label: String, sub: String, state: Int) { // 2 done, 1 now, 0 later
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(when (state) { 2 -> Brand.Success; 1 -> Brand.Gold; else -> Color(0xFFE2E8EE) }), contentAlignment = Alignment.Center) {
            if (state == 2) Icon(Icons.Outlined.Check, null, Modifier.size(15.dp), tint = Color.White)
        }
        Column { Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Brand.Ink); if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, color = Brand.Muted) }
    }
}

/** One deal (Deal Guard) or one protected deposit. The actions offered are the ones the server allows for this person now. */
@Composable
fun DealDetailGlass(repo: Repo, id: Int, deposit: Boolean, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember(id) { mutableStateOf<JSONObject?>(null) }
    var error by remember(id) { mutableStateOf("") }
    var notice by remember(id) { mutableStateOf("") }
    var ask by remember(id) { mutableStateOf("") } // "confirm" | "dispute" | "visit"
    val base = if (deposit) "/deposits/$id" else "/deals/$id"
    fun load() { scope.launch { error = ""; online { repo.session.fresh("GET", base) }.onSuccess { data = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(id) { load() }
    val item = data?.optJSONObject(if (deposit) "deposit" else "deal")
    val acts = data?.optJSONObject("actions")
    val status = item?.str("status") ?: ""

    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(if (deposit) "Protected deposit" else "Deal Guard", item?.str("title") ?: "", onBack) }
            if (item == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (item != null) {
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        StatusTag(item.str("status_text"), status)
                        Text(money2(item.optDouble("amount", 0.0), item.str("currency")), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                        if (deposit) Text("Owner: " + item.str("owner") + " · Tenant: " + item.str("tenant"), fontSize = 12.5.sp, color = Brand.Muted)
                        else Text("Client: " + item.str("client") + " · Agent: " + item.str("agent"), fontSize = 12.5.sp, color = Brand.Muted)
                        if (!deposit && item.str("role") == "agent" && !item.isNull("payout")) Text("Your payout after commission and fee: " + money2(item.optDouble("payout", 0.0), item.str("currency")), fontSize = 12.5.sp, color = Brand.Ink)
                        if (deposit && item.str("release_at").isNotEmpty() && status == "held") Text("Release date: " + shortTime(item.str("release_at")), fontSize = 12.5.sp, color = Brand.Ink)
                        if (item.str("dispute_reason").isNotEmpty()) Text("Dispute: " + item.str("dispute_reason"), fontSize = 12.5.sp, color = Brand.Danger)
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Steps", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink)
                        val done = status in listOf("released", "auto_released", "refunded")
                        if (deposit) {
                            Step("Paid and held", item.str("held_at").let { if (it.isEmpty()) "" else shortTime(it) }, if (status == "pending") 1 else 2)
                            if (status == "disputed") Step("Disputed: money frozen", "Our team decides", 1)
                            Step(if (status == "refunded") "Refunded" else "Released", "", if (done) 2 else 0)
                        } else {
                            Step("Paid and held by Deal Guard", "", if (status == "awaiting_payment") 1 else 2)
                            Step("Visit recorded", item.str("visit_at").let { if (it.isEmpty()) "" else shortTime(it) }, if (item.str("visit_at").isNotEmpty()) 2 else if (status == "held") 1 else 0)
                            if (status == "disputed") Step("Disputed: money frozen", "Our team decides", 1)
                            Step(if (status == "refunded") "Refunded to the client" else "Released to the agent", item.str("released_at").let { if (it.isEmpty()) "" else shortTime(it) }, if (done) 2 else if (status == "visited") 1 else 0)
                        }
                    }
                }
                val note = data?.str("release_note") ?: ""
                if (note.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(note, color = Glass.Text, fontSize = 13.sp) } }
                if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) } }
                if (acts != null) item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (acts.optBoolean("visit")) PrimaryButton("The visit took place", { ask = "visit" }, Modifier.fillMaxWidth())
                        if (acts.optBoolean("confirm")) PrimaryButton(if (deposit) "Confirm and release the deposit" else "Approve the release", { ask = "confirm" }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Shield)
                        if (acts.optBoolean("dispute")) Row(Modifier.fillMaxWidth().height(48.dp).glass(RoundedCornerShape(24.dp)).clickable { ask = "dispute" }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Text("Something went wrong: open a dispute", color = Glass.Text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (!deposit) {
                    val events = data?.optJSONArray("events").objects()
                    if (events.isNotEmpty()) item {
                        GlassPanel(Modifier.fillMaxWidth()) {
                            Text("History", fontWeight = FontWeight.ExtraBold, color = Glass.Text)
                            events.forEach { e -> Text(shortTime(e.str("at")) + " · " + e.str("type").replace('.', ' ') + (if (e.str("detail").isNotEmpty()) " · " + e.str("detail") else ""), color = Glass.Text2, fontSize = 12.5.sp) }
                        }
                    }
                }
            }
        }
    }
    if (ask.isNotEmpty()) ActionDialog(repo, base, ask, deposit, { ask = "" }) { msg -> ask = ""; notice = msg; load() }
}

@Composable
private fun ActionDialog(repo: Repo, base: String, act: String, deposit: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val key = remember { "d" + UUID.randomUUID().toString().replace("-", "") }
    val title = when (act) { "visit" -> "Record the visit"; "confirm" -> if (deposit) "Release the deposit?" else "Approve the release?"; else -> "Open a dispute" }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (act) {
                    "visit" -> Text("Confirm that the visit to the property happened. This is recorded in the deal.", fontSize = 13.5.sp)
                    "confirm" -> Text(if (deposit) "The deposit is paid out to the owner. Only do this if you have moved in and everything is as agreed. This cannot be undone." else "The payment is released to the agent. Only do this if the deal is done as agreed. This cannot be undone.", fontSize = 13.5.sp)
                    else -> { Text("The money stays frozen while our team looks at what happened. Tell us what went wrong.", fontSize = 13.5.sp); LsField(reason, { reason = it }, "What went wrong (at least a sentence)", singleLine = false, minLines = 3) }
                }
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton({
                busy = true; error = ""
                val body = JSONObject().put("idempotency_key", key); if (act == "dispute") body.put("reason", reason.trim())
                scope.launch {
                    online { repo.session.fresh("POST", "$base/$act", body) }.onSuccess { r -> busy = false; onDone(r.optString("message", "Done.")) }.onFailure { e -> busy = false; error = friendly(e) }
                }
            }, enabled = !busy && (act != "dispute" || reason.trim().length >= 10)) {
                Text(if (busy) "Please wait…" else when (act) { "visit" -> "Record visit"; "confirm" -> "Release"; else -> "Open dispute" }, color = if (act == "dispute") Brand.Danger else Brand.Primary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel", color = Brand.Muted) } })
}
