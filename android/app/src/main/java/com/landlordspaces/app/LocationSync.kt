package com.landlordspaces.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.net.URLEncoder
import kotlin.coroutines.resume

/** The phone's location, kept in step with the website: every reading goes to the website's own location engine, which names the
 *  place, keeps it in My locations and answers with the search area (the place the member chose on either side wins). */
object LocationSync {
    private fun prefs(c: Context) = c.getSharedPreferences("ls_loc", Context.MODE_PRIVATE)

    fun granted(c: Context): Boolean = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun servicesOn(c: Context): Boolean = try {
        val lm = c.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    } catch (e: Exception) { false }

    /** The area label the website answered last time (shown at once while a new reading is taken). */
    fun area(c: Context): String = prefs(c).getString("area", "") ?: ""
    fun areaPoint(c: Context): Pair<Double, Double>? = prefs(c).let { p -> if (p.contains("alat")) Pair(p.getFloat("alat", 0f).toDouble(), p.getFloat("alng", 0f).toDouble()) else null }
    fun areaKind(c: Context): String = prefs(c).getString("kind", "") ?: ""

    private suspend fun fix(c: Context): Pair<Double, Double>? = suspendCancellableCoroutine { cont ->
        try { locate(c) { f -> if (cont.isActive) cont.resume(f.point) } } catch (e: Exception) { if (cont.isActive) cont.resume(null) }
    }

    private fun keep(c: Context, j: JSONObject) {
        val a = j.optJSONObject("area")
        val e = prefs(c).edit()
        if (a != null) {
            e.putString("area", a.str("label").ifEmpty { listOf(a.str("city"), a.str("country")).filter { it.isNotEmpty() }.joinToString(", ") }).putString("kind", a.str("kind"))
            if (!a.isNull("lat") && !a.isNull("lng")) e.putFloat("alat", a.optDouble("lat").toFloat()).putFloat("alng", a.optDouble("lng").toFloat()) else e.remove("alat").remove("alng")
        } else e.putString("area", "").putString("kind", "").remove("alat").remove("alng")
        e.putLong("at", System.currentTimeMillis()).apply()
    }

    /** Takes a reading (if allowed) and sends it to the website. Without permission, asks the website for the chosen area only. */
    suspend fun sync(c: Context, session: Session): String {
        val had = LocationContext.device.value?.takeIf { System.currentTimeMillis() - it.time < 20 * 60_000L } // v3.30.16: a reading is kept for 20 minutes, to save battery
        val p = if (had != null) Pair(had.lat, had.lng) else if (granted(c) && servicesOn(c)) fix(c) else null
        val r = if (p != null) online { session.fresh("POST", "/location/current", JSONObject().put("lat", p.first).put("lng", p.second)) }
                else online { session.fresh("GET", "/location/state") }
        r.onSuccess { keep(c, it) }
        return area(c)
    }

    suspend fun choose(c: Context, session: Session, place: JSONObject): Result<JSONObject> =
        online { session.fresh("POST", "/location/preferred", place) }.onSuccess { sync(c, session) }

    suspend fun clearChoice(c: Context, session: Session): Result<JSONObject> =
        online { session.fresh("POST", "/location/preferred/clear", JSONObject()) }.onSuccess { sync(c, session) }

    suspend fun suggest(session: Session, text: String): List<JSONObject> =
        online { session.fresh("GET", "/location/suggest?q=" + URLEncoder.encode(text, "UTF-8")) }.getOrNull()?.optJSONArray("items").objects()
}

/** Choose the search area: the same choice the website keeps on the account, so both show the same place. */
@Composable
fun AreaPicker(session: Session, onClose: (changed: Boolean) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(text) { if (text.trim().length >= 2) { delay(300); items = LocationSync.suggest(session, text.trim()) } else items = emptyList() }
    AlertDialog(onDismissRequest = { if (!busy) onClose(false) }, title = { Text("Your area", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Properties near this place are shown first, on the app and on the website.", fontSize = 13.sp, color = Brand.Muted)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable(enabled = !busy) {
                    busy = true; error = ""
                    scope.launch {
                        LocationSync.sync(ctx, session)
                        // "Use my current location": the website's own rule, the person presses it, then it becomes the chosen area.
                        val cur = online { session.fresh("GET", "/location/state") }.getOrNull()?.optJSONObject("current")
                        if (cur == null || cur.str("city").isEmpty()) { busy = false; error = "Your current place could not be found. Type it instead." }
                        else LocationSync.choose(ctx, session, JSONObject(cur.toString()).put("source", "current")).onSuccess { busy = false; onClose(true) }.onFailure { busy = false; error = friendly(it) }
                    }
                }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.MyLocation, null, tint = Brand.Primary); Text("Use my current location", color = Brand.PrimaryDark, fontWeight = FontWeight.SemiBold)
                }
                LsField(text, { text = it }, "Type a city or town")
                LazyColumn(Modifier.heightIn(max = 260.dp)) {
                    items(items) { o ->
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable(enabled = !busy) {
                            busy = true; error = ""
                            scope.launch { LocationSync.choose(ctx, session, JSONObject(o.toString()).put("source", "chosen")).onSuccess { busy = false; onClose(true) }.onFailure { busy = false; error = friendly(it) } }
                        }.padding(vertical = 9.dp, horizontal = 4.dp)) {
                            Text(o.str("label"), fontSize = 14.sp, color = Brand.Ink, fontWeight = FontWeight.Medium)
                            val n = o.optInt("listings"); if (n > 0) Text("$n properties", fontSize = 12.sp, color = Brand.Muted)
                        }
                    }
                }
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({ onClose(false) }, enabled = !busy) { Text(if (busy) "Please wait…" else "Close") } },
        dismissButton = {
            if (LocationSync.areaKind(ctx) == "preferred") TextButton({ busy = true; scope.launch { LocationSync.clearChoice(ctx, session); busy = false; onClose(true) } }, enabled = !busy) { Text("Use where I am", color = Brand.Primary) }
        })
}
