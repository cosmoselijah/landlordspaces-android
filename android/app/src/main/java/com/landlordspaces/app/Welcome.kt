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
import androidx.compose.ui.graphics.Brush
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver

/** The Christmas scene is shown from 1 December to 10 January; the rest of the year the same page stands on a photo. */
internal fun festive(c: java.util.Calendar = java.util.Calendar.getInstance()): Boolean { val m = c.get(java.util.Calendar.MONTH); return m == 11 || (m == 0 && c.get(java.util.Calendar.DAY_OF_MONTH) <= 10) }

/** v3.30.15: the first page. v3.30.17: shown every time the app is opened; members get one Continue button. A short silent scene plays full screen, over and over: a home is built, its windows
 *  light up and a tree grows beside it. It is a file inside the app, so it needs no internet. */
@Composable
fun WelcomeScreen(onStart: () -> Unit, onSignIn: () -> Unit, still: Boolean = false, season: Boolean = festive(), member: Boolean = false, name: String = "") {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current
    val calm = still || remember { reducedMotion(ctx) }
    Box(Modifier.fillMaxSize().background(Color(0xFF052B27))) {
        if (!season) {
            Image(painterResource(R.drawable.hero_building), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xB3042320), Color(0x33042320), Color(0xE6042320)))))
        } else if (calm) Image(painterResource(R.drawable.welcome_still), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else LoopFilm(R.raw.welcome, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(26.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { LsLogo(44.dp, true); LsWordmark(27.sp, Color.White) }
            if (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp >= 720) Text("Find, rent, buy and manage homes", color = Color(0xFFCDEDE6), fontSize = 14.5.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            Column(Modifier.widthIn(max = 460.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val sh = RoundedCornerShape(14.dp)
                Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(sh).background(Brush.horizontalGradient(listOf(Color(0xFF0F766E), Color(0xFF14937F)))).border(1.dp, Color(0x80F5C74A), sh).clickable(role = Role.Button) { onStart() }, contentAlignment = Alignment.Center) { Text(if (member) "Continue" else "Get started", color = Color.White, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
                if (!member) Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(sh).background(Color.White).clickable(role = Role.Button) { onSignIn() }, contentAlignment = Alignment.Center) { Text("Sign in", color = Brand.PrimaryDark, fontSize = 16.5.sp, fontWeight = FontWeight.Bold) }
            }
            Text(if (!member) "No account is needed to look around" else if (name.isEmpty()) "Welcome back" else "Welcome back, $name", color = Color(0xFFB9DCD6), fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp, bottom = 14.dp))
        }
    }
}

/** A silent clip from the app's own files, filling the space (cropped, never stretched) and starting again when it ends. It stops with the app. */
@Composable
private fun LoopFilm(raw: Int, modifier: Modifier) {
    val owner = LocalLifecycleOwner.current
    val held = remember { arrayOfNulls<MediaPlayer>(1) }
    var shown by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(400), label = "film")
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
                        mp.setOnPreparedListener { fit(width, height, it.videoWidth, it.videoHeight); it.start(); shown = true }
                        mp.setOnErrorListener { _, _, _ -> failed = true; true }
                        mp.prepareAsync()
                    } catch (e: Exception) { failed = true }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { held[0]?.let { runCatching { fit(w, h, it.videoWidth, it.videoHeight) } } }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { runCatching { held[0]?.release() }; held[0] = null; return true }
            }
        }
    })
}
