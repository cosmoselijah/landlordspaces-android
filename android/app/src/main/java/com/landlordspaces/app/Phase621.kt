package com.landlordspaces.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// v3.26.0 (website phase 621): Phase 1 native screens.
//  - Report Center: SubmitReportScreen (context card locked to what is reported), ReportConfirmationScreen (ticket),
//    MyReportsScreen and the report's Received → Under Review → Resolved tracker. No email anywhere.
//  - Money: BankAccountsScreen (bank initials, full bank name, account name; fintech and last-failure labels),
//    StatementsExportScreen (PDF statements made from the ledger), DisputeCenterScreen, and FundEscrowSheet
//    (Wallet, Split-Pay when the order is more than Available, or Card/Bank through the Wallet Engine).
// Every screen: back + title, a short summary, the list, one sticky action where something must be confirmed;
// pull to refresh, and plain offline / empty / error states.

data class ReportSubmitRoute(val type: String, val id: String, val ref: String = "") : Screen
data class ReportDoneRoute(val ticket: String) : Screen
data object MyReportsRoute : Screen
data class ReportDetailRoute(val ticket: String) : Screen
data object BanksRoute : Screen
data object StatementsRoute : Screen
data object DisputesRoute : Screen

/** Lets any screen open a native screen (report buttons live deep inside cards and dialogs). Set by the main shell. */
object Nav621 { @Volatile var push: ((Screen) -> Unit)? = null; fun open(s: Screen) { push?.invoke(s) } }

@Composable
internal fun ScreenTemplate(title: String, onBack: () -> Unit, busy: Boolean = false, onRefresh: (() -> Unit)? = null, sticky: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    StatusBar(darkBackground = false)
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar(title, onBack)
        Box(Modifier.weight(1f)) {
            val body: @Composable () -> Unit = {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(top = 8.dp, bottom = if (sticky != null) 16.dp else 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
            }
            if (onRefresh != null) RefreshBox(busy, onRefresh) { body() } else body()
        }
        if (sticky != null) Surface(shadowElevation = 8.dp, color = Color.White) { Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) { sticky() } }
    }
}

@Composable
internal fun Card621(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)

@Composable
internal fun StateLine(text: String, error: Boolean = false, retry: (() -> Unit)? = null) {
    Card621 {
        Text(text, color = if (error) Brand.Danger else Brand.Muted, fontSize = 14.sp)
        if (retry != null) TextButton(retry) { Text("Try again", color = Brand.Primary, fontWeight = FontWeight.Bold) }
    }
}

private fun fileName(ctx: Context, u: Uri): String = runCatching {
    ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}.getOrNull() ?: "file"

// ===================================================================== Report Center
/** Report a listing (type "property"), a person ("user"), a service job ("service", ref LSC-…), an escrow order ("order", ref) or a message. */
@Composable
fun SubmitReportScreen(repo: Repo, type: String, id: String, ref: String, onBack: () -> Unit, done: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var t by remember { mutableStateOf<JSONObject?>(null) }
    var reasons by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var order by remember { mutableStateOf(ref) }
    var anon by remember { mutableStateOf(false) }
    var files by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { us -> files = (files + us).distinct().take(5) }
    fun load() { scope.launch {
        error = ""
        online { repo.session.fresh("GET", "/reports/target?type=" + Uri.encode(type) + "&id=" + Uri.encode(id.ifEmpty { ref })) }
            .onSuccess { t = it.optJSONObject("target"); reasons = it.optJSONArray("reasons")?.let { a -> (0 until a.length()).map { i -> a.optString(i) } } ?: emptyList() }
            .onFailure { error = friendly(it) }
    } }
    LaunchedEffect(Unit) { load() }
    fun send() {
        busy = true; error = ""; progress = "Sending report…"
        scope.launch {
            val body = JSONObject().put("target_type", type).put("reason", reason).put("details", details.trim()).put("order_ref", order.trim()).put("anonymous", anon)
            if (type == "service" || type == "order") body.put("target_ref", ref.ifEmpty { id }) else body.put("target_id", id)
            val r = online { repo.session.fresh("POST", "/reports", body) }
            r.onFailure { error = friendly(it); busy = false; progress = "" }
            val ticket = r.getOrNull()?.str("ticket") ?: return@launch
            // evidence goes privately to the report, one file at a time
            var sent = 0
            for ((i, u) in files.withIndex()) {
                progress = "Adding evidence ${i + 1} of ${files.size}…"
                val f = withContext(Dispatchers.IO) { runCatching {
                    val mime = ctx.contentResolver.getType(u) ?: "application/octet-stream"
                    val ext = if (mime == "application/pdf") ".pdf" else if (mime == "image/png") ".png" else if (mime == "image/webp") ".webp" else ".jpg"
                    val tmp = java.io.File(ctx.cacheDir, "rp_" + System.nanoTime() + ext)
                    ctx.contentResolver.openInputStream(u)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                    Pair(tmp, mime)
                }.getOrNull() }
                if (f != null) { online { repo.session.siteUpload("/api/mobile/v1/reports/$ticket/evidence", "file", f.first, f.second, "") }.onSuccess { sent++ }; f.first.delete() }
            }
            busy = false; progress = ""
            done(ticket)
        }
    }
    val canSend = t != null && reason.isNotEmpty() && (reason != "Something else" || details.trim().length >= 10) && !busy
    ScreenTemplate("Report a problem", onBack, sticky = { PrimaryButton(if (busy) progress.ifEmpty { "Sending…" } else "Send report", { send() }, Modifier.fillMaxWidth(), enabled = canSend, loading = busy) }) {
        val x = t
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        // the context card is locked to what is reported
        Card621 {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (x.str("image").isNotEmpty()) AsyncImage(img(x.str("image")), null, Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                else Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Flag, null, tint = Brand.Primary) }
                Column(Modifier.weight(1f)) {
                    Text(x.str("kind"), color = Brand.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(x.str("title"), color = Brand.Ink, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (x.str("subtitle").isNotEmpty()) Text(x.str("subtitle"), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 1)
                }
                Icon(Icons.Outlined.Lock, "Locked to this item", tint = Brand.Muted, modifier = Modifier.size(18.dp))
            }
        }
        Text("What happened?", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Card621 {
            reasons.forEach { r ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).selectable(reason == r, role = Role.RadioButton) { reason = r }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(reason == r, null); Spacer(Modifier.width(6.dp)); Text(r, color = Brand.Ink, fontSize = 14.5.sp)
                }
            }
        }
        OutlinedTextField(details, { details = it.take(2000) }, Modifier.fillMaxWidth(), minLines = 4, label = { Text(if (reason == "Something else") "Details (needed)" else "Details") },
            placeholder = { Text("What happened, when, and anything we should check") })
        OutlinedTextField(order, { order = it.filter { c -> c.isLetterOrDigit() || c == '-' }.take(40) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Order or listing ID (optional)") })
        Card621 {
            Text("Evidence (optional)", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text("Up to 5 photos or PDFs, 12 MB each. Only our trust & safety team and you can see them.", color = Brand.Muted, fontSize = 12.5.sp)
            files.forEachIndexed { i, u ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AttachFile, null, tint = Brand.Primary, modifier = Modifier.size(18.dp))
                    Text(fileName(ctx, u), Modifier.weight(1f).padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.5.sp)
                    IconButton({ files = files.filterIndexed { j, _ -> j != i } }) { Icon(Icons.Outlined.Close, "Remove file") }
                }
            }
            if (files.size < 5) OutlinedButton({ pick.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")) }, shape = RoundedCornerShape(99.dp)) { Icon(Icons.Outlined.Add, null); Text(" Add photo or PDF") }
        }
        Card621 {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Report anonymously", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    Text("The person you report is never told who reported them. With this on, our review queue shows \"Anonymous member\" too.", color = Brand.Muted, fontSize = 12.5.sp)
                }
                Switch(anon, { anon = it })
            }
        }
        if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.5.sp)
    }
}

@Composable
fun ReportConfirmationScreen(ticket: String, onDone: () -> Unit, openMine: () -> Unit) {
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    ScreenTemplate("Report sent", onDone, sticky = { PrimaryButton("Done", onDone, Modifier.fillMaxWidth()) }) {
        Card621 {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.CheckCircle, null, tint = Brand.Primary, modifier = Modifier.size(32.dp)) }
            Text("Report received", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink)
            Text("Your ticket", color = Brand.Muted, fontSize = 12.5.sp)
            Text(ticket, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = Brand.Primary)
            Text("Our trust & safety team reviews it. You will get a notification when it moves from Received to Under Review and to Resolved.", color = Brand.Muted, fontSize = 13.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Ticket", ticket)); copied = true }, shape = RoundedCornerShape(99.dp)) { Text(if (copied) "Copied" else "Copy ticket") }
                OutlinedButton(openMine, shape = RoundedCornerShape(99.dp)) { Text("My reports") }
            }
        }
    }
}

private fun stageColors(step: Int): Pair<Color, Color> = when (step) { 2 -> Color(0xFFFEF3C7) to Color(0xFF92400E); 3 -> Color(0xFFDCFCE7) to Color(0xFF15803D); else -> Color(0xFFDBEAFE) to Color(0xFF1D4ED8) }

@Composable
fun MyReportsScreen(repo: Repo, onBack: () -> Unit, open: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/reports") }.onSuccess { rows = it.optJSONArray("reports").objects(); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("My Reports", onBack, busy, { load() }) {
        val l = rows
        Text("Reports you made about listings, profiles, service jobs and orders. Each one moves Received → Under Review → Resolved.", color = Brand.Muted, fontSize = 13.sp)
        when {
            l == null && error.isNotEmpty() -> StateLine(error, true) { load() }
            l == null -> StateLine("Loading…")
            l.isEmpty() -> StateLine("No reports yet. If something looks wrong, use Report on the listing, profile, service job or order.")
            else -> l.forEach { o ->
                val (bg, fg) = stageColors(o.optInt("step", 1)); val tg = o.optJSONObject("target")
                Card621(Modifier.clickable { open(o.str("ticket")) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(o.str("ticket") + " · " + o.str("reason"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text((tg?.str("kind") ?: "") + " · " + (tg?.str("title") ?: "") + " · " + o.str("created_at").take(10), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(o.str("stage"), color = fg, fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun ReportDetailScreen(repo: Repo, ticket: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var o by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/reports/" + Uri.encode(ticket)) }.onSuccess { o = it.optJSONObject("report"); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Report $ticket", onBack, busy, { load() }) {
        val x = o
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val tg = x.optJSONObject("target")
        Text((tg?.str("kind") ?: "") + " · " + (tg?.str("title") ?: ""), color = Brand.Muted, fontSize = 13.5.sp)
        // Received → Under Review → Resolved
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Received", "Under Review", "Resolved").forEachIndexed { i, s ->
                val on = x.optInt("step", 1) >= i + 1
                Text(s, Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Brand.Primary else Brand.MintSoft).padding(vertical = 10.dp), color = if (on) Color.White else Brand.Muted,
                    fontWeight = FontWeight.Bold, fontSize = 12.5.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1)
            }
        }
        Card621 {
            Text(x.str("reason"), fontWeight = FontWeight.Bold, color = Brand.Ink)
            if (x.str("details").isNotEmpty()) Text(x.str("details"), color = Brand.Ink, fontSize = 14.sp)
            if (x.str("order_ref").isNotEmpty()) Text("Order / listing ID: " + x.str("order_ref"), color = Brand.Muted, fontSize = 12.5.sp)
            Text((if (x.optBoolean("anonymous")) "Sent anonymously" else "Sent with your name (never shown to the person you reported)") + " · " + x.str("created_at").take(16), color = Brand.Muted, fontSize = 12.5.sp)
            val ev = x.optJSONArray("evidence").objects()
            if (ev.isNotEmpty()) Text("Evidence: " + ev.size + (if (ev.size == 1) " file" else " files") + " (private to you and our team)", color = Brand.Muted, fontSize = 12.5.sp)
        }
        if (x.str("outcome").isNotEmpty()) Card621 { Text("Outcome", fontWeight = FontWeight.Bold, color = Brand.Ink); Text(x.str("outcome"), color = Brand.Ink, fontSize = 14.sp) }
    }
}

// ===================================================================== Money: bank accounts and statements
@Composable
fun BankAccountsScreen(repo: Repo, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var msg by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var bank by remember { mutableStateOf<JSONObject?>(null) }
    var acct by remember { mutableStateOf("") }
    var find by remember { mutableStateOf("") }
    var removing by remember { mutableStateOf<JSONObject?>(null) }
    // v3.28.0: a failed withdrawal: Retry (same bank) or Switch bank, once per failure; Verify asks the bank about the account
    var retryFor by remember { mutableStateOf<Pair<JSONObject, Int>?>(null) }
    val verified = remember { mutableStateMapOf<Int, String>() }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/wallet/banks") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String, body: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", path, body) }.onSuccess { msg = it.str("message"); adding = false; acct = ""; bank = null; load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate("Bank Accounts", onBack, busy, { load() }, sticky = if (adding) ({
        val b = bank
        PrimaryButton(if (busy) "Checking with the bank…" else "Check and save", { if (b != null) act("/wallet/banks", JSONObject().put("bank_code", b.str("code")).put("account_number", acct)) }, Modifier.fillMaxWidth(), enabled = b != null && acct.length == 10 && !busy, loading = busy)
    }) else null) {
        val x = d
        Text("Withdrawals go to an account in your own name. We ask the bank for the account name and show it here.", color = Brand.Muted, fontSize = 13.sp)
        if (msg.isNotEmpty()) Text(msg, color = Brand.Primary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val mine = x.optJSONArray("banks").objects()
        if (mine.isEmpty() && !adding) StateLine("No bank account yet.")
        mine.forEach { b ->
            val mono = b.optJSONObject("mono")
            Card621 {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(runCatching { Color(android.graphics.Color.parseColor(mono?.str("color") ?: "#0f766e")) }.getOrDefault(Brand.Primary)), contentAlignment = Alignment.Center) {
                        Text(mono?.str("text")?.ifEmpty { null } ?: b.str("bank_name").take(2).uppercase(), color = Color.White, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(b.str("bank_name"), fontWeight = FontWeight.Bold, color = Brand.Ink)
                        Text(b.str("account") + " · " + b.str("account_name"), color = Brand.Muted, fontSize = 13.sp)
                    }
                    if (b.optBoolean("is_default")) Text("Default", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (b.optBoolean("fintech")) Chip621("Fintech wallet", Color(0xFFDBEAFE), Color(0xFF1D4ED8))
                    if (!b.optBoolean("confirmed")) Chip621("Not confirmed by the bank", Color(0xFFFEF3C7), Color(0xFF92400E))
                    else if (!b.optBoolean("name_matches")) Chip621("Name differs · checked first", Color(0xFFFEF3C7), Color(0xFF92400E))
                    else Chip621("✓ Name matched", Color(0xFFDCFCE7), Color(0xFF15803D))
                }
                b.optJSONObject("last_fail")?.let { f ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF2F2)).border(1.dp, Color(0xFFFECACA), RoundedCornerShape(12.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Last withdrawal failed" + (if (f.has("amount")) " · " + money2(f.optDouble("amount"), f.str("currency")) else ""), color = Color(0xFF991B1B), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        // the gateway's own words, then our reason if it adds something
                        Text(f.str("gateway").ifEmpty { f.str("reason") }.ifEmpty { "No reason was given by the payment gateway." }, color = Brand.Ink, fontSize = 13.sp)
                        if (f.str("gateway").isNotEmpty() && f.str("reason").isNotEmpty() && f.str("reason") != f.str("gateway")) Text(f.str("reason"), color = Brand.Muted, fontSize = 12.sp)
                        val rt = f.optJSONObject("retry")
                        if (rt != null) Text("Already retried: " + rt.str("reference") + " · " + rt.str("status") + ". Nothing more will be sent for this failure.", color = Brand.Muted, fontSize = 12.sp)
                        else if (f.optInt("payout_id") > 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton({ retryFor = Pair(f, b.optInt("id")) }, enabled = !busy) { Text("Retry", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                            if (mine.size > 1) TextButton({ retryFor = Pair(f, mine.first { it.optInt("id") != b.optInt("id") }.optInt("id")) }, enabled = !busy) { Text("Switch bank", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                            TextButton({ val id = b.optInt("id"); verified[id] = "Asking the bank…"; scope.launch {
                                online { repo.session.fresh("POST", "/wallet/withdraw/check", JSONObject().put("bank_id", id)) }
                                    .onSuccess { r -> verified[id] = if (r.optBoolean("valid", true)) "The bank confirmed this account" + (if (r.str("resolved_name").isNotEmpty()) " (" + r.str("resolved_name") + ")." else ".") + (r.optJSONArray("warnings")?.let { w -> (0 until w.length()).joinToString("") { " " + w.optString(it) } } ?: "") else r.str("problem") }
                                    .onFailure { verified[id] = friendly(it) } } }) { Text("Verify", color = Brand.Primary) }
                        }
                        verified[b.optInt("id")]?.let { Text(it, color = Brand.Ink, fontSize = 12.5.sp) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!b.optBoolean("is_default")) TextButton({ act("/wallet/banks/" + b.optInt("id") + "/default") }, enabled = !busy) { Text("Make default", color = Brand.Primary) }
                    TextButton({ removing = b }, enabled = !busy) { Text("Remove", color = Brand.Danger) }
                }
            }
        }
        if (!adding) OutlineButton("Add a bank account", { adding = true; msg = "" }, Modifier.fillMaxWidth())
        else Card621 {
            val b = bank
            if (b == null) {
                OutlinedTextField(find, { find = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Find your bank") })
                x.optJSONArray("bank_list").objects().filter { find.isBlank() || it.str("name").contains(find.trim(), true) }.take(30).forEach { k ->
                    Text(k.str("name"), color = Brand.Ink, fontSize = 14.5.sp, modifier = Modifier.fillMaxWidth().clickable { bank = k }.padding(vertical = 10.dp))
                }
            } else {
                Text(b.str("name") + "  (change)", color = Brand.Primary, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { bank = null })
                OutlinedTextField(acct, { v -> acct = v.filter { it.isDigit() }.take(10) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("10-digit account number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("We ask your bank for the account name and save the name it gives.", color = Brand.Muted, fontSize = 12.5.sp)
            }
            TextButton({ adding = false; bank = null; acct = "" }) { Text("Cancel", color = Brand.Muted) }
        }
    }
    retryFor?.let { (f, bank0) -> RetryWithdrawDialog(repo, f, bank0, mine621(d), { retryFor = null }) { m -> retryFor = null; msg = m; load() } }
    removing?.let { b ->
        AlertDialog({ removing = null }, title = { Text("Remove this bank account?") }, text = { Text(b.str("bank_name") + " " + b.str("account") + " · " + b.str("account_name")) },
            confirmButton = { TextButton({ removing = null; act("/wallet/banks/" + b.optInt("id") + "/remove") }) { Text("Remove", color = Brand.Danger) } },
            dismissButton = { TextButton({ removing = null }) { Text("Keep") } })
    }
}

@Composable
internal fun Chip621(text: String, bg: Color, fg: Color) = Text(text, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp))

@Composable
fun StatementsExportScreen(repo: Repo, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(java.time.YearMonth.now().minusMonths(1).toString()) }
    var cur by remember { mutableStateOf("NGN") }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/wallet/statements") }.onSuccess { list = it.optJSONArray("statements").objects(); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load(); online { repo.session.fresh("GET", "/wallet/summary") }.onSuccess { s -> s.str("currency").takeIf { it.isNotEmpty() }?.let { cur = it } } }
    val months = remember { (0 until 12).map { java.time.YearMonth.now().minusMonths(it.toLong()) } }
    ScreenTemplate("Statements", onBack, busy, { load() }, sticky = {
        PrimaryButton(if (busy) "Making the statement…" else "Make PDF statement", {
            busy = true; msg = ""
            scope.launch {
                online { repo.session.fresh("POST", "/wallet/statements", JSONObject().put("kind", "monthly").put("month", month).put("currency", cur)) }
                    .onSuccess { r -> val ref = r.optJSONObject("statement")?.str("ref") ?: ""; msg = savePdf(ctx, repo.session, "/wallet/statements/" + Uri.encode(ref) + ".pdf", "Landlordspaces-statement-$ref.pdf"); load() }
                    .onFailure { msg = friendly(it) }
                busy = false
            }
        }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
    }) {
        Text("A statement is made from your wallet ledger for the month you choose, with a QR code anyone can scan to check it.", color = Brand.Muted, fontSize = 13.sp)
        Card621 {
            Text("Month", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                months.forEach { m -> val k = m.toString(); val on = k == month
                    Text(m.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) + " " + m.year, color = if (on) Color.White else Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Brand.MintSoft).clickable { month = k }.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
            Text("Currency: $cur", color = Brand.Muted, fontSize = 12.5.sp)
        }
        if (msg.isNotEmpty()) Text(msg, color = Brand.Primary, fontSize = 13.5.sp)
        Text("Issued statements", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        val l = list
        when {
            l == null && error.isNotEmpty() -> StateLine(error, true) { load() }
            l == null -> StateLine("Loading…")
            l.isEmpty() -> StateLine("None yet.")
            else -> l.take(24).forEach { s ->
                Card621(Modifier.clickable { scope.launch { msg = savePdf(ctx, repo.session, "/wallet/statements/" + Uri.encode(s.str("ref")) + ".pdf", "Landlordspaces-statement-" + s.str("ref") + ".pdf") } }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.PictureAsPdf, null, tint = Brand.Primary)
                        Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(s.str("period"), color = Brand.Ink, fontWeight = FontWeight.SemiBold); Text(s.str("wallet") + " · " + s.str("currency") + " · " + s.optInt("lines") + " lines", color = Brand.Muted, fontSize = 12.5.sp) }
                        Icon(Icons.Outlined.Download, "Download", tint = Brand.Muted)
                    }
                }
            }
        }
    }
}

@Composable
internal fun Modifier.horizontalScroll621(): Modifier = this.then(Modifier.horizontalScroll(rememberScrollState()))

// ===================================================================== Escrow: Dispute Center and the fund sheet
@Composable
fun DisputeCenterScreen(repo: Repo, onBack: () -> Unit, openRoom: (String) -> Unit, openReports: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>?>(null) }
    var cur by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/escrow") }.onSuccess { x -> cur = x.str("currency"); rows = x.optJSONArray("holds").objects().filter { it.str("status").startsWith("Disputed", true) || it.optBoolean("disputed") }; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Dispute Center", onBack, busy, { load() }) {
        Text("Escrow orders with a dispute. The money stays held until our team decides; nothing is released while a dispute is open.", color = Brand.Muted, fontSize = 13.sp)
        val l = rows
        when {
            l == null && error.isNotEmpty() -> StateLine(error, true) { load() }
            l == null -> StateLine("Loading…")
            l.isEmpty() -> StateLine("No disputes. To raise one, open the order under Escrow & Holds and tap \"Something wrong? Raise a dispute\".")
            else -> l.forEach { h ->
                Card621(Modifier.clickable { openRoom(h.str("ref")) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(h.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(h.str("ref") + " · " + h.str("status"), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 1)
                        }
                        Text(money2(h.optDouble("amount", 0.0), h.str("currency").ifEmpty { cur.ifEmpty { "NGN" } }), fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                    }
                }
            }
        }
        OutlineButton("My Reports", openReports, Modifier.fillMaxWidth())
    }
}

/** FundEscrowSheet: pay for an escrow order. Wallet when Available covers it; Split-Pay (wallet first, the rest by card, bank or
 *  USSD) is chosen by itself when the order is more than Available; Card/Bank pays it all through the gateway. Money moves only
 *  through the Wallet Engine (POST /escrow/fund); a gateway payment is followed until the order exists. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FundEscrowSheet(repo: Repo, draft: JSONObject, total: Double, currency: String, onDone: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var avail by remember { mutableStateOf<Double?>(null) }
    var how by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var waiting by remember { mutableIntStateOf(0) }
    var waitPay by remember { mutableStateOf<Pair<String, String>?>(null) } // v3.28.0: (payment ref, order ref) for Reservations and Inspections
    LaunchedEffect(Unit) {
        online { repo.session.fresh("GET", "/wallet/summary?currency=" + Uri.encode(currency)) }.onSuccess { s ->
            val a = s.optJSONObject("balances")?.optDouble("available", 0.0) ?: 0.0; avail = a
            how = if (a >= total) "wallet" else if (a > 0) "split" else "card" // Split-Pay only when the order is more than Available
        }.onFailure { msg = friendly(it) }
    }
    // after a card/bank payment the order is made by the server; check until it exists
    LaunchedEffect(waiting) {
        if (waiting <= 0) return@LaunchedEffect
        repeat(40) {
            delay(3000)
            val i = online { repo.session.fresh("GET", "/escrow/intent/$waiting") }.getOrNull()?.optJSONObject("intent")
            when (i?.str("status")) {
                "done" -> { onDone(i!!.str("result_ref")); return@LaunchedEffect }
                "failed", "cancelled" -> { msg = i!!.str("message").ifEmpty { "The payment did not go through. Nothing was charged." }; busy = false; waiting = 0; return@LaunchedEffect }
            }
        }
        msg = "We are still waiting for the payment. It shows under Escrow & Holds as soon as it arrives."; busy = false; waiting = 0
    }
    // Reservations and Property Inspections: the server confirms the payment, then the Order Room opens
    LaunchedEffect(waitPay) {
        val (pref, oref) = waitPay ?: return@LaunchedEffect
        repeat(40) {
            delay(3000)
            val p = online { repo.session.fresh("GET", "/payments/" + Uri.encode(pref)) }.getOrNull()
            when (p?.str("status")) {
                "paid" -> { onDone(oref); return@LaunchedEffect }
                "failed", "cancelled" -> { msg = p.str("message").ifEmpty { "The payment was not completed. Nothing was taken." }; busy = false; waitPay = null; return@LaunchedEffect }
            }
        }
        msg = "We are still waiting for the payment. It shows under Escrow & Holds as soon as it arrives."; busy = false; waitPay = null
    }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Pay into escrow", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink)
            Text(when (draft.optString("kind")) {
                "reservation" -> "Your deposit is held in escrow, not paid to the agent. It moves on only when you choose Go ahead after the visit."
                "inspect" -> "Your deposit and the inspection fee are held in escrow. The inspector is paid only after you accept the report."
                else -> "The money is held safely and released only when you confirm the work is done." }, color = Brand.Muted, fontSize = 13.sp)
            val a = avail
            Row { Text("Order total", Modifier.weight(1f), color = Brand.Muted); Text(money2(total, currency), fontWeight = FontWeight.ExtraBold, color = Brand.Ink) }
            if (a != null) Row { Text("Wallet available", Modifier.weight(1f), color = Brand.Muted); Text(money2(a, currency), fontWeight = FontWeight.Bold, color = Brand.Ink) }
            val opts = buildList {
                if (a != null && a >= total) add("wallet" to "Wallet · " + money2(total, currency))
                if (a != null && a > 0 && a < total) add("split" to "Split-Pay · " + money2(a, currency) + " from wallet + " + money2(total - a, currency) + " by card, bank or USSD")
                add("card" to "Card, bank or USSD · " + money2(total, currency))
            }
            opts.forEach { (k, l) ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (how == k) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp)).selectable(how == k, role = Role.RadioButton) { how = k }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(how == k, null); Spacer(Modifier.width(8.dp)); Text(l, color = Brand.Ink, fontSize = 14.sp)
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
            PrimaryButton(if (waiting > 0 || waitPay != null) "Waiting for the payment…" else if (busy) "Starting…" else "Pay " + money2(total, currency), {
                busy = true; msg = ""
                scope.launch {
                    online { repo.session.fresh("POST", "/escrow/fund", JSONObject(draft.toString()).put("how", how)) }
                        .onSuccess { r ->
                            when {
                                r.str("redirect").isNotEmpty() && r.str("payment_ref").isNotEmpty() -> { openTab(ctx, r.str("redirect")); waitPay = Pair(r.str("payment_ref"), r.str("ref")) }
                                r.str("redirect").isNotEmpty() -> { openTab(ctx, r.str("redirect")); waiting = r.optInt("intent") }
                                r.str("ref").isNotEmpty() -> onDone(r.str("ref"))
                                else -> { msg = r.str("message").ifEmpty { "Done." }; busy = false }
                            }
                        }
                        .onFailure { msg = friendly(it); busy = false }
                }
            }, Modifier.fillMaxWidth(), enabled = how.isNotEmpty() && !busy && waiting == 0 && waitPay == null, loading = busy)
        }
    }
}

private fun mine621(d: JSONObject?): List<JSONObject> = d?.optJSONArray("banks").objects()

/** Retry a failed withdrawal once, to the same bank or another saved one. The server refuses a second retry of the same failure. */
@Composable
private fun RetryWithdrawDialog(repo: Repo, f: JSONObject, bank0: Int, banks: List<JSONObject>, onClose: () -> Unit, done: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var bank by remember { mutableIntStateOf(bank0) }
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    AlertDialog({ if (!busy) onClose() }, title = { Text("Retry withdrawal · " + money2(f.optDouble("amount"), f.str("currency"))) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("The failed withdrawal was returned to your wallet. This sends the same amount once more.", fontSize = 13.sp, color = Brand.Muted)
            banks.forEach { b -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).selectable(bank == b.optInt("id"), role = Role.RadioButton) { bank = b.optInt("id") }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(bank == b.optInt("id"), null); Spacer(Modifier.width(6.dp))
                Text(b.str("bank_name") + " " + b.str("account") + (if (b.optInt("id") == bank0 && b.optJSONObject("last_fail") != null) " (failed last time)" else ""), fontSize = 13.5.sp) } }
            OutlinedTextField(pin, { v -> pin = v.filter { it.isDigit() }.take(6) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Wallet PIN") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation())
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
        } },
        confirmButton = { TextButton({
            busy = true; error = ""
            scope.launch {
                online { repo.session.fresh("POST", "/wallet/withdraw/retry", JSONObject().put("payout_id", f.optInt("payout_id")).put("bank_id", bank).put("pin", pin)) }
                    .onSuccess { r -> done(r.str("message")) }.onFailure { error = friendly(it) }
                busy = false
            }
        }, enabled = !busy && pin.length >= 4) { Text(if (busy) "Sending…" else "Send again", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel") } })
}
