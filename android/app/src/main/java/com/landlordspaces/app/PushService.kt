package com.landlordspaces.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.json.JSONObject
import java.util.Locale

/** Push notifications from the Landlordspaces server (Firebase Cloud Messaging). The server decides what is sent,
 *  following each member's own notification settings; the phone only shows it and opens the right page when tapped. */
object Push {
    private fun prefs(c: Context) = c.getSharedPreferences("ls_push", Context.MODE_PRIVATE)

    /** True once the server has confirmed it can push to this phone: the 15-minute background check then stays quiet, so nothing shows twice. */
    fun live(c: Context): Boolean = prefs(c).getBoolean("live", false)

    fun channels(c: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("messages", "Messages", NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel("general", "Alerts and updates", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel("urgent", "Urgent: payments and security", NotificationManager.IMPORTANCE_HIGH))
    }

    /** Tells the server which phone this is and its push token. Safe to call often. */
    fun register(c: Context, session: Session, token: String? = null) {
        if (!session.signedIn()) return
        val send: (String) -> Unit = { t ->
            Thread {
                try {
                    val body = JSONObject().put("device_id", session.deviceId).put("fcm_token", t)
                        .put("device_name", (Build.MANUFACTURER + " " + Build.MODEL).trim().take(80))
                        .put("app_version", BuildConfig.VERSION_NAME).put("locale", Locale.getDefault().toLanguageTag())
                    val r = session.call("POST", "/devices", body)
                    prefs(c).edit().putBoolean("live", r.optBoolean("push_enabled") && t.isNotEmpty()).putString("token", t).apply()
                } catch (e: Exception) { /* tried again on the next start */ }
            }.start()
        }
        if (token != null) { send(token); return }
        try {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { t -> send(t ?: "") }.addOnFailureListener { send("") }
        } catch (e: Exception) { send("") }
    }

    fun forget(c: Context) { prefs(c).edit().clear().apply() }
}

class PushService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        Push.register(applicationContext, Session(applicationContext), token)
    }

    /** With the app open, Android does not show the notification by itself, so it is shown here. */
    override fun onMessageReceived(msg: RemoteMessage) {
        val n = msg.notification
        val title = n?.title ?: msg.data["title"] ?: "Landlordspaces"
        val body = n?.body ?: msg.data["body"] ?: return
        val url = msg.data["url"] ?: "/account"
        val channel = n?.channelId ?: (if (msg.data["type"] == "message") "messages" else "general")
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        Push.channels(this)
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra("url", url)
        val id = (msg.data["tag"] ?: url).hashCode()
        val pi = PendingIntent.getActivity(this, id, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val note = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat).setColor(0xFF0F766E.toInt())
            .setContentTitle(title).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true).setContentIntent(pi)
            .setPriority(if (channel == "general") NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(this).notify(id, note)
    }
}
