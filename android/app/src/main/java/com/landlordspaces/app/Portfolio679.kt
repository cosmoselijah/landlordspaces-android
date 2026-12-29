package com.landlordspaces.app

// v3.31.0 (website phase 679): professional portfolios as the app's own screens. The website decides everything: which portfolios are public,
// the labels (only a client or our team can change them), the figures and who may answer. The app shows it and sends taps back to the same
// addresses the website uses. A quotation is an ordinary Landlordspaces request, paid through escrow.

import android.content.Context
import android.media.MediaPlayer
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

data class PortfoliosRoute(val saved: Boolean = false, val cat: String = "", val place: String = "") : Screen
data class PortfolioRoute(val slug: String, val spot: Int = 0) : Screen
data class PfProjectRoute(val slug: String, val project: String) : Screen
data class PfConfirmRoute(val token: String) : Screen
data object MyPortfolioRoute : Screen
data object PfProfileRoute : Screen
data class PfEditRoute(val id: Int) : Screen
data object PfReviewsRoute : Screen
data object PfThreadsRoute : Screen
data class PfChatRoute(val id: Int) : Screen

/** The app's screen for a portfolio address (a link, a notification, a menu), or null. */
fun native679(url: String): Screen? {
    val p = url.substringBefore("#").let { if (it.startsWith(SITE)) it.removePrefix(SITE) else it }
    val s = p.substringBefore("?").trim('/').split("/").filter { it.isNotEmpty() }
    fun q(k: String) = Regex("[?&]$k=([^&]*)").find(p)?.groupValues?.get(1)?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault("") } ?: ""
    return when {
        s.isEmpty() -> null
        s[0] == "portfolios" -> if (s.size == 1) PortfoliosRoute(false, q("cat"), q("place")) else if (s[1] == "saved") PortfoliosRoute(true) else null
        s[0] == "portfolio" -> when {
            s.size == 1 -> PortfoliosRoute()
            s[1] == "confirm" -> s.getOrNull(2)?.takeIf { Regex("^[a-f0-9]{48}$").matches(it) }?.let { PfConfirmRoute(it) }
            s.size == 2 -> PortfolioRoute(s[1], q("spot").toIntOrNull() ?: 0)
            else -> PfProjectRoute(s[1], s[2])
        }
        s[0] == "account" && s.getOrNull(1) == "portfolio" -> when (s.getOrNull(2)) {
            null -> MyPortfolioRoute
            "profile" -> PfProfileRoute
            "reviews" -> PfReviewsRoute
            "messages" -> s.getOrNull(3)?.toIntOrNull()?.let { PfChatRoute(it) } ?: PfThreadsRoute
            "projects" -> PfEditRoute(s.getOrNull(3)?.toIntOrNull() ?: 0)
            else -> MyPortfolioRoute
        }
        else -> null
    }
}

/** All portfolio screens, from the shell. */
@Composable
internal fun PortfolioScreens(repo: Repo, s: Screen, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    when (s) {
        is PortfoliosRoute -> PortfoliosScreen(repo, s, onBack)
        is PortfolioRoute -> PortfolioScreen(repo, s, onBack, openWeb)
        is PfProjectRoute -> PfProjectScreen(repo, s, onBack, openWeb)
        is PfConfirmRoute -> PfConfirmScreen(repo, s.token, onBack)
        MyPortfolioRoute -> MyPortfolioScreen(repo, onBack)
        PfProfileRoute -> PfProfileScreen(repo, onBack)
        is PfEditRoute -> PfEditScreen(repo, s.id, onBack)
        PfReviewsRoute -> PfReviewsScreen(repo, onBack)
        PfThreadsRoute -> PfThreadsScreen(repo, onBack)
        is PfChatRoute -> PfChatScreen(repo, s.id, onBack)
        else -> {}
    }
}

// ===================================================================== small parts
internal fun pfDate(d: String, day: Boolean = false): String = if (d.length < 10) "" else runCatching { SimpleDateFormat(if (day) "d MMMM yyyy" else "MMMM yyyy", Locale.UK).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(d.take(10))!!) }.getOrDefault(d)
internal fun many(n: Int, one: String, more: String) = "$n " + if (n == 1) one else more
/** False (and the sign-in screen) when nobody is signed in. */
internal fun signedInOrAsk(repo: Repo): Boolean { if (repo.session.signedIn()) return true; Guest.ask?.invoke(); return false }

@Composable
internal fun PfStars(n: Int, size: Dp = 16.dp) = Row(Modifier.semantics { contentDescription = "$n out of 5" }) { (1..5).forEach { i -> Icon(Icons.Filled.Star, null, Modifier.size(size), tint = if (i <= n) Brand.Gold else Brand.Line) } }

/** Who stands behind a project. A professional can never set the last two. Tap to read what it means. */
@Composable
internal fun PfLabel(l: JSONObject?, tap: Boolean = true) {
    if (l == null) return
    var why by remember { mutableStateOf(false) }
    val (bg, fg) = when (l.str("key")) { "platform" -> Brand.Primary to Color.White; "client" -> Brand.SuccessSoft to Brand.Success; else -> Color(0xFFEEF2F6) to Brand.Muted }
    Row(Modifier.clip(RoundedCornerShape(99.dp)).background(bg).then(if (tap) Modifier.clickable(role = Role.Button) { why = true } else Modifier).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        if (l.str("key") != "uploaded") Icon(if (l.str("key") == "platform") Icons.Filled.Verified else Icons.Outlined.CheckCircle, null, Modifier.size(14.dp), tint = fg)
        Text(l.str("text"), color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
    if (why) GlassAction(l.str("text"), l.str("why") + " The professional cannot set this label.", "Close", { why = false }, { why = false }, icon = Icons.Outlined.CheckCircle, cancel = "")
}

@Composable
internal fun PfKick(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.width(22.dp).height(3.dp).background(Brand.Gold)); Text(text, color = Brand.PrimaryDark, fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
internal fun PfTitle(text: String, modifier: Modifier = Modifier) = Text(text, color = Brand.Ink, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.3).sp, modifier = modifier.semantics { heading() })

@Composable
internal fun PfFact(icon: ImageVector, text: String, tint: Color = Brand.Muted, dark: Boolean = false) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Icon(icon, null, Modifier.size(15.dp), tint = tint); Text(text, color = if (dark) Color.White else Brand.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun PfField(label: String, value: String, onChange: (String) -> Unit, max: Int, lines: Int = 1, hint: String = "", kind: KeyboardType = KeyboardType.Text, place: String = "") =
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(label, color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        OutlinedTextField(value, { onChange(it.take(max)) }, Modifier.fillMaxWidth().semantics { contentDescription = label }, singleLine = lines == 1, minLines = lines, shape = RoundedCornerShape(12.dp), placeholder = if (place.isEmpty()) null else ({ Text(place, color = Brand.Muted) }),
            keyboardOptions = KeyboardOptions(keyboardType = kind), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Primary, unfocusedBorderColor = Brand.Line, focusedContainerColor = Color.White, unfocusedContainerColor = Color.White))
        if (hint.isNotEmpty()) Text(hint, color = Brand.Muted, fontSize = 12.sp, lineHeight = 16.sp)
    }

@Composable
internal fun PfTick(text: String, on: Boolean, sub: String = "", onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.Checkbox) { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
    Checkbox(on, { onChange(it) }, colors = CheckboxDefaults.colors(checkedColor = Brand.Primary))
    Column(Modifier.weight(1f).padding(vertical = 6.dp)) { Text(text, color = Brand.Ink, fontSize = 14.sp); if (sub.isNotEmpty()) Text(sub, color = Brand.Muted, fontSize = 12.sp, lineHeight = 16.sp) }
}

@Composable
internal fun PfChip(text: String, on: Boolean, icon: ImageVector? = null, onClick: () -> Unit) = Row(Modifier.heightIn(min = 40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) Brand.Primary else Color.White).border(1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(20.dp)).clickable(role = Role.Button) { onClick() }.padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { if (icon != null) Icon(icon, null, Modifier.size(15.dp), tint = if (on) Color.White else Brand.Primary); Text(text, color = if (on) Color.White else Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PfSheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().navigationBarsPadding().padding(horizontal = 18.dp).padding(bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = Brand.Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() }); content()
        }
    }

private fun count(repo: Repo, id: Int, project: Int, kind: String) = Thread { try { Api.request("POST", "/portfolios/$id/count", JSONObject().put("kind", kind).put("project", project), repo.session.access) } catch (e: Exception) { /* only a count */ } }.start()

// ===================================================================== before and after
/** Two photos on top of each other with a line to drag. Screen readers can move it too. */
@Composable
internal fun BeforeAfter(pair: JSONObject, modifier: Modifier = Modifier, start: Float = 0.5f) {
    val b = pair.optJSONObject("before") ?: return; val a = pair.optJSONObject("after") ?: return
    var at by rememberSaveable(a.optInt("id")) { mutableFloatStateOf(start) }; var w by remember { mutableIntStateOf(0) }
    val ratio = if (a.optInt("w") > 0 && a.optInt("h") > 0) (a.optInt("w").toFloat() / a.optInt("h")).coerceIn(0.8f, 1.8f) else 1.4f
    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).onSizeChanged { w = it.width }
        .pointerInput(Unit) { detectTapGestures { at = (it.x / size.width).coerceIn(0.02f, 0.98f) } }
        .pointerInput(Unit) { detectHorizontalDragGestures { c, dx -> c.consume(); at = (at + dx / size.width).coerceIn(0.02f, 0.98f) } }
        .semantics { contentDescription = "Before and after. Slide to compare."; progressBarRangeInfo = ProgressBarRangeInfo(at, 0f..1f); setProgress { v -> at = v.coerceIn(0.02f, 0.98f); true } }) {
        AsyncImage(img(a.str("lg")), a.str("caption").ifEmpty { "After" }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        AsyncImage(img(b.str("lg")), b.str("caption").ifEmpty { "Before" }, Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * at) { this@drawWithContent.drawContent() } }, contentScale = ContentScale.Crop)
        Text("Before", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xA6000000)).padding(horizontal = 9.dp, vertical = 4.dp))
        Text("After", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Primary).padding(horizontal = 9.dp, vertical = 4.dp))
        Box(Modifier.offset { IntOffset((w * at).roundToInt() - 22.dp.roundToPx(), 0) }.width(44.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(Color.White))
            Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(24.dp), tint = Brand.Primary) }
        }
    }
}

// ===================================================================== video
private fun pickHeight(c: Context, hs: List<Int>): Int {
    if (hs.isEmpty()) return 0
    val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager; val n = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
    val kb = n?.linkDownstreamBandwidthKbps ?: 0; val free = n?.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true
    val top = when { kb in 1..1500 -> 360; free && kb >= 8000 -> 1080; else -> 720 }
    return hs.filter { it <= top }.maxOrNull() ?: hs.min()
}
private fun clock(s: Int) = (s / 60).toString() + ":" + (s % 60).toString().padStart(2, '0')

/** A project video: a quiet moving preview, then the film with sound. It starts in the size the connection can carry, goes one size down when it
 *  keeps stopping, and the person can choose a size. */
@Composable
internal fun PfFilm(v: JSONObject, modifier: Modifier = Modifier, onPlay: () -> Unit = {}) {
    val ctx = LocalContext.current; val seen = onScreen()
    var on by remember(v.optInt("id")) { mutableStateOf(false) }; var full by remember { mutableStateOf(false) }; var at by remember(v.optInt("id")) { mutableIntStateOf(0) }
    val ratio = if (v.optInt("w") > 0 && v.optInt("h") > 0) (v.optInt("w").toFloat() / v.optInt("h")).coerceIn(0.75f, 1.9f) else 1.7778f
    Box(modifier.fillMaxWidth().aspectRatio(ratio).clip(RoundedCornerShape(16.dp)).background(Color(0xFF0B1F1D))) {
        AsyncImage(img(v.str("poster")), v.str("caption").ifEmpty { "Project video" }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (!on) {
            if (v.str("preview").isNotEmpty() && remember { mayMove(ctx) && pickHeight(ctx, listOf(360, 720)) > 360 }) NetFilm(img(v.str("preview")), seen, sound = false, loop = true, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color(0x33000000)).clickable(role = Role.Button, onClickLabel = "Play the video") { on = true; onPlay() }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(68.dp).clip(CircleShape).background(Color(0xE6FFFFFF)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.PlayArrow, "Play", Modifier.size(38.dp), tint = Brand.Primary) }
            }
            if (v.optDouble("seconds", 0.0) > 0) Text(clock(v.optDouble("seconds").roundToInt()), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xA6000000)).padding(horizontal = 8.dp, vertical = 3.dp))
        } else if (!full) PfPlayer(v, at, false, { at = it }) { at = it; full = true }
    }
    if (full) Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) { PfPlayer(v, at, true, { at = it }) { at = it; full = false } }
    }
}

@Composable
private fun BoxScope.PfPlayer(v: JSONObject, startAt: Int, full: Boolean, onAt: (Int) -> Unit, onSwitch: (Int) -> Unit) {
    val ctx = LocalContext.current; val seen = onScreen(); val files = remember(v) { v.optJSONArray("files").objects().sortedBy { it.optInt("h") } }; val hs = files.map { it.optInt("h") }
    var h by remember { mutableIntStateOf(pickHeight(ctx, hs)) }; var auto by remember { mutableStateOf(true) }; var play by remember { mutableStateOf(true) }; var sound by remember { mutableStateOf(true) }; var bad by remember { mutableStateOf(false) }
    var pos by remember { mutableIntStateOf(startAt) }; var from by remember { mutableIntStateOf(startAt) }; var len by remember { mutableIntStateOf((v.optDouble("seconds", 0.0) * 1000).roundToInt()) }; var wait by remember { mutableStateOf(true) }; var stalls by remember { mutableIntStateOf(0) }
    var mp by remember { mutableStateOf<MediaPlayer?>(null) }; var show by remember { mutableStateOf(true) }; var menu by remember { mutableStateOf(false) }; var drag by remember { mutableStateOf<Float?>(null) }
    val url = img(files.firstOrNull { it.optInt("h") == h }?.str("url") ?: v.str("url"))
    fun change(to: Int) { if (to != h) { from = pos; mp = null; wait = true; stalls = 0; h = to } }
    LaunchedEffect(mp, play) { while (true) { mp?.let { m -> runCatching { pos = m.currentPosition; if (m.duration > 0) len = m.duration } ; onAt(pos) }; delay(400) } }
    LaunchedEffect(seen) { if (!seen) from = pos } // coming back to the app continues where it was
    LaunchedEffect(show, play, menu) { if (show && play && !menu) { delay(3500); show = false } }
    LaunchedEffect(stalls) { if (auto && stalls >= 2) hs.filter { it < h }.maxOrNull()?.let { change(it) } }
    NetFilm(url, play && seen, sound, loop = false, modifier = Modifier.fillMaxSize(), fit = full, onEnd = { play = false; show = true }, onFail = { bad = true }, startMs = from) { m ->
        mp = m; wait = false
        m.setOnInfoListener { _, what, _ -> if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) { wait = true; stalls++ } else if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END || what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) wait = false; false }
    }
    Box(Modifier.fillMaxSize().clickable(onClickLabel = if (show) "Hide the controls" else "Show the controls") { show = !show }) {
        if (bad) Text("This video could not play. Check your connection and try again.", color = Color.White, fontSize = 14.sp, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        else if (wait) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if ((show || !play) && !bad) {
            if (!wait) Box(Modifier.align(Alignment.Center).size(60.dp).clip(CircleShape).background(Color(0x99000000)).clickable(role = Role.Button) { if (!play && len > 0 && pos >= len - 600) runCatching { mp?.seekTo(0) }; play = !play }, contentAlignment = Alignment.Center) { Icon(if (play) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, if (play) "Pause" else "Play", Modifier.size(32.dp), tint = Color.White) }
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))).then(if (full) Modifier.navigationBarsPadding() else Modifier).padding(horizontal = 10.dp)) {
                if (len > 0) Slider(drag ?: (pos.toFloat() / len).coerceIn(0f, 1f), { drag = it }, Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Position in the video" }, onValueChangeFinished = { drag?.let { d -> pos = (d * len).roundToInt(); runCatching { mp?.seekTo(pos) } }; drag = null },
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Brand.Gold, inactiveTrackColor = Color(0x66FFFFFF)))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(clock(pos / 1000) + " / " + clock(len / 1000), color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    if (hs.size > 1) Box { Text(if (auto) "Auto ${h}p" else "${h}p", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable(role = Role.Button, onClickLabel = "Video quality") { menu = true }.padding(12.dp))
                        DropdownMenu(menu, { menu = false }) { DropdownMenuItem({ Text("Auto") }, { menu = false; auto = true; change(pickHeight(ctx, hs)) }); hs.reversed().forEach { k -> DropdownMenuItem({ Text("${k}p") }, { menu = false; auto = false; change(k) }) } } }
                    Icon(if (sound) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff, if (sound) "Turn sound off" else "Turn sound on", Modifier.clickable(role = Role.Button) { sound = !sound }.padding(12.dp).size(20.dp), tint = Color.White)
                    Icon(if (full) Icons.Outlined.Close else Icons.Outlined.Fullscreen, if (full) "Close full screen" else "Full screen", Modifier.clickable(role = Role.Button) { onSwitch(pos) }.padding(12.dp).size(22.dp), tint = Color.White)
                }
            }
        }
    }
}

// ===================================================================== photo rows
/** Photos keep their own proportions, in rows of changing height led by a large one. */
@Composable
internal fun PfPhotos(list: List<JSONObject>, wide: Boolean, open: (Int) -> Unit) {
    fun r(m: JSONObject) = if (m.optInt("w") > 0 && m.optInt("h") > 0) (m.optInt("w").toFloat() / m.optInt("h")).coerceIn(0.6f, 2.2f) else 1.4f
    val rows = remember(list, wide) {
        val goal = if (wide) floatArrayOf(1.8f, 3.0f, 2.4f) else floatArrayOf(1.1f, 1.9f, 1.3f); val out = ArrayList<List<Int>>(); var row = ArrayList<Int>(); var sum = 0f
        list.indices.forEach { i -> row.add(i); sum += r(list[i]); if (sum >= goal[out.size % 3] - 0.15f || row.size == 3) { out.add(row); row = ArrayList(); sum = 0f } }
        if (row.isNotEmpty()) { if (out.isNotEmpty() && out.last().size == 1 && sum < 0.95f) out[out.size - 1] = out.last() + row else out.add(row) }; out
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { line ->
            val sum = line.map { r(list[it]) }.sum()
            Row(Modifier.fillMaxWidth().aspectRatio(sum.coerceAtLeast(0.8f)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                line.forEach { i -> val m = list[i]
                    Box(Modifier.weight(r(m)).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).clickable(role = Role.Button, onClickLabel = "Open photo") { open(i) }) {
                        AsyncImage(img(if (line.size == 1) m.str("lg") else m.str("md")), m.str("caption").ifEmpty { "Project photo ${i + 1}" }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        if (m.str("caption").isNotEmpty() && line.size == 1) Text(m.str("caption"), color = Color.White, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brand.Scrim).padding(start = 12.dp, end = 12.dp, top = 22.dp, bottom = 10.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun PfTile(x: JSONObject, big: Boolean, modifier: Modifier, onClick: () -> Unit) = Box(modifier.clip(RoundedCornerShape(16.dp)).background(Brand.Deep).clickable(role = Role.Button) { onClick() }) {
    AsyncImage(img(if (big) x.str("cover_lg") else x.str("cover")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xE6041F1C))))
    if (x.optBoolean("has_video")) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(32.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.PlayArrow, "Has a video", Modifier.size(20.dp), tint = Color.White) }
    Column(Modifier.align(Alignment.BottomStart).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        PfLabel(x.optJSONObject("label"), tap = false)
        Text(x.str("title"), color = Color.White, fontSize = if (big) 18.sp else 14.5.sp, lineHeight = if (big) 22.sp else 18.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val sub = listOf(x.str("place"), x.str("completed_on").take(4)).filter { it.isNotEmpty() }.joinToString(" · "); if (sub.isNotEmpty()) Text(sub, color = Color(0xD9FFFFFF), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ===================================================================== finding a professional
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PfCard(repo: Repo, c: JSONObject, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope(); var saved by remember(c) { mutableStateOf(c.optBoolean("saved")) }
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp)).clickable(role = Role.Button) { Nav621.open(PortfolioRoute(c.str("slug"), c.optInt("spot"))) }) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.65f).background(Brand.MintSoft)) {
            if (c.str("cover").isNotEmpty()) AsyncImage(img(c.str("cover")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (c.str("spot_text").isNotEmpty()) Text(c.str("spot_text"), color = if (c.str("spot_kind") == "sponsored") Brand.Ink else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(if (c.str("spot_kind") == "sponsored") Color.White else Brand.Primary).padding(horizontal = 9.dp, vertical = 4.dp))
            Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(CircleShape).background(Color(0xF2FFFFFF)).clickable(role = Role.Button) {
                if (signedInOrAsk(repo)) { saved = !saved; scope.launch { online { repo.session.callSite("POST", "/api/portfolio/${c.optInt("id")}/save", JSONObject()) }.onSuccess { saved = it.optBoolean("saved") }.onFailure { saved = !saved } } }
            }, contentAlignment = Alignment.Center) { Icon(if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (saved) "Remove " + c.str("name") + " from saved" else "Save " + c.str("name"), Modifier.size(21.dp), tint = if (saved) Brand.Danger else Brand.Ink) }
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Avatar(img(c.str("photo")), c.str("name"), 42.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(c.str("name"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); if (c.optBoolean("verified")) Icon(Icons.Filled.Verified, "Verified", Modifier.padding(start = 4.dp).size(16.dp), tint = Brand.Primary) }
                    Text(c.str("tagline"), color = Brand.Muted, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (c.str("note").isNotEmpty()) Text(c.str("note"), color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (c.str("place").isNotEmpty()) PfFact(Icons.Outlined.Place, c.str("place"))
                if (c.optInt("reviews") > 0) PfFact(Icons.Filled.Star, c.optDouble("rating").toString() + " (" + c.optInt("reviews") + ")", Brand.Gold)
                PfFact(Icons.Outlined.WorkOutline, many(c.optInt("projects"), "project", "projects"))
                if (c.optInt("confirmed") > 0) PfFact(Icons.Outlined.CheckCircle, c.optInt("confirmed").toString() + " confirmed", Brand.Success)
            }
        }
    }
}

@Composable
fun PortfoliosScreen(repo: Repo, route: PortfoliosRoute, onBack: () -> Unit, d0: JSONObject? = null) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }; var place by rememberSaveable { mutableStateOf(route.place) }; var cat by rememberSaveable { mutableStateOf(route.cat) }; var sort by rememberSaveable { mutableStateOf("best") }
    var ver by rememberSaveable { mutableStateOf(false) }; var conf by rememberSaveable { mutableStateOf(false) }; var vid by rememberSaveable { mutableStateOf(false) }
    var d by remember { mutableStateOf(d0) }; var rows by remember { mutableStateOf(d0?.optJSONArray("rows").objects()) }; var cats by remember { mutableStateOf(d0?.optJSONArray("cats").objects()) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(d0 == null) }; var page by remember { mutableIntStateOf(1) }; var order by remember { mutableStateOf(false) }
    val any = q.isNotBlank() || place.isNotBlank() || cat.isNotEmpty() || ver || conf || vid
    fun path(n: Int) = if (route.saved) "/portfolios/saved?page=$n" else "/portfolios?page=$n&sort=$sort&q=" + Uri.encode(q.trim()) + "&place=" + Uri.encode(place.trim()) + "&cat=" + Uri.encode(cat) + (if (ver) "&verified=1" else "") + (if (conf) "&confirmed=1" else "") + (if (vid) "&video=1" else "")
    fun load(n: Int = 1) { val want = path(n); scope.launch { busy = true
        online { repo.session.open("GET", want) }.onSuccess { r -> if (want != path(n)) return@onSuccess; error = ""; page = n; if (n == 1) { d = r; rows = r.optJSONArray("rows").objects() } else rows = rows + r.optJSONArray("rows").objects().filter { x -> rows.none { it.optInt("id") == x.optInt("id") } }; r.optJSONArray("cats").objects().let { if (it.isNotEmpty()) cats = it } }.onFailure { if (n == 1) { error = friendly(it); d = null; rows = emptyList() } }
        busy = false } }
    LaunchedEffect(q, place, cat, sort, ver, conf, vid) { if (d0 != null) return@LaunchedEffect; if (d != null) delay(450); load() }
    val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar(if (route.saved) "Saved professionals" else "Professional portfolios", onBack)
        RefreshBox(busy, { load() }) {
            LazyVerticalGrid(GridCells.Adaptive(300.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!route.saved) {
                    item(span = full) { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        PfTitle("See the work before you hire"); Text("Finished projects from property professionals: photos, videos, before and after. Look for Client confirmed and Platform verified.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                        LsField(q, { q = it.take(60) }, "Name, service or project", icon = Icons.Outlined.Search); LsField(place, { place = it.take(60) }, "City or area", icon = Icons.Outlined.Place)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PfChip("All services", cat.isEmpty()) { cat = "" }; cats.forEach { c -> PfChip(c.str("name"), cat == c.str("key")) { cat = if (cat == c.str("key")) "" else c.str("key") } } }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box { val names = listOf("best" to "Best match", "rating" to "Highest rated", "new" to "Newest"); PfChip(names.first { it.first == sort }.second, false, Icons.Outlined.ExpandMore) { order = true }; DropdownMenu(order, { order = false }) { names.forEach { (k, t) -> DropdownMenuItem({ Text(t) }, { order = false; sort = k }) } } }
                            PfChip("Verified", ver, Icons.Filled.Verified) { ver = !ver }; PfChip("Confirmed projects", conf, Icons.Outlined.CheckCircle) { conf = !conf }; PfChip("With videos", vid, Icons.Outlined.PlayArrow) { vid = !vid }
                        }
                    } }
                    d?.optJSONObject("week")?.let { w -> item(span = full) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(20.dp), tint = Brand.Gold); Text("Featured professional of the week", color = Brand.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp) }; PfCard(repo, remember(w) { JSONObject(w.toString()).put("spot_text", "") }) } } }
                    listOf("featured" to "Featured", "sponsored" to "Sponsored").forEach { (k, t) -> val l = d?.optJSONArray(k).objects(); if (l.isNotEmpty()) { item(span = full) { SectionHead(t) }; items(l, key = { k + it.optInt("spot") }) { PfCard(repo, it) } } }
                }
                if (rows.isNotEmpty()) { item(span = full) { SectionHead(many(d?.optInt("total") ?: rows.size, "professional", "professionals")) }; items(rows, key = { it.optInt("id") }) { PfCard(repo, it) } }
                item(span = full) {
                    when {
                        busy && rows.isEmpty() -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
                        error.isNotEmpty() -> StateLine(error, true) { load() }
                        rows.isEmpty() -> Card621 {
                            Text(if (route.saved) "No saved professionals yet" else if (any) "No portfolio matches yet" else "The first portfolios are on their way", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(if (route.saved) "Tap the heart on a portfolio to keep it here." else if (any) "Try another service or a wider area." else "Are you a property professional? Show your finished work here and let clients confirm it.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                            if (route.saved) PrimaryButton("Browse portfolios", { Nav621.open(PortfoliosRoute()) }, Modifier.fillMaxWidth()) else if (any) OutlineButton("Clear the search", { q = ""; place = ""; cat = ""; ver = false; conf = false; vid = false }, Modifier.fillMaxWidth())
                        }
                        page < (d?.optInt("pages") ?: 1) -> OutlineButton(if (busy) "Loading…" else "Show more", { if (!busy) load(page + 1) }, Modifier.fillMaxWidth())
                    }
                }
                if (!route.saved && !busy) item(span = full) { Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brand.Deep).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Your work deserves its own page", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp); Text("Show finished projects, ask your clients to confirm them, and receive quotation requests.", color = Color(0xE0FFFFFF), fontSize = 14.sp, lineHeight = 20.sp); PrimaryButton("Open My Portfolio", { Nav621.open(MyPortfolioRoute) }, Modifier.fillMaxWidth())
                } }
            }
        }
    }
}

// ===================================================================== message, quotation, report
/** The two buttons at the bottom and the boxes they open. [p] is the portfolio part of the answer. */
@Composable
private fun PfHire(repo: Repo, p: JSONObject, project: Int, ask: String, close: () -> Unit, note: (String) -> Unit, openWeb: (String, String) -> Unit) {
    val scope = rememberCoroutineScope(); var busy by remember(ask) { mutableStateOf(false) }; var error by remember(ask) { mutableStateOf("") }; val base = "/api/portfolio/" + p.optInt("id")
    fun send(path: String, b: JSONObject, done: (JSONObject) -> Unit) { if (busy) return; busy = true; error = ""; scope.launch { online { repo.session.callSite("POST", base + path, b.put("project_id", if (project > 0) project else "")) }.onSuccess { close(); done(it) }.onFailure { error = friendly(it) }; busy = false } }
    when (ask) {
        "contact" -> PfSheet("Message " + p.str("name"), close) {
            var t by rememberSaveable { mutableStateOf("") }
            PfField("Your message", t, { t = it }, 2000, 5, "Answers arrive in your account. Keep phone numbers out: paying through Landlordspaces protects you.", place = "What do you need, where, and when?")
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.5.sp)
            PrimaryButton("Send message", { send("/contact", JSONObject().put("body", t.trim())) { r -> native679(r.str("url"))?.let { Nav621.open(it) } } }, Modifier.fillMaxWidth(), enabled = t.trim().length >= 10, loading = busy)
        }
        "quote" -> PfSheet("Request a quotation", close) {
            val cats = p.optJSONArray("quote_cats").objects(); var cat by rememberSaveable { mutableStateOf(cats.firstOrNull()?.str("key") ?: "") }; var t by rememberSaveable { mutableStateOf("") }; var city by rememberSaveable { mutableStateOf(p.str("city")) }; var area by rememberSaveable { mutableStateOf("") }; var money by rememberSaveable { mutableStateOf("") }
            if (cats.size > 1) { Text("Service", color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { cats.forEach { c -> PfChip(c.str("name"), cat == c.str("key")) { cat = c.str("key") } } } }
            PfField("The work", t, { t = it }, 1500, 4, place = "Describe the space and what you want done"); PfField("City", city, { city = it }, 80); PfField("Area (optional)", area, { area = it }, 80); PfField("Budget (optional)", money, { v -> money = v.filter { it.isDigit() } }, 12, kind = KeyboardType.Number)
            Text("You pay nothing now. If you accept the offer, the money waits in Landlordspaces escrow until you confirm the job is done.", color = Brand.PrimaryDark, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft).padding(12.dp))
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.5.sp)
            PrimaryButton("Send request", { send("/quote", JSONObject().put("category", cat).put("description", t.trim()).put("city", city.trim()).put("area", area.trim()).put("budget", money).put("idem_key", p.str("idem"))) { r -> openWeb("Request", r.str("url")) } }, Modifier.fillMaxWidth(), enabled = t.trim().length >= 15 && city.isNotBlank() && cat.isNotEmpty(), loading = busy)
        }
        "report" -> PfSheet("Report a problem", close) {
            var kind by rememberSaveable { mutableStateOf("") }; var t by rememberSaveable { mutableStateOf("") }; var link by rememberSaveable { mutableStateOf("") }; var own by rememberSaveable { mutableStateOf(false) }
            p.optJSONArray("reasons").objects().forEach { r -> Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(role = Role.RadioButton) { kind = r.str("key") }, verticalAlignment = Alignment.CenterVertically) { RadioButton(kind == r.str("key"), { kind = r.str("key") }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Primary)); Text(r.str("text"), color = Brand.Ink, fontSize = 14.sp, modifier = Modifier.weight(1f)) } }
            PfField("Details", t, { t = it }, 1500, 4, if (kind == "copyright") "Which picture is yours, and when and where did you take it?" else "")
            if (kind == "copyright") { PfField("Link to the original (optional)", link, { link = it }, 300, kind = KeyboardType.Uri, place = "https://"); PfTick("I own this work or act for the owner, and what I say is true.", own) { own = it } }
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.5.sp)
            PrimaryButton("Send report", { send("/report", JSONObject().put("kind", kind).put("details", t.trim()).put("proof_url", link.trim()).put("owner_claim", if (own) 1 else "")) { note("Thank you. Our team will look at it and tell you the result.") } }, Modifier.fillMaxWidth(), enabled = kind.isNotEmpty() && t.trim().length >= 15 && (kind != "copyright" || own), loading = busy)
        }
    }
}

@Composable
private fun PfHireBar(p: JSONObject, ask: (String) -> Unit) {
    val quote = p.optJSONArray("quote_cats").objects().isNotEmpty(); val msg = p.optBoolean("contact_on"); if (p.optBoolean("own") || (!quote && !msg)) return
    Surface(shadowElevation = 10.dp, color = Color.White) { Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (msg) { if (quote) OutlineButton("Message", { ask("contact") }, Modifier.weight(0.8f)) else PrimaryButton("Send a message", { ask("contact") }, Modifier.weight(1f)) }
        if (quote) PrimaryButton("Get a quotation", { ask("quote") }, Modifier.weight(1.2f))
    } }
}

@Composable
private fun RoundTop(icon: ImageVector, label: String, tint: Color = Color.White, onClick: () -> Unit) = Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0x80041F1C)).clickable(role = Role.Button) { onClick() }, contentAlignment = Alignment.Center) { Icon(icon, label, Modifier.size(22.dp), tint = tint) }

// ===================================================================== one portfolio
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PortfolioScreen(repo: Repo, route: PortfolioRoute, onBack: () -> Unit, openWeb: (String, String) -> Unit, d0: JSONObject? = null) {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val wide = widthClass() != WidthClass.Compact; val plain = "/portfolios/of/" + Uri.encode(route.slug)
    var p by remember { mutableStateOf((d0 ?: repo.session.peek(plain))?.optJSONObject("portfolio")) }; var error by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var ask by rememberSaveable { mutableStateOf("") }; var coll by rememberSaveable { mutableIntStateOf(0) }; var saved by remember { mutableStateOf(p?.optBoolean("saved") == true) }
    var firstVisit by rememberSaveable { mutableStateOf(true) }
    fun load() { if (d0 != null) return; scope.launch { online { if (firstVisit && route.spot > 0) runCatching { repo.session.open("GET", plain + "?spot=" + route.spot) }.getOrElse { repo.session.open("GET", plain) } else repo.session.open("GET", plain) }.onSuccess { firstVisit = false; p = it.optJSONObject("portfolio"); saved = p?.optBoolean("saved") == true; error = "" }.onFailure { if (p == null || it is ApiError && it.status == 404) { p = null; error = friendly(it) } } } }
    LaunchedEffect(Refresh6.tick) { load() }
    val x = p
    if (x == null) { ScreenTemplate("Portfolio", onBack) { if (error.isEmpty()) StateLine("Loading…") else { StateLine(error, true) { load() }; OutlineButton("Browse portfolios", { Nav621.open(PortfoliosRoute()) }, Modifier.fillMaxWidth()) } }; return }
    val f = x.optJSONObject("figures") ?: JSONObject(); val own = x.optBoolean("own"); val list = rememberLazyListState(); val lead = x.optJSONObject("lead"); val film = x.optJSONObject("video"); val all = x.optJSONArray("projects").objects(); val colls = x.optJSONArray("collections").objects(); val some = if (coll == 0) all else all.filter { it.optInt("collection_id") == coll }; val reviews = x.optJSONArray("reviews").objects()
    fun open(k: JSONObject) = Nav621.open(PfProjectRoute(x.str("slug"), k.str("slug")))
    fun askFor(k: String) { if (signedInOrAsk(repo)) ask = k }
    val parts = ArrayList<Pair<String, @Composable () -> Unit>>(); fun part(k: String, c: @Composable () -> Unit) { parts.add(Pair(k, c)) }
    // the portrait, name and figures on the cover photo
    part("top", { Column(Modifier.fillMaxWidth()) { Box(Modifier.fillMaxWidth().background(Brand.Deep)) {
        if (x.str("cover").isNotEmpty()) AsyncImage(img(x.str("cover")), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color(0x99041F1C), Color(0xB3041F1C), Color(0xF2041F1C)))))
        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { RoundTop(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { onBack() }; Spacer(Modifier.weight(1f)); RoundTop(Icons.Outlined.Share, "Share") { count(repo, x.optInt("id"), 0, "share"); shareText(ctx, x.str("name") + " on Landlordspaces\n" + x.str("url"), x.str("name")) }
                if (!own) RoundTop(if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (saved) "Remove from saved" else "Save", if (saved) Color(0xFFFF8A8A) else Color.White) { if (signedInOrAsk(repo)) { saved = !saved; scope.launch { online { repo.session.callSite("POST", "/api/portfolio/" + x.optInt("id") + "/save", JSONObject()) }.onSuccess { saved = it.optBoolean("saved") }.onFailure { saved = !saved; note = friendly(it) } } } } }
            if (x.optBoolean("week")) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(18.dp), tint = Brand.Gold); Text("Featured professional of the week", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(92.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).padding(3.dp).clip(RoundedCornerShape(17.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { if (x.str("photo").isNotEmpty()) AsyncImage(img(x.str("photo")), x.str("name"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Text(x.str("name").take(1).uppercase(), color = Brand.Primary, fontSize = 34.sp, fontWeight = FontWeight.ExtraBold) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(x.str("name"), color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, modifier = Modifier.semantics { heading() })
                    if (x.optBoolean("verified")) Row(Modifier.clip(RoundedCornerShape(99.dp)).background(Brand.Primary).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Icon(Icons.Filled.Verified, null, Modifier.size(14.dp), tint = Color.White); Text("Verified professional", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
            if (x.str("tagline").isNotEmpty()) Text(x.str("tagline"), color = Color.White, fontSize = 15.5.sp, lineHeight = 21.sp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (x.str("place").isNotEmpty()) PfFact(Icons.Outlined.Place, x.str("place"), Brand.Mint, true)
                PfFact(Icons.Filled.Star, if (f.optInt("reviews") > 0) f.optDouble("rating").toString() + " (" + many(f.optInt("reviews"), "review", "reviews") + ")" else "No reviews yet", Brand.Gold, true)
                if (x.optInt("years") > 0) PfFact(Icons.Outlined.WorkOutline, many(x.optInt("years"), "year", "years") + " of experience", Brand.Mint, true)
            }
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0x26FFFFFF)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)).padding(vertical = 12.dp)) {
                listOf(f.optInt("projects").toString() to (if (f.optInt("projects") == 1) "Project" else "Projects"), f.optInt("confirmed").toString() to "Confirmed", if (!f.isNull("satisfaction")) f.optInt("satisfaction").toString() + "%" to "4 or 5 stars" else f.optInt("clients").toString() to (if (f.optInt("clients") == 1) "Client" else "Clients")).forEach { (n, t) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { Text(n, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold); Text(t, color = Color(0xD9FFFFFF), fontSize = 12.sp) } }
            }
        }
    }; Row(Modifier.fillMaxWidth().background(Color.White).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp)) {
        listOfNotNull("work" to "Portfolio", if (x.str("bio").isNotEmpty()) "about" to "About" else null, "services" to "Services", if (all.isNotEmpty()) "projects" to "Projects" else null, "reviews" to "Reviews (" + f.optInt("reviews") + ")").forEachIndexed { i, (k, t) ->
            Text(t, color = if (i == 0) Brand.Primary else Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clickable(role = Role.Tab) { scope.launch { val at = parts.indexOfFirst { it.first == k }; if (at >= 0) list.animateScrollToItem(at) } }.padding(horizontal = 12.dp, vertical = 14.dp)) }
    } } })
    if (own && !x.optBoolean("live")) part("own", { Text("Only you can see this page now. Publish it from My Portfolio.", color = Brand.Warn, fontSize = 13.5.sp, modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.WarnSoft).padding(12.dp)) })
    if (note.isNotEmpty()) part("note", { Box(Modifier.padding(horizontal = 16.dp)) { NoticeBar(note) { note = "" } } })
    if (lead == null) part("work", { Box(Modifier.padding(horizontal = 16.dp)) { StateLine(if (own) "Add your first finished project in My Portfolio." else "This professional has not published a project yet.") } })
    else { val k = lead.optJSONObject("project") ?: JSONObject(); val pair = lead.optJSONObject("pair")
        part("work", { Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PfKick(if (pair != null) "Project transformation" else "Featured project"); PfTitle(k.str("title"), Modifier.clickable { open(k) }); PfLabel(k.optJSONObject("label"))
            if (pair != null) BeforeAfter(pair) else AsyncImage(img(k.str("cover_lg")), k.str("title"), Modifier.fillMaxWidth().aspectRatio(1.4f).clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).clickable { open(k) }, contentScale = ContentScale.Crop)
            if (k.str("summary").isNotEmpty()) Text(k.str("summary"), color = Brand.Ink, fontSize = 15.sp, lineHeight = 22.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { if (k.str("place").isNotEmpty()) PfFact(Icons.Outlined.Place, k.str("place")); if (k.str("completed_on").isNotEmpty()) PfFact(Icons.Outlined.CalendarMonth, "Finished " + pfDate(k.str("completed_on"))) }
            Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { open(k) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Text("See the whole project", color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 14.5.sp); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(17.dp), tint = Brand.Primary) }
        } }) }
    if (film != null) { val k = film.optJSONObject("project") ?: JSONObject(); val v = film.optJSONObject("media") ?: JSONObject()
        part("film", { Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PfKick("Video project"); PfFilm(v) { count(repo, x.optInt("id"), k.optInt("id"), "play") }; Text(v.str("caption").ifEmpty { k.str("title") }, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.clickable { open(k) }) } }) }
    if (all.isNotEmpty()) {
        part("projects", { Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PfTitle("More projects"); if (colls.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PfChip("All", coll == 0) { coll = 0 }; colls.forEach { c -> PfChip(c.str("name"), coll == c.optInt("id")) { coll = c.optInt("id") } } }; if (some.isEmpty()) Text("The project in this collection is shown above.", color = Brand.Muted, fontSize = 14.sp) } })
        // one large, then two beside each other; a last single one takes the whole width
        var i = 0; while (i < some.size) { val big = (i % 3 == 0) || i == some.size - 1; val row = if (big) listOf(some[i]) else listOf(some[i], some[i + 1]); part("row" + row[0].optInt("id"), { Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { row.forEach { k -> PfTile(k, big, Modifier.weight(1f).aspectRatio(if (big) (if (wide) 2.1f else 1.35f) else (if (wide) 1.4f else 0.86f))) { open(k) } } } }); i += row.size }
    }
    val bio = x.str("bio").split(Regex("\\n{2,}")).filter { it.isNotBlank() }
    if (bio.isNotEmpty()) part("about", { Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PfTitle("About"); bio.forEach { Text(it.trim(), color = Brand.Ink, fontSize = 15.sp, lineHeight = 23.sp) } } })
    part("services", { Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PfTitle("Services"); Card621 { x.optJSONArray("services").objects().forEach { s -> Row(Modifier.padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = Brand.Primary); Column(Modifier.weight(1f)) { Text(s.str("name"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.5.sp); if (s.str("blurb").isNotEmpty()) Text(s.str("blurb"), color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp) } } }
        val where = x.str("coverage").ifEmpty { x.str("place") }; if (where.isNotEmpty()) PfFact(Icons.Outlined.Place, "Works in $where", Brand.Primary) } } })
    part("reviews", { Column(Modifier.padding(horizontal = 16.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { PfTitle("Client reviews")
        if (reviews.isEmpty()) Text("No reviews yet. Only clients who confirmed a project, or booked and paid through Landlordspaces, can leave one.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
        reviews.take(12).forEach { PfReview(it, x.str("name")) } } })
    part("end", { Column(Modifier.padding(horizontal = 16.dp).padding(top = 6.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (own) PrimaryButton("Manage portfolio", { Nav621.open(MyPortfolioRoute) }, Modifier.fillMaxWidth())
        Text("The labels are set by clients and by Landlordspaces, never by the professional.", color = Brand.Muted, fontSize = 12.5.sp, lineHeight = 17.sp)
        if (!own) PfReportLink("Report this portfolio") { askFor("report") } } })
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { items(parts, key = { it.first }) { part -> Box(if (part.first == "top") Modifier.fillMaxWidth() else Modifier.widthIn(max = 860.dp).fillMaxWidth()) { part.second() } } }
        PfHireBar(x) { askFor(it) }
    }
    if (ask.isNotEmpty()) PfHire(repo, x, 0, ask, { ask = "" }, { note = it; scope.launch { list.scrollToItem(0) } }, openWeb)
}

@Composable
private fun PfReportLink(text: String, onClick: () -> Unit) = Row(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { onClick() }.heightIn(min = 44.dp).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(Icons.Outlined.Flag, null, Modifier.size(17.dp), tint = Brand.Muted); Text(text, color = Brand.Muted, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp) }

@Composable
internal fun PfReview(r: JSONObject, name: String, foot: (@Composable () -> Unit)? = null) = Card621 {
    Row(verticalAlignment = Alignment.CenterVertically) { PfStars(r.optInt("stars")); Spacer(Modifier.weight(1f)); Text(pfDate(r.str("when")), color = Brand.Muted, fontSize = 12.sp) }
    if (r.str("comment").isNotEmpty()) Text(r.str("comment"), color = Brand.Ink, fontSize = 14.5.sp, lineHeight = 21.sp)
    Text(listOf(r.str("who"), r.str("source")).filter { it.isNotEmpty() }.joinToString(" · "), color = Brand.Muted, fontSize = 12.5.sp)
    if (r.str("project").isNotEmpty()) Text(r.str("project"), color = Brand.PrimaryDark, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
    if (r.str("reply").isNotEmpty()) Text(name + ": " + r.str("reply"), color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft).padding(10.dp))
    foot?.invoke()
}

// ===================================================================== one project
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PfProjectScreen(repo: Repo, route: PfProjectRoute, onBack: () -> Unit, openWeb: (String, String) -> Unit, d0: JSONObject? = null) {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val wide = widthClass() != WidthClass.Compact; val path = "/portfolios/of/" + Uri.encode(route.slug) + "/" + Uri.encode(route.project); val list = rememberLazyListState()
    var d by remember { mutableStateOf(d0 ?: repo.session.peek(path)) }; var error by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var ask by rememberSaveable { mutableStateOf("") }
    fun load() { if (d0 != null) return; scope.launch { online { repo.session.open("GET", path) }.onSuccess { d = it; error = "" }.onFailure { if (d == null || it is ApiError && it.status == 404) { d = null; error = friendly(it) } } } }
    LaunchedEffect(Refresh6.tick) { load() }
    val p = d?.optJSONObject("portfolio"); val x = d?.optJSONObject("project")
    if (p == null || x == null) { ScreenTemplate("Project", onBack) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() } }; return }
    val own = p.optBoolean("own"); val cov = x.optJSONObject("cover_media"); val photos = x.optJSONArray("photos").objects(); val prog = x.optJSONArray("progress").objects(); val pairs = x.optJSONArray("pairs").objects(); val films = x.optJSONArray("videos").objects()
    val every = remember(d) { (listOfNotNull(cov) + photos + prog + pairs.flatMap { listOfNotNull(it.optJSONObject("before"), it.optJSONObject("after")) }).distinctBy { it.optInt("id") } }
    fun view(id: Int) = Nav621.open(GalleryRoute(every.map { img(it.str("lg")) }, every.indexOfFirst { it.optInt("id") == id }.coerceAtLeast(0), x.str("title")))
    fun askFor(k: String) { if (signedInOrAsk(repo)) ask = k }
    val pad = Modifier.padding(horizontal = 16.dp).widthIn(max = 860.dp).fillMaxWidth()
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            item { Box(Modifier.fillMaxWidth().then(if (cov != null) Modifier.aspectRatio(if (wide) 2.2f else 0.95f) else Modifier).background(Brand.Deep).then(if (cov != null) Modifier.clickable(onClickLabel = "Open the cover photo") { view(cov.optInt("id")) } else Modifier)) {
                if (cov != null) AsyncImage(img(cov.str("lg")), cov.str("caption").ifEmpty { x.str("title") }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color(0x80041F1C), 0.3f to Color.Transparent, 0.45f to Color(0x33041F1C), 1f to Color(0xF2041F1C))))
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) { RoundTop(Icons.AutoMirrored.Outlined.ArrowBack, "Back") { onBack() }; Spacer(Modifier.weight(1f)); RoundTop(Icons.Outlined.Share, "Share") { count(repo, p.optInt("id"), x.optInt("id"), "share"); shareText(ctx, x.str("title") + " by " + p.str("name") + "\n" + x.str("url"), x.str("title")) } }
                Column(Modifier.align(Alignment.BottomStart).padding(16.dp).padding(top = if (cov == null) 96.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PfLabel(x.optJSONObject("label")); Text(x.str("title"), color = Color.White, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, modifier = Modifier.semantics { heading() }); Text(listOf(x.optJSONArray("services").strings().joinToString(", "), x.str("place")).filter { it.isNotEmpty() }.joinToString(" · "), color = Color(0xE0FFFFFF), fontSize = 14.sp) }
            } }
            if (note.isNotEmpty()) item { Box(pad) { NoticeBar(note) { note = "" } } }
            if (own && !x.optBoolean("shown")) item { Text(if (x.optBoolean("hold")) "Our team checks this project before clients can see it." else "Preview. Only you can see this project.", color = Brand.Warn, fontSize = 13.5.sp, modifier = pad.clip(RoundedCornerShape(12.dp)).background(Brand.WarnSoft).padding(12.dp)) }
            item { Row(pad.clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable { Nav621.open(PortfolioRoute(p.str("slug"))) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Avatar(img(p.str("photo")), p.str("name"), 46.dp); Column(Modifier.weight(1f)) { Row(verticalAlignment = Alignment.CenterVertically) { Text(p.str("name"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); if (p.optBoolean("verified")) Icon(Icons.Filled.Verified, "Verified", Modifier.padding(start = 4.dp).size(16.dp), tint = Brand.Primary) }; Text(p.str("place"), color = Brand.Muted, fontSize = 13.sp) }; if (x.str("completed_on").isNotEmpty()) Column(horizontalAlignment = Alignment.End) { Text("Finished", color = Brand.Muted, fontSize = 12.sp); Text(pfDate(x.str("completed_on")), color = Brand.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } } }
            if (x.str("summary").isNotEmpty()) item { Column(pad, verticalArrangement = Arrangement.spacedBy(10.dp)) { x.str("summary").split(Regex("\\n{2,}")).filter { it.isNotBlank() }.forEachIndexed { i, t -> Text(t.trim(), color = Brand.Ink, fontSize = if (i == 0) 17.sp else 15.sp, lineHeight = if (i == 0) 26.sp else 23.sp) } } }
            val scope0 = x.str("scope").split("\n").map { it.trim().trimStart('-', '•', '*').trim() }.filter { it.isNotEmpty() }
            if (scope0.isNotEmpty()) item { Column(pad) { Card621 { Text("Work done", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); scope0.forEach { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = Brand.Primary); Text(it, color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.weight(1f)) } } } } }
            if (pairs.isNotEmpty()) item { Column(pad, verticalArrangement = Arrangement.spacedBy(10.dp)) { PfKick("Before and after"); pairs.forEach { BeforeAfter(it) } } }
            if (photos.isNotEmpty()) item { Box(pad) { PfPhotos(photos, wide) { view(photos[it].optInt("id")) } } }
            if (films.isNotEmpty()) item { Column(pad, verticalArrangement = Arrangement.spacedBy(10.dp)) { PfKick(if (films.size == 1) "Film" else "Films"); films.forEach { v -> PfFilm(v) { count(repo, p.optInt("id"), x.optInt("id"), "play") }; if (v.str("caption").isNotEmpty()) Text(v.str("caption"), color = Brand.Muted, fontSize = 13.5.sp) } } }
            if (prog.isNotEmpty()) item { Column(pad, verticalArrangement = Arrangement.spacedBy(10.dp)) { PfKick("Work in progress"); PfPhotos(prog, wide) { view(prog[it].optInt("id")) } } }
            x.optJSONArray("reviews").objects().forEach { r -> item { Box(pad) { PfReview(r, p.str("name")) } } }
            x.optJSONObject("next")?.let { n -> item { Column(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Next project", color = Brand.Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); PfTile(n, true, Modifier.fillMaxWidth().aspectRatio(1.7f)) { Nav621.open(PfProjectRoute(p.str("slug"), n.str("slug"))) } } } }
            item { Column(pad, verticalArrangement = Arrangement.spacedBy(8.dp)) { if (own) PrimaryButton("Edit this project", { Nav621.open(PfEditRoute(x.optInt("id"))) }, Modifier.fillMaxWidth()); Text("The label is set by the client and by Landlordspaces, never by the professional.", color = Brand.Muted, fontSize = 12.5.sp, lineHeight = 17.sp); if (!own) PfReportLink("Report this project") { askFor("report") } } }
        }
        PfHireBar(p) { askFor(it) }
    }
    if (ask.isNotEmpty()) PfHire(repo, p, x.optInt("id"), ask, { ask = "" }, { note = it; scope.launch { list.scrollToItem(0) } }, openWeb)
}

// ===================================================================== the client's answer
@Composable
fun PfConfirmScreen(repo: Repo, token: String, onBack: () -> Unit, d0: JSONObject? = null) {
    val scope = rememberCoroutineScope(); val wide = widthClass() != WidthClass.Compact
    var d by remember { mutableStateOf(d0) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }
    val yes = remember { mutableStateMapOf<String, String>() }; var stars by rememberSaveable { mutableIntStateOf(0) }; var words by rememberSaveable { mutableStateOf("") }; var name by rememberSaveable { mutableStateOf(true) }; var ask by remember { mutableStateOf("") }; var why by rememberSaveable { mutableStateOf("") }
    fun load() { if (d0 != null) return; scope.launch { online { if (repo.session.signedIn()) repo.session.fresh("GET", "/portfolios/confirm/$token") else Api.request("GET", "/portfolios/confirm/$token") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun send(b: JSONObject, path: String = "") { if (busy) return; busy = true; note = ""; scope.launch { online { repo.session.callSite("POST", "/portfolio/confirm/$token$path", b) }.onSuccess { note = "Thank you. Your answer is saved."; bad = false; ask = ""; Refresh6.tick += 1; load() }.onFailure { note = friendly(it); bad = true; ask = "" }; busy = false } }
    ScreenTemplate("Client confirmation", onBack) {
        val x = d; if (x == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        val pro = x.optJSONObject("pro") ?: JSONObject(); val k = x.optJSONObject("project") ?: JSONObject(); val media = x.optJSONArray("media").objects(); val pics = media.filter { it.str("kind") == "image" }; val st = x.str("status")
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        PfTitle("Did " + pro.str("name") + " do this work for you?"); Text("Your honest answer helps the next client. It decides whether this project can carry the label Client confirmed.", color = Brand.Muted, fontSize = 14.5.sp, lineHeight = 21.sp)
        Card621 {
            Text(k.str("title"), color = Brand.Ink, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp); Text(listOf(k.str("place"), if (k.str("completed_on").isEmpty()) "" else "Finished " + pfDate(k.str("completed_on")), k.optJSONArray("services").strings().joinToString(", ")).filter { it.isNotEmpty() }.joinToString(" · "), color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
            if (k.str("summary").isNotEmpty()) Text(k.str("summary"), color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp); if (k.str("scope").isNotEmpty()) Text("Work done:\n" + k.str("scope"), color = Brand.Ink, fontSize = 14.sp, lineHeight = 20.sp)
            PfPhotos(pics, wide) { i -> Nav621.open(GalleryRoute(pics.map { img(it.str("lg")) }, i, k.str("title"))) }; media.filter { it.str("kind") == "video" }.forEach { PfFilm(it) }
        }
        when {
            st != "sent" && !x.optBoolean("expired") -> { Card621 {
                Text(when (st) { "confirmed" -> "You confirmed this project"; "review" -> "Thank you. Your answer is saved"; "declined" -> "Your answer is saved"; "cancelled" -> "This invitation was cancelled"; "void" -> "This answer no longer counts"; else -> "Answered" }, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(when (st) { "confirmed" -> "It now carries the label Client confirmed."; "review" -> "Our team takes a quick look before the label is shown."; "declined" -> "The project does not carry the label Client confirmed. Our team can see your answer."; else -> "You do not need to do anything." }, color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp) }
                if (x.optBoolean("can_withdraw")) OutlineButton("Withdraw my confirmation", { ask = "withdraw" }, Modifier.fillMaxWidth()) }
            x.optBoolean("expired") -> StateLine("This invitation has expired. Ask " + pro.str("name") + " to send a new one.")
            !x.optBoolean("signed_in") -> Card621 { Text("One step first", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text((if (x.optBoolean("known")) "Sign in" else "Create a free account") + " with " + x.str("mask") + ", so nobody else can answer for you.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp); PrimaryButton(if (x.optBoolean("known")) "Sign in" else "Continue", { Guest.ask?.invoke() }, Modifier.fillMaxWidth()) }
            !x.optBoolean("may") -> StateLine(x.str("why"), true)
            else -> {
                listOf("rendered" to "Did " + pro.str("name") + " do this work for you?", "completed" to "Was the project finished?", "accurate" to "Do these photos and videos show your project as it really is?").forEach { (q, t) -> Card621 { Text(t, color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp, lineHeight = 20.sp); Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { listOf("yes" to "Yes", "no" to "No").forEach { (v, l) -> PfChip(l, yes[q] == v) { yes[q] = v } } } } }
                Card621 { Text("How do you rate the quality and your satisfaction?", color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp); Row { (1..5).forEach { i -> Icon(if (i <= stars) Icons.Filled.Star else Icons.Outlined.StarOutline, "$i of 5", Modifier.clickable(role = Role.Button) { stars = i }.padding(5.dp).size(38.dp), tint = if (i <= stars) Brand.Gold else Brand.Muted) } } }
                val no = yes.values.contains("no")
                PfField(if (no) "What is not right?" else "Your comment (optional)", words, { words = it }, 800, 4, place = "What should the next client know?"); PfTick("Show my first name with my review", name) { name = it }
                PrimaryButton("Send my answer", { send(JSONObject().put("rendered", yes["rendered"]).put("completed", yes["completed"]).put("accurate", yes["accurate"]).put("stars", if (stars > 0) stars else "").put("comment", words.trim()).put("show_set", 1).put("show_name", if (name) 1 else "")) }, Modifier.fillMaxWidth(), enabled = yes.size == 3 && (stars > 0 || yes["rendered"] == "no") && (!no || words.trim().length >= 10), loading = busy)
                OutlineButton("I do not know this person", { ask = "unknown" }, Modifier.fillMaxWidth())
            }
        }
    }
    if (ask == "unknown") GlassAction("You do not know them?", "We tell our team. This project cannot use your name.", "Yes, tell our team", { send(JSONObject().put("unknown", 1)) }, { ask = "" }, danger = true, icon = Icons.Outlined.Flag, busy = busy)
    if (ask == "withdraw") GlassAction("Withdraw your confirmation", "The label is removed and our team looks at it.", "Withdraw", { send(JSONObject().put("reason", why.trim()), "/withdraw") }, { ask = "" }, danger = true, icon = Icons.Outlined.Flag, busy = busy, enabled = why.trim().length >= 10) { GlassField(why, { why = it.take(800) }, "What is wrong?", lines = 3) }
}
