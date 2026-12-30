package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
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
fun PersonScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (Int) -> Unit, openShowroom: () -> Unit = {}, openChat: (Int) -> Unit = {}) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var p by remember { mutableStateOf<JSONObject?>(null) }
    var rows by remember { mutableStateOf<List<Listing>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    // v3.27.0: contact hierarchy: one main action, then compact Call / WhatsApp; the property is chosen for an enquiry or viewing
    var pickFor by remember { mutableStateOf("") }
    var enquire by remember { mutableStateOf(0) }
    var view by remember { mutableStateOf(0) }
    var note by remember { mutableStateOf("") }
    fun load() {
        error = ""
        scope.launch { online { repo.session.open("GET", "/people/$id") }.onSuccess { p = it.optJSONObject("person") }.onFailure { error = friendly(it) } }
        scope.launch { online { repo.listings("", "", "", "newest", "", 1, "&owner=$id") }.onSuccess { rows = it.first } }
    }
    LaunchedEffect(id) { load() }
    fun toggle(l: Listing) { l.saved = !l.saved; rows = rows.toList(); scope.launch { online { repo.toggleSave(l.id) }.onSuccess { l.saved = it; rows = rows.toList() } } }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { BackTitle(p?.str("name") ?: "Profile", p?.str("type_label") ?: "", onBack) }
                    // v3.20.0: share the canonical website address; it opens this profile in the app for people who have it
                    p?.let { x -> GlassIconButton(Icons.Outlined.Share, "Share profile", { shareText(ctx, x.str("name") + " on Landlordspaces\n" + SITE + (if (x.str("web").length > 8) x.str("web") else "/u/$id")) }) }
                }
            }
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
                            listOf(st.optInt("active") to "Live properties", st.optInt("verified_listings") to "Verified", st.optInt("closed") to "Let or sold").forEach { (n, l) ->
                                Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("$n", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink); Text(l, fontSize = 11.5.sp, color = Glass.Text2) }
                            }
                        }
                        if (x.str("bio").isNotEmpty()) Text(x.str("bio"), fontSize = 13.5.sp, color = Brand.Ink)
                        val spec = x.optJSONArray("specialties").strings(); val areas = x.optJSONArray("areas").strings()
                        if (spec.isNotEmpty()) Text("Specialties: " + spec.joinToString(", "), fontSize = 12.5.sp, color = Glass.Text2)
                        if (areas.isNotEmpty()) Text("Areas: " + areas.joinToString(", "), fontSize = 12.5.sp, color = Glass.Text2)
                        val tr = x.optJSONObject("trust")
                        if (tr != null) Text(if (tr.optBoolean("show_score")) "Trust score " + tr.optInt("score") + "/100 · " + tr.str("band") else tr.str("label"),
                            fontSize = 12.5.sp, color = if (tr.optBoolean("show_score")) Brand.Primary else Glass.Text2, fontWeight = FontWeight.SemiBold)
                        if (!x.isNull("response_mins")) Text("Typically replies within " + x.optInt("response_mins").let { m -> if (m < 60) "$m min" else if (m < 1440) "${m / 60} hr" else "${m / 1440} days" }, fontSize = 12.sp, color = Glass.Text2)
                        val live = rows.isNotEmpty()
                        if (live) Button({ if (rows.size == 1) enquire = rows[0].id else pickFor = "enquire" }, Modifier.fillMaxWidth().height(48.dp), colors = ButtonDefaults.buttonColors(containerColor = Brand.Primary), shape = RoundedCornerShape(24.dp)) {
                            Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(18.dp)); Text("  Send enquiry", fontWeight = FontWeight.Bold)
                        } else Text("No active properties to enquire about right now.", fontSize = 12.5.sp, color = Glass.Text2)
                        if (x.str("phone").isNotEmpty() || x.str("whatsapp").isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (x.str("phone").isNotEmpty()) OutlinedButton({ openDialer(ctx, x.str("phone")) }, Modifier.weight(1f).height(40.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Outlined.Call, null, Modifier.size(16.dp), tint = Brand.Primary); Text("  Call", color = Brand.Primary, fontSize = 13.sp) }
                            if (x.str("whatsapp").isNotEmpty()) OutlinedButton({ openWhatsApp(ctx, x.str("whatsapp")) }, Modifier.weight(1f).height(40.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Icon(Icons.Outlined.Chat, null, Modifier.size(16.dp), tint = Brand.Primary); Text("  WhatsApp", color = Brand.Primary, fontSize = 13.sp) }
                        } else Text("Phone and WhatsApp are shared once the Lister accepts your enquiry.", fontSize = 12.sp, color = Glass.Text2)
                        if (live && x.optBoolean("can_view", true)) Text("Schedule a viewing", color = Brand.Primary, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { if (rows.size == 1) view = rows[0].id else pickFor = "view" }.padding(vertical = 6.dp))
                        if (note.isNotEmpty()) Text(note, fontSize = 12.5.sp, color = Brand.PrimaryDark)
                        if ((x.optJSONObject("stats")?.optInt("active") ?: rows.size) > 0) Button(openShowroom, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Brand.Deep), shape = RoundedCornerShape(22.dp)) { Icon(Icons.Outlined.AutoStories, null, Modifier.size(18.dp)); Text("  Browse as a catalogue", fontWeight = FontWeight.Bold) } // v3.18.0
                    }
                }
                item { GlassSectionHead("Properties (${rows.size})") }
                if (rows.isEmpty()) item { Text("No live properties right now.", color = Glass.Text2, fontSize = 13.sp) }
                items(rows, key = { it.id }) { l -> RowCard(l, { openListing(l.id) }, { toggle(l) }) }
                // v3.27.0: a quiet report link at the bottom
                item { Text("Report this profile", color = Glass.Text2, fontSize = 12.5.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    modifier = Modifier.fillMaxWidth().clickable { Nav621.open(ReportSubmitRoute("user", id.toString())) }.padding(vertical = 14.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
        }
    }
    if (pickFor.isNotEmpty()) AlertDialog({ pickFor = "" }, title = { Text(if (pickFor == "view") "Which property do you want to view?" else "Which property is it about?") },
        text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll2()) { rows.forEach { l ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { if (pickFor == "view") view = l.id else enquire = l.id; pickFor = "" }.padding(vertical = 10.dp)) {
                Text(l.title, fontWeight = FontWeight.SemiBold, maxLines = 2); Text(l.priceText + (if (l.area.isNotEmpty()) " · " + l.area else ""), fontSize = 12.5.sp, color = Brand.Muted) } } } },
        confirmButton = {}, dismissButton = { TextButton({ pickFor = "" }) { Text("Cancel") } })
    if (enquire > 0) EnquiryDialog(repo, enquire, { enquire = 0 }) { cid -> enquire = 0; if (cid > 0) openChat(cid) }
    if (view > 0) ViewingDialog(repo, view, { view = 0 }) { msg -> view = 0; note = msg }
}

fun openDialer(ctx: android.content.Context, phone: String) {
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:" + phone.filter { it.isDigit() || it == '+' }))) } catch (e: Exception) { }
}
fun openWhatsApp(ctx: android.content.Context, phone: String) {
    try { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://wa.me/" + phone.filter { it.isDigit() }))) } catch (e: Exception) { }
}

/* v3.9.0: a help guide from the website's knowledge base, read inside the app. */
data class GuideRoute(val slug: String) : Screen

@Composable
fun GuideScreen(repo: Repo, slug: String, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var g by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { error = ""; scope.launch { online { repo.session.open("GET", "/guides/" + java.net.URLEncoder.encode(slug, "UTF-8")) }.onSuccess { g = it.optJSONObject("guide") }.onFailure { error = friendly(it) } } }
    LaunchedEffect(slug) { load() }
    Box(Modifier.fillMaxSize().glassBackground()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll2().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BackTitle(g?.str("title") ?: "Guide", g?.str("summary") ?: "", onBack)
            if (g == null && error.isEmpty()) Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) }
            if (error.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) }
            g?.let { x ->
                SolidPanel(Modifier.fillMaxWidth()) {
                    androidx.compose.ui.viewinterop.AndroidView(factory = { c ->
                        android.widget.TextView(c).apply { setTextColor(0xFF0F172A.toInt()); textSize = 15f; setLineSpacing(0f, 1.25f); movementMethod = android.text.method.LinkMovementMethod.getInstance() }
                    }, update = { tv -> tv.text = androidx.core.text.HtmlCompat.fromHtml(x.str("html"), androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT) }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Modifier.verticalScroll2(): Modifier = this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))

/** phase 596: a referral code that arrived through an invite link (landlordspaces.com/r/CODE), kept until sign-up. */
object RefLink {
    private const val P = "ls_ref_link"
    fun get(c: android.content.Context): String = c.getSharedPreferences(P, 0).getString("code", "") ?: ""
    fun set(c: android.content.Context, code: String) { val k = code.uppercase().filter { it.isLetterOrDigit() }.take(12); if (k.isNotEmpty()) c.getSharedPreferences(P, 0).edit().putString("code", k).apply() }
    fun clear(c: android.content.Context) { c.getSharedPreferences(P, 0).edit().remove("code").apply() }
}
