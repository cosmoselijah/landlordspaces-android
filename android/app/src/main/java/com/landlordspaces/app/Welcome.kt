package com.landlordspaces.app

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** v3.30.30: how the app opens, every time. Black with the house alone (the same picture as the system splash), then a short silent film fades in full
 *  screen and plays over and over: homes, a garden at dusk, an agent at work. Only the buttons stand on it. The film is a file inside the app, so it needs no internet. */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onSignIn: () -> Unit, onCreate: () -> Unit = onSignIn, still: Boolean = false, member: Boolean = false, name: String = "") {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current
    // v3.30.31: nothing but the film: the clock, the battery and the phone's own buttons are hidden here (a swipe from the edge shows them for a moment) and come back on the next page.
    DisposableEffect(Unit) {
        val bars = (ctx as? android.app.Activity)?.window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    val calm = still || remember { reducedMotion(ctx) }
    var ready by remember { mutableStateOf(calm) }
    val logo by animateFloatAsState(if (ready) 0f else 1f, tween(260), label = "logo")
    val act by animateFloatAsState(if (ready) 1f else 0f, tween(500), label = "actions")
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (calm) Image(painterResource(R.drawable.welcome_still), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else LoopFilm(R.raw.opening, Modifier.fillMaxSize()) { ready = true }
        if (logo > 0f) Image(painterResource(R.drawable.ls_splash), "Landlordspaces", Modifier.align(Alignment.Center).size(288.dp).alpha(logo))
        if (ready) Column(Modifier.align(Alignment.BottomCenter).alpha(act).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 24.dp).padding(bottom = 26.dp).widthIn(max = 460.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val sh = RoundedCornerShape(14.dp)
            @Composable fun action(label: String, solid: Boolean, go: () -> Unit) = Box(
                Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(sh).background(if (solid) Color.White else Color(0x33000000)).border(1.dp, if (solid) Color.White else Color(0xB3FFFFFF), sh).clickable(role = Role.Button) { go() },
                contentAlignment = Alignment.Center,
            ) { Text(label, color = if (solid) Color(0xFF10201D) else Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
            if (member) action(if (name.isEmpty()) "Continue" else "Continue as $name", true, onStart)
            else {
                action("Sign in", true, onSignIn)
                action("Create new account", false, onCreate)
                Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(sh).clickable(role = Role.Button) { onStart() }, contentAlignment = Alignment.Center) { Text("Browse homes without an account", color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
            }
        }
    }
}

/** A silent clip from the app's own files, filling the space (cropped, never stretched) and starting again when it ends. It stops with the app. */
@Composable
private fun LoopFilm(raw: Int, modifier: Modifier, onShown: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val held = remember { arrayOfNulls<MediaPlayer>(1) }
    var shown by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "film")
    LaunchedEffect(shown, failed) { if (shown || failed) onShown() else { kotlinx.coroutines.delay(3000); failed = true } } // a phone that cannot start the film in 3 seconds gets the picture
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> runCatching { if (e == Lifecycle.Event.ON_PAUSE) held[0]?.pause() else if (e == Lifecycle.Event.ON_RESUME && shown) held[0]?.start() } }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o); runCatching { held[0]?.release() }; held[0] = null }
    }
    if (failed) { Image(painterResource(R.drawable.welcome_still), null, modifier, contentScale = ContentScale.Crop); return }
    AndroidView(modifier = modifier.alpha(a), factory = { c ->
        TextureView(c).apply {
            fun fit(w: Int, h: Int, vw: Int, vh: Int) { if (w == 0 || h == 0 || vw == 0 || vh == 0) return; val k = maxOf(w / vw.toFloat(), h / vh.toFloat()); setTransform(Matrix().apply { setScale(vw * k / w, vh * k / h, w / 2f, h / 2f) }) }
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    try {
                        val mp = MediaPlayer(); held[0] = mp
                        mp.setSurface(Surface(st)); mp.setDataSource(c, Uri.parse("android.resource://" + c.packageName + "/" + raw)); mp.setVolume(0f, 0f); mp.isLooping = true
                        mp.setOnPreparedListener { fit(width, height, it.videoWidth, it.videoHeight); it.start() }
                        mp.setOnErrorListener { _, _, _ -> failed = true; true }
                        mp.prepareAsync()
                    } catch (e: Exception) { failed = true }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { held[0]?.let { runCatching { fit(w, h, it.videoWidth, it.videoHeight) } } }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) { shown = true } // the first picture is on the screen
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { runCatching { held[0]?.release() }; held[0] = null; return true }
            }
        }
    })
}
