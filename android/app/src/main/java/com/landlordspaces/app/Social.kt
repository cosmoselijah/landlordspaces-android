package com.landlordspaces.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * v3.17.0: Google and Facebook sign-in. Google and Facebook do not allow sign-in inside an app's own web view, so the phone's
 * browser opens the website's sign-in; when it finishes, the website sends a one-time code back to landlordspace://auth and
 * the app swaps it (with a secret only this phone holds) for its own session.
 */
object Social {
    val pending = MutableStateFlow<String?>(null)
    /** True after a first social sign-in that still needs account type and country. */
    @Volatile var needsDetails = false
    private fun prefs(c: Context) = c.getSharedPreferences("ls_social", Context.MODE_PRIVATE)
    private fun sha256(s: String) = java.security.MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    /** Opens the provider sign-in. False when the phone has no browser that can open it. */
    fun start(c: Context, provider: String): Boolean {
        val bytes = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val verifier = android.util.Base64.encodeToString(bytes, android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING)
        prefs(c).edit().putString("verifier", verifier).putLong("at", System.currentTimeMillis()).apply()
        val url = Uri.parse("$SITE/auth/$provider?app=android&ch=" + sha256(verifier))
        // v3.17.1: a Chrome Custom Tab (Google and Facebook accept it, unlike a web view); the phone's browser as a fallback
        val tab = runCatching {
            androidx.browser.customtabs.CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setDefaultColorSchemeParams(androidx.browser.customtabs.CustomTabColorSchemeParams.Builder().setToolbarColor(0xFFFFFFFF.toInt()).build())
                .build().launchUrl(c, url)
        }.isSuccess
        if (tab) return true
        return runCatching { c.startActivity(Intent(Intent.ACTION_VIEW, url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    }
    /** Swaps the code from the browser for this app's session. */
    suspend fun exchange(c: Context, session: Session, code: String): Result<JSONObject> {
        val v = prefs(c).getString("verifier", null) ?: return Result.failure(Exception("That sign-in expired. Please try again."))
        val r = online { Api.request("POST", "/auth/handoff", JSONObject().put("code", code).put("verifier", v).put("device", session.deviceJson())) }
        prefs(c).edit().remove("verifier").apply()
        return r
    }
}

/** "Continue with Google / Facebook", shown only for the providers switched on for the site. */
@Composable
fun SocialButtons(busy: Boolean) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf<Pair<Boolean, Boolean>?>(null) }
    var err by remember { mutableStateOf("") }
    val go: (String) -> Unit = { pr -> err = if (Social.start(ctx, pr)) "" else "No web browser was found on this phone to open the sign-in. Install or enable Chrome and try again." }
    // v3.30.8: the last answer is remembered, so the buttons show at once and never vanish when the server is briefly unreachable;
    // the app keeps asking (every 5 s, then less often) until the server answers, and updates them if an admin switched one off.
    val prefs = remember { ctx.getSharedPreferences("ls_social", android.content.Context.MODE_PRIVATE) }
    LaunchedEffect(Unit) {
        if (prefs.contains("google")) on = Pair(prefs.getBoolean("google", false), prefs.getBoolean("facebook", false))
        var gap = 5000L
        while (true) {
            val r = online { Api.request("GET", "/auth/providers") }
            val j = r.getOrNull()
            if (j != null) { on = Pair(j.optBoolean("google"), j.optBoolean("facebook")); prefs.edit().putBoolean("google", on!!.first).putBoolean("facebook", on!!.second).apply(); break }
            kotlinx.coroutines.delay(gap); gap = minOf(gap * 2, 60000L)
        }
    }
    val p = on ?: return
    if (!p.first && !p.second) return
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(1.dp).background(Brand.Line)); Text("  or continue with  ", color = Brand.Muted, fontSize = 13.sp); Box(Modifier.weight(1f).height(1.dp).background(Brand.Line))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (p.first) SocialButton("Google", Modifier.weight(1f), busy, { Text("G", fontWeight = FontWeight.Black, fontSize = 18.sp, color = Color(0xFF4285F4)) }) { go("google") }
        if (p.second) SocialButton("Facebook", Modifier.weight(1f), busy, {
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color(0xFF1877F2)), contentAlignment = Alignment.Center) { Text("f", fontWeight = FontWeight.Black, fontSize = 15.sp, color = Color.White) }
        }) { go("facebook") }
    }
    if (err.isNotEmpty()) Text(err, color = Color(0xFFB3261E), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun SocialButton(label: String, modifier: Modifier, busy: Boolean, mark: @Composable () -> Unit, onClick: () -> Unit) {
    Surface(onClick = onClick, enabled = !busy, shape = RoundedCornerShape(26.dp), color = Color.White, border = BorderStroke(1.dp, Brand.Line), modifier = modifier.height(52.dp)) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            mark(); Spacer(Modifier.width(10.dp)); Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Brand.Ink)
        }
    }
}
