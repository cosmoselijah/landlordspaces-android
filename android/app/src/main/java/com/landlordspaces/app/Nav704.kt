package com.landlordspaces.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

// v3.39.0: property navigation. Routes, words and the destination come from /navigation, the same service the website asks. The journey itself lives here, outside every
// screen, so it goes on while the person looks at the property, turns the phone or locks it. The position is used here and for the route. It is not kept.

/** Opens the journey that is running (from the bar at the bottom, or from the notification). */
data object NavNowRoute : Screen

class Net704(val get: (String) -> JSONObject, val post: (String, JSONObject) -> JSONObject, val site: (String) -> JSONObject, val keep: (String, String) -> Unit, val read: (String) -> String?) {
    constructor(repo: Repo) : this({ repo.session.fresh("GET", it) }, { p, b -> repo.session.fresh("POST", p, b) }, { repo.session.callSite("GET", it) }, { k, v -> repo.session.cachePut(k, v) }, { repo.session.cacheGet(it) })
}

/** Where the journey ends, as the website allows it for this person. */
class End704(val lat: Double, val lng: Double, val approx: Boolean, val blur: Int, val note: String)
class Card704(j: JSONObject) {
    val id = j.optInt("id"); val ref = j.str("ref"); val slug = j.str("slug"); val title = j.str("title"); val price = j.str("price"); val cover = j.str("cover"); val area = j.str("area"); val address = j.str("address"); val landmarks = j.str("landmarks")
    val nearby = j.optJSONArray("nearby").objects().map { Pair(it.str("name"), it.optInt("m")) }; private val c = j.optJSONObject("contact"); val who = c?.str("name").orEmpty(); val phone = c?.str("phone").orEmpty()
    private val i = j.optJSONObject("inspection"); val inspection = if (i == null) "" else Trip704.day(i.str("date")) + (if (i.str("time").isNotEmpty()) " at " + i.str("time") else "") + " (" + i.str("status") + ")"
}

object Trip704 {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate); private var app: Context? = null; var net: Net704? = null
    /** idle, plan (choosing a route), go (on the way), there (arrived). */
    var stage by mutableStateOf("idle"); private set
    var target by mutableStateOf<MapTarget?>(null); private set
    var card by mutableStateOf<Card704?>(null); private set
    var end by mutableStateOf<End704?>(null); private set
    var map by mutableStateOf<JSONObject?>(null); private set
    var langs by mutableStateOf(listOf("en" to "English")); private set
    var miles by mutableStateOf(false); private set
    var missing by mutableStateOf(false); private set  // this website does not have navigation yet: the earlier page is shown
    var routes by mutableStateOf<List<Path704>>(emptyList()); private set
    var sel by mutableIntStateOf(0)
    var mode by mutableStateOf("drive"); private set
    var times by mutableStateOf<Map<String, Double>>(emptyMap()); private set
    var from by mutableStateOf<Pt704?>(null); private set
    var fromName by mutableStateOf(""); private set
    var fromGps by mutableStateOf(true); private set
    var note by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var live by mutableStateOf(false); private set
    var credit by mutableStateOf(""); private set
    var saved by mutableStateOf(false); private set
    var status by mutableStateOf(""); private set
    var now by mutableStateOf<Now704?>(null); private set
    var fix by mutableStateOf<Fix704?>(null); private set
    var better by mutableStateOf<Pair<Double, JSONObject>?>(null); private set
    var said by mutableStateOf(""); private set
    var words: JSONObject = JSONObject(); private set
    var engine: Engine704? = null; private set
    // the person's choices, kept on the phone
    var voice by mutableStateOf(true); private set
    var volume by mutableStateOf(1f); private set
    var lang by mutableStateOf("en"); private set
    var up by mutableStateOf(true); private set
    var view by mutableStateOf("map"); private set
    var awake by mutableStateOf(true); private set
    /** True while the app's own page is on the glass: the notification then stays quiet and the position is read more often. */
    @Volatile var seen = false
    private var job: Job? = null; private var turn: Job? = null; private var clock: Job? = null; private var hold = 0L; private var lastFix = 0L; private var lost = false; private var working = false

    fun day(iso: String): String = try { java.time.LocalDate.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) } catch (e: Exception) { iso }
    fun clock(s: Double): String = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(System.currentTimeMillis() + (s * 1000).toLong()))
    fun dist(m: Double) = Core704.meters(m, miles)
    val going get() = stage == "go"

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("ls_nav704", Context.MODE_PRIVATE)
    fun load(c: Context) { if (app != null) return; app = c.applicationContext; val p = prefs(c); voice = p.getBoolean("voice", true); volume = p.getFloat("vol", 1f); lang = p.getString("lang", "en") ?: "en"; up = p.getBoolean("up", true); view = p.getString("view", "map") ?: "map"; awake = p.getBoolean("awake", true) }
    fun choose(c: Context, voice: Boolean = this.voice, volume: Float = this.volume, up: Boolean = this.up, view: String = this.view, awake: Boolean = this.awake) {
        this.voice = voice; this.volume = volume; this.up = up; this.view = view; this.awake = awake; prefs(c).edit().putBoolean("voice", voice).putFloat("vol", volume).putBoolean("up", up).putString("view", if (view == "3d") "map" else view).putBoolean("awake", awake).apply(); if (!voice) Voice704.hush(); NavService704.show(c) }
    fun speakIn(c: Context, k: String) { if (k == lang) return; lang = k; prefs(c).edit().putString("lang", k).apply(); if (going) ask(fix?.let { Pt704(it.lat, it.lng) } ?: return, false) { d -> take(d); sel = 0; engine?.let { it.words = words; routes.firstOrNull()?.let { r -> it.use(r) }; now = it.state(); say(it.now()) } } else if (from != null) plan() }

    // ---------------------------------------------------------------- choosing a route
    fun same(t: MapTarget) = target?.let { it.key == t.key && (t.key.isNotEmpty() || it.lat == t.lat && it.lng == t.lng) } == true
    fun open(c: Context, n: Net704, t: MapTarget) {
        load(c); net = n; if (stage != "idle" && same(t)) return; stopAll(); stage = "plan"; target = t; card = null; end = null; routes = emptyList(); sel = 0; times = emptyMap(); from = null; fromName = ""; fromGps = true; note = ""; saved = false; missing = false; failed = false; mode = "drive"; info()
    }
    fun info() { val n = net ?: return; val t = target ?: return; failed = false
        job?.cancel(); job = scope.launch {
            busy = true; val key = t.key; val path = if (key.isNotEmpty()) "/navigation/property/" + java.net.URLEncoder.encode(key, "UTF-8") else "/navigation/map"; val got = online { n.get(path) }; busy = false
            val j = got.getOrNull() ?: n.read("nav704:$key")?.let { try { JSONObject(it) } catch (e: Exception) { null } }
            if (j == null) { val e = got.exceptionOrNull(); if (e is ApiError && e.status == 404 && (key.isEmpty() || online { n.get("/navigation/map") }.exceptionOrNull().let { it is ApiError && it.status == 404 })) { missing = true; return@launch }; failed = true; note = friendly(e ?: Exception()); return@launch }
            if (got.isSuccess) n.keep("nav704:$key", j.toString()); map = j.optJSONObject("map"); miles = j.str("units") == "mi"; langs = j.optJSONArray("langs").objects().map { it.str("k") to it.str("label") }.ifEmpty { langs }
            val p = j.optJSONObject("property"); if (p != null) { card = Card704(p); end = p.optJSONObject("dest")?.let { ended(it) }; if (end == null) note = "This property has no position on the map yet. Ask the owner or agent for the address." }
            else if (t.pin != null) end = End704(t.lat!!, t.lng!!, false, 0, "")
            else { val q = t.address.ifBlank { t.area }; val f = if (q.isBlank()) null else online { find(n, q, null).firstOrNull()?.let { place(n, it.id) } }.getOrNull(); if (f != null) end = End704(f.lat, f.lng, true, 0, "This position was found from the address and can be a little off. Confirm it before you go.") else note = "This address could not be found on the map." }
            if (from != null) plan()
        } }
    private fun ended(d: JSONObject) = End704(d.optDouble("lat"), d.optDouble("lng"), d.optBoolean("approx"), d.optInt("blur"), d.str("note")).takeIf { Answer703.okPoint(it.lat, it.lng) }

    class Found704(val id: String, val name: String, val more: String)
    /** Place search for the starting point, through the website. */
    fun find(n: Net704, q: String, near: Pt704?): List<Found704> = n.site("/api/maps/autocomplete?q=" + java.net.URLEncoder.encode(q, "UTF-8") + (near?.let { "&lat=${it.lat}&lng=${it.lng}" } ?: "") + "&session=app704").optJSONArray("suggestions").objects().map { Found704(it.str("id"), it.str("main").ifEmpty { it.str("text") }, it.str("more")) }.filter { it.id.isNotEmpty() }
    fun place(n: Net704, id: String): Pt704? = n.site("/api/maps/place/" + java.net.URLEncoder.encode(id, "UTF-8") + "?session=app704").optJSONObject("place")?.let { Pt704(it.optDouble("lat"), it.optDouble("lng")) }?.takeIf { Answer703.okPoint(it.lat, it.lng) }

    fun startAt(p: Pt704, name: String, gps: Boolean) { from = p; fromName = name; fromGps = gps; times = emptyMap(); plan() }
    fun travel(m: String) { if (m == mode) return; mode = m; if (from != null) plan() }
    fun tell(t: String) { note = t }

    private fun body(p: Pt704, m: String, all: Boolean) = JSONObject().put("from", JSONObject().put("lat", p.lat).put("lng", p.lng)).put("mode", m).put("alternatives", all).put("lang", lang).also { b -> val t = target; if (t != null && t.key.isNotEmpty()) b.put("property", t.key) else end?.let { b.put("to", JSONObject().put("lat", it.lat).put("lng", it.lng)) } }
    fun plan() {
        val p = from ?: return; val n = net ?: return; if (end == null) return; val m = mode; val key = "nav704r:" + (target?.key.orEmpty().ifEmpty { "${end?.lat},${end?.lng}" }) + ":$m"; job?.cancel(); routes = emptyList(); saved = false; failed = false; busy = true; note = "Finding routes\u2026"
        job = scope.launch {
            val got = online { n.post("/navigation/route", body(p, m, true)) }; var d = got.getOrNull(); busy = false
            if (d == null && got.exceptionOrNull() !is ApiError) n.read(key)?.let { d = try { JSONObject(it) } catch (e: Exception) { null }; saved = d != null } // no internet: the last route found to here
            val x = d; if (x == null) { failed = true; note = friendly(got.exceptionOrNull() ?: Exception()); return@launch }
            if (!saved) n.keep(key, x.toString()); take(x); sel = routes.indexOfFirst { it.best }.coerceAtLeast(0); routes.minOfOrNull { it.seconds }?.let { times = times + (m to it) }
            note = if (saved) "No internet. This is the last route found to here. It may start somewhere else." else x.str("note"); if (saved) return@launch
            for (o in listOf("walk", "bicycle", "drive")) if (o != m && o !in times && (o == "drive" || Core704.dist(p.lat, p.lng, end!!.lat, end!!.lng) < 15000)) online { n.post("/navigation/route", body(p, o, false)) }.getOrNull()?.optJSONArray("routes")?.optJSONObject(0)?.let { times = times + (o to it.optDouble("seconds", 0.0)) }
        } }
    private fun take(d: JSONObject) { routes = d.optJSONArray("routes").objects().map { Path704(it) }.filter { it.line.p.size > 1 && it.steps.size > 1 }; words = d.optJSONObject("words") ?: words; live = d.optBoolean("live"); credit = d.str("source"); d.optJSONObject("dest")?.let { ended(it) }?.let { end = it } }

    // ---------------------------------------------------------------- on the way
    fun start(c: Context): Boolean {
        val r = routes.getOrNull(sel) ?: return false; load(c); turn?.cancel(); job?.cancel(); working = false; lost = false; better = null; status = ""; hold = 0; fix = null
        val e = Engine704(r, mode, words, miles); engine = e; now = e.state(); stage = "go"; lastFix = SystemClock.elapsedRealtime(); Voice704.on(c); keep(); NavService704.go(c); say(e.begin(target?.title?.ifBlank { null } ?: "your destination"))
        clock?.cancel(); clock = scope.launch { var n = 0; while (going) { delay(3000); n++; if (SystemClock.elapsedRealtime() - lastFix > 12000 && !working) status = "Waiting for a GPS signal\u2026"; if (live && n % 100 == 0) faster() } }
        return true
    }
    /** Every position goes through here, from the service. */
    fun onFix(f: Fix704) {
        if (!going) return; val e = engine ?: return; lastFix = SystemClock.elapsedRealtime(); val o = e.update(f); now = o
        if (o.weak) { status = "GPS signal is weak"; return }
        if (!working && SystemClock.elapsedRealtime() > hold) status = ""; if (o.used) fix = f
        if (o.arrived) { arrive(); return }; o.say?.let { say(it) }; if (o.off) again(f); NavService704.show(app)
    }
    private fun ask(p: Pt704, all: Boolean, done: (JSONObject) -> Unit) { val n = net ?: return; if (working) return; working = true; turn = scope.launch { val got = online { n.post("/navigation/route", body(p, mode, all)) }; working = false; if (going) got.getOrNull()?.let(done) ?: run { status = friendly(got.exceptionOrNull() ?: Exception()); hold = SystemClock.elapsedRealtime() + 9000 } } }
    private fun again(f: Fix704) {
        val n = net ?: return; if (working) return; working = true; status = "Updating your route\u2026"; if (!lost) say(words.str("re"))
        turn = scope.launch {
            val got = online { n.post("/navigation/route", body(Pt704(f.lat, f.lng), mode, false)) }; working = false; if (!going) return@launch; val e = engine ?: return@launch; val d = got.getOrNull(); val old = routes
            if (d != null) take(d); val r = if (d != null) routes.firstOrNull() else null
            if (r == null) { routes = old; lost = true; e.failed(f.t); hold = SystemClock.elapsedRealtime() + 9000; val x = got.exceptionOrNull(); status = if (x == null || x is ApiError) friendly(x ?: Exception()) else "No connection. The route shown is the last one. It will be updated when you are back online."; return@launch }
            sel = 0; lost = false; e.words = words; e.reroute(r, f.t); now = e.state(); status = ""; say(words.str("new") + " " + e.now()); NavService704.show(app)
        } }
    /** Only with live traffic: the time left is brought up to date, and a clearly faster route is offered, never forced. */
    private fun faster() { val f = fix ?: return; val e = engine ?: return; val o = now ?: return; val n = net ?: return; if (working) return
        scope.launch { val d = online { n.post("/navigation/route", body(Pt704(f.lat, f.lng), mode, false)) }.getOrNull() ?: return@launch; if (!going || working || !d.optBoolean("live")) return@launch; val r = d.optJSONArray("routes")?.optJSONObject(0) ?: return@launch; val s = r.optDouble("seconds", 0.0)
            if (o.seconds - s >= 120) better = Pair(o.seconds - s, d) else { better = null; if (o.seconds > 0 && kotlin.math.abs(r.optDouble("meters") - o.left) < 300) { e.seconds = e.seconds * s / o.seconds; now = e.state() } } } }
    fun useBetter() { val b = better ?: return; val e = engine ?: return; better = null; take(b.second); sel = 0; routes.firstOrNull()?.let { e.use(it); now = e.state(); say(words.str("new")) } }
    fun noBetter() { better = null }

    fun say(t: String, always: Boolean = false) { if (t.isEmpty()) return; said = t; if (voice || always) app?.let { Voice704.say(it, t, lang, volume) } }
    fun repeat() = say(engine?.takeIf { going }?.now() ?: said.ifEmpty { routes.getOrNull(sel)?.steps?.firstOrNull()?.text.orEmpty() }, true)
    private fun arrive() {
        val approx = end?.approx == true; stage = "there"; status = ""; better = null; clock?.cancel(); turn?.cancel(); unkeep(); say(if (approx) "" else words.str("arrive")); val c = app ?: return; NavService704.arrived(c, if (approx) "You have reached the area of this property." else "You have arrived at your Landlordspaces destination.", target?.title.orEmpty()) }
    /** Ends the journey, or leaves the page where routes are chosen. */
    fun finish(c: Context) { load(c); stopAll(); stage = "idle"; unkeep() }
    private fun stopAll() { job?.cancel(); turn?.cancel(); clock?.cancel(); working = false; busy = false; engine = null; now = null; fix = null; status = ""; better = null; Voice704.off(); app?.let { NavService704.stop(it) } }

    // the destination of a journey that Android stopped is offered again; never where the person was
    private fun keep() { val t = target ?: return; app?.let { prefs(it).edit().putString("trip", JSONObject().put("key", t.key).put("title", t.title).put("area", t.area).put("lat", if (t.key.isEmpty()) end?.lat else null).put("lng", if (t.key.isEmpty()) end?.lng else null).put("mode", mode).put("t", System.currentTimeMillis()).toString()).apply() } }
    private fun unkeep() { app?.let { prefs(it).edit().remove("trip").apply() }; waiting = null }
    var waiting by mutableStateOf<MapTarget?>(null); private set
    fun recall(c: Context) { load(c); if (stage != "idle" || waiting != null) return; waiting = try { JSONObject(prefs(c).getString("trip", "") ?: "").takeIf { System.currentTimeMillis() - it.optLong("t") < 6 * 3600_000L }?.let { MapTarget(it.str("title"), "", it.str("area"), "", if (it.has("lat")) it.optDouble("lat") else null, if (it.has("lng")) it.optDouble("lng") else null, it.str("key")) } } catch (e: Exception) { null } }
    fun dropWaiting() = unkeep()

    /** Tests only: a page in a chosen state, without the internet and without Android's own location. */
    internal fun stageFor(c: Context, info: JSONObject, route: JSONObject?, t: MapTarget, at: Double = -1.0, there: Boolean = false, m: String = "drive") {
        load(c); stopAll(); target = t; mode = m; map = info.optJSONObject("map"); miles = false; missing = false; failed = false; note = route?.str("note").orEmpty(); card = info.optJSONObject("property")?.let { Card704(it) }; end = info.optJSONObject("property")?.optJSONObject("dest")?.let { ended(it) }; routes = emptyList(); sel = 0; stage = "plan"; from = null
        if (route != null) { take(route); from = routes[0].line.p[0]; fromName = "My location"; fromGps = true; times = mapOf(m to routes[0].seconds, "walk" to 1500.0) }
        if (at >= 0) { val e = Engine704(routes[0], m, words, false); engine = e; stage = "go"; val p = e.line.point(at); val a = Fix704(p.lat, p.lng, 8.0, 10.0, p.dir, 1000); e.update(a); fix = a; now = e.state(used = true); if (there) stage = "there" }
    }
}

// ---------------------------------------------------------------- the voice
/** The phone's own speech. Music becomes softer for the length of the sentence; during a phone call nothing is said. */
object Voice704 {
    private var tts: TextToSpeech? = null; private var ready = false; private var wait: (() -> Unit)? = null; private var ask: AudioFocusRequest? = null; private var n = 0
    var can by mutableStateOf(setOf("en")); private set; @Volatile var spoken = 0; private set
    private val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private fun locale(k: String): Locale = if (Locale.getDefault().language == k) Locale.getDefault() else when (k) { "fr" -> Locale.FRANCE; "es" -> Locale("es", "ES"); "pt" -> Locale("pt", "PT"); else -> Locale.UK }

    fun on(c: Context) { if (tts != null) return; try { val a = c.applicationContext; tts = TextToSpeech(a) { s -> if (s == TextToSpeech.SUCCESS) { ready = true; val t = tts ?: return@TextToSpeech
        try { t.setAudioAttributes(attr); can = setOf("en") + listOf("fr", "es", "pt").filter { t.isLanguageAvailable(Locale(it)) >= TextToSpeech.LANG_AVAILABLE } } catch (e: Exception) { }
        t.setOnUtteranceProgressListener(object : UtteranceProgressListener() { override fun onStart(id: String?) { spoken++ }; override fun onDone(id: String?) = quiet(a, id); @Deprecated("Deprecated in Java") override fun onError(id: String?) = quiet(a, id); override fun onError(id: String?, code: Int) = quiet(a, id); override fun onStop(id: String?, interrupted: Boolean) = quiet(a, id) }); wait?.invoke(); wait = null } } } catch (e: Exception) { tts = null } }
    private fun quiet(c: Context, id: String?) { if (id == "nav$n") try { ask?.let { (c.getSystemService(Context.AUDIO_SERVICE) as AudioManager).abandonAudioFocusRequest(it) }; ask = null } catch (e: Exception) { } }

    fun say(c: Context, text: String, lang: String, volume: Float) {
        on(c); if (!ready) { wait = { say(c, text, lang, volume) }; return }; val t = tts ?: return
        try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager; if (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION || am.mode == AudioManager.MODE_RINGTONE) return
            val r = ask ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attr).setOnAudioFocusChangeListener { x -> if (x == AudioManager.AUDIOFOCUS_LOSS) hush() }.build(); ask = r; if (am.requestAudioFocus(r) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
            if (t.setLanguage(locale(if (lang in can) lang else "en")) < TextToSpeech.LANG_AVAILABLE) t.setLanguage(Locale.US); n++; t.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1f)) }, "nav$n")
        } catch (e: Exception) { } // the words are on the screen as well
    }
    fun hush() { wait = null; try { tts?.stop() } catch (e: Exception) { } }
    fun off() { wait = null; val t = tts ?: return; tts = null; ready = false; try { t.stop(); t.shutdown() } catch (e: Exception) { } }
}

// ---------------------------------------------------------------- the service: positions and the notification, also with the phone locked
/** Runs only between Start and End. It is started while the app is on the screen, so Android's "location all the time" permission is not needed and is not asked for. */
class NavService704 : Service() {
    private var every = 0L; private var google: LocationCallback? = null; private var own: LocationListener? = null; private var googleAt = 0L
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        when (i?.action) { END -> { Trip704.finish(this); stopSelf(); return START_NOT_STICKY }; MUTE -> { Trip704.choose(this, voice = !Trip704.voice); return START_NOT_STICKY } }
        if (!Trip704.going) { stopSelf(); return START_NOT_STICKY }
        try { val n = note(this); if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, n) } catch (e: Exception) { stopSelf(); return START_NOT_STICKY }
        me = this; listen(1000); return START_NOT_STICKY
    }
    override fun onDestroy() { quiet(); if (me === this) me = null; super.onDestroy() }

    private fun quiet() { google?.let { try { LocationServices.getFusedLocationProviderClient(this).removeLocationUpdates(it) } catch (e: Exception) { } }; google = null; own?.let { try { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(it) } catch (e: Exception) { } }; own = null }
    private fun listen(ms: Long) {
        if (ms == every && (google != null || own != null)) return; quiet(); every = ms; val main = Looper.getMainLooper()
        try {
            val cb = object : LocationCallback() { override fun onLocationResult(r: LocationResult) { googleAt = SystemClock.elapsedRealtime(); r.locations.forEach { got(it) } } }; google = cb
            LocationServices.getFusedLocationProviderClient(this).requestLocationUpdates(LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, ms).setMinUpdateIntervalMillis(ms / 2).setMaxUpdateDelayMillis(0).build(), cb, main).addOnFailureListener { direct(ms) }
        } catch (e: SecurityException) { stopSelf(); return } catch (e: Throwable) { direct(ms) }
        android.os.Handler(main).postDelayed({ if (me === this && googleAt == 0L) direct(ms) }, 7000) // a phone without Google services reads its own GPS
    }
    private fun direct(ms: Long) { if (own != null) return; try { val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager; val l = object : LocationListener { override fun onLocationChanged(x: Location) { if (googleAt == 0L || SystemClock.elapsedRealtime() - googleAt > 6000) got(x) }; override fun onProviderEnabled(p: String) {}; override fun onProviderDisabled(p: String) {}; @Deprecated("Deprecated in Java") override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {} }
        own = l; lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, ms, 0f, l, Looper.getMainLooper()) } catch (e: Exception) { own = null } }

    private fun got(l: Location) {
        val t = l.elapsedRealtimeNanos / 1_000_000; if (SystemClock.elapsedRealtime() - t > 10_000) return // an old position says nothing about now
        val v = if (l.hasSpeed()) l.speed.toDouble() else null; Trip704.onFix(Fix704(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy.toDouble() else 50.0, v, if (l.hasBearing() && (v ?: 0.0) > 0.8) l.bearing.toDouble() else null, t))
        if (Trip704.going) listen(if (!Trip704.seen && (Trip704.now?.toStep ?: 0.0) > 2500) 3000 else 1000) else stopSelf() // far from the next turn with the phone in the pocket: the battery is spared
    }

    companion object {
        const val END = "com.landlordspaces.app.NAV_END"; const val MUTE = "com.landlordspaces.app.NAV_MUTE"; const val ID = 4741; private const val CH = "navigation"; private var me: NavService704? = null; private var last = ""; private var lastAt = 0L
        val running get() = me != null
        fun go(c: Context) { last = ""; try { ContextCompat.startForegroundService(c, Intent(c, NavService704::class.java)) } catch (e: Exception) { } }
        fun stop(c: Context) { try { c.stopService(Intent(c, NavService704::class.java)) } catch (e: Exception) { } }

        /** The notification follows the journey: at once at a new turn, otherwise at most every three seconds. */
        fun show(c: Context?) { if (c == null || me == null || !Trip704.going) return; val o = Trip704.now ?: return; val key = "${o.step}|${Trip704.voice}|${Trip704.status}"; val t = SystemClock.elapsedRealtime(); if (key == last && t - lastAt < 3000) return; last = key; lastAt = t; try { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(ID, note(c)) } catch (e: Exception) { } }
        private fun channel(c: Context) { (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(NotificationChannel(CH, "Navigation", NotificationManager.IMPORTANCE_LOW).apply { description = "The next turn, while you are navigating to a property"; lockscreenVisibility = Notification.VISIBILITY_PUBLIC }) }
        private fun open(c: Context) = PendingIntent.getActivity(c, 41, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("url", "/app-navigation"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        private fun act(c: Context, a: String, code: Int) = PendingIntent.getService(c, code, Intent(c, NavService704::class.java).setAction(a), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun note(c: Context): Notification { channel(c); val o = Trip704.now
            val title = if (o == null) "Navigation" else Trip704.dist(o.toStep) + " \u00b7 " + (if (o.next.turn == "arrive") "To your destination" else o.next.text); val text = Trip704.status.ifEmpty { if (o == null) "" else Core704.minutes(o.seconds) + " \u00b7 " + Trip704.dist(o.left) + " \u00b7 arrive " + Trip704.clock(o.seconds) }
            return NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt()).setContentTitle(title).setContentText(text).setLargeIcon(o?.let { Turn704.picture(it.next) }).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_NAVIGATION).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .setContentIntent(open(c)).addAction(0, if (Trip704.voice) "Mute" else "Voice on", act(c, MUTE, 43)).addAction(0, "End", act(c, END, 42)).build() }
        fun arrived(c: Context, text: String, title: String) { stop(c); if (Trip704.seen) return; if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(c, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            channel(c); try { NotificationManagerCompat.from(c).notify(ID + 1, NotificationCompat.Builder(c, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt()).setContentTitle(text).setContentText(title).setAutoCancel(true).setContentIntent(open(c)).build()) } catch (e: SecurityException) { } }
    }
}

/** The turn pictures: the same drawings as the website. */
object Turn704 {
    private val ART = mapOf("straight" to "M12 21V4M6 10l6-6 6 6", "left" to "M18 21v-8a3 3 0 0 0-3-3H5M10 5l-5 5 5 5", "slight-left" to "M15 21v-6L6 6M6 12V6h6", "sharp-left" to "M17 21V5L7 15M7 8v7h7", "keep-left" to "M13 21v-6L6 7M6 12V7h5M13 15l5-6", "ramp-left" to "M15 21v-6L6 6M6 12V6h6M19 21V4", "uturn" to "M18 21V9a5 5 0 0 0-10 0v8M4 13l4 4 4-4", "merge" to "M12 21v-7M12 14l-6-7M12 14V4M8 8l4-4 4 4",
        "roundabout" to "M12 21v-5M12 16a5 5 0 1 1 5-5M17 11h4M18.5 8.500L21 11l-2.500 2.500", "depart" to "M12 21V4M6 10l6-6 6 6", "arrive" to "M12 21s-6-6.500-6-11a6 6 0 0 1 12 0c0 4.500-6 11-6 11zM12 12a2 2 0 1 0 0-4 2 2 0 0 0 0 4z")
    fun data(t: String) = ART[t] ?: ART[t.replace("right", "left")] ?: ART.getValue("straight")
    fun flip(s: Step704) = s.turn == "right" || s.turn.endsWith("-right") || (s.leftSide && (s.turn == "uturn" || s.turn == "roundabout"))
    fun picture(s: Step704): Bitmap { val z = 144; val b = Bitmap.createBitmap(z, z, Bitmap.Config.ARGB_8888); val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = 0xFF0F766E.toInt(); c.drawRoundRect(0f, 0f, z.toFloat(), z.toFloat(), 34f, 34f, p); val path = androidx.core.graphics.PathParser.createPathFromPathData(data(s.turn)) ?: return b
        val k = z * .68f / 24f; val m = Matrix(); if (flip(s)) m.setValues(floatArrayOf(-1f, 0f, 24f, 0f, 1f, 0f, 0f, 0f, 1f)); m.postScale(k, k); m.postTranslate(z * .16f, z * .16f); path.transform(m); p.color = android.graphics.Color.WHITE; p.style = Paint.Style.STROKE; p.strokeWidth = 2.6f * k; p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND; c.drawPath(path, p); return b }
}
