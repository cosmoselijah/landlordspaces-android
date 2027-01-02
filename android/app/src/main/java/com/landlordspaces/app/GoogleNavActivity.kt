package com.landlordspaces.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.fragment.app.FragmentActivity
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.SupportNavigationFragment
import com.google.android.libraries.navigation.TermsAndConditionsUIParams
import com.google.android.libraries.navigation.Waypoint

/** Turn-by-turn navigation with the Google Navigation SDK: live traffic, lanes and voice, inside the app.
 *  If Google cannot start (no key, no Google Play services, terms declined, no route), it closes with a reason and the
 *  app's own navigation takes over, so the journey is never left without guidance.
 *
 *  v3.25.0, the order Google needs, so it can never hang on "Waiting for you to accept Google's navigation terms":
 *   1. precise location (ACCESS_FINE_LOCATION) is granted, asked for here if it is not;
 *   2. only once this screen is resumed: the terms are checked, and Google's own terms dialog is shown over a light screen
 *      (no full-screen cover in front of it). If the dialog does not appear within 3 s, the app's navigation takes over;
 *   3. NavigationApi.getNavigator(activity, listener). An error is logged with its name and code, said in one line, and the
 *      app's navigation takes over within 2.5 s. Any other step that does not finish within 12 s does the same. */
class GoogleNavActivity : FragmentActivity() {
    private var navigator: Navigator? = null
    private var arrived = false
    private var started = false
    private var begun = false
    private var finishing = false
    private var termsOpen = false
    private var statusView: android.widget.TextView? = null
    private var skipView: android.widget.TextView? = null
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    companion object {
        fun intent(c: Context, lat: Double, lng: Double, title: String, mode: String) = Intent(c, GoogleNavActivity::class.java)
            .putExtra("lat", lat).putExtra("lng", lng).putExtra("title", title).putExtra("mode", mode)
        const val REASON = "reason"
        private const val TAG = "LSNav"
        private const val STUCK_MS = 12_000L   // was 60 s: a step that has not finished by now will not finish
        private const val SWITCH_MS = 2_500L   // after an error: long enough to read the line, then the app's navigation
        fun codeName(code: Int): String = when (code) {
            NavigationApi.ErrorCode.NOT_AUTHORIZED -> "NOT_AUTHORIZED"
            NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "TERMS_NOT_ACCEPTED"
            NavigationApi.ErrorCode.NETWORK_ERROR -> "NETWORK_ERROR"
            NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "LOCATION_PERMISSION_MISSING"
            else -> "UNKNOWN_$code"
        }
    }

    private val askLocation = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) terms() else fail("Precise location is needed for Google navigation — switching to Landlordspaces navigation.", "LOCATION_PERMISSION_MISSING (declined)")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A light screen with dark status-bar icons (clock, signal, battery readable) until Google's guidance is on screen.
        window.statusBarColor = 0xFFFFFFFF.toInt()
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = true
        val box = FrameLayout(this).apply { id = android.view.View.generateViewId(); layoutParams = ViewGroup.LayoutParams(-1, -1); setBackgroundColor(0xFFF4F8F7.toInt()) }
        val navBox = FrameLayout(this).apply { id = android.view.View.generateViewId() }
        box.addView(navBox, FrameLayout.LayoutParams(-1, -1))
        // a small card, not a cover: Google's terms dialog shows above it
        statusView = android.widget.TextView(this).apply {
            text = "Starting Google navigation…"; setTextColor(0xFF0B3B37.toInt()); textSize = 15f; setPadding(48, 32, 48, 32)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = 36f; setStroke(2, 0x330F766E) }
            elevation = 6f
        }
        box.addView(statusView, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER).apply { leftMargin = 48; rightMargin = 48 })
        skipView = android.widget.TextView(this).apply {
            text = "Use Landlordspaces navigation now"; setTextColor(0xFF0F766E.toInt()); textSize = 15f; setPadding(48, 28, 48, 28)
            background = android.graphics.drawable.GradientDrawable().apply { setColor(0xFFFFFFFF.toInt()); cornerRadius = 36f; setStroke(3, 0xFF0F766E.toInt()) }
            setOnClickListener { quit("You chose Landlordspaces navigation.") }
        }
        box.addView(skipView, FrameLayout.LayoutParams(-2, -2, android.view.Gravity.CENTER_HORIZONTAL or android.view.Gravity.BOTTOM).apply { bottomMargin = 160 })
        // from Android 15 a screen runs behind the clock and the phone's own buttons: keep Google's guidance clear of both
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(box) { v, i ->
            val b = i.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom); i
        }
        setContentView(box)
        onBackPressedDispatcher.addCallback(this, back)
        if (savedInstanceState == null) supportFragmentManager.beginTransaction().replace(navBox.id, SupportNavigationFragment.newInstance()).commitNow()
        if (!BuildConfig.GOOGLE_NAV) { quit("Google navigation is not set up in this build."); return }
        if (BuildConfig.DEBUG) Log.i(TAG, "package=$packageName signing SHA-1=${signingSha1()} (must match the key's Android restriction in Google Cloud)")
    }

    override fun onResume() {
        super.onResume()
        // Google's terms dialog and getNavigator need a resumed activity; start once, after the first frame
        if (!begun && !finishing && BuildConfig.GOOGLE_NAV) { begun = true; handler.post { begin() } }
    }

    /** Where Google got to: shown on screen and in the message if it stops, so the cause is known. */
    private var stage = "Starting"
    private fun at(s: String) { stage = s; statusView?.text = "$s…" }
    private fun watchdog() {
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed({ if (!started && !termsOpen && !isFinishing) fail("Google navigation did not start in time — switching to Landlordspaces navigation.", "STUCK at: $stage") }, STUCK_MS)
    }

    private fun begin() {
        at("Checking location permission")
        watchdog()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            handler.removeCallbacksAndMessages(null) // the person answers the permission question in their own time
            at("Allow precise location to use Google navigation")
            askLocation.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            return
        }
        terms()
    }

    private fun terms() {
        if (finishing) return
        at("Checking Google's navigation terms")
        watchdog()
        val accepted = try { NavigationApi.areTermsAccepted(application) } catch (e: Throwable) { Log.w(TAG, "areTermsAccepted failed: ${e.message}"); false }
        if (accepted) { connect(); return }
        at("Please accept Google's navigation terms")
        termsOpen = true
        handler.removeCallbacksAndMessages(null) // no time limit while the person reads the terms…
        try {
            val ui = TermsAndConditionsUIParams.builder()
                .setBackgroundColor(0xFFFFFFFF.toInt()).setTitleColor(0xFF0B3B37.toInt()).setMainTextColor(0xFF334155.toInt())
                .setAcceptButtonTextColor(0xFF0F766E.toInt()).setCancelButtonTextColor(0xFF64748B.toInt()).build()
            NavigationApi.showTermsAndConditionsDialog(this, "Landlordspaces", "Google navigation", ui, object : NavigationApi.OnTermsResponseListener {
                override fun onTermsResponse(ok: Boolean) {
                    termsOpen = false
                    if (ok) connect() else fail("Google's navigation terms were not accepted — switching to Landlordspaces navigation.", "TERMS_NOT_ACCEPTED (declined)")
                }
            }, com.google.android.libraries.navigation.TermsAndConditionsCheckOption.ENABLED)
        } catch (e: Throwable) {
            termsOpen = false
            fail("Google's navigation terms could not be shown — switching to Landlordspaces navigation.", "terms dialog: ${e.javaClass.simpleName}: ${e.message}")
            return
        }
        // …but it must actually be on screen: a dialog over this screen takes the window focus. If it never appeared, do not wait.
        handler.postDelayed({ if (termsOpen && hasWindowFocus() && !isFinishing) { termsOpen = false; fail("Google's navigation terms did not open — switching to Landlordspaces navigation.", "terms dialog not shown") } }, 3_000)
    }

    private fun connect() {
        if (finishing) return
        at("Google is checking the Landlordspaces navigation key")
        watchdog()
        NavigationApi.getNavigator(this, object : NavigationApi.NavigatorListener {
            override fun onNavigatorReady(nav: Navigator) { navigator = nav; at("Planning the route"); watchdog(); route(nav) }
            override fun onError(code: Int) {
                val name = codeName(code)
                Log.e(TAG, "getNavigator error $name ($code) package=$packageName")
                fail(when (code) {
                    NavigationApi.ErrorCode.NOT_AUTHORIZED -> "Google Navigation unavailable — switching to Landlordspaces navigation."
                    NavigationApi.ErrorCode.TERMS_NOT_ACCEPTED -> "Google's navigation terms were not accepted — switching to Landlordspaces navigation."
                    NavigationApi.ErrorCode.NETWORK_ERROR -> "No connection to Google — switching to Landlordspaces navigation."
                    NavigationApi.ErrorCode.LOCATION_PERMISSION_MISSING -> "Precise location is needed for Google navigation — switching to Landlordspaces navigation."
                    else -> "Google navigation could not start — switching to Landlordspaces navigation."
                }, "$name ($code)")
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
        val wp = try { Waypoint.builder().setLatLng(lat, lng).setTitle(title).build() } catch (e: Exception) { fail("The property's position could not be used — switching to Landlordspaces navigation.", "waypoint: ${e.message}"); return }
        nav.addArrivalListener { arrived = true; nav.stopGuidance() }
        nav.setDestination(wp, RoutingOptions().travelMode(mode)).setOnResultListener { status ->
            when (status) {
                Navigator.RouteStatus.OK -> {
                    started = true; handler.removeCallbacksAndMessages(null)
                    statusView?.visibility = android.view.View.GONE; skipView?.visibility = android.view.View.GONE
                    nav.setAudioGuidance(Navigator.AudioGuidance.VOICE_ALERTS_AND_GUIDANCE); nav.startGuidance()
                }
                Navigator.RouteStatus.NO_ROUTE_FOUND -> fail("Google found no route to this property — switching to Landlordspaces navigation.", "RouteStatus $status")
                Navigator.RouteStatus.NETWORK_ERROR -> fail("No connection to Google — switching to Landlordspaces navigation.", "RouteStatus $status")
                Navigator.RouteStatus.LOCATION_UNKNOWN -> fail("Your location is not known yet — switching to Landlordspaces navigation.", "RouteStatus $status")
                else -> fail("Google could not plan the route — switching to Landlordspaces navigation.", "RouteStatus $status")
            }
        }
    }

    /** Say why in one line, log the exact cause, and hand over to the app's navigation within 2.5 s. Debug builds also show the
     *  package name, the signing SHA-1 and the error code, so key, SHA-1 and billing problems are obvious at once. */
    private fun fail(message: String, detail: String) {
        if (finishing) return
        finishing = true
        handler.removeCallbacksAndMessages(null)
        Log.w(TAG, "Google navigation stopped: $detail · stage: $stage")
        statusView?.text = message
        skipView?.visibility = android.view.View.GONE
        if (BuildConfig.DEBUG) Toast.makeText(this, "Google Navigation SDK: $detail\npackage $packageName\nsigning SHA-1 ${signingSha1()}\nCheck: Navigation SDK enabled, billing on, key restricted to this package + SHA-1.", Toast.LENGTH_LONG).show()
        else Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        handler.postDelayed({ quit(message.substringBefore(" — ").trimEnd('.') + ".") }, SWITCH_MS)
    }

    private fun quit(reason: String) {
        finishing = true
        handler.removeCallbacksAndMessages(null)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(REASON, reason))
        finish()
    }

    /** The certificate this copy of the app is signed with, as Google Cloud shows it (AA:BB:…). */
    private fun signingSha1(): String = try {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val i = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            if (i == null) emptyArray() else if (i.hasMultipleSigners()) i.apkContentsSigners else i.signingCertificateHistory
        } else @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNATURES).signatures
        val s = sigs?.firstOrNull() ?: return "unknown"
        java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString(":") { String.format("%02X", it) }
    } catch (e: Exception) { "unknown (${e.javaClass.simpleName})" }

    /** v3.40.0: Android 16 no longer calls onBackPressed, so Back is answered here. */
    private val back = object : androidx.activity.OnBackPressedCallback(true) {
        override fun handleOnBackPressed() {
            setResult(Activity.RESULT_OK, Intent().putExtra("arrived", arrived))
            finish()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        navigator?.let { try { it.stopGuidance(); it.clearDestinations(); it.cleanup() } catch (e: Exception) { /* already closed */ } }
        navigator = null
        super.onDestroy()
    }
}
