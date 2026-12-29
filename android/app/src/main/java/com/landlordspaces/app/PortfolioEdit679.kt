package com.landlordspaces.app

// v3.31.0 (website phase 679): My Portfolio. The professional adds finished work and asks the client to confirm it. Nothing here can set a label:
// the website works it out from the client's answer or our team's check.

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

private const val PF = "/account/portfolio/api"

// ===================================================================== uploads
/** Photos and videos go up one after another and continue when the person leaves the screen (as long as the app is running). */
internal object PfUploads {
    class Item(val pid: Int, val uri: Uri, val video: Boolean) { var pct by mutableIntStateOf(0); var error by mutableStateOf(""); var going by mutableStateOf(false) }
    val items = mutableStateListOf<Item>()
    var tick by mutableIntStateOf(0)
    var note by mutableStateOf("")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main); private val gate = Mutex()

    fun add(c: Context, s: Session, pid: Int, uris: List<Uri>, seconds: Int) {
        val app = c.applicationContext
        uris.forEach { u -> val it = Item(pid, u, (app.contentResolver.getType(u) ?: "").startsWith("video/")); items.add(it); run(app, s, it, seconds) }
    }
    fun retry(c: Context, s: Session, i: Item, seconds: Int) { i.error = ""; i.pct = 0; run(c.applicationContext, s, i, seconds) }

    private fun run(c: Context, s: Session, i: Item, seconds: Int) { scope.launch { gate.withLock {
        if (i !in items) return@withLock
        i.going = true
        val (f, why) = withContext(Dispatchers.IO) { if (i.video) video(c, i.uri, seconds) else Drafts.addPhoto(c, i.uri)?.let { File(it) to "" } ?: (null to "That photo could not be opened. Try another one.") }
        if (f == null) i.error = why
        else {
            val size = f.length().coerceAtLeast(1)
            online { s.siteForm("$PF/project/${i.pid}/media", emptyList(), listOf(Triple("file", f, if (i.video) mime(f.name) else "image/jpeg"))) { n -> i.pct = (n * 100 / size).toInt().coerceIn(0, 100) } }
                .onSuccess { r -> items.remove(i); note = if (r.optJSONObject("media")?.optBoolean("held") == true || r.optBoolean("held")) "A photo is also used by another member, so our team checks the project before clients can see it. If it is not your photo, delete it." else if (r.optBoolean("lost")) "You added something new, so the label is removed until the project is confirmed again." else note; tick++ }
                .onFailure { i.error = friendly(it) }
            withContext(Dispatchers.IO) { runCatching { f.delete() } }
        }
        i.going = false
    } } }
    private fun mime(n: String) = when (n.substringAfterLast('.')) { "mov" -> "video/quicktime"; "webm" -> "video/webm"; else -> "video/mp4" }
    private fun video(c: Context, u: Uri, seconds: Int): Pair<File?, String> = try {
        val r = android.media.MediaMetadataRetriever(); val s = try { r.setDataSource(c, u); (r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000 } catch (e: Exception) { 0L } finally { runCatching { r.release() } }
        if (s > seconds + 1) null to ("Videos can be up to " + (if (seconds >= 60) many(seconds / 60, "minute", "minutes") else many(seconds, "second", "seconds")) + ". Trim it and try again.")
        else {
            val m = c.contentResolver.getType(u) ?: ""; val f = File(File(c.cacheDir, "pf").apply { mkdirs() }, UUID.randomUUID().toString() + (if (m.contains("quicktime")) ".mov" else if (m.contains("webm")) ".webm" else ".mp4"))
            c.contentResolver.openInputStream(u)!!.use { a -> f.outputStream().use { b -> a.copyTo(b) } }
            if (f.length() > 400L * 1024 * 1024) { f.delete(); null to "That video is larger than 400 MB. Choose a shorter one." } else f to ""
        }
    } catch (e: Exception) { null to "That video could not be opened. Try another one." }
}

// ===================================================================== small parts
@Composable
private fun PfRowLink(icon: ImageVector, title: String, sub: String, badge: Int = 0, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onClick() }.heightIn(min = 52.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Icon(icon, null, Modifier.size(22.dp), tint = Brand.Primary)
    Column(Modifier.weight(1f)) { Text(title, color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp); if (sub.isNotEmpty()) Text(sub, color = Brand.Muted, fontSize = 12.5.sp) }
    if (badge > 0) Text("$badge", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(Brand.Danger).padding(horizontal = 8.dp, vertical = 3.dp)); Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Brand.Muted)
}
@Composable
private fun PfState(s: String, hold: Boolean = false, unlisted: Boolean = false) { val (t, bg, fg) = when { hold -> Triple("Being checked", Brand.WarnSoft, Brand.Warn); s == "live" -> Triple(if (unlisted) "Link only" else "Published", Brand.SuccessSoft, Brand.Success); s == "review" -> Triple("In review", Brand.WarnSoft, Brand.Warn); s == "removed" || s == "suspended" -> Triple(if (s == "removed") "Removed" else "Suspended", Color(0xFFFDECEA), Brand.Danger); s == "archived" -> Triple("Archived", Color(0xFFEEF2F6), Brand.Muted); s == "paused" -> Triple("Hidden", Color(0xFFEEF2F6), Brand.Muted); else -> Triple("Draft", Color(0xFFEEF2F6), Brand.Muted) }; Chip621(t, bg, fg) }

// ===================================================================== My Portfolio
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MyPortfolioScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(d0 ?: repo.session.peek("/portfolios/mine")) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var tab by rememberSaveable { mutableStateOf("all") }; var hide by remember { mutableStateOf(false) }
    var coll by remember { mutableStateOf<JSONObject?>(null) }; var name by remember { mutableStateOf("") }; var drop by remember { mutableStateOf<JSONObject?>(null) }
    fun load() { if (d0 != null) return; scope.launch { busy = true; online { repo.session.call("GET", "/portfolios/mine") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) }; busy = false } }
    LaunchedEffect(Refresh6.tick, PfUploads.tick) { load() }
    fun post(path: String, b: JSONObject, ok: (JSONObject) -> Unit = {}) { scope.launch { busy = true; note = ""; online { repo.session.callSite("POST", PF + path, b) }.onSuccess { bad = false; ok(it); load() }.onFailure { note = friendly(it); bad = true }; busy = false } }
    ScreenTemplate("My portfolio", onBack, busy, { load() }) {
        val x = d; if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        if (x.str("state") == "blocked") { StateLine(x.str("why"), true); if (x.str("why").contains("email")) PrimaryButton("Confirm my email", { Nav621.open(EmailVerifyRoute) }, Modifier.fillMaxWidth()); return@ScreenTemplate }
        if (x.str("state") == "none") {
            PfTitle("One page with your best work"); Text("Show finished projects with photos and videos, let your clients confirm them, and receive quotation requests. It is free.", color = Brand.Muted, fontSize = 15.sp, lineHeight = 22.sp)
            Card621 { listOf("Your own address to share: landlordspaces.com/portfolio/your-name", "Before and after comparisons, photos and videos", "The label Client confirmed, given only by your clients", "Quotation requests, paid through Landlordspaces escrow").forEach { Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Outlined.CheckCircle, null, Modifier.size(20.dp), tint = Brand.Primary); Text(it, color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f)) } } }
            PrimaryButton("Create my portfolio", { Nav621.open(PfProfileRoute) }, Modifier.fillMaxWidth()); OutlineButton("See other portfolios", { Nav621.open(PortfoliosRoute()) }, Modifier.fillMaxWidth()); return@ScreenTemplate
        }
        val p = x.optJSONObject("portfolio") ?: JSONObject(); val st = p.str("status"); val check = x.optJSONArray("checklist").objects(); val left = check.filter { !it.optBoolean("ok") }; val rows = x.optJSONArray("projects").objects(); val t = x.optJSONObject("analytics")?.optJSONObject("total") ?: JSONObject()
        Card621 {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Avatar(img(p.str("photo")), p.str("name"), 50.dp); Column(Modifier.weight(1f)) { Text(p.str("name"), color = Brand.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp); Text(when (st) { "live" -> "Clients can find it and contact you."; "review" -> "Our team looks at new portfolios before they go public. We will tell you."; "paused" -> "Only you can see it."; "suspended" -> p.str("status_note"); else -> "Finish the steps below, then publish." }, color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp) }; PfState(st) }
            if (st == "draft" && p.str("status_note").isNotEmpty()) Text("Our team asked for a change: " + p.str("status_note"), color = Brand.Warn, fontSize = 13.5.sp)
            if (left.isNotEmpty() && st != "suspended") check.forEach { c -> val ok = c.optBoolean("ok"); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(enabled = !ok) { Nav621.open(if (c.str("k") == "project") PfEditRoute(rows.firstOrNull { it.str("status") == "draft" }?.optInt("id") ?: 0) else PfProfileRoute) }.heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(if (ok) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, if (ok) "Done" else "To do", Modifier.size(21.dp), tint = if (ok) Brand.Success else Brand.Muted); Text(c.str("t"), color = if (ok) Brand.Muted else Brand.Ink, fontWeight = if (ok) FontWeight.Normal else FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f)); if (!ok) Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Brand.Muted) } }
            if (st == "draft" || st == "paused") PrimaryButton("Publish portfolio", { post("/publish", JSONObject().put("on", true)) { r -> note = if (r.optBoolean("review")) "Sent. Our team checks new portfolios before they go public." else "Your portfolio is live." } }, Modifier.fillMaxWidth(), enabled = left.isEmpty() && !busy)
            if (st == "live") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { PrimaryButton("Share my page", { shareText(ctx, p.str("name") + " on Landlordspaces\n" + p.str("url"), p.str("name")) }, Modifier.weight(1f)); OutlineButton("Hide", { hide = true }, Modifier.weight(0.6f)) }
            TextButton({ Nav621.open(PortfolioRoute(p.str("slug"))) }) { Text(if (st == "live") "See my page" else "Preview my page", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            if (!p.optBoolean("verified") && left.isEmpty()) Text("Clients trust verified professionals more, and you need a verified account to receive quotation requests. Get verified", color = Brand.PrimaryDark, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable { Nav621.open(VerificationRoute) }.padding(12.dp))
        }
        PrimaryButton("Add a project", { Nav621.open(PfEditRoute(0)) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.AddPhotoAlternate)
        Card621 {
            PfRowLink(Icons.Outlined.Person, "Portfolio profile", "Name, picture, services and address") { Nav621.open(PfProfileRoute) }
            PfRowLink(Icons.Outlined.ChatBubbleOutline, "Portfolio messages", "From clients who saw your work", x.optInt("unread")) { Nav621.open(PfThreadsRoute) }
            PfRowLink(Icons.Outlined.StarOutline, "Client reviews", (x.optJSONObject("figures")?.optInt("reviews") ?: 0).let { if (it == 0) "None yet" else many(it, "review", "reviews") }) { Nav621.open(PfReviewsRoute) }
        }
        if (rows.isNotEmpty()) Card621 {
            Text("Last 30 days", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            listOf(listOf("view" to "Portfolio visits", "project" to "Project visits", "play" to "Video plays"), listOf("save" to "Saves", "contact" to "New messages", "quote" to "Quotations")).forEach { l -> Row { l.forEach { (k, n) -> Column(Modifier.weight(1f).padding(vertical = 5.dp)) { Text(t.optInt(k).toString(), color = Brand.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp); Text(n, color = Brand.Muted, fontSize = 12.sp) } } } }
            val days = x.optJSONObject("analytics")?.optJSONArray("series").objects().map { it.optInt("n") }; val top = days.maxOrNull() ?: 0
            if (top > 0) Row(Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "Visits per day, highest $top" }, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) { days.forEach { n -> Box(Modifier.weight(1f).fillMaxHeight((n.toFloat() / top).coerceAtLeast(0.03f)).clip(RoundedCornerShape(2.dp)).background(if (n > 0) Brand.Primary else Brand.Line)) } }
        }
        val shown = rows.filter { if (tab == "all") it.str("status") != "archived" else it.str("status") == tab }
        SectionHead("Projects")
        ChoiceRow(listOf("all" to "All", "live" to "Published", "draft" to "Drafts", "archived" to "Archive"), tab, { tab = it })
        if (shown.isEmpty()) StateLine(if (tab == "all") "Add your first finished project: a title, a few good photos and the date it was finished." else "Nothing here.")
        shown.forEachIndexed { i, k ->
            Card621 { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(92.dp, 78.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable { Nav621.open(PfEditRoute(k.optInt("id"))) }) { if (k.str("cover").isNotEmpty()) AsyncImage(img(k.str("cover")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Column(Modifier.weight(1f).clickable { Nav621.open(PfEditRoute(k.optInt("id"))) }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(k.str("title"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { PfState(k.str("status"), k.str("status") == "live" && k.optBoolean("hold"), k.str("visibility") == "unlisted"); PfLabel(k.optJSONObject("label")) }
                    Text(many(k.optInt("photos"), "photo", "photos") + (if (k.optInt("processing") > 0) " · video being prepared" else if (k.optBoolean("has_video")) " · video" else "") + " · " + many(k.optInt("views"), "visit", "visits"), color = Brand.Muted, fontSize = 12.5.sp)
                }
                if (shown.size > 1 && tab == "all") Column { fun move(to: Int) { val ids = shown.map { it.optInt("id") }.toMutableList(); val a = ids.removeAt(i); ids.add(to, a); post("/order", JSONObject().put("ids", JSONArray(ids))) }
                    IconButton({ move(i - 1) }, enabled = i > 0 && !busy) { Icon(Icons.Outlined.KeyboardArrowUp, "Move " + k.str("title") + " earlier", tint = if (i > 0) Brand.Ink else Brand.Line) }; IconButton({ move(i + 1) }, enabled = i < shown.size - 1 && !busy) { Icon(Icons.Outlined.KeyboardArrowDown, "Move " + k.str("title") + " later", tint = if (i < shown.size - 1) Brand.Ink else Brand.Line) } }
            } }
        }
        SectionHead("Collections", "New", { name = ""; coll = JSONObject() })
        Card621 { val cs = x.optJSONArray("collections").objects(); Text("Group projects, such as Homes, Offices or Kitchens. Clients can filter by them.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
            cs.forEach { c -> Row(verticalAlignment = Alignment.CenterVertically) { Text(c.str("name"), color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, modifier = Modifier.weight(1f)); Text(many(c.optInt("n"), "project", "projects"), color = Brand.Muted, fontSize = 12.5.sp); IconButton({ name = c.str("name"); coll = c }) { Icon(Icons.Outlined.Edit, "Rename " + c.str("name"), Modifier.size(19.dp), tint = Brand.Muted) }; IconButton({ drop = c }) { Icon(Icons.Outlined.DeleteOutline, "Delete " + c.str("name"), Modifier.size(20.dp), tint = Brand.Danger) } } } }
    }
    if (hide) GlassAction("Hide your portfolio?", "Clients cannot see it until you publish it again. Nothing is deleted.", "Hide", { hide = false; post("/publish", JSONObject().put("on", false)) }, { hide = false })
    coll?.let { c -> GlassAction(if (c.optInt("id") > 0) "Rename collection" else "New collection", "", "Save", { val b = JSONObject().put("name", name.trim()); if (c.optInt("id") > 0) b.put("id", c.optInt("id")); coll = null; post("/collection", b) }, { coll = null }, icon = Icons.Outlined.Edit, enabled = name.trim().length >= 2) { GlassField(name, { name = it.take(60) }, "Collection name") } }
    drop?.let { c -> GlassAction("Delete “" + c.str("name") + "”?", "The projects in it stay in your portfolio.", "Delete", { drop = null; post("/collection", JSONObject().put("id", c.optInt("id")).put("remove", true)) }, { drop = null }, danger = true) }
}

// ===================================================================== profile
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PfProfileScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var d by remember { mutableStateOf(d0) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var sending by remember { mutableStateOf("") }
    val v = remember { mutableStateMapOf<String, String>() }; val cats = remember { mutableStateListOf<String>() }; var quotes by remember { mutableStateOf(true) }; var chat by remember { mutableStateOf(true) }; var photo by remember { mutableStateOf("") }; var cover by remember { mutableStateOf("") }
    fun fill(r: JSONObject) { val p = r.optJSONObject("profile") ?: return; listOf("name", "tagline", "bio", "years", "city", "state", "coverage", "slug").forEach { v[it] = p.str(it) }; cats.clear(); cats.addAll(p.optJSONArray("cats").strings()); quotes = p.optBoolean("quotes_on"); chat = p.optBoolean("contact_on"); photo = p.str("photo"); cover = p.str("cover") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/portfolios/mine/profile") }.onSuccess { fill(it); d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { if (d0 != null) fill(d0) else load() }
    fun send(what: String, u: Uri?) { if (u == null) return; sending = what; note = ""; scope.launch {
        val f = withContext(Dispatchers.IO) { Drafts.addPhoto(ctx, u) }?.let { File(it) }
        if (f == null) { note = "That picture could not be opened. Try another one."; bad = true } else { online { repo.session.siteForm("$PF/picture/$what", emptyList(), listOf(Triple("file", f, "image/jpeg"))) }.onSuccess { if (what == "photo") photo = it.str("url") else cover = it.str("url"); note = "Picture saved."; bad = false; Refresh6.tick += 1 }.onFailure { note = friendly(it); bad = true }; f.delete() }
        sending = "" } }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { send("photo", it) }; val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { send("cover", it) }; val only = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val isNew = d?.optBoolean("is_new") == true
    ScreenTemplate(if (isNew) "Create your portfolio" else "Portfolio profile", onBack, sticky = if (d == null) null else ({ PrimaryButton(if (isNew) "Create portfolio" else "Save", {
        if (!busy) { busy = true; note = ""; scope.launch { online { repo.session.callSite("POST", "$PF/profile", JSONObject().put("name", v["name"]).put("tagline", v["tagline"]).put("bio", v["bio"]).put("years", v["years"]).put("city", v["city"]).put("state", v["state"]).put("coverage", v["coverage"]).put("cats", JSONArray(cats.toList())).put("quotes_on", quotes).put("contact_on", chat)) }.onSuccess { Refresh6.tick += 1; bad = false; if (isNew) { load(); note = "Your portfolio is created. Add your photo or logo, then your first project." } else note = "Saved." }.onFailure { note = friendly(it); bad = true }; busy = false } }
    }, Modifier.fillMaxWidth(), loading = busy) })) {
        val x = d; if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        if (!isNew) Card621 { Text("Pictures", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { listOf("photo" to "Photo or logo", "cover" to "Cover picture").forEach { (k, t) -> val u = if (k == "photo") photo else cover
                Box(Modifier.weight(if (k == "photo") 0.7f else 1.3f).height(112.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft).clickable(enabled = sending.isEmpty(), role = Role.Button) { (if (k == "photo") pickPhoto else pickCover).launch(only) }, contentAlignment = Alignment.Center) { if (u.isNotEmpty()) AsyncImage(img(u), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop); if (sending == k) CircularProgressIndicator(color = Brand.Primary) else Text(if (u.isEmpty()) "Add " + t.lowercase() else "Change", color = if (u.isEmpty()) Brand.Primary else Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(if (u.isEmpty()) Alignment.Center else Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(if (u.isEmpty()) Color.Transparent else Color(0xA6000000)).padding(horizontal = 9.dp, vertical = 4.dp)) } } }
            Text("Without a cover, the cover of your first project is used.", color = Brand.Muted, fontSize = 12.5.sp) }
        PfField("Name or business name", v["name"].orEmpty(), { v["name"] = it }, 80); PfField("What you do, in one line", v["tagline"].orEmpty(), { v["tagline"] = it }, 90, place = "Interior designer for homes and offices")
        PfField("Introduction", v["bio"].orEmpty(), { v["bio"] = it }, 1500, 5, "Leave phone numbers and links out. Clients reach you with the buttons on your page.", place = "Your experience, how you work, and what clients can expect.")
        PfField("Years of experience", v["years"].orEmpty(), { t -> v["years"] = t.filter { it.isDigit() } }, 2, kind = KeyboardType.Number); PfField("City", v["city"].orEmpty(), { v["city"] = it }, 60); PfField("State or region", v["state"].orEmpty(), { v["state"] = it }, 60); PfField("Other areas you work in", v["coverage"].orEmpty(), { v["coverage"] = it }, 200)
        Text("Services (up to 8)", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { x.optJSONArray("cats").objects().forEach { c -> val on = c.str("key") in cats; PfChip(c.str("name"), on) { if (on) cats.remove(c.str("key")) else if (cats.size < 8) cats.add(c.str("key")) } } }
        PfTick("Receive quotation requests", quotes, "You answer with a price. The client’s payment waits in escrow until the job is done. Needs a verified account.") { quotes = it }; PfTick("Receive messages", chat, "Your phone number and email are never shown.") { chat = it }
        if (!isNew) Card621 { PfField("Your address", v["slug"].orEmpty(), { t -> v["slug"] = t.lowercase().replace(' ', '-') }, 60, 1, x.str("base").removePrefix("https://") + v["slug"].orEmpty() + "\nIf you change it, links you shared before stop working.", KeyboardType.Uri)
            OutlineButton("Change address", { if (!busy) { busy = true; scope.launch { online { repo.session.callSite("POST", "$PF/address", JSONObject().put("slug", v["slug"])) }.onSuccess { v["slug"] = it.str("slug"); note = "Address changed."; bad = false; Refresh6.tick += 1 }.onFailure { note = friendly(it); bad = true }; busy = false } } }, Modifier.fillMaxWidth()) }
    }
}

// ===================================================================== one project
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PfDay(value: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }; val f = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") } }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) { Text("Date finished", color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(12.dp)).clickable(role = Role.Button) { open = true }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Text(pfDate(value, true).ifEmpty { "Choose the date" }, color = if (value.isEmpty()) Brand.Muted else Brand.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f)); Icon(Icons.Outlined.CalendarMonth, null, tint = Brand.Muted) }
        Text("Needed before a client can confirm it.", color = Brand.Muted, fontSize = 12.sp) }
    if (open) { val now = System.currentTimeMillis(); val st = rememberDatePickerState(initialSelectedDateMillis = runCatching { f.parse(value)!!.time }.getOrNull(), selectableDates = object : SelectableDates { override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= now })
        DatePickerDialog({ open = false }, confirmButton = { TextButton({ open = false; st.selectedDateMillis?.let { onPick(f.format(java.util.Date(it))) } }) { Text("Choose", color = Brand.Primary, fontWeight = FontWeight.Bold) } }, dismissButton = { TextButton({ open = false }) { Text("Cancel", color = Brand.Muted) } }) { DatePicker(st) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PfEditScreen(repo: Repo, id0: Int, onBack: () -> Unit, d0: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var pid by rememberSaveable { mutableIntStateOf(id0) }
    var d by remember { mutableStateOf(d0) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var filled by remember { mutableStateOf(false) }
    val v = remember { mutableStateMapOf<String, String>() }; val services = remember { mutableStateListOf<String>() }; var coll by remember { mutableIntStateOf(0) }; var unlisted by remember { mutableStateOf(false) }; var first by remember { mutableStateOf(false) }
    var tile by remember { mutableIntStateOf(0) }; var pairing by remember { mutableStateOf(false) }; var ask by remember { mutableStateOf("") }; var email by rememberSaveable { mutableStateOf("") }; var client by rememberSaveable { mutableStateOf("") }; var link by remember { mutableStateOf("") }; var dispute by remember { mutableIntStateOf(0) }; var why by remember { mutableStateOf("") }
    fun fill(x: JSONObject) { listOf("title", "summary", "scope", "city", "state", "completed_on").forEach { v[it] = x.str(it) }; services.clear(); services.addAll(x.optJSONArray("services").strings()); coll = x.optInt("collection_id"); unlisted = x.str("visibility") == "unlisted"; first = x.optBoolean("featured"); filled = true }
    fun load(form: Boolean = false) { if (d0 != null) return; scope.launch { online { repo.session.fresh("GET", "/portfolios/mine/projects/" + if (pid > 0) "$pid" else "new") }.onSuccess { d = it; error = ""; if (!filled || form) it.optJSONObject("project")?.let { x -> fill(x) } }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(pid, PfUploads.tick) { if (d0 != null) d0.optJSONObject("project")?.let { fill(it) } else load() }
    val media = d?.optJSONArray("media").objects(); val waiting = media.any { it.str("status") == "processing" }
    LaunchedEffect(waiting) { while (waiting) { delay(6000); load() } }
    fun post(path: String, b: JSONObject = JSONObject(), key: String = path, ok: (JSONObject) -> Unit = {}) { if (busy.isNotEmpty()) return; busy = key; note = ""; scope.launch { online { repo.session.callSite("POST", PF + path, b) }.onSuccess { bad = false; if (it.optBoolean("lost")) note = "You changed something the client saw, so the label is removed until it is confirmed again."; ok(it); Refresh6.tick += 1; load() }.onFailure { note = friendly(it); bad = true }; busy = "" } }
    fun save() { post(if (pid > 0) "/project/$pid" else "/project", JSONObject().put("title", v["title"]).put("summary", v["summary"]).put("scope", v["scope"]).put("services", JSONArray(services.toList())).put("city", v["city"]).put("state", v["state"]).put("completed_on", v["completed_on"]).put("collection_id", if (coll > 0) coll else "").put("visibility", if (unlisted) "unlisted" else "public").put("featured", if (first) 1 else 0), "save") { r -> if (pid == 0) { pid = r.optInt("id"); note = "Saved. Now add your photos and videos." } else if (note.isEmpty()) note = "Saved." } }
    val seconds = d?.optJSONObject("limits")?.optInt("seconds", 300) ?: 300
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { us -> if (us.isNotEmpty()) PfUploads.add(ctx, repo.session, pid, us, seconds) }
    val x = d?.optJSONObject("project"); val status = x?.str("status").orEmpty()
    ScreenTemplate(if (pid == 0) "New project" else x?.str("title").orEmpty().ifEmpty { "Project" }, onBack, busy.isNotEmpty(), { load() }) {
        if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        if (PfUploads.note.isNotEmpty()) NoticeBar(PfUploads.note, true) { PfUploads.note = "" }
        if (pid > 0) { FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PfState(status, status == "live" && x.optBoolean("hold"), x.str("visibility") == "unlisted"); PfLabel(x.optJSONObject("label")) }
            if (status == "removed") StateLine("This project was removed by our team" + (if (x.str("removed_note").isEmpty()) "." else ": " + x.str("removed_note")), true)
            else {
                if (x.optBoolean("hold")) StateLine("A photo here is also used by another member, so our team checks the project before clients can see it. If it is not your photo, delete it.", true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (status == "live") OutlineButton("Archive", { post("/project/$pid/status", JSONObject().put("action", "archive")) { note = "Archived. Clients cannot see it any more." } }, Modifier.weight(1f)) else PrimaryButton("Publish", { post("/project/$pid/status", JSONObject().put("action", "publish")) { note = "Published." } }, Modifier.weight(1f), enabled = busy.isEmpty()); OutlineButton("Preview", { Nav621.open(PfProjectRoute(d!!.str("slug"), x.str("slug"))) }, Modifier.weight(1f)) }
                val lim = d!!.optJSONObject("limits") ?: JSONObject(); val up = PfUploads.items.filter { it.pid == pid }
                Card621 {
                    Text("Photos and videos", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft).border(1.dp, Brand.Primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp)).clickable(role = Role.Button) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(Icons.Outlined.AddPhotoAlternate, null, Modifier.size(28.dp), tint = Brand.Primary); Column { Text("Add photos and videos", color = Brand.PrimaryDark, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text("Up to " + lim.optInt("photos") + " photos and " + lim.optInt("videos") + " videos of " + (if (seconds >= 60) many(seconds / 60, "minute", "minutes") else "$seconds seconds") + ". Location data is removed from every file.", color = Brand.Muted, fontSize = 12.5.sp, lineHeight = 17.sp) } }
                    up.forEach { u -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { AsyncImage(u.uri, null, Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)).background(Brand.Line), contentScale = ContentScale.Crop)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(if (u.error.isNotEmpty()) u.error else if (!u.going) "Waiting" else if (u.pct >= 100) "Almost done…" else (if (u.video) "Video " else "Photo ") + u.pct + "%", color = if (u.error.isNotEmpty()) Brand.Danger else Brand.Ink, fontSize = 13.sp, lineHeight = 17.sp); if (u.error.isEmpty()) LinearProgressIndicator({ u.pct / 100f }, Modifier.fillMaxWidth().height(5.dp), color = Brand.Primary, trackColor = Brand.Line) }
                        if (u.error.isNotEmpty()) TextButton({ PfUploads.retry(ctx, repo.session, u, seconds) }) { Text("Try again", color = Brand.Primary, fontWeight = FontWeight.Bold) }
                        if (!u.going) IconButton({ PfUploads.items.remove(u) }) { Icon(Icons.Outlined.Close, "Remove from the list", tint = Brand.Muted) } } }
                    media.chunked(3).forEach { l -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { l.forEach { m -> Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable(role = Role.Button, onClickLabel = "Change") { tile = m.optInt("id") }, contentAlignment = Alignment.Center) {
                        if (m.str("thumb").isNotEmpty()) AsyncImage(img(m.str("thumb")), m.str("caption").ifEmpty { "Photo" }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Text(if (m.str("status") == "failed") "Did not work. Tap to see why." else "Preparing the video", color = if (m.str("status") == "failed") Brand.Danger else Brand.PrimaryDark, fontSize = 11.5.sp, lineHeight = 15.sp, modifier = Modifier.padding(8.dp))
                        if (m.str("kind") == "video" && m.str("status") == "ready") Icon(Icons.Outlined.PlayArrow, "Video", Modifier.size(34.dp).clip(CircleShape).background(Color(0x99000000)).padding(5.dp), tint = Color.White)
                        val tag = if (x.optInt("cover_id") == m.optInt("id")) "Cover" else if (m.optBoolean("held")) "Being checked" else mapOf("before" to "Before", "after" to "After", "progress" to "In progress")[m.str("stage")]
                        if (tag != null) Text(tag, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart).padding(6.dp).clip(RoundedCornerShape(6.dp)).background(if (tag == "Cover") Brand.Primary else Color(0xA6000000)).padding(horizontal = 6.dp, vertical = 2.dp)) } }; repeat(3 - l.size) { Spacer(Modifier.weight(1f)) } } }
                    if (media.isNotEmpty()) Text("Tap a photo to add a caption, choose the cover, move it or delete it.", color = Brand.Muted, fontSize = 12.5.sp)
                }
                val pics = media.filter { it.str("kind") == "image" && it.str("status") == "ready" }; val pairs = d!!.optJSONArray("pairs").objects()
                if (pics.size > 1) Card621 { Text("Before and after", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("Pick two photos taken from about the same place. Clients slide between them.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                    pairs.forEach { k -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("before_id", "after_id").forEach { s -> AsyncImage(img(pics.firstOrNull { it.optInt("id") == k.optInt(s) }?.str("thumb").orEmpty()), if (s == "before_id") "Before" else "After", Modifier.weight(1f).aspectRatio(1.5f).clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft), contentScale = ContentScale.Crop) }; IconButton({ post("/project/$pid/pair", JSONObject().put("remove", k.optInt("id"))) }) { Icon(Icons.Outlined.DeleteOutline, "Remove this comparison", tint = Brand.Danger) } } }
                    OutlineButton("Add a comparison", { pairing = true }, Modifier.fillMaxWidth()) }
            } }
        if (status != "removed") Card621 {
            Text("Project details", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); if (x.optJSONObject("label")?.str("key").let { it == "client" || it == "platform" }) Text("If you change these details, the label is removed until the project is confirmed again.", color = Brand.Warn, fontSize = 13.sp, lineHeight = 18.sp)
            PfField("Title", v["title"].orEmpty(), { v["title"] = it }, 90, place = "Three-bedroom apartment renovation")
            Text("Service you gave", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { d!!.optJSONArray("cats").objects().forEach { c -> val on = c.str("key") in services; PfChip(c.str("name"), on) { if (on) services.remove(c.str("key")) else services.add(c.str("key")) } } }
            PfField("The story", v["summary"].orEmpty(), { v["summary"] = it }, 3000, 5, place = "What did the client need, what did you do, and what is the result?"); PfField("Work done", v["scope"].orEmpty(), { v["scope"] = it }, 800, 3, place = "One item per line")
            PfDay(v["completed_on"].orEmpty()) { v["completed_on"] = it }; PfField("City", v["city"].orEmpty(), { v["city"] = it }, 60); PfField("State or region", v["state"].orEmpty(), { v["state"] = it }, 60, 1, "Do not write the client’s exact address.")
            val cs = d!!.optJSONArray("collections").objects(); if (cs.isNotEmpty()) { Text("Collection", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PfChip("None", coll == 0) { coll = 0 }; cs.forEach { c -> PfChip(c.str("name"), coll == c.optInt("id")) { coll = c.optInt("id") } } } }
            PfTick("Only people with the link can see it", unlisted) { unlisted = it }; PfTick("Show this project first", first) { first = it }
            PrimaryButton(if (pid == 0) "Save and add photos" else "Save changes", { save() }, Modifier.fillMaxWidth(), enabled = busy.isEmpty(), loading = busy == "save")
        }
        if (pid > 0 && status != "removed") Card621 {
            Text("Client confirmation", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("Ask the client to confirm the work. They answer four short questions, and only their answer can give the project the label Client confirmed and a review.", color = Brand.Muted, fontSize = 13.5.sp, lineHeight = 19.sp)
            if (link.isNotEmpty()) { Text("Invitation sent. You can also send the link yourself. Only the client can answer it.", color = Brand.Success, fontSize = 13.5.sp, lineHeight = 19.sp); OutlineButton("Share the link", { shareText(ctx, "Please confirm the work I did for you on Landlordspaces:\n$link") }, Modifier.fillMaxWidth()) }
            if (status != "live" || x.str("completed_on").isEmpty()) Text((if (status != "live") "Publish the project first" else "Add the date the work was finished") + ", then invite the client.", color = Brand.Warn, fontSize = 13.5.sp)
            else {
                fun invite(b: JSONObject) = post("/project/$pid/invite", b, "invite") { r -> link = r.str("link"); email = ""; client = "" }
                val jobs = d!!.optJSONArray("jobs").objects(); if (jobs.isNotEmpty()) { Text("Jobs booked on Landlordspaces", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp); jobs.take(6).forEach { j -> Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(j.str("label"), color = Brand.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); Text(j.str("client") + " · " + pfDate(j.str("when"), true), color = Brand.Muted, fontSize = 12.5.sp) }; TextButton({ invite(JSONObject().put("request_id", j.optInt("id"))) }) { Text("Ask", color = Brand.Primary, fontWeight = FontWeight.Bold) } } }; Text("Or another client", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp) }
                PfField("Client’s name", client, { client = it }, 60); PfField("Client’s email", email, { email = it.trim() }, 160, 1, "We send the invitation. The client signs in with this email address, so nobody can answer in their place.", KeyboardType.Email)
                PrimaryButton("Send invitation", { invite(JSONObject().put("email", email).put("client_name", client.trim())) }, Modifier.fillMaxWidth(), enabled = client.trim().length >= 2 && email.contains("@") && busy.isEmpty(), loading = busy == "invite")
            }
            d!!.optJSONArray("answers").objects().forEach { a -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) { val s = a.str("status")
                Row(verticalAlignment = Alignment.CenterVertically) { Text(a.str("name"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, modifier = Modifier.weight(1f)); Chip621(when (s) { "sent" -> "Waiting for an answer"; "confirmed" -> "Confirmed"; "review" -> "Our team is checking"; "declined" -> "Not confirmed"; "cancelled" -> "Cancelled"; "expired" -> "Expired"; else -> "Does not count" }, if (s == "confirmed") Brand.SuccessSoft else if (s == "declined") Color(0xFFFDECEA) else Color.White, if (s == "confirmed") Brand.Success else if (s == "declined") Brand.Danger else Brand.Muted) }
                Text((if (a.optBoolean("booked")) "Booked on Landlordspaces" else a.str("email")) + " · " + pfDate(a.str("when"), true), color = Brand.Muted, fontSize = 12.5.sp)
                if (a.optBoolean("answered")) { val y = { k: String -> if (a.optBoolean(k)) "yes" else "no" }; Text("Work done: " + y("rendered") + " · Finished: " + y("completed") + " · Photos accurate: " + y("accurate") + (if (a.optInt("stars") > 0) " · " + a.optInt("stars") + " of 5" else ""), color = Brand.Ink, fontSize = 13.sp, lineHeight = 18.sp); if (a.str("comment").isNotEmpty()) Text("“" + a.str("comment") + "”", color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp) }
                if (a.optBoolean("stale")) Text("You changed the project after this answer, so the label is not shown. Invite the client again.", color = Brand.Warn, fontSize = 13.sp, lineHeight = 18.sp)
                if (a.str("note").isNotEmpty()) Text("Our decision: " + a.str("note"), color = Brand.Ink, fontSize = 13.sp)
                if (s == "sent") TextButton({ post("/invite/" + a.optInt("id") + "/cancel") }) { Text("Cancel invitation", color = Brand.Danger, fontWeight = FontWeight.Bold) }
                if (s == "declined") { if (a.str("dispute").isEmpty()) TextButton({ why = ""; dispute = a.optInt("id") }) { Text("This is not right", color = Brand.Primary, fontWeight = FontWeight.Bold) } else Text(if (a.str("dispute") == "open") "You asked our team to look at this. We will answer you." else "Our decision: " + a.str("dispute_note"), color = Brand.Ink, fontSize = 13.sp, lineHeight = 18.sp) } } }
        }
        if (pid > 0) TextButton({ ask = "delete" }) { Icon(Icons.Outlined.DeleteOutline, null, tint = Brand.Danger); Spacer(Modifier.width(6.dp)); Text("Delete this project", color = Brand.Danger, fontWeight = FontWeight.Bold) }
    }
    if (ask == "delete") GlassAction("Delete this project?", "Its photos and videos are deleted for good. Reviews from real clients stay on your portfolio.", "Delete", { ask = ""; if (busy.isEmpty()) { busy = "delete"; scope.launch { online { repo.session.callSite("POST", "$PF/project/$pid/status", JSONObject().put("action", "delete")) }.onSuccess { Refresh6.tick += 1; onBack() }.onFailure { note = friendly(it); bad = true }; busy = "" } } }, { ask = "" }, danger = true)
    if (dispute > 0) GlassAction("Ask our team to look at this", "Explain what happened, and what proof you have.", "Send", { val i = dispute; dispute = 0; post("/invite/$i/dispute", JSONObject().put("reason", why.trim())) { note = "Sent. Our team will answer you." } }, { dispute = 0 }, icon = Icons.Outlined.Edit, enabled = why.trim().length >= 20) { GlassField(why, { why = it.take(800) }, "At least 20 letters", lines = 4) }
    if (tile > 0) media.firstOrNull { it.optInt("id") == tile }?.let { m -> PfTileSheet(m, media.indexOf(m), media.size, d?.optJSONArray("stages").objects(), { tile = 0 }) { act, b -> tile = 0
        if (act == "move") { val ids = media.map { it.optInt("id") }.toMutableList(); val i = ids.indexOf(m.optInt("id")); val to = (i + b.optInt("by")).coerceIn(0, ids.size - 1); ids.add(to, ids.removeAt(i)); post("/project/$pid/order", JSONObject().put("ids", JSONArray(ids))) } else post("/media/" + m.optInt("id"), b) } }
    if (pairing) { val pics = media.filter { it.str("kind") == "image" && it.str("status") == "ready" }; var b by remember { mutableIntStateOf(pics.firstOrNull { it.str("stage") == "before" }?.optInt("id") ?: 0) }; var a by remember { mutableIntStateOf(0) }
        PfSheet("Before and after", { pairing = false }) { listOf("Before", "After").forEachIndexed { n, t -> Text(t, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { pics.forEach { m -> val id = m.optInt("id"); val on = (if (n == 0) b else a) == id
            AsyncImage(img(m.str("thumb")), m.str("caption").ifEmpty { "Photo" }, Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).border(if (on) 4.dp else 1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(12.dp)).clickable(role = Role.RadioButton) { if (n == 0) b = id else a = id }, contentScale = ContentScale.Crop) } } }
            PrimaryButton("Add", { pairing = false; post("/project/$pid/pair", JSONObject().put("before", b).put("after", a)) }, Modifier.fillMaxWidth(), enabled = a > 0 && b > 0 && a != b) } }
}

@Composable
private fun PfTileSheet(m: JSONObject, at: Int, n: Int, stages: List<JSONObject>, close: () -> Unit, act: (String, JSONObject) -> Unit) = PfSheet(if (m.str("kind") == "video") "Video" else "Photo", close) {
    var cap by remember { mutableStateOf(m.str("caption")) }; var stage by remember { mutableStateOf(m.str("stage")) }; var sure by remember { mutableStateOf(false) }
    if (m.str("error").isNotEmpty()) Text(m.str("error"), color = Brand.Danger, fontSize = 14.sp)
    if (m.optBoolean("held")) Text("This photo is also used by another member. Our team is checking it.", color = Brand.Warn, fontSize = 13.5.sp)
    if (m.str("thumb").isNotEmpty()) AsyncImage(img(m.str("thumb")), null, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft), contentScale = ContentScale.Crop)
    Text("When was this taken?", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { stages.forEach { s -> PfChip(s.str("text"), stage == s.str("key")) { stage = s.str("key") } } }
    PfField("Caption", cap, { cap = it }, 140)
    PrimaryButton("Save", { act("edit", JSONObject().put("caption", cap.trim()).put("stage", stage)) }, Modifier.fillMaxWidth())
    if (m.str("kind") == "image") OutlineButton("Use as cover", { act("edit", JSONObject().put("cover", 1)) }, Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { if (at > 0) OutlineButton("Move earlier", { act("move", JSONObject().put("by", -1)) }, Modifier.weight(1f)); if (at < n - 1) OutlineButton("Move later", { act("move", JSONObject().put("by", 1)) }, Modifier.weight(1f)) }
    TextButton({ if (sure) act("edit", JSONObject().put("remove", 1)) else sure = true }, Modifier.fillMaxWidth()) { Text(if (sure) "Tap again to delete for good" else "Delete", color = Brand.Danger, fontWeight = FontWeight.Bold) }
}

// ===================================================================== reviews and messages
@Composable
fun PfReviewsScreen(repo: Repo, onBack: () -> Unit) {
    val scope = rememberCoroutineScope(); val path = "/portfolios/mine/reviews"; var d by remember { mutableStateOf(repo.session.peek(path)) }; var error by remember { mutableStateOf("") }; var to by remember { mutableStateOf<JSONObject?>(null) }; var t by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", path) }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Client reviews", onBack) {
        val x = d; if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        val l = x.optJSONArray("reviews").objects(); val f = x.optJSONObject("figures") ?: JSONObject()
        if (l.isEmpty()) StateLine("No reviews yet. Open a finished project and invite the client to confirm it.") else Text(f.optDouble("rating").toString() + " of 5 from " + many(f.optInt("reviews"), "review", "reviews"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        l.forEach { r -> PfReview(r, "Your reply") { if (r.optInt("id") > 0) TextButton({ t = r.str("reply"); bad = ""; to = r }) { Text(if (r.str("reply").isEmpty()) "Reply" else "Change your reply", color = Brand.Primary, fontWeight = FontWeight.Bold) } } }
    }
    to?.let { r -> GlassAction("Your reply", "Everyone can read it under the review.", "Save reply", { busy = true; scope.launch { online { repo.session.callSite("POST", "$PF/review/" + r.optInt("id") + "/reply", JSONObject().put("text", t.trim())) }.onSuccess { to = null; load() }.onFailure { bad = friendly(it) }; busy = false } }, { to = null }, icon = Icons.Outlined.ChatBubbleOutline, busy = busy, error = bad, enabled = t.trim().length >= 2) { GlassField(t, { t = it.take(500) }, "Reply", lines = 3) } }
}

@Composable
fun PfThreadsScreen(repo: Repo, onBack: () -> Unit) {
    val scope = rememberCoroutineScope(); val path = "/portfolios/mine/messages"; var d by remember { mutableStateOf(repo.session.peek(path)) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { busy = true; online { repo.session.call("GET", path) }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) }; busy = false } }
    LaunchedEffect(Refresh6.tick) { load() }
    ScreenTemplate("Portfolio messages", onBack, busy, { load() }) {
        val x = d; if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        val l = x.optJSONArray("threads").objects()
        if (l.isEmpty()) { StateLine(if (x.optBoolean("has_portfolio")) "When a client writes to you from your portfolio, you see it here." else "Found a professional you like? Write to them from their portfolio."); OutlineButton("Browse portfolios", { Nav621.open(PortfoliosRoute()) }, Modifier.fillMaxWidth()) }
        l.forEach { t -> val n = t.optInt("unread"); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable { Nav621.open(PfChatRoute(t.optInt("id"))) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Avatar(img(t.str("avatar")), t.str("with"), 46.dp); Column(Modifier.weight(1f)) { Text(t.str("with"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(t.str("last"), color = if (n > 0) Brand.Ink else Brand.Muted, fontWeight = if (n > 0) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }; Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(shortTime(t.str("at")), color = Brand.Muted, fontSize = 11.5.sp); if (n > 0) Text("$n", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(Brand.Primary).padding(horizontal = 7.dp, vertical = 2.dp)) } } }
    }
}

@Composable
fun PfChatScreen(repo: Repo, id: Int, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope(); val path = "/portfolios/mine/messages/$id"; var d by remember { mutableStateOf(repo.session.peek(path)?.optJSONObject("thread")) }; var error by remember { mutableStateOf("") }; var t by rememberSaveable { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; val list = rememberLazyListState(); val seen = onScreen()
    fun load() { scope.launch { online { repo.session.call("GET", path) }.onSuccess { d = it.optJSONObject("thread"); error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(id, seen) { while (seen) { load(); delay(6000) } }
    DisposableEffect(Unit) { onDispose { Refresh6.tick += 1 } }
    val m = d?.optJSONArray("messages").objects(); LaunchedEffect(m.size) { if (m.isNotEmpty()) list.scrollToItem(m.size - 1) }
    Column(Modifier.fillMaxSize().background(Brand.Bg).imePadding().navigationBarsPadding()) {
        TopBar(d?.str("with").orEmpty().ifEmpty { "Conversation" }, onBack) { d?.let { x -> if (!x.optBoolean("pro")) TextButton({ Nav621.open(PortfolioRoute(x.str("slug"))) }) { Text("Portfolio", color = Brand.Primary, fontWeight = FontWeight.Bold) } } }
        d?.let { x -> if (x.str("project").isNotEmpty()) Text("About: " + x.str("project"), color = Brand.PrimaryDark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth().background(Brand.MintSoft).clickable { native679(x.str("project_url"))?.let { Nav621.open(it) } }.padding(horizontal = 16.dp, vertical = 10.dp)) }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (d == null) item { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() } }
            items(m, key = { it.optInt("id") }) { k -> val mine = k.optBoolean("mine"); Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) { Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp)).background(if (mine) Brand.Primary else Color.White).padding(horizontal = 14.dp, vertical = 9.dp)) { Text(k.str("body"), color = if (mine) Color.White else Brand.Ink, fontSize = 15.sp, lineHeight = 21.sp); Text(shortTime(k.str("at")), color = if (mine) Color(0xCCFFFFFF) else Brand.Muted, fontSize = 11.sp, modifier = Modifier.align(Alignment.End)) } } }
        }
        if (note.isNotEmpty()) Text(note, color = Brand.Warn, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.fillMaxWidth().background(Brand.WarnSoft).padding(horizontal = 16.dp, vertical = 8.dp))
        if (d != null) Row(Modifier.fillMaxWidth().background(Color.White).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LsField(t, { t = it.take(2000) }, "Write a message", Modifier.weight(1f), singleLine = false)
            IconButton({ if (!busy && t.isNotBlank()) { busy = true; scope.launch { online { repo.session.callSite("POST", "$PF/messages/$id", JSONObject().put("body", t.trim())) }.onSuccess { t = ""; note = it.str("note"); load() }.onFailure { note = friendly(it) }; busy = false } } }, enabled = !busy && t.isNotBlank()) { Icon(Icons.AutoMirrored.Outlined.Send, "Send", tint = if (t.isBlank()) Brand.Muted else Brand.Primary) }
        }
    }
}
