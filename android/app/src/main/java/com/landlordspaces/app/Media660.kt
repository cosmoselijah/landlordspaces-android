package com.landlordspaces.app

// v3.30.22 (website phase 660): property videos play by themselves (silent) and pictures slide by themselves.
// On lists only the card nearest the middle of the screen moves, so scrolling stays light. Nothing moves when the phone's animations are off,
// and videos wait for a tap when Data Saver is on.

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.Settings
import android.view.Surface
import android.view.TextureView
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/** False when the person switched animations off on the phone. */
internal fun mayMove(c: Context): Boolean = try { Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f } catch (e: Exception) { true }
private fun dataSaver(c: Context): Boolean = try { (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED } catch (e: Exception) { false }
internal fun nextIndex(i: Int, n: Int): Int = if (n < 1) 0 else (i + 1) % n

@Composable
internal fun onScreen(): Boolean {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current; var on by remember { mutableStateOf(true) }
    DisposableEffect(owner) { val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) on = false else if (e == Lifecycle.Event.ON_RESUME) on = true }; owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) } }
    return on
}

/** A property video from the website. The picture behind it stays until the first frame is ready, and comes back if the video cannot play. */
@Composable
internal fun NetFilm(url: String, playing: Boolean, sound: Boolean, loop: Boolean, modifier: Modifier = Modifier, fit: Boolean = false, onEnd: () -> Unit = {}, onFail: () -> Unit = {}, startMs: Int = 0, hold: (MediaPlayer) -> Unit = {}) {
    val held = remember(url) { arrayOfNulls<MediaPlayer>(1) }; var ready by remember(url) { mutableStateOf(false) }; var bad by remember(url) { mutableStateOf(false) }
    val go by rememberUpdatedState(playing); val loud by rememberUpdatedState(sound); val ended by rememberUpdatedState(onEnd); val failed by rememberUpdatedState(onFail); val from by rememberUpdatedState(startMs); val given by rememberUpdatedState(hold)
    val a by animateFloatAsState(if (ready) 1f else 0f, tween(400), label = "film660")
    LaunchedEffect(playing, sound, ready) { if (ready) runCatching { held[0]?.let { p -> val v = if (sound) 1f else 0f; p.setVolume(v, v); if (playing) p.start() else if (p.isPlaying) p.pause() } } }
    DisposableEffect(url) { onDispose { runCatching { held[0]?.release() }; held[0] = null } }
    if (bad || androidx.compose.ui.platform.LocalInspectionMode.current) return // previews and screenshot tests have no video surface
    key(url) {
        AndroidView(modifier = modifier.alpha(a), factory = { c ->
            TextureView(c).apply {
                isOpaque = false
                fun size(w: Int, h: Int, vw: Int, vh: Int) { if (w == 0 || h == 0 || vw == 0 || vh == 0) return; val x = w / vw.toFloat(); val y = h / vh.toFloat(); val k = if (fit) minOf(x, y) else maxOf(x, y); setTransform(Matrix().apply { setScale(vw * k / w, vh * k / h, w / 2f, h / 2f) }) }
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                        try {
                            val mp = MediaPlayer(); held[0] = mp; mp.setSurface(Surface(st)); mp.setDataSource(c, Uri.parse(url)); mp.setVolume(0f, 0f); mp.isLooping = loop
                            mp.setOnPreparedListener { size(width, height, it.videoWidth, it.videoHeight); val v = if (loud) 1f else 0f; it.setVolume(v, v); if (from > 0) it.seekTo(from); if (go) it.start(); ready = true; given(it) }
                            mp.setOnVideoSizeChangedListener { _, vw, vh -> size(width, height, vw, vh) }
                            mp.setOnCompletionListener { ended() }
                            mp.setOnErrorListener { _, _, _ -> bad = true; failed(); true }
                            mp.prepareAsync()
                        } catch (e: Exception) { bad = true; failed() }
                    }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) { held[0]?.let { runCatching { size(w, h, it.videoWidth, it.videoHeight) } } }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { runCatching { held[0]?.release() }; held[0] = null; ready = false; return true }
                }
            }
        })
    }
}

/** Which card moves: the one nearest the middle of the screen that is mostly visible. */
internal object Stage660 {
    private val at = HashMap<Any, Float>(); var active by mutableStateOf<Any?>(null); private set
    fun put(k: Any, far: Float?) { if (far == null) at.remove(k) else at[k] = far; val best = at.minByOrNull { it.value }?.key; if (best !== active) active = best }
}

/** The picture of a property card. It slides through the photos, or plays the video, while its card is the one in the middle. */
@Composable
internal fun CardMedia(l: Listing, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val me = remember { Any() }; val moves = remember { mayMove(ctx) }; val film = remember(l.id) { l.video.isNotEmpty() && !dataSaver(ctx) }
    val pics = remember(l.id, l.cover) { (listOf(l.cover) + l.pics).filter { it.isNotEmpty() } }; var i by remember(l.id) { mutableIntStateOf(0) }; var broken by remember(l.id) { mutableStateOf(false) }
    val watch = moves && (film || pics.size > 1); val seen = onScreen(); val on = watch && seen && Stage660.active === me
    DisposableEffect(me) { onDispose { Stage660.put(me, null) } }
    var start by remember(l.id) { mutableStateOf(false) }
    LaunchedEffect(on, broken) { start = false; if (on) { delay(700); if (film && !broken) start = true else if (pics.size > 1) while (true) { delay(2600); i = nextIndex(i, pics.size) } } }
    val screen = ctx.resources.displayMetrics
    Box(modifier.then(if (!watch) Modifier else Modifier.onGloballyPositioned { c ->
        val b = c.boundsInWindow(); val whole = c.size.width.toFloat() * c.size.height
        Stage660.put(me, if (whole <= 0f || b.width * b.height < whole * 0.6f) null else { val dx = b.center.x - screen.widthPixels / 2f; val dy = b.center.y - screen.heightPixels / 2f; dx * dx + dy * dy })
    })) {
        if (pics.size > 1 && moves) Crossfade(i.coerceIn(0, pics.size - 1), Modifier.fillMaxSize(), tween(600), label = "card660") { k -> AsyncImage(pics[k], l.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        else AsyncImage(l.cover, l.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (start && film && !broken) NetFilm(l.video, true, sound = false, loop = true, modifier = Modifier.fillMaxSize(), onFail = { broken = true })
    }
}

class Shot660(val url: String, val video: Boolean, val poster: String = "")
/** Videos first, then the photos. */
internal fun shotsOf(x: Detail): List<Shot660> = x.videos.map { Shot660(it.first, true, it.second.ifEmpty { x.base.cover }) } + x.photos.ifEmpty { listOf(x.base.cover) }.map { Shot660(it, false) }

/** The large picture on the property page. */
@Composable
internal fun BoxScope.MovingGallery(shots: List<Shot660>, pager: PagerState, title: String, open: (Int) -> Unit) {
    val ctx = LocalContext.current; val seen = onScreen(); val dragged by pager.interactionSource.collectIsDraggedAsState(); val hasFilm = shots.any { it.video }
    var auto by remember { mutableStateOf(mayMove(ctx) && !(shots.firstOrNull()?.video == true && dataSaver(ctx))) }; var sound by remember { mutableStateOf(false) }; var ends by remember { mutableIntStateOf(0) }
    val now = pager.settledPage; val film = shots.getOrNull(now)?.video == true
    LaunchedEffect(now, auto, seen, dragged, shots.size) { if (auto && seen && !dragged && !film && shots.size > 1) { delay(4500); pager.animateScrollToPage(nextIndex(now, shots.size), animationSpec = tween(700)) } }
    LaunchedEffect(ends) { if (ends > 0 && shots.size > 1) pager.animateScrollToPage(nextIndex(pager.settledPage, shots.size), animationSpec = tween(700)) }
    HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
        val s = shots[i]
        Box(Modifier.fillMaxSize().background(Glass.E2).clickable { open(i) }) {
            AsyncImage(if (s.video) s.poster else s.url, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (s.video && i == now) NetFilm(s.url, auto && seen, sound, loop = shots.size == 1, modifier = Modifier.fillMaxSize(), onEnd = { ends++ }, onFail = { ends++ })
        }
    }
    Row(Modifier.align(Alignment.BottomEnd).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (film) Round660(if (sound) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff, if (sound) "Turn sound off" else "Turn sound on") { sound = !sound }
        if (shots.size > 1 || hasFilm) Round660(if (auto) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (auto) "Pause" else "Play") { auto = !auto }
        Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp)) { Text("${pager.currentPage + 1} / ${shots.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}
@Composable private fun Round660(icon: ImageVector, label: String, tap: () -> Unit) = Box(Modifier.size(40.dp).clip(CircleShape).background(Color(0x99041F1C)).border(1.dp, Color(0x66FFFFFF), CircleShape).clickable(role = Role.Button, onClickLabel = label) { tap() }, contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(20.dp), tint = Color.White) }

/** A video in the full-screen gallery: with sound, tap to pause. */
@Composable
internal fun FilmPage(url: String, current: Boolean) {
    var play by remember(url) { mutableStateOf(true) }; var bad by remember(url) { mutableStateOf(false) }; val seen = onScreen()
    Box(Modifier.fillMaxSize().clickable(onClickLabel = if (play) "Pause" else "Play") { play = !play }, contentAlignment = Alignment.Center) {
        if (current) NetFilm(url, play && seen, true, loop = true, modifier = Modifier.fillMaxSize(), fit = true, onFail = { bad = true })
        if (bad) Text("This video could not play. Check your connection and try again.", color = Color.White, fontSize = 14.sp, modifier = Modifier.padding(32.dp))
        else if (!play) Icon(Icons.Outlined.PlayArrow, null, Modifier.size(64.dp).clip(CircleShape).background(Color(0x99000000)).padding(12.dp), tint = Color.White)
    }
}
