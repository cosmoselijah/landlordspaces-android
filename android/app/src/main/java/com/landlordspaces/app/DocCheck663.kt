package com.landlordspaces.app

// v3.30.24 (phase 663): the document check. One screen for every Landlordspaces document: type its number, scan its QR code, or choose a
// photo or PDF. Pictures and PDFs are read on this phone and never sent; only the text of the code goes to the website, which answers
// from the live record. The app never decides by itself that a document is genuine.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** text: what was scanned or the address that was opened; scan: open the camera straight away. */
data class DocCheckRoute(val text: String = "", val scan: Boolean = false) : Screen

private val DOC_LINK = Regex("^/(verify(/(txn|statement|savings|legal|agreement|tm)(/[^/]+)?)?|verify-receipt(/[^/]+)?|verify-certificate(/[^/]+)?|partnership/verify/[^/]+)$")

/** A website address that checks a document opens this screen; any other address gives null. */
fun docRoute(url: String): DocCheckRoute? {
    val p = url.substringBefore("#").let { if (it.startsWith(SITE)) it.removePrefix(SITE) else it }; val path = p.substringBefore("?").trimEnd('/')
    if (!DOC_LINK.matches(path)) return null
    val bare = path in listOf("/verify", "/verify/legal", "/verify/agreement", "/verify-receipt", "/verify-certificate")
    return DocCheckRoute(if (bare && !Regex("[?&]q=[^&]").containsMatchIn(p)) "" else SITE + p)
}

// ---------------------------------------------------------------- reading the code on the phone
private fun decode(b: Bitmap): String = try {
    val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
    QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.CHARACTER_SET to "UTF-8")).text ?: ""
} catch (e: Exception) { "" }

/** The whole picture at a few sizes, then its quarters: a code printed on a page is small. */
fun findQr(b: Bitmap): String {
    val long = maxOf(b.width, b.height)
    for (max in listOf(1000, 1700, 2400)) {
        val k = minOf(1f, max.toFloat() / long); val s = if (k == 1f) b else Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true)
        val t = decode(s); if (s !== b) s.recycle(); if (t.isNotEmpty()) return t; if (k == 1f) break
    }
    if (b.width < 200 || b.height < 200) return ""
    for (x in 0..2) for (y in 0..2) { val c = Bitmap.createBitmap(b, x * b.width / 4, y * b.height / 4, b.width / 2, b.height / 2); val t = decode(c); if (c !== b) c.recycle(); if (t.isNotEmpty()) return t }
    return ""
}

/** The text of the QR code in a chosen photo or PDF, "" when there is none. */
private fun qrInFile(ctx: Context, u: Uri): String {
    val f = File.createTempFile("doc663", null, ctx.cacheDir)
    try {
        ctx.contentResolver.openInputStream(u)!!.use { i -> f.outputStream().use { o -> val buf = ByteArray(65536); var n = 0L; while (true) { val r = i.read(buf); if (r < 0) break; n += r; if (n > 30L * 1048576) throw IllegalStateException("big"); o.write(buf, 0, r) } } }
        val pdf = f.inputStream().use { val h = ByteArray(5); it.read(h); String(h, Charsets.ISO_8859_1) == "%PDF-" }
        if (!pdf) {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); if (o.outWidth <= 0) throw IllegalStateException("read")
            var s = 1; while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 2400) s *= 2
            val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = s; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: throw IllegalStateException("read")
            return try { findQr(b) } finally { b.recycle() }
        }
        android.os.ParcelFileDescriptor.open(f, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { fd -> android.graphics.pdf.PdfRenderer(fd).use { r ->
            for (i in (0 until r.pageCount).sortedBy { minOf(it, r.pageCount - 1 - it) }.take(12)) r.openPage(i).use { p ->
                val k = minOf(3f, 2200f / maxOf(p.width, p.height)); val b = Bitmap.createBitmap((p.width * k).toInt(), (p.height * k).toInt(), Bitmap.Config.ARGB_8888); b.eraseColor(android.graphics.Color.WHITE)
                p.render(b, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY); val t = findQr(b); b.recycle(); if (t.isNotEmpty()) return t
            }
        } }
        return ""
    } finally { f.delete() }
}

/** Google's scanner window: no camera permission is needed. */
fun scanQr(ctx: Context, onFail: (String) -> Unit, onText: (String) -> Unit) {
    try {
        val o = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, o).startScan().addOnSuccessListener { b -> b.rawValue?.let(onText) }
            .addOnFailureListener { onFail("The scanner could not start on this phone. Choose a photo or PDF, or type the number.") }
    } catch (e: Exception) { onFail("The scanner is not available on this phone. Choose a photo or PDF, or type the number.") }
}

// ---------------------------------------------------------------- the mark
private fun path(d: String): Path = PathParser().parsePathString(d).toPath()
private class SealPaths {
    val corners = path("M10 26V16a6 6 0 0 1 6 -6h10M70 10h10a6 6 0 0 1 6 6v10M86 70v10a6 6 0 0 1 -6 6H70M26 86H16a6 6 0 0 1 -6 -6V70"); val page = path("M30 18h24l14 14v42a4 4 0 0 1 -4 4H30a4 4 0 0 1 -4 -4V22a4 4 0 0 1 4 -4z"); val fold = path("M54 18v10a4 4 0 0 0 4 4h10z")
    val lines = path("M34 40h26M34 48h20M34 56h12"); val seal = path("M64 50l4.3 3.1 5.3 -0.1 1.6 5 4.3 3.1 -1.7 5 1.7 5 -4.3 3.1 -1.6 5 -5.3 -0.1 -4.3 3.1 -4.3 -3.1 -5.3 0.1 -1.6 -5 -4.3 -3.1 1.7 -5 -1.7 -5 4.3 -3.1 1.6 -5 5.3 0.1z"); val tick = path("M57 66.5l5 5 9.5 -10")
}

/** A page inside scan corners with a gold seal: the same mark as the website's. */
@Composable
fun DocSealMark(size: Dp, modifier: Modifier = Modifier, live: Boolean = false) {
    val p = remember { SealPaths() }
    val y = if (live) rememberInfiniteTransition(label = "scan").animateFloat(20f, 72f, infiniteRepeatable(tween(1700), RepeatMode.Reverse), label = "line").value else 44f
    Canvas(modifier.size(size)) {
        val k = this.size.minDimension / 96f
        scale(k, k, Offset.Zero) {
            drawPath(p.corners, Brand.Mint, style = Stroke(4f, cap = StrokeCap.Round)); drawPath(p.page, Color.White); drawRect(Color(0x7014B8A6), Offset(27f, y), Size(40f, 4.5f)); drawPath(p.fold, Color(0xFFC9E6E1)); drawPath(p.lines, Color(0x730F766E), style = Stroke(3.4f, cap = StrokeCap.Round))
            drawPath(p.seal, Brush.linearGradient(listOf(Color(0xFFFDE68A), Color(0xFFF59E0B)), Offset(50f, 50f), Offset(78f, 82f))); drawPath(p.seal, Brand.Deep, style = Stroke(2.4f, join = StrokeJoin.Round)); drawPath(p.tick, Brand.Deep, style = Stroke(4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private val Band = Brush.linearGradient(listOf(Color(0xFF12867C), Color(0xFF0B5953), Color(0xFF08403C)))

/** The home page card. Tapping it opens the check; the round button opens the scanner at once. */
@Composable
fun DocCheckCard(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Band).border(1.5.dp, Color(0xFFF5B83D), RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClickLabel = "Verify a document") { Nav621.open(DocCheckRoute()) }.padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DocSealMark(54.dp)
        Column(Modifier.weight(1f)) {
            Text("Verify a document", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.5.sp)
            Text("Is that Landlordspaces paper genuine? Check before you pay.", color = Color(0xFFD3EBE7), fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        Column(Modifier.clip(RoundedCornerShape(15.dp)).background(Brand.Gold).clickable(role = Role.Button, onClickLabel = "Scan the QR code") { Nav621.open(DocCheckRoute(scan = true)) }.padding(horizontal = 13.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Outlined.QrCodeScanner, null, Modifier.size(24.dp), tint = Color(0xFF1F1300)); Text("Scan", color = Color(0xFF1F1300), fontWeight = FontWeight.ExtraBold, fontSize = 12.sp)
        }
    }
}

// ---------------------------------------------------------------- the screen
@Composable
fun DocCheckScreen(repo: Repo, r: DocCheckRoute, onBack: () -> Unit, preset: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }; var code by rememberSaveable { mutableStateOf("") }; var kept by rememberSaveable { mutableStateOf(preset?.toString() ?: "") }
    var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var started by rememberSaveable { mutableStateOf(false) }
    val res = remember(kept) { if (kept.isEmpty()) null else JSONObject(kept) }
    fun say(t: String, b: Boolean = false) { note = t; bad = b }
    fun check(t: String, c: String = "") {
        val v = t.trim(); if (v.isEmpty()) { say("Type the number or code printed on the document.", true); return }
        if (busy) return; busy = true; focus.clearFocus(); say("")
        scope.launch {
            online { repo.session.open("GET", "/verify/document?q=" + URLEncoder.encode(v.take(400), "UTF-8") + "&c=" + URLEncoder.encode(c.trim(), "UTF-8")) }
                .onSuccess { j -> val o = j.optJSONObject("result"); kept = o?.toString() ?: ""; if (o != null && o.str("state") == "need_code") { if (o.str("number").isNotEmpty()) text = o.str("number"); if (o.str("code").isNotEmpty()) { code = o.str("code"); text = "" } } }
                .onFailure { e -> kept = ""; say(if (e is ApiError && e.status == 404) "The document check needs the latest website update. Please try again later." else friendly(e), true) }
            busy = false
        }
    }
    fun scan() { say(""); scanQr(ctx, { say(it, true) }) { check(it) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) { say("Looking for the QR code…"); scope.launch {
            val q = withContext(Dispatchers.IO) { runCatching { qrInFile(ctx, u) } }
            q.onSuccess { t -> if (t.isNotEmpty()) check(t) else say("No QR code was found in this file. Type the number printed on the document.", true) }
                .onFailure { e -> say(if (e.message == "big") "This file is too large. Use one below 30 MB, or type the number." else "This file could not be read. If it is locked with a password, type the number printed on the document.", true) }
        } }
    }
    LaunchedEffect(Unit) { if (!started && preset == null) { started = true; if (r.text.isNotEmpty()) check(r.text) else if (r.scan) scan() } }
    ScreenTemplate("Verify a document", onBack) {
        if (res != null) DocResult(res) { Nav621.open(SupportTicketsRoute) }
        val need = res?.str("state") == "need_code"; val two = need && res?.str("field") != "number" || code.isNotEmpty()
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Band).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (res == null) { DocSealMark(92.dp, live = true); Text("Find out in seconds if a document really came from Landlordspaces.", color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center) }
            Field663(text, "Number or code on the document", "TA-2026-00123", !two, { check(text, code) }) { text = it }
            if (two) Field663(code, "Verification code", "ABCDE-12345", true, { check(text, code) }) { code = it }
            Row(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(15.dp)).background(Brand.Gold).clickable(enabled = !busy, role = Role.Button) { check(text, code) }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Search, null, Modifier.size(21.dp), tint = Color(0xFF1F1300)); Spacer(Modifier.width(8.dp)); Text(if (busy) "Checking…" else "Check document", color = Color(0xFF1F1300), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Way663(Icons.Outlined.QrCodeScanner, "Scan QR code", Modifier.weight(1f)) { scan() }
                Way663(Icons.Outlined.UploadFile, "Photo or PDF", Modifier.weight(1f)) { try { pick.launch(arrayOf("image/*", "application/pdf")) } catch (e: Exception) { say("No file app was found on this phone.", true) } }
            }
            if (note.isNotEmpty()) Text(note, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (bad) Color(0xFF7F1D1D) else Color(0x2EFFFFFF)).padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (res == null) Card621 {
            Text("What you can check", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink)
            listOf(Triple(Icons.Outlined.ReceiptLong, "Payment and wallet receipts", "Reference and verification code"), Triple(Icons.Outlined.Description, "Wallet and rent savings statements", "Statement number and verification code"), Triple(Icons.Outlined.Key, "Rent receipts", "Verification code"),
                Triple(Icons.Outlined.Home, "Tenancy agreements", "Number such as TA-2026-00123"), Triple(Icons.Outlined.Gavel, "Legal verification reports", "Number such as LS-LC-2026-000123"), Triple(Icons.Outlined.Badge, "Verification certificates", "Number such as LS-LV-26-ABCD2345"), Triple(Icons.Outlined.Handshake, "Partnership agreements", "Code that starts with LSP")).forEach { (i, a, b) ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(i, null, Modifier.size(22.dp), tint = Brand.Primary); Column { Text(a, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, color = Brand.Ink); Text(b, fontSize = 12.5.sp, color = Brand.Muted) } }
            }
        }
        Text("A genuine code can be copied onto a false paper. Always compare the name, amount and dates shown here with the document in your hand.", color = Brand.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Field663(v: String, label: String, hint: String, last: Boolean, go: () -> Unit, set: (String) -> Unit) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(label, color = Color(0xFFD3EBE7), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    OutlinedTextField(v, { set(it.take(300)) }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(hint, color = Brand.Muted) }, shape = RoundedCornerShape(15.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedTextColor = Brand.Ink, unfocusedTextColor = Brand.Ink, focusedBorderColor = Brand.Gold, unfocusedBorderColor = Color.Transparent, cursorColor = Brand.Primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = if (last) ImeAction.Search else ImeAction.Next), keyboardActions = KeyboardActions(onSearch = { go() }))
}

@Composable
private fun Way663(i: ImageVector, t: String, m: Modifier, go: () -> Unit) = Column(m.clip(RoundedCornerShape(15.dp)).background(Color(0x1FFFFFFF)).border(1.dp, Color(0x59FFFFFF), RoundedCornerShape(15.dp)).clickable(role = Role.Button) { go() }.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Icon(i, null, Modifier.size(25.dp), tint = Color(0xFFFCD34D)); Text(t, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun DocResult(o: JSONObject, report: () -> Unit) {
    val tone = o.str("tone"); val c = when (tone) { "ok" -> Color(0xFF15803D); "warn" -> Color(0xFFB45309); "bad" -> Brand.Danger; else -> Brand.Primary }; val rows = o.optJSONArray("rows")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(22.dp)).semantics { liveRegion = LiveRegionMode.Polite }) {
        Box(Modifier.fillMaxWidth().height(6.dp).background(c))
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Box(Modifier.size(50.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) { Icon(when (tone) { "ok" -> Icons.Outlined.Check; "warn" -> Icons.Outlined.Schedule; "bad" -> Icons.Outlined.Close; else -> Icons.Outlined.Description }, null, Modifier.size(28.dp), tint = Color.White) }
                Column(Modifier.weight(1f)) {
                    if (o.str("label").isNotEmpty()) Text(o.str("label"), color = Brand.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(o.str("title"), color = c, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, lineHeight = 22.sp)
                    if ((rows?.length() ?: 0) > 0 && o.str("number").isNotEmpty()) Text(o.str("number"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                }
            }
            Text(o.str("text"), color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp)
            if (rows != null) for (i in 0 until rows.length()) { val x = rows.optJSONArray(i) ?: continue
                Box(Modifier.fillMaxWidth().height(1.dp).background(Brand.Line))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { Text(x.optString(0), color = Brand.Muted, fontSize = 13.5.sp, modifier = Modifier.weight(0.42f)); Text(x.optString(1), color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.58f)) }
            }
            if (o.str("checked").isNotEmpty()) Text("Checked " + o.str("checked"), color = Brand.Muted, fontSize = 12.5.sp)
            if (tone == "bad") OutlineButton("Report this document", report, Modifier.fillMaxWidth())
        }
    }
}
