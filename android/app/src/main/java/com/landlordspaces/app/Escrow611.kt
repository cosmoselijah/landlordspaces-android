package com.landlordspaces.app

// v3.23.0 (website phase 611): Escrow & Service Holds and the Order Room, native. Same data as /account/escrow
// (GET /api/mobile/v1/escrow, /escrow/:ref). Every money action (release, refund) goes through the website's Wallet Engine,
// which checks it against the order's real state; the app never decides on its own that money moved.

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

data object EscrowRoute : Screen
data class EscrowRoomRoute(val ref: String) : Screen

@Composable
private fun E11Head(P: W10P, title: String, onBack: () -> Unit, onRefresh: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = P.ink) }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = P.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onRefresh) { Icon(Icons.Outlined.Refresh, "Refresh", tint = P.muted) }
    }
}

@Composable
fun EscrowScreen(repo: Repo, onBack: () -> Unit, openRoom: (String) -> Unit, openRequest: (String) -> Unit, openWeb: (String, String) -> Unit, openWallet: () -> Unit) {
    val P = if (isSystemInDarkTheme()) W10Dark else W10Light
    StatusBar(darkBackground = isSystemInDarkTheme())
    val scope = rememberCoroutineScope()
    var cur by rememberSaveable { mutableStateOf("NGN") }
    var tab by rememberSaveable { mutableStateOf("all") }
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/escrow?currency=$cur") }.onSuccess { d = it; error = "" }
        .onFailure { e -> error = if (e is ApiError && e.status == 404) "Escrow needs the latest website update. Please try again later." else friendly(e) } } }
    LaunchedEffect(cur) { load() }
    LaunchedEffect(Unit) { while (true) { delay(20_000); load() } }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        E11Head(P, "Escrow & Holds", onBack) { load() }
        Text("Money locked for P2P services, inspections and reservations. Released only when you confirm; returned to Available when a hold is cancelled.", color = P.muted, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("NGN", "GHS", "KES", "USD", "GBP").forEach { k -> val on = k == cur
                Text(k, color = if (on) Color.White else P.ink, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) P.teal else P.card).border(1.5.dp, if (on) P.teal else P.line, RoundedCornerShape(99.dp)).clickable { cur = k }.padding(horizontal = 12.dp, vertical = 6.dp)) }
        }
        if (error.isNotEmpty() && d == null) W10Card(P) { Text(error, color = P.bad); TextButton({ load() }) { Text("Try again", color = P.teal) } }
        val x = d
        if (x == null && error.isEmpty()) Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = P.teal) }
        if (x != null) {
            val counts = x.optJSONObject("counts")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0F766E)))).border(1.dp, Color(0x73F5C74A), RoundedCornerShape(18.dp)).padding(14.dp)) {
                    Text("Total Locked in Escrow", color = Color(0xFFBFF0E2), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(money2(x.optDouble("locked", 0.0), cur), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1)
                    Text("${counts?.optInt("all") ?: 0} active", color = Color(0xFFCDEEE6), fontSize = 11.sp)
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(P.card).border(1.5.dp, P.line, RoundedCornerShape(18.dp)).clickable { openWallet() }.padding(14.dp)) {
                    Text("Available Wallet Balance", color = P.muted, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(money2(x.optDouble("available", 0.0), cur), color = P.ink, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, style = Tnum, maxLines = 1)
                    Text("Open Wallet →", color = P.teal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("all" to "All", "p2p" to "P2P Services", "inspect" to "Inspections", "reservation" to "Reservations").forEach { (k, l) -> val on = tab == k
                    Text(l + " " + (counts?.optInt(k) ?: 0), color = if (on) Color.White else P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) P.teal else P.card).border(1.5.dp, if (on) P.teal else P.line, RoundedCornerShape(99.dp)).clickable { tab = k }.padding(horizontal = 14.dp, vertical = 8.dp)) }
            }
            val all = x.optJSONArray("holds").objects().filter { tab == "all" || it.str("type") == tab }
            val open = all.filter { it.optBoolean("open") }; val closed = all.filter { !it.optBoolean("open") }
            if (open.isEmpty()) W10Card(P) { Text("No money is held right now.", color = P.ink, fontWeight = FontWeight.Bold); Text("Fund a new hold below. Your money is locked only when you confirm.", color = P.muted, fontSize = 13.sp) }
            open.forEach { h -> E11Hold(P, h) { openRoom(h.str("ref")) } }
            if (closed.isNotEmpty()) { Text("Recently closed", color = P.muted, fontWeight = FontWeight.Bold, fontSize = 13.sp); closed.forEach { h -> E11Hold(P, h) { openRoom(h.str("ref")) } } }
            W10Card(P) {
                Text("Fund a new hold", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink)
                Text("Pay with Wallet Only, Split-Pay (Available first, the rest by card, bank transfer or USSD) or Card/Bank. Card and bank payments are confirmed by the provider, then locked in escrow.", color = P.muted, fontSize = 12.5.sp)
                E11Fund(P, "P2P Service · Express", "The nearest online professional accepts within seconds.") { openRequest("express") }
                E11Fund(P, "P2P Service · Normal", "Compare live prices and pick your professional.") { openRequest("pick") }
                E11Fund(P, "Property Inspection", "Book an inspector. The fee is held in escrow until you accept the report.") { openWeb("Property inspection", "/services/request?category=inspection") }
                E11Fund(P, "Reservation deposit", "Pick a home, then tap Reserve on it.") { openWeb("Reserve a home", "app:reserve") }
            }
            // v3.26.0: Dispute Center and My Reports
            W10Card(P) {
                Text("Something wrong with an order?", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = P.ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ openWeb("Dispute Center", "app:disputes") }) { Text("Dispute Center", color = P.teal, fontWeight = FontWeight.Bold) }
                    TextButton({ openWeb("My Reports", "app:reports") }) { Text("My Reports", color = P.teal, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun E11Hold(P: W10P, h: JSONObject, onClick: () -> Unit) {
    val type = h.str("type"); val open = h.optBoolean("open"); val st = h.str("status")
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(P.card).border(1.5.dp, P.line, RoundedCornerShape(18.dp)).clickable { onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(if (type == "p2p") P.waitBg else if (type == "inspect") P.actBg else P.soft), contentAlignment = Alignment.Center) {
            Icon(if (type == "p2p") Icons.Outlined.Work else if (type == "inspect") Icons.Outlined.ManageSearch else Icons.Outlined.Home, null, tint = if (type == "p2p") P.wait else if (type == "inspect") P.act else P.teal)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text((if (type == "p2p") "P2P SERVICE · " else "") + h.str("sub").uppercase(), color = P.teal, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
            Text(h.str("title"), color = P.ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            W10Badge(P, st, if (!open) "mut" else if (st.startsWith("Disputed")) "bad" else if (st.contains("ready") || st.startsWith("Done")) "act" else "wait")
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money2(h.optDouble("amount", 0.0), h.str("currency").ifEmpty { "NGN" }), color = P.ink, fontWeight = FontWeight.ExtraBold, style = Tnum)
            if (open) Text("Order Room →", color = P.teal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun E11Fund(P: W10P, title: String, sub: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.soft).clickable { onClick() }.padding(12.dp)) {
        Text(title, color = P.ink, fontWeight = FontWeight.Bold); Text(sub, color = P.muted, fontSize = 12.5.sp)
    }
}

@Composable
fun EscrowRoomScreen(repo: Repo, ref: String, onBack: () -> Unit, openWeb: (String, String) -> Unit, openOrder: (String) -> Unit) {
    val P = if (isSystemInDarkTheme()) W10Dark else W10Light
    StatusBar(darkBackground = isSystemInDarkTheme())
    val scope = rememberCoroutineScope()
    var r by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var ask by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/escrow/" + java.net.URLEncoder.encode(ref, "UTF-8")) }.onSuccess { r = it.optJSONObject("room"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(ref) { load() }
    LaunchedEffect(Unit) { while (true) { delay(8_000); load() } }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        E11Head(P, "Order Room", onBack) { load() }
        if (error.isNotEmpty() && r == null) W10Card(P) { Text(error, color = P.bad); TextButton({ load() }) { Text("Try again", color = P.teal) } }
        val x = r
        if (x == null && error.isEmpty()) Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = P.teal) }
        if (x != null) {
            val cur = x.str("currency").ifEmpty { "NGN" }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF0B5953), Color(0xFF0F766E)))).border(1.dp, Color(0x73F5C74A), RoundedCornerShape(22.dp)).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text((if (x.str("type") == "p2p") "P2P Service · " else "") + x.str("sub") + " · " + x.str("ref"), color = Color(0xFFBFF0E2), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(x.str("title"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Text(x.str("status") + (if (x.str("where").isNotEmpty()) " · " + x.str("where") else ""), color = Color(0xFFCDEEE6), fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text(money2(x.optDouble("amount", 0.0), cur), color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, style = Tnum)
                Text(x.str("escrow"), color = Color(0xFFFDE68A), fontSize = 12.sp)
            }
            // 4-step tracker
            val steps = x.optJSONArray("steps").objects()
            Row(Modifier.fillMaxWidth()) {
                steps.forEachIndexed { i, s ->
                    val st = s.str("state")
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(34.dp).clip(CircleShape).background(if (st == "done") P.teal else if (st == "bad") P.badBg else P.card)
                            .border(2.dp, if (st == "done") P.teal else if (st == "now") Gold2 else if (st == "bad") P.bad else P.line, CircleShape), contentAlignment = Alignment.Center) {
                            Text(if (st == "done") "✓" else "${i + 1}", color = if (st == "done") Color.White else if (st == "bad") P.bad else if (st == "now") P.wait else P.muted, fontWeight = FontWeight.ExtraBold)
                        }
                        Text(s.str("label"), color = if (st == "off") P.muted else P.ink, fontSize = 11.5.sp, fontWeight = if (st == "now") FontWeight.ExtraBold else FontWeight.Normal, textAlign = TextAlign.Center)
                    }
                }
            }
            // who and when
            W10Card(P) {
                val party = x.optJSONObject("party")
                Text(x.str("role").ifEmpty { party?.str("role") ?: "Professional" }, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink)
                if (party != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(party.str("name"), color = P.ink, fontWeight = FontWeight.Bold)
                        if (party.optBoolean("verified")) W10Badge(P, "Verified", "ok")
                        if (party.optDouble("rating", 0.0) > 0) Text("★ " + party.optDouble("rating"), color = P.muted, fontSize = 12.sp)
                    }
                    if (party.str("phone").isNotEmpty()) Text("Phone: " + party.str("phone"), color = P.muted, fontSize = 13.sp)
                } else Text(if (x.str("type") == "inspect") "An inspector takes the job once the agent accepts." else "Being matched. You are told the moment someone accepts.", color = P.muted, fontSize = 13.sp)
                x.optJSONObject("eta")?.let { e ->
                    val txt = if (e.has("minutes") && !e.isNull("minutes")) "${e.optInt("minutes")} min" + (if (!e.isNull("km")) " · ${e.optDouble("km")} km" else "") + (if (e.optBoolean("live")) " · live traffic" else "")
                              else if (e.str("visit").isNotEmpty()) "Visit " + e.str("visit") + (if (e.str("hold_until").isNotEmpty()) " · held until " + e.str("hold_until") else "") else ""
                    if (txt.isNotEmpty()) Text(txt, color = P.ink, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.soft).padding(12.dp))
                }
                TextButton({ if (x.str("type") == "p2p" && x.str("sub") != "Connect") openOrder(x.str("ref")) else openWeb(x.str("title"), x.str("live_url")) }) {
                    Text(if (x.str("type") == "p2p" && x.str("sub") != "Connect") "Open live map & full order →" else "Open details →", color = P.teal, fontWeight = FontWeight.Bold) }
                x.optJSONObject("report")?.let { rp -> TextButton({ openWeb("Inspection report", rp.str("url")) }) { Text("Read the inspection report →", color = P.teal) } }
            }
            // escrow actions, all through the Wallet Engine
            val can = x.optJSONObject("can")
            W10Card(P) {
                Text("Escrow", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink)
                if (x.str("note").isNotEmpty()) Text(x.str("note"), color = P.muted, fontSize = 13.sp)
                if (can?.optBoolean("release") == true) {
                    Button({ ask = "release" }, Modifier.fillMaxWidth().height(50.dp), enabled = !busy, shape = RoundedCornerShape(99.dp), colors = ButtonDefaults.buttonColors(containerColor = Gold2, contentColor = Color(0xFF2B1D00))) {
                        Text(x.str("release_label"), fontWeight = FontWeight.ExtraBold) }
                    if (x.str("release_note").isNotEmpty()) Text(x.str("release_note"), color = P.muted, fontSize = 12.sp)
                }
                if (can?.optBoolean("refund") == true) {
                    OutlinedButton({ ask = "refund" }, Modifier.fillMaxWidth().height(50.dp), enabled = !busy, shape = RoundedCornerShape(99.dp)) { Text(x.str("refund_label"), color = P.teal, fontWeight = FontWeight.Bold) }
                    x.optJSONObject("refund_preview")?.let { rp -> Text(money2(rp.optDouble("back", 0.0), cur) + " returns to your Available balance" + (if (rp.optDouble("keep", 0.0) > 0) ", " + money2(rp.optDouble("keep", 0.0), cur) + " goes to the agent as the late cancellation fee." else "."), color = P.muted, fontSize = 12.sp) }
                }
                if (can?.optBoolean("dispute") == true) TextButton({ ask = "dispute" }) { Text("Something wrong? Raise a dispute", color = P.bad, fontWeight = FontWeight.Bold) }
                // v3.28.0: the inspector's report for a Property Inspection
                if (ref.startsWith("RSV-", true) && x.optBoolean("inspect")) TextButton({ Nav621.open(InspectReportRoute(ref)) }) { Text("Inspection report", color = P.teal, fontWeight = FontWeight.Bold) }
                // v3.28.0: report the order or the person to the Report Center (service jobs by their LSC code)
                TextButton({ Nav621.open(if (ref.startsWith("LSC-", true)) ReportSubmitRoute("service", ref, ref) else ReportSubmitRoute("order", ref, ref)) }) { Text("Report an issue", color = P.muted) }
                if (can?.optBoolean("release") != true && can?.optBoolean("refund") != true && can?.optBoolean("dispute") != true) Text("No action is needed from you right now.", color = P.muted, fontSize = 13.sp)
                if (msg.isNotEmpty()) Text(msg, color = P.bad, fontSize = 13.sp)
            }
            // chat
            val chat = x.optJSONObject("chat")
            W10Card(P) {
                Text("Chat", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = P.ink)
                val msgs = chat?.optJSONArray("messages").objects()
                if (chat?.optBoolean("on") == true || msgs.isNotEmpty()) {
                    msgs.forEach { m -> val me = m.optBoolean("mine")
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = if (me) Arrangement.End else Arrangement.Start) {
                            Column(Modifier.widthIn(max = 280.dp).clip(RoundedCornerShape(14.dp)).background(if (me) P.teal.copy(alpha = 0.14f) else P.soft).padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(if (me) "You" else m.str("name"), color = P.muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(m.str("body"), color = P.ink, fontSize = 14.sp)
                                Text(m.str("at").drop(11).take(5), color = P.muted, fontSize = 10.sp)
                            }
                        }
                    }
                    if (chat?.optBoolean("on") == true) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(text, { text = it.take(2000) }, Modifier.weight(1f), placeholder = { Text("Type a message") }, singleLine = true)
                        Button({ val t = text.trim(); if (t.isEmpty()) return@Button; busy = true
                            scope.launch { online { repo.session.fresh("POST", "/escrow/" + java.net.URLEncoder.encode(ref, "UTF-8") + "/message", JSONObject().put("body", t)) }.onSuccess { text = ""; load() }.onFailure { msg = friendly(it) }; busy = false } },
                            enabled = !busy && text.isNotBlank(), colors = ButtonDefaults.buttonColors(containerColor = P.teal)) { Text("Send") }
                    }
                } else Text(if (x.str("type") == "p2p") "Chat opens once a professional accepts." else "Talk to the agent from your Messages.", color = P.muted, fontSize = 13.sp)
            }
        }
    }
    val x = r
    if (ask.isNotEmpty() && x != null) {
        val cur = x.str("currency").ifEmpty { "NGN" }; val amt = money2(x.optDouble("amount", 0.0), cur)
        AlertDialog(onDismissRequest = { ask = "" }, containerColor = P.card,
            title = { Text(when (ask) { "release" -> x.str("release_label"); "refund" -> x.str("refund_label"); else -> "Raise a dispute" }, color = P.ink, fontWeight = FontWeight.ExtraBold) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(when (ask) {
                    "release" -> if (x.str("type") == "reservation") "Your deposit of $amt moves into Deal Guard. " + x.str("release_note") else "$amt leaves escrow and is paid to your " + (if (x.str("type") == "inspect") "inspector" else "professional") + ". This cannot be undone."
                    "refund" -> x.optJSONObject("refund_preview")?.let { rp -> money2(rp.optDouble("back", 0.0), cur) + " returns to your Available balance." } ?: "$amt returns to your Available balance."
                    else -> "The money stays in escrow until our team decides. Tell us what went wrong."
                }, color = P.ink, fontSize = 14.sp)
                if (ask != "release") OutlinedTextField(reason, { reason = it.take(1000) }, Modifier.fillMaxWidth(), label = { Text(if (ask == "dispute") "What went wrong?" else "Reason (optional)") }, minLines = if (ask == "dispute") 3 else 1)
            } },
            confirmButton = { TextButton({
                val a = ask; ask = ""; busy = true; msg = ""
                scope.launch {
                    online { repo.session.fresh("POST", "/escrow/" + java.net.URLEncoder.encode(ref, "UTF-8") + "/" + a, JSONObject().put("reason", reason)) }
                        .onSuccess { reason = ""; msg = ""; load() }.onFailure { msg = friendly(it) }
                    busy = false
                }
            }, enabled = ask != "dispute" || reason.trim().length >= 10) { Text("Confirm", color = P.teal, fontWeight = FontWeight.ExtraBold) } },
            dismissButton = { TextButton({ ask = "" }) { Text("Go back", color = P.muted) } })
    }
}
