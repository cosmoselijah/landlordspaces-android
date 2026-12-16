package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.8.0: an agent's or landlord's public profile, inside the app. Only what they chose to make public is shown. */

data class PersonRoute(val id: Int) : Screen

@Composable
fun PersonScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf<JSONObject?>(null) }
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    fun load() {
        error = ""
        scope.launch { online { repo.session.open("GET", "/people/$id") }.onSuccess { p = it.optJSONObject("person") }.onFailure { error = friendly(it) } }
        scope.launch { online { repo.listings("", "", "", "newest", "", 1, "&owner=$id") }.onSuccess { rows = it.first } }
    }
    LaunchedEffect(id) { load() }
    fun toggle(l: Listing) { l.saved = !l.saved; rows = rows.toList(); scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; rows = rows.toList() } } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(p?.str("name") ?: "Profile", p?.str("type_label") ?: "", onBack) }
            if (p == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            p?.let { x ->
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Avatar(img(x.str("avatar")), x.str("name"), 60.dp)
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(x.str("name"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink)
                                    if (x.optBoolean("verified")) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 5.dp).size(18.dp), tint = Brand.Primary)
                                }
                                Text(x.str("headline"), fontSize = 13.sp, color = Glass.Text2)
                                if (x.str("area").isNotEmpty()) Text(x.str("area"), fontSize = 12.5.sp, color = Glass.Text2)
                            }
                        }
                        if (x.str("badge").isNotEmpty()) Text(x.str("badge"), fontSize = 12.5.sp, color = Brand.Primary, fontWeight = FontWeight.SemiBold)
                        val st = x.optJSONObject("stats")
                        if (st != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            listOf(st.optInt("active") to "Live listings", st.optInt("verified_listings") to "Verified", st.optInt("closed") to "Let or sold").forEach { (n, l) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("$n", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink); Text(l, fontSize = 11.5.sp, color = Glass.Text2) }
                            }
                        }
                        if (x.str("bio").isNotEmpty()) Text(x.str("bio"), fontSize = 13.5.sp, color = Brand.Ink)
                        val spec = x.optJSONArray("specialties").strings(); val areas = x.optJSONArray("areas").strings()
                        if (spec.isNotEmpty()) Text("Specialties: " + spec.joinToString(", "), fontSize = 12.5.sp, color = Glass.Text2)
                        if (areas.isNotEmpty()) Text("Areas: " + areas.joinToString(", "), fontSize = 12.5.sp, color = Glass.Text2)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (x.str("phone").isNotEmpty()) OutlinedButton({ openDialer(ctx, x.str("phone")) }, Modifier.weight(1f)) { Icon(Icons.Outlined.Call, null, Modifier.size(16.dp), tint = Brand.Primary); Text("  Call", color = Brand.Primary) }
                            if (x.str("whatsapp").isNotEmpty()) OutlinedButton({ openWhatsApp(ctx, x.str("whatsapp")) }, Modifier.weight(1f)) { Icon(Icons.Outlined.Chat, null, Modifier.size(16.dp), tint = Brand.Primary); Text("  WhatsApp", color = Brand.Primary) }
                        }
                        Text("To message about a property, open one of the listings below.", fontSize = 12.sp, color = Glass.Text2)
                    }
                }
                item { GlassSectionHead("Listings (${rows.size})") }
                if (rows.isEmpty()) item { Text("No live listings right now.", color = Glass.Text2, fontSize = 13.sp) }
                items(rows, key = { it.id }) { l -> RowCard(l, { openListing(l.id) }, { toggle(l) }) }
            }
        }
    }
}

fun openDialer(ctx: android.content.Context, phone: String) {
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' }))) } catch (e: Exception) { }
}
fun openWhatsApp(ctx: android.content.Context, phone: String) {
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/" + phone.filter { it.isDigit() }))) } catch (e: Exception) { }
}
