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
        setContentView(box)
        if (savedInstanceState == null) supportFragmentManager.beginTransaction().replace(navBox.id, SupportNavigationFragment.newInstance()).commitNow()
        // If Google has not started guiding within 25 seconds, hand over to the app's own navigation.
        handler.postDelayed({ if (!started && !isFinishing) quit("Google navigation did not start in time (the key may not be approved for Navigation SDK yet).") }, 25_000)
        if (!BuildConfig.GOOGLE_NAV) { quit("Google navigation is not set up in this build."); return }
        NavigationApi.getNavigator(this, object : NavigationApi.NavigatorListener {
            override fun onNavigatorReady(nav: Navigator) { navigator = nav; statusView?.text = "Planning the route…"; route(nav) }
            override fun onError(code: Int) {
                quit(when (code) {
                    NavigationApi.ErrorCode.NOT_AUTHORIZED -> "Google did not accept the navigation key."
                    NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "Google's navigation terms were not accepted."
                    NavigationApi.ErrorCode.NETWORK_ERROR -> "No connection to Google."
                    NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "Location permission is needed."
                    else -> "Google navigation could not start ($code)."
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
                Navigator.RouteStatus.OK -> { started = true; statusView?.visibility = android.view.View.GONE; nav.setAudioGuidance(Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE); nav.startGuidance() }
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
