package com.landlordspaces.app

// v3.30.23 (website phase 661): Floor Plan Studio on the phone. It is for looking and presenting: ready-made plans, your designs and history.
// Drawing and editing stay on a computer (the Windows app or the website). Pictures and the 3D views are drawn by our server from the real plan.

import android.content.Context
import android.content.Intent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/** kind: t = ready-made, d = a design, v = an earlier version, p = the plan on a property. */
data class PlanRoute(val kind: String, val id: Int, val title: String = "") : Screen
data class PlanShowRoute(val kind: String, val id: Int) : Screen

private val Pale = Color(0xFFEEF8F6)
private fun whenText(s: String): String = try { val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }; java.text.SimpleDateFormat("d MMM yyyy, HH:mm", java.util.Locale.UK).format(f.parse(s)!!) } catch (e: Exception) { s }
internal fun dayText(s: String): String = whenText(s).substringBefore(",")

/** The 3D model from twelve sides. Drag to turn it; it turns by itself while [auto] is on. */
@Composable
internal fun TurnTable(frames: List<String>, title: String, auto: Boolean, modifier: Modifier = Modifier, touched: () -> Unit = {}) {
    if (frames.isEmpty()) return
    var n by remember(frames) { mutableIntStateOf(0) }; val ready = remember(frames) { mutableStateMapOf<Int, Boolean>() }; var acc by remember { mutableFloatStateOf(0f) }
    fun step(by: Int) { val k = ((n + by) % frames.size + frames.size) % frames.size; if (ready[k] == true) n = k }
    LaunchedEffect(auto, frames) { while (auto && frames.size > 1) { delay(900); step(1) } }
    Box(modifier.background(Pale).pointerInput(frames) { detectHorizontalDragGestures(onDragStart = { touched(); acc = 0f }) { c, dx -> c.consume(); acc += dx; val by = (acc / 45f).toInt(); if (by != 0) { acc -= by * 45f; step(-by) } } }.semantics { contentDescription = "3D view of $title. Drag to turn." }) {
        // the first picture loads first, then the others
        frames.forEachIndexed { i, u -> if (i == 0 || ready[0] == true) AsyncImage(img(u), null, Modifier.fillMaxSize().alpha(if (i == n) 1f else 0f), contentScale = ContentScale.Fit, onSuccess = { ready[i] = true }) }
    }
}

// ===================================================================== the studio
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanStudioScreen(repo: Repo, onBack: () -> Unit, requestPlan: () -> Unit, preset: JSONObject? = null) {
    val scope = rememberCoroutineScope(); var d by remember { mutableStateOf(preset ?: try { repo.session.cacheGet("plans661")?.let { JSONObject(it) } } catch (e: Exception) { null }) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(-1) }; var group by rememberSaveable { mutableStateOf("") }
    fun load() { if (preset != null) return; busy = true; scope.launch { online { repo.session.fresh("GET", "/plans") }.onSuccess { d = it; error = ""; if (Guest.ask == null) repo.session.cachePut("plans661", it.toString()) }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Floor Plan Studio", onBack, busy, { load() }) {
        val x = d; if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Opening the studio…"); return@ScreenTemplate }
        val tpl = x.optJSONArray("templates").objects(); val mine = x.optJSONArray("designs").objects(); val shared = x.optJSONArray("shared").objects(); val hist = x.optJSONArray("history").objects(); val drafts = x.optJSONArray("drafts").objects()
        val lead = mine.firstOrNull() ?: tpl.firstOrNull { it.optInt("floors") > 1 && it.str("group") == "family" } ?: tpl.firstOrNull(); val leadKind = if (mine.isNotEmpty()) "d" else "t"; val on = if (tab < 0) (if (mine.isNotEmpty()) 1 else 0) else tab
        if (lead != null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brand.Deep).clickable(onClickLabel = "Present ${lead.str("title")}") { Nav621.open(PlanShowRoute(leadKind, lead.optInt("id"))) }) {
            AsyncImage(img(lead.str("cover")), "3D view of ${lead.str("title")}", Modifier.fillMaxWidth().aspectRatio(1.55f).background(Pale), contentScale = ContentScale.Crop)
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(if (leadKind == "d") "Your latest plan" else "See an example", color = Color(0xFFB9DCD6), fontSize = 12.5.sp); Text(lead.str("title"), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Color.White).padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.PlayArrow, null, Modifier.size(19.dp), tint = Brand.PrimaryDark); Text(" Present", color = Brand.PrimaryDark, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) }
            }
        }
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFE8EFEF)).padding(4.dp)) {
            listOf("Ready-made", "My designs", "History").forEachIndexed { i, t -> Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp)).background(if (i == on) Color.White else Color.Transparent).clickable(role = Role.Tab) { tab = i }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(t, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = if (i == on) Brand.Ink else Brand.Muted) } }
        }
        when (on) {
            0 -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("All", group.isEmpty(), { group = "" }); x.optJSONArray("groups").objects().forEach { g -> Pill(g.str("label"), group == g.str("key"), { group = g.str("key") }) } }
                tpl.filter { group.isEmpty() || it.str("group") == group }.chunked(2).forEach { r -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { r.forEach { t -> PlanCard(t, Modifier.weight(1f), listOf(t.str("area"), t.optInt("beds").let { if (it > 0) "$it bed" + (if (it == 1) "" else "s") else "" }, if (t.optInt("floors") > 1) "${t.optInt("floors")} floors" else "").filter { it.isNotEmpty() }.joinToString(" · ")) { Nav621.open(PlanRoute("t", t.optInt("id"), t.str("title"))) } }; if (r.size == 1) Spacer(Modifier.weight(1f)) } }
            }
            1 -> {
                if (Guest.ask != null) { StateLine("Sign in to see your saved designs."); PrimaryButton("Sign in", { Guest.ask?.invoke() }, Modifier.fillMaxWidth()) }
                else if (mine.isEmpty() && shared.isEmpty()) StateLine("No saved designs yet. Plans you draw on a computer appear here, ready to present.")
                drafts.forEach { p -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.WarnSoft).padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Outlined.EditNote, null, tint = Brand.Warn); Text("“${p.str("title")}” has unsaved changes. Finish it on your computer.", color = Brand.Ink, fontSize = 13.sp) } }
                mine.forEach { p -> BigPlan(p, listOf(p.str("area"), "${p.optInt("rooms")} rooms", if (p.optInt("listings") > 0) "on a property" else "").filter { it.isNotEmpty() }.joinToString(" · "), "Saved " + dayText(p.str("updated_at"))) }
                if (shared.isNotEmpty()) { Text("Shared with you", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp)); shared.forEach { p -> BigPlan(p, "From ${p.str("owner")} · ${p.str("role")}", p.str("area")) } }
            }
            else -> {
                if (hist.isEmpty()) StateLine(if (Guest.ask != null) "Sign in to see your history." else "Nothing here yet. Every save, review and comment on your plans is listed here.")
                hist.groupBy { dayText(it.str("at")) }.forEach { (day, rows) -> Text(day, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 15.sp, modifier = Modifier.padding(top = 4.dp)); HistoryList(rows) }
            }
        }
        ComputerCard(null); OutlineButton("Ask a professional to draw one", requestPlan, Modifier.fillMaxWidth()); Text(x.str("note"), color = Brand.Muted, fontSize = 12.sp)
    }
}
@Composable private fun PlanCard(t: JSONObject, modifier: Modifier, line: String, open: () -> Unit) = Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable { open() }) {
    AsyncImage(img(t.str("cover")), null, Modifier.fillMaxWidth().aspectRatio(1.33f).background(Pale), contentScale = ContentScale.Crop)
    Column(Modifier.padding(12.dp)) { Text(t.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 14.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(line, color = Brand.Muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}
@Composable private fun BigPlan(p: JSONObject, line: String, small: String) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).clickable { Nav621.open(PlanRoute("d", p.optInt("id"), p.str("title"))) }) {
    Box { AsyncImage(img(p.str("cover")), null, Modifier.fillMaxWidth().aspectRatio(1.7f).background(Pale), contentScale = ContentScale.Crop); if (p.str("state") != "draft" && p.str("state_label").isNotEmpty()) StateTag(p, Modifier.padding(12.dp)) }
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p.str("title"), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(line, color = Brand.Muted, fontSize = 13.sp); Text(small, color = Brand.Muted, fontSize = 12.sp) }
        Box(Modifier.size(46.dp).clip(CircleShape).background(Brand.MintSoft).clickable(role = Role.Button, onClickLabel = "Present") { Nav621.open(PlanShowRoute("d", p.optInt("id"))) }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.PlayArrow, "Present ${p.str("title")}", tint = Brand.Primary) } }
}
@Composable private fun StateTag(p: JSONObject, modifier: Modifier) { val good = p.str("state") == "approved" || p.str("state") == "checked"; Text(p.str("state_label"), modifier.clip(RoundedCornerShape(8.dp)).background(if (good) Brand.SuccessSoft else Brand.WarnSoft).padding(horizontal = 9.dp, vertical = 4.dp), color = if (good) Brand.Success else Brand.Warn, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
@Composable internal fun HistoryList(rows: List<JSONObject>) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp))) {
    rows.forEachIndexed { i, h -> if (i > 0) HorizontalDivider(color = Brand.Line)
        Row(Modifier.fillMaxWidth().clickable { Nav621.open(if (h.str("type") == "version") PlanRoute("v", h.optInt("id"), h.str("title")) else PlanRoute("d", h.optInt("plan"), h.str("title"))) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (h.str("cover").isNotEmpty()) AsyncImage(img(h.str("cover")), null, Modifier.size(68.dp, 52.dp).clip(RoundedCornerShape(10.dp)).background(Pale), contentScale = ContentScale.Crop)
            else Box(Modifier.size(68.dp, 52.dp).clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(if (h.str("type") == "comment") Icons.Outlined.ChatBubbleOutline else Icons.Outlined.TaskAlt, null, tint = Brand.Primary) }
            Column(Modifier.weight(1f)) { Text(h.str("title").ifEmpty { "Untitled plan" }, fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(h.str("text") + (if (h.str("by").isNotEmpty()) " by " + h.str("by") else "") + " · " + whenText(h.str("at")).substringAfter(", "), color = Brand.Muted, fontSize = 12.5.sp); if (h.str("detail").isNotEmpty()) Text(h.str("detail"), color = Brand.Muted, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}
/** Drawing happens on a computer. The link opens the same plan there, on the website or in the Windows app's Floor Plan Studio. */
@Composable internal fun ComputerCard(edit: String?) {
    val ctx = LocalContext.current; val url = SITE + (edit ?: "/account/studio")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.MintSoft).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.LaptopMac, null, Modifier.size(28.dp), tint = Brand.Primary); Column(Modifier.weight(1f)) { Text(if (edit == null) "Draw and edit on a computer" else "Edit this plan on a computer", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 15.sp); Text("Open Floor Plan Studio in the Windows app or on landlordspaces.com. What you save appears here.", color = Brand.Muted, fontSize = 13.sp) } }
        OutlineButton("Send the link to my computer", { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), "Send the link")) }, Modifier.fillMaxWidth())
    }
}

// ===================================================================== one plan
@Composable
private fun loadPlan(repo: Repo, kind: String, id: Int, preset: JSONObject?): Triple<JSONObject?, String, () -> Unit> {
    val scope = rememberCoroutineScope(); var p by remember(kind, id) { mutableStateOf(preset) }; var error by remember(kind, id) { mutableStateOf("") }
    val load: () -> Unit = { if (preset == null) { error = ""; scope.launch { online { repo.session.fresh("GET", "/plans/$kind/$id") }.onSuccess { p = it.optJSONObject("plan"); if (p == null) error = "That plan was not found." }.onFailure { error = friendly(it) } } } }
    LaunchedEffect(kind, id) { load() }; return Triple(p, error, load)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlanScreen(repo: Repo, r: PlanRoute, onBack: () -> Unit, openWeb: (String, String) -> Unit, preset: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val (p, error, load) = loadPlan(repo, r.kind, r.id, preset); var at by rememberSaveable(r.kind, r.id) { mutableIntStateOf(-1) }; var spin by remember { mutableStateOf(mayMove(ctx)) }; var picking by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }
    ScreenTemplate(p?.str("title")?.ifEmpty { null } ?: r.title.ifEmpty { "Floor plan" }, onBack) {
        if (p == null) { if (error.isNotEmpty()) StateLine(error, true, load) else StateLine("Opening the plan…"); return@ScreenTemplate }
        val turn = p.optJSONArray("turn").strings(); val levels = p.optJSONArray("levels").objects(); val k = if (at < 0) (if (turn.isEmpty()) 1 else 0) else at; val level = levels.getOrNull(k - 1)
        if (note.isNotEmpty()) NoticeBar(note) { note = "" }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(24.dp))) {
            Box(Modifier.fillMaxWidth().aspectRatio(1.2f)) {
                if (k == 0) { TurnTable(turn, p.str("title"), spin, Modifier.fillMaxSize()) { spin = false }; Text("Drag to turn", Modifier.align(Alignment.BottomCenter).padding(10.dp).clip(RoundedCornerShape(99.dp)).background(Color(0xB3041F1C)).padding(horizontal = 12.dp, vertical = 5.dp), color = Color.White, fontSize = 11.5.sp) }
                else if (level != null && level.str("pic").isNotEmpty()) AsyncImage(img(level.str("pic")), "Plan of ${level.str("name")}", Modifier.fillMaxSize().clickable(onClickLabel = "Open full screen") { val withPic = levels.filter { it.str("pic").isNotEmpty() }; Nav621.open(GalleryRoute(withPic.map { img(it.str("pic")) }, withPic.indexOf(level).coerceAtLeast(0), p.str("title"))) }.padding(8.dp), contentScale = ContentScale.Fit)
                else Text("No picture for this floor.", Modifier.align(Alignment.Center), color = Brand.Muted)
            }
            HorizontalDivider(color = Brand.Line)
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (turn.isNotEmpty()) Pill("3D", k == 0, { at = 0; spin = mayMove(ctx) }); levels.forEachIndexed { i, l -> Pill(l.str("name"), k == i + 1, { at = i + 1 }) } }
        }
        Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p.str("summary"), fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 15.sp); if (r.kind == "d" || r.kind == "v") Text((if (r.kind == "v") "Version from " else "Saved ") + whenText(p.str("updated_at")), color = Brand.Muted, fontSize = 12.5.sp) }; if (r.kind == "d" && p.str("state") != "draft" && p.str("state_label").isNotEmpty()) StateTag(p, Modifier) }
        if (turn.isNotEmpty()) PrimaryButton("Present full screen", { Nav621.open(PlanShowRoute(r.kind, r.id)) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.PlayArrow)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val pic = (level ?: levels.firstOrNull())?.str("pic") ?: ""
            if (pic.isNotEmpty()) OutlineButton("Save picture", { scope.launch { note = PhoneStorage.savePhoto(ctx, img(pic), p.str("title")) } }, Modifier.weight(1f))
            if (r.kind == "d" && p.optJSONArray("attach_to").objects().isNotEmpty()) OutlineButton("Add to property", { picking = true }, Modifier.weight(1f))
            if (r.kind == "p" && turn.isNotEmpty() && p.str("web").isNotEmpty()) OutlineButton("Walk through", { openWeb("Floor plan", p.str("web")) }, Modifier.weight(1f))
        }
        p.optJSONArray("listings").objects().let { ls -> if (ls.isNotEmpty()) Text("Shown on: " + ls.joinToString(", ") { it.str("title") }, color = Brand.Muted, fontSize = 13.sp) }
        (if (level != null) listOf(level) else levels).forEach { l -> RoomList(l) }
        if (r.kind == "d") p.optJSONArray("history").objects().let { h -> if (h.isNotEmpty()) { Text("History", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp); HistoryList(h.take(12)) } }
        if (p.str("edit").isNotEmpty() && !p.str("edit").endsWith("/view")) ComputerCard(p.str("edit"))
        Text(p.str("note"), color = Brand.Muted, fontSize = 12.sp)
        if (picking) AlertDialog({ picking = false }, title = { Text("Add this plan to a property", fontWeight = FontWeight.Bold) }, text = { Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) { Text("It replaces any plan already there.", color = Brand.Muted, fontSize = 13.sp); p.optJSONArray("attach_to").objects().forEach { o -> Text(o.str("title"), Modifier.fillMaxWidth().clickable { picking = false; scope.launch { online { repo.session.fresh("POST", "/plans/d/${r.id}/attach", JSONObject().put("property_id", o.optInt("id"))) }.onSuccess { note = it.str("message"); load() }.onFailure { note = friendly(it) } } }.padding(vertical = 14.dp), color = Brand.Ink, fontWeight = FontWeight.SemiBold) } } }, confirmButton = {}, dismissButton = { TextButton({ picking = false }) { Text("Cancel", color = Brand.Muted) } })
    }
}
@Composable internal fun RoomList(l: JSONObject) { val rooms = l.optJSONArray("rooms").objects(); if (rooms.isEmpty()) return
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
        Row { Text(l.str("name"), Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 15.sp); Text(l.str("area"), fontWeight = FontWeight.ExtraBold, color = Brand.PrimaryDark, fontSize = 15.sp) }
        rooms.forEach { r -> Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Row { Text(r.str("name"), Modifier.weight(1f), color = Brand.Ink, fontSize = 14.sp); Text(r.str("area"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp) }; if (r.optInt("share") > 0) Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Brand.MintSoft)) { Box(Modifier.fillMaxWidth(r.optInt("share").coerceIn(2, 100) / 100f).fillMaxHeight().clip(CircleShape).background(Brand.Primary)) } } }
    }
}

// ===================================================================== present
@Composable
fun PlanShowScreen(repo: Repo, r: PlanShowRoute, onBack: () -> Unit, preset: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val (p, error, load) = loadPlan(repo, r.kind, r.id, preset); var auto by remember { mutableStateOf(mayMove(ctx)) }; val seen = onScreen()
    val view = androidx.compose.ui.platform.LocalView.current; DisposableEffect(auto) { view.keepScreenOn = auto; onDispose { view.keepScreenOn = false } }
    StatusBar(darkBackground = true)
    Column(Modifier.fillMaxSize().background(Color(0xFF041F1C)).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(p?.str("title") ?: "Floor plan", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(p?.str("summary") ?: "", color = Color(0xFFB9DCD6), fontSize = 13.sp) }; IconButton(onBack) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) } }
        if (p == null) { Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { if (error.isEmpty()) CircularProgressIndicator(color = Brand.Mint) else Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(error, color = Color.White); TextButton(load) { Text("Try again", color = Brand.Mint) } } }; return@Column }
        val turn = p.optJSONArray("turn").strings(); val levels = p.optJSONArray("levels").objects(); val names = (if (turn.isEmpty()) emptyList() else listOf("3D")) + levels.map { it.str("name") } + "Rooms"; val off = if (turn.isEmpty()) 0 else 1
        val pager = rememberPagerState { names.size }; val dragged by pager.interactionSource.collectIsDraggedAsState(); LaunchedEffect(dragged) { if (dragged) auto = false }
        LaunchedEffect(pager.settledPage, auto, seen) { if (auto && seen) { delay(if (off == 1 && pager.settledPage == 0) 11500 else 6000); pager.animateScrollToPage(nextIndex(pager.settledPage, names.size), animationSpec = tween(700)) } }
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp), pageSpacing = 12.dp, userScrollEnabled = !(off == 1 && pager.currentPage == 0)) { i ->
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)).background(if (off == 1 && i == 0) Pale else Color.White)) {
                if (off == 1 && i == 0) TurnTable(turn, p.str("title"), auto && seen && pager.currentPage == 0, Modifier.fillMaxSize()) { auto = false }
                else if (i < names.size - 1) AsyncImage(img(levels[i - off].str("pic")), "Plan of ${names[i]}", Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                else Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { levels.forEach { RoomList(it) } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { names.forEachIndexed { i, n -> val on = i == pager.currentPage; Text(n, Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Color.White else Color(0x14FFFFFF)).clickable(role = Role.Tab) { auto = false; scope.launch { pager.animateScrollToPage(i) } }.padding(horizontal = 15.dp, vertical = 11.dp), color = if (on) Brand.Deep else Color(0xFFCFE6E2), fontWeight = FontWeight.Bold, fontSize = 13.sp) } }
            Box(Modifier.size(46.dp).clip(CircleShape).background(Brand.Gold).clickable(role = Role.Button) { auto = !auto }, contentAlignment = Alignment.Center) { Icon(if (auto) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (auto) "Pause" else "Play", tint = Color(0xFF201500)) }
        }
    }
}
