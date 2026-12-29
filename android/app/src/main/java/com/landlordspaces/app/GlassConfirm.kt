package com.landlordspaces.app

import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.30.14: the ONE confirmation dialog of the app, the same card as the website (confirm651):
 *   GlassAction - a question, with an optional text field or other content; crimson when something is removed
 *   GlassPin    - the 4-digit Wallet PIN (older PINs of 5 or 6 digits have their own link)
 *   GlassCode   - the 6-digit authenticator code, or a recovery code
 * It is always in the middle of the screen, moves up with the keyboard, closes with Back, x, Cancel or a tap outside,
 * and shows a wrong code inside the card without closing. Behind it the screen is dimmed and blurred (Android 12 and newer);
 * older phones get an almost solid card so the words stay readable. */

/** The badges used on the card, in one place. */
internal object Gi {
    val ExitToApp = Icons.AutoMirrored.Outlined.ExitToApp; val Block = Icons.Outlined.Block; val Flag = Icons.Outlined.Flag; val LocationOn = Icons.Outlined.LocationOn; val EventBusy = Icons.Outlined.EventBusy
    val Fingerprint = Icons.Outlined.Fingerprint; val Download = Icons.Outlined.Download; val Payments = Icons.Outlined.Payments; val Shield = Icons.Outlined.Shield; val Key = Icons.Outlined.Key
}

internal class GcColors(val dark: Boolean, blurred: Boolean) {
    val card = if (dark) Color(0xFF0F172A).copy(alpha = if (blurred) 0.80f else 0.97f) else Color.White.copy(alpha = if (blurred) 0.80f else 0.97f)
    val line = Color.White.copy(alpha = if (dark) 0.15f else 0.70f)
    val hair = Color.White.copy(alpha = if (dark) 0.28f else 0.95f)
    val ink = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val muted = if (dark) Color(0xFFCBD5E1) else Color(0xFF475569)
    val cell = if (dark) Color(0xFF1E293B).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.92f)
    val cellLine = if (dark) Color.White.copy(alpha = 0.22f) else Color(0xFFCBD5E1)
    val focus = if (dark) Color(0xFF2DD4BF) else Color(0xFF0F766E)
    val link = if (dark) Color(0xFF5EEAD4) else Color(0xFF0F766E)
    val bad = if (dark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
    val teal = Color(0xFF0F766E)
    val crimson = Color(0xFFBE123C)
    fun tint(danger: Boolean) = if (danger) (if (dark) Color(0x29FB7185) else Color(0x1ABE123C)) else if (dark) Color(0x292DD4BF) else Color(0x1F0F766E)
    fun icon(danger: Boolean) = if (danger) (if (dark) Color(0xFFFDA4AF) else crimson) else link
}
internal val LocalGc = staticCompositionLocalOf { GcColors(false, false) }

/** The window: full screen, dimmed, blurred where the phone can do it, with the card in the exact middle. */
@Composable
internal fun GlassWindow(busy: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val blurred = remember { Build.VERSION.SDK_INT >= 31 && (ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.isCrossWindowBlurEnabled == true }
    Dialog({ if (!busy) onClose() }, DialogProperties(dismissOnClickOutside = false, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val density = androidx.compose.ui.platform.LocalDensity.current
        SideEffect {
            val w = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
            w.setDimAmount(if (dark) 0.65f else 0.35f)
            @Suppress("DEPRECATION") w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            if (Build.VERSION.SDK_INT >= 31 && blurred) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                w.attributes = w.attributes.also { it.blurBehindRadius = with(density) { 16.dp.roundToPx() } }
            }
        }
        CompositionLocalProvider(LocalGc provides remember(dark, blurred) { GcColors(dark, blurred) }) { GlassStage(busy, onClose, content) }
    }
}

/** What stands in the window. Kept apart from the window so it can be drawn in tests and inside another page. */
@Composable
internal fun GlassStage(busy: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().pointerInput(busy) { detectTapGestures { if (!busy) onClose() } }.systemBarsPadding().imePadding().padding(16.dp), contentAlignment = Alignment.Center) { content() }
}

/** The card: x in the corner, badge, title, a line or two, the content, one full-width button and a quiet Cancel. */
@Composable
internal fun GlassCard(
    icon: ImageVector, title: String, text: String, ok: String, onOk: () -> Unit, onClose: () -> Unit,
    danger: Boolean = false, busy: Boolean = false, error: String = "", enabled: Boolean = true, cancel: String = "Cancel", arrow: Boolean = false, note: String = "",
    onCancel: () -> Unit = onClose, content: (@Composable ColumnScope.() -> Unit)? = null,
) {
    val g = LocalGc.current; val shape = RoundedCornerShape(16.dp)
    val still = remember { mutableStateOf(false) }; LaunchedEffect(Unit) { still.value = true }
    val ctx = LocalContext.current
    val calm = remember { runCatching { android.provider.Settings.Global.getFloat(ctx.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false) }
    val a by animateFloatAsState(if (still.value || calm) 1f else 0f, tween(if (calm) 0 else 160), label = "card")
    Box(Modifier.widthIn(max = 400.dp).fillMaxWidth().graphicsLayer { alpha = a; translationY = (1f - a) * 24f }
        .then(if (g.card.alpha > 0.9f) Modifier.shadow(20.dp, shape) else Modifier) // a drop shadow would show through a translucent card
        .clip(shape).background(g.card).border(1.dp, g.line, shape).pointerInput(Unit) { detectTapGestures { } }) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, g.hair, Color.Transparent))))
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 28.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(g.tint(danger)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = g.icon(danger)) }
            Spacer(Modifier.height(14.dp))
            Text(title, color = g.ink, fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 12.dp).semantics { heading() })
            if (text.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(text, color = g.muted, fontSize = 14.5.sp, lineHeight = 21.sp, textAlign = TextAlign.Center) }
            if (content != null) { Spacer(Modifier.height(16.dp)); content() }
            if (error.isNotEmpty()) { Spacer(Modifier.height(10.dp)); Text(error, color = g.bad, fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }) }
            Spacer(Modifier.height(18.dp))
            val on = enabled && !busy
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).alpha(if (on) 1f else 0.5f).clip(RoundedCornerShape(12.dp)).background(if (danger) g.crimson else g.teal).clickable(enabled = on, role = Role.Button) { onOk() }.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (busy) { CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp); Spacer(Modifier.width(10.dp)) }
                Text(if (busy) "Please wait…" else ok, color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (arrow && !busy) { Spacer(Modifier.width(8.dp)); Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.size(18.dp), tint = Color.White) }
            }
            Spacer(Modifier.height(4.dp))
            if (cancel.isNotEmpty()) Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = !busy, role = Role.Button) { onCancel() }, contentAlignment = Alignment.Center) {
                Text(cancel, color = g.muted, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            if (note.isNotEmpty()) Text(note, color = g.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(44.dp).clip(RoundedCornerShape(12.dp)).clickable(enabled = !busy, role = Role.Button) { onClose() }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Close, "Close", Modifier.size(19.dp), tint = g.muted) }
    }
}

/** A plain question. Say what happens in one or two short lines and name the act on the button. */
@Composable
fun GlassAction(
    title: String, text: String = "", ok: String = "Confirm", onOk: () -> Unit, onClose: () -> Unit, danger: Boolean = false, icon: ImageVector? = null, cancel: String = "Cancel",
    busy: Boolean = false, error: String = "", enabled: Boolean = true, onCancel: () -> Unit = onClose, content: (@Composable ColumnScope.() -> Unit)? = null,
) = GlassWindow(busy, onClose) {
    GlassCard(icon ?: if (danger) Icons.Outlined.DeleteOutline else Icons.AutoMirrored.Outlined.HelpOutline, title, text, ok, onOk, onClose, danger, busy, error, enabled, cancel, onCancel = onCancel, content = content)
}

/** A text box that reads well on the glass card in light and dark. */
@Composable
fun GlassField(value: String, onChange: (String) -> Unit, label: String, lines: Int = 1, keyboard: KeyboardOptions = KeyboardOptions.Default, password: Boolean = false) {
    val g = LocalGc.current
    OutlinedTextField(value, onChange, Modifier.fillMaxWidth(), singleLine = lines == 1, minLines = lines, label = { Text(label) }, shape = RoundedCornerShape(12.dp), keyboardOptions = keyboard,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = g.ink, unfocusedTextColor = g.ink, focusedContainerColor = g.cell, unfocusedContainerColor = g.cell, cursorColor = g.focus,
            focusedBorderColor = g.focus, unfocusedBorderColor = g.cellLine, focusedLabelColor = g.link, unfocusedLabelColor = g.muted))
}

/** Boxes drawn over one real text field, so paste, autofill, backspace and screen readers work as usual. */
@Composable
internal fun GlassBoxes(value: String, onChange: (String) -> Unit, n: Int, masked: Boolean, bad: Boolean, enabled: Boolean, label: String, focus: FocusRequester, onDone: () -> Unit) {
    val g = LocalGc.current
    BasicTextField(value, { v -> onChange(v.filter { it.isDigit() }.take(n)) }, Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = label }, enabled = enabled, singleLine = true,
        visualTransformation = if (masked) PasswordVisualTransformation() else VisualTransformation.None, textStyle = TextStyle(color = Color.Transparent, fontSize = 16.sp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onDone() }),
        cursorBrush = Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().alpha(0f)) { field() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    repeat(n) { i ->
                        val at = enabled && i == value.length.coerceAtMost(n - 1); val sh = RoundedCornerShape(12.dp)
                        Box(Modifier.weight(1f, fill = false).widthIn(max = 44.dp).fillMaxWidth().height(52.dp).clip(sh).background(g.cell).border(if (at) 2.dp else 1.5.dp, if (at) g.focus else if (bad) g.bad else g.cellLine, sh), contentAlignment = Alignment.Center) {
                            Text(value.getOrNull(i)?.let { if (masked) "•" else it.toString() } ?: "", color = g.ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        })
}

@Composable
private fun CodeCard(pin: Boolean, title: String, text: String, ok: String, busy: Boolean, error: String, note: String, onClose: () -> Unit, extra: (@Composable ColumnScope.() -> Unit)?, onCode: (String) -> Unit) {
    val g = LocalGc.current
    var v by remember { mutableStateOf("") }
    var alt by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val send by rememberUpdatedState(onCode)
    val n = if (pin) (if (alt) 6 else 4) else 6
    val full = if (pin && alt) v.length in 5..6 else if (alt) v.trim().length >= 6 else v.length == n
    LaunchedEffect(alt) { delay(120); runCatching { focus.requestFocus() } }
    LaunchedEffect(error, busy) { if (error.isNotEmpty() && !busy) { v = ""; runCatching { focus.requestFocus() } } } // a wrong code clears the boxes; the message stays
    GlassCard(if (pin) Icons.Outlined.Lock else Icons.Outlined.VerifiedUser, title, text, ok, { if (full) send(v.trim()) }, onClose, busy = busy, error = if (v.isEmpty() || busy) error else "", enabled = full, arrow = !pin, note = note) {
        if (alt && !pin) Box(Modifier.focusRequester(focus)) { GlassField(v, { v = it.take(20) }, "Recovery code") }
        else GlassBoxes(v, { t -> val was = v; v = t; if (t.length == n && t != was && !busy) send(t) }, n, pin, error.isNotEmpty() && v.isEmpty(), !busy, if (pin) "Wallet PIN" else "6-digit code", focus) { if (full) send(v) }
        Box(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable(enabled = !busy, role = Role.Button) { alt = !alt; v = "" }.heightIn(min = 44.dp).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
            Text(if (pin) (if (alt) "My PIN has 4 digits" else "My PIN has 5 or 6 digits") else if (alt) "Use my authenticator app" else "Use a recovery code instead", color = g.link, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
        extra?.invoke(this)
    }
}

@Composable
fun GlassPin(title: String, text: String, ok: String, busy: Boolean, error: String, onClose: () -> Unit, extra: (@Composable ColumnScope.() -> Unit)? = null, onPin: (String) -> Unit) =
    GlassWindow(busy, onClose) { CodeCard(true, title, text, ok, busy, error, "", onClose, extra, onPin) }

@Composable
fun GlassCode(title: String = "Confirm it is you", text: String, ok: String = "Continue", busy: Boolean, error: String, note: String = "", onClose: () -> Unit, onCode: (String) -> Unit) =
    GlassWindow(busy, onClose) { CodeCard(false, title, text, ok, busy, error, note, onClose, null, onCode) }

@Composable internal fun GlassCodePreview(pin: Boolean, title: String, text: String, ok: String, error: String, note: String) = CodeCard(pin, title, text, ok, false, error, note, {}, null) {}

/** Money leaving escrow. Asks for the Wallet PIN when the member has one, otherwise a plain question. [send] gets the PIN ("" when none is needed);
 *  a refusal is shown in the card, which stays open, and nothing is shown as paid unless the server said so. */
@Composable
fun GlassRelease(repo: Repo, title: String, text: String, ok: String, onClose: () -> Unit, onDone: (JSONObject) -> Unit, send: (String) -> JSONObject) {
    val scope = rememberCoroutineScope()
    var need by remember { mutableStateOf<Boolean?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { need = online { repo.session.fresh("GET", "/wallet/pin/state").optBoolean("needed") }.getOrDefault(false) } // the server checks again; if it wants a PIN the card changes
    fun go(p: String) {
        if (busy) return; busy = true; error = ""
        scope.launch {
            online { send(p) }.onSuccess { onDone(it) }.onFailure { e -> error = friendly(e); if (e is ApiError && e.code == "wallet_pin") need = true }
            busy = false
        }
    }
    if (need == true) GlassPin(title, text, ok, busy, error, onClose, onPin = ::go)
    else GlassAction(title, text, ok, { go("") }, onClose, icon = Icons.Outlined.Lock, busy = busy, error = error, enabled = need != null)
}
