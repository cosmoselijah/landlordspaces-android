package com.landlordspaces.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.PinDrop
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray

data object SpotRoute : Screen

/** Rings that travel outwards. phase null: standing still (animations switched off on the phone, or a design check). */
@Composable
private fun Beam(size: Dp, core: Dp, color: Color, rings: Int = 3, still: Boolean = false) {
    val t = if (still) 0.35f else { val x by rememberInfiniteTransition(label = "beam").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ring"); x }
    Canvas(Modifier.size(size)) {
        val r0 = core.toPx() / 2; val r1 = this.size.minDimension / 2
        repeat(rings) { i -> val p = (t + i.toFloat() / rings) % 1f; drawCircle(color.copy(alpha = (1f - p) * 0.55f), r0 + (r1 - r0) * p, style = Stroke(2.dp.toPx())) }
    }
}

/** The beaming button on every tab. */
@Composable
fun SpotBeacon(modifier: Modifier = Modifier, still: Boolean = reducedMotion(LocalContext.current), onClick: () -> Unit) {
    Box(modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Beam(84.dp, 50.dp, Color(0xFF12B886), still = still)
        Box(Modifier.size(52.dp).shadow(10.dp, CircleShape, spotColor = Color(0x80063B34)).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF17998C), Brand.Primary, Color(0xFF0B4F4A)))).border(1.5.dp, Color(0x99F5C74A), CircleShape)
            .clickable { onClick() }.semantics { contentDescription = "Find my exact coordinates"; role = Role.Button }, contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.LocationOn, null, Modifier.size(27.dp), tint = Color.White)
        }
    }
}

/** Starts reading while this is on the screen and carries on after location was allowed or switched on. Gives back what a tap on the main button should do. */
@Composable
private fun rememberSpotAsk(): () -> Unit {
    val ctx = LocalContext.current; val owner = LocalLifecycleOwner.current; val me = remember { "screen" + SystemClock.elapsedRealtimeNanos() } // each screen counts for itself, so one closing never stops another
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { g ->
        SpotFinder.start(ctx, me)
        val act = ctx.findFragmentOrPlainActivity()
        if (g.values.none { it } && act != null && !act.shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION)) try { ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))) } catch (e: ActivityNotFoundException) { }
    }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_START) SpotFinder.start(ctx, me) else if (e == Lifecycle.Event.ON_STOP) SpotFinder.stop(ctx, me) }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); SpotFinder.stop(ctx, me) }
    }
    return {
        when (SpotFinder.state.value) {
            "denied", "rough" -> ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            "off" -> try { ctx.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } catch (e: ActivityNotFoundException) { }
            else -> SpotFinder.start(ctx, me)
        }
    }
}
private fun Context.findFragmentOrPlainActivity(): android.app.Activity? { var c: Context? = this; while (c is android.content.ContextWrapper) { if (c is android.app.Activity) return c; c = c.baseContext }; return null }

@Composable
private fun Act(label: String, icon: ImageVector, modifier: Modifier = Modifier, main: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Row(modifier.height(50.dp).clip(RoundedCornerShape(25.dp)).background(if (main) Brand.Primary.copy(alpha = if (enabled) 1f else 0.4f) else Brand.MintSoft).clickable(enabled = enabled) { onClick() }.padding(horizontal = 9.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        val c = if (main) Color.White else Brand.Primary.copy(alpha = if (enabled) 1f else 0.45f)
        Icon(icon, null, Modifier.size(18.dp), tint = c); Spacer(Modifier.size(6.dp)); Text(label, color = c, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, softWrap = false)
    }
}

/** The dial and the coordinates: the same on the full screen and on the small card. */
@Composable
internal fun SpotReadout(s: Spot?, state: String, sats: Pair<Int, Int>, now: Long, still: Boolean, big: Boolean, onAsk: () -> Unit) {
    val locked = state == "locked" && s != null && SpotMath.ago(s, now) <= 30
    val tone = if (locked) Color(0xFF12B886) else Color(0xFFF2A900)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val d = if (big) 190.dp else 116.dp
        Box(Modifier.size(d), contentAlignment = Alignment.Center) {
            Beam(d, if (big) 78.dp else 54.dp, tone, 4, still || state == "denied" || state == "off")
            Canvas(Modifier.size(d)) { val r = size.minDimension / 2; val c = Offset(size.width / 2, size.height / 2); for (k in 0 until 4) { val a = k * Math.PI / 2; val dx = Math.cos(a).toFloat(); val dy = Math.sin(a).toFloat(); drawLine(tone.copy(alpha = 0.7f), c + Offset(dx * r * 0.88f, dy * r * 0.88f), c + Offset(dx * r, dy * r), 2.dp.toPx()) } }
            Box(Modifier.size(if (big) 74.dp else 50.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF17998C), Brand.Primary, Color(0xFF0B4F4A)))).border(2.dp, tone, CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.LocationOn, null, Modifier.size(if (big) 38.dp else 26.dp), tint = Color.White) }
        }
        val head = when { state == "denied" -> "Allow location to begin"; state == "off" -> "Location is switched off"; s == null -> "Finding you…"; SpotMath.ago(s, now) > 30 -> "Last found ${SpotMath.ago(s, now)} seconds ago"; locked -> "Locked on"; state == "rough" -> "Only roughly allowed"; else -> "Getting sharper…" }
        Text(head, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (locked) Color(0xFF08704F) else Color(0xFF8A5A00), modifier = Modifier.padding(top = 6.dp))
        if (s != null) {
            Text(SpotMath.six(s.lat) + ",\u00A0" + SpotMath.six(s.lng), fontFamily = LsHead, fontWeight = FontWeight.ExtraBold, fontSize = if (big) 25.sp else 22.sp, lineHeight = 32.sp, color = Brand.Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Text(SpotMath.acc(s.acc) + (if (sats.first > 0) "  ·  ${sats.first} satellites" else "") + (s.alt?.let { "  ·  " + it.toInt() + " m high" } ?: ""), fontSize = 14.sp, color = Brand.Muted, modifier = Modifier.padding(top = 2.dp))
            if (s.fake) Text("Another app is faking this phone’s location.", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Brand.Danger, modifier = Modifier.padding(top = 4.dp))
        }
        val help = when { state == "denied" -> "Your phone asks once. The position stays on this phone unless you save or share it."; state == "off" -> "Turn on Location in your phone’s settings."; state == "rough" -> "Allow the precise location to get exact coordinates."; s == null -> "This works without internet. Near a window or outside it is quicker."; !locked -> "Hold still for a few seconds. Near a window or outside it gets sharper."; else -> "" }
        if (help.isNotEmpty()) Text(help, fontSize = 13.5.sp, lineHeight = 19.sp, color = Brand.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).widthIn(max = 320.dp))
        if (state == "denied" || state == "off" || state == "rough") Box(Modifier.padding(top = 14.dp)) { Act(if (state == "off") "Turn on Location" else "Allow location", Icons.Outlined.LocationOn, main = true) { onAsk() } }
    }
}

@Composable private fun rememberNow(still: Boolean): Long { var n by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }; if (!still) LaunchedEffect(Unit) { while (true) { delay(1000); n = SystemClock.elapsedRealtime() } }; return n }

/** The switch for the live notification; it asks for what Android needs first. */
@Composable
private fun LiveSwitch() {
    val ctx = LocalContext.current; val on by SpotKeep.live.collectAsState()
    LaunchedEffect(Unit) { SpotKeep.load(ctx) }
    val ask = rememberSpotTurnOn()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable { if (on) SpotKeep.turnOff(ctx) else ask() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("Live in my notifications", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = Brand.Ink)
            Text("Swipe down any time to see, copy or share your coordinates, also with the app closed. It rests while the screen is off and uses some battery.", fontSize = 13.5.sp, lineHeight = 19.sp, color = Brand.Muted)
        }
        Switch(on, { if (on) SpotKeep.turnOff(ctx) else ask() }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Primary))
    }
}

/** Asks for location and notifications, then switches the live notification on. */
@Composable
fun rememberSpotTurnOn(after: () -> Unit = {}): () -> Unit {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (hasLocation(ctx)) SpotKeep.turnOn(ctx); after() }
    return { ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION) + (if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.POST_NOTIFICATIONS) else emptyArray<String>())) }
}

/** Android 13 and newer: one tap puts the tile beside Wi-Fi. Older phones: how to do it. */
@Composable
private fun TileRow() {
    val ctx = LocalContext.current; var told by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text("One-tap button beside Wi-Fi", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = Brand.Ink)
            Text(told.ifEmpty { if (Build.VERSION.SDK_INT >= 33) "Swipe down and tap Exact location, from any app." else "Swipe down twice, tap the pencil, and drag Exact location into your buttons." }, fontSize = 13.5.sp, lineHeight = 19.sp, color = Brand.Muted)
        }
        if (Build.VERSION.SDK_INT >= 33) Act("Add", Icons.Outlined.LocationOn) {
            try { ctx.getSystemService(android.app.StatusBarManager::class.java).requestAddTileService(ComponentName(ctx, SpotTile::class.java), "Exact location", android.graphics.drawable.Icon.createWithResource(ctx, R.drawable.ic_spot), ctx.mainExecutor) { r -> told = if (r == 1 || r == 2) "It is there. Swipe down and tap Exact location." else "Not added. You can add it any time." } } catch (e: Exception) { told = "Swipe down twice, tap the pencil, and drag Exact location into your buttons." }
        }
    }
}

/** The full screen. guest: a visitor can do everything except save. */
@Composable
fun SpotScreen(session: Session, guest: Boolean, onBack: () -> Unit, onSignIn: () -> Unit, demo: Spot? = null, saved: JSONArray? = null) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val still = demo != null || reducedMotion(ctx)
    val ask = if (demo == null) rememberSpotAsk() else ({})
    val live by SpotFinder.spot.collectAsState(); val st by SpotFinder.state.collectAsState(); val sats by SpotFinder.sats.collectAsState(); val now = rememberNow(demo != null)
    val s = demo?.copy(at = now) ?: live; val state = if (demo != null) "locked" else st
    var held by remember { mutableStateOf(SpotKeep.held(ctx)) }
    var name by remember { mutableStateOf(held?.optString("name") ?: "") }; var note by remember { mutableStateOf(held?.optString("note") ?: "") }
    var busy by remember { mutableStateOf(false) }; var told by remember { mutableStateOf("") }; var good by remember { mutableStateOf(true) }
    var mine by remember { mutableStateOf(saved) }
    fun load() { if (!guest && demo == null) scope.launch { online { session.callSite("GET", "/api/coords/mine") }.onSuccess { mine = it.optJSONArray("coords") } } }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("Exact location", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 16.dp, vertical = 14.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(24.dp)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SpotReadout(s, state, sats, now, still, true, ask)
                if (s != null) {
                    Column(Modifier.fillMaxWidth().padding(top = 14.dp).clip(RoundedCornerShape(14.dp)).background(Brand.Bg).padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Plus Code" to SpotMath.plus(s), "Degrees" to SpotMath.dms(s)).forEach { (k, v) -> Row(Modifier.fillMaxWidth()) { Text(k, fontSize = 13.5.sp, color = Brand.Muted, modifier = Modifier.weight(1f)); Text(v, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink) } }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Act("Copy", Icons.Outlined.ContentCopy, Modifier.weight(1f)) { SpotKeep.copy(ctx, s) }; Act("Share", Icons.Outlined.Share, Modifier.weight(1f)) { SpotKeep.share(ctx, s) }; Act("Map", Icons.Outlined.Map, Modifier.weight(1f)) { openSpot(ctx, s.lat, s.lng) } }
                }
            }
            val h = held
            if (told.isNotEmpty()) Text(told, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = if (good) Color(0xFF08704F) else Brand.Danger)
            if (h == null) { if (s != null) Act("Save this place", Icons.Outlined.Save, Modifier.fillMaxWidth(), main = true) { SpotKeep.hold(ctx, s); held = SpotKeep.held(ctx); told = "" } }
            else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Save " + SpotMath.six(h.optDouble("lat")) + ", " + SpotMath.six(h.optDouble("lng")), fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = Brand.Ink)
                OutlinedTextField(name, { name = it.take(80) }, Modifier.fillMaxWidth(), label = { Text("Name this place") }, singleLine = true, shape = RoundedCornerShape(12.dp))
                OutlinedTextField(note, { note = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Note (optional)") }, shape = RoundedCornerShape(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Act(if (busy) "Saving…" else if (guest) "Sign in and save" else "Save", Icons.Outlined.Save, Modifier.weight(1f), main = true, enabled = !busy && name.trim().length >= 2) {
                        val la = h.optDouble("lat"); val ln = h.optDouble("lng"); val ac = h.optDouble("acc")
                        if (guest) { SpotKeep.hold(ctx, Spot(la, ln, ac.toFloat(), null, 0, true), name, note); onSignIn() }
                        else { busy = true; scope.launch { online { SpotKeep.save(ctx, session, la, ln, ac, name, note) }.onSuccess { (ok, m) -> good = ok; told = m; if (ok) { held = null; name = ""; note = ""; load() } }.onFailure { good = false; told = friendly(it) }; busy = false } }
                    }
                    Act("Cancel", Icons.Outlined.Close) { SpotKeep.drop(ctx); held = null; name = ""; note = "" }
                }
            }
            LiveSwitch(); TileRow()
            val list = mine
            if (list != null && list.length() > 0) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Saved places", fontWeight = FontWeight.Bold, fontSize = 15.5.sp, color = Brand.Ink, modifier = Modifier.padding(vertical = 8.dp))
                for (i in 0 until minOf(list.length(), 20)) { val c = list.optJSONObject(i) ?: continue
                    Row(Modifier.fillMaxWidth().clickable { openSpot(ctx, c.optDouble("lat"), c.optDouble("lng"), c.str("name")) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(c.str("name"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 1); Text(SpotMath.six(c.optDouble("lat")) + ", " + SpotMath.six(c.optDouble("lng")), fontSize = 13.sp, color = Brand.Muted) }
                        Icon(Icons.Outlined.Map, "Open on the map", tint = Brand.Primary) } }
            }
            Text("Your position stays on this phone. We receive it only when you save it.", fontSize = 13.sp, color = Brand.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp))
        }
    }
}

fun openSpot(c: Context, lat: Double, lng: Double, name: String = "My exact location") {
    val q = SpotMath.six(lat) + "," + SpotMath.six(lng)
    try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:$q?q=$q(" + Uri.encode(name) + ")")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (e: ActivityNotFoundException) { openInBrowser(c, "https://www.google.com/maps?q=$q") }
}

/** The small card over any app: coordinates first, then Copy, Share and Save. */
@Composable
fun SpotQuick(onClose: () -> Unit, demo: Spot? = null, onSave: () -> Unit) {
    val ctx = LocalContext.current; val ask = if (demo == null) rememberSpotAsk() else ({}); val now = rememberNow(demo != null)
    val live by SpotFinder.spot.collectAsState(); val st by SpotFinder.state.collectAsState(); val sats by SpotFinder.sats.collectAsState()
    val s = demo?.copy(at = now) ?: live
    Box(Modifier.fillMaxSize().background(Color(0x73041F1C)).clickable(remember { MutableInteractionSource() }, null) { onClose() }.statusBarsPadding().padding(12.dp), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color.White).clickable(remember { MutableInteractionSource() }, null) { }.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { LsBrand(28.dp, 16.sp); Spacer(Modifier.weight(1f)); Box(Modifier.size(44.dp).clip(CircleShape).clickable { onClose() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Close", tint = Brand.Muted) } }
            SpotReadout(s, if (demo != null) "locked" else st, sats, now, demo != null || reducedMotion(ctx), false, ask)
            if (s != null) Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Act("Copy", Icons.Outlined.ContentCopy, Modifier.weight(1f), main = true) { SpotKeep.copy(ctx, s) }; Act("Share", Icons.Outlined.Share, Modifier.weight(1f)) { SpotKeep.share(ctx, s) }; Act("Save", Icons.Outlined.Save, Modifier.weight(1f)) { onSave() } }
        }
    }
}

@Composable
private fun SpotBenefit(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, text: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(21.dp), tint = Brand.Primary) }
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Brand.Ink)
            Text(text, fontSize = 13.sp, lineHeight = 18.sp, color = Brand.Muted)
        }
    }
}

/** v3.30.28: shown once, on the first visit to the tabs after installing. Framed around the whole benefit so more people
 * keep it on; nothing is asked for until "Turn on location" is tapped, and tapping it goes straight to the phone's prompt. */
@Composable
fun SpotOffer(still: Boolean = false, onOpen: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current; val on = rememberSpotTurnOn { SpotKeep.offerDone(ctx); onDone(); if (hasLocation(ctx)) onOpen() }
    Box(Modifier.fillMaxSize().background(Color(0x73041F1C)).clickable(remember { MutableInteractionSource() }, null) { }, contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(12.dp).navigationBarsPadding().clip(RoundedCornerShape(28.dp)).background(Color.White).verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpotBeacon(still = still || reducedMotion(ctx)) { on() }
            Text("Turn on your exact location", fontFamily = LsHead, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp, lineHeight = 27.sp, color = Brand.Ink, textAlign = TextAlign.Center)
            Text("One tap makes everything about a property\u2019s place easier on Landlordspaces.", fontSize = 14.5.sp, lineHeight = 21.sp, color = Brand.Muted, textAlign = TextAlign.Center)
            Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                SpotBenefit(Icons.Outlined.PinDrop, "Pin your properties to the exact spot", "Drop the map pin on the right roof in seconds, so buyers and tenants can find the place.")
                SpotBenefit(Icons.Outlined.Search, "Find homes right around you", "See what is for rent or sale near where you are standing.")
                SpotBenefit(Icons.Outlined.NotificationsActive, "Your coordinates, one swipe away", "Copy or share your live position for inspections and directions, with or without network.")
            }
            Act("Turn on location", Icons.Outlined.LocationOn, Modifier.fillMaxWidth().heightIn(min = 52.dp), main = true) { on() }
            Box(Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(23.dp)).clickable { SpotKeep.offerDone(ctx); onDone() }, contentAlignment = Alignment.Center) { Text("Not now", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Muted) }
            Text("Your phone asks once. Your position stays on this phone, and you can turn this off any time.", fontSize = 12.sp, lineHeight = 16.sp, color = Brand.Muted, textAlign = TextAlign.Center)
        }
    }
}
