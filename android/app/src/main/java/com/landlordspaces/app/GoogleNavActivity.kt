package com.landlordspaces.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.SupportNavigationFragment
import com.google.android.libraries.navigation.Waypoint

/** Turn-by-turn navigation with the Google Navigation SDK: live traffic, lanes and voice, inside the app.
 *  If Google cannot start (no key, no Google Play services, terms declined, no route), it closes with a reason and the
 *  app's own navigation takes over, so the journey is never left without guidance. */
class GoogleNavActivity : FragmentActivity() {
    private var navigator: Navigator? = null
    private var arrived = false
    private var started = false
    private var statusView: android.widget.TextView? = null
    private var skipView: android.widget.TextView? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    companion object {
        fun intent(c: Context, lat: Double, lng: Double, title: String, mode: String) = Intent(c, GoogleNavActivity::class.java)
            .putExtra("lat", lat).putExtra("lng", lng).putExtra("title", title).putExtra("mode", mode)
        const val REASON = "reason"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val box = FrameLayout(this).apply { id = android.view.View.generateViewId(); layoutParams = ViewGroup.LayoutParams(-1, -1) }
        val navBox = FrameLayout(this).apply { id = android.view.View.generateViewId() }
        box.addView(navBox, FrameLayout.LayoutParams(-1, -1))
        // Never a blank screen: say what is happening until Google's guidance is on screen.
        statusView = android.widget.TextView(this).apply {
            text = "Starting Google navigation…"; setTextColor(0xFFFFFFFF.toInt()); textSize = 15f; setPadding(48, 32, 48, 32)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xE60B3B37.toInt()); cornerRadius = 36f }
        }
        box.addView(statusView, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER))
        skipView = android.widget.TextView(this).apply {
            text = "Use Landlordspaces navigation now"; setTextColor(0xFF0F766E.toInt()); textSize = 15f; setPadding(48, 28, 48, 28)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = 36f; setStroke(3, 0xFF0F766E.toInt()) }
            setOnClickListener { quit("You chose Landlordspaces navigation.") }
        }
        box.addView(skipView, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.BOTTOM).apply { bottomMargin = 160 })
        setContentView(box)
        if (savedInstanceState == null) supportFragmentManager.beginTransaction().replace(navBox.id, SupportNavigationFragment.newInstance()).commitNow()
        if (!BuildConfig.GOOGLE_NAV) { quit("Google navigation is not set up in this build."); return }
        begin()
    }

    /** Where Google got to: shown on screen and in the message if it stops, so the cause is known. */
    private var stage = "Starting"
    private fun at(s: String) { stage = s; statusView?.text = "$s…" }
    private fun watchdog() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ if (!started && !isFinishing) quit("Google navigation stopped at: $stage.") }, 15_000)
    }

    private fun begin() {
        at("Checking Google's navigation terms")
        val accepted = try { NavigationApi.areTermsAccepted(application) } catch (e: Throwable) { true }
        if (accepted) { connect(); return }
        handler.removeCallbacksAndMessages(null) // no time limit while the person reads the terms
        at("Waiting for you to accept Google's navigation terms")
        try {
            NavigationApi.showTermsAndConditionsDialog(this, "Landlordspaces", "Google navigation", object : NavigationApi.OnTermsResponseListener {
                override fun onTermsResponse(ok: Boolean) { if (ok) connect() else quit("Google's navigation terms were not accepted.") }
            })
        } catch (e: Throwable) { connect() }
    }

    private fun connect() {
        at("Google is checking the Landlordspaces navigation key")
        watchdog()
        NavigationApi.getNavigator(this, object : NavigationApi.NavigatorListener {
            override fun onNavigatorReady(nav: Navigator) { navigator = nav; at("Planning the route"); watchdog(); route(nav) }
            override fun onError(code: Int) {
                quit(when (code) {
                    NavigationApi.ErrorCode.NOT_AUTHORIZED -> "Google did not accept the navigation key (check that Navigation SDK is enabled and the key's Android app and SHA-1 match)."
                    NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "Google's navigation terms were not accepted."
                    NavigationApi.ErrorCode.NETWORK_ERROR -> "No connection to Google."
                    NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "Location permission is needed."
                    else -> "Google navigation could not start (code $code)."
                })
            }
        })
    }

    private fun route(nav: Navigator) {
        val lat = intent.getDoubleExtra("lat", 0.0); val lng = intent.getDoubleExtra("lng", 0.0)
        val title = intent.getStringExtra("title").orEmpty().ifBlank { "Property" }
        val mode = when (intent.getStringExtra("mode")) {
            "walk" -> RoutingOptions.TravelMode.WALKING
            "bike" -> RoutingOptions.TravelMode.CYCLING
            else -> RoutingOptions.TravelMode.DRIVING
        }
        val wp = try { Waypoint.builder().setLatLng(lat, lng).setTitle(title).build() } catch (e: Exception) { quit("The property's position could not be used."); return }
        nav.addArrivalListener { arrived = true; nav.stopGuidance() }
        nav.setDestination(wp, RoutingOptions().travelMode(mode)).setOnResultListener { status ->
            when (status) {
                Navigator.RouteStatus.OK -> { started = true; statusView?.visibility = android.view.View.GONE; skipView?.visibility = android.view.View.GONE; nav.setAudioGuidance(Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE); nav.startGuidance() }
                Navigator.RouteStatus.NO_ROUTE_FOUND -> quit("Google found no route to this property.")
                Navigator.RouteStatus.NETWORK_ERROR -> quit("No connection to Google.")
                Navigator.RouteStatus.LOCATION_UNKNOWN -> quit("Your location is not known yet.")
                else -> quit("Google could not plan the route ($status).")
            }
        }
    }

    private fun quit(reason: String) {
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(REASON, reason))
        finish()
    }

    override fun onBackPressed() {
        setResult(Activity.RESULT_OK, Intent().putExtra("arrived", arrived))
        @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        navigator?.let { try { it.stopGuidance(); it.clearDestinations(); it.cleanup() } catch (e: Exception) { /* already closed */ } }
        navigator = null
        super.onDestroy()
    }
}
