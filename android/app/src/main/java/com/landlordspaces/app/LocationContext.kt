package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import kotlin.coroutines.resume

/* v3.11.0: ONE location state for the whole app (Home, Search, Map, services, people).
 * It keeps two things apart and never lets one overwrite the other:
 *   device - where the phone is (Fused Location Provider, read only while the app is open; never in the background);
 *   browse - where the person is looking: "Near me" (follows the device) or "Exploring" a country / state / city they chose.
 * The website does the same (current vs preferred location), so both stay in step. */

data class DeviceFix(val lat: Double, val lng: Double, val accuracy: Float, val time: Long, val fresh: Boolean)
data class PlaceInfo(val country: String, val iso: String, val state: String, val county: String, val city: String, val area: String, val precision: String, val by: String) {
    val label: String get() = listOf(area.ifEmpty { city.ifEmpty { county } }, state, country).filter { it.isNotEmpty() }.distinct().take(3).joinToString(", ")
}
data class Browse(val explore: Boolean, val country: String = "", val iso: String = "", val flag: String = "", val state: String = "", val city: String = "", val bbox: String = "") {
    val label: String get() = listOf(city, state, country).filter { it.isNotEmpty() }.joinToString(", ")
}

object LocationContext {
    private const val P = "ls_ctx"
    private const val MIN_GAP_MS = 60_000L          // at most one fresh reading a minute
    private const val MOVE_M = 300.0                // movement that counts as "moved"
    private const val CACHE_OK_MS = 15 * 60_000L    // a stored reading shown at once if younger than this
    private const val MAX_ACC_M = 2_000f            // readings rougher than this are not used

    val device = MutableStateFlow<DeviceFix?>(null)
    val place = MutableStateFlow<PlaceInfo?>(null)
    val browse = MutableStateFlow(Browse(false))
    /** idle | locating | ready | denied | off | unavailable */
    val status = MutableStateFlow("idle")
    /** Goes up whenever the place people are looking at changes; screens reload when it does. */
    val version = MutableStateFlow(0)
    @Volatile private var lastFresh = 0L
    @Volatile private var loaded = false

    private fun prefs(c: Context) = c.getSharedPreferences(P, Context.MODE_PRIVATE)

    fun load(c: Context) {
        if (loaded) return; loaded = true
        val p = prefs(c)
        browse.value = Browse(p.getBoolean("explore", false), p.getString("country", "") ?: "", p.getString("iso", "") ?: "", p.getString("flag", "") ?: "", p.getString("state", "") ?: "", p.getString("city", "") ?: "", p.getString("bbox", "") ?: "")
        p.getString("place", null)?.let { s -> try { place.value = placeOf(JSONObject(s)) } catch (e: Exception) { } }
        if (p.contains("dlat")) device.value = DeviceFix(p.getFloat("dlat", 0f).toDouble(), p.getFloat("dlng", 0f).toDouble(), p.getFloat("dacc", 9999f), p.getLong("dt", 0), false)
    }
    private fun placeOf(j: JSONObject) = PlaceInfo(j.str("country"), j.str("country_code"), j.str("state"), j.str("county"), j.str("city"), j.str("area").ifEmpty { j.str("neighbourhood") }, j.str("precision"), j.str("by"))
    private fun saveBrowse(c: Context, b: Browse) {
        prefs(c).edit().putBoolean("explore", b.explore).putString("country", b.country).putString("iso", b.iso).putString("flag", b.flag).putString("state", b.state).putString("city", b.city).putString("bbox", b.bbox).apply()
    }

    /** Query string for listings in the place being looked at ("" for Near me: the website then uses the person's own location). */
    fun scopeQuery(): String {
        val b = browse.value; if (!b.explore) return hereQuery()
        val s = StringBuilder()
        if (b.country.isNotEmpty()) s.append("&country=").append(java.net.URLEncoder.encode(b.country, "UTF-8"))
        if (b.state.isNotEmpty()) s.append("&state=").append(java.net.URLEncoder.encode(b.state, "UTF-8"))
        if (b.city.isNotEmpty()) s.append("&city=").append(java.net.URLEncoder.encode(b.city, "UTF-8"))
        return s.toString()
    }
    /** v3.17.0: the explored country on every browsing request, so the server shows that country's listings. */
    fun countryQuery(): String { val b = browse.value; return if (b.explore && b.country.isNotEmpty()) "&country=" + java.net.URLEncoder.encode(b.country, "UTF-8") else hereQuery() }
    /** v3.30.14: in Near me mode every browsing request says where the phone is, rounded to about 1 km, so the platform can put the nearest homes first. */
    private fun hereQuery(): String { val d = device.value ?: return ""; return if (browse.value.explore) "" else String.format(java.util.Locale.US, "&plat=%.2f&plng=%.2f", d.lat, d.lng) }
    /** The homepage also gets the town or state being explored, so it works without an account. */
    fun homeQuery(): String {
        val b = browse.value; val q = countryQuery(); if (!b.explore) return q
        return q + (if (b.city.isNotEmpty()) "&town=" + java.net.URLEncoder.encode(b.city, "UTF-8") else "") + (if (b.state.isNotEmpty()) "&region=" + java.net.URLEncoder.encode(b.state, "UTF-8") else "")
    }
    fun headline(): String {
        val b = browse.value
        return if (b.explore) b.label.ifEmpty { "Choose a place" } else place.value?.label?.ifEmpty { null } ?: "Your location"
    }

    private fun metres(a: Double, b: Double, c: Double, d: Double): Double {
        val r = 6371008.8; val dLat = Math.toRadians(c - a); val dLng = Math.toRadians(d - b)
        val h = Math.sin(dLat / 2).let { it * it } + Math.cos(Math.toRadians(a)) * Math.cos(Math.toRadians(c)) * Math.sin(dLng / 2).let { it * it }
        return 2 * r * Math.asin(Math.sqrt(h))
    }

    @SuppressLint("MissingPermission")
    private suspend fun lastKnown(c: Context): android.location.Location? = suspendCancellableCoroutine { cont ->
        try { LocationServices.getFusedLocationProviderClient(c).lastLocation.addOnSuccessListener { if (cont.isActive) cont.resume(it) }.addOnFailureListener { if (cont.isActive) cont.resume(null) } }
        catch (e: Exception) { if (cont.isActive) cont.resume(null) }
    }
    /** One reading from the phone. fresh=true asks for a brand-new GPS fix (no cached position). */
    @SuppressLint("MissingPermission")
    private suspend fun current(c: Context, precise: Boolean, fresh: Boolean, waitMs: Long): android.location.Location? = withTimeoutOrNull(waitMs + 1_000) {
        suspendCancellableCoroutine { cont ->
            val token = CancellationTokenSource()
            try {
                val req = com.google.android.gms.location.CurrentLocationRequest.Builder()
                    .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setMaxUpdateAgeMillis(if (fresh) 0L else 120_000L)
                    .setDurationMillis(waitMs)
                    .build()
                LocationServices.getFusedLocationProviderClient(c).getCurrentLocation(req, token.token)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(it) }.addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } catch (e: Exception) { if (cont.isActive) cont.resume(null) }
            cont.invokeOnCancellation { token.cancel() }
        }
    }
    /** If the phone's location is switched off, the Google "Turn on location" dialog to show (null when it is already on or cannot be shown). */
    suspend fun turnOnRequest(c: Context): androidx.activity.result.IntentSenderRequest? = suspendCancellableCoroutine { cont ->
        try {
            val req = com.google.android.gms.location.LocationSettingsRequest.Builder()
                .addLocationRequest(com.google.android.gms.location.LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10_000L).build())
                .setAlwaysShow(true).build()
            LocationServices.getSettingsClient(c).checkLocationSettings(req)
                .addOnSuccessListener { if (cont.isActive) cont.resume(null) }
                .addOnFailureListener { e ->
                    val r = (e as? com.google.android.gms.common.api.ResolvableApiException)?.let { androidx.activity.result.IntentSenderRequest.Builder(it.resolution).build() }
                    if (cont.isActive) cont.resume(r)
                }
        } catch (e: Exception) { if (cont.isActive) cont.resume(null) }
    }
    /** The same precision classes the website uses. */
    private fun precisionOf(acc: Float) = when { acc <= 50f -> "precise"; acc <= 500f -> "approximate"; else -> "rough" }
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)
    @Volatile private var lastSyncAt = 0L
    @Volatile private var lastSynced: Pair<Double, Double>? = null

    // v3.15.0: live location while the app is open. The phone keeps reporting its position (every few seconds when moving),
    // and Home, Search, Map and "services near you" follow it. It stops the moment the app leaves the screen: never in the background.
    val live = MutableStateFlow(false)
    private var callback: com.google.android.gms.location.LocationCallback? = null
    private val liveScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Main)
    @SuppressLint("MissingPermission")
    fun startLive(c: Context, session: Session) {
        if (callback != null || !LocationSync.granted(c)) return
        val app = c.applicationContext
        val precise = androidx.core.content.ContextCompat.checkSelfPermission(app, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
        val req = com.google.android.gms.location.LocationRequest.Builder(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY, 10_000L)
            .setMinUpdateIntervalMillis(5_000L).setMinUpdateDistanceMeters(10f).setWaitForAccurateLocation(false).build()
        val cb = object : com.google.android.gms.location.LocationCallback() {
            override fun onLocationResult(r: com.google.android.gms.location.LocationResult) {
                val l = r.lastLocation ?: return
                if (!valid(l)) return
                lastFresh = System.currentTimeMillis()
                liveScope.launch { accept(app, session, l, true); status.value = "ready" }
            }
            override fun onLocationAvailability(a: com.google.android.gms.location.LocationAvailability) {
                if (!a.isLocationAvailable && device.value?.fresh != true) status.value = "locating"
            }
        }
        try {
            LocationServices.getFusedLocationProviderClient(app).requestLocationUpdates(req, cb, android.os.Looper.getMainLooper())
            callback = cb; live.value = true
        } catch (e: Exception) { callback = null; live.value = false }
    }
    fun stopLive(c: Context) {
        val cb = callback ?: return
        try { LocationServices.getFusedLocationProviderClient(c.applicationContext).removeLocationUpdates(cb) } catch (e: Exception) { }
        callback = null; live.value = false
    }


    private fun valid(l: android.location.Location?): Boolean {
        if (l == null) return false
        val mock = if (android.os.Build.VERSION.SDK_INT >= 31) l.isMock else @Suppress("DEPRECATION") l.isFromMockProvider
        return !mock && l.accuracy in 0f..MAX_ACC_M && Math.abs(l.latitude) <= 90 && Math.abs(l.longitude) <= 180 && !(l.latitude == 0.0 && l.longitude == 0.0)
    }

    /**
     * Called every time the app comes to the front and every time Home opens.
     * Shows a recent stored reading at once, then a quick fix, then a fresh precise GPS fix. Only one reading runs at a time.
     */
    suspend fun onForeground(c: Context, session: Session, force: Boolean = false) {
        load(c)
        if (!LocationSync.granted(c)) { status.value = "denied"; return }
        if (!LocationSync.servicesOn(c)) { status.value = "off"; return }
        val now = System.currentTimeMillis()
        if (!force && now - lastFresh < MIN_GAP_MS && device.value?.fresh == true) { startLive(c, session); return }
        if (!busy.compareAndSet(false, true)) { startLive(c, session); return }
        try {
            status.value = "locating"
            val cached = lastKnown(c)
            if (valid(cached) && now - cached!!.time < CACHE_OK_MS && (device.value == null || device.value?.fresh != true)) accept(c, session, cached, false)
            val precise = androidx.core.content.ContextCompat.checkSelfPermission(c, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
            // 1) a quick fix (Wi-Fi / mobile network, a few seconds), shown straight away
            val quick = current(c, false, false, 6_000)
            if (valid(quick)) accept(c, session, quick!!, true)
            // 2) a brand-new GPS fix for the exact place
            val fresh = if (precise) current(c, true, true, 25_000) else null
            lastFresh = System.currentTimeMillis()
            if (valid(fresh) && (!valid(quick) || fresh!!.accuracy <= quick!!.accuracy)) accept(c, session, fresh!!, true)
            status.value = if (device.value?.fresh == true || valid(fresh) || valid(quick)) "ready" else if (device.value != null) "ready" else "unavailable"
        } finally { busy.set(false) }
        startLive(c, session)
    }

    private suspend fun accept(c: Context, session: Session, l: android.location.Location, fresh: Boolean) {
        val prev = device.value
        val moved = prev == null || metres(prev.lat, prev.lng, l.latitude, l.longitude) > MOVE_M
        device.value = DeviceFix(l.latitude, l.longitude, l.accuracy, l.time, fresh)
        prefs(c).edit().putFloat("dlat", l.latitude.toFloat()).putFloat("dlng", l.longitude.toFloat()).putFloat("dacc", l.accuracy).putLong("dt", l.time).apply()
        // Look the place up again when the phone moved, or when this reading is sharper than the one the place was worked out from.
        if (!moved && place.value != null && place.value!!.precision == precisionOf(l.accuracy)) return
        val before = place.value
        online { Api.request("POST", "/geo/resolve", JSONObject().put("lat", l.latitude).put("lng", l.longitude).put("accuracy", l.accuracy.toDouble())) }
            .onSuccess { r -> r.optJSONObject("place")?.let { p -> place.value = placeOf(p); prefs(c).edit().putString("place", p.toString()).apply() } }
        // The website keeps the same current location (its own rules, history and privacy settings apply there).
        // Live updates arrive every few seconds; the website is only told when the phone moved 300 m or every 5 minutes.
        val now = System.currentTimeMillis()
        val far = lastSynced?.let { metres(it.first, it.second, l.latitude, l.longitude) > MOVE_M } ?: true
        if (fresh && session.signedIn() && (far || now - lastSyncAt > 5 * 60_000L)) {
            lastSyncAt = now; lastSynced = Pair(l.latitude, l.longitude)
            withContext(Dispatchers.IO) { runCatching { LocationSync.sync(c, session) } }
        }
        val after = place.value
        if (!browse.value.explore && (before == null || after == null || before.city != after.city || before.state != after.state || before.country != after.country || moved)) version.value++
    }

    /** "Explore anywhere": the chosen place becomes the browsing place; the device location is untouched. */
    suspend fun explore(c: Context, session: Session, country: String, iso: String, flag: String, state: String, city: String, bbox: String = "") {
        val b = Browse(true, country, iso, flag, state, city, bbox)
        browse.value = b; saveBrowse(c, b); recent(c, country, iso, flag); version.value++
        if (session.signedIn()) online { session.fresh("POST", "/location/preferred", JSONObject().put("country", country).put("region", state).put("city", city.ifEmpty { state.ifEmpty { country } })) }
    }
    /** Back to "Near me". */
    suspend fun useHere(c: Context, session: Session) {
        val b = Browse(false); browse.value = b; saveBrowse(c, b); version.value++
        if (session.signedIn()) online { session.fresh("POST", "/location/preferred/clear", JSONObject()) }
        onForeground(c, session, force = true)
    }
    fun recents(c: Context): List<JSONObject> = try { JSONArray(prefs(c).getString("recent", "[]")).objects() } catch (e: Exception) { emptyList() }
    private fun recent(c: Context, country: String, iso: String, flag: String) {
        val l = (listOf(JSONObject().put("name", country).put("iso", iso).put("flag", flag)) + recents(c).filter { it.str("iso") != iso }).take(6)
        prefs(c).edit().putString("recent", JSONArray(l).toString()).apply()
    }
}

/** v3.30.14: asks the website every 20 seconds, only while the screen is open, whether any listing went live, closed or changed. Goes up when it did. */
@Composable
fun rememberMarketPulse(session: Session): Int {
    var n by remember { mutableIntStateOf(0) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        var last = ""
        while (true) {
            if (owner.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                val p = online { session.open("GET", "/home/pulse").str("pulse") }.getOrDefault("")
                if (p.isNotEmpty()) { if (last.isNotEmpty() && p != last) n++; last = p }
            }
            kotlinx.coroutines.delay(20_000)
        }
    }
    return n
}

/** v3.30.14: finds the phone by itself: asks for permission once, offers to switch location on, then follows it. Returns the function behind the GPS button. */
@Composable
fun rememberDetect(session: Session): (Boolean) -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val turnOn = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()) { r ->
        if (r.resultCode == android.app.Activity.RESULT_OK) scope.launch { LocationContext.onForeground(ctx, session, force = true) }
    }
    val ask = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) scope.launch {
            if (!LocationSync.servicesOn(ctx)) LocationContext.turnOnRequest(ctx)?.let { turnOn.launch(it) }
            LocationContext.onForeground(ctx, session, force = true)
        }
    }
    val go: (Boolean) -> Unit = { force ->
        scope.launch {
            when {
                !LocationSync.granted(ctx) -> ask.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
                !LocationSync.servicesOn(ctx) -> { val r = LocationContext.turnOnRequest(ctx); if (r != null) turnOn.launch(r) else LocationContext.onForeground(ctx, session, force) }
                else -> LocationContext.onForeground(ctx, session, force)
            }
        }
    }
    LaunchedEffect(Unit) {
        LocationContext.load(ctx)
        if (!HomeAuto.asked) { HomeAuto.asked = true; go(false) } else if (LocationSync.granted(ctx)) LocationContext.onForeground(ctx, session)
    }
    return go
}

/** The global location selector: "Near me" or "Explore anywhere" (country, then state, then city). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountrySwitcher(session: Session, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val placeNow by LocationContext.place.collectAsState()
    val status by LocationContext.status.collectAsState()
    val browse by LocationContext.browse.collectAsState()
    var countries by remember { mutableStateOf<List<JSONObject>?>(null) }
    var popular by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var country by remember { mutableStateOf<JSONObject?>(null) }
    var state by remember { mutableStateOf("") }
    var places by remember { mutableStateOf<List<JSONObject>?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { online { session.open("GET", "/geo/countries") }.onSuccess { countries = it.optJSONArray("countries").objects(); popular = it.optJSONArray("popular").strings() }.onFailure { error = friendly(it) } }
    LaunchedEffect(country, state) {
        val c = country ?: return@LaunchedEffect
        places = null
        online { session.open("GET", "/geo/areas?country=" + java.net.URLEncoder.encode(c.str("name"), "UTF-8") + (if (state.isNotEmpty()) "&state=" + java.net.URLEncoder.encode(state, "UTF-8") else "")) }
            .onSuccess { places = it.optJSONArray("places").objects() }.onFailure { places = emptyList(); error = friendly(it) }
    }
    fun apply(cityName: String) {
        val c = country ?: return
        busy = true
        val bb = c.optJSONArray("bbox")?.let { a -> (0 until a.length()).joinToString(",") { a.optDouble(it).toString() } } ?: ""
        scope.launch { LocationContext.explore(ctx, session, c.str("name"), c.str("iso"), c.str("flag"), state, cityName, bb); busy = false; onClose() }
    }
    ModalBottomSheet(onDismissRequest = onClose, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().heightIn(max = 680.dp).padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val c = country
            if (c == null) {
                Text("Where are you looking?", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink)
                // Mode 1: near me
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (!browse.explore) Brand.MintSoft else Color(0xFFF3F6F5)).clickable(enabled = !busy) {
                    busy = true; scope.launch { LocationContext.useHere(ctx, session); busy = false; onClose() }
                }.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.MyLocation, null, tint = Brand.Primary)
                    Column(Modifier.weight(1f)) {
                        Text("Near me", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        Text(when (status) {
                            "denied" -> "Location is not allowed for Landlordspaces. Allow it in the phone's settings, or explore a place below."
                            "off" -> "The phone's location is switched off."
                            "locating" -> "Finding you…"
                            else -> placeNow?.let { p -> p.label + when (p.precision) { "precise" -> " · precise"; "approximate" -> " · approximate"; "rough" -> " · rough reading"; else -> "" } } ?: "Uses your phone's location"
                        }, fontSize = 12.5.sp, color = Glass.Text2)
                    }
                    if (!browse.explore) Icon(Icons.Outlined.CheckCircle, "Selected", tint = Brand.Primary)
                }
                Text("Explore anywhere", fontWeight = FontWeight.Bold, color = Brand.Ink, modifier = Modifier.padding(top = 4.dp))
                LsField(query, { query = it }, "Search countries", icon = Icons.Outlined.Search)
                val all = countries
                if (all == null && error.isEmpty()) CircularProgressIndicator(color = Brand.Primary)
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
                if (all != null) LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    val rec = LocationContext.recents(ctx).mapNotNull { r -> all.firstOrNull { it.str("iso") == r.str("iso") } }
                    val pop = popular.mapNotNull { iso -> all.firstOrNull { it.str("iso") == iso } }
                    val shown = all.filter { query.isBlank() || it.str("name").contains(query.trim(), true) || it.str("iso").equals(query.trim(), true) }
                    if (query.isBlank() && rec.isNotEmpty()) { item { SwitchHead("Recently viewed") }; items(rec, key = { "r" + it.str("iso") }) { x -> CountryRow(x) { country = x; state = "" } } }
                    if (query.isBlank() && pop.isNotEmpty()) { item { SwitchHead("Popular") }; items(pop, key = { "p" + it.str("iso") }) { x -> CountryRow(x) { country = x; state = "" } } }
                    item { SwitchHead(if (query.isBlank()) "All countries" else "Results") }
                    items(shown, key = { "a" + it.str("iso") }) { x -> CountryRow(x) { country = x; state = "" } }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ if (state.isNotEmpty()) state = "" else country = null }) { Icon(Icons.Outlined.ArrowBack, "Back", tint = Brand.Ink) }
                    Text(c.str("flag") + " " + (if (state.isNotEmpty()) "$state, " else "") + c.str("name"), fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(c.optInt("listings").let { "$it live listings" } + " · " + c.optInt("providers").let { if (it > 0) "$it service providers" else "no service providers yet" } + (if (c.str("currency").isNotEmpty()) " · prices in " + c.str("currency") else ""), fontSize = 12.5.sp, color = Glass.Text2)
                PrimaryButton("Explore all of " + (state.ifEmpty { c.str("name") }), { apply("") }, Modifier.fillMaxWidth(), enabled = !busy)
                Text(if (state.isEmpty()) "Or choose a state or region" else "Or choose a city or town", fontWeight = FontWeight.Bold, color = Brand.Ink)
                val pl = places
                if (pl == null) CircularProgressIndicator(color = Brand.Primary)
                else if (pl.isEmpty()) Text("No places listed here yet.", color = Glass.Text2, fontSize = 13.sp)
                else LazyColumn(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    items(pl, key = { it.str("name") }) { x ->
                        Row(Modifier.fillMaxWidth().clickable(enabled = !busy) { if (state.isEmpty()) state = x.str("name") else apply(x.str("name")) }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(x.str("name"), color = Brand.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            if (x.optInt("listings") > 0) Text("${x.optInt("listings")}", color = Glass.Text2, fontSize = 13.sp)
                            Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SwitchHead(t: String) = Text(t.uppercase(), color = Glass.Text2, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))

@Composable
private fun CountryRow(x: JSONObject, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(x.str("flag").ifEmpty { "🏳" }, fontSize = 22.sp)
        Column(Modifier.weight(1f)) {
            Text(x.str("name"), color = Brand.Ink, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(listOfNotNull("${x.optInt("listings")} listings", if (x.optInt("providers") > 0) "${x.optInt("providers")} service providers" else null).joinToString(" · "), color = Glass.Text2, fontSize = 12.sp)
        }
        Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
    }
}
