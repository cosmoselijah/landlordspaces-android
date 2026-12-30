package com.landlordspaces.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/* v3.18.0: native screens for pages that used to open as website pages (business suite, verification, community,
   valuation) and the catalogue tools. Every figure comes from the server; the app only shows it and sends actions back. */

data object CataloguesRoute : Screen
data class CatalogueEditRoute(val id: Int) : Screen          // 0 = new
data class CatalogueRoute(val id: Int) : Screen
data class ShowroomRoute(val id: Int) : Screen               // 0 = my own
data object VerificationRoute : Screen
data object VerifyApplyRoute : Screen
data object CommunityRoute : Screen
data class TopicRoute(val id: Int) : Screen
data class AskRoute(val section: String) : Screen
data object EventsRoute : Screen
data class EventRoute(val slug: String) : Screen
data object MyCommunityRoute : Screen
data object ValuationsRoute : Screen
data class ValuationRoute(val id: Int) : Screen
data class NewValuationRoute(val propertyId: Int) : Screen
data object BusinessRoute : Screen
data class LeadsRoute(val stage: String) : Screen
data class LeadRoute(val id: Int) : Screen
data object BizDocsRoute : Screen
data object ProjectsRoute : Screen

/**
 * The native screen for a website address (from a notification or a link), or null when the app has no screen for it.
 * Pages that need the camera (face check, liveness) and staff pages stay as pages inside the app.
 */
fun native603(url: String): Screen? {
    val p = url.substringBefore("#").let { if (it.startsWith(SITE)) it.removePrefix(SITE) else it }
    val path = p.substringBefore("?").trimEnd('/').ifEmpty { "/" }
    val seg = path.trim('/').split("/")
    fun n(i: Int) = seg.getOrNull(i)?.toIntOrNull()
    docRoute(url)?.let { return it } // v3.30.24: every document check
    return when {
        path == "app:catalogues" || path == "/account/catalogues" -> CataloguesRoute
        path == "app:showroom:me" -> ShowroomRoute(0)
        path.startsWith("app:showroom:") -> path.removePrefix("app:showroom:").toIntOrNull()?.let { ShowroomRoute(it) }
        path == "/account/identity" -> if (Regex("[?&]for=wallet(&|$)").containsMatchIn(p)) WalletIdRoute else IdCentreRoute // v3.35.0
        path == "/account/identity/nin" -> IdNinRoute
        path == "/account/identity/company" -> IdCompanyRoute
        path == "/account/wallet/activate" -> WalletIdRoute
        path == "app:verification" || path == "/account/badge" || path.startsWith("/account/badge/") || path == "/account/verification" || path == "/account/verify-profile" -> VerificationRoute
        path == "app:community" || path == "/community" || path == "/community/discussions" || path == "/community/feed" -> CommunityRoute
        path.startsWith("/community/t/") && n(2) != null -> TopicRoute(n(2)!!)
        path == "/community/events" -> EventsRoute
        path.startsWith("/community/events/") && seg.size >= 3 -> EventRoute(seg[2])
        path == "/community/me" -> MyCommunityRoute
        path == "/community/ask" -> AskRoute("")
        path == "app:valuations" || path == "/tools/valuation" || path == "/tools/valuation/mine" || path == "/tools/valuation/history" || path == "/tools/valuation/professional" -> ValuationsRoute
        path == "/tools/valuation/new" -> NewValuationRoute(0)
        path.startsWith("/tools/valuation/v/") && n(3) != null -> ValuationRoute(n(3)!!)
        path == "app:business" || path == "/account/business" || path == "/account/business/report" -> BusinessRoute
        path == "/account/business/crm" || path == "/crm" -> LeadsRoute("")
        (path.startsWith("/account/business/crm/") && n(3) != null) -> LeadRoute(n(3)!!)
        (path.startsWith("/crm/") && n(1) != null) -> LeadRoute(n(1)!!)
        path.startsWith("/account/business/docs") -> BizDocsRoute
        path.startsWith("/account/business/projects") -> ProjectsRoute
        else -> null
    }
}

/** Bumped after a change on one screen so the list under it reloads (the stack keeps screens alive). */
object Refresh6 { var tick by mutableIntStateOf(0) }

/** Opens a web address outside the app (payment pages, event links) in a Chrome panel, or the phone's browser. */
fun openTab(ctx: Context, url: String) {
    val u = Uri.parse(if (url.startsWith("/")) SITE + url else url)
    val ok = runCatching { androidx.browser.customtabs.CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(ctx, u) }.isSuccess
    if (!ok) runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The Android share sheet with plain text (a link and a line about it). */
fun shareText(ctx: Context, text: String, subject: String = "") {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    if (subject.isNotEmpty()) i.putExtra(Intent.EXTRA_SUBJECT, subject)
    runCatching { ctx.startActivity(Intent.createChooser(i, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Shares straight to WhatsApp when it is installed, otherwise through the share sheet. */
fun shareWhatsApp(ctx: Context, text: String) {
    for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { ctx.startActivity(i) }.isSuccess) return
    }
    shareText(ctx, text)
}

/** Opens a chat with a number on WhatsApp (wa.me), with a first message. */
fun whatsAppTo(ctx: Context, number: String, text: String) {
    val n = number.filter { it.isDigit() }
    if (n.length < 7) return
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n?text=" + Uri.encode(text))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
fun dial(ctx: Context, number: String) { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
/** v3.28.0: no email links in the app. The address is copied so the member can paste it into the mail app they choose. */
fun emailTo(ctx: Context, to: String, subject: String = "") {
    runCatching { (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Email", to)) }
    android.widget.Toast.makeText(ctx, "Email address copied: $to", android.widget.Toast.LENGTH_SHORT).show()
}

/** A file the member picked, copied into the app's cache so it can be uploaded. */
class Picked(val file: java.io.File, val name: String, val mime: String)
fun copyPicked(ctx: Context, uri: Uri): Picked? = runCatching {
    var name = "file"; var size = 0L
    ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) { val i = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); if (i >= 0) name = c.getString(i) ?: name; val s = c.getColumnIndex(OpenableColumns.SIZE); if (s >= 0) size = c.getLong(s) } }
    if (size > 15L * 1024 * 1024) return null
    val mime = ctx.contentResolver.getType(uri) ?: if (name.endsWith(".pdf", true)) "application/pdf" else "image/jpeg"
    val f = java.io.File(ctx.cacheDir, "up-" + UUID.randomUUID() + "-" + name.replace(Regex("[^\\w.\\-]"), "_").takeLast(60))
    ctx.contentResolver.openInputStream(uri)?.use { i -> f.outputStream().use { o -> i.copyTo(o) } } ?: return null
    Picked(f, name, mime)
}.getOrNull()

/** Sends a form with several files to the app API (one request). Errors come back as ApiError like every other call. */
fun Session.multipart(path: String, fields: Map<String, String>, files: List<Pair<String, Picked>>): JSONObject {
    val boundary = "ls" + UUID.randomUUID().toString().replace("-", "")
    val c = URL("$SITE/api/mobile/v1$path").openConnection() as HttpURLConnection
    try {
        c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 120000; c.doOutput = true; c.setChunkedStreamingMode(0)
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "LandlordspacesApp/" + BuildConfig.VERSION_NAME)
        c.setRequestProperty("Authorization", "Bearer " + freshAccess())
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        c.outputStream.use { o ->
            fields.forEach { (k, v) -> o.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n$v\r\n").toByteArray()) }
            files.forEach { (field, p) ->
                o.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$field\"; filename=\"" + p.name.replace("\"", "") + "\"\r\nContent-Type: " + p.mime + "\r\n\r\n").toByteArray())
                p.file.inputStream().use { it.copyTo(o) }
                o.write("\r\n".toByteArray())
            }
            o.write("--$boundary--\r\n".toByteArray())
        }
        val status = c.responseCode
        val body = (if (status in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        val json = try { JSONObject(body) } catch (e: Exception) { JSONObject() }
        if (status !in 200..299 || !json.optBoolean("ok", false)) throw ApiError(json.optString("error", "http_$status"), json.optString("message", "The files could not be sent. Please try again."), status)
        return json
    } finally { c.disconnect() }
}


/** "2026-12-17 09:30:00" → "17 Dec 2026". */
fun shortDate(s: String): String {
    if (s.length < 10) return s
    val m = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val y = s.substring(0, 4); val mo = s.substring(5, 7).toIntOrNull() ?: return s; val d = s.substring(8, 10).trimStart('0')
    return "$d ${m.getOrElse(mo - 1) { "" }} $y"
}
fun shortDateTime(s: String): String = if (s.length >= 16) shortDate(s) + ", " + s.substring(11, 16) else shortDate(s)

/** A small rounded label. */
@Composable
fun Pill6(text: String, bg: Color = Brand.MintSoft, fg: Color = Brand.PrimaryDark, modifier: Modifier = Modifier) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1, modifier = modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 9.dp, vertical = 3.dp))
}

/** A horizontal row of choice chips. */
@Composable
fun ChoiceRow(options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (k, label) ->
            val on = k == selected
            Text(label, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Color.White else Brand.Ink,
                modifier = Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) Brand.Primary else Color.White).border(1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(20.dp)).clickable { onPick(k) }.padding(horizontal = 14.dp, vertical = 8.dp))
        }
    }
}

/** A section heading inside a screen. */
@Composable
fun SectionHead(title: String, action: String = "", onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Glass.Text, modifier = Modifier.weight(1f))
        if (action.isNotEmpty()) Text(action, color = Brand.Primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.clickable { onAction() }.padding(4.dp))
    }
}

/** Loading / error / empty states shared by the new screens. */
@Composable
fun LoadState(loading: Boolean, error: String, empty: Boolean, emptyText: String, retry: () -> Unit) {
    when {
        loading -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
        error.isNotEmpty() -> SolidPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", retry) }
        empty -> SolidPanel(Modifier.fillMaxWidth()) { Text(emptyText, color = Glass.Text2, fontSize = 14.sp) }
    }
}

/** A one-line notice under the title (success or problem). */
@Composable
fun NoticeBar(text: String, bad: Boolean = false, onClose: () -> Unit = {}) {
    if (text.isEmpty()) return
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (bad) Color(0xFFFDECEA) else Brand.MintSoft).clickable { onClose() }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = if (bad) Color(0xFFB42318) else Brand.PrimaryDark, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
        Text("✕", color = Glass.Text2, fontSize = 13.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

/** A round letter avatar or picture. */
@Composable
fun Face(url: String, name: String, size: androidx.compose.ui.unit.Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) {
        if (url.isNotEmpty() && !url.endsWith(".svg")) coil.compose.AsyncImage(img(url), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(name.trim().take(1).uppercase().ifEmpty { "L" }, color = Brand.PrimaryDark, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.4f).sp)
    }
}

/** v3.20.0: a shared link to something that no longer exists (a let or sold property, a removed profile): say so plainly. */
@Composable
fun LinkGoneScreen(message: String, onBack: () -> Unit, home: () -> Unit, search: () -> Unit) {
    StatusBar(darkBackground = false)
    Box(Modifier.fillMaxSize().glassBackground()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            BackTitle("Link unavailable", "", onBack)
            Spacer(Modifier.height(30.dp))
            Box(Modifier.align(Alignment.CenterHorizontally).size(88.dp).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) {
                androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.LinkOff, null, Modifier.size(42.dp), tint = Brand.Primary)
            }
            Text(message.ifEmpty { "This page is no longer available." }, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text("The link may be old, or the property may have been let, sold or removed by its owner.", color = Glass.Text2, fontSize = 14.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth())
            PrimaryButton("Search similar properties", search)
            OutlinedButton(home, Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) { Text("Go to home") }
        }
    }
}
