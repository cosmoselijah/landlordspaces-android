package com.landlordspaces.app

// v3.30.11: professional services are open before signing in. What the visitor fills in is kept on this phone for 24 hours and opens
// again right after signing in or creating an account, with only the last tap left. Nothing is sent or paid before that tap.

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

object SvcDraft {
    /** True from the moment a visitor saves a booking until the app is closed: the email and location steps wait so nothing interrupts it. */
    var live by mutableStateOf(false)
    private fun p(c: Context) = c.getSharedPreferences("ls_svc_draft", Context.MODE_PRIVATE)
    fun save(c: Context, d: JSONObject) { live = true; p(c).edit().putString("d", d.toString()).putLong("t", System.currentTimeMillis()).apply() }
    fun load(c: Context): JSONObject? {
        val s = p(c).getString("d", null) ?: return null
        if (System.currentTimeMillis() - p(c).getLong("t", 0) > 24 * 3600_000L) { clear(c); return null }
        live = true
        return runCatching { JSONObject(s) }.getOrNull()
    }
    fun clear(c: Context) = p(c).edit().clear().apply()
}

