package com.landlordspaces.app

// v3.30.25 (phase 666): the exact-location detector. A beaming button on every tab, one tap from the notification shade (a tile and an
// optional live notification), with or without internet and with or without an account. The satellites give the position, so no network is
// needed. Readings stay on this phone; the website receives a position only when the person saves it.

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.GnssStatus
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** One reading. acc: the phone's own estimate in metres (the true position is inside that circle about two times in three). at: elapsed time, so a wrong clock changes nothing. */
data class Spot(val lat: Double, val lng: Double, val acc: Float, val alt: Double?, val at: Long, val gps: Boolean, val fake: Boolean = false)

object SpotMath {
    fun six(v: Double): String = String.format(Locale.US, "%.6f", v)
    fun pair(s: Spot): String = six(s.lat) + ", " + six(s.lng)
    fun metres(a: Spot, b: Spot): Double {
        val r = Math.PI / 180; val h = Math.pow(Math.sin((b.lat - a.lat) * r / 2), 2.0) + Math.cos(a.lat * r) * Math.cos(b.lat * r) * Math.pow(Math.sin((b.lng - a.lng) * r / 2), 2.0)
        return 2 * 6371008.8 * Math.asin(Math.min(1.0, Math.sqrt(h)))
    }
    /** Keep the sharper reading while the phone stands still; follow at once when it moves. A held reading loses 1.5 m of trust every second. */
    fun better(held: Spot?, n: Spot): Boolean {
        if (held == null) return true
        val trust = held.acc + 1.5f * ((n.at - held.at).coerceAtLeast(0) / 1000f)
        return n.acc <= trust || metres(held, n) > held.acc + n.acc
    }
    fun dms(s: Spot): String {
        fun part(v: Double, pos: String, neg: String): String { val t = (abs(v) * 360000).roundToLong(); return "${t / 360000}°${String.format(Locale.US, "%02d", t / 6000 % 60)}′${String.format(Locale.US, "%05.2f", t % 6000 / 100.0)}″" + if (v >= 0) pos else neg }
        return part(s.lat, "N", "S") + "  " + part(s.lng, "E", "W")
    }
    private fun Double.roundToLong(): Long = Math.round(this)
    /** Google's open Plus Code, worked out on the phone: a short address for a place that has none. Google Maps understands it. */
    fun plus(s: Spot): String {
        val abc = "23456789CFGHJMPQRVWX"
        var a = floor((s.lat + 90) * 8000 + 1e-6).toLong().coerceIn(0, 180L * 8000 - 1); var b = floor((s.lng + 180) * 8000 + 1e-6).toLong().mod(360L * 8000)
        val c = StringBuilder(); repeat(5) { c.insert(0, "" + abc[(a % 20).toInt()] + abc[(b % 20).toInt()]); a /= 20; b /= 20 }
        return c.substring(0, 8) + "+" + c.substring(8)
    }
    fun acc(m: Float): String = "±" + (if (m < 10) String.format(Locale.US, "%.1f", m) else m.roundToInt().toString()) + " m"
    fun ago(s: Spot, now: Long = SystemClock.elapsedRealtime()): Int = ((now - s.at) / 1000).toInt().coerceAtLeast(0)
    fun link(s: Spot): String = "https://www.google.com/maps?q=" + six(s.lat) + "," + six(s.lng)
    fun message(s: Spot): String = "My exact location: " + pair(s) + " (" + acc(s.acc) + ")\nPlus Code: " + plus(s) + "\n" + link(s)
}

/** Reads the position while somebody is looking (a screen, the live notification) and stops when nobody is. */
object SpotFinder {
    val spot = MutableStateFlow<Spot?>(null)
    /** idle | searching | locked | denied | rough (only the approximate position is allowed) | off (location is switched off on the phone) */
    val state = MutableStateFlow("idle")
    /** Satellites used and seen. */
    val sats = MutableStateFlow(Pair(0, 0))
    private val users = HashSet<String>()
    private var gnss: GnssStatus.Callback? = null
    private val listener = object : LocationListener {
        override fun onLocationChanged(l: Location) = take(l)
        override fun onProviderEnabled(provider: String) { }
        override fun onProviderDisabled(provider: String) { }
        @Deprecated("Needed by Android 8 and 9") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) { }
    }

    fun fine(c: Context) = ContextCompat.checkSelfPermission(c, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    private fun manager(c: Context) = c.applicationContext.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    private fun on(m: LocationManager, p: String) = try { m.isProviderEnabled(p) } catch (e: Exception) { false }

    private fun of(l: Location): Spot = Spot(l.latitude, l.longitude, if (l.hasAccuracy()) l.accuracy else 999f, if (l.hasAltitude()) l.altitude else null, l.elapsedRealtimeNanos / 1_000_000, l.provider == LocationManager.GPS_PROVIDER,
        if (Build.VERSION.SDK_INT >= 31) l.isMock else @Suppress("DEPRECATION") l.isFromMockProvider)

    fun take(l: Location) { if (l.latitude == 0.0 && l.longitude == 0.0) return; feed(of(l)) }
    fun feed(n: Spot) {
        if (SpotMath.better(spot.value, n)) spot.value = n
        val s = spot.value ?: return
        state.value = if (s.acc <= 20f) "locked" else if (state.value == "rough") "rough" else "searching"
    }

    /** Call on the main thread. Safe to call again, for example after location was switched on. */
    @SuppressLint("MissingPermission")
    fun start(c: Context, who: String) {
        users.add(who); val m = manager(c)
        if (!hasLocation(c)) { state.value = "denied"; return }
        val list = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER) + (if (Build.VERSION.SDK_INT >= 31) listOf(LocationManager.FUSED_PROVIDER) else emptyList())
        val live = list.filter { on(m, it) && (it != LocationManager.GPS_PROVIDER || fine(c)) }
        if (live.isEmpty()) { state.value = "off"; return }
        try { m.removeUpdates(listener) } catch (e: Exception) { }
        val held = spot.value?.takeIf { SpotMath.ago(it) < 120 }; spot.value = held
        state.value = if (!fine(c)) "rough" else if (held != null && held.acc <= 20f) "locked" else "searching"
        for (p in live) try {
            m.getLastKnownLocation(p)?.let { if (SpotMath.ago(of(it)) < 60) take(it) }
            m.requestLocationUpdates(p, if (p == LocationManager.NETWORK_PROVIDER) 5000L else 1000L, 0f, listener, Looper.getMainLooper())
        } catch (e: Exception) { }
        if (gnss == null && fine(c)) try {
            val cb = object : GnssStatus.Callback() { override fun onSatelliteStatusChanged(s: GnssStatus) { var used = 0; for (i in 0 until s.satelliteCount) if (s.usedInFix(i)) used++; sats.value = Pair(used, s.satelliteCount) } }
            if (m.registerGnssStatusCallback(cb, Handler(Looper.getMainLooper()))) gnss = cb
        } catch (e: Exception) { }
    }

    fun stop(c: Context, who: String) {
        if (!users.remove(who) || users.isNotEmpty()) return
        val m = manager(c); try { m.removeUpdates(listener) } catch (e: Exception) { }
        gnss?.let { try { m.unregisterGnssStatusCallback(it) } catch (e: Exception) { } }; gnss = null; sats.value = Pair(0, 0); state.value = "idle"
    }
}

/** What the person chose, and a position waiting to be saved (kept while they sign in). */
object SpotKeep {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("ls_spot", Context.MODE_PRIVATE)
    val live = MutableStateFlow(false)
    fun load(c: Context): Boolean { live.value = p(c).getBoolean("live", false); return live.value }
    fun set(c: Context, on: Boolean) { p(c).edit().putBoolean("live", on).putBoolean("offered", true).apply(); live.value = on }
    fun offered(c: Context) = p(c).getBoolean("offered", false)
    fun offerDone(c: Context) { p(c).edit().putBoolean("offered", true).apply() }
    fun hold(c: Context, s: Spot, name: String = "", note: String = "") { p(c).edit().putString("held", JSONObject().put("lat", s.lat).put("lng", s.lng).put("acc", s.acc.toDouble()).put("name", name).put("note", note).toString()).apply() }
    fun held(c: Context): JSONObject? = try { p(c).getString("held", null)?.let { JSONObject(it) } } catch (e: Exception) { null }
    fun drop(c: Context) { p(c).edit().remove("held").apply() }

    fun turnOn(c: Context) { set(c, true); start(c) }
    fun turnOff(c: Context) { set(c, false); try { c.stopService(Intent(c, SpotService::class.java)) } catch (e: Exception) { } }
    /** Android only lets this start while the app is on the screen, so it carries on each time the app or the tile is opened (also after the phone restarted). */
    fun start(c: Context) { if (!load(c) || !hasLocation(c)) return; try { ContextCompat.startForegroundService(c, Intent(c, SpotService::class.java)) } catch (e: Exception) { } }

    fun copy(c: Context, s: Spot) { try { (c.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Exact location", SpotMath.pair(s))); Toast.makeText(c, "Copied " + SpotMath.pair(s), Toast.LENGTH_SHORT).show() } catch (e: Exception) { } }
    fun share(c: Context, s: Spot) { try { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, SpotMath.message(s)), "Share this location").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { } }

    /** Saves to the account; without a connection it waits in the app's outbox and goes by itself later. Null when it worked, otherwise what went wrong. */
    fun save(c: Context, session: Session, lat: Double, lng: Double, acc: Double, name: String, note: String): Pair<Boolean, String> {
        val b = JSONObject().put("lat", lat).put("lng", lng).put("accuracy", acc).put("name", name.trim()).put("note", note.trim())
        return try { session.callSite("POST", "/api/coords/save", b); drop(c); Pair(true, "Saved to your account.") }
        catch (e: ApiError) { if (e.status in 400..499) Pair(false, e.message ?: "It could not be saved.") else { session.enqueue("POST", "/api/coords/save", b); drop(c); Pair(true, "Saved on this phone. It goes to your account shortly.") } }
        catch (e: Exception) { session.enqueue("POST", "/api/coords/save", b); drop(c); Pair(true, "Saved on this phone. It goes to your account when you are online.") }
    }
}

/** The live notification: the coordinates themselves, kept current while the screen is on. The satellites rest while it is off. */
class SpotService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var going = false
    private var last = ""
    private val screen = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_SCREEN_OFF) SpotFinder.stop(this@SpotService, "note") else SpotFinder.start(this@SpotService, "note") } }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            STOP -> { SpotKeep.turnOff(this); stopSelf(); return START_NOT_STICKY }
            COPY -> { SpotFinder.spot.value?.let { SpotKeep.copy(this, it) }; if (going) return START_STICKY }
        }
        if (!SpotKeep.load(this) || !hasLocation(this)) { stopSelf(); return START_NOT_STICKY }
        try { val n = note(); if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(ID, n) }
        catch (e: Exception) { stopSelf(); return START_NOT_STICKY } // not allowed from the background: it carries on when the app is opened
        if (!going) {
            going = true; SpotFinder.start(this, "note")
            registerReceiver(screen, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
            scope.launch { while (true) { show(); delay(2000) } }
        }
        return START_STICKY
    }
    override fun onDestroy() { if (going) try { unregisterReceiver(screen) } catch (e: Exception) { }; going = false; scope.cancel(); SpotFinder.stop(this, "note"); super.onDestroy() }

    private fun open(code: Int, share: Boolean = false) = PendingIntent.getActivity(this, code, Intent(this, SpotActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("share", share), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun self(code: Int, act: String) = PendingIntent.getService(this, code, Intent(this, SpotService::class.java).setAction(act), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    private fun words(): Pair<String, String> {
        val s = SpotFinder.spot.value; val st = SpotFinder.state.value
        return when {
            st == "off" -> Pair("Location is switched off", "Turn on Location on your phone to see your coordinates")
            s == null -> Pair("Finding your exact location…", "Clearer near a window or outside")
            else -> Pair(SpotMath.pair(s), (if (SpotMath.ago(s) > 30) "Last found ${SpotMath.ago(s)} s ago" else if (st == "locked") "Locked" else "Getting sharper") + ", " + SpotMath.acc(s.acc) + ". Plus Code " + SpotMath.plus(s))
        }
    }
    private fun note(): android.app.Notification {
        if (Build.VERSION.SDK_INT >= 26) getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH, "Exact location", NotificationManager.IMPORTANCE_LOW).apply { description = "Your coordinates, live, while you have switched this on"; setShowBadge(false) })
        val (t, x) = words(); val b = NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt()).setContentTitle(t).setContentText(x).setStyle(NotificationCompat.BigTextStyle().bigText(x))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true).setShowWhen(false).setCategory(NotificationCompat.CATEGORY_STATUS).setContentIntent(open(61))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(NotificationCompat.Builder(this, CH).setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt()).setContentTitle("Exact location is on").setContentText("Unlock your phone to see it").build())
        if (Build.VERSION.SDK_INT >= 31) b.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        if (SpotFinder.spot.value != null) b.addAction(0, "Copy", self(62, COPY)).addAction(0, "Share", open(63, true))
        return b.addAction(0, "Turn off", self(64, STOP)).build()
    }
    private fun show() {
        val w = words().toString(); if (w == last) return; last = w
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        try { NotificationManagerCompat.from(this).notify(ID, note()) } catch (e: SecurityException) { }
    }
    companion object { const val STOP = "com.landlordspaces.app.SPOT_OFF"; const val COPY = "com.landlordspaces.app.SPOT_COPY"; private const val CH = "spot"; private const val ID = 4721 }
}

/** The tile beside Wi-Fi and Bluetooth: swipe down, one tap, the exact coordinates. */
class SpotTile : TileService() {
    override fun onStartListening() {
        super.onStartListening(); SpotKeep.load(this)
        val t = qsTile ?: return; val s = SpotFinder.spot.value?.takeIf { SpotKeep.live.value && SpotMath.ago(it) < 120 }
        t.label = "Exact location"; t.state = if (SpotKeep.live.value) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (s != null) SpotMath.pair(s) else "Tap to find"
        t.updateTile()
    }
    override fun onClick() { super.onClick(); if (isLocked) unlockAndRun { go() } else go() }
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun go() {
        val i = Intent(this, SpotActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 65, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)) else @Suppress("DEPRECATION") startActivityAndCollapse(i) } catch (e: Exception) { }
    }
}

/** The small card the tile and the notification open, over whatever is on the screen. */
class SpotActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        SpotKeep.start(this)
        if (intent.getBooleanExtra("share", false)) SpotFinder.spot.value?.let { SpotKeep.share(this, it); finish(); return }
        setContent { LsTheme { SpotQuick(onClose = { finish() }) {
            SpotFinder.spot.value?.let { s -> SpotKeep.hold(this, s) }
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("url", "/account/coordinates")); finish()
        } } }
    }
}
