package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.18.0: the business suite for companies, agencies, developers and their teams: dashboard, lead CRM, documents and
   projects. What each person can see and change is decided by the company plan and their role, on the server. */

private fun stageLook(s: String): Pair<Color, Color> = when (s) {
    "new" -> Color(0xFFE9EEF7) to Color(0xFF1D3A6B); "contacted" -> Color(0xFFE6F4F2) to Color(0xFF0B5953); "viewing" -> Color(0xFFFFF4D6) to Color(0xFF9A6700)
    "offer" -> Color(0xFFF3E8FF) to Color(0xFF6B21A8); "won" -> Color(0xFFE7F6EF) to Color(0xFF087D59); else -> Color(0xFFFDECEA) to Color(0xFFB42318)
}

@Composable
fun BusinessScreen(repo: Repo, onBack: () -> Unit, leads: (String) -> Unit, lead: (Int) -> Unit, docs: () -> Unit, projects: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var days by remember { mutableStateOf(30) }
    var d by remember { mutableStateOf(repo.session.peek("/business?days=30")) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", "/business?days=$days") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(days) { load() }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { BackTitle("Business suite", j?.optJSONObject("org")?.str("name") ?: "", onBack) }
                if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
                val org = j.optJSONObject("org") ?: JSONObject(); val tools = j.optJSONObject("tools") ?: JSONObject(); val k = j.optJSONObject("kpis")
                item {
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Forest))).padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Face(org.str("logo"), org.str("name"), 52.dp)
                        Column(Modifier.weight(1f)) {
                            Text(org.str("name"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(listOf(j.str("role").replace('_', ' ').replaceFirstChar { it.uppercase() }, j.str("tier").replaceFirstChar { it.uppercase() }).filter { it.isNotEmpty() }.joinToString(" · "), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp)
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Tool(Icons.Outlined.People, "Leads", tools.optBoolean("crm"), Modifier.weight(1f)) { leads("") }
                        Tool(Icons.Outlined.Description, "Documents", tools.optBoolean("docs"), Modifier.weight(1f), docs)
                        Tool(Icons.Outlined.Apartment, "Projects", tools.optBoolean("projects"), Modifier.weight(1f), projects)
                    }
                }
                if (k != null) {
                    item { ChoiceRow(listOf("7" to "7 days", "30" to "30 days", "90" to "90 days"), days.toString(), { days = it.toInt() }) }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Kpi("${k.optInt("leads")}", "New leads", Modifier.weight(1f)); Kpi("${k.optInt("won")}", "Deals won", Modifier.weight(1f)); Kpi("${k.optInt("conv")}%", "Conversion", Modifier.weight(1f)) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Kpi(k.str("pipeline_text").ifEmpty { "—" }, "Open pipeline · ${k.optInt("open")}", Modifier.weight(1f)); Kpi(k.str("revenue_text").ifEmpty { "—" }, "Won value", Modifier.weight(1f)) }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Kpi(k.str("resp_text").ifEmpty { "—" }, "Median first reply", Modifier.weight(1f)); Kpi("${k.optInt("breaches")}", "Late replies", Modifier.weight(1f)) }
                        }
                    }
                    val board = k.optJSONArray("board").objects()
                    if (board.isNotEmpty()) item {
                        SolidPanel(Modifier.fillMaxWidth()) {
                            Text(if (j.optBoolean("lead")) "Team" else "My numbers", fontWeight = FontWeight.Bold, color = Brand.Ink)
                            board.forEach { b ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Face(b.str("avatar"), b.str("name"), 34.dp)
                                    Column(Modifier.weight(1f)) { Text(b.str("name"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.sp); Text("${b.optInt("leads")} leads · ${b.optInt("won")} won · ${b.optInt("listings")} listings", fontSize = 12.sp, color = Glass.Text2) }
                                    Text(b.str("value_text"), fontWeight = FontWeight.Bold, color = Brand.PrimaryDark, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
                val due = j.optJSONArray("due").objects()
                if (due.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("My follow-ups", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        due.forEach { x -> Row(Modifier.fillMaxWidth().clickable { lead(x.optInt("id")) }.padding(vertical = 4.dp)) { Text(x.str("name"), color = Brand.Ink, modifier = Modifier.weight(1f)); Text(shortDateTime(x.str("next_followup_at")), color = Brand.Warn, fontSize = 13.sp) } }
                    }
                }
                val ann = j.optJSONArray("announcements").objects()
                if (ann.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Announcements", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        ann.forEach { a -> Column { Text(a.str("body"), color = Brand.Ink, fontSize = 14.sp); Text(a.str("author") + " · " + shortDate(a.str("created_at")), fontSize = 12.sp, color = Glass.Text2) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable(enabled = on) { onClick() }.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(26.dp), tint = if (on) Brand.Primary else Brand.Line)
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = if (on) Brand.Ink else Glass.Text2)
        if (!on) Text("Not in your plan or role", fontSize = 10.sp, color = Glass.Text2)
    }
}

@Composable
private fun Kpi(v: String, label: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White).padding(12.dp)) {
        Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Deep, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LeadsScreen(repo: Repo, preset: String, onBack: () -> Unit, open: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var stage by remember { mutableStateOf(preset) }
    var q by remember { mutableStateOf("") }
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/business/leads?stage=$stage&q=" + android.net.Uri.encode(q.trim())) }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(stage, Refresh6.tick) { load() }
    val counts = d?.optJSONObject("counts") ?: JSONObject()
    val stages = d?.optJSONArray("stages").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { BackTitle("Leads", "Every enquiry, from first contact to closing", onBack) }
                item { LsField(q, { q = it }, "Search name, phone, email", icon = Icons.Outlined.Search, trailing = { if (q.isNotBlank()) IconButton({ load() }) { Icon(Icons.Outlined.ArrowForward, "Search", tint = Brand.Primary) } }) }
                if (stages.isNotEmpty()) item { ChoiceRow(listOf("" to "All") + stages.map { it.str("key") to it.str("label") + " · " + counts.optInt(it.str("key")) }, stage, { stage = it }) }
                val rows = d?.optJSONArray("leads").objects()
                item { LoadState(d == null && error.isEmpty(), error, d != null && rows.isEmpty(), "No leads here.") { load() } }
                items(rows, key = { it.optInt("id") }) { l ->
                    val (bg, fg) = stageLook(l.str("stage"))
                    SolidPanel(Modifier.fillMaxWidth().clickable { open(l.optInt("id")) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text(l.str("name").ifEmpty { "Unnamed lead" }, fontWeight = FontWeight.Bold, color = Brand.Ink); Text(listOf(l.str("phone"), l.str("source")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2) }
                            Pill6(l.str("stage_text"), bg, fg)
                        }
                        l.optJSONObject("property")?.let { Text("🏠 " + it.str("title"), fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (l.str("value_text").isNotEmpty()) Text(l.str("value_text"), fontWeight = FontWeight.Bold, color = Brand.PrimaryDark, fontSize = 13.sp)
                            if (l.str("next_followup_at").isNotEmpty()) Text("Follow up " + shortDateTime(l.str("next_followup_at")), fontSize = 12.5.sp, color = Brand.Warn)
                            if (l.str("agent").isNotEmpty()) Text(l.str("agent"), fontSize = 12.5.sp, color = Glass.Text2)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeadScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (String) -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("note") }
    var ask by remember { mutableStateOf("") }   // "won" or "lost"
    var askValue by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/business/leads/$id") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    fun post(what: String, body: JSONObject, ok: String) { if (busy) return; busy = true; scope.launch { online { repo.session.fresh("POST", "/business/leads/$id/$what", body) }.onSuccess { note = ok; Refresh6.tick++; load() }.onFailure { note = friendly(it) }; busy = false } }
    LaunchedEffect(id) { load() }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle(j?.optJSONObject("lead")?.str("name") ?: "Lead", j?.optJSONObject("lead")?.str("source") ?: "", onBack) }
            if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
            val l = j.optJSONObject("lead") ?: JSONObject(); val edit = j.optBoolean("can_edit")
            item { NoticeBar(note) { note = "" } }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    if (l.str("message").isNotEmpty()) Text("“" + l.str("message") + "”", color = Brand.Ink, fontSize = 14.5.sp, lineHeight = 21.sp)
                    l.optJSONObject("property")?.let { p -> Text("🏠 " + p.str("title"), color = Brand.Primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable { openListing(p.str("slug")) }) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (l.str("phone").isNotEmpty()) { OutlinedButton({ dial(ctx, l.str("phone")) }, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.Call, null, Modifier.size(16.dp)); Text(" Call") }
                            Button({ whatsAppTo(ctx, l.str("phone"), "Hello " + l.str("name") + ",") }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1FA855)), shape = RoundedCornerShape(20.dp)) { Text("WhatsApp") } }
                        if (l.str("email").isNotEmpty()) OutlinedButton({ emailTo(ctx, l.str("email")) }, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.Email, null, Modifier.size(16.dp)); Text(" Copy email") }
                    }
                    Text(listOf(l.str("phone"), l.str("email")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2)
                    Text("Received " + shortDateTime(l.str("created_at")) + if (l.str("agent").isNotEmpty()) " · with " + l.str("agent") else "", fontSize = 12.5.sp, color = Glass.Text2)
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Stage", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    ChoiceRow(j.optJSONArray("stages").objects().map { it.str("key") to it.str("label") }, l.str("stage"), { s ->
                        if (!edit || s == l.str("stage")) return@ChoiceRow
                        if (s == "won" || s == "lost") { askValue = ""; ask = s } else post("stage", JSONObject().put("stage", s), "Stage updated.")
                    })
                    if (l.str("value_text").isNotEmpty()) Text("Value: " + l.str("value_text"), fontWeight = FontWeight.Bold, color = Brand.PrimaryDark)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (l.str("next_followup_at").isNotEmpty()) "Follow up " + shortDateTime(l.str("next_followup_at")) else "No follow-up set", color = if (l.str("next_followup_at").isNotEmpty()) Brand.Warn else Glass.Text2, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                        if (edit) TextButton({ picking = true }) { Text("Set date") }
                        if (edit && l.str("next_followup_at").isNotEmpty()) TextButton({ post("followup", JSONObject().put("when", ""), "Follow-up cleared.") }) { Text("Clear", color = Glass.Text2) }
                    }
                }
            }
            if (edit) item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text("Log activity", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    ChoiceRow(listOf("note" to "Note", "call" to "Call", "whatsapp" to "WhatsApp", "email" to "Email", "meeting" to "Meeting"), kind, { kind = it })
                    LsField(text, { text = it.take(2000) }, "What happened?", singleLine = false, minLines = 2)
                    PrimaryButton("Add", { if (text.isNotBlank()) { post("note", JSONObject().put("body", text.trim()).put("kind", kind), "Added."); text = "" } }, enabled = text.isNotBlank() && !busy)
                }
            }
            val notes = j.optJSONArray("notes").objects()
            if (notes.isNotEmpty()) item { SectionHead("Activity") }
            items(notes, key = { it.optInt("id") }) { n ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(when (n.str("kind")) { "call" -> Icons.Outlined.Call; "whatsapp" -> Icons.Outlined.Chat; "email" -> Icons.Outlined.Email; "meeting" -> Icons.Outlined.Groups; else -> Icons.Outlined.StickyNote2 }, null, Modifier.size(20.dp), tint = Brand.Primary)
                    Column { Text(n.str("body"), color = Brand.Ink, fontSize = 14.sp); Text(n.str("author") + " · " + shortDateTime(n.str("created_at")), fontSize = 12.sp, color = Glass.Text2) }
                }
            }
            val docs = j.optJSONArray("docs").objects()
            if (docs.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text("Documents", fontWeight = FontWeight.Bold, color = Brand.Ink); docs.forEach { x -> Row { Text(x.str("title"), color = Brand.Ink, modifier = Modifier.weight(1f)); Pill6(x.str("status").replaceFirstChar { it.uppercase() }) } } } }
        }
    }
    if (ask.isNotEmpty()) AlertDialog(onDismissRequest = { ask = "" },
        title = { Text(if (ask == "won") "Close as won" else "Mark as lost") },
        text = { LsField(askValue, { askValue = if (ask == "won") it.filter { c -> c.isDigit() }.take(14) else it.take(300) }, if (ask == "won") "Final deal value" else "Reason (optional)", keyboard = if (ask == "won") KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default) },
        confirmButton = { TextButton({ val s = ask; ask = ""; post("stage", JSONObject().put("stage", s).apply { if (s == "won") put("value", askValue) else put("reason", askValue) }, "Stage updated.") }) { Text("Save") } },
        dismissButton = { TextButton({ ask = "" }) { Text("Cancel") } })
    if (picking) {
        val st = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis() + 86_400_000L)
        DatePickerDialog(onDismissRequest = { picking = false }, confirmButton = { TextButton({
            picking = false
            st.selectedDateMillis?.let { ms -> val f = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }; post("followup", JSONObject().put("when", f.format(java.util.Date(ms))), "Follow-up set for 09:00 that day.") }
        }) { Text("Set") } }, dismissButton = { TextButton({ picking = false }) { Text("Cancel") } }) { DatePicker(st) }
    }
}

@Composable
fun BizDocsScreen(repo: Repo, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/business/docs") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val rows = d?.optJSONArray("docs").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Documents", "Offer letters, agreements and e-signatures", onBack) }
            item { LoadState(d == null && error.isEmpty(), error, d != null && rows.isEmpty(), "No documents yet.") { load() } }
            items(rows, key = { it.optInt("id") }) { x ->
                val (bg, fg) = when (x.str("status")) { "signed" -> Color(0xFFE7F6EF) to Color(0xFF087D59); "sent" -> Color(0xFFFFF4D6) to Color(0xFF9A6700); else -> Color(0xFFEFF3F2) to Color(0xFF4A5A54) }
                SolidPanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(x.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink); Text(listOf(x.str("kind_text"), x.str("lead_name")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2) }
                        Pill6(x.str("status").replaceFirstChar { it.uppercase() }, bg, fg)
                    }
                    Text(when { x.str("signed_at").isNotEmpty() -> "Signed by " + x.str("signer_name") + " · " + shortDate(x.str("signed_at")); x.str("sent_at").isNotEmpty() -> "Sent " + shortDate(x.str("sent_at")); else -> "Created " + shortDate(x.str("created_at")) }, fontSize = 12.5.sp, color = Glass.Text2)
                }
            }
        }
    }
}

@Composable
fun ProjectsScreen(repo: Repo, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/business/projects") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val rows = d?.optJSONArray("projects").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Projects", "Developments, units and sales", onBack) }
            item { LoadState(d == null && error.isEmpty(), error, d != null && rows.isEmpty(), "No projects yet.") { load() } }
            items(rows, key = { it.optInt("id") }) { p ->
                val total = p.optInt("total"); val sold = p.optInt("sold"); val res = p.optInt("reserved")
                SolidPanel(Modifier.fillMaxWidth(), 0.dp) {
                    Box(Modifier.fillMaxWidth().height(150.dp).background(Brand.MintSoft)) {
                        if (p.str("cover").isNotEmpty()) AsyncImage(img(p.str("cover")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Pill6(if (p.optInt("published") == 1) "Published" else "Draft", Color.White, Brand.Ink, Modifier.padding(10.dp))
                    }
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(p.str("name"), fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp)
                        Text(listOf(p.str("city"), p.str("state"), p.str("country")).filter { it.isNotEmpty() }.joinToString(", "), fontSize = 12.5.sp, color = Glass.Text2)
                        if (total > 0) {
                            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFFEFF3F2))) {
                                if (sold > 0) Box(Modifier.weight(sold.toFloat()).fillMaxHeight().background(Brand.Primary))
                                if (res > 0) Box(Modifier.weight(res.toFloat()).fillMaxHeight().background(Brand.Gold))
                                if (total - sold - res > 0) Spacer(Modifier.weight((total - sold - res).toFloat()))
                            }
                            Text("$sold sold · $res reserved · ${total - sold - res} available of $total", fontSize = 12.5.sp, color = Brand.Ink)
                        } else Text("No units added yet", fontSize = 12.5.sp, color = Glass.Text2)
                        if (p.str("handover").isNotEmpty()) Text("Handover " + p.str("handover"), fontSize = 12.5.sp, color = Glass.Text2)
                    }
                }
            }
        }
    }
}
