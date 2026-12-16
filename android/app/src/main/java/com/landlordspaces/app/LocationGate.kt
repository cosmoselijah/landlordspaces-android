package com.landlordspaces.app

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** v3.13.0: the app needs the phone's location. Until it is allowed and switched on, this screen is all a signed-in member sees. */
object LocGate {
    fun ok(c: android.content.Context) = LocationSync.granted(c) && LocationSync.servicesOn(c)
}

@Composable
fun LocationGate(session: Session, onSignOut: () -> Unit, onReady: () -> Unit) {
    val ctx = LocalContext.current
    val act = ctx as? Activity
    val scope = rememberCoroutineScope()
    var tries by remember { mutableIntStateOf(ctx.getSharedPreferences("ls_gate", 0).getInt("tries", 0)) }
    var note by remember { mutableStateOf("") }
    var confirmOut by remember { mutableStateOf(false) }
    fun recheck() { if (LocGate.ok(ctx)) { scope.launch { LocationContext.onForeground(ctx, session, force = true) }; onReady() } }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { recheck(); if (!LocGate.ok(ctx)) note = "Location is still off. Tap Allow location to turn it on." }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { recheck() }
    fun switchOn() = scope.launch {
        val r = LocationContext.turnOnRequest(ctx)
        if (r != null) turnOn.launch(r) else settings.launch(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        tries++; ctx.getSharedPreferences("ls_gate", 0).edit().putInt("tries", tries).apply()
        if (r.values.any { it }) { if (!LocationSync.servicesOn(ctx)) switchOn() else recheck() }
        else note = "Location was not allowed. Landlordspaces needs it to show homes, services and prices where you are."
    }
    fun allow() {
        when {
            !LocationSync.granted(ctx) -> {
                // After two refusals Android stops showing its box; the app's settings page is then the only way to allow it.
                val blocked = tries >= 2 && act != null && !androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.ACCESS_FINE_LOCATION)
                if (blocked) { note = "Open Permissions → Location → Allow while using the app."; settings.launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))) }
                else ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            !LocationSync.servicesOn(ctx) -> switchOn()
            else -> recheck()
        }
    }
    // Ask straight away when the screen opens, and look again whenever the member comes back from Settings.
    LaunchedEffect(Unit) { allow() }
    LaunchedEffect(Unit) { while (true) { delay(1500); if (LocGate.ok(ctx)) { recheck(); break } } }

    StatusBar(darkBackground = false)
    val pulse = rememberInfiniteTransition(label = "gate")
    val w by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "w")
    Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding().padding(24.dp)) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LsLogo(64.dp)
            Spacer(Modifier.height(18.dp))
            Box(Modifier.size(150.dp), contentAlignment = Alignment.Center) {
                listOf(w, (w + 0.33f) % 1f, (w + 0.66f) % 1f).forEach { p ->
                    Box(Modifier.size(150.dp).graphicsLayer { scaleX = 0.3f + p * 0.7f; scaleY = 0.3f + p * 0.7f; alpha = (1f - p) * 0.45f }.clip(CircleShape).background(Brand.Primary))
                }
                Box(Modifier.size(62.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(Icons.Filled.LocationOn, null, Modifier.size(34.dp), tint = Color.White) }
            }
            Text("Turn on your location", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink, textAlign = TextAlign.Center)
            Text("Landlordspaces finds homes, prices, agents and services around you automatically. Allow location to continue. It is used only while the app is open, never in the background.",
                fontSize = 14.5.sp, color = Glass.Text2, textAlign = TextAlign.Center, lineHeight = 21.sp)
            if (note.isNotEmpty()) Text(note, fontSize = 13.5.sp, color = Color(0xFFB45309), textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            PrimaryButton("Allow location", { allow() }, Modifier.fillMaxWidth(), icon = Icons.Filled.LocationOn)
            TextButton({ confirmOut = true }, Modifier.fillMaxWidth()) { Text("Sign out", color = Glass.Text2, fontWeight = FontWeight.SemiBold) }
        }
    }
    if (confirmOut) AlertDialog(onDismissRequest = { confirmOut = false },
        title = { Text("Sign out?") }, text = { Text("Landlordspaces can't be used without location. You can sign in again any time and allow it then.") },
        confirmButton = { TextButton({ confirmOut = false; onSignOut() }) { Text("Sign out") } },
        dismissButton = { TextButton({ confirmOut = false; allow() }) { Text("Allow location") } })
}
