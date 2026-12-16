package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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

/** Landlordspaces Connect: my requests (inspectors, professionals, agents, house finding) and, for providers, my jobs.
 *  Directions open only for confirmed bookings, as on the website; the address of an unconfirmed job is never shown. */
@Composable
fun ConnectGlass(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, navigate: (MapTarget) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf("mine") }
    var mine by remember { mutableStateOf<List<JSONObject>?>(null) }
    var jobs by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    fun load() {
        error = ""
        scope.launch { online { repo.session.fresh("GET", "/connect/mine") }.onSuccess { mine = it.optJSONArray("rows").objects() }.onFailure { error = friendly(it) } }
        scope.launch { online { repo.session.fresh("GET", "/connect/jobs") }.onSuccess { jobs = it } }
    }
    LaunchedEffect(Unit) { load() }
    val isPro = jobs?.optBoolean("provider") == true

    val card: @Composable (JSONObject, Boolean) -> Unit = { x, job ->
        val dest = x.optJSONObject("destination")
        SolidPanel(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) {
                    Icon(when (x.str("dept")) { "inspect" -> Icons.Outlined.Search; "agent" -> Icons.Outlined.PersonSearch; else -> Icons.Outlined.Engineering }, null, tint = Brand.Primary)
                }
                Column(Modifier.weight(1f)) {
                    Text(x.str("category"), fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOf(x.str("when"), listOf(x.str("area"), x.str("city")).filter { it.isNotEmpty() }.joinToString(", ")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Brand.MintSoft).padding(horizontal = 8.dp, vertical = 3.dp)) { Text(x.str("label"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Brand.PrimaryDark, maxLines = 1) }
            }
            if (x.str("address").isNotEmpty()) Text(x.str("address"), fontSize = 13.sp, color = Brand.Ink)
            if (!job && x.str("provider").isNotEmpty()) Text("With " + x.str("provider"), fontSize = 12.5.sp, color = Brand.Muted)
            if (job && !x.isNull("km") && dest == null) Text("About " + x.optDouble("km") + " km away. The exact address shows once the booking is confirmed.", fontSize = 12.sp, color = Brand.Muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (dest != null) PrimaryButton("Directions", { navigate(MapTarget(x.str("category"), dest.str("address"), listOf(x.str("area"), x.str("city")).filter { it.isNotEmpty() }.joinToString(", "), "", dest.optDouble("lat"), dest.optDouble("lng"))) }, Modifier.weight(1f), icon = Icons.Outlined.Navigation)
                if (job && x.optBoolean("can_start")) PrimaryButton("Start job", { scope.launch { online { repo.session.fresh("POST", "/connect/jobs/" + x.str("ref") + "/start", JSONObject()) }.onSuccess { notice = it.optString("message"); load() }.onFailure { notice = friendly(it) } } }, Modifier.weight(1f))
                if (job && x.optBoolean("can_complete")) PrimaryButton("Mark complete", { scope.launch { online { repo.session.fresh("POST", "/connect/jobs/" + x.str("ref") + "/complete", JSONObject()) }.onSuccess { notice = it.optString("message"); load() }.onFailure { notice = friendly(it) } } }, Modifier.weight(1f))
            }
            Text("Open full details", color = Brand.Primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { openWeb("Landlordspaces Connect", x.str("web").ifEmpty { "/account/connect" }) }.padding(vertical = 4.dp))
        }
    }

    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                    Column(Modifier.weight(1f)) {
                        Text("Landlordspaces Connect", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Glass.Text)
                        Text("Inspectors, professionals, agents and house finding", fontSize = 12.5.sp, color = Glass.Text2)
                    }
                }
            }
            item { PrimaryButton("Request a service", { openWeb("Landlordspaces Connect", "/account/connect") }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Add) }
            if (isPro) item {
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(4.dp)) {
                    listOf("mine" to "My requests", "jobs" to "My jobs").forEach { (k, l) ->
                        Box(Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(11.dp)).background(if (tab == k) Brand.Primary else Color.Transparent).clickable { tab = k }, contentAlignment = Alignment.Center) {
                            Text(l, color = if (tab == k) Color.White else Glass.Text, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                        }
                    }
                }
            }
            if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (tab == "mine") {
                val m = mine
                if (m == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
                else if (m != null && m.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No requests yet", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Ask for an inspector, a professional or an agent to find you a house. Confirmed bookings get directions here.", color = Glass.Text2, fontSize = 13.sp) } }
                else if (m != null) items(m, key = { it.str("ref") }) { x -> card(x, false) }
            } else {
                val j = jobs
                val pending = j?.optJSONArray("pending").objects(); val current = j?.optJSONArray("current").objects()
                if (current.isNotEmpty()) { item { GlassSectionHead("Current jobs") }; items(current, key = { "c" + it.str("ref") }) { x -> card(x, true) } }
                if (pending.isNotEmpty()) { item { GlassSectionHead("Waiting for your answer") }; items(pending, key = { "p" + it.str("ref") }) { x -> card(x, true) } }
                if (current.isEmpty() && pending.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No jobs right now", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Requests matched to you appear here. Answer them on the website's Connect page.", color = Glass.Text2, fontSize = 13.sp) } }
            }
        }
    }
}
