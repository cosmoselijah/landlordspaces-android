package com.landlordspaces.app

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.AddHome
import androidx.compose.material.icons.outlined.AddComment
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Architecture
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.lifecycle.lifecycleScope

class MainActivity : androidx.fragment.app.FragmentActivity() {
    /** A link tapped outside the app (a property page on the website) waits here until the shell can open it. */
    private val pendingLink = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false // no grey strip behind the phone's own buttons
        val session = Session(this)
        appSession = session
        PhoneStorage.install(this) // the app's photo store on the phone (v3.14.0)
        LocationContext.load(this)
        pendingLink.value = if (savedInstanceState == null) linkPath(intent) else null // a turned screen must not open the same link again
        setContent { LsTheme { App(session, pendingLink, opened) } }
    }

    /** Goes up each time the app's icon is tapped while the app is already running, so the welcome page comes first again (v3.30.17). */
    private val opened = mutableIntStateOf(0)
    private var appSession: Session? = null
    /** Each time the app comes to the front: one location reading (never in the background), shared by every screen. */
    override fun onStart() {
        super.onStart()
        val s = appSession ?: return
        lifecycleScope.launch { LocationContext.onForeground(this@MainActivity, s) }
        SpotKeep.start(this) // v3.30.25: the live location notification, if it was switched on
        ProOnline.resume(this) // v3.30.6: a professional who left the Online switch on stays online
    }
    /** Live location stops as soon as the app is no longer on screen. */
    override fun onStop() {
        LocationContext.stopLive(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val path = linkPath(intent)
        if (path != null) pendingLink.value = path
        else if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)) opened.intValue++ // the icon; not coming back from the camera, a payment page or another app
    }

    /** Closed with Back: the next start begins at the welcome page, even if Android kept the app in memory. */
    override fun onDestroy() {
        if (isFinishing) Launch.welcomed = false
        super.onDestroy()
    }

    private fun linkPath(i: Intent?): String? {
        // A tapped push notification carries the website page it is about.
        val pushed = i?.getStringExtra("url")
        if (pushed != null && pushed.startsWith("/")) { i?.removeExtra("url"); return pushed }
        val u = i?.data ?: return null
        if (u.scheme == "landlordspace" && u.host == "auth") { Social.pending.value = u.getQueryParameter("code"); return null } // v3.17.0: back from Google / Facebook
        val p = u.path ?: return null
        // v3.20.0: only addresses on our own domain (verified App Links); everything after the domain is kept, query included.
        val host = (u.host ?: "").lowercase()
        if (u.scheme != "https" || (host != "landlordspaces.com" && host != "www.landlordspaces.com")) return null
        // An invite link: keep the code for sign-up, where it is shown locked.
        if (p.startsWith("/r/")) { RefLink.set(this, p.removePrefix("/r/").substringBefore("/")); return null }
        if (p.contains("..")) return null
        return p.ifEmpty { "/" } + (u.encodedQuery?.let { "?$it" } ?: "")
    }
}

/** What follows the welcome page: a member's own pages (behind the fingerprint when it is on), otherwise the open homepage, with the short introduction once. */
private fun startPhase(c: android.content.Context, s: Session, hasLink: Boolean): String =
    if (s.signedIn()) (if (s.bio && !Launch.signedIn && Bio.available(c)) "bio" else "main") else if (hasLink || OnboardingSeen.done(c)) "browse" else "intro"

@Composable
fun App(session: Session, link: MutableState<String?>, opened: androidx.compose.runtime.MutableIntState = remember { mutableIntStateOf(0) }) {
    val context = LocalContext.current
    // A sign-in that was not marked "Keep me signed in" ends when the app is started again from scratch.
    remember {
        if (session.signedIn() && !session.keep && !Launch.signedIn) session.clear()
        0
    }
    var phase by remember {
        // v3.30.17: the welcome page is the first screen every time the app is opened, for members too. Only a tapped link or alert, or coming back from Google or Facebook, goes straight to its page.
        mutableStateOf(if (link.value == null && Social.pending.value == null && !Launch.welcomed && Layout702.filmDue(context)) "welcome" else { Launch.welcomed = true; startPhase(context, session, link.value != null) })
    }
    // The icon was tapped while the app was open: the welcome page is laid over what was there, and Continue returns to exactly that place.
    var seen by remember { mutableIntStateOf(opened.intValue) }
    val cover = Layout702.classic(context) && opened.intValue > seen && phase in listOf("main", "browse", "bio") // v3.37.0: only on the earlier layout
    if (opened.intValue > seen && !cover) seen = opened.intValue
    // v3.30.12: browsing needs no account. The homepage, search, map and property pages are open; anything personal asks for sign-in and then continues.
    // v3.30.30: "Create new account" on the first page opens the form for a new account; every other way in opens Sign in.
    var wantNew by remember { mutableStateOf(false) }
    // If the server ends this session for good (password changed, signed out elsewhere), return to the sign-in screen.
    LaunchedEffect(phase) {
        while (phase == "main") {
            delay(3000)
            if (!session.signedIn()) { Launch.signedIn = false; Launch.notice = "Your session has ended. Please sign in again."; phase = "auth" }
        }
    }
    // v3.16.0: an unverified email is confirmed with a code first (once per app run; "Later" keeps the app usable)
    var emailAsk by remember { mutableStateOf(false) }
    LaunchedEffect(phase) {
        if (phase == "main" && !EmailGate.asked) {
            EmailGate.asked = true
            online { session.fresh("GET", "/auth/email/status") }.onSuccess { if (!it.optBoolean("verified", true)) emailAsk = true }
        }
    }
    // Fingerprint sign-in: after 5 minutes in the background the app asks for the fingerprint again.
    val updScope = rememberCoroutineScope() // v3.30.5: in-app updates
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) Launch.awayAt = System.currentTimeMillis()
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) AppUpdate.onResume(context, updScope, phase == "main") // v3.30.5: resume an install after "Allow installs"; throttled check
            if (e == androidx.lifecycle.Lifecycle.Event.ON_START && phase == "main" && session.bio && Launch.awayAt > 0 && System.currentTimeMillis() - Launch.awayAt > 5 * 60_000 && Bio.available(context)) {
                Launch.signedIn = false; phase = "bio"
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    // Warm the first screen's data while the opening film plays, so the app is ready when a button is tapped.
    LaunchedEffect(Unit) { online { Repo(session).listings("", "", "", "", "", 1) } }
    LaunchedEffect(Unit) { online { Layout702.learn(context) } } // v3.37.0: which layout the next start uses
    Box(Modifier.fillMaxSize()) {
        when (if (cover && phase == "bio") "covered" else phase) {
            "covered" -> Box(Modifier.fillMaxSize().background(Color(0xFF052B27))) // the fingerprint is asked for after the welcome page
            "welcome" -> { val sc by Social.pending.collectAsState()
                fun leave(to: String) { Launch.welcomed = true; Layout702.filmSeen(context, true); phase = to }
                val member = session.signedIn()
                LaunchedEffect(sc, link.value) { if (sc != null) leave("auth") else if (link.value != null) leave(startPhase(context, session, true)) }
                WelcomeScreen(onStart = { leave(startPhase(context, session, false)) }, onSignIn = { leave("auth") }, onCreate = { wantNew = true; leave("auth") }, member = member, name = if (member) session.name.trim().substringBefore(" ") else "") }
            "intro" -> { val sc by Social.pending.collectAsState(); if (sc != null) phase = "auth"; Onboarding { phase = "browse" } }
            "bio" -> BiometricGate(onUnlocked = { Launch.signedIn = true; phase = "main" }, onPassword = { phase = "auth" })
            "browse" -> { val sc by Social.pending.collectAsState(); if (sc != null) phase = "auth"
                MainShell(session, link, guest = true, onSignIn = { note -> Launch.notice = note; phase = "auth" }) { phase = "browse" } }
            "auth" -> {
                DisposableEffect(Unit) { onDispose { wantNew = false } }
                BackHandler { Launch.notice = ""; Guest.after = null; Guest.tab = null; Guest.path = null; phase = "browse" }
                AuthScreen(session, startRegister = wantNew, onGuest = { Launch.notice = ""; Guest.after = null; Guest.tab = null; Guest.path = null; phase = "browse" },
                    onDone = { Launch.signedIn = true; Launch.notice = ""; Guest.justIn = true; AppUpdate.justSignedIn = true; phase = "main" }, onBack = { Launch.notice = ""; Guest.after = null; Guest.tab = null; Guest.path = null; phase = "browse" }, notice = Launch.notice)
            }
            // v3.30.16: location is never required. It is asked for only when somebody taps a location button, starts navigation, books a pro or pins a property.
            else -> if (emailAsk && !SvcDraft.live) EmailVerifyScreen(session, { emailAsk = false }, { emailAsk = false })
                else MainShell(session, link) { ProOnline.offHere(context); Drafts.clearAll(context); SvcDraft.clear(context); EmailGate.asked = false; Launch.signedIn = false; Launch.notice = ""; Guest.forget(); if (Layout702.classic(context)) phase = "browse" else { Layout702.filmSeen(context, false); Launch.welcomed = false; phase = "welcome" } } // v3.37.0: the film again after signing out
        }
        // v3.30.5: update check right after sign-in (ignores the 6-hour pause) and on cold start; the prompt sits above everything
        if (phase == "main") {
            LaunchedEffect(Unit) { val first = AppUpdate.justSignedIn; AppUpdate.justSignedIn = false; AppUpdate.check(context, ignorePause = first) }
            LaunchedEffect(AppUpdate.ask) { if (AppUpdate.ask > 0) AppUpdate.check(context, ignorePause = true, show = true) } // v3.34.0
            AppUpdateHost()
        }
        if (cover) {
            val member = session.signedIn()
            BackHandler { (context.findFragmentActivity())?.moveTaskToBack(true) }
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { } }) {
                WelcomeScreen(onStart = { seen = opened.intValue }, onSignIn = { seen = opened.intValue; phase = "auth" }, onCreate = { seen = opened.intValue; wantNew = true; phase = "auth" }, member = member, name = if (member) session.name.trim().substringBefore(" ") else "")
            }
        }
    }
}

/** Runs a network call off the main thread and gives back the result or the error message. */
suspend fun <T> online(block: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(block) }

fun friendly(e: Throwable): String = when (e) {
    is ApiError -> e.message ?: "Something went wrong. Please try again."
    else -> Net.why(e)
}

fun openInBrowser(context: android.content.Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: Exception) {
        // No browser installed: nothing more to do.
    }
}

sealed interface Screen
data class ListingScreen(val key: String) : Screen
data object IntroRoute : Screen
data class LinkGoneRoute(val message: String) : Screen
data class ChatRoute(val id: Int) : Screen
data class WebRoute(val title: String, val path: String) : Screen
data object SavedRoute : Screen
data object NotificationsRoute : Screen
data object WorkspaceRoute : Screen
data object CompareRoute : Screen
data object TenantsRoute : Screen
data object ProfileRoute : Screen
data object SecurityRoute : Screen
data object HelpRoute : Screen
data object AiRoute : Screen
data object DealsRoute : Screen
data object ConnectRoute : Screen
data class DealRoute(val id: Int, val deposit: Boolean) : Screen
data class MapRoute(val target: MapTarget, val auto: Boolean) : Screen

/** v2.0 shell: two environments (Marketplace and My Workspace) with five destinations each.
 *  Phones get a bottom bar; tablets and unfolded foldables get a navigation rail (Medium) or a permanent sidebar (Expanded).
 *  Details open on top of the destination and keep it as it was underneath. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MainShell(session: Session, link: MutableState<String?>, guest: Boolean = false, onSignIn: (String) -> Unit = {}, onSignedOut: () -> Unit) {
    val repo = remember { Repo(session) }
    LaunchedEffect(session) { NavGoogle.session = session } // v3.21.0: Google routes for in-app navigation
    val context = LocalContext.current
    val size = widthClass()
    val hinge = rememberHinge()
    val modern = remember { !Layout702.classic(context) } // v3.37.0: five fixed tabs, Marketplace first
    var env by rememberSaveable { mutableStateOf(if (guest || modern) Env.MARKET else Env.get(context)) }
    var dest by rememberSaveable { mutableStateOf(if (guest) Guest.openTab else if (modern) "home" else Env.lastDest(context, Env.get(context)) ?: homeOf(Env.get(context))) }
    if (modern) { if (TABS702.none { it.key == dest }) dest = "home" } else if (destsOf(env).none { it.key == dest }) dest = homeOf(env)
    var results by rememberSaveable { mutableStateOf(false) } // Explore: the search results instead of the shop window
    var avatar by remember { mutableStateOf("") }
    var propBonus by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { if (!guest) online { session.call("GET", "/property-bonus") }.onSuccess { propBonus = it.optBoolean("visible") || it.optBoolean("manager") } }
    var hub by rememberSaveable { mutableStateOf(true) }
    val stack = remember { mutableStateListOf<Screen>().also { l -> if (guest) l.addAll(Guest.open) } }
    var bMarket by remember { mutableStateOf("") }
    var reserveHint by remember { mutableStateOf(false) } // v3.30.0: Fund escrow → Reservation deposit
    var bCat by remember { mutableStateOf("") }
    var bQuery by remember { mutableStateOf("") }
    var bCity by remember { mutableStateOf("") }
    var bMin by remember { mutableStateOf("") }
    var bMax by remember { mutableStateOf("") }
    var bSort by remember { mutableStateOf("") }
    val compare = remember { mutableStateListOf<Listing>() }
    var unreadMsgs by remember { mutableIntStateOf(0) }
    var unreadNotes by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (!guest) {
            online { repo.home() }.onSuccess { unreadMsgs = it.optJSONObject("kpi")?.optInt("unread_messages") ?: 0; unreadNotes = it.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0; avatar = it.optJSONObject("user")?.str("avatar").orEmpty() }
            delay(30000)
        }
    }
    // Actions made offline (messages, saved homes) are sent as soon as there is a connection.
    LaunchedEffect(Unit) {
        while (true) {
            if (Drafts.waiting(context) > 0) UploadWorker.start(context)
            if (session.pending() > 0 || Drafts.waiting(context) > 0) online { session.flush(); Drafts.sync(context, session) }
            delay(15000)
        }
    }
    // Location in step with the website: the last reading now and every 20 minutes while the app is open (only if location was allowed).
    LaunchedEffect(Unit) { while (!guest) { LocationSync.sync(context, session); delay(20 * 60_000L) } }
    // Keep the listing form's choices on the phone so the form opens with no connection.
    LaunchedEffect(Unit) { if (!guest) online { repo.listingForm() } }
    val askNotify = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (guest) return@LaunchedEffect
        Alerts.setup(context)
        if (android.os.Build.VERSION.SDK_INT >= 33 && androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            askNotify.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // v3.30.12: a visitor is asked to sign in only when something needs an account; the wanted screen opens right after.
    fun signIn(note: String = "Sign in or create a free account to continue. We will take you straight back to what you were doing.") { Guest.open = stack.toList(); Guest.openTab = dest; onSignIn(note) }
    fun push(s: Screen) { if (guest && !Guest.may(s)) { Guest.after = s; Guest.tab = null; signIn() } else stack.add(s) }
    fun pop() { if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex) }
    /** v3.37.0: every place of the earlier layout has one place in the new one. Pages that lost their tab open on top, with a way back. */
    fun go702(e: String, d: String) {
        if (guest && (e == Env.WORK || d == "saved" || d == "profile")) { Guest.tab = Pair(e, d); Guest.after = null; signIn(); return }
        when (d) {
            "messages" -> if (stack.lastOrNull() != MessagesRoute) stack.add(MessagesRoute)
            "properties" -> if (stack.lastOrNull() != MyPropertiesRoute) stack.add(MyPropertiesRoute)
            "money" -> stack.add(WalletRoute)
            "overview" -> { stack.clear(); env = Env.WORK; dest = "home" }
            "home" -> { stack.clear(); env = e; dest = "home" }
            "search" -> { stack.clear(); results = true; dest = "explore" }
            else -> { stack.clear(); if (d == "explore") results = false; dest = d }
        }
    }
    fun go(e: String, d: String) {
        if (modern) { go702(e, d); return }
        if (guest && (e == Env.WORK || d == "saved" || d == "profile")) { Guest.tab = Pair(e, d); Guest.after = null; signIn(); return }
        stack.clear(); env = e; dest = d
        if (guest) return
        Env.set(context, e); Env.setLastDest(context, e, d)
    }
    fun pick(d: String) { if (modern) { if (d == "home") { stack.clear(); dest = "home" } else if (d == "explore" && dest != "explore") { stack.clear(); dest = d } else go702(Env.MARKET, d); return }; if (d == "home") hub = true; go(env, d) } // the Home tab is the member's dashboard
    fun switchEnv(e: String) { if (modern) go702(e, if (e == Env.WORK) "overview" else "home") else go(e, Env.lastDest(context, e) ?: homeOf(e)) }
    val openListing: (Int) -> Unit = { push(ListingScreen(it.toString())) }
    // Pages that have a native screen open natively; every other website page opens inside the signed-in web view.
    var creatingHub by remember { mutableStateOf(false) }
    var newChat by remember { mutableStateOf(false) } // v3.26.0
    DisposableEffect(Unit) { Nav621.push = { push(it) }; if (guest) Guest.ask = { if (Guest.after == null && Guest.path == null) { Guest.after = stack.lastOrNull(); if (stack.isEmpty()) Guest.tab = Pair(Env.MARKET, dest) }; signIn() }; onDispose { Nav621.push = null; if (guest) Guest.ask = null } }
    // Display currency and exchange rates for "≈" prices, from the account and the website.
    LaunchedEffect(Unit) { if (!guest) online { Money.refresh(context, session) } }
    /** Opens the app's own screen for a website address; false when the app has no screen of its own for it. */
    fun nativeFor(t: String, p0: String): Boolean {
        // Old app links that do not exist on the website go to the right page (they used to open "Page not found").
        val p = when (p0) { "/wanted", "/requests" -> "/buy"; "/pro/tenants" -> "/tenant-management"; // v3.23.1: website phase 612 names
            "/account/verify" -> "/account/verification"; "/ai" -> "/ask"; else -> p0 }.let { if (it.startsWith(SITE)) it.removePrefix(SITE).ifEmpty { "/" } else it }
        val q0 = p.substringBefore("#").substringBefore("?")
        native679(p)?.let { push(it); return true } // v3.31.0: professional portfolios
        // v3.30.12: homepage links. Search addresses open the app's own search with the same place, type, price and order.
        if (guest && (q0 == "/login" || q0 == "/register")) { val nx = Uri.parse("https://x$p").getQueryParameter("next"); if (nx != null && nx.startsWith("/") && !nx.startsWith("//")) Guest.path = nx; signIn(); return true }
        if (p.startsWith("person:")) { p.removePrefix("person:").toIntOrNull()?.let { push(PersonRoute(it)) }; return true }
        if (q0 == "/") { hub = false; go(Env.MARKET, "home"); return true }
        if (q0 in listOf("/search", "/for-rent", "/for-sale", "/find-property") && p != "/search?view=map" && !p.startsWith("/search?view=map&")) {
            val u = Uri.parse("https://x$p"); fun g(k: String) = u.getQueryParameter(k)?.trim() ?: ""
            bMarket = if (q0 == "/for-rent") "rent" else if (q0 == "/for-sale") "sell" else when (g("market")) { "rent" -> "rent"; "sell", "sale", "buy" -> "sell"; else -> "" }
            val ty = u.getQueryParameters("type"); bCat = if (ty.size > 1) ty.joinToString(",") + "," else ty.firstOrNull() ?: ""
            bQuery = g("q"); bCity = g("city"); bMin = g("min_price").filter { it.isDigit() }; bMax = g("max_price").filter { it.isDigit() }; bSort = g("sort")
            go(Env.MARKET, "search"); return true
        }
        // A visitor reads the public page about a tool or service; a member opens the tool itself.
        if (guest && q0 in listOf("/tenant-management", "/rent-savings", "/rent-loans", "/list-property", "/help", "/relocate", "/contact", "/support")) { push(PageRoute(t, p)); return true }
        when (q0) {
            "/list-property" -> { push(NewListingRoute("sell")); return true }
            "/tenant-management" -> { push(TenantsRoute); return true }
            "/rent-savings" -> { push(RentSavingsRoute); return true }
            "/rent-loans" -> { push(RentLoanApplyRoute); return true }
            "/tools/property-valuation" -> if (!guest) { push(ValuationsRoute); return true }
        }
        when {
            // v3.30.11: every remaining money, saved, viewing, profile and security address has its own screen
            p == "/app-navigation" -> if (stack.lastOrNull().let { it != NavNowRoute && it !is MapRoute && it !is NavToRoute }) push(NavNowRoute) // v3.39.0: from the navigation notification
            q0 == "/account/coordinates" || p == "app:spot" -> push(SpotRoute) // v3.30.25
            q0 == "/account" || q0 == "/account/dashboard" -> if (modern) go702(Env.WORK, "overview") else { hub = true; go(Env.MARKET, "home") }
            p == "app:messages" || p == "/messages" -> go(Env.WORK, "messages") // v3.37.0: names used by My Workspace and All tools
            p == "app:my-properties" -> go(Env.WORK, "properties")
            p == "app:tab-saved" -> pick("saved")
            p == "app:all-tools" -> push(AllToolsRoute)
            p == "app:max" -> push(AiRoute)
            q0 == "/account/property-bonus" || p == "app:property-bonus" -> push(PropertyBonusRoute) // v3.30.13
            q0 == "/account/wallet/identity" || q0 == "/account/wallet/activate" || (q0 == "/account/identity" && p.contains("for=wallet")) -> push(WalletIdRoute) // v3.35.0
            q0 == "/account/identity" -> push(IdCentreRoute)
            q0 == "/account/identity/nin" -> push(IdNinRoute)
            q0 == "/account/identity/company" -> push(IdCompanyRoute)
            q0 == "/account/wallet/withdraw" && t == "Bank accounts" -> push(BanksRoute)
            q0 == "/account/wallet" || q0 == "/wallet" || q0 == "/account/payments" || q0.startsWith("/account/wallet/add") || q0 == "/account/wallet/transactions" || q0 == "/account/wallet/withdraw" -> push(WalletRoute)
            q0 == "/account/rent-vault" || q0 == "/account/rent-finance" || q0 == "/account/maintenance-fund" -> push(RentSavingsRoute)
            q0 == "/account/saved" || q0 == "/saved" || q0 == "/account/favourites" -> push(SavedRoute)
            q0 == "/account/inspections" || q0 == "/account/viewings" || q0 == "/account/field-visits" -> push(ViewingsRoute)
            q0 == "/account/billing" -> push(VerificationRoute)
            q0 == "/account/profile" || q0 == "/account/profile/edit" -> push(ProfileRoute)
            q0 == "/account/security" || q0 == "/account/devices" -> push(SecurityRoute)
            q0 == "/account/notification-settings" -> push(PrefsRoute)
            // v3.30.0: these open native screens (they used to open website pages)
            Regex("^/account/listings/(\\d+)/still-available$").matches(p) -> push(StillAvailableRoute(p.split("/")[3].toInt())) // v3.30.3
            p == "/account/listings/new" || p == "app:list-property" -> push(NewListingRoute("sell"))
            p == "/account/connect" || p == "app:connect-portal" -> push(ConnectPortalRoute) // v3.30.2: native Connect requests
            p == "/account/rent-loan" -> push(RentLoanApplyRoute)
            Regex("^/property/[^/?#]+$").matches(p) -> push(ListingScreen(p.removePrefix("/property/")))
            p == "app:reserve" -> { reserveHint = true; bMarket = "rent"; bCat = ""; bQuery = ""; go(Env.MARKET, "search") }
            p.startsWith("app:mortgage") -> { val a = p.substringAfter("?", "").split("&"); push(MortgageRoute(a.getOrNull(0)?.toDoubleOrNull() ?: 0.0, a.getOrNull(1) ?: "")) }
            p == "app:prefs" -> push(PrefsRoute)
            p == "app:referral" || p == "/referral" || p.startsWith("/referral/") -> push(ReferralRoute)
            p == "app:storage" -> push(StorageRoute)
            p == "app:viewings" -> push(ViewingsRoute)
            p == "app:intro" -> push(IntroRoute)
            // v3.26.0 (phase 621): native Report Center, bank accounts, statements, disputes
            p == "app:reports" || p == "/account/reports" -> push(MyReportsRoute)
            p.startsWith("/account/reports/new") -> {
                val u = Uri.parse("https://x" + p)
                push(ReportSubmitRoute(u.getQueryParameter("type") ?: "property", u.getQueryParameter("id") ?: "", u.getQueryParameter("ref") ?: ""))
            }
            Regex("^/account/reports/RPT-[0-9A-Fa-f]+$").matches(p) -> push(ReportDetailRoute(p.substringAfterLast("/")))
            // v3.27.0 (phase 622): Smart Finder, listing performance, Feature, ownership documents
            p == "app:discover" || p == "/discover" -> push(DiscoverRoute)
            p == "/ask" || p.startsWith("/ask?") -> push(AskWordsRoute(Uri.parse("https://x" + p).getQueryParameter("q") ?: ""))
            p == "app:relocate" || p == "/relocate" -> push(RelocGuideRoute)
            p.startsWith("app:perf:") -> p.removePrefix("app:perf:").toIntOrNull()?.let { push(PerfRoute(it)) }
            p.startsWith("app:boost:") -> p.removePrefix("app:boost:").toIntOrNull()?.let { push(BoostRoute(it)) }
            p.startsWith("app:docs:") -> p.removePrefix("app:docs:").toIntOrNull()?.let { push(DocsRoute(it)) }
            Regex("^/account/listings/(\\d+)/verify$").matches(p) -> push(DocsRoute(p.split("/")[3].toInt()))
            // v3.28.0 (phase 623): Inspections, Agency Hub, Tenant Manager receipts
            p == "app:inspect-jobs" || p.substringBefore("?") == "/account/inspect-jobs" -> push(InspectJobsRoute) // v3.30.2: the application is native too
            p == "app:agency" || p == "/pro/agency" || p == "/business/team" && t != "Team" -> push(AgencyRoute)
            p == "app:tm-receipts" -> push(TmReceiptsRoute)
            p == "app:banks" || p == "/account/wallet/banks" -> push(BanksRoute)
            p == "app:statements" || p == "/account/wallet/statements" -> push(StatementsRoute)
            p == "app:disputes" || p == "/account/escrow/disputes" -> push(DisputesRoute)
            // v3.29.0 (phase 624): Help Centre, support requests, earnings, floor plans, calculators
            p == "/support" || p == "/contact" || p == "/support/new" || p.startsWith("/support/new?") || p == "app:support" -> push(SupportTicketsRoute)
            p.startsWith("/support/t/") -> push(SupportTicketRoute(p.removePrefix("/support/t/").substringBefore("/").substringBefore("?")))
            p == "/help" || p == "app:help" -> push(HelpCenterRoute)
            p == "app:earnings" || p == "/account/earnings" -> push(EarningsRoute)
            p == "app:quick-earn" || p == "/account/quick-earn" -> push(QuickEarnRoute)
            p == "app:click-bonus" || p == "/account/bonus" -> push(ClickBonusRoute)
            p == "app:invest" || p == "/tools/investment-calculator" -> push(InvestCalcRoute)
            p == "/floor-plans" || p == "/account/studio" || p == "/account/studio/new" -> push(FloorPlansRoute) // v3.30.23: native, for looking and presenting
            Regex("^/account/studio/\\d+(/view)?$").matches(p) -> push(PlanRoute("d", p.split("/")[3].toInt()))
            p == "app:rent-loan" -> push(RentLoanApplyRoute)
            native603(p) != null -> push(native603(p)!!) // v3.18.0: business, verification, community, valuation, catalogues
            native606(p.substringBefore("?"), Regex("[?&]category=([a-z-]+)").find(p)?.groupValues?.get(1) ?: "", if (p.contains("mode=pick")) "pick" else "") != null -> push(native606(p.substringBefore("?"), Regex("[?&]category=([a-z-]+)").find(p)?.groupValues?.get(1) ?: "", if (p.contains("mode=pick")) "pick" else "")!!)
            p == "app:verify-email" || p.startsWith("/verify-email") && !p.startsWith("/verify-email/") -> push(EmailVerifyRoute)
            p == "app:locations" -> push(MyLocationsRoute)
            p.startsWith("app:loc:") -> p.removePrefix("app:loc:").toIntOrNull()?.let { push(LocationRoute(it)) }
            Regex("^/account/listings/(\\d+)/location$").matches(p) -> push(LocationRoute(p.split("/")[3].toInt()))
            p == "/buy" || p == "/wanted" -> push(WantedRoute)
            p == "/account/rent-savings" -> push(RentSavingsRoute) // v3.30.0: every Rent Savings button opens the native screen
            p == "/tools/mortgage-calculator" -> push(MortgageRoute(0.0, ""))
            p == "/account/connect/mine" -> push(ConnectRoute)
            p == "/account/listings" -> go(Env.WORK, "properties")
            p == "/search?view=map" -> go(Env.MARKET, "map")
            p == "/account/deals" || p == "/account/deposits" -> push(DealsRoute)
            p == "/tenant-management" && (t == "Tenant Management" || t == "Tenant Manager") -> push(TenantsRoute)
            p == "/help" && t == "Help & Support" -> push(HelpRoute)
            else -> return false
        }
        return true
    }
    // v3.30.11: a page without its own screen is drawn natively from the website's description of it (PageKit). Only the floor plan
    // drawing editor stays a page; other sites (a payment provider, a link in a listing) open in the phone's secure browser panel.
    val openWeb: (String, String) -> Unit = { t, p0 ->
        val p = if (p0.startsWith(SITE)) p0.removePrefix(SITE).ifEmpty { "/" } else p0
        if (!nativeFor(t, p)) when {
            p.startsWith("http") -> openTab(context, p)
            p.startsWith("/uploads/") && Regex("\\.(jpe?g|png|webp)$", RegexOption.IGNORE_CASE).containsMatchIn(p) -> push(GalleryRoute(listOf(img(p)), 0, t))
            p.startsWith("/account/studio") -> push(WebRoute(t, p))
            else -> push(PageRoute(t, p))
        }
    }
    /**
     * v3.17.0: a notification (in the list or tapped from the phone's notification shade) opens the app's own page.
     * The website keeps its own links; here each website address is matched to the native screen for the same thing.
     * Only pages the app does not have yet open as a page inside the app.
     */
    fun routeNative(url: String): Boolean {
        val p = url.substringBefore("#").let { if (it.startsWith(SITE)) it.removePrefix(SITE) else it }
        val path = p.substringBefore("?"); val seg = path.trim('/').split("/")
        fun n(i: Int) = seg.getOrNull(i)?.toIntOrNull()
        native679(url)?.let { push(it); return true } // v3.31.0
        native603(url)?.let { push(it); return true } // v3.18.0
        native606(path, Regex("[?&]category=([a-z-]+)").find(p)?.groupValues?.get(1) ?: "", if (p.contains("mode=pick")) "pick" else "")?.let { push(it); return true } // v3.21.0: P2P service notifications open the order room
        when {
            path == "/downloads" && BuildConfig.SELF_UPDATE -> AppUpdate.ask += 1 // v3.34.0: the "update your app" alert
            path == "/account/coordinates" -> push(SpotRoute) // v3.30.25
            path.startsWith("/property/") && seg.size >= 2 -> push(ListingScreen(seg[1]))
            path == "/messages" -> go(Env.WORK, "messages")
            path.startsWith("/messages/") && n(1) != null -> push(ChatRoute(n(1)!!))
            path == "/account/reports" -> push(MyReportsRoute) // v3.26.0
            path.startsWith("/account/reports/RPT-") -> push(ReportDetailRoute(seg[2]))
            path.startsWith("/account/inspections") || path.startsWith("/account/field-visits") -> push(ViewingsRoute)
            // v3.29.0: every notification opens its own native screen
            path == "/account/wallet/identity" || path == "/account/wallet/activate" -> push(WalletIdRoute) // v3.35.0
            path == "/account/identity" -> push(IdCentreRoute)
            path == "/account/identity/nin" -> push(IdNinRoute)
            path == "/account/identity/company" -> push(IdCompanyRoute)
            path == "/account/wallet/banks" -> push(BanksRoute)
            path == "/account/wallet/statements" -> push(StatementsRoute)
            path.startsWith("/account/earnings") -> push(EarningsRoute)
            path.startsWith("/account/bonus") -> push(ClickBonusRoute)
            path.startsWith("/account/quick-earn") -> push(QuickEarnRoute)
            path == "/account/property-bonus" -> push(PropertyBonusRoute)
            path.startsWith("/support/t/") && seg.size >= 3 -> push(SupportTicketRoute(seg[2]))
            path == "/support" || path.startsWith("/support/new") -> push(SupportTicketsRoute)
            path == "/help" -> push(HelpCenterRoute)
            path.startsWith("/account/rent-savings") && Regex("[?&]goal=(\\d+)").find(p) != null -> push(RentGoalRoute(Regex("[?&]goal=(\\d+)").find(p)!!.groupValues[1].toInt()))
            path.startsWith("/pro/tenants/") && n(2) != null -> push(TmTenantRoute(n(2)!!))
            // v3.30.1: Plan Studio stays on the web. The studio home opens the native Floor plans list; a link to one plan
            // (edit, view, comments, review) opens that plan in the web editor directly.
            path == "/account/studio" || path == "/studio" -> push(FloorPlansRoute)
            Regex("^/account/studio/\\d+(/view)?$").matches(path) -> push(PlanRoute("d", path.split("/")[3].toInt()))
            path == "/account/studio/new" -> push(FloorPlansRoute)
            path.startsWith("/account/studio/") -> openWeb("Floor Plan Studio", p)
            path.startsWith("/account/wallet") || path == "/account/payments" -> push(WalletRoute)
            path.startsWith("/account/referrals") || path.startsWith("/referral") -> push(ReferralRoute)
            path.startsWith("/account/inspect-jobs") -> push(InspectJobsRoute) // v3.28.0
            path.startsWith("/pro/agency") -> push(AgencyRoute)
            path == "/account/connect" -> push(ConnectPortalRoute) // v3.30.2
            Regex("^/account/listings/(\\d+)/still-available$").matches(path) -> push(StillAvailableRoute(seg[2].toInt())) // v3.30.3: 1-tap availability check
            path.startsWith("/account/connect/requests/") || path.startsWith("/account/connect/jobs/") || path.startsWith("/account/services/") || path.startsWith("/account/relocation/") -> push(PageRoute("Request", path)) // v3.30.11: the request itself, not the list
            path.startsWith("/account/connect") || path.startsWith("/account/services") -> push(ConnectRoute)
            path.startsWith("/account/deals/") && n(2) != null -> push(DealRoute(n(2)!!, false))
            path.startsWith("/account/deposits/") && n(2) != null -> push(DealRoute(n(2)!!, true))
            path.startsWith("/account/deals") || path.startsWith("/account/deposits") -> push(DealsRoute)
            path.startsWith("/account/reservations") -> push(PageRoute("Reservations", path))
            path.startsWith("/account/rent-savings") || path.startsWith("/account/rent-finance") || path.startsWith("/account/rent-loan") || path.startsWith("/account/maintenance-fund") -> push(RentSavingsRoute)
            path.startsWith("/account/rent") || path.startsWith("/tenant-management") || path.startsWith("/pro/tenants") -> push(TenantsRoute)
            Regex("^/account/listings/\\d+/edit$").matches(path) -> push(PropertyFormRoute(n(2)!!, add = p.contains("add=1"), relist = p.contains("relist=1"))) // v3.30.21: native
            Regex("^/account/listings/\\d+/floorplan$").matches(path) -> push(PageRoute("Edit property", path)) // v3.30.11
            path.startsWith("/account/listings") || path.startsWith("/account/studio") -> go(Env.WORK, "properties")
            path == "/account/devices" || path == "/account/security" || path.startsWith("/account/sessions") -> push(SecurityRoute)
            path == "/account/notification-settings" -> push(PrefsRoute)
            modern && (path == "/account" || path == "/account/dashboard") -> go702(Env.WORK, "overview")
            path.startsWith("/account/profile") || path == "/account" || path == "/account/dashboard" -> push(ProfileRoute)
            path == "/saved" || path == "/account/saved" || path == "/account/favourites" -> push(SavedRoute)
            path.startsWith("/u/") && n(1) != null -> push(PersonRoute(n(1)!!))
            path.startsWith("/help/") && seg.size >= 2 -> push(GuideRoute(seg[1]))
            path.startsWith("/verify-email") && !path.startsWith("/verify-email/") -> push(EmailVerifyRoute)
            path == "/account/my-locations" -> push(MyLocationsRoute)
            path == "/buy" || path == "/wanted" || path == "/requests" -> push(WantedRoute)
            else -> return false
        }
        return true
    }
    val openNotice: (String, String) -> Unit = { t, u -> if (!routeNative(u)) openWeb(t, u) }
    // v3.30.11: a booking filled in before signing in opens again, ready for the last tap; the account step (if any) comes on top of it.
    LaunchedEffect(Unit) { if (!guest) SvcDraft.load(context)?.let { d -> push(ServiceRequestRoute(d.str("category"), d.str("mode").ifEmpty { "express" })) } }
    // v3.30.12: just signed in: continue with what was wanted, otherwise open the main dashboard.
    LaunchedEffect(Unit) {
        if (guest || !Guest.justIn) return@LaunchedEffect
        Guest.justIn = false
        val a = Guest.after; val tb = Guest.tab; val pt = Guest.path; Guest.forget()
        if (link.value != null || SvcDraft.live) return@LaunchedEffect
        if (tb != null) go(tb.first, tb.second) else { hub = true; go(Env.MARKET, "home") }
        if (a != null) push(a) else if (pt != null) openWeb("Landlordspaces", pt)
    }
    LaunchedEffect(Unit) { if (guest) return@LaunchedEffect; if (Social.needsDetails) { Social.needsDetails = false; push(PageRoute("Complete your account", "/complete-registration")) } }
    val toggleCompare: (Listing) -> Unit = { l ->
        val at = compare.indexOfFirst { it.id == l.id }
        if (at >= 0) compare.removeAt(at) else if (compare.size < 3) compare.add(l)
    }
    // Push notifications: this phone's token goes to the server after every sign-in and start.
    LaunchedEffect(Unit) { if (!guest) { Push.channels(context); Push.register(context, session) } }

    var bFilters by remember { mutableStateOf(false) }
    val openBrowse: (String, String, String) -> Unit = { m, c, q -> bMarket = m; bCat = c; bQuery = q; bMin = ""; bMax = ""; bSort = ""; go(Env.MARKET, "search") }
    // v3.20.0: a landlordspaces.com address (shared link, notification, QR code) opens the same page natively; anything the app has no
    // screen for opens as that website page inside the app. Unknown, deleted or private pages get a clear answer, never a blank screen.
    val linkScope = androidx.compose.runtime.rememberCoroutineScope()
    val openLink: (String) -> Unit = { full ->
        val path = full.substringBefore("#").substringBefore("?").trimEnd('/').ifEmpty { "/" }
        val uri = android.net.Uri.parse("https://landlordspaces.com" + full.substringBefore("#"))
        fun q(k: String) = runCatching { uri.getQueryParameter(k) }.getOrNull()?.trim() ?: ""
        fun resolve(onPage: () -> Unit) = linkScope.launch {
            online { repo.session.call("GET", "/links/resolve?path=" + android.net.Uri.encode(path)) }
                .onSuccess { r -> when (r.str("kind")) { "person" -> push(PersonRoute(r.optInt("id"))); "showroom" -> push(ShowroomRoute(r.optInt("id"))); "property" -> push(ListingScreen(r.str("slug").ifEmpty { r.optInt("id").toString() })); "missing" -> push(LinkGoneRoute(r.str("message"))); else -> onPage() } }
                .onFailure { onPage() } // offline or an older server: fall back to opening it directly
        }
        when {
            path == "/" -> go(Env.MARKET, homeOf(Env.MARKET))
            path == "/search" || path in listOf("/rent", "/sale", "/for-rent", "/for-sale", "/sell", "/short-let", "/shortlet", "/land", "/commercial") -> {
                val m = when (path) { "/rent", "/for-rent", "/short-let", "/shortlet" -> "rent"; "/sale", "/for-sale", "/sell" -> "sell"; else -> when (q("market").lowercase()) { "rent" -> "rent"; "sale", "sell", "buy" -> "sell"; else -> "" } }
                val c = when (path) { "/land" -> "land"; "/commercial" -> "commercial"; else -> q("type").ifEmpty { q("category") } }
                bCity = q("city"); openBrowse(m, c, q("q").ifEmpty { q("location") })
            }
            path.startsWith("/property/") -> { val slug = path.removePrefix("/property/").substringBefore("/"); resolve { push(ListingScreen(slug)) } }
            Regex("^/(agents|lister)/[^/]+(/catalog)?$").matches(path) -> resolve { openWeb("Landlordspaces", full) }
            native679(full) != null -> push(native679(full)!!) // v3.31.0
            docRoute(full) != null -> push(docRoute(full)!!) // v3.30.24: the QR code of a document, opened with the phone's own camera
            path == "/studio" || path == "/account/studio" -> push(FloorPlansRoute) // v3.30.1: Plan Studio home → native Floor plans list
            Regex("^/account/studio/\\d+(/view)?$").matches(path) -> push(PlanRoute("d", path.split("/")[3].toInt())) // v3.30.23: one plan opens on its own screen
            path == "/account/studio/new" -> push(FloorPlansRoute)
            path.startsWith("/account/studio/") -> openWeb("Floor Plan Studio", full.substringBefore("#")) // workbench and intelligence
            path == "/wallet" -> push(WalletRoute)
            path == "/profile" -> push(ProfileRoute)
            path == "/list-property" -> push(NewListingRoute("sell")) // v3.21.0: the website's new address for listing a property
            native606(path, q("category"), q("mode")) != null -> push(native606(path, q("category"), q("mode"))!!) // v3.21.0: P2P services
            path == "/saved" -> push(SavedRoute)
            else -> openNotice("Landlordspaces", full)
        }
    }
    val pending = link.value
    LaunchedEffect(pending) {
        if (pending != null) { stack.clear(); openLink(pending); link.value = null }
    }
    val openAccount: () -> Unit = { pick("profile") }
    val openMessages: () -> Unit = { go(Env.WORK, "messages") }

    // v3.37.0: Back is always one step: page, results, tab, My Workspace, then out of the app.
    BackHandler(enabled = modern && stack.isEmpty() && (dest != "home" || env == Env.WORK)) { if (dest == "explore" && results) results = false else if (dest != "home") dest = "home" else env = Env.MARKET }
    BackHandler(enabled = !modern && stack.isEmpty() && !guest && dest == "home" && !hub) { hub = true }
    BackHandler(enabled = stack.isNotEmpty()) { pop() }
    BackHandler(enabled = !modern && stack.isEmpty() && dest != homeOf(env)) { pick(homeOf(env)) }

    val badges = if (modern) emptyMap() else mapOf("messages" to unreadMsgs)
    // With the full sidebar the page sits to the right of it, so screens split their own width evenly instead of at the hinge.
    val fullSide = size == WidthClass.Expanded
    val paneHinge = if (fullSide) null else hinge
    val sideLinks = listOf(
        SideLink(Icons.Outlined.Home, "Landlordspaces homepage") { hub = false; go(Env.MARKET, "home") },
        SideLink(Icons.Outlined.Groups, "Tenants") { push(TenantsRoute) },
        SideLink(Icons.Outlined.Handshake, "Connect (Services)") { openWeb("Landlordspaces Connect", "/connect") },
        SideLink(Icons.Outlined.PhotoLibrary, "Professional portfolios") { push(PortfoliosRoute()) },
        SideLink(Icons.Outlined.AddPhotoAlternate, "My portfolio") { push(MyPortfolioRoute) },
        SideLink(Icons.Outlined.Shield, "Deals & Deposits") { push(DealsRoute) },
        SideLink(Icons.Outlined.AddCircleOutline, "Create") { creatingHub = true },
        SideLink(Icons.Outlined.PersonSearch, "Property Requests") { push(WantedRoute) },
        SideLink(Icons.Outlined.Savings, "Rent Savings & loans") { push(RentSavingsRoute) },
        SideLink(Icons.Outlined.Calculate, "Mortgage calculator") { push(MortgageRoute(0.0, "")) },
        SideLink(Icons.Outlined.Calculate, "Investment calculator") { push(InvestCalcRoute) },
        SideLink(Icons.Outlined.Translate, "Language & currency") { push(PrefsRoute) },
        SideLink(Icons.Outlined.MyLocation, "Exact location") { push(SpotRoute) },
        SideLink(Icons.Outlined.PinDrop, "Map pins & location") { push(MyLocationsRoute) },
        SideLink(Icons.Outlined.CardGiftcard, "Referral") { push(ReferralRoute) },
        SideLink(Icons.Outlined.Storage, "Storage and data") { push(StorageRoute) },
        SideLink(Icons.Outlined.Event, "Viewings") { push(ViewingsRoute) },
        SideLink(Icons.Outlined.VerifiedUser, "Verify a document") { Nav621.open(DocCheckRoute()) },
        SideLink(Icons.Outlined.Architecture, "Studio (Floor Plan)") { Nav621.open(FloorPlansRoute) },
        SideLink(Icons.Outlined.Notifications, "Notifications", unreadNotes) { push(NotificationsRoute) },
        SideLink(Icons.Outlined.Insights, "Reports & Analytics") { openWeb("Property Analytics", "/account/analytics") },
        SideLink(Icons.Outlined.Settings, "Settings") { push(SecurityRoute) },
    )
    val content: @Composable () -> Unit = {
        Column(Modifier.fillMaxSize()) {
            val band = false // both environment home screens carry their own switch now
            if (band) EnvBand(env) { switchEnv(it) }
            ForceBar()
            val notice by Comms.bar.collectAsState()
            NinGateHost()
            if (repo.offline) OfflineBanner(waiting = session.pending() + Drafts.waiting(context), top = notice == null)
            val inner = if (band || repo.offline || notice != null) Modifier.consumeWindowInsets(WindowInsets.statusBars) else Modifier
            Box(Modifier.weight(1f).fillMaxWidth().then(inner)) {
                val find: @Composable () -> Unit = {
                    key(bMarket, bCat, bQuery, bCity, bMin, bMax, bSort) { SearchGlass(repo, size != WidthClass.Compact, paneHinge, bMarket, bCat, bQuery, openListing, bFilters, { bFilters = false }, openWeb, { push(PersonRoute(it)) }, { pick("map") }, bCity, bMin, bMax, bSort) }
                }
                if (modern) when (dest) {
                    "home" -> Column(Modifier.fillMaxSize().background(Color.White)) {
                        StatusBar(darkBackground = false)
                        Header702(guest, session.name, avatar, unreadMsgs, unreadNotes, { push(AiRoute) }, openMessages, { push(NotificationsRoute) }, openAccount) { signIn("") }
                        if (!fullSide) Switch702(env, { switchEnv(it) }, Modifier.padding(horizontal = 16.dp).padding(bottom = 10.dp))
                        Box(Modifier.weight(1f)) {
                            if (env == Env.WORK && !guest) Workspace702(repo, size != WidthClass.Compact, { t, u -> openWeb(t, u) }) { push(it) }
                            else HomeFull(repo, size != WidthClass.Compact, { u, t -> openWeb(t, u) }, openListing, { signIn("") }, null, { push(NotificationsRoute) }, bare = true)
                        }
                    }
                    "explore" -> if (!results) Explore702(size != WidthClass.Compact, { t, u -> openWeb(t, u) }, { openBrowse("", "", "") }) { push(AiRoute) }
                        else Column(Modifier.fillMaxSize()) {
                            TopBar("Search", { results = false })
                            Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) {
                                find()
                                if (reserveHint) ReserveHintBanner(bMarket, { bMarket = if (bMarket == "sell") "rent" else "sell" }, { reserveHint = false }, Modifier.align(Alignment.BottomCenter).padding(bottom = navSpace()))
                            }
                        }
                    "map" -> Box(Modifier.fillMaxSize()) { ExploreMapScreen(repo, size != WidthClass.Compact, openListing); if (stack.isEmpty()) SpotBeacon(Modifier.align(Alignment.CenterStart).padding(start = 2.dp)) { push(SpotRoute) } }
                    "saved" -> SavedGlass(repo, size != WidthClass.Compact, openListing, { go702(Env.MARKET, "search") })
                    else -> ProfileGlass(repo, size != WidthClass.Compact, paneHinge, openWeb, { push(ProfileRoute) }, { push(SecurityRoute) }, { push(HelpRoute) }, { push(AiRoute) },
                        { pick("saved") }, { push(NotificationsRoute) }, { push(WalletRoute) },
                        { session.signOut(); Alerts.stop(context); Push.forget(context); onSignedOut() }, { session.signOut(); Alerts.stop(context); Push.forget(context); onSignedOut() })
                } else when (dest) {
                    // v3.30.12: the website's homepage, top to bottom without its footer; open to everyone
                    // v3.30.13: members have their main dashboard (hub) and the website's homepage; visitors have the homepage.
                    "home" -> if (hub && !guest) MarketHome(repo, size != WidthClass.Compact, paneHinge, "hub", { if (it == Env.MARKET) hub = false else switchEnv(it) }, openListing, openBrowse, openWeb, { push(NotificationsRoute) }, openMessages, { pick("map") }, { push(WalletRoute) },
                        { push(DealsRoute) }, { push(NewListingRoute("sell")) }, { go(Env.MARKET, "profile") },
                        openFilters = { bFilters = true; openBrowse("", "", "") }, openSavings = { push(RentSavingsRoute) }, openConnect = { push(ConnectRoute) },
                        openWanted = { push(WantedRoute) }, openMortgage = { push(MortgageRoute(0.0, "")) },
                        openPerson = { push(PersonRoute(it)) }, openGuide = { push(GuideRoute(it)) }, openSaved = { pick("saved") })
                        else HomeFull(repo, size != WidthClass.Compact, { u, t -> openWeb(t, u) }, openListing, { signIn("") }, if (guest) null else ({ hub = true }), { push(NotificationsRoute) })
                    "search" -> Box(Modifier.fillMaxSize()) {
                        key(bMarket, bCat, bQuery, bCity, bMin, bMax, bSort) { SearchGlass(repo, size != WidthClass.Compact, paneHinge, bMarket, bCat, bQuery, openListing, bFilters, { bFilters = false }, openWeb, { push(PersonRoute(it)) }, { pick("map") }, bCity, bMin, bMax, bSort) }
                        if (reserveHint) ReserveHintBanner(bMarket, { bMarket = if (bMarket == "sell") "rent" else "sell" }, { reserveHint = false }, Modifier.align(Alignment.BottomCenter).padding(bottom = navSpace()))
                    }
                    "map" -> ExploreMapScreen(repo, size != WidthClass.Compact, openListing)
                    "saved" -> SavedGlass(repo, size != WidthClass.Compact, openListing, { pick("search") })
                    "overview" -> WorkHome(repo, size != WidthClass.Compact, paneHinge, env, { switchEnv(it) }, openListing, { pick("properties") }, { push(WalletRoute) }, { pick("messages") }, { push(NotificationsRoute) }, openWeb)
                    "properties" -> ListScreen(session, repo, openWeb, { pick("overview") }, { push(NotificationsRoute) }, { push(AiRoute) }, openAccount, { pick("overview") })
                    "money" -> MoneyHome({ push(it) }, openWeb, propBonus) // v3.30.11: a simple icon grid; the Wallet icon opens the full wallet
                    "messages" -> MessagesGlass(repo, size != WidthClass.Compact) { push(ChatRoute(it)) }
                    else -> ProfileGlass(repo, size != WidthClass.Compact, paneHinge, openWeb, { push(ProfileRoute) }, { push(SecurityRoute) }, { push(HelpRoute) }, { push(AiRoute) },
                        { go(Env.MARKET, "saved") }, { push(NotificationsRoute) }, { push(WalletRoute) },
                        { session.signOut(); Alerts.stop(context); Push.forget(context); onSignedOut() }, { session.signOut(); Alerts.stop(context); Push.forget(context); onSignedOut() })
                }
                if (compare.size >= 2 && stack.isEmpty()) CompareBar(compare.size, { push(CompareRoute) }, { compare.clear() }, Modifier.align(Alignment.BottomCenter).padding(bottom = LocalNavPad.current))
                // The + is only on My Workspace → Properties (List Property) and Messages (New chat); nowhere else.
                if (stack.isEmpty() && dest == "properties") TabFab("List Property", Icons.Outlined.AddHome, { push(NewListingRoute("sell")) }, Modifier.align(Alignment.BottomEnd).padding(bottom = LocalNavPad.current))
                if (stack.isEmpty() && dest == "messages") TabFab("New chat", Icons.Outlined.AddComment, { newChat = true }, Modifier.align(Alignment.BottomEnd).padding(bottom = LocalNavPad.current))
                // v3.30.25: the exact-location beacon, for visitors and members, with or without internet (the map has its own locator)
                if (!modern && stack.isEmpty() && dest != "map") SpotBeacon(Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = LocalNavPad.current + (if (dest == "properties" || dest == "messages" || compare.size >= 2) 78.dp else 2.dp))) { push(SpotRoute) }
                // v3.28.0: no floating button on the Marketplace tabs (Ask Max is in the Home top bar)
            }
        }
    }

    if (size == WidthClass.Compact) {
        Box(Modifier.fillMaxSize().glassBackground()) {
            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                containerColor = Color.Transparent,
                bottomBar = { GlassNavBar(if (modern) TABS702 else destsOf(env), dest, badges) { pick(it) } },
            ) { pad ->
                // v3.30.15: every tab is full screen: the page runs behind the floating bar and keeps its own space at the end (navSpace)
                androidx.compose.runtime.CompositionLocalProvider(LocalNavPad provides pad.calculateBottomPadding()) {
                    Box(Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()).windowInsetsPadding(WindowInsets.safeDrawing.only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))) { content() }
                }
            }
        }
    } else {
        Row(Modifier.fillMaxSize().glassBackground()) {
            GlassSideNav(env, dest, badges, fullSide, { pick(it) }, { switchEnv(it) }, if (fullSide && !modern) sideLinks else emptyList(), if (modern) TABS702 else null)
            Box(Modifier.weight(1f).fillMaxHeight()) { content() }
        }
    }

    // Screens opened from the tabs sit on top of everything (hiding the bar) and keep the tab underneath as it was.
    stack.forEachIndexed { i, s ->
        Box(Modifier.fillMaxSize().background(Brand.Bg).pointerInput(Unit) { detectTapGestures { } }) {
            when (s) {
                is ListingScreen -> DetailGlass(repo, s.key, size != WidthClass.Compact, hinge, { pop() }, openListing, { push(ChatRoute(it)) }, openWeb, compare.any { c -> c.id.toString() == s.key || c.id == (s.key.toIntOrNull() ?: -1) }, toggleCompare, { tg, auto -> push(MapRoute(tg, auto)) })
                is ChatRoute -> ChatScreen(repo, s.id, { pop() }, openListing)
                // v3.37.0: these had a tab before; now they open on top of whatever is on the screen
                MessagesRoute -> Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) { StatusBar(darkBackground = false); TopBar("Messages", { pop() }); Box(Modifier.weight(1f).consumeWindowInsets(WindowInsets.statusBars)) { MessagesGlass(repo, size != WidthClass.Compact, false) { push(ChatRoute(it)) } } }
                    TabFab("New chat", Icons.Outlined.AddComment, { newChat = true }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding())
                }
                MyPropertiesRoute -> Box(Modifier.fillMaxSize()) {
                    ListScreen(session, repo, openWeb, { pop() }, { push(NotificationsRoute) }, { push(AiRoute) }, openAccount, { pop() }, back = true)
                    TabFab("Add property", Icons.Outlined.AddHome, { push(NewListingRoute("sell")) }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding())
                }
                AllToolsRoute -> AllTools702Screen(repo, { pop() }, openWeb)
                is WebRoute -> Column(Modifier.fillMaxSize()) {
                    StatusBar(darkBackground = false)
                    var liveTitle by remember(i) { mutableStateOf(s.title) }
                    TopBar(liveTitle, { pop() })
                    WebPage(session, s.path, Modifier.weight(1f).navigationBarsPadding(), onTitle = { liveTitle = it })
                }
                is PageRoute -> key(s) { PageScreen(repo, s.title, s.path, { if (stack.lastOrNull() === s) pop() else stack.remove(s) }, { stack.remove(s) }, { nativeFor("", it) }, openWeb) { t, p -> push(WebRoute(t, p)) } }
                SpotRoute -> SpotScreen(session, guest, { pop() }, { Guest.after = SpotRoute; Guest.tab = null; signIn("Sign in or create a free account to save this place. It is waiting for you.") }) // v3.30.25
                WalletRoute -> Wallet610Screen(repo, openWeb, { push(RentSavingsRoute) }, { push(DealsRoute) }, { push(ReferralRoute) }, { push(NotificationsRoute) }, { ref -> push(ServiceOrderRoute(ref)) }, { push(EscrowRoute) }, { pop() })
                SavedRoute -> SavedScreen(repo, { pop() }, openListing)
                NotificationsRoute -> NotificationsScreen(repo, { pop() }, openNotice)
                ViewingsRoute -> ViewingsScreen(repo, { pop() }, { k -> push(ListingScreen(k)) })
                WorkspaceRoute -> WorkspaceScreen(repo, { pop() }, openListing, openWeb)
                CompareRoute -> CompareScreen(compare, { pop() }, { l -> compare.removeAll { it.id == l.id } }, openListing)
                TenantsRoute, TmHomeRoute -> TenantManagerHomeScreen(repo, { pop() }, { push(TmTenantRoute(it)) }, { push(TmReceiptsRoute) }, openWeb) // v3.28.0: native Tenant Manager
                is TmTenantRoute -> TenantDetailScreen(repo, s.id, { pop() }, openWeb)
                TmReceiptsRoute -> TmReceiptsScreen(repo, { pop() }) { push(TmTenantRoute(it)) }
                InspectJobsRoute -> InspectorJobsScreen(repo, { pop() }, { push(InspectJobRoute(it)) }, openWeb)
                is InspectJobRoute -> InspectorJobChecklistScreen(repo, s.id, { pop() }) { la, lo, t -> push(NavToRoute(la, lo, t)) }
                is InspectReportRoute -> InspectionReportScreen(repo, s.id, { pop() })
                is PortfoliosRoute, is PortfolioRoute, is PfProjectRoute, is PfConfirmRoute, MyPortfolioRoute, PfProfileRoute, is PfEditRoute, PfReviewsRoute, PfThreadsRoute, is PfChatRoute -> key(s) { PortfolioScreens(repo, s, { pop() }, openWeb) } // v3.31.0
                is ProProfileRoute -> ProProfileScreen(repo, s.id, { pop() })
                AgencyRoute -> AgencyHubScreen(repo, { pop() }, openWeb, { push(BusinessRoute) }) { push(CataloguesRoute) }
                ProfileRoute -> ProfileScreen(repo, { pop() }, openWeb)
                SecurityRoute -> SecurityScreen(repo, { pop() }, openWeb, { Alerts.stop(context); onSignedOut() })
                HelpRoute, HelpCenterRoute -> HelpCenterScreen(repo, { pop() }, { push(GuideRoute(it)) }, { push(SupportTicketsRoute) }) { push(AiRoute) } // v3.29.0: native Help Centre
                AiRoute -> AiScreen(repo, { pop() }, openWeb, openListing)
                is AskAiRoute -> AiScreen(repo, { pop() }, openWeb, openListing, s)
                is MapRoute -> NavScreen704(remember(repo) { Net704(repo) }, s.target, hinge, s.auto, false, { k -> stack.remove(s); push(ListingScreen(k)) }, { stack.remove(s); push(ViewingsRoute) }, { t -> MapScreen(t, s.auto, { pop() }) }) { stack.remove(s) } // v3.39.0: the earlier page only for a website without navigation
                NavNowRoute -> NavScreen704(remember(repo) { Net704(repo) }, null, hinge, false, false, { k -> stack.remove(s); push(ListingScreen(k)) }, { stack.remove(s); push(ViewingsRoute) }, { t -> MapScreen(t, false, { pop() }) }) { stack.remove(s) }
                is NearMapRoute -> NearMapScreen(remember(repo) { Net703(repo) }, s.key, hinge, { push(MapRoute(it, true)) }) { pop() } // v3.38.0
                DealsRoute -> DealsGlass(repo, { pop() }, { push(DealRoute(it, false)) }, { push(DealRoute(it, true)) })
                is DealRoute -> DealDetailGlass(repo, s.id, s.deposit, { pop() })
                ConnectRoute -> ConnectGlass(repo, { pop() }, openWeb, { tg -> push(MapRoute(tg, true)) })
                is StillAvailableRoute -> StillAvailableScreen(repo, s.id, { pop() }) { slug -> push(ListingScreen(slug)) } // v3.30.3
                ConnectPortalRoute -> ConnectPortalScreen(repo, { pop() }, { push(InspectJobsRoute) }, { push(ConnectRoute) }, { push(WalletRoute) }, { openWeb("Verification", "app:verification") }) // v3.30.2
                is NewListingRoute -> NewListingScreen(session, repo, s.market, { pop() })
                is DraftRoute -> DraftEditScreen(session, repo, s.id, { pop() }) // v3.30.27: edit a local draft full-screen (no bottom bar / beacon on top)
                is PropertyFormRoute -> key(s) { PropertyFormScreen(session, repo, s, { pop() }) { t, p -> push(PageRoute(t, p)) } } // v3.30.21
                WantedRoute -> WantedGlass(repo, { pop() }, openListing, { push(NewListingRoute("buy")) })
                is MortgageRoute -> MortgageCalc(s.price, s.currency, { pop() }, openWeb)
                PrefsRoute -> PrefsScreen(repo, { pop() })
                RentSavingsRoute -> RentSavingsGlass(repo, { pop() }, openWeb)
                MyLocationsRoute -> MyLocationsGlass(repo, { pop() }) { push(LocationRoute(it)) }
                is LocationRoute -> LocationGlass(repo, s.id, { pop() })
                is PersonRoute -> PersonScreen(repo, s.id, { pop() }, openListing, { push(ShowroomRoute(s.id)) }) { push(ChatRoute(it)) }
                is GuideRoute -> GuideScreen(repo, s.slug, { pop() })
                ReferralRoute -> ReferralScreen(repo, { pop() })
                PropertyBonusRoute -> PropertyBonusScreen(repo, { pop() }, openListingKey = { push(ListingScreen(it)) }, addProperty = { push(NewListingRoute("sell")) }, verify = { push(DocsRoute(it)) }, withdraw = { push(ReferralRoute) })
                StorageRoute -> StorageScreen(repo, { pop() })
                EmailVerifyRoute -> EmailVerifyScreen(repo.session, { pop() }, { pop() })
                IntroRoute -> Onboarding { pop() } // v3.19.0: replay from Profile
                is LinkGoneRoute -> LinkGoneScreen(s.message, { pop() }, { stack.clear(); go(Env.MARKET, homeOf(Env.MARKET)) }, { stack.clear(); openBrowse("", "", "") })
                // v3.18.0
                CataloguesRoute -> CataloguesScreen(repo, { pop() }, { push(CatalogueRoute(it)) }, { push(CatalogueEditRoute(0)) }, { push(ShowroomRoute(0)) })
                is CatalogueEditRoute -> CatalogueEditScreen(repo, s.id, { pop() }) { nid -> pop(); if (s.id > 0 && stack.lastOrNull() == CatalogueRoute(s.id)) pop(); push(CatalogueRoute(nid)) }
                is CatalogueRoute -> CatalogueScreen(repo, s.id, { pop() }, { push(CatalogueEditRoute(s.id)) }, openListing)
                is ShowroomRoute -> ShowroomScreen(repo, s.id, { pop() }, openListing, { push(NewListingRoute("sell")) }) { push(CatalogueEditRoute(0)) }
                VerificationRoute -> VerificationScreen(repo, { pop() }, { push(VerifyApplyRoute) }, { push(ProfileRoute) })
                VerifyApplyRoute -> VerifyApplyScreen(repo, { pop() }, { pop() })
                CommunityRoute -> CommunityScreen(repo, { pop() }, { push(TopicRoute(it)) }, { push(AskRoute(it)) }, { push(EventsRoute) }, { push(EventRoute(it)) }, { push(MyCommunityRoute) })
                is TopicRoute -> TopicScreen(repo, s.id, { pop() })
                is AskRoute -> AskScreen(repo, s.section, { pop() }) { tid -> pop(); push(TopicRoute(tid)) }
                EventsRoute -> EventsScreen(repo, { pop() }, { push(EventRoute(it)) })
                is EventRoute -> EventScreen(repo, s.slug, { pop() })
                MyCommunityRoute -> MyCommunityScreen(repo, { pop() }, { push(TopicRoute(it)) }, { push(EventRoute(it)) })
                ValuationsRoute -> ValuationsScreen(repo, { pop() }, { push(ValuationRoute(it)) }, { push(NewValuationRoute(0)) })
                is ValuationRoute -> ValuationScreen(repo, s.id, { pop() }, openListing)
                is NewValuationRoute -> NewValuationScreen(repo, s.propertyId, { pop() }) { vid -> pop(); push(ValuationRoute(vid)) }
                BusinessRoute -> BusinessScreen(repo, { pop() }, { push(LeadsRoute(it)) }, { push(LeadRoute(it)) }, { push(BizDocsRoute) }, { push(ProjectsRoute) })
                is LeadsRoute -> LeadsScreen(repo, s.stage, { pop() }, { push(LeadRoute(it)) })
                is LeadRoute -> LeadScreen(repo, s.id, { pop() }, { k -> push(ListingScreen(k)) })
                BizDocsRoute -> BizDocsScreen(repo, { pop() })
                ProjectsRoute -> ProjectsScreen(repo, { pop() })
                // v3.21.0: P2P services and navigation to a client
                ServicesRoute -> ServicesScreen(repo, { pop() }, { c, m -> push(ServiceRequestRoute(c, m)) }, { push(ServiceOrderRoute(it)) }, { push(ProConsoleRoute) }, openWeb)
                is ServiceRequestRoute -> ServiceRequestScreen(repo, s.category, s.mode, { pop() }, { ref -> pop(); push(EscrowRoomRoute(ref)) }, { push(WalletRoute) }, onSignIn = if (guest) ({ signIn("Last step: create a free account or sign in. Your booking is saved and opens again right after.") }) else null) // v3.28.0: every escrow checkout ends in the Order Room
                EscrowRoute -> EscrowScreen(repo, { pop() }, { push(EscrowRoomRoute(it)) }, { m -> push(ServiceRequestRoute("", m)) }, openWeb, { push(WalletRoute) }) // v3.23.0
                // v3.26.0: Report Center and money screens
                is ReportSubmitRoute -> SubmitReportScreen(repo, s.type, s.id, s.ref, { pop() }) { t -> pop(); push(ReportDoneRoute(t)) }
                is ReportDoneRoute -> ReportConfirmationScreen(s.ticket, { pop() }) { pop(); push(MyReportsRoute) }
                MyReportsRoute -> MyReportsScreen(repo, { pop() }) { push(ReportDetailRoute(it)) }
                is ReportDetailRoute -> ReportDetailScreen(repo, s.ticket, { pop() })
                WalletIdRoute -> WalletIdScreen(repo, { pop() })
                IdCentreRoute -> IdCentreScreen(repo, { pop() })
                IdNinRoute -> IdNinScreen(repo, { pop() })
                IdCompanyRoute -> IdCompanyScreen(repo, { pop() })
                BanksRoute -> BankAccountsScreen(repo, { pop() })
                // v3.29.0: Phase 4 screens
                is RentGoalRoute -> RentSavingsPlanScreen(repo, s.id, { pop() }, openWeb)
                RentLoanApplyRoute -> RentLoanApplyScreen(repo, { pop() }) { id -> pop(); push(RentLoanRoute(id)) }
                is RentLoanRoute -> RentLoanRepaymentScreen(repo, s.id, { pop() }, openWeb)
                EarningsRoute -> EarningsOverviewScreen(repo, { pop() }) { push(it) }
                QuickEarnRoute -> QuickEarnScreen(repo, { pop() })
                ClickBonusRoute -> ClickBonusScreen(repo, { pop() }, openListing)
                InvestCalcRoute -> InvestmentCalculatorScreen { pop() }
                is DocCheckRoute -> key(s) { DocCheckScreen(repo, s, { pop() }) } // v3.30.24
                FloorPlansRoute -> PlanStudioScreen(repo, { pop() }, { push(ServiceRequestRoute("architecture", "pick")) })
                is PlanRoute -> key(s) { PlanScreen(repo, s, { pop() }, openWeb) }
                is PlanShowRoute -> key(s) { PlanShowScreen(repo, s, { pop() }) }
                SupportTicketsRoute -> SupportTicketsScreen(repo, { pop() }) { push(SupportTicketRoute(it)) }
                is SupportTicketRoute -> SupportTicketScreen(repo, s.ref, { pop() })
                // v3.27.0: Phase 2 screens
                is GalleryRoute -> GalleryLightboxScreen(s.photos, s.start, s.title) { pop() }
                DiscoverRoute -> DiscoverScreen(repo, { pop() }, openListing, { push(AskWordsRoute("")) }) { push(RelocGuideRoute) }
                is AskWordsRoute -> AskPlainWordsScreen(repo, s.q, { pop() }, openListing) { u -> if (!routeNative(u)) openWeb("Search", u) }
                RelocGuideRoute -> RelocationGuideScreen(repo, { pop() }, openWeb)
                is PerfRoute -> ListingPerformanceScreen(repo, s.id, { pop() }, { push(BoostRoute(s.id)) }) { push(DocsRoute(s.id)) }
                is BoostRoute -> BoostPromoteScreen(repo, s.id, { pop() })
                is DocsRoute -> OwnershipDocsScreen(repo, s.id, { pop() })
                StatementsRoute -> StatementsExportScreen(repo, { pop() })
                DisputesRoute -> DisputeCenterScreen(repo, { pop() }, { push(EscrowRoomRoute(it)) }, { push(MyReportsRoute) })
                is EscrowRoomRoute -> EscrowRoomScreen(repo, s.ref, { pop() }, openWeb) { push(ServiceOrderRoute(it)) }
                is ServiceOrderRoute -> ServiceOrderScreen(repo, s.ref, { pop() }) { la, ln, t -> push(NavToRoute(la, ln, t)) }
                ProConsoleRoute -> ProConsoleScreen(repo, { pop() }, { push(ServiceOrderRoute(it)) }, openWeb)
                is NavToRoute -> NavScreen704(remember(repo) { Net704(repo) }, remember(s) { MapTarget(s.title, "", "", "", s.lat, s.lng) }, hinge, true, true, { k -> stack.remove(s); push(ListingScreen(k)) }, { stack.remove(s); push(ViewingsRoute) }, { t -> TurnByTurn(Pair(s.lat, s.lng), s.title, "drive") { pop() } }) { stack.remove(s) }
            }
        }
    }
    // v3.39.0: a running journey stays in reach on every page
    if (stack.lastOrNull().let { it != NavNowRoute && it !is MapRoute && it !is NavToRoute }) Box(Modifier.fillMaxSize()) { NavBar704(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 88.dp)) { t -> push(if (t == null) NavNowRoute else MapRoute(t, true)) } }
    // v3.30.25: offered once after installing; location is asked for only after "Turn on"
    var offerSpot by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(2500); if (!SpotKeep.offered(context) && stack.isEmpty() && link.value == null) offerSpot = true }
    if (offerSpot && stack.isEmpty() && (!modern || dest == "map")) { // v3.37.0: only where a place matters, never over the first page
        BackHandler { SpotKeep.offerDone(context); offerSpot = false }; SpotOffer(onOpen = { push(SpotRoute) }) { offerSpot = false } }
    CampaignHost(session, if (offerSpot && (!modern || dest == "map")) AiRoute else stack.lastOrNull() ?: if (dest == "money" || dest == "messages") AiRoute else null, openWeb) // v3.30.16: notices and banners, one queue
    if (newChat) NewChatSheet({ newChat = false }, { openWeb("Find agents", "/agents") }, { push(NewListingRoute("buy")) }, { push(ServicesRoute) })
    if (creatingHub) CreateSheet(
        onDismiss = { creatingHub = false },
        listProperty = { push(NewListingRoute("sell")) },
        postWanted = { push(NewListingRoute("buy")) },
        requestService = { push(ServicesRoute) }, // v3.21.0: native P2P services
        mortgage = { push(MortgageRoute(0.0, "")) },
        savings = { push(RentSavingsRoute) },
        wanted = { push(WantedRoute) },
    )
}

