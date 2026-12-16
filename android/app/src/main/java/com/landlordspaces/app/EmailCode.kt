package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * v3.16.0: code boxes. One real text field (so paste, the keyboard's "paste code" suggestion and TalkBack all work)
 * drawn as separate boxes. When every box is filled, onFull runs once. The code is never stored or logged.
 */
@Composable
fun CodeBoxes(value: String, onChange: (String) -> Unit, length: Int = 6, letters: Boolean = false, error: Boolean = false, onFull: (String) -> Unit = {}) {
    val focus = remember { FocusRequester() }
    var tf by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (tf.text != value) tf = TextFieldValue(value, TextRange(value.length))
    LaunchedEffect(Unit) { delay(250); try { focus.requestFocus() } catch (e: Exception) { } }
    BasicTextField(
        value = tf,
        onValueChange = { v ->
            val clean = (if (letters) v.text.uppercase().filter { it.isLetterOrDigit() } else v.text.filter { it.isDigit() }).take(length)
            tf = TextFieldValue(clean, TextRange(clean.length)); onChange(clean)
            if (clean.length == length && clean != value) onFull(clean)
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).semantics { contentDescription = "$length-${if (letters) "character" else "digit"} code" },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (letters) KeyboardType.Ascii else KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { if (tf.text.length == length) onFull(tf.text) }),
        decorationBox = { _ ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (length > 6) 6.dp else 8.dp)) {
                repeat(length) { i ->
                    val ch = tf.text.getOrNull(i)?.toString() ?: ""
                    val active = i == tf.text.length.coerceAtMost(length - 1)
                    Box(Modifier.weight(1f).aspectRatio(if (length > 6) 0.82f else 0.9f).clip(RoundedCornerShape(12.dp)).background(Color.White)
                        .border(if (active) 2.dp else 1.5.dp, when { error -> Color(0xFFE7A29B); active -> Color(0xFF087D59); ch.isNotEmpty() -> Color(0xFF9FCFBD); else -> Color(0xFFD5DFDB) }, RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center) {
                        Text(ch, fontSize = if (length > 6) 20.sp else 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = Color(0xFF26352F))
                    }
                }
            }
        },
    )
}

/** Confirm the email address with the 6-digit code (after sign-up, or later from Profile). "Later" keeps the app usable. */
@Composable
fun EmailVerifyScreen(session: Session, onDone: () -> Unit, onLater: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var info by remember { mutableStateOf("") }
    var wait by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        online { session.fresh("GET", "/auth/email/status") }.onSuccess { j ->
            if (j.optBoolean("verified")) { onDone(); return@onSuccess }
            email = j.optString("masked"); wait = j.optInt("resend_in")
        }
    }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }
    fun send() {
        error = ""; info = ""; busy = true
        scope.launch {
            online { session.fresh("POST", "/auth/email/send", JSONObject()) }
                .onSuccess { j -> info = "We sent a new code to ${j.optString("masked", email)}. Earlier codes no longer work."; wait = 60 }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }
    fun verify(c: String) {
        if (busy || c.length != 6) return
        error = ""; busy = true
        scope.launch {
            online { session.fresh("POST", "/auth/email/verify", JSONObject().put("code", c)) }
                .onSuccess { done = true; delay(900); onDone() }
                .onFailure { error = friendly(it); code = "" }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().background(Color.White).systemBarsPadding().imePadding()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Spacer(Modifier.height(12.dp))
            LsLogo(52.dp)
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFFE7F6EF)), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.MarkEmailRead, null, Modifier.size(32.dp), tint = Color(0xFF087D59))
            }
            Text(if (done) "Email verified" else "Verify your email address", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF111A16), textAlign = TextAlign.Center)
            Text(if (done) "Thank you. Your account is fully active." else "Enter the 6-digit code we sent to ${email.ifEmpty { "your email" }}. It works for 5 minutes and only once.",
                fontSize = 15.sp, color = Color(0xFF4A5A54), textAlign = TextAlign.Center, lineHeight = 22.sp)
            if (!done) {
                CodeBoxes(code, { code = it; if (error.isNotEmpty()) error = "" }, 6, false, error.isNotEmpty()) { verify(it) }
                if (error.isNotEmpty()) Text(error, color = Color(0xFFB42318), fontSize = 14.sp, textAlign = TextAlign.Center)
                if (info.isNotEmpty()) Text(info, color = Color(0xFF087D59), fontSize = 14.sp, textAlign = TextAlign.Center)
                PrimaryButton(if (busy) "Checking…" else "Verify email", { verify(code) }, Modifier.fillMaxWidth(), enabled = code.length == 6, loading = busy)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFFFF4D6)).padding(12.dp)) {
                    Text("Never share this code. Landlordspaces support will never ask you for it.", fontSize = 13.sp, color = Color(0xFF5C4400))
                }
                OutlinedButton({ send() }, Modifier.fillMaxWidth().height(50.dp), enabled = wait == 0 && !busy, shape = RoundedCornerShape(25.dp)) {
                    Text(if (wait > 0) "Send a new code (${wait}s)" else "Send a new code", color = if (wait > 0) Color(0xFF94A3A0) else Color(0xFF087D59), fontWeight = FontWeight.SemiBold)
                }
                Text("Check spam or promotions too.", fontSize = 12.5.sp, color = Color(0xFF6B7A74))
                TextButton(onLater) { Text("I'll do it later", color = Color(0xFF6B7A74)) }
            }
        }
    }
}

/** Forgot password in the app: the code from the email, then the new password. Same answer whether or not the address has an account. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResetCodeSheet(email: String, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var wait by remember { mutableIntStateOf(60) }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }
    fun go() {
        error = ""
        if (code.length != 6) { error = "Enter the 6-digit code from the email."; return }
        if (pw.length < 8 || !pw.any { it.isLetter() } || !pw.any { it.isDigit() }) { error = "Password must be at least 8 characters and include letters and numbers."; return }
        if (pw != pw2) { error = "The two passwords do not match."; return }
        busy = true
        scope.launch {
            online { Api.request("POST", "/auth/reset/code", JSONObject().put("email", email.trim()).put("code", code).put("password", pw)) }
                .onSuccess { onClose(it.optString("message", "Password updated. Sign in with your new password.")) }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }
    ModalBottomSheet(onDismissRequest = { onClose("") }, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(bottom = 28.dp).imePadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Reset your password", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF111A16))
            Text("If $email has an account, we emailed it a 6-digit code. Enter it below with your new password.", fontSize = 14.sp, color = Color(0xFF4A5A54))
            CodeBoxes(code, { code = it }, 6, false, error.isNotEmpty() && code.length < 6)
            LsField(pw, { pw = it }, "New password", icon = Icons.Outlined.Lock, password = true)
            LsField(pw2, { pw2 = it }, "Confirm new password", icon = Icons.Outlined.Lock, password = true)
            if (error.isNotEmpty()) Text(error, color = Color(0xFFB42318), fontSize = 14.sp)
            PrimaryButton("Set new password", { go() }, Modifier.fillMaxWidth(), loading = busy)
            TextButton({
                if (wait == 0) { wait = 60; scope.launch { online { Api.request("POST", "/auth/forgot", JSONObject().put("email", email.trim())) } } }
            }, enabled = wait == 0, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (wait > 0) "Send a new code (${wait}s)" else "Send a new code", color = if (wait > 0) Color(0xFF94A3A0) else Color(0xFF087D59))
            }
        }
    }
}

data object EmailVerifyRoute : Screen

/** Asked once per app run, right after sign-in or sign-up, when the email address is not verified yet. */
object EmailGate { @Volatile var asked = false }
