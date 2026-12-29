package com.landlordspaces.app

// v3.30.5: in-app self-update for the website APK (website phase 630).
//   * check: right after sign-in, and on cold start / return to the app (at most once an hour); silent when offline or on error
//   * integer version codes only; Force update when the server says so or this build is below the minimum supported version
//   * download inside the app to cache/updates/ with progress, Cancel and Retry, one download at a time; old update files are removed
//   * SHA-256 checked BEFORE the installer opens; a wrong or cut-off file is deleted
//   * installer opened through the FileProvider (content://), never a file:// address; "Allow installs" handled and resumed
// The Play Store build leaves all of this out (BuildConfig.SELF_UPDATE = false): Google Play updates its own apps.

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

object AppUpdate {
    data class Info(val versionCode: Int, val versionName: String, val apkUrl: String, val size: Long, val sha256: String, val notes: List<String>, val force: Boolean, val outdated: String = "")

    var info by mutableStateOf<Info?>(null); private set
    var visible by mutableStateOf(false); private set
    /** idle | downloading | verifying | permission | installing | failed */
    var phase by mutableStateOf("idle"); private set
    var done by mutableLongStateOf(0L); private set
    var total by mutableLongStateOf(0L); private set
    var error by mutableStateOf(""); private set
    /** set by the sign-in screen: the next check ignores the 6-hour pause */
    @Volatile var justSignedIn = false
    /** v3.34.0: raised when the "update your app" alert is opened, so the check runs at once and shows the window even after Later */
    var ask by mutableIntStateOf(0)
    internal fun preview(i: Info) { info = i; visible = true; phase = "idle" }
    private var job: Job? = null
    private var pendingInstall: File? = null
    private const val PREFS = "ls_update"
    private const val PAUSE = 3600_000L // v3.34.0: one hour, so a version that is taken down is noticed soon
    private const val DAY = 24 * 3600_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    /** Checks the server. Never throws and never blocks sign-in: any problem means "no update shown". */
    suspend fun check(ctx: Context, ignorePause: Boolean = false, show: Boolean = false) {
        if (!BuildConfig.SELF_UPDATE) return
        val p = prefs(ctx); val now = System.currentTimeMillis()
        if (!ignorePause && now - p.getLong("last_check", 0) < PAUSE && info == null) return
        val j = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL("$SITE/api/app/latest-version?platform=android&currentVersionCode=${BuildConfig.VERSION_CODE}").openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 10000; c.readTimeout = 15000; c.useCaches = false
                    c.setRequestProperty("Accept", "application/json"); c.setRequestProperty("Cache-Control", "no-cache")
                    c.setRequestProperty("User-Agent", "LandlordspacesApp/" + BuildConfig.VERSION_NAME)
                    if (c.responseCode != 200) null else JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                } finally { c.disconnect() }
            }.getOrNull()
        } ?: return
        p.edit().putLong("last_check", now).apply()
        cleanOld(ctx)
        val code = j.optInt("versionCode", 0)
        if (!j.optBoolean("updateAvailable") || code <= BuildConfig.VERSION_CODE) { info = null; visible = false; return }
        val url = j.optString("apkUrl"); val sha = j.optString("sha256")
        if (!url.startsWith("https://") || sha.length != 64) return // only a secure address with a checksum is ever downloaded
        val notes = j.optJSONArray("releaseNotes")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
        val force = j.optBoolean("forceUpdate") || BuildConfig.VERSION_CODE < j.optInt("minSupportedVersionCode", 0)
        info = Info(code, j.optString("versionName"), url, j.optLong("fileSizeBytes"), sha.lowercase(), notes.filter { it != j.str("message") }, force, if (j.optBoolean("outdated")) j.str("message") else "")
        // "Later" pauses one version for 24 hours; a newer version shows straight away; a forced one always shows
        val snoozed = p.getInt("snooze_code", 0) == code && now < p.getLong("snooze_until", 0)
        visible = force || show || !snoozed
    }

    fun later(ctx: Context) {
        val i = info ?: return; if (i.force) return
        prefs(ctx).edit().putInt("snooze_code", i.versionCode).putLong("snooze_until", System.currentTimeMillis() + if (i.outdated.isNotEmpty()) 6 * PAUSE else DAY).apply() // an outdated version asks again the same day
        cancel(ctx); visible = false
    }

    fun start(ctx: Context, scope: CoroutineScope) {
        val i = info ?: return
        if (job?.isActive == true) return // one download at a time
        error = ""; done = 0; total = i.size
        val app = ctx.applicationContext
        job = scope.launch(Dispatchers.IO) {
            val out = File(dir(app), "landlordspaces-${i.versionCode}.apk"); val part = File(dir(app), "landlordspaces-${i.versionCode}.apk.part")
            try {
                if (!(out.exists() && sha256(out) == i.sha256)) {
                    out.delete(); part.delete()
                    withContext(Dispatchers.Main) { phase = "downloading" }
                    val c = URL(i.apkUrl).openConnection() as HttpURLConnection
                    try {
                        c.connectTimeout = 15000; c.readTimeout = 30000; c.instanceFollowRedirects = true
                        c.setRequestProperty("User-Agent", "LandlordspacesApp/" + BuildConfig.VERSION_NAME)
                        if (c.responseCode != 200) throw Exception("The server answered " + c.responseCode + ".")
                        val len = c.contentLengthLong.takeIf { it > 0 } ?: i.size
                        withContext(Dispatchers.Main) { total = len }
                        c.inputStream.use { inp -> part.outputStream().use { o ->
                            val buf = ByteArray(64 * 1024); var n: Int; var got = 0L; var shown = 0L
                            while (inp.read(buf).also { n = it } >= 0) {
                                ensureActive(); o.write(buf, 0, n); got += n
                                if (got - shown > 256 * 1024) { shown = got; val g = got; withContext(Dispatchers.Main) { done = g } }
                            }
                            withContext(Dispatchers.Main) { done = got }
                        } }
                    } finally { c.disconnect() }
                    withContext(Dispatchers.Main) { phase = "verifying" }
                    if (i.size > 0 && part.length() != i.size) { part.delete(); throw Exception("The download was cut off. Please try again.") }
                    if (sha256(part) != i.sha256) { part.delete(); throw Exception("The downloaded file did not pass the safety check, so it was deleted. Please try again.") }
                    if (!part.renameTo(out)) throw Exception("The update could not be saved on this phone.")
                }
                withContext(Dispatchers.Main) { install(app, out) }
            } catch (e: CancellationException) {
                part.delete(); withContext(NonCancellable + Dispatchers.Main) { phase = "idle"; done = 0 }
            } catch (e: Exception) {
                part.delete(); val m = e.message?.takeIf { it.isNotBlank() && !it.startsWith("java") } ?: "No connection. Check your internet and try again."
                withContext(Dispatchers.Main) { phase = "failed"; error = m }
            }
        }
    }

    fun cancel(ctx: Context) {
        job?.cancel(); job = null
        dir(ctx).listFiles()?.filter { it.name.endsWith(".part") }?.forEach { it.delete() }
        if (phase != "permission") phase = "idle"
    }

    private fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    /** Hands the checked file to Android's installer through the FileProvider. */
    fun install(ctx: Context, file: File) {
        if (!canInstall(ctx)) { pendingInstall = file; phase = "permission"; return }
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
            val it = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(it); phase = "installing"; pendingInstall = null
        } catch (e: Exception) { phase = "failed"; error = "This phone did not open the installer. Use the download page instead." }
    }

    fun openInstallSettings(ctx: Context) {
        try { ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (e: ActivityNotFoundException) { phase = "failed"; error = "Open Settings, then Apps, Landlordspaces, and allow \"Install unknown apps\"." }
    }

    /** Back from Settings or the installer: continue a waiting install, and check again if it has been a while. */
    fun onResume(ctx: Context, scope: CoroutineScope, signedIn: Boolean) {
        if (!BuildConfig.SELF_UPDATE) return
        pendingInstall?.let { f -> if (canInstall(ctx) && f.exists()) install(ctx, f) }
        if (phase == "installing") phase = "idle" // the installer was closed without updating: offer it again
        if (signedIn) scope.launch { check(ctx) }
    }

    /** Removes downloads for this version or older, and unfinished parts of other versions. */
    private fun cleanOld(ctx: Context) {
        dir(ctx).listFiles()?.forEach { f ->
            val code = Regex("landlordspaces-(\\d+)\\.apk").find(f.name)?.groupValues?.get(1)?.toIntOrNull()
            if (code == null || code <= BuildConfig.VERSION_CODE || (f.name.endsWith(".part") && job?.isActive != true)) f.delete()
        }
    }

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { val b = ByteArray(64 * 1024); var n: Int; while (it.read(b).also { x -> n = x } >= 0) md.update(b, 0, n) }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}

private fun mb(b: Long) = String.format("%.1f MB", b / 1_048_576.0)

/** The update prompt. Optional: Update now / Later. Forced: cannot be closed until the app is updated. */
@Composable
fun AppUpdateHost() {
    val i = AppUpdate.info ?: return
    if (!AppUpdate.visible) return
    val ctx = LocalContext.current
    val phase = AppUpdate.phase
    val busy = phase == "downloading" || phase == "verifying"
    Dialog(onDismissRequest = { if (!i.force && !busy) AppUpdate.later(ctx) },
        properties = DialogProperties(dismissOnBackPress = !i.force && !busy, dismissOnClickOutside = !i.force && !busy, usePlatformDefaultWidth = !i.force)) { AppUpdateCard(i, phase, busy) }
}

@Composable
internal fun AppUpdateCard(i: AppUpdate.Info, phase: String, busy: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
        Surface(if (i.force) Modifier.fillMaxSize() else Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(if (i.force) 0.dp else 24.dp), color = Color.White) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp).then(if (i.force) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (i.force) Spacer(Modifier.height(24.dp))
                Box(Modifier.size(52.dp).background(Brand.Primary.copy(alpha = 0.12f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.SystemUpdate, null, tint = Brand.Primary) }
                Text(if (i.force) "Update required" else if (i.outdated.isNotEmpty()) "Your app is outdated" else "Update available", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Brand.Ink)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Version ${i.versionName} available", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Brand.Primary,
                        modifier = Modifier.background(Brand.Primary.copy(alpha = 0.1f), RoundedCornerShape(99.dp)).padding(horizontal = 10.dp, vertical = 4.dp))
                    if (i.size > 0) Text(mb(i.size), fontSize = 12.5.sp, color = Brand.Muted)
                }
                if (i.force) Text("This version of the app can no longer be used safely with your wallet, escrow and payments. Update to continue.", color = Brand.Ink, fontSize = 14.sp)
                else if (i.outdated.isNotEmpty()) Text(i.outdated + " You have version ${BuildConfig.VERSION_NAME}. Your account and data stay as they are.", color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp)
                if (i.notes.isNotEmpty()) {
                    Text("What's new", fontWeight = FontWeight.Bold, color = Brand.Ink)
                    i.notes.take(6).forEach { n -> Row { Text("•  ", color = Brand.Primary); Text(n, color = Brand.Ink, fontSize = 13.5.sp) } }
                }
                when (phase) {
                    "downloading", "verifying" -> {
                        val t = AppUpdate.total.coerceAtLeast(1); val pct = (AppUpdate.done * 100 / t).toInt().coerceIn(0, 100)
                        LinearProgressIndicator(progress = { if (phase == "verifying") 1f else AppUpdate.done.toFloat() / t }, modifier = Modifier.fillMaxWidth())
                        Text(if (phase == "verifying") "Checking the file…" else "$pct%  ·  ${mb(AppUpdate.done)} / ${mb(t)}", fontSize = 13.sp, color = Brand.Muted)
                        if (phase == "downloading") OutlinedButton({ AppUpdate.cancel(ctx) }, Modifier.fillMaxWidth()) { Text("Cancel") }
                    }
                    "permission" -> {
                        Text("Allow Landlordspaces to install updates. On the next screen, switch on \"Allow from this source\", then come back: the update continues by itself.", color = Brand.Ink, fontSize = 13.5.sp)
                        Button({ AppUpdate.openInstallSettings(ctx) }, Modifier.fillMaxWidth()) { Text("Allow installs") }
                    }
                    "failed" -> {
                        Text(AppUpdate.error, color = Brand.Danger, fontSize = 13.5.sp)
                        Button({ AppUpdate.start(ctx, scope) }, Modifier.fillMaxWidth()) { Text("Retry") }
                    }
                    "installing" -> Text("Follow Android's installer to finish. Your account and data stay as they are.", color = Brand.Muted, fontSize = 13.sp)
                    else -> Button({ AppUpdate.start(ctx, scope) }, Modifier.fillMaxWidth().height(50.dp)) { Text("Update Now", fontWeight = FontWeight.Bold) }
                }
                if (!i.force && !busy) TextButton({ AppUpdate.later(ctx) }, Modifier.fillMaxWidth()) { Text("Later") }
                TextButton({ openInBrowser(ctx, "$SITE/downloads") }, Modifier.align(Alignment.CenterHorizontally)) { Text("Open download page", fontSize = 12.5.sp, color = Brand.Muted) }
            }
        }
}
