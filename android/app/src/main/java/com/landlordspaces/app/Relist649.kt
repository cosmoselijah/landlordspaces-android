package com.landlordspaces.app

// v3.30.12 (website phase 649): when a member lists a place they already listed and closed, offer to reuse that listing. Never blocks.

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private val ROOMS = Regex("flat|apartment|house|duplex|bungalow|detached|penthouse|room|terrace|self", RegexOption.IGNORE_CASE)

/** Asks the server whether this member closed a similar listing before: by place first, then by the first photo (a small copy, not kept). */
fun findRelist(session: Session, type: String, beds: String, market: String, lat: Double?, lng: Double?, address: String, city: String, photo: String?): JSONObject? {
    if (type.isEmpty() || market == "buy" || (beds.isBlank() && ROOMS.containsMatchIn(type))) return null
    fun e(k: String, v: String) = if (v.isBlank()) "" else "&" + k + "=" + Uri.encode(v.trim())
    val q = "type=" + Uri.encode(type) + e("bedrooms", beds) + e("market", market) + e("address", address) + e("city", city) + (if (lat != null && lng != null) "&lat=$lat&lng=$lng" else "")
    session.fresh("GET", "/listings/match?$q").optJSONObject("match")?.let { return it }
    if (photo == null || !File(photo).exists()) return null
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(photo, o)
    var n = 1; while (maxOf(o.outWidth, o.outHeight) / (n * 2) >= 640) n *= 2
    val b = BitmapFactory.decodeFile(photo, BitmapFactory.Options().apply { inSampleSize = n }) ?: return null
    val out = ByteArrayOutputStream(); b.compress(Bitmap.CompressFormat.JPEG, 80, out); b.recycle()
    if (out.size() > 390_000) return null
    val c = URL("$SITE/api/mobile/v1/listings/match-photo?$q").openConnection() as HttpURLConnection
    try {
        c.requestMethod = "POST"; c.connectTimeout = 15000; c.readTimeout = 30000; c.doOutput = true
        c.setRequestProperty("Content-Type", "image/jpeg"); c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "LandlordspacesApp/" + BuildConfig.VERSION_NAME); c.setRequestProperty("Authorization", "Bearer " + session.freshAccess())
        c.outputStream.use { it.write(out.toByteArray()) }
        if (c.responseCode !in 200..299) return null
        return JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optJSONObject("match")
    } finally { c.disconnect() }
}

@Composable
fun RelistPrompt(m: JSONObject, onRelist: () -> Unit, onDifferent: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.5.dp, Brand.Primary, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (m.str("cover").isNotEmpty()) AsyncImage(img(m.str("cover")), null, Modifier.size(64.dp, 52.dp).clip(RoundedCornerShape(10.dp)).background(Brand.Bg), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(if (m.optBoolean("add_unit")) "You already have a property at this place:" else "You listed a similar property before:", fontSize = 13.5.sp, color = Brand.Ink)
                Text(m.str("title") + " (" + m.str("status_label") + (if (m.str("date").isNotEmpty()) ", " + m.str("date") else "") + ").", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
            }
        }
        Text(if (m.optBoolean("add_unit")) "Add this unit to it, so the whole building stays on one page." else "Reuse it to keep its photos, map pin, description, checks and page address.", fontSize = 12.5.sp, color = Brand.Muted)
        PrimaryButton(if (m.optBoolean("add_unit")) "Add a unit to it" else "Relist & Update", onRelist, Modifier.fillMaxWidth())
        OutlineButton(if (m.optBoolean("add_unit")) "It's another property" else "It's a Different Unit", onDifferent, Modifier.fillMaxWidth())
    }
}

/** "Listed 3 Mar 2026 → Rented 10 May 2026 → Relisted 2 Dec 2026" */
fun historyLine(o: JSONObject): String {
    val h = o.optJSONArray("history").objects(); val l = if (h.size > 4) listOf(h.first()) + h.takeLast(3) else h
    return l.joinToString(" → ") { it.str("label") + " " + it.str("date") }
}

/** What a visitor may do without an account, and where to go once they have signed in. */
object Guest {
    /** Set by the shell while nobody is signed in: shows the sign-in screen and remembers the open screen. */
    @Volatile var ask: (() -> Unit)? = null
    /** Where to go right after signing in: a screen, a tab (environment and tab) or a website address. */
    var after: Screen? = null
    var tab: Pair<String, String>? = null
    var path: String? = null
    /** What was open when sign-in was asked, so going back returns the visitor there. */
    var open: List<Screen> = emptyList()
    var openTab = "home"
    /** Signed in a moment ago: with nothing waiting, the main dashboard opens. */
    var justIn = false
    fun forget() { after = null; tab = null; path = null; open = emptyList(); openTab = "home" }
    private val PRIVATE = Regex("^/(account|messages|saved|wallet|business|crm|pro|profile|community/me)(/|\\?|$)")
    fun may(s: Screen): Boolean = when (s) {
        is PageRoute -> !PRIVATE.containsMatchIn(s.path)
        is ListingScreen, is GalleryRoute, is MapRoute, is NavNowRoute, is NearMapRoute, is PersonRoute, is ShowroomRoute, is MortgageRoute, is ServiceRequestRoute, is NavToRoute, is LinkGoneRoute, is AskWordsRoute, is AskAiRoute -> true
        is PortfoliosRoute -> !s.saved
        is PortfolioRoute, is PfProjectRoute, is PfConfirmRoute -> true // v3.31.0
        SpotRoute -> true // v3.30.25: finding coordinates needs no account; saving them does
        is DocCheckRoute -> true // anyone may check a document
        is PlanRoute -> s.kind == "t" || s.kind == "p"
        is PlanShowRoute -> s.kind == "t" || s.kind == "p"
        else -> s == InvestCalcRoute || s == WantedRoute || s == ServicesRoute || s == DiscoverRoute || s == CompareRoute || s == IntroRoute || s == AiRoute || s == FloorPlansRoute
    }
}
