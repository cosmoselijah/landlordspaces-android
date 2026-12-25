package com.landlordspaces.app

// v3.30.11 (website phase 648): every account page that has no screen of its own opens natively here. The server describes the page
// (title, text, cards, rows, figures, forms, buttons) and this file draws it with the app's own parts; a form goes back to the same
// website address with the same checks, so permissions, step-up codes and messages stay the website's. Only the floor plan drawing
// editor and a payment provider's own checkout still open as a page.

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class PageRoute(val title: String, val path: String) : Screen

private class PkFile(val file: File, val mime: String, val name: String)

private fun utc(p: String) = SimpleDateFormat(p, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }

/** Times the website prints in universal time are shown in the phone's own time. */
private val UTC_TIME = Regex("(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2})(:\\d{2})? UTC")
private fun localTimes(s: String): String = if (!s.contains(" UTC")) s else UTC_TIME.replace(s) { m ->
    runCatching { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(utc("yyyy-MM-dd HH:mm").parse(m.groupValues[1])!!) }.getOrDefault(m.value)
}

/** A picked file is copied into the app's own cache, so it is still there when the form is sent. */
private fun copyIn(ctx: Context, u: Uri): PkFile? = runCatching {
    var name = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
    name = name.replace(Regex("[^A-Za-z0-9._ -]"), "_").takeLast(80)
    val dir = File(ctx.cacheDir, "page/" + UUID.randomUUID().toString().take(8)).apply { mkdirs() }
    val f = File(dir, name)
    ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
    PkFile(f, ctx.contentResolver.getType(u) ?: "application/octet-stream", name)
}.getOrNull()

/** Opens a file kept behind the member's sign-in (a statement, a contract): downloaded here, then shown in the phone's viewer. */
private suspend fun openSiteFile(ctx: Context, session: Session, path: String): String = withContext(Dispatchers.IO) {
    try {
        val c = URL(SITE + path).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 60000; c.instanceFollowRedirects = false
        c.setRequestProperty("User-Agent", "LandlordspacesApp/" + BuildConfig.VERSION_NAME)
        c.setRequestProperty("Authorization", "Bearer " + session.freshAccess())
        try {
            if (c.responseCode !in 200..299) return@withContext httpWhy(c.responseCode, "The file could not be opened. Please try again.")
            val mime = (c.contentType ?: "application/octet-stream").substringBefore(";").trim()
            val given = Regex("filename=\"?([^\";]+)").find(c.getHeaderField("Content-Disposition") ?: "")?.groupValues?.get(1)
            val name = (given ?: path.substringBefore("?").substringAfterLast("/")).replace(Regex("[^A-Za-z0-9._ -]"), "_").ifEmpty { "file" }
            val f = File(ctx.cacheDir, name); c.inputStream.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
            val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            withContext(Dispatchers.Main) {
                runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(u, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open file").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    .fold({ "" }, { "No app on this phone can open this file." })
            }
        } finally { c.disconnect() }
    } catch (e: Exception) { friendly(e) }
}

/** @param route opens the app's own screen for an address and answers true, or answers false when there is none
 *  @param web opens an address as a page (only for what cannot be native) */
@Composable
fun PageScreen(repo: Repo, title0: String, path0: String, onBack: () -> Unit, onDone: () -> Unit, route: (String) -> Boolean, open: (String, String) -> Unit, web: (String, String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var path by remember { mutableStateOf(path0) }
    var page by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sending by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    val vals = remember { mutableStateMapOf<String, String>() }
    val ticks = remember { mutableStateMapOf<String, Boolean>() }
    val files = remember { mutableStateMapOf<String, List<PkFile>>() }
    var ask by remember { mutableStateOf<JSONObject?>(null) }

    fun key(f: JSONObject) = f.str("form") + "|" + f.str("name")
    fun show(p: JSONObject) {
        vals.clear(); ticks.clear(); files.clear()
        fun seed(a: JSONArray?) { a.objects().forEach { b ->
            if (b.has("items")) seed(b.optJSONArray("items"))
            if (b.str("t") == "field") when (b.str("kind")) {
                "radio" -> if (b.optBoolean("on")) vals[key(b)] = b.str("value")
                "check" -> ticks[key(b) + "|" + b.str("value")] = b.optBoolean("on")
                "file" -> {}
                else -> if (vals[key(b)] == null) vals[key(b)] = b.str("value")
            } } }
        seed(p.optJSONArray("blocks")); page = p
    }
    LaunchedEffect(path, tick) {
        busy = true; error = ""
        online { repo.session.fresh("GET", "/page?path=" + Uri.encode(path)) }.onSuccess { r ->
            busy = false
            if (!r.optBoolean("supported")) {
                val ext = r.str("external")
                when {
                    ext.isNotEmpty() -> { openTab(ctx, ext); onDone() }
                    r.optBoolean("file") -> { note = openSiteFile(ctx, repo.session, r.str("path").ifEmpty { path }); noteBad = note.isNotEmpty(); if (page == null) onDone() }
                    else -> { onDone(); web(title0, r.str("path").ifEmpty { path }) }
                }
                return@onSuccess
            }
            val at = r.str("path")
            if (r.optBoolean("moved") && at != path) { if (route(at)) { onDone(); return@onSuccess } }
            r.optJSONObject("flash")?.let { note = it.str("text"); noteBad = it.str("type") == "error" }
            if (r.optInt("status", 200) == 404) { page = null; error = "This page is not available." } else show(r)
        }.onFailure { busy = false; if (it is ApiError && it.status == 401 && Guest.ask != null) { onDone(); Guest.path = path; Guest.ask?.invoke(); return@onFailure }; error = if (it is ApiError && it.status == 404) "This screen needs the latest website update. Please try again later." else friendly(it) }
    }

    fun follow(url: String, label: String) {
        when {
            url.startsWith("tel:") -> dial(ctx, url)
            url.startsWith("sms:") -> runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + url.removePrefix("sms:")))) }
            url.startsWith("http") -> openTab(ctx, url)
            url.substringBefore("?").substringBefore("#") == path.substringBefore("?") && url.contains("?") -> path = url   // a filter or another page of the same list
            url.startsWith("/private-file") || Regex("\\.(pdf|csv|xlsx|docx|ics)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url) -> scope.launch { note = openSiteFile(ctx, repo.session, url); noteBad = true }
            else -> open(label, url)
        }
    }

    fun send(b: JSONObject) {
        val p = page ?: return
        val f = p.optJSONObject("forms")?.optJSONObject(b.str("form")) ?: return
        val out = ArrayList<Pair<String, String>>(); val up = ArrayList<Triple<String, File, String>>(); var missing = ""
        val scheduled = vals[b.str("form") + "|mode"]
        val groups = HashMap<String, Boolean>()
        fun walk(a: JSONArray?) { a.objects().forEach { x ->
            if (x.has("items")) walk(x.optJSONArray("items"))
            if (x.str("t") != "field" || x.str("form") != b.str("form")) return@forEach
            val k = key(x); val n = x.str("name"); val need = x.optBoolean("required")
            when (x.str("kind")) {
                "radio" -> { if (vals[k] == x.str("value")) out.add(n to x.str("value")); if (need) groups[k] = vals[k] != null; if (need && vals[k] == null && missing.isEmpty()) missing = "Choose one of the options first." }
                "check" -> { val on = ticks[k + "|" + x.str("value")] == true; if (on) out.add(n to x.str("value")); if (need && !on && missing.isEmpty()) missing = "Please tick: " + x.str("label") }
                "file" -> { val l = files[k].orEmpty(); l.forEach { up.add(Triple(n, it.file, it.mime)) }; if (need && l.isEmpty() && missing.isEmpty()) missing = "Add: " + x.str("label") }
                else -> {
                    var v = vals[k].orEmpty()
                    if (n == "start_at" && scheduled != null && scheduled != "scheduled") return@forEach
                    if (n == "start_at" && scheduled == "scheduled" && v.isEmpty() && missing.isEmpty()) missing = "Choose the date and time."
                    if (need && v.isBlank() && missing.isEmpty()) missing = "Fill in: " + x.str("label")
                    if (x.optBoolean("utc") && v.isNotEmpty()) v = runCatching { utc("yyyy-MM-dd'T'HH:mm:ss.000'Z'").format(SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).parse(v)!!) }.getOrDefault("")
                    out.add(n to v)
                }
            } } }
        walk(p.optJSONArray("blocks"))
        if (missing.isNotEmpty() && f.str("method") == "post") { note = missing; noteBad = true; return }
        f.optJSONArray("hidden").objects().forEach { h -> val n = h.str("name"); out.add(n to (if (n == "tz" && f.optBoolean("tz")) TimeZone.getDefault().id else vals[b.str("form") + "|#" + n] ?: h.str("value"))) }
        if (b.str("name").isNotEmpty()) out.add(b.str("name") to b.str("value"))
        val action = b.str("action").ifEmpty { f.str("action") }
        if (f.str("method") != "post") {
            val q = out.filter { it.second.isNotEmpty() }.joinToString("&") { Uri.encode(it.first) + "=" + Uri.encode(it.second) }
            path = action.substringBefore("?").substringBefore("#") + (if (q.isEmpty()) "" else "?$q"); if (q.isEmpty()) tick += 1
            return
        }
        sending = b.str("form") + b.str("label"); note = ""
        scope.launch {
            val to = "/page/act?to=" + Uri.encode(action)
            online {
                if (f.optBoolean("multipart")) repo.session.siteForm("/api/mobile/v1$to", out, up)
                else {
                    val o = JSONObject(); out.groupBy({ it.first }, { it.second }).forEach { (k, v) -> o.put(k, if (v.size == 1) v[0] else JSONArray(v)) }
                    repo.session.fresh("POST", to, JSONObject().put("fields", o))
                }
            }.onSuccess { r ->
                sending = ""; val done = r.optBoolean("done"); val next = r.str("next").substringBefore("#"); val inner = r.optJSONObject("page")
                note = r.str("message"); noteBad = !done; Refresh6.tick += 1
                when {
                    r.str("external").isNotEmpty() -> openTab(ctx, r.str("external"))   // the payment provider's own secure page
                    inner != null && inner.optBoolean("supported") -> show(inner)
                    !done -> {}                                                          // everything typed stays as it is
                    next.isEmpty() || next == path -> tick += 1
                    path.startsWith("/complete-registration") -> onDone()
                    else -> { if (note.isNotEmpty()) android.widget.Toast.makeText(ctx, note, android.widget.Toast.LENGTH_LONG).show(); if (route(next)) onDone() else { path = next } }
                }
            }.onFailure { sending = ""; note = friendly(it); noteBad = true }
        }
    }
    fun press(b: JSONObject) { if (sending.isEmpty()) { if (b.str("confirm").isNotEmpty()) ask = b else send(b) } }

    ScreenTemplate(page?.str("title").orEmpty().ifEmpty { title0 }, onBack, busy && page != null, { tick += 1 }) {
        if (note.isNotEmpty()) NoticeBar(localTimes(note), noteBad) { note = "" }
        val p = page
        if (p == null && error.isEmpty()) Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
        if (error.isNotEmpty()) StateLine(error, true) { tick += 1 }
        if (p != null) {
            PkBlocks(PkUi(ctx, vals, ticks, files, p.optJSONObject("forms") ?: JSONObject(), sending, ::key, ::press, ::follow), p.optJSONArray("blocks").objects(), 0)
            if (p.optJSONArray("blocks").objects().isEmpty()) StateLine("Nothing here yet.")
        }
    }
    ask?.let { b -> AlertDialog(onDismissRequest = { ask = null }, title = { Text(b.str("label")) }, text = { Text(b.str("confirm")) },
        confirmButton = { TextButton({ ask = null; send(b) }) { Text("Yes, continue", color = if (b.optBoolean("danger")) Brand.Danger else Brand.Primary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ ask = null }) { Text("Not now", color = Brand.Muted) } }) }
}

private class PkUi(
    val ctx: Context, val vals: MutableMap<String, String>, val ticks: MutableMap<String, Boolean>, val files: MutableMap<String, List<PkFile>>, val forms: JSONObject,
    val sending: String, val key: (JSONObject) -> String, val press: (JSONObject) -> Unit, val follow: (String, String) -> Unit,
)

/** Draws a list of parts; neighbours that belong together (figures, options of one question) are drawn as one group. */
@Composable
private fun PkBlocks(ui: PkUi, blocks: List<JSONObject>, depth: Int) {
    var i = 0
    while (i < blocks.size) {
        val b = blocks[i]; val t = b.str("t")
        if (t == "kv") {
            var j = i; while (j < blocks.size && blocks[j].str("t") == "kv") j++
            PkFigures(blocks.subList(i, j), depth); i = j; continue
        }
        if (t == "field" && b.str("kind") == "radio") {
            var j = i; while (j < blocks.size && blocks[j].str("t") == "field" && blocks[j].str("kind") == "radio" && ui.key(blocks[j]) == ui.key(b)) j++
            PkOptions(ui, blocks.subList(i, j)); i = j; continue
        }
        when (t) {
            "heading" -> Text(localTimes(b.str("text")), fontWeight = FontWeight.ExtraBold, fontSize = if (b.optInt("level", 2) <= 2) 17.sp else 15.sp, color = Brand.Ink, modifier = Modifier.padding(top = if (depth == 0) 6.dp else 0.dp))
            "text" -> Text(localTimes(b.str("text")), fontSize = if (b.optBoolean("small")) 12.sp else 14.sp, lineHeight = 20.sp, fontWeight = if (b.optBoolean("bold")) FontWeight.Bold else FontWeight.Normal, color = if (b.optBoolean("bold")) Brand.Ink else Brand.Muted)
            "bullet" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val st = b.str("state")
                if (st == "done") Icon(Icons.Outlined.CheckCircle, "Done", Modifier.size(18.dp), tint = Brand.Primary)
                else Box(Modifier.padding(top = 7.dp, start = 6.dp, end = 5.dp).size(7.dp).clip(CircleShape).background(if (st == "now") Color(0xFFD9A521) else Brand.Primary.copy(alpha = 0.45f)))
                Text(localTimes(b.str("text")), fontSize = 14.sp, lineHeight = 20.sp, color = Brand.Ink, fontWeight = if (st == "now") FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
            }
            "notice" -> Text(localTimes(b.str("text")), fontSize = 13.5.sp, lineHeight = 19.sp, color = if (b.optBoolean("bad")) Color(0xFF92400E) else Brand.PrimaryDark,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (b.optBoolean("bad")) Color(0xFFFEF3C7) else Brand.MintSoft).padding(12.dp))
            "progress" -> LinearProgressIndicator({ b.optInt("pct") / 100f }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(9.dp)), color = Brand.Primary, trackColor = Brand.Line)
            "image" -> AsyncImage(img(b.str("src")), b.str("alt").ifEmpty { null }, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Bg), contentScale = ContentScale.Crop)
            "row" -> PkRow(ui, b, depth)
            "button" -> if (b.optBoolean("primary")) PrimaryButton(b.str("label"), { ui.follow(b.str("url"), b.str("label")) }, Modifier.fillMaxWidth()) else OutlineButton(b.str("label"), { ui.follow(b.str("url"), b.str("label")) }, Modifier.fillMaxWidth())
            "submit" -> {
                val mine = ui.sending == b.str("form") + b.str("label")
                val f = ui.forms.optJSONObject(b.str("form"))
                if (f?.optBoolean("geo") == true) PkPlace(ui, b.str("form"))
                if (b.optBoolean("danger")) TextButton({ ui.press(b) }, enabled = ui.sending.isEmpty()) { Text(b.str("label"), color = Brand.Danger, fontWeight = FontWeight.Bold) }
                else if (b.optBoolean("primary")) PrimaryButton(b.str("label"), { ui.press(b) }, Modifier.fillMaxWidth(), enabled = ui.sending.isEmpty() || mine, loading = mine)
                else OutlineButton(b.str("label"), { ui.press(b) }, Modifier.fillMaxWidth())
            }
            "field" -> PkField(ui, b)
            "card" -> if (depth == 0) Card621 { PkBlocks(ui, b.optJSONArray("items").objects(), 1) }
                else Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PkBlocks(ui, b.optJSONArray("items").objects(), depth + 1) }
        }
        i++
    }
}

@Composable
private fun PkFigures(list: List<JSONObject>, depth: Int) {
    val figures = list.size > 1 && list.all { it.str("v").length <= 14 && it.str("k").length <= 26 }
    if (figures) list.chunked(2).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            row.forEach { x ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (depth == 0) Color.White else Brand.Bg).border(1.dp, Brand.Line, RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(x.str("v"), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(x.str("k"), fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (x.str("sub").isNotEmpty()) Text(x.str("sub"), fontSize = 11.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    } else list.forEach { x ->
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(localTimes(x.str("k")), fontSize = 13.5.sp, color = Brand.Muted, modifier = Modifier.weight(1f))
            Text(localTimes(x.str("v")), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
        }
    }
}

@Composable
private fun PkRow(ui: PkUi, b: JSONObject, depth: Int) {
    val m = if (depth == 0) Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)) else Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg)
    Row(m.clickable { ui.follow(b.str("url"), b.str("title")) }.heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (b.str("img").isNotEmpty()) AsyncImage(img(b.str("img")), null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(Brand.Bg), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(localTimes(b.str("title").removePrefix("← ").removeSuffix(" →")), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (b.str("sub").isNotEmpty()) Text(localTimes(b.str("sub")), fontSize = 12.5.sp, color = Brand.Muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Brand.Muted)
    }
}

@Composable
private fun PkOptions(ui: PkUi, list: List<JSONObject>) {
    val k = ui.key(list[0])
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        list.forEach { o ->
            val on = ui.vals[k] == o.str("value")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) Brand.MintSoft else Color.White).border(1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(12.dp)).clickable { ui.vals[k] = o.str("value") }.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                RadioButton(on, { ui.vals[k] = o.str("value") }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Primary))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) { Text(o.str("label"), fontSize = 14.sp, color = Brand.Ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal); if (o.str("sub").isNotEmpty()) Text(o.str("sub"), fontSize = 12.sp, color = Brand.Muted) }
            }
        }
    }
}

/** "Use my current location" for a form that takes a position. Only this tap reads it. */
@Composable
private fun PkPlace(ui: PkUi, form: String) {
    var msg by remember { mutableStateOf("") }
    fun go() { msg = "Finding you…"; locate(ui.ctx) { f -> val p = f.point; if (p == null) msg = f.error.ifEmpty { "We could not get your location." } else { ui.vals["$form|#lat"] = String.format(Locale.US, "%.5f", p.first); ui.vals["$form|#lng"] = String.format(Locale.US, "%.5f", p.second); msg = "Location added" } } }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.any { it }) go() else msg = "Location is off for this app." }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton({ if (LocationSync.granted(ui.ctx)) go() else perm.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.MyLocation, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("I am at the property") }
        Text(msg, fontSize = 12.sp, color = Brand.Muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PkField(ui: PkUi, f: JSONObject) {
    val k = ui.key(f); val kind = f.str("kind"); val v = ui.vals[k].orEmpty()
    if (f.str("name") == "start_at") { val m = ui.vals[f.str("form") + "|mode"]; if (m != null && m != "scheduled") return }
    if (kind == "check") {
        val ck = k + "|" + f.str("value"); val on = ui.ticks[ck] == true
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { ui.ticks[ck] = !on }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(on, { ui.ticks[ck] = it }, colors = CheckboxDefaults.colors(checkedColor = Brand.Primary))
            Column(Modifier.weight(1f).padding(vertical = 6.dp)) { Text(f.str("label"), fontSize = 14.sp, color = Brand.Ink); if (f.str("sub").isNotEmpty()) Text(f.str("sub"), fontSize = 12.sp, color = Brand.Muted) }
        }
        return
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (f.str("label").isNotEmpty()) Text(f.str("label") + (if (f.optBoolean("required")) " *" else ""), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink)
        when (kind) {
            "select" -> {
                var openList by remember(k) { mutableStateOf(false) }; var find by remember(k) { mutableStateOf("") }
                val opts = f.optJSONArray("options").objects()
                PkPick(opts.firstOrNull { it.str("v") == v }?.str("l").orEmpty().ifEmpty { "Choose" }, Icons.Outlined.ExpandMore) { openList = true }
                if (openList) ModalBottomSheet({ openList = false }, containerColor = Color.White) {
                    Column(Modifier.padding(horizontal = 16.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(f.str("label").ifEmpty { "Choose" }, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
                        if (opts.size > 10) LsField(find, { find = it }, "Search")
                        LazyColumn(Modifier.heightIn(max = 420.dp)) { items(opts.filter { find.isBlank() || it.str("l").contains(find.trim(), true) }) { o ->
                            val on = o.str("v") == v
                            Text(o.str("l"), fontSize = 15.sp, color = if (on) Brand.Primary else Brand.Ink, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { ui.vals[k] = o.str("v"); openList = false }.padding(horizontal = 8.dp, vertical = 14.dp)) } }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
            "date", "datetime", "month" -> {
                var day by remember(k) { mutableStateOf(false) }; var hour by remember(k) { mutableStateOf(false) }
                val shown = runCatching { when (kind) { "datetime" -> SimpleDateFormat("EEE d MMM yyyy, HH:mm", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).parse(v)!!); "month" -> SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM", Locale.US).parse(v)!!); else -> SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault()).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(v)!!) } }.getOrDefault("Choose")
                PkPick(shown, Icons.Outlined.CalendarMonth) { day = true }
                if (day) {
                    val st = rememberDatePickerState(initialSelectedDateMillis = runCatching { utc("yyyy-MM-dd").parse(v.take(10))!!.time }.getOrNull())
                    DatePickerDialog({ day = false }, confirmButton = { TextButton({ day = false; st.selectedDateMillis?.let { ms -> val d = utc("yyyy-MM-dd").format(Date(ms)); if (kind == "datetime") { ui.vals[k] = d + "T" + (if (v.length >= 16) v.substring(11, 16) else "10:00"); hour = true } else ui.vals[k] = if (kind == "month") d.take(7) else d } }) { Text("OK", color = Brand.Primary) } },
                        dismissButton = { TextButton({ day = false }) { Text("Cancel", color = Brand.Muted) } }) { DatePicker(st) }
                }
                if (hour) PkTime(ui.vals[k].orEmpty().drop(11), { hour = false }) { t -> ui.vals[k] = ui.vals[k].orEmpty().take(11) + t; hour = false }
            }
            "time" -> { var hour by remember(k) { mutableStateOf(false) }; PkPick(v.ifEmpty { "Choose" }, Icons.Outlined.CalendarMonth) { hour = true }; if (hour) PkTime(v, { hour = false }) { t -> ui.vals[k] = t; hour = false } }
            "file" -> {
                val scope = rememberCoroutineScope(); val have = ui.files[k].orEmpty(); val many = f.optBoolean("multiple"); val pictures = f.str("accept").contains("image") && !f.str("accept").contains("pdf") && !f.str("accept").contains("video")
                fun add(us: List<Uri>) { scope.launch { val l = withContext(Dispatchers.IO) { us.mapNotNull { copyIn(ui.ctx, it) } }; ui.files[k] = if (many) ui.files[k].orEmpty() + l else l.take(1) } }
                val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { us -> if (us.isNotEmpty()) add(us) }
                OutlinedButton({ pick.launch(if (pictures) "image/*" else if (f.str("accept").startsWith("video")) "video/*" else "*/*") }, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.AttachFile, null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text(if (pictures) "Add photos" else "Add a file") }
                have.forEach { x -> Row(verticalAlignment = Alignment.CenterVertically) { Text(x.name, fontSize = 13.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Icon(Icons.Outlined.Close, "Remove " + x.name, Modifier.size(36.dp).clip(CircleShape).clickable { ui.files[k] = ui.files[k].orEmpty() - x }.padding(8.dp), tint = Brand.Muted) } }
            }
            else -> {
                val area = kind == "textarea"; val max = f.optInt("max").let { if (it > 0) it else 6000 }
                LsField(v, { ui.vals[k] = it.take(max) }, f.str("hint"), singleLine = !area, minLines = if (area) 3 else 1, password = kind == "password",
                    keyboard = KeyboardOptions(keyboardType = when { kind == "number" || f.optBoolean("digits") -> KeyboardType.Decimal; kind == "tel" -> KeyboardType.Phone; kind == "email" -> KeyboardType.Email; kind == "url" -> KeyboardType.Uri; kind == "password" -> KeyboardType.Password; else -> KeyboardType.Text }))
            }
        }
    }
}

@Composable
private fun PkPick(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(14.dp)).clickable { onClick() }.heightIn(min = 54.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 15.sp, color = if (text == "Choose") Brand.Muted else Brand.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(icon, null, tint = Brand.Muted)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PkTime(v: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val now = remember { Calendar.getInstance() }
    val st = rememberTimePickerState(v.take(2).toIntOrNull() ?: now.get(Calendar.HOUR_OF_DAY), v.drop(3).take(2).toIntOrNull() ?: 0, true)
    AlertDialog(onDismissRequest = onClose, title = { Text("Time") }, text = { TimePicker(st) },
        confirmButton = { TextButton({ onPick(String.format(Locale.US, "%02d:%02d", st.hour, st.minute)) }) { Text("OK", color = Brand.Primary) } }, dismissButton = { TextButton(onClose) { Text("Cancel", color = Brand.Muted) } })
}
