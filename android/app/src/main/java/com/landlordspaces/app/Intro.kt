package com.landlordspaces.app

import android.provider.Settings

/** What has happened in this run of the app. */
object Launch {
    /** True once the person has signed in during this run of the app. */
    var signedIn = false
    /** The welcome screen was passed in this run of the app (turning the phone does not bring it back). */
    var welcomed = false
    /** A short message for the sign-in screen, such as "Your session has ended". */
    var notice = ""
    /** When the app last went to the background (for the fingerprint re-check). */
    var awayAt = 0L
}

/** People who turned animations off in Android's settings get a still picture instead of the film. */
fun reducedMotion(context: android.content.Context): Boolean = try {
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
} catch (e: Exception) { false }
