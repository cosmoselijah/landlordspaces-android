package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

data object ViewingsRoute : Screen

/** v3.17.0: property viewings (inspections), natively. "My viewings" are the ones I booked; "Requests" are on my properties. */
@Composable
fun ViewingsScreen(repo: Repo, onBack: () -> Unit, openListing: (String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(repo.session.peek("/inspections")?.optJSONArray("inspections").objects()) }
    var loading by remember { mutableStateOf(rows.isEmpty()) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("guest") }
    var ask by remember { mutableStateOf<Pair<JSONObject, String>?>(null) }
    var reason by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    fun load() { scope.launch { loading = rows.isEmpty(); online { repo.session.call("GET", "/inspections") }.onSuccess { rows = it.optJSONArray("inspections").objects(); error = "" }.onFailure { if (rows.isEmpty()) error = friendly(it) }; loading = false } }
    fun act(i: JSONObject, what: String, body: JSONObject = JSONObject()) {
        scope.launch {
            online { repo.session.fresh("POST", "/inspections/${i.optInt("id")}/$what", body) }
                .onSuccess { notice = when (what) { "accept" -> "Accepted. The visitor has been told."; "decline" -> "Declined. The visitor has been told."; "confirm" -> "Confirmed. See you there."; else -> "Cancelled." }; load() }
                .onFailure { notice = friendly(it) }
        }
    }
    LaunchedEffect(Unit) { load() }
    LaunchedEffect(Unit) { if (rows.any { it.str("role") == "host" } && rows.none { it.str("role") == "guest" }) tab = "host" }
    val shown = rows.filter { it.str("role") == tab }
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(loading && rows.isNotEmpty(), { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { BackTitle("Viewings", "Property inspections you booked, and requests on your properties", onBack) }
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFEFF3F2)).padding(4.dp)) {
                        listOf("guest" to "My viewings", "host" to "Requests").forEach { (k, l) ->
                            val n = rows.count { it.str("role") == k && it.optJSONObject("can")?.optBoolean("cancel") == true }
                            Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (tab == k) Color.White else Color.Transparent).clickable { tab = k }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                Text(l + if (n > 0) " ($n)" else "", fontWeight = if (tab == k) FontWeight.Bold else FontWeight.Medium, color = if (tab == k) Brand.Primary else Glass.Text2, fontSize = 14.sp)
                            }
                        }
                    }
                }
                if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.5.sp) } }
                if (loading && rows.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) } }
                if (error.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
                if (!loading && error.isEmpty() && shown.isEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text(if (tab == "guest") "You have not booked any viewings yet. Open a property and tap Book a viewing." else "No viewing requests on your properties yet.", color = Glass.Text2, fontSize = 14.sp) } }
                items(shown, key = { it.optInt("id") }) { i ->
                    val can = i.optJSONObject("can") ?: JSONObject()
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().clickable { openListing(i.str("slug").ifEmpty { i.optInt("property_id").toString() }) }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AsyncImage(model = img(i.str("cover")), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(78.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(i.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(i.str("area"), fontSize = 12.5.sp, color = Glass.Text2)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Icon(Icons.Outlined.CalendarMonth, null, Modifier.size(15.dp), tint = Brand.Primary); Text(i.str("date"), fontSize = 13.sp, color = Brand.Ink)
                                    Icon(Icons.Outlined.Schedule, null, Modifier.size(15.dp), tint = Brand.Primary); Text(i.str("time"), fontSize = 13.sp, color = Brand.Ink)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill(i.str("status"))
                            Text((if (tab == "host") "Visitor: " else "Host: ") + i.str("other") + " · " + i.str("ref"), fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (i.str("reason").isNotEmpty()) Text("Reason: " + i.str("reason"), fontSize = 12.5.sp, color = Glass.Text2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (can.optBoolean("accept")) Button({ act(i, "accept") }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Primary), shape = RoundedCornerShape(20.dp)) { Text("Accept") }
                            if (can.optBoolean("confirm")) Button({ act(i, "confirm") }, colors = ButtonDefaults.buttonColors(containerColor = Brand.Primary), shape = RoundedCornerShape(20.dp)) { Text("I'll attend") }
                            if (can.optBoolean("decline")) OutlinedButton({ reason = ""; ask = i to "decline" }, shape = RoundedCornerShape(20.dp)) { Text("Decline") }
                            if (can.optBoolean("cancel")) TextButton({ reason = ""; ask = i to "cancel" }) { Text("Cancel", color = Brand.Danger) }
                        }
                    }
                }
                item { Spacer(Modifier.height(40.dp)) }
            }
        }
    }
    ask?.let { (i, what) ->
        AlertDialog(onDismissRequest = { ask = null },
            title = { Text(if (what == "decline") "Decline this viewing?" else "Cancel this viewing?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Say why, so the other person understands.", fontSize = 14.sp); LsField(reason, { reason = it }, "Reason") } },
            confirmButton = { TextButton({ val r = reason.trim(); if (r.length >= 5) { ask = null; act(i, what, JSONObject().put("reason", r)) } }) { Text(if (what == "decline") "Decline" else "Cancel viewing", color = Brand.Danger) } },
            dismissButton = { TextButton({ ask = null }) { Text("Back") } })
    }
}

@Composable
private fun StatusPill(s: String) {
    val (label, bg, fg) = when (s) {
        "requested" -> Triple("Waiting for host", Color(0xFFFFF4D6), Color(0xFF9A6700))
        "accepted" -> Triple("Accepted", Color(0xFFE7F6EF), Color(0xFF087D59))
        "rescheduled" -> Triple("New time suggested", Color(0xFFFFF4D6), Color(0xFF9A6700))
        "confirmed" -> Triple("Confirmed", Color(0xFFE7F6EF), Color(0xFF087D59))
        "completed" -> Triple("Done", Color(0xFFEFF3F2), Color(0xFF4A5A54))
        "rejected" -> Triple("Declined", Color(0xFFFDECEA), Color(0xFFB42318))
        "cancelled" -> Triple("Cancelled", Color(0xFFFDECEA), Color(0xFFB42318))
        "no_show", "agent_no_show" -> Triple("Missed", Color(0xFFFDECEA), Color(0xFFB42318))
        else -> Triple(s.replaceFirstChar { it.uppercase() }, Color(0xFFEFF3F2), Color(0xFF4A5A54))
    }
    Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp))
}
