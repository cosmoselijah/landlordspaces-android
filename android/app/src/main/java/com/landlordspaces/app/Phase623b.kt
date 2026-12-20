package com.landlordspaces.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

// v3.28.0 (website phase 623): Phase 3 native screens, all on the website's own rules and records.
//  - Tenant Manager: home (what needs action, rent reminders, houses, tenants), tenant detail (record a payment, remind,
//    confirm or reject a "paid" claim), receipts.
//  - Inspections: inspector jobs (take / drop), the checklist report from the property (GPS check-in, photos, video,
//    checklist), and the client's report (accept and pay the inspector, or question it).
//  - Pro profile; Agency Hub team (members, add by email, remove; plan seats and permissions as on the website).

data object TmHomeRoute : Screen
data class TmTenantRoute(val id: Int) : Screen
data object TmReceiptsRoute : Screen
data object InspectJobsRoute : Screen
data class InspectJobRoute(val id: Int) : Screen
data class InspectReportRoute(val id: String) : Screen
data class ProProfileRoute(val id: Int) : Screen
data object AgencyRoute : Screen

private fun stateColors(st: String): Pair<Color, Color> = when {
    st.contains("overdue", true) || st.contains("late", true) -> Color(0xFFFEE2E2) to Color(0xFFB91C1C)
    st.contains("due", true) -> Color(0xFFFEF3C7) to Color(0xFF92400E)
    st.contains("paid", true) || st == "ok" || st.contains("up to date", true) -> Color(0xFFDCFCE7) to Color(0xFF15803D)
    else -> Color(0xFFE2E8F0) to Color(0xFF334155)
}

// ===================================================================== Tenant Manager
@Composable
fun TenantManagerHomeScreen(repo: Repo, onBack: () -> Unit, openTenant: (Int) -> Unit, openReceipts: () -> Unit, openWeb: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var rejecting by remember { mutableStateOf<JSONObject?>(null) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/tm/overview") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String, body: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", path, body) }.onSuccess { msg = it.str("message"); load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate("Tenant Manager", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        if (!x.optBoolean("enrolled")) {
            Card621 { Text("Set up Tenant Manager", fontWeight = FontWeight.Bold, color = Brand.Ink); Text("Add your houses and tenants once; rent reminders, receipts and arrears then run by themselves.", color = Brand.Muted, fontSize = 13.sp)
                PrimaryButton("Set up on the full page", { openWeb("Tenant Manager (full page)", "/pro/tenants") }, Modifier.fillMaxWidth()) }
            return@ScreenTemplate
        }
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        val t = x.optJSONObject("totals") ?: JSONObject()
        val cur = t.optJSONObject("by_currency")?.keys()?.asSequence()?.firstOrNull() ?: "NGN"
        val kpis = listOf("Tenants" to t.optInt("tenants").toString(), "Occupied" to (t.optInt("occupied").toString() + " of " + t.optInt("flats")),
            "Owing" to money2(t.optDouble("owing"), cur), "Overdue" to money2(t.optDouble("overdue"), cur),
            "Collected this month" to money2(t.optDouble("collected_month"), cur), "Collection rate" to (if (t.isNull("rate")) "—" else t.optInt("rate").toString() + "%"))
        kpis.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { (k, v) ->
            Card621(Modifier.weight(1f)) { Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink, maxLines = 1); Text(k, color = Brand.Muted, fontSize = 12.sp) } } } }
        if ((t.optJSONObject("by_currency")?.length() ?: 0) > 1) Text("Amounts above are in $cur. Tenants paying in other currencies are listed with their own currency.", color = Brand.Muted, fontSize = 12.sp)

        // payment claims from tenants ("I have paid")
        val claims = x.optJSONArray("claims").objects()
        if (claims.isNotEmpty()) {
            Text("Payments to confirm", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            claims.forEach { c -> Card621 {
                Text(c.str("tenant") + " says they paid " + money2(c.optDouble("amount"), c.str("currency")), fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                Text(c.str("paid_on") + " · " + c.str("method") + (if (c.str("reference").isNotEmpty()) " · ref " + c.str("reference") else ""), color = Brand.Muted, fontSize = 12.5.sp)
                Text("Confirm only after you see the money in your account.", color = Brand.Muted, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ act("/tm/claims/" + c.optInt("id") + "/confirm") }, enabled = !busy) { Text("Confirm received", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                    TextButton({ rejecting = c }, enabled = !busy) { Text("Not received", color = Brand.Danger) }
                }
            } }
        }
        // rent reminders: overdue and due soon
        val a = x.optJSONObject("action") ?: JSONObject()
        val over = a.optJSONArray("overdue").objects(); val soon = a.optJSONArray("due_soon").objects(); val leases = a.optJSONArray("leases").objects()
        Text("Rent reminders", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        if (over.isEmpty() && soon.isEmpty()) StateLine("Nobody is overdue or due soon.")
        (over + soon).forEach { r -> TenantLine(r, { openTenant(r.optInt("id")) }) {
            if (r.str("email").isNotEmpty()) TextButton({ act("/tm/tenants/" + r.optInt("id") + "/remind") }, enabled = !busy) { Text("Remind", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        } }
        if (leases.isNotEmpty()) {
            Text("Leases ending within 60 days", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            leases.forEach { r -> TenantLine(r, { openTenant(r.optInt("id")) }) { Text(r.optInt("days_left").toString() + " days", color = Brand.Muted, fontSize = 12.5.sp) } }
        }
        val houses = x.optJSONArray("houses").objects()
        Text("Houses (" + houses.size + ")", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        houses.forEach { h -> Card621 {
            Text(h.str("name"), fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(listOf(h.str("address"), h.str("city")).filter { it.isNotEmpty() }.joinToString(", "), color = Brand.Muted, fontSize = 12.5.sp)
            Text(h.optInt("occupied").toString() + " of " + h.optInt("units") + " flats let · " + money2(h.optDouble("monthly"), h.str("currency")) + " a month" + (if (h.optDouble("owing") > 0) " · " + money2(h.optDouble("owing"), h.str("currency")) + " owing" else ""), color = Brand.Ink, fontSize = 13.sp)
        } }
        val all = x.optJSONArray("tenants").objects()
        Text("Tenants (" + all.count { it.str("status") == "active" } + " active)", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        all.forEach { r -> TenantLine(r, { openTenant(r.optInt("id")) }) {} }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("Receipts", openReceipts, Modifier.weight(1f))
            OutlineButton("Add house or tenant", { openWeb("Tenant Manager (full page)", "/pro/tenants") }, Modifier.weight(1f))
        }
    }
    rejecting?.let { c -> var why by remember { mutableStateOf("") }
        AlertDialog({ rejecting = null }, title = { Text("Payment not received?") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(c.str("tenant") + " is told the payment was not found.", fontSize = 13.sp); OutlinedTextField(why, { why = it.take(200) }, Modifier.fillMaxWidth(), label = { Text("Reason (optional)") }) } },
            confirmButton = { TextButton({ val id = c.optInt("id"); rejecting = null; act("/tm/claims/$id/reject", JSONObject().put("reason", why.trim())) }) { Text("Reject claim", color = Brand.Danger) } },
            dismissButton = { TextButton({ rejecting = null }) { Text("Cancel") } })
    }
}

@Composable
private fun TenantLine(r: JSONObject, open: () -> Unit, trailing: @Composable () -> Unit) {
    Card621(Modifier.clickable(onClick = open)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.str("name"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(r.str("house") + " · " + r.str("flat"), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 1)
                val line = when {
                    r.optDouble("overdue") > 0 -> money2(r.optDouble("overdue"), r.str("currency")) + " overdue"
                    r.str("next_due").isNotEmpty() && r.str("status") == "active" -> "Next due " + r.str("next_due") + (if (r.optDouble("next_balance") > 0) " · " + money2(r.optDouble("next_balance"), r.str("currency")) else "")
                    else -> r.str("status").replaceFirstChar { it.uppercase() }
                }
                Text(line, color = if (r.optDouble("overdue") > 0) Brand.Danger else Brand.Ink, fontSize = 12.5.sp)
            }
            if (r.str("status") == "active") { val (bg, fg) = stateColors(r.str("state")); Chip621(r.str("state").replaceFirstChar { it.uppercase() }, bg, fg) }
            trailing()
        }
    }
}

@Composable
fun TenantDetailScreen(repo: Repo, id: Int, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<JSONObject?>(null) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/tm/tenants/$id") }.onSuccess { d = it.optJSONObject("tenant"); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String, body: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", path, body) }.onSuccess { msg = it.str("message"); load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate(d?.str("name")?.ifEmpty { null } ?: "Tenant", onBack, busy, { load() }) {
        val t = d
        if (t == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = t.str("currency")
        Text(t.str("house") + " · " + t.str("flat"), color = Brand.Muted, fontSize = 13.sp)
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Card621 {
            Text("Rent " + money2(t.optDouble("rent"), cur) + " · " + t.str("frequency"), fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text("Owing " + money2(t.optDouble("owing"), cur) + (if (t.str("next_due").isNotEmpty()) " · next due " + t.str("next_due") else ""), color = if (t.optDouble("owing") > 0) Brand.Danger else Brand.Ink, fontSize = 13.sp)
            Text("Lease " + t.str("lease_start").ifEmpty { "—" } + " to " + t.str("lease_end").ifEmpty { "—" } + (if (t.optBoolean("auto_remind")) " · automatic reminders on" else " · automatic reminders off"), color = Brand.Muted, fontSize = 12.5.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (t.str("phone").isNotEmpty()) OutlinedButton({ openDialer(ctx, t.str("phone")) }, Modifier.weight(1f)) { Icon(Icons.Outlined.Call, null, Modifier.size(16.dp)); Text(" Call") }
                if (t.str("whatsapp").ifEmpty { t.str("phone") }.isNotEmpty()) OutlinedButton({ openWhatsApp(ctx, t.str("whatsapp").ifEmpty { t.str("phone") }) }, Modifier.weight(1f)) { Icon(Icons.Outlined.Chat, null, Modifier.size(16.dp)); Text(" WhatsApp") }
            }
        }
        t.optJSONArray("claims").objects().forEach { c -> Card621 {
            Text("Says they paid " + money2(c.optDouble("amount"), cur) + " on " + c.str("paid_on"), fontWeight = FontWeight.SemiBold, color = Brand.Ink)
            Row { TextButton({ act("/tm/claims/" + c.optInt("id") + "/confirm") }, enabled = !busy) { Text("Confirm received", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                TextButton({ act("/tm/claims/" + c.optInt("id") + "/reject") }, enabled = !busy) { Text("Not received", color = Brand.Danger) } }
        } }
        val open = t.optJSONArray("open").objects()
        Text("Open charges", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        if (open.isEmpty()) StateLine("Nothing is owing.")
        open.forEach { c -> Card621 {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(c.str("label"), fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    Text("Due " + c.str("due_date") + " · balance " + money2(c.optDouble("balance"), cur) + (if (c.optDouble("late_fee") > 0) " (incl. " + money2(c.optDouble("late_fee"), cur) + " late fee)" else ""), color = Brand.Muted, fontSize = 12.5.sp)
                }
                val (bg, fg) = stateColors(c.str("state")); Chip621(c.str("state").replaceFirstChar { it.uppercase() }, bg, fg)
            }
            TextButton({ paying = c }, enabled = !busy) { Text("Record payment", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        } }
        if (open.isNotEmpty() && t.str("email").isNotEmpty()) OutlineButton("Send a reminder by email", { act("/tm/tenants/$id/remind") }, Modifier.fillMaxWidth())
        val rc = t.optJSONArray("receipts").objects()
        if (rc.isNotEmpty()) {
            Text("Receipts", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            rc.forEach { r -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(r.str("receipt_no").ifEmpty { "—" } + " · " + r.str("paid_on"), Modifier.weight(1f), color = Brand.Ink, fontSize = 13.sp)
                Text(money2(r.optDouble("amount"), cur) + (if (r.str("status") != "confirmed") " · " + r.str("status") else ""), color = Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } }
        }
        val rq = t.optJSONArray("requests").objects()
        if (rq.isNotEmpty()) { Text("Repair requests", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); rq.forEach { r -> Text("• " + r.str("title") + " · " + r.str("status"), color = Brand.Ink, fontSize = 13.sp) } }
        OutlineButton("Lease, charges and notes (full page)", { openWeb(t.str("name"), t.str("web")) }, Modifier.fillMaxWidth())
    }
    paying?.let { c -> RecordPaymentDialog(c, d?.str("currency") ?: "NGN", { paying = null }) { body -> paying = null; act("/tm/tenants/$id/pay/" + c.optInt("id"), body) } }
}

@Composable
private fun RecordPaymentDialog(c: JSONObject, cur: String, onClose: () -> Unit, save: (JSONObject) -> Unit) {
    var full by remember { mutableStateOf(true) }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(java.time.LocalDate.now().toString()) }
    var method by remember { mutableStateOf("bank transfer") }
    var ref by remember { mutableStateOf("") }
    AlertDialog(onClose, title = { Text("Record payment") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(c.str("label") + " · balance " + money2(c.optDouble("balance"), cur), fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Paid in full", full, { full = true }); Pill("Part payment", !full, { full = false }) }
        if (!full) OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() || it == '.' } }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Amount received ($cur)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(date, { date = it.take(10) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Date received (YYYY-MM-DD)") })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("bank transfer", "cash", "POS").forEach { m -> Pill(m.replaceFirstChar { it.uppercase() }, method == m, { method = m }) } }
        OutlinedTextField(ref, { ref = it.take(80) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Reference (optional)") })
        Text("The tenant gets a receipt by email.", color = Brand.Muted, fontSize = 12.sp)
    } }, confirmButton = { TextButton({ save(JSONObject().put("full", if (full) "1" else "0").put("amount", amount).put("paid_on", date).put("method", method).put("reference", ref.trim())) }, enabled = full || (amount.toDoubleOrNull() ?: 0.0) > 0) { Text("Save", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } })
}

@Composable
fun TmReceiptsScreen(repo: Repo, onBack: () -> Unit, openTenant: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/tm/receipts") }.onSuccess { rows = it.optJSONArray("receipts").objects(); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Receipts", onBack, busy, { load() }) {
        val l = rows
        when {
            l == null && error.isNotEmpty() -> StateLine(error, true) { load() }
            l == null -> StateLine("Loading…")
            l.isEmpty() -> StateLine("No receipts yet. They appear when you record a payment or confirm a tenant's payment.")
            else -> l.forEach { r -> Card621(Modifier.clickable { openTenant(r.optInt("tenant_id")) }) {
                Row { Text(r.str("tenant"), Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Brand.Ink); Text(money2(r.optDouble("amount"), r.str("currency")), fontWeight = FontWeight.ExtraBold, color = Brand.Ink) }
                Text(r.str("receipt_no").ifEmpty { "Claim" } + " · " + r.str("paid_on") + " · " + r.str("method") + (if (r.str("status") != "confirmed") " · " + r.str("status") else ""), color = Brand.Muted, fontSize = 12.5.sp)
            } }
        }
    }
}

// ===================================================================== Inspections
@Composable
fun InspectorJobsScreen(repo: Repo, onBack: () -> Unit, openJob: (Int) -> Unit, openWeb: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/inspect/jobs") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String) { busy = true; scope.launch { online { repo.session.fresh("POST", path) }.onSuccess { msg = it.str("message"); load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate("Inspection jobs", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val me = x.optJSONObject("me"); val rules = x.optJSONObject("rules") ?: JSONObject()
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        if (me == null || me.str("status") != "approved") {
            Card621 {
                Text(if (me == null) "Become an inspector" else "Your application: " + me.str("status"), fontWeight = FontWeight.Bold, color = Brand.Ink)
                Text("Inspectors visit homes for clients who cannot go themselves, and earn " + rules.optInt("share_pct") + "% of each inspection fee. You apply once with your ID and a selfie; our team checks them.", color = Brand.Muted, fontSize = 13.sp)
                if (me == null) PrimaryButton("Apply", { openWeb("Become an inspector", x.str("apply_url")) }, Modifier.fillMaxWidth())
            }
        } else Text("Rating " + (if (me.optInt("ratings") > 0) "★ " + me.optDouble("rating") + " (" + me.optInt("ratings") + ")" else "not yet") + " · " + me.optInt("jobs_done") + " jobs done", color = Brand.Muted, fontSize = 13.sp)
        val mine = x.optJSONArray("mine").objects()
        if (mine.isNotEmpty()) { Text("My jobs", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); mine.forEach { j -> JobCard(j, { openJob(j.optInt("id")) }) {
            if (j.str("status") == "taken") TextButton({ act("/inspect/jobs/" + j.optInt("id") + "/drop") }, enabled = !busy) { Text("Step back", color = Brand.Danger) } } } }
        if (me != null && me.str("status") == "approved") {
            val near = x.optJSONArray("near").objects()
            Text("Open jobs in your areas", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            if (near.isEmpty()) StateLine("No open jobs in your areas right now.")
            near.forEach { j -> JobCard(j, {}) { TextButton({ act("/inspect/jobs/" + j.optInt("id") + "/take") }, enabled = !busy) { Text("Take job", color = Brand.Primary, fontWeight = FontWeight.Bold) } } }
            Text("At the property you check in by GPS (within " + rules.optInt("radius_m") + " m), take at least " + rules.optInt("min_photos") + " photos and a short video, and fill the checklist.", color = Brand.Muted, fontSize = 12.5.sp)
        }
    }
}

@Composable
private fun JobCard(j: JSONObject, open: () -> Unit, actions: @Composable () -> Unit) {
    Card621(Modifier.clickable(onClick = open)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(j.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOf(j.str("area"), j.str("city")).filter { it.isNotEmpty() }.joinToString(", ") + " · " + j.str("visit_date") + (if (j.str("visit_time").isNotEmpty()) " " + j.str("visit_time") else ""), color = Brand.Muted, fontSize = 12.5.sp)
                Text("You earn " + money2(j.optDouble("earn"), j.str("currency")) + " · " + j.str("status"), color = Brand.PrimaryDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
            actions()
        }
    }
}

@Composable
fun InspectorJobChecklistScreen(repo: Repo, id: Int, onBack: () -> Unit, navigate: (Double, Double, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val checks = remember { mutableStateMapOf<String, String>() }
    var fits by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/inspect/jobs/$id") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun upload(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        busy = true; msg = ""
        scope.launch {
            for ((i, u) in uris.withIndex()) {
                msg = "Uploading " + (i + 1) + " of " + uris.size + "…"
                val f = withContext(Dispatchers.IO) { runCatching {
                    val mime = ctx.contentResolver.getType(u) ?: "image/jpeg"
                    val ext = if (mime.startsWith("video")) ".mp4" else if (mime == "image/png") ".png" else ".jpg"
                    val tmp = java.io.File(ctx.cacheDir, "insp_" + System.nanoTime() + ext)
                    ctx.contentResolver.openInputStream(u)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                    Pair(tmp, mime) }.getOrNull() } ?: continue
                online { repo.session.siteUpload("/api/mobile/v1/inspect/jobs/$id/media", "file", f.first, f.second, "") }.onFailure { msg = friendly(it) }
                f.first.delete()
            }
            if (msg.startsWith("Uploading")) msg = ""
            busy = false; load()
        }
    }
    val photos = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { upload(it) }
    val video = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> if (u != null) upload(listOf(u)) }
    fun send() {
        busy = true; msg = "Checking your location…"
        locate(ctx) { fix ->
            val p = fix.point
            if (p == null) { busy = false; msg = "Your location could not be read. Turn on location and try again at the property."; return@locate }
            scope.launch {
                val b = JSONObject().put("lat", p.first).put("lng", p.second).put("fits", fits).put("notes", notes.trim())
                checks.forEach { (k, v) -> b.put("c_$k", v) }
                online { repo.session.fresh("POST", "/inspect/jobs/$id/report", b) }.onSuccess { msg = it.str("message"); load() }.onFailure { msg = friendly(it) }
                busy = false
            }
        }
    }
    val locPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) send() else msg = "Location is needed to prove you were at the property." }
    val x = d
    val canSend = x?.optBoolean("can_report") == true
    ScreenTemplate("Inspection checklist", onBack, sticky = if (canSend) ({
        PrimaryButton(if (busy) msg.ifEmpty { "Sending…" } else "Check in and send report", {
            if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) send() else locPerm.launch(Manifest.permission.ACCESS_FINE_LOCATION)
        }, Modifier.fillMaxWidth(), enabled = !busy && fits.isNotEmpty(), loading = busy)
    }) else null) {
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val j = x.optJSONObject("job") ?: JSONObject(); val rules = x.optJSONObject("rules") ?: JSONObject()
        Text(j.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink)
        Text(x.str("address").ifEmpty { j.str("city") } + " · " + j.str("visit_date") + " " + j.str("visit_time"), color = Brand.Muted, fontSize = 13.sp)
        if (!j.isNull("lat") && !j.isNull("lng")) OutlineButton("Navigate to the property", { navigate(j.optDouble("lat"), j.optDouble("lng"), j.str("title")) }, Modifier.fillMaxWidth())
        if (msg.isNotEmpty() && !busy) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        if (j.str("status") != "taken") { StateLine("This job is " + j.str("status") + "."); return@ScreenTemplate }
        if (!canSend) StateLine("You can send the report on the visit date (" + j.str("visit_date") + ") from the property.")
        val media = x.optJSONArray("media").objects()
        val nPhotos = media.count { it.str("kind") == "image" }; val hasVideo = media.any { it.str("kind") == "video" }
        Text("Photos " + nPhotos + " (at least " + rules.optInt("min_photos") + ") · video " + (if (hasVideo) "added" else "needed"), fontWeight = FontWeight.Bold, color = Brand.Ink)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(media, key = { it.str("url") }) { m -> Box(Modifier.size(86.dp)) {
                if (m.str("kind") == "image") AsyncImage(img(m.str("url")), null, Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                else Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Brand.Ink), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Videocam, "Video", tint = Color.White) }
                Box(Modifier.align(Alignment.TopEnd).padding(3.dp).size(22.dp).clip(CircleShape).background(Color(0xAA000000)).clickable(enabled = !busy) {
                    scope.launch { online { repo.session.fresh("POST", "/inspect/jobs/$id/media/remove", JSONObject().put("url", m.str("url"))) }; load() } }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Remove", Modifier.size(14.dp), tint = Color.White) }
            } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Add photos", { photos.launch("image/*") }, Modifier.weight(1f))
            OutlineButton(if (hasVideo) "Replace video" else "Add video", { video.launch("video/*") }, Modifier.weight(1f))
        }
        Text("Checklist", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        x.optJSONArray("checks").objects().forEach { c -> Column {
            Text(c.str("label"), color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("good" to "Good", "fair" to "Fair", "poor" to "Poor", "none" to "None").forEach { (k, l) -> Pill(l, checks[c.str("key")] == k, { checks[c.str("key")] = k }) } }
        } }
        Text("Does the home match the listing?", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("yes" to "Yes", "partly" to "Partly", "no" to "No").forEach { (k, l) -> Pill(l, fits == k, { fits = k }) } }
        OutlinedTextField(notes, { notes = it.take(2000) }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Notes for the client") })
    }
}

@Composable
fun InspectionReportScreen(repo: Repo, id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var rating by remember { mutableIntStateOf(0) }
    var questioning by remember { mutableStateOf(false) }
    var why by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/inspect/report/$id") }.onSuccess { d = it.optJSONObject("report"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun decide(b: JSONObject) { busy = true; scope.launch { online { repo.session.fresh("POST", "/inspect/report/$id/decide", b) }.onSuccess { msg = it.str("message"); questioning = false; load() }.onFailure { msg = friendly(it) }; busy = false } }
    val x = d
    ScreenTemplate("Inspection report", onBack, sticky = if (x?.optBoolean("can_decide") == true) ({
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("Accept report and pay the inspector", { decide(JSONObject().put("rating", rating)) }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
            OutlineButton("Something is wrong with the report", { questioning = true }, Modifier.fillMaxWidth())
        }
    }) else null) {
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val j = x.optJSONObject("job") ?: JSONObject()
        Text(j.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink)
        Text("Visit " + j.str("visit_date") + " · " + x.str("status"), color = Brand.Muted, fontSize = 13.sp)
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        if (x.str("reported_at").isEmpty()) { StateLine("The inspector has not sent the report yet."); return@ScreenTemplate }
        Card621 {
            Text("Matches the listing: " + when (x.str("matches")) { "yes" -> "Yes"; "partly" -> "Partly"; "no" -> "No"; else -> "—" }, fontWeight = FontWeight.Bold, color = Brand.Ink)
            if (!x.isNull("checkin_m")) Text("Checked in " + x.optInt("checkin_m") + " m from the property", color = Brand.Muted, fontSize = 12.5.sp)
            if (x.str("notes").isNotEmpty()) Text(x.str("notes"), color = Brand.Ink, fontSize = 13.5.sp)
        }
        val ph = x.optJSONArray("photos")?.let { a -> (0 until a.length()).map { i -> a.optJSONObject(i)?.str("url") ?: a.optString(i) }.filter { it.isNotEmpty() } } ?: emptyList()
        if (ph.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ph.indices.toList()) { i -> AsyncImage(img(ph[i]), "Photo ${i + 1}", Modifier.size(110.dp).clip(RoundedCornerShape(12.dp)).clickable { Nav621.open(GalleryRoute(ph.map { img(it) }, i, j.str("title"))) }, contentScale = ContentScale.Crop) }
        }
        if (x.str("video").isNotEmpty()) OutlineButton("Play the video", { openTab(ctx, img(x.str("video"))) }, Modifier.fillMaxWidth())
        Text("Checklist", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        Card621 { x.optJSONArray("checklist").objects().forEach { c -> Row { Text(c.str("label"), Modifier.weight(1f), color = Brand.Ink, fontSize = 13.sp); Text(when (c.str("value")) { "good" -> "Good"; "fair" -> "Fair"; "poor" -> "Poor"; "none" -> "None"; "" -> "—"; else -> c.str("value") }, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) } } }
        if (x.optBoolean("can_decide")) {
            Text("Rate the inspector (optional)", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Row { (1..5).forEach { n -> Text(if (n <= rating) "★" else "☆", fontSize = 28.sp, color = Brand.Primary, modifier = Modifier.clickable { rating = n }.padding(4.dp)) } }
            Text("If you do nothing, the report is accepted automatically after 48 hours.", color = Brand.Muted, fontSize = 12.5.sp)
        }
    }
    if (questioning) AlertDialog({ questioning = false }, title = { Text("What is wrong with the report?") },
        text = { OutlinedTextField(why, { why = it.take(600) }, Modifier.fillMaxWidth(), minLines = 3) },
        confirmButton = { TextButton({ decide(JSONObject().put("dispute", why.trim()).put("rating", rating)) }, enabled = why.trim().length >= 5 && !busy) { Text("Send to our team", color = Brand.Danger) } },
        dismissButton = { TextButton({ questioning = false }) { Text("Cancel") } })
}

// ===================================================================== Pro profile
@Composable
fun ProProfileScreen(repo: Repo, id: Int, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/services/pros/$id") }.onSuccess { d = it.optJSONObject("pro"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate(d?.str("name")?.ifEmpty { null } ?: "Professional", onBack) {
        val p = d
        if (p == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(p.str("avatar"), p.str("name"), 64.dp)
            Column(Modifier.weight(1f)) {
                Text(p.str("name"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink)
                Text((if (p.optBoolean("verified")) "Verified · " else "Not verified yet · ") + p.str("city") + " · " + when (p.str("presence")) { "online" -> "Online now"; "busy" -> "On a job"; else -> "Offline" }, color = Brand.Muted, fontSize = 12.5.sp)
            }
        }
        val f = p.optJSONObject("figures") ?: JSONObject()
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(f.optInt("jobs").toString() to "jobs done", (if (f.isNull("completion")) "New" else f.optDouble("completion").toString() + "%") to "completion",
                (if (f.isNull("rating")) "—" else "★ " + f.optDouble("rating")) to (f.optInt("ratings").toString() + " ratings"), f.str("response") to "replies").forEach { (v, k) ->
                Card621(Modifier.weight(1f)) { Text(v, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 1, fontSize = 15.sp); Text(k, color = Brand.Muted, fontSize = 11.sp, maxLines = 1) }
            }
        }
        Text("Figures are counted from jobs done through Landlordspaces.", color = Brand.Muted, fontSize = 12.sp)
        if (p.str("bio").isNotEmpty()) Card621 { Text(p.str("bio"), color = Brand.Ink, fontSize = 13.5.sp) }
        Text("Services", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        p.optJSONArray("services").objects().forEach { s -> Card621 {
            Text(s.str("name"), fontWeight = FontWeight.SemiBold, color = Brand.Ink)
            if (s.str("specialisations").isNotEmpty()) Text(s.str("specialisations"), color = Brand.Muted, fontSize = 12.5.sp)
        } }
        val areas = p.optJSONArray("areas")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        if (areas.isNotEmpty()) Text("Works in: " + areas.joinToString(" · "), color = Brand.Ink, fontSize = 13.sp)
        val rv = p.optJSONArray("reviews").objects()
        Text("Reviews", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        if (rv.isEmpty()) StateLine("No reviews yet.")
        rv.forEach { r -> Card621 { Text("★".repeat(r.optInt("rating").coerceIn(0, 5)) + "☆".repeat(5 - r.optInt("rating").coerceIn(0, 5)), color = Brand.Primary); if (r.str("text").isNotEmpty()) Text(r.str("text"), color = Brand.Ink, fontSize = 13.sp); Text(r.str("at").take(10), color = Brand.Muted, fontSize = 11.5.sp) } }
        Text("Report this professional", color = Brand.Muted, fontSize = 12.5.sp, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
            modifier = Modifier.fillMaxWidth().clickable { Nav621.open(ReportSubmitRoute("user", (p.optInt("user_id").takeIf { it > 0 } ?: 0).toString())) }.padding(vertical = 12.dp))
    }
}

// ===================================================================== Agency Hub
@Composable
fun AgencyHubScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, openLeads: () -> Unit, openCatalogues: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<JSONObject?>(null) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/agency/team") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String, body: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", path, body) }.onSuccess { msg = it.str("message"); adding = false; load() }.onFailure { msg = friendly(it); busy = false } } }
    ScreenTemplate("Agency Hub", onBack, busy, { load() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("Leads", openLeads, Modifier.weight(1f)); OutlineButton("Catalogues", openCatalogues, Modifier.weight(1f))
        }
        if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, false) else StateLine("Loading…")
            if (error.isNotEmpty()) OutlineButton("Plans", { openWeb("Plans", "/account/billing") }, Modifier.fillMaxWidth())
            return@ScreenTemplate }
        Card621 {
            Text(x.str("org"), fontWeight = FontWeight.Bold, color = Brand.Ink)
            Text(x.str("tier").replaceFirstChar { it.uppercase() } + " plan · " + x.optInt("used") + " of " + x.optInt("max_members") + " team seats used", color = Brand.Muted, fontSize = 13.sp)
            TextButton({ openWeb("Plans", "/account/billing") }) { Text("See plans", color = Brand.Primary) }
        }
        Text("Team", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        x.optJSONArray("members").objects().forEach { m -> Card621 {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(m.str("avatar"), m.str("name"), 40.dp)
                Column(Modifier.weight(1f)) {
                    Text(m.str("name"), fontWeight = FontWeight.Bold, color = Brand.Ink, maxLines = 1)
                    Text(m.str("role").replaceFirstChar { it.uppercase() } + (if (m.str("title").isNotEmpty()) " · " + m.str("title") else "") + " · " + m.optInt("listings") + " live listings", color = Brand.Muted, fontSize = 12.5.sp)
                }
                if (x.optBoolean("can_manage") && m.str("role") != "owner") TextButton({ removing = m }, enabled = !busy) { Text("Remove", color = Brand.Danger) }
            }
        } }
        if (x.optBoolean("can_manage")) OutlineButton("Add a team member", { adding = true; msg = "" }, Modifier.fillMaxWidth())
        Text("Access rights per person, branches and the ads manager are on the full page.", color = Brand.Muted, fontSize = 12.5.sp)
        OutlineButton("Team access and branches (full page)", { openWeb("Team", x.str("web")) }, Modifier.fillMaxWidth())
    }
    if (adding) d?.let { x -> var email by remember { mutableStateOf("") }; var title by remember { mutableStateOf("") }; var role by remember { mutableStateOf("agent") }
        val roles = x.optJSONArray("roles")?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: listOf("agent")
        AlertDialog({ adding = false }, title = { Text("Add a team member") }, text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("They need a free Landlordspaces account first. Add them by the email they signed up with.", fontSize = 12.5.sp, color = Brand.Muted)
            OutlinedTextField(email, { email = it.trim().take(160) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Email") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(title, { title = it.take(60) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Job title (optional)") })
            Row(Modifier.horizontalScroll621(), horizontalArrangement = Arrangement.spacedBy(6.dp)) { roles.forEach { r -> Pill(r.replaceFirstChar { it.uppercase() }, role == r, { role = r }) } }
        } }, confirmButton = { TextButton({ act("/agency/team", JSONObject().put("email", email).put("title", title).put("team_role", role)) }, enabled = email.contains("@") && !busy) { Text("Add", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ adding = false }) { Text("Cancel") } })
    }
    removing?.let { m -> AlertDialog({ removing = null }, title = { Text("Remove " + m.str("name") + "?") }, text = { Text("Their open leads go back to the company. Listings stay with the person who owns them.") },
        confirmButton = { TextButton({ removing = null; act("/agency/team/" + m.optInt("id") + "/remove") }) { Text("Remove", color = Brand.Danger) } }, dismissButton = { TextButton({ removing = null }) { Text("Keep") } }) }
}
