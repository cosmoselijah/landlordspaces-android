package com.landlordspaces.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.18.0: verification, natively. v3.30.18: the badge itself (card, actions, plans, sheets) is in Badge655.kt. */

private fun statusLook(s: String): Triple<String, Color, Color> = when (s) {
    "verified" -> Triple("Verified", Color(0xFFE7F6EF), Color(0xFF087D59))
    "pending" -> Triple("Being checked", Color(0xFFFFF4D6), Color(0xFF8A5A00))
    "failed" -> Triple("Not accepted", Color(0xFFFDECEA), Color(0xFFB42318))
    "unconfirmed" -> Triple("Not confirmed", Color(0xFFFFF4D6), Color(0xFF7A4F00))
    "na" -> Triple("Not applicable", Color(0xFFEFF3F2), Color(0xFF4A5A54))
    else -> Triple("Not yet", Color(0xFFEFF3F2), Color(0xFF5A6A64))
}

/* v3.30.18: one screen, two situations.
 *   An active badge  -> the membership card, four actions, what the badge is doing. No prices: they live only inside Extend or renew.
 *   No active badge  -> what the badge gives, the plans, and one Get Verified button.
 * Every price, date and decision comes from the server (src/badge655.js), the same as the website. */
@Composable
fun VerificationScreen(repo: Repo, onBack: () -> Unit, apply: () -> Unit, openProfile: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/verification")) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/verification") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Refresh6.tick) { load() }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) { // back from the payment page: show the new state
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) load() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    fun say(t: String, wrong: Boolean = false) { note = t; bad = wrong }
    fun certificate(code: String) { if (busy.isEmpty()) { busy = "cert"; scope.launch { say(savePdf(ctx, repo.session, "/verification/certificate.pdf", "$code.pdf")); busy = "" } } }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val m = j?.optJSONObject("member")
                val active = m?.str("status") == "active"
                item { BackTitle("Verification", if (active) "Your badge, certificate and documents" else "Where you stand, and what the badge gives you", onBack) }
                if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { error = ""; load() } }; return@LazyColumn }
                if (note.isNotEmpty()) item { NoticeBar(note, bad) { note = "" } }
                if (m == null) { item { LoadState(false, "This page needs the latest Landlordspaces website update. Please try again later.", false, "") { load() } }; return@LazyColumn }
                if (active) {
                    val auto = m.optJSONObject("auto") ?: JSONObject()
                    item { MemberCard(m.optJSONObject("card") ?: JSONObject(), auto) { on -> if (on) sheet = "auto" else if (busy.isEmpty()) { busy = "auto"; scope.launch {
                        online { repo.session.fresh("POST", "/verification/auto", JSONObject().put("on", false)) }.onSuccess { say(it.str("message")); load() }.onFailure { say(friendly(it), true) }; busy = "" } } } }
                    item { BadgeActions(m, busy == "cert", { certificate(m.optJSONObject("card")?.str("certificate").orEmpty().ifEmpty { "certificate" }) }) { sheet = it } }
                    item { PerksPanel("What your badge is doing", m.optJSONArray("perks").objects()) }
                } else {
                    item { StateCard(j) }
                    if (m.str("status") != "pending") item { PerksPanel("What the badge gives you", m.optJSONArray("perks").objects()) }
                    val buy = m.optJSONObject("buy")
                    if (m.str("status") == "pending") item { SolidPanel(Modifier.fillMaxWidth()) { Text("Your payment is received and your request is with our team. We will tell you as soon as it is decided.", color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp) } }
                    else if (buy != null) item {
                        SolidPanel(Modifier.fillMaxWidth(), 16.dp) {
                            Text(if (m.str("status") == "expired") "Bring your badge back" else "Choose your plan", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 17.sp)
                            if (!buy.optBoolean("open")) Text("Badge requests are paused for now. Please try again soon.", color = Glass.Text2, fontSize = 14.sp)
                            else CompositionLocalProvider(LocalGc provides remember { GcColors(false, false) }) {
                                val todo = buy.optJSONArray("todo").objects()
                                BadgePay(repo, buy, "Get Verified", "I understand the badge is approved by Landlordspaces, can be removed if the rules are broken, and is refunded in full if declined.",
                                    blocked = if (buy.optBoolean("possible")) "" else "First: " + todo.joinToString(", then ") { it.str("label").replaceFirstChar { c -> c.lowercase() } } + ".",
                                    onBlocked = { if (todo.firstOrNull()?.str("key") == "profile") openProfile() else apply() }) { msg -> say(msg); load() }
                            }
                        }
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth(), 16.dp) {
                        Text("What is confirmed", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 17.sp)
                        j.optJSONArray("rows").objects().forEach { r ->
                            val (l, bg, fg) = statusLook(r.str("status"))
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(rowIcon(r.str("key")), null, Modifier.size(20.dp), tint = fg) }
                                Column(Modifier.weight(1f)) { Text(r.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.5.sp); Text(r.str("text"), fontSize = 12.5.sp, color = Glass.Text2, lineHeight = 16.sp) }
                                Column(horizontalAlignment = Alignment.End) {
                                    Pill6(l, bg, fg)
                                    val go: (() -> Unit)? = if (r.str("status") == "verified") null else when (r.str("key")) { "phone" -> ({ sheet = "phone" }); "email" -> ({ Nav621.open(EmailVerifyRoute) }); "identity" -> ({ Nav621.open(IdCentreRoute) }); else -> null }
                                    if (go != null) Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { go() }.heightIn(min = 44.dp).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) { Text("Verify now", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.5.sp) }
                                }
                            }
                        }
                    }
                }
                val app = j.optJSONObject("application")
                item {
                    SolidPanel(Modifier.fillMaxWidth(), 16.dp) {
                        Text("Documents", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 17.sp)
                        j.optJSONArray("docs").objects().forEach { r ->
                            val (l, bg, fg) = statusLook(r.str("status"))
                            Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text(r.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.5.sp); Text(r.str("hint"), fontSize = 12.5.sp, color = Glass.Text2) }
                                Pill6(l, bg, fg)
                            }
                        }
                        if (j.str("docs_until").isNotEmpty()) Text("Accepted until ${shortDate(j.str("docs_until"))}. Send newer ones before then to keep your badge.", fontSize = 13.sp, lineHeight = 18.sp, color = Glass.Text2)
                        if (app != null && app.str("status") == "pending") Text("Your documents from ${shortDate(app.str("created_at"))} are with our team." + if (active) " Your badge stays on meanwhile." else "", fontSize = 13.sp, lineHeight = 18.sp, color = Brand.Warn)
                        else if (app != null && app.str("status") == "failed" && app.str("note").isNotEmpty()) Text("Reviewer's note: " + app.str("note"), fontSize = 13.sp, color = Brand.Danger)
                        if (app == null || app.str("status") != "pending") {
                            if (active) { OutlinedButton(apply, Modifier.fillMaxWidth().heightIn(min = 46.dp), shape = RoundedCornerShape(12.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Brand.Primary)) { Text("Update documents", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
                                Text("Use this to replace an expired document.", fontSize = 12.5.sp, color = Glass.Text2) }
                            else if (j.optJSONObject("badge")?.optBoolean("docs_ok") == true) OutlinedButton(apply, Modifier.fillMaxWidth().heightIn(min = 46.dp), shape = RoundedCornerShape(12.dp)) { Text("Update documents", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
                            else OutlinedButton(apply, Modifier.fillMaxWidth().heightIn(min = 46.dp), shape = RoundedCornerShape(12.dp)) { Text("Upload documents", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
                        }
                    }
                }
                val ev = j.optJSONArray("events").objects()
                if (ev.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth(), 16.dp) {
                        Text("History", fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 17.sp)
                        ev.reversed().forEach { e ->
                            val c = when (e.str("tone")) { "done" -> Brand.Success; "bad" -> Brand.Danger; "warn" -> Brand.Warn; "pay" -> Color(0xFFB8892B); else -> Brand.Primary }
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(c))
                                Column(Modifier.weight(1f)) { Text(e.str("title"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Brand.Ink); Text(listOf(shortDate(e.str("at")), e.str("text")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, lineHeight = 17.sp, color = Glass.Text2) }
                                if (e.str("ref").isNotEmpty()) Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(enabled = busy.isEmpty(), role = Role.Button) { busy = "rec"; scope.launch { say(receiptPdf(ctx, repo.session, e.str("ref"))); busy = "" } }.heightIn(min = 44.dp).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) { Text("Receipt →", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
        }
    }
    val m = j?.optJSONObject("member")
    if (m != null) when (sheet) {
        "extend" -> ExtendSheet(repo, m.optJSONObject("renew") ?: JSONObject(), j.str("docs_until"), { sheet = "" }) { msg -> sheet = ""; say(msg); load() }
        "receipts" -> ReceiptsSheet(repo, m.optJSONArray("receipts").objects(), m.optJSONObject("card")?.optBoolean("awarded") == true) { sheet = "" }
        "display" -> DisplaySheet(repo, m.optJSONArray("display").objects()) { sheet = ""; load() }
        "phone" -> PhoneSheet(repo, m.optJSONObject("phone") ?: JSONObject(), openProfile, { sheet = "" }) { msg -> sheet = ""; say(msg); load() }
        "auto" -> { val a = m.optJSONObject("auto") ?: JSONObject()
            GlassAction("Turn on auto-renew?", "${a.optInt("days_before")} days before your badge ends we take ${a.str("amount_text")} from your wallet for ${a.str("label")}. You have ${a.str("available_text")} now. If the price goes up we ask you first.", "Turn on",
                { if (busy.isEmpty()) { busy = "auto"; scope.launch { online { repo.session.fresh("POST", "/verification/auto", JSONObject().put("on", true).put("term", a.optInt("months"))) }.onSuccess { say(it.str("message")); load() }.onFailure { say(friendly(it), true) }; busy = ""; sheet = "" } } },
                { sheet = "" }, icon = Icons.Outlined.Autorenew, busy = busy == "auto") }
    }
}
private fun rowIcon(k: String): ImageVector = when (k) { "identity" -> Icons.Outlined.Badge; "business" -> Icons.Outlined.BusinessCenter; "address" -> Icons.Outlined.Place; "phone" -> Icons.Outlined.Phone; else -> Icons.Outlined.Email }

/** Choose what to be verified as, fill the details and attach the documents (photos or PDFs). */
@Composable
fun VerifyApplyScreen(repo: Repo, onBack: () -> Unit, done: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val d = remember { repo.session.peek("/verification") }
    var data by remember { mutableStateOf(d) }
    var track by remember { mutableStateOf(d?.str("suggested") ?: "") }
    val details = remember { mutableStateMapOf<String, String>() }
    val files = remember { mutableStateMapOf<String, Picked>() }
    var notes by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var pickingFor by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/verification") }.onSuccess { data = it; if (track.isEmpty()) track = it.str("suggested") }.onFailure { if (data == null) error = friendly(it) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val k = pickingFor; if (uri == null || k.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch { val p = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { copyPicked(ctx, uri) }; if (p == null) error = "That file could not be read, or it is larger than 15 MB." else files[k] = p }
    }
    val tracks = data?.optJSONArray("tracks").objects()
    val T = tracks.firstOrNull { it.str("key") == track }
    fun submit() {
        val t = T ?: run { error = "Choose what you want to be verified as."; return }
        t.optJSONArray("details").objects().forEach { f -> if (f.optBoolean("required") && details[f.str("key")].isNullOrBlank()) { error = f.str("label") + " is required."; return } }
        t.optJSONArray("docs").objects().forEach { f -> if (f.optBoolean("required") && files[f.str("key")] == null) { error = "Attach: " + f.str("label") + "."; return } }
        busy = true; error = ""
        val fields = mutableMapOf("track" to t.str("key"), "notes" to notes.trim())
        details.forEach { (k, v) -> fields["d_$k"] = v.trim() }
        val parts = t.optJSONArray("docs").objects().mapNotNull { f -> files[f.str("key")]?.let { "doc_" + f.str("key") to it } }
        scope.launch {
            online { repo.session.multipart("/verification/apply", fields, parts) }.onSuccess { Refresh6.tick++; done() }.onFailure { error = friendly(it) }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { BackTitle("Verify my profile", "Your documents are private and seen only by our verification team", onBack) }
            item { NoticeBar(error, true) { error = "" } }
            if (data == null) item { LoadState(error.isEmpty(), "", false, "") {} }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tracks.forEach { t ->
                        val on = t.str("key") == track
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (on) Brand.MintSoft else Color.White).border(if (on) 2.dp else 1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(18.dp)).clickable { track = t.str("key") }.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) { Text(t.str("label"), fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.weight(1f)); if (on) Icon(Icons.Outlined.CheckCircle, null, tint = Brand.Primary) }
                            Text(t.str("summary"), fontSize = 13.sp, color = Glass.Text2)
                        }
                    }
                }
            }
            T?.let { t ->
                val det = t.optJSONArray("details").objects()
                if (det.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Details", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        det.forEach { f -> LsField(details[f.str("key")] ?: "", { details[f.str("key")] = it.take(f.optInt("max", 100)) }, f.str("label") + if (f.optBoolean("required")) " *" else "") }
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Documents", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        t.optJSONArray("docs").objects().forEach { f ->
                            val p = files[f.str("key")]
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF6F8F8)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(f.str("label") + if (f.optBoolean("required")) " *" else " (optional)", fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.sp)
                                Text(f.str("hint"), fontSize = 12.5.sp, color = Glass.Text2)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton({ pickingFor = f.str("key"); picker.launch(arrayOf("image/*", "application/pdf")) }, shape = RoundedCornerShape(18.dp)) { Icon(if (p == null) Icons.Outlined.AttachFile else Icons.Outlined.SwapHoriz, null, Modifier.size(16.dp)); Text(if (p == null) " Attach photo or PDF" else " Change") }
                                    if (p != null) Text(p.name, fontSize = 12.5.sp, color = Brand.Success, maxLines = 1, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        LsField(notes, { notes = it.take(1000) }, "Anything our team should know (optional)", singleLine = false, minLines = 2)
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.96f)).navigationBarsPadding().padding(16.dp)) {
            PrimaryButton("Send for checking", { if (!busy) submit() }, enabled = T != null && !busy, loading = busy)
        }
    }
}
