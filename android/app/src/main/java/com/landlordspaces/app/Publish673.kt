package com.landlordspaces.app

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** v3.30.35: real progress of a property that is being sent, from 1 to 100, counted in bytes. */
object Up673 {
    /** Bytes sent so far of each file that is on its way now. */
    val flying = ConcurrentHashMap<String, Long>()

    fun sizes(d: Draft): Pair<Long, Long> {
        var total = 0L; var sent = 0L
        val done = d.sentFiles()
        for (p in d.photos) {
            val n = maxOf(File(p).length(), 1L); total += n
            sent += if (p in done) n else minOf(flying[p] ?: 0L, n) * 95 / 100 // the last part is the server saving it
        }
        return sent to total
    }

    fun percent(d: Draft): Int = when {
        d.state == "sent" -> 100
        d.serverId == 0 -> if (d.state == "sending") 4 else 1
        d.note.startsWith("Publishing") -> 96
        d.photos.isEmpty() -> 90
        else -> { val (s, t) = sizes(d); (6 + 84 * s / maxOf(t, 1L)).toInt().coerceIn(6, 90) }
    }
}

/** Which of this draft's files the server already has. */
fun Draft.sentFiles(): Set<String> {
    val a = fields.optJSONArray("_sent") ?: return photos.take(uploaded).toSet()
    val out = HashSet<String>(); for (i in 0 until a.length()) out.add(a.optString(i)); return out
}

private fun mb(n: Long) = if (n >= 1048576) String.format(java.util.Locale.UK, "%.1f MB", n / 1048576.0) else "${maxOf(1L, n / 1024)} KB"

/** Everything the publishing screen shows, so it can be drawn (and tested) without a connection. */
class Board673(val percent: Int, val stage: Int, val title: String, val text: String, val files: String, val publish: Boolean, val end: String)

fun boardOf(d: Draft, publish: Boolean, online: Boolean): Board673 {
    val pub = d.fields.optString("_pub"); val done = d.photos.count { it in d.sentFiles() }
    val files = if (d.photos.isEmpty()) "" else "$done of ${d.photos.size}"
    return when {
        d.state == "sent" && !publish -> Board673(100, 4, "Saved", "Your property is in your account as a draft.", files, publish, "ok")
        d.state == "sent" && pub == "published" -> Board673(100, 4, "Your property is live", "It is on Landlordspaces now, and people can find it. A confirmation email is on its way.", files, publish, "live")
        d.state == "sent" && pub == "pending" -> Board673(100, 4, "Sent for a quick check", d.note, files, publish, "wait")
        (d.state == "sent" || d.state == "failed") && pub == "nin" -> Board673(if (d.state == "sent") 96 else 5, 3, "Verify your NIN to list more", d.note, files, publish, "nin") // v3.41.0
        d.state == "sent" || d.state == "failed" -> Board673(if (d.state == "sent") 96 else 5, 3, "Not published yet", d.note.ifBlank { "Something is missing." }, files, publish, "fix")
        d.state == "draft" -> Board673(Up673.percent(d), 1, "Stopped", "What was already sent is kept. You can continue at any time.", files, publish, "stop")
        !online && d.state == "queued" -> Board673(Up673.percent(d), if (d.serverId == 0) 0 else 1, if (publish) "Waiting for a connection" else "Waiting to save", "It continues by itself as soon as you are online, even if you leave this screen.", files, publish, "")
        else -> {
            val (s, t) = Up673.sizes(d)
            val stage = if (d.serverId == 0) 0 else if (d.note.startsWith("Publishing")) 3 else if (done < d.photos.size) 1 else 2
            Board673(Up673.percent(d), stage, if (publish) "Publishing your property" else "Saving your property",
                when (stage) { 0 -> "Saving the details…"; 1 -> "Uploading ${mb(s)} of ${mb(t)}"; 2 -> "Checking the property…"; else -> "Publishing…" }, files, publish, "")
        }
    }
}

@Composable
fun PublishBoard(b: Board673, onStop: () -> Unit, onContinue: () -> Unit, onFix: () -> Unit, onView: () -> Unit, onClose: () -> Unit) {
    val shown by animateFloatAsState(b.percent.toFloat(), tween(500), label = "percent")
    val good = b.end == "live" || b.end == "wait" || b.end == "ok"
    val ring = if (b.end == "fix" || b.end == "nin" || b.end == "stop") Brand.Warn else Brand.Primary; val track = Brand.MintSoft
    Column(Modifier.fillMaxSize().background(Brand.Bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Box(Modifier.size(156.dp).semantics { contentDescription = "${b.percent} percent" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val w = 12.dp.toPx(); val o = Offset(w / 2, w / 2); val s = Size(size.width - w, size.height - w)
                    drawArc(track, 0f, 360f, false, o, s, style = Stroke(w))
                    drawArc(ring, -90f, 3.6f * shown, false, o, s, style = Stroke(w, cap = StrokeCap.Round))
                }
                if (good) Icon(Icons.Filled.Check, null, tint = ring, modifier = Modifier.size(70.dp))
                else Text("${maxOf(1, shown.toInt())}%", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            }
            Spacer(Modifier.height(20.dp))
            Text(b.title, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, textAlign = TextAlign.Center)
            Text(b.text, fontSize = 15.sp, lineHeight = 22.sp, color = Brand.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            if (!good) {
                Spacer(Modifier.height(22.dp))
                val rows = listOf("Save the details", "Upload photos and videos", if (b.publish) "Check the property" else "Finish") + (if (b.publish) listOf("Publish") else emptyList())
                rows.forEachIndexed { i, t ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (i < b.stage) Box(Modifier.size(24.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                        else if (i == b.stage && b.end.isEmpty()) CircularProgressIndicator(Modifier.size(24.dp), color = Brand.Primary, strokeWidth = 3.dp)
                        else Canvas(Modifier.size(24.dp)) { drawCircle(if (i == b.stage) ring else track, size.minDimension / 2 - 2.dp.toPx(), style = Stroke(2.dp.toPx())) }
                        Text(t, Modifier.weight(1f).padding(start = 12.dp), color = if (i <= b.stage) Brand.Ink else Brand.Muted, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        if (i == 1) Text(b.files.ifEmpty { "None" }, color = Brand.Muted, fontSize = 13.5.sp)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (b.end) {
                "live" -> { PrimaryButton("View my property", onView, Modifier.fillMaxWidth()); OutlineButton("Done", onClose, Modifier.fillMaxWidth()) }
                "wait", "ok" -> PrimaryButton("Done", onClose, Modifier.fillMaxWidth())
                "nin" -> { PrimaryButton("Verify with NIN", onFix, Modifier.fillMaxWidth()); OutlineButton("Keep as draft", onClose, Modifier.fillMaxWidth()) }
                "fix" -> { PrimaryButton("Fix it", onFix, Modifier.fillMaxWidth()); OutlineButton("Keep as draft", onClose, Modifier.fillMaxWidth()) }
                "stop" -> { PrimaryButton("Continue", onContinue, Modifier.fillMaxWidth()); OutlineButton("Keep as draft", onClose, Modifier.fillMaxWidth()) }
                else -> { OutlineButton("Hide and keep uploading", onClose, Modifier.fillMaxWidth()); TextButton(onStop, Modifier.fillMaxWidth()) { Text("Stop and keep as draft", color = Brand.Muted) } }
            }
        }
    }
}

/** Shown after "Publish now": follows the draft until it is live. Leaving the screen does not stop the upload. */
@Composable
fun PublishScreen(session: Session, id: String, publish: Boolean, onEdit: () -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var d by remember(id) { mutableStateOf(Drafts.get(ctx, id)) }
    var online by remember { mutableStateOf(true) }
    var run by remember { mutableStateOf(0) }
    LaunchedEffect(id, run) {
        UploadWorker.start(ctx)
        while (true) {
            withContext(Dispatchers.IO) { try { Drafts.sync(ctx, session) } catch (e: Exception) { } }
            val s = Drafts.get(ctx, id)?.state
            if (s != "queued" && s != "sending") break
            online = false; delay(6000) // no connection: tried again by itself
        }
    }
    LaunchedEffect(id) { while (true) { val now = withContext(Dispatchers.IO) { Drafts.get(ctx, id) }; d = now; if (now?.state == "sending") online = true; delay(350) } }
    val cur = d
    if (cur == null) { LaunchedEffect(id) { onClose() }; return }
    BackHandler { onClose() }
    StatusBar(darkBackground = false)
    PublishBoard(boardOf(cur, publish, online),
        onStop = { Drafts.stop(ctx, id) },
        onContinue = { Drafts.resume(ctx, id); run += 1 },
        onFix = { if (cur.fields.optString("_pub") == "nin") { onClose(); Nav621.open(IdNinRoute) } else if (cur.serverId > 0) { onClose(); Nav621.open(PropertyFormRoute(cur.serverId)) } else onEdit() },
        onView = { val slug = cur.fields.optString("_slug"); onClose(); if (slug.isNotEmpty()) Nav621.open(ListingScreen(slug)) },
        onClose = onClose)
}
