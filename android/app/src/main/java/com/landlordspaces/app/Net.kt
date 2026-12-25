package com.landlordspaces.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * v3.30.19: what the phone itself says about its connection. Before this, every failed call was reported as "no internet",
 * even when the phone was online and only one answer had been slow or lost.
 */
object Net {
    private var cm: ConnectivityManager? = null
    private val backAt = MutableStateFlow(0)
    /** Goes up each time the phone gets a working connection, so a page that failed can load again by itself. */
    val back: StateFlow<Int> = backAt

    @Synchronized
    fun start(c: Context) {
        if (cm != null) return
        val m = c.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        cm = m
        try {
            m.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { backAt.value += 1 }
            })
        } catch (e: Exception) { }
    }

    /** False only when the phone reports no network at all. When it cannot be known, true. */
    fun online(): Boolean {
        val m = cm ?: return true
        return try { m.getNetworkCapabilities(m.activeNetwork ?: return false)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ?: false } catch (e: Exception) { true }
    }

    /** The words for a call that got no answer. They name the internet only when the phone really has none. */
    fun why(e: Throwable, phoneOnline: Boolean = online()): String = when {
        e !is java.io.IOException -> "Something went wrong. Please try again."
        !phoneOnline -> "No connection. Check your internet and try again."
        e is java.net.SocketTimeoutException -> "Landlordspaces is taking too long to answer. Please try again."
        e is javax.net.ssl.SSLException -> "A secure connection could not be made. Check your phone's date and time, or try another network."
        e is java.net.UnknownHostException -> "Your network could not find Landlordspaces. Try again, or switch between Wi-Fi and mobile data."
        else -> "We could not reach Landlordspaces just now. Please try again."
    }

    /** One more try is safe for a read whose answer was lost on the way. Never for a change (it may have been done), nor with no network. */
    fun again(method: String, e: java.io.IOException, tries: Int, phoneOnline: Boolean = online()): Boolean =
        method == "GET" && tries < 1 && phoneOnline && e !is java.net.SocketTimeoutException && e !is javax.net.ssl.SSLException

    /** The public homepage without anything about the member who was signed in, so it can stay on the phone after signing out. */
    fun publicHome(text: String): String? = try {
        fun strip(v: Any?) {
            when (v) {
                is org.json.JSONObject -> { if (v.has("saved")) v.put("saved", false); v.keys().asSequence().toList().forEach { strip(v.opt(it)) } }
                is org.json.JSONArray -> for (i in 0 until v.length()) strip(v.opt(i))
            }
        }
        org.json.JSONObject(text).also { strip(it); it.put("signed_in", false); it.put("near_you", false); it.put("area", "") }.toString()
    } catch (e: Exception) { null }
}
