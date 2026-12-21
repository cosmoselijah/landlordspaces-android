package com.landlordspaces.app

// v3.30.2 (website phase 627): native "Connect requests" (provider portal) and the inspector application.
//   * One application per person: the form shows only while the website says this person may apply; after that the screen
//     shows the application's state and the reason, never a second form.
//   * Joining a department happens once; a joined department shows "Joined", never another Join button.
//   * Status, pause, plans, invitations and the provider profile all go through the website's own Connect rules.

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data object ConnectPortalRoute : Screen

private val Mint = Color(0xFF0F7A5C)

/** Copies a picked or photographed file into the app's cache so it can be sent. */
private fun cacheCopy(ctx: android.content.Context, u: Uri, prefix: String): Pair<java.io.File, String>? = runCatching {
    val mime = ctx.contentResolver.getType(u) ?: "image/jpeg"
    val ext = when { mime == "application/pdf" -> ".pdf"; mime == "image/png" -> ".png"; mime == "image/webp" -> ".webp"; else -> ".jpg" }
    val f = java.io.File(ctx.cacheDir, prefix + System.nanoTime() + ext)
    ctx.contentResolver.openInputStream(u)?.use { i -> f.outputStream().use { i.copyTo(it) } } ?: return null
    Pair(f, mime)
}.getOrNull()

// ===================================================================== inspector application
/** The inspector application, natively. Shown instead of the jobs list until the person is an approved inspector. */
@Composable
fun InspectorApplyCard(repo: Repo, app: JSONObject?, rules: JSONObject, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val status = app?.str("status").orEmpty()
    val may = app?.optBoolean("may_apply", status.isEmpty()) ?: true
    var areas by remember { mutableStateOf("") }
    var avail by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var idDoc by remember { mutableStateOf<Pair<java.io.File, String>?>(null) }
    var selfie by remember { mutableStateOf<Pair<java.io.File, String>?>(null) }
    var shot by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val pickId = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) scope.launch { idDoc = withContext(Dispatchers.IO) { cacheCopy(ctx, u, "id_") } } }
    val pickSelfie = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) scope.launch { selfie = withContext(Dispatchers.IO) { cacheCopy(ctx, u, "selfie_") } } }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = shot; if (ok && u != null) scope.launch { selfie = withContext(Dispatchers.IO) { cacheCopy(ctx, u, "selfie_") }; try { ctx.contentResolver.delete(u, null, null) } catch (e: Exception) { } }
    }
    val fee = rules.optDouble("fee", 0.0); val share = rules.optInt("share_pct")
    Card621 {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Visibility, null, tint = Brand.Primary); Spacer(Modifier.width(8.dp))
            Text(when (status) { "pending" -> "Application under review"; "rejected" -> "Application not approved"; "suspended" -> "Inspector account paused"; else -> "Become an inspector" }, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 17.sp)
        }
        Text("Visit homes for clients who cannot go themselves. You earn " + share + "% of each fee" + (if (fee > 0) " (" + money2(fee * share / 100.0, "NGN") + " on a standard " + money2(fee, "NGN") + " job)" else "") +
            ". At the property you check in by GPS (within " + rules.optInt("radius_m") + " m), take at least " + rules.optInt("min_photos") + " photos and a short video, and fill the checklist. You are paid when the client accepts the report, or automatically after " + rules.optInt("auto_pay_hours", 48) + " hours.",
            color = Brand.Muted, fontSize = 13.sp)
        if (!may) {
            // the website's own wording: one application per person
            Surface(shape = RoundedCornerShape(12.dp), color = if (status == "pending") Color(0xFFE8F5F0) else Color(0xFFFFF4E5)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(app?.str("message").orEmpty(), color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    if (app?.str("note").orEmpty().isNotEmpty()) Text("Note from our team: " + app!!.str("note"), color = Brand.Muted, fontSize = 12.5.sp)
                    if (app?.str("areas").orEmpty().isNotEmpty()) Text("Areas: " + app!!.str("areas"), color = Brand.Muted, fontSize = 12.5.sp)
                    if (app?.str("applied_at").orEmpty().isNotEmpty()) Text("Sent " + app!!.str("applied_at").take(10), color = Brand.Muted, fontSize = 12.sp)
                }
            }
            if (status == "rejected" || status == "suspended") OutlineButton("Contact support", { Nav621.open(SupportTicketsRoute) }, Modifier.fillMaxWidth())
            return@Card621
        }
        if (status == "rejected") Text("Our team has allowed you to apply once more. Check your details carefully: each application is reviewed once.", color = Mint, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text("Apply once", fontWeight = FontWeight.Bold, color = Brand.Ink)
        LsField(areas, { areas = it }, "Cities or areas you cover, separated by commas")
        LsField(avail, { avail = it }, "When you are available, e.g. weekdays after 4pm")
        LsField(phone, { phone = it }, "Phone number", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Text("Your ID (passport, driver's licence, national ID or voter's card)", color = Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        OutlinedButton({ pickId.launch(arrayOf("image/*", "application/pdf")) }, Modifier.fillMaxWidth(), enabled = !busy) {
            Icon(if (idDoc != null) Icons.Outlined.CheckCircle else Icons.Outlined.Badge, null); Spacer(Modifier.width(6.dp)); Text(if (idDoc != null) "ID added · change" else "Add your ID")
        }
        Text("A clear selfie, so our team can match it to your ID", color = Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({
                val f = java.io.File(ctx.cacheDir, "cam_" + System.nanoTime() + ".jpg")
                val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f); shot = u; camera.launch(u)
            }, Modifier.weight(1f), enabled = !busy) { Icon(if (selfie != null) Icons.Outlined.CheckCircle else Icons.Outlined.PhotoCamera, null); Spacer(Modifier.width(6.dp)); Text(if (selfie != null) "Selfie added" else "Take selfie") }
            OutlinedButton({ pickSelfie.launch("image/*") }, Modifier.weight(1f), enabled = !busy) { Text("Choose photo") }
        }
        Text("Your ID and selfie are kept private and seen only by our verification team.", color = Brand.Muted, fontSize = 12.sp)
        if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
        PrimaryButton("Send application", {
            msg = when { areas.isBlank() -> "Add at least one city or area you can cover."; idDoc == null || selfie == null -> "Add your ID and a selfie."; else -> "" }
            if (msg.isEmpty()) confirm = true
        }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Send your application?") },
        text = { Text("Each person applies once. Check your areas, ID and selfie before sending.") },
        confirmButton = { TextButton({
            confirm = false; busy = true; msg = ""
            scope.launch {
                val fields = listOf("areas" to areas.trim(), "availability" to avail.trim(), "phone" to phone.trim())
                val files = listOf(Triple("id_doc", idDoc!!.first, idDoc!!.second), Triple("selfie", selfie!!.first, selfie!!.second))
                online { repo.session.siteForm("/api/mobile/v1/inspect/apply", fields, files) }
                    .onSuccess { idDoc?.first?.delete(); selfie?.first?.delete(); onSent() }
                    .onFailure { msg = friendly(it); if ((it as? ApiError)?.code == "already") onSent() }
                busy = false
            }
        }) { Text("Send") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Check again") } })
}

// ===================================================================== Connect requests (provider portal)
@Composable
fun ConnectPortalScreen(repo: Repo, onBack: () -> Unit, openInspector: () -> Unit, openMyRequests: () -> Unit, openWallet: () -> Unit, openVerify: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var good by remember { mutableStateOf(true) }
    var editing by remember { mutableStateOf(false) }
    var buying by remember { mutableStateOf("") }
    var answering by remember { mutableStateOf<Pair<JSONObject, String>?>(null) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/connect/portal") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun post(path: String, body: JSONObject, after: () -> Unit = {}) {
        busy = true; msg = ""
        scope.launch {
            online { repo.session.fresh("POST", path, body) }.onSuccess { good = true; msg = it.str("message"); after(); load() }.onFailure { good = false; msg = friendly(it); busy = false }
        }
    }
    ScreenTemplate("Connect requests", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val p = x.optJSONObject("provider"); val insp = x.optJSONObject("inspector") ?: JSONObject()
        Text("Customers who need an inspector, a professional or an agent are matched to you when you cover their area, offer the service and are available.", color = Brand.Muted, fontSize = 13.5.sp)
        if (msg.isNotEmpty()) Text(msg, color = if (good) Mint else Brand.Danger, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)

        // Join cards: each department once
        Card621 {
            Text("Join Landlordspaces Connect", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
            x.optJSONArray("join").objects().forEach { j ->
                val dept = j.str("dept")
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.dp, Brand.Line)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(when (dept) { "inspect" -> Icons.Outlined.Visibility; "agent" -> Icons.Outlined.PersonSearch; else -> Icons.Outlined.Handyman }, null, tint = Brand.Primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp)); Text(j.str("name"), fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.weight(1f))
                            if (j.optBoolean("joined")) Text("✓ Joined", color = Mint, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                        }
                        when {
                            j.optBoolean("joined") -> {}
                            j.optBoolean("can_join") -> PrimaryButton("Join", { post("/connect/join", JSONObject().put("dept", dept)) }, enabled = !busy)
                            dept == "inspect" && insp.str("status") == "pending" -> Text("Your inspector application is being reviewed. You only need to apply once.", color = Brand.Muted, fontSize = 13.sp)
                            dept == "inspect" && insp.optBoolean("may_apply") -> { Text("Apply as an inspector first. Once approved, you can take inspection requests here.", color = Brand.Muted, fontSize = 13.sp); OutlineButton("Apply", openInspector, Modifier.fillMaxWidth()) }
                            dept == "inspect" && insp.str("message").isNotEmpty() -> Text(insp.str("message"), color = Brand.Muted, fontSize = 13.sp)
                            else -> Text(j.str("reason"), color = Brand.Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        if (p == null) { OutlineButton("My requests as a customer", openMyRequests, Modifier.fillMaxWidth()); return@ScreenTemplate }

        // Status
        val av = p.optJSONObject("availability") ?: JSONObject()
        var pick by remember(av.str("state")) { mutableStateOf(av.str("state").ifEmpty { "offline" }) }
        var minutes by remember { mutableIntStateOf(240) }
        Card621 {
            Text("Your status", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
            Text(av.str("label") + (if (av.str("state") == "available_now" && av.str("until").isNotEmpty()) " · until " + av.str("until").take(16) + " UTC, then Offline by itself" else "") + (if (p.optBoolean("paused")) " · requests paused" else ""), color = Brand.Muted, fontSize = 13.sp)
            if (!p.optBoolean("verified")) Text("Your identity is not verified yet, so services that need verification will not reach you.", color = Color(0xFF9A5B00), fontSize = 12.5.sp, modifier = Modifier.clickable { openVerify() })
            x.optJSONArray("states").objects().forEach { s ->
                val on = pick == s.str("key")
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).border(1.5.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(12.dp))
                    .selectable(on, role = Role.RadioButton) { pick = s.str("key") }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(on, null); Spacer(Modifier.width(8.dp)); Text(s.str("label"), color = Brand.Ink, fontSize = 14.sp)
                }
            }
            if (pick == "available_now") Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(60 to "1h", 120 to "2h", 240 to "4h", 480 to "8h", 720 to "12h").forEach { (m, l) -> FilterChip(minutes == m, { minutes = m }, { Text(l) }) }
            }
            PrimaryButton("Update status", { post("/connect/availability", JSONObject().put("state", pick).put("minutes", minutes)) }, Modifier.fillMaxWidth(), enabled = !busy)
            OutlineButton(if (p.optBoolean("paused")) "Resume incoming requests" else "Pause incoming requests",
                { post("/connect/availability", JSONObject().put("state", av.str("state").ifEmpty { "offline" }).put("paused", !p.optBoolean("paused"))) }, Modifier.fillMaxWidth())
        }

        // Invitations
        val inv = x.optJSONObject("invites") ?: JSONObject()
        val pending = inv.optJSONArray("pending").objects(); val current = inv.optJSONArray("current").objects()
        Card621 {
            Text("Invitations", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
            if (pending.isEmpty() && current.isEmpty()) Text("No invitations right now. Set your status to Available now to receive them.", color = Brand.Muted, fontSize = 13.sp)
            pending.forEach { r ->
                InviteRow(r) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button({ answering = r to "accept" }, enabled = !busy) { Text("Accept") }
                        OutlinedButton({ answering = r to "decline" }, enabled = !busy) { Text("Decline") }
                        TextButton({ answering = r to "clarify" }, enabled = !busy) { Text("Ask") }
                    }
                }
            }
            if (current.isNotEmpty()) Text("In progress", fontWeight = FontWeight.Bold, color = Brand.Ink)
            current.forEach { r -> InviteRow(r) {} }
        }

        // Plans
        x.optJSONObject("plans")?.let { pl ->
            Card621 {
                Text("Plans", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
                listOf("plus" to "Connect Plus", "featured" to "Featured provider").forEach { (k, name) ->
                    val o = pl.optJSONObject(k) ?: JSONObject(); val fee = o.optJSONObject("fee")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, fontWeight = FontWeight.Bold, color = Brand.Ink)
                            Text(if (o.optBoolean("on")) "On until " + o.str("until").take(10) else if (fee != null) money2(fee.optDouble("amount"), fee.str("currency")) + " for 30 days, paid from your wallet" else "Not offered in your country yet", color = Brand.Muted, fontSize = 12.5.sp)
                        }
                        if (fee != null) OutlinedButton({ buying = k }, enabled = !busy) { Text(if (o.optBoolean("on")) "Extend" else "Get it") }
                    }
                }
            }
        }

        // Profile, services and areas
        Card621 {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Profile, services and areas", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                TextButton({ editing = true }) { Text("Edit") }
            }
            Text(p.str("display_name") + (if (p.str("city").isNotEmpty()) " · " + p.str("city") else ""), color = Brand.Ink, fontWeight = FontWeight.SemiBold)
            val sv = p.optJSONArray("services").objects()
            Text(if (sv.isEmpty()) "No services yet. Add the services you offer so customers can be matched to you." else "Services: " + sv.joinToString(", ") { it.str("name") }, color = if (sv.isEmpty()) Color(0xFF9A5B00) else Brand.Muted, fontSize = 13.sp)
            val ar = p.optJSONArray("areas").objects()
            Text(if (ar.isEmpty()) "No areas yet. Add the cities or areas you cover." else "Areas: " + ar.joinToString(", ") { listOf(it.str("area"), it.str("city")).filter { s -> s.isNotEmpty() }.joinToString(", ") }, color = if (ar.isEmpty()) Color(0xFF9A5B00) else Brand.Muted, fontSize = 13.sp)
        }
        OutlineButton("My requests as a customer", openMyRequests, Modifier.fillMaxWidth())

        if (editing) ProviderEditDialog(p, x.optJSONArray("categories").objects(), busy, { editing = false }) { body -> post("/connect/profile", body) { editing = false } }
        answering?.let { (r, act) -> InviteAnswerDialog(r, act, { answering = null }) { body -> post("/connect/invites/" + r.optInt("invite_id") + "/" + act, body) { answering = null } } }
        if (buying.isNotEmpty()) {
            val o = x.optJSONObject("plans")?.optJSONObject(buying); val fee = o?.optJSONObject("fee")
            AlertDialog(onDismissRequest = { buying = "" }, title = { Text(if (buying == "plus") "Connect Plus" else "Featured provider") },
                text = { Text("Pay " + money2(fee?.optDouble("amount") ?: 0.0, fee?.str("currency") ?: "NGN") + " from your wallet for 30 days?") },
                confirmButton = { TextButton({
                    val k = buying; buying = ""; busy = true; msg = ""
                    scope.launch {
                        online { repo.session.fresh("POST", "/connect/plan/$k", JSONObject()) }.onSuccess { good = true; msg = it.str("message"); load() }
                            .onFailure { e -> good = false; msg = friendly(e); busy = false; if ((e as? ApiError)?.status == 402) openWallet() }
                    }
                }) { Text("Pay from wallet") } },
                dismissButton = { TextButton({ buying = "" }) { Text("Cancel") } })
        }
    }
}

@Composable
private fun InviteRow(r: JSONObject, actions: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = Color(0xFFF6FAF8)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.str("category") + " · " + r.str("ref"), fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(listOf(r.str("city"), r.str("when"), if (r.has("km") && !r.isNull("km")) String.format("%.1f km away", r.optDouble("km")) else "", r.str("label")).filter { it.isNotEmpty() }.joinToString(" · "), color = Brand.Muted, fontSize = 12.5.sp)
            if (r.optDouble("budget", 0.0) > 0) Text("Budget " + money2(r.optDouble("budget"), r.str("currency").ifEmpty { "NGN" }), color = Brand.Ink, fontSize = 12.5.sp)
            if (r.str("address").isNotEmpty()) Text(r.str("address"), color = Brand.Ink, fontSize = 12.5.sp)
            if (r.str("question").isNotEmpty()) Text("You asked: " + r.str("question"), color = Brand.Muted, fontSize = 12.sp)
            actions()
        }
    }
}

@Composable
private fun InviteAnswerDialog(r: JSONObject, act: String, onClose: () -> Unit, onSend: (JSONObject) -> Unit) {
    var text by remember { mutableStateOf("") }; var amount by remember { mutableStateOf("") }
    val quote = r.str("mode") == "quote"
    AlertDialog(onDismissRequest = onClose,
        title = { Text(when (act) { "accept" -> "Accept this request?"; "decline" -> "Decline this request?"; else -> "Ask the customer" }) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (act == "accept" && quote) LsField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, "Your price (" + r.str("currency").ifEmpty { "NGN" } + ")", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            if (act == "clarify") LsField(text, { text = it.take(500) }, "Your question, e.g. Is there parking at the property?", singleLine = false, minLines = 2)
            if (act == "decline") LsField(text, { text = it.take(200) }, "Reason (optional)")
            if (act == "accept") LsField(text, { text = it.take(600) }, "Note for the customer (optional)", singleLine = false, minLines = 2)
        } },
        confirmButton = { TextButton({
            val b = JSONObject().put("text", text.trim())
            if (act == "accept") { b.put("note", text.trim()); if (amount.isNotEmpty()) b.put("amount", amount).put("currency", r.str("currency")) }
            onSend(b)
        }, enabled = act != "clarify" || text.isNotBlank()) { Text(when (act) { "accept" -> "Accept"; "decline" -> "Decline"; else -> "Send" }) } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

@Composable
private fun ProviderEditDialog(p: JSONObject, cats: List<JSONObject>, busy: Boolean, onClose: () -> Unit, onSave: (JSONObject) -> Unit) {
    var name by remember { mutableStateOf(p.str("display_name")) }
    var bio by remember { mutableStateOf(p.str("bio")) }
    var years by remember { mutableStateOf(if (p.isNull("experience_years")) "" else p.optInt("experience_years").toString()) }
    var city by remember { mutableStateOf(p.str("city")) }
    var maxActive by remember { mutableStateOf(p.optInt("max_active", 2).toString()) }
    var imm by remember { mutableStateOf(p.optBoolean("accept_immediate")) }
    var sch by remember { mutableStateOf(p.optBoolean("accept_scheduled")) }
    var quotes by remember { mutableStateOf(p.optBoolean("accept_quotes")) }
    val chosen = remember { mutableStateListOf<String>().apply { addAll(p.optJSONArray("services").objects().map { it.str("key") }) } }
    val areas = remember { mutableStateListOf<Pair<String, String>>().apply { addAll(p.optJSONArray("areas").objects().map { it.str("area") to it.str("city") }) } }
    var newArea by remember { mutableStateOf("") }; var newCity by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text("Profile, services and areas") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LsField(name, { name = it.take(120) }, "Name customers see")
                LsField(bio, { bio = it.take(600) }, "About you", singleLine = false, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LsField(years, { years = it.filter { c -> c.isDigit() }.take(2) }, "Years of experience", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    LsField(maxActive, { maxActive = it.filter { c -> c.isDigit() }.take(2) }, "Jobs at once", Modifier.weight(1f), keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
                LsField(city, { city = it.take(80) }, "Your city")
                Text("Services you offer", fontWeight = FontWeight.Bold, color = Brand.Ink)
                cats.forEach { c ->
                    val on = c.str("key") in chosen
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { if (on) chosen.remove(c.str("key")) else chosen.add(c.str("key")) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(on, null); Text(c.str("name"), color = Brand.Ink)
                    }
                }
                Text("Areas you cover", fontWeight = FontWeight.Bold, color = Brand.Ink)
                areas.forEachIndexed { i, (a, c) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(listOf(a, c).filter { it.isNotEmpty() }.joinToString(", "), color = Brand.Ink, modifier = Modifier.weight(1f))
                        IconButton({ areas.removeAt(i) }) { Icon(Icons.Outlined.Close, "Remove area") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    LsField(newArea, { newArea = it.take(80) }, "Area", Modifier.weight(1f))
                    LsField(newCity, { newCity = it.take(80) }, "City", Modifier.weight(1f))
                    IconButton({ if (newArea.isNotBlank() || newCity.isNotBlank()) { areas.add(newArea.trim() to newCity.trim()); newArea = ""; newCity = "" } }, enabled = areas.size < 20) { Icon(Icons.Outlined.Add, "Add area") }
                }
                Text("How you take work", fontWeight = FontWeight.Bold, color = Brand.Ink)
                listOf(Triple("Immediate requests", imm) { v: Boolean -> imm = v }, Triple("Scheduled bookings", sch) { v: Boolean -> sch = v }, Triple("Quote requests", quotes) { v: Boolean -> quotes = v }).forEach { (l, v, set) ->
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(l, color = Brand.Ink, modifier = Modifier.weight(1f)); Switch(v, set) }
                }
            }
        },
        confirmButton = { TextButton({
            val ar = JSONArray(); areas.forEach { (a, c) -> ar.put(JSONObject().put("area", a).put("city", c)) }
            onSave(JSONObject().put("display_name", name.trim()).put("bio", bio.trim()).put("experience_years", years).put("city", city.trim()).put("max_active", maxActive)
                .put("accept_immediate", imm).put("accept_scheduled", sch).put("accept_quotes", quotes).put("services", JSONArray(chosen.toList())).put("areas", ar))
        }, enabled = !busy && name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel") } })
}
