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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.18.0: verification, natively: where the member stands (identity, business, address, phone, email), the badge and its
   price (always worked out by the server), the document application with uploads, and the history. */

private fun statusLook(s: String): Triple<String, Color, Color> = when (s) {
    "verified" -> Triple("Verified", Color(0xFFE7F6EF), Color(0xFF087D59))
    "pending" -> Triple("Being checked", Color(0xFFFFF4D6), Color(0xFF9A6700))
    "failed" -> Triple("Not accepted", Color(0xFFFDECEA), Color(0xFFB42318))
    "onfile" -> Triple("On file", Color(0xFFEFF3F2), Color(0xFF4A5A54))
    else -> Triple("Not yet", Color(0xFFEFF3F2), Color(0xFF6B7A75))
}

@Composable
fun VerificationScreen(repo: Repo, onBack: () -> Unit, apply: () -> Unit, openProfile: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/verification")) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var term by remember { mutableStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/verification") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Refresh6.tick) { load() }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) { // back from the payment page: show the new state
        val o = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) load() }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { BackTitle("Verification", "Your badge, identity and documents", onBack) }
                if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { error = ""; load() } }; return@LazyColumn }
                item { NoticeBar(note) { note = "" } }
                val state = j.str("state")
                item {
                    val (title, sub, grad) = when (state) {
                        "verified" -> Triple(j.str("level").ifEmpty { "Verified" }, (if (j.str("until").isNotEmpty()) "Valid until " + shortDate(j.str("until")) + (if (j.optInt("days_left", -1) in 0..60) " · ${j.optInt("days_left")} days left" else "") else "Your verification is active."), listOf(Color(0xFF065F46), Color(0xFF0F766E)))
                        "pending" -> Triple("Being checked", "Our team is reviewing your request. We will notify you when it is done.", listOf(Color(0xFF8A5A00), Color(0xFFB7791F)))
                        "rejected" -> Triple("Not approved", j.str("reason").ifEmpty { "Your last request was not approved. You can apply again." }, listOf(Color(0xFF8E1F1F), Color(0xFFB42318)))
                        "expired" -> Triple("Verification ended", "Renew to show your badge again.", listOf(Color(0xFF7A4A00), Color(0xFFB45309)))
                        "attention" -> Triple("Needs attention", j.str("reason").ifEmpty { "Something on your account needs updating before verification." }, listOf(Color(0xFF7A4A00), Color(0xFFB45309)))
                        else -> Triple("Not verified yet", "Verified members get the seal and tick, rank higher nearby and their listings go live straight away.", listOf(Brand.Deep, Brand.Forest))
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(grad)).padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.size(60.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                            Icon(when (state) { "verified" -> Icons.Outlined.Verified; "pending" -> Icons.Outlined.HourglassTop; "rejected" -> Icons.Outlined.ErrorOutline; else -> Icons.Outlined.Shield }, null, Modifier.size(32.dp), tint = Color.White)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(j.str("account_type").uppercase(), color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                            Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)
                            Text(sub, color = Color.White.copy(alpha = 0.9f), fontSize = 13.5.sp, lineHeight = 18.sp)
                        }
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("What is confirmed", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        j.optJSONArray("rows").objects().forEach { r ->
                            val (l, bg, fg) = statusLook(r.str("status"))
                            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.size(38.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) { Icon(rowIcon(r.str("key")), null, Modifier.size(20.dp), tint = fg) }
                                Column(Modifier.weight(1f)) { Text(r.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.5.sp); Text(r.str("text"), fontSize = 12.5.sp, color = Glass.Text2, lineHeight = 16.sp) }
                                Pill6(l, bg, fg)
                            }
                        }
                    }
                }
                val app = j.optJSONObject("application")
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Documents", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        j.optJSONArray("docs").objects().forEach { r ->
                            val (l, bg, fg) = statusLook(r.str("status"))
                            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) { Text(r.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.sp); Text(r.str("hint"), fontSize = 12.sp, color = Glass.Text2) }
                                Pill6(l, bg, fg)
                            }
                        }
                        if (app != null && app.str("status") == "pending") Text("Your application from ${shortDate(app.str("created_at"))} is with our team.", fontSize = 13.sp, color = Brand.Warn)
                        else if (app != null && app.str("status") == "failed" && app.str("note").isNotEmpty()) Text("Reviewer's note: " + app.str("note"), fontSize = 13.sp, color = Brand.Danger)
                        if (app == null || app.str("status") != "pending") PrimaryButton(if (app == null) "Upload documents" else "Send new documents", apply, icon = Icons.Outlined.UploadFile)
                    }
                }
                val b = j.optJSONObject("badge") ?: JSONObject()
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("The Landlordspaces badge", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        b.optJSONArray("perks").objects().forEach { p ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Outlined.CheckCircle, null, Modifier.size(18.dp).padding(top = 2.dp), tint = Brand.Primary)
                                Column { Text(p.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.sp); if (p.str("text").isNotEmpty()) Text(p.str("text"), fontSize = 12.5.sp, color = Glass.Text2, lineHeight = 17.sp) }
                            }
                        }
                        val terms = b.optJSONArray("terms").objects()
                        if (terms.isNotEmpty()) {
                            if (term == 0) term = terms.firstOrNull { it.optInt("months") == b.optInt("months") }?.optInt("months") ?: terms.first().optInt("months")
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                terms.forEach { t ->
                                    val on = term == t.optInt("months")
                                    Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Brand.MintSoft else Color.White).border(if (on) 2.dp else 1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp)).clickable { term = t.optInt("months") }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(t.str("label"), fontSize = 12.5.sp, color = Glass.Text2)
                                        Text(if (t.optDouble("price", 0.0) > 0) money(t.optDouble("price"), b.str("currency")) else "Free", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 14.5.sp)
                                    }
                                }
                            }
                        }
                        when {
                            b.optBoolean("pending") -> Text("Your badge request is being reviewed.", color = Brand.Warn, fontSize = 13.5.sp)
                            !b.optBoolean("open") -> Text("Badge requests are paused for now. Please try again soon.", color = Glass.Text2, fontSize = 13.5.sp)
                            !b.optBoolean("profile_ok") -> { Text("First complete your profile" + (b.optJSONArray("profile_missing").strings().let { if (it.isEmpty()) "." else ": " + it.joinToString(", ") + "." }), color = Glass.Text2, fontSize = 13.5.sp); OutlinedButton(openProfile, shape = RoundedCornerShape(20.dp)) { Text("Complete my profile") } }
                            !b.optBoolean("docs_ok") -> Text("Your documents must be checked first. Upload them above.", color = Glass.Text2, fontSize = 13.5.sp)
                            b.optBoolean("can_start") -> PrimaryButton(if (b.optBoolean("has")) "Renew my badge" else "Request my badge", {
                                if (!busy) { busy = true; scope.launch {
                                    online { repo.session.fresh("POST", "/verification/badge", JSONObject().put("term", term)) }
                                        .onSuccess { r -> if (r.str("url").isNotEmpty()) openTab(ctx, r.str("url")) else { note = r.str("message"); load() } }
                                        .onFailure { note = friendly(it) }
                                    busy = false } }
                            }, loading = busy)
                            b.optBoolean("has") -> Text("Your badge is active. You can renew in the last 60 days.", color = Glass.Text2, fontSize = 13.5.sp)
                        }
                    }
                }
                val ev = j.optJSONArray("events").objects()
                if (ev.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("History", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        ev.reversed().forEach { e ->
                            val c = when (e.str("tone")) { "done" -> Brand.Success; "bad" -> Brand.Danger; "warn" -> Brand.Warn; else -> Brand.Primary }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(Modifier.padding(top = 5.dp).size(10.dp).clip(CircleShape).background(c))
                                Column { Text(e.str("title"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Brand.Ink); Text(listOf(shortDate(e.str("at")), e.str("text")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2) }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(30.dp)) }
            }
        }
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
