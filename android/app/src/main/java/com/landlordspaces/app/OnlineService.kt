package com.landlordspaces.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * v3.30.6: the professional's Online switch works like ride-hailing apps. Once switched on it stays on (also after the app is
 * closed) until the professional switches it off, with a "You're online" notification that has a Go offline button.
 * While on, a background service tells the server every 30 seconds that this professional is available (with the phone's
 * location when location is allowed), so the matching engine can offer them jobs. New offers arrive as a loud notification
 * (high-priority push from the server, and this service also checks as a backup).
 */
object ProOnline {
    private const val PREFS = "ls_pro_online"
    /** The switch's state for every screen; true from the moment it is switched on until it is switched off. */
    val on = mutableStateOf(false)
    val note = mutableStateOf("")
    private var loaded = false

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun load(c: Context): Boolean { if (!loaded) { on.value = prefs(c).getBoolean("on", false); loaded = true }; return on.value }
    fun isOn(c: Context): Boolean = load(c)

    /** Switch on: remember it and start the background service (call while the app is on screen). */
    fun goOnline(c: Context) {
        prefs(c).edit().putBoolean("on", true).apply(); on.value = true; loaded = true; note.value = ""
        try { ContextCompat.startForegroundService(c, Intent(c, OnlineService::class.java)) } catch (e: Exception) { note.value = "Could not stay online in the background on this phone: " + (e.message ?: "") }
    }

    /** Switch off: forget it, stop the service and tell the server at once. */
    fun goOffline(c: Context, reason: String = "") {
        prefs(c).edit().putBoolean("on", false).apply(); on.value = false; loaded = true; note.value = reason
        try { c.stopService(Intent(c, OnlineService::class.java)) } catch (e: Exception) { }
        val app = c.applicationContext
        Thread { try { Session(app).callSite("POST", "/api/services/pro/beat", JSONObject().put("online", false)) } catch (e: Exception) { } }.start()
    }

    /** When the app comes to the front: if the switch was left on (for example after the phone restarted), carry on. */
    fun resume(c: Context) {
        if (!isOn(c)) return
        if (!Session(c).signedIn()) { goOffline(c); return }
        try { ContextCompat.startForegroundService(c, Intent(c, OnlineService::class.java)) } catch (e: Exception) { }
    }
}

class OnlineService : Service() {
    @Volatile private var running = false
    private var worker: Thread? = null
    private val seen = HashSet<Int>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { ProOnline.goOffline(this, "You went offline."); stopSelf(); return START_NOT_STICKY }
        if (!ProOnline.isOn(this)) { stopSelf(); return START_NOT_STICKY }
        try { foreground() } catch (e: Exception) { stopSelf(); return START_NOT_STICKY } // Android refused (for example started from the background)
        if (worker == null) {
            running = true
            worker = Thread { loop() }.apply { name = "ls-online"; isDaemon = true; start() }
        }
        return START_STICKY // if Android stops the service to free memory, it brings it back
    }

    override fun onDestroy() { running = false; worker?.interrupt(); worker = null; super.onDestroy() }

    private fun channels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CH_ONLINE, "Online for jobs", NotificationManager.IMPORTANCE_LOW).apply { description = "Shown while you are online for job offers" })
            nm.createNotificationChannel(NotificationChannel("urgent", "Urgent: payments and security", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    private fun openApp(path: String, code: Int): PendingIntent =
        PendingIntent.getActivity(this, code, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("url", path),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun foreground() {
        channels()
        val stop = PendingIntent.getService(this, 2, Intent(this, OnlineService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val withLoc = hasLocation(this)
        val n = NotificationCompat.Builder(this, CH_ONLINE)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt())
            .setContentTitle("You're online")
            .setContentText(if (withLoc) "Receiving job offers. Your location is shared while you are online." else "Receiving job offers.")
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openApp("/services/pro", 1))
            .addAction(0, "Go offline", stop)
            .build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(NOTE_ID, n, if (withLoc) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else startForeground(NOTE_ID, n)
    }

    private fun position(): Pair<Double, Double>? {
        if (!hasLocation(this)) return null
        var out: Pair<Double, Double>? = null
        val wait = CountDownLatch(1)
        android.os.Handler(android.os.Looper.getMainLooper()).post { try { locate(this) { f -> out = f.point; wait.countDown() } } catch (e: Exception) { wait.countDown() } }
        try { wait.await(20, TimeUnit.SECONDS) } catch (e: InterruptedException) { }
        return out
    }

    private fun loop() {
        val session = Session(applicationContext)
        var failures = 0
        while (running && ProOnline.isOn(this)) {
            try {
                if (!session.signedIn()) { ProOnline.goOffline(this, "Signed out, so you are offline."); stopSelf(); return }
                val b = JSONObject().put("online", true).put("sticky", true)
                position()?.let { b.put("lat", it.first).put("lng", it.second) }
                session.callSite("POST", "/api/services/pro/beat", b)
                failures = 0
                checkOffers(session)
            } catch (e: ApiError) {
                // The server says this person cannot be online (not a professional, identity not verified, signed out): switch off and say why.
                if (e.status in 400..499 && e.status != 429 && e.status != 408) {
                    ProOnline.goOffline(this, e.message ?: "You are offline.")
                    tell("You are offline", e.message ?: "Open the Pro console to go online again.")
                    stopSelf(); return
                }
                failures++
            } catch (e: Exception) { failures++ } // no connection: keep trying; the server keeps you online for a while
            try { Thread.sleep(if (failures == 0) BEAT_MS else minOf(BEAT_MS * 2, 15000L * failures)) } catch (e: InterruptedException) { return }
        }
    }

    /** Backup for push: a new offer rings once, with the same notification number the push uses, so it never shows twice. */
    private fun checkOffers(session: Session) {
        val j = try { session.callSite("GET", "/api/services/pro") } catch (e: Exception) { return }
        val offers = j.optJSONArray("offers") ?: return
        for (i in 0 until offers.length()) {
            val o = offers.optJSONObject(i) ?: continue
            val id = o.optInt("invite_id"); if (id == 0 || !seen.add(id)) continue
            if (o.optInt("seconds_left") <= 0) continue
            val title = (if (o.optString("mode") == "pick") "A client chose you: " else "New instant job: ") + o.optString("category")
            tell(title, o.optString("where") + " · tap to accept", urgent = true)
        }
    }

    private fun tell(title: String, body: String, urgent: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        channels()
        val n = NotificationCompat.Builder(this, if (urgent) "urgent" else CH_ONLINE)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt())
            .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setContentIntent(openApp("/services/pro", 3))
            .setPriority(if (urgent) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (urgent) NotificationCompat.CATEGORY_CALL else NotificationCompat.CATEGORY_STATUS)
            .build()
        try { NotificationManagerCompat.from(this).notify(if (urgent) "connect".hashCode() else NOTE_ID + 1, n) } catch (e: SecurityException) { }
    }

    companion object {
        const val ACTION_STOP = "com.landlordspaces.app.GO_OFFLINE"
        private const val CH_ONLINE = "online"
        private const val NOTE_ID = 4711
        private const val BEAT_MS = 30000L
    }
}
