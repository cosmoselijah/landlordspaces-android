package com.landlordspaces.app

// v3.30.0: the last web fallbacks on Profile and Security are now native (website phase 626 API):
//   * Profile: change or remove the profile photo (re-encoded by the website, location data stripped); Verification opens natively
//   * Security: change or set the password (other devices are signed out, this phone stays in), two-step sign-in on/off,
//     new backup codes. Backup codes are shown once and never stored on the phone.

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Profile photo: shows the current photo with Change / Remove. The website re-encodes the picture before it is shown. */
@Composable
fun ProfilePhotoCard(repo: Repo, photo0: String, name: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember(photo0) { mutableStateOf(photo0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var good by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u: Uri? ->
        if (u == null) return@rememberLauncherForActivityResult
        busy = true; note = ""
        scope.launch {
            val f = withContext(Dispatchers.IO) { runCatching {
                val mime = ctx.contentResolver.getType(u) ?: "image/jpeg"
                val ext = when (mime) { "image/png" -> ".png"; "image/webp" -> ".webp"; else -> ".jpg" }
                val tmp = java.io.File(ctx.cacheDir, "avatar_" + System.nanoTime() + ext)
                ctx.contentResolver.openInputStream(u)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                Pair(tmp, mime) }.getOrNull() }
            if (f == null) { good = false; note = "That photo could not be read. Try another."; busy = false; return@launch }
            online { repo.uploadPhoto(f.first, f.second) }
                .onSuccess { photo = it.str("photo"); good = true; note = it.str("message").ifEmpty { "Profile photo updated." } }
                .onFailure { good = false; note = friendly(it) }
            f.first.delete(); busy = false
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(76.dp).clip(CircleShape).background(Brand.Primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            if (photo.isNotEmpty() && !photo.endsWith(".svg")) AsyncImage(img(photo), "Profile photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Text(name.trim().take(1).uppercase().ifEmpty { "?" }, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Brand.Primary)
            if (busy) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Profile photo", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ pick.launch("image/*") }, enabled = !busy) { Text(if (photo.isEmpty()) "Add photo" else "Change") }
                if (photo.isNotEmpty()) TextButton({
                    busy = true; note = ""
                    scope.launch { online { repo.removePhoto() }.onSuccess { photo = ""; good = true; note = it.str("message") }.onFailure { good = false; note = friendly(it) }; busy = false }
                }, enabled = !busy) { Text("Remove", color = Brand.Danger) }
            }
        }
    }
    if (note.isNotEmpty()) Text(note, color = if (good) Brand.Primary else Brand.Danger, fontSize = 13.sp)
}

/** Password and two-step sign-in, with every step answered by the website. */
@Composable
fun SecurityNativeSection(repo: Repo) {
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<JSONObject?>(null) }
    var err by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sheet by remember { mutableStateOf("") } // password | setup | disable | backup
    var codes by remember { mutableStateOf<List<String>>(emptyList()) }
    fun load() { scope.launch { online { repo.security() }.onSuccess { st = it; err = "" }.onFailure { err = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val s = st
    Text("Password and two-step sign-in", fontWeight = FontWeight.Bold, fontSize = 17.sp)
    if (s == null) { if (err.isNotEmpty()) { Text(err, color = Brand.Danger, fontSize = 13.sp); OutlineButton("Try again", { load() }, Modifier.fillMaxWidth()) } else LinearProgressIndicator(Modifier.fillMaxWidth()); return }
    val hasPw = s.optBoolean("has_password"); val on = s.optBoolean("two_factor")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, shadowElevation = 1.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Password, null, tint = Brand.Primary); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Password", fontWeight = FontWeight.SemiBold)
                    Text(if (hasPw) "Changing it signs out every other device." else "You sign in with Google. Set a password to sign in with your email too.", color = Brand.Muted, fontSize = 12.sp)
                }
            }
            OutlineButton(if (hasPw) "Change password" else "Set a password", { sheet = "password" }, Modifier.fillMaxWidth())
        }
    }
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, shadowElevation = 1.dp) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.VerifiedUser, null, tint = if (on) Brand.Primary else Brand.Muted); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Two-step sign-in · " + if (on) "On" else "Off", fontWeight = FontWeight.SemiBold)
                    Text(if (on) "A code from your authenticator app is needed each time you sign in." else "Add a code from an authenticator app (Google Authenticator, Microsoft Authenticator, Authy) to every sign-in.", color = Brand.Muted, fontSize = 12.sp)
                }
            }
            if (on) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ sheet = "backup" }, Modifier.weight(1f)) { Text("New backup codes") }
                    OutlinedButton({ sheet = "disable" }, Modifier.weight(1f)) { Text("Turn off", color = Brand.Danger) }
                }
            } else PrimaryButton("Turn on two-step sign-in", { sheet = "setup" }, Modifier.fillMaxWidth())
        }
    }
    if (note.isNotEmpty()) Text(note, color = Brand.Primary, fontSize = 13.sp)
    val done: (String) -> Unit = { m -> sheet = ""; note = m; load() }
    when (sheet) {
        "password" -> PasswordDialog(repo, hasPw, { sheet = "" }, done)
        "setup" -> TwoFaSetupDialog(repo, { sheet = ""; load() }) { m, c -> sheet = ""; note = m; codes = c; load() }
        "disable" -> PasswordCodeDialog(repo, hasPw, { sheet = "" }, done)
        "backup" -> NewCodesDialog(repo, hasPw, { sheet = "" }) { m, c -> sheet = ""; note = m; codes = c }
    }
    if (codes.isNotEmpty()) BackupCodesDialog(codes) { codes = emptyList() }
}

@Composable
private fun PasswordDialog(repo: Repo, hasPw: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var cur by remember { mutableStateOf("") }; var pw by remember { mutableStateOf("") }; var pw2 by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf("") }
    val strong = pw.length >= 8 && pw.any { it.isLetter() } && pw.any { it.isDigit() }
    AlertDialog(onDismissRequest = { if (!busy) onClose() },
        title = { Text(if (hasPw) "Change password" else "Set a password") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasPw) LsField(cur, { cur = it }, "Current password", password = true)
                LsField(pw, { pw = it }, "New password", password = true)
                LsField(pw2, { pw2 = it }, "Repeat new password", password = true)
                Text("At least 8 characters, with letters and numbers. Every other device will be signed out; this phone stays signed in.", color = Brand.Muted, fontSize = 12.sp)
                if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({
            if (!strong) { msg = "New password must be 8+ characters with letters and numbers."; return@TextButton }
            if (pw != pw2) { msg = "The two new passwords do not match."; return@TextButton }
            busy = true; msg = ""
            scope.launch { online { repo.changePassword(cur, pw, pw2) }.onSuccess { onDone(it.str("message")) }.onFailure { msg = friendly(it) }; busy = false }
        }, enabled = !busy && pw.isNotEmpty() && (!hasPw || cur.isNotEmpty())) { Text(if (busy) "Saving…" else "Save") } },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel") } })
}

@Composable
private fun TwoFaSetupDialog(repo: Repo, onClose: () -> Unit, onOn: (String, List<String>) -> Unit) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var setup by remember { mutableStateOf<JSONObject?>(null) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.twoFaBegin() }.onSuccess { setup = it }.onFailure { msg = friendly(it) } }
    val qr = remember(setup) { runCatching { val d = setup?.str("qr").orEmpty().substringAfter("base64,", ""); if (d.isEmpty()) null else Base64.decode(d, Base64.DEFAULT).let { BitmapFactory.decodeByteArray(it, 0, it.size) } }.getOrNull() }
    val cancel = { scope.launch { runCatching { withContext(Dispatchers.IO) { repo.twoFaCancel() } } }; onClose() }
    AlertDialog(onDismissRequest = { if (!busy) cancel() },
        title = { Text("Turn on two-step sign-in") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val s = setup
                if (s == null) { if (msg.isEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth()) }
                else {
                    Text("1. Add Landlordspaces to your authenticator app: open it from the button, scan the code from another phone, or type the key.", fontSize = 13.sp)
                    OutlinedButton({
                        try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(s.str("uri")))) }
                        catch (e: ActivityNotFoundException) { msg = "No authenticator app found on this phone. Install one, or type the key below into it." }
                    }, Modifier.fillMaxWidth()) { Text("Open authenticator app") }
                    qr?.let { Image(it.asImageBitmap(), "QR code for your authenticator app", Modifier.size(180.dp).align(Alignment.CenterHorizontally)) }
                    Text("Key", color = Brand.Muted, fontSize = 12.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.str("secret"), fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton({ clip.setText(AnnotatedString(s.str("secret").replace(" ", ""))); msg = "" }) { Text("Copy") }
                    }
                    Text("2. Enter the 6-digit code your app shows.", fontSize = 13.sp)
                    LsField(code, { code = it.filter { c -> c.isDigit() }.take(6) }, "6-digit code", keyboard = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                }
                if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({
            busy = true; msg = ""
            scope.launch {
                online { repo.twoFaEnable(code) }.onSuccess { r ->
                    val a = r.optJSONArray("backup_codes"); onOn(r.str("message"), (0 until (a?.length() ?: 0)).map { a!!.getString(it) })
                }.onFailure { msg = friendly(it) }
                busy = false
            }
        }, enabled = !busy && setup != null && code.length == 6) { Text(if (busy) "Checking…" else "Turn on") } },
        dismissButton = { TextButton({ cancel() }, enabled = !busy) { Text("Cancel") } })
}

@Composable
private fun PasswordCodeDialog(repo: Repo, hasPw: Boolean, onClose: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }; var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { if (!busy) onClose() },
        title = { Text("Turn off two-step sign-in?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your account will be easier to break into. Confirm with your password and a current code (or a backup code).", fontSize = 13.sp)
                if (hasPw) LsField(pw, { pw = it }, "Password", password = true)
                LsField(code, { code = it.trim().take(16) }, "Code or backup code")
                if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({
            busy = true; msg = ""
            scope.launch { online { repo.twoFaDisable(pw, code) }.onSuccess { onDone(it.str("message")) }.onFailure { msg = friendly(it) }; busy = false }
        }, enabled = !busy && code.isNotEmpty() && (!hasPw || pw.isNotEmpty())) { Text("Turn off", color = Brand.Danger) } },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel") } })
}

@Composable
private fun NewCodesDialog(repo: Repo, hasPw: Boolean, onClose: () -> Unit, onCodes: (String, List<String>) -> Unit) {
    val scope = rememberCoroutineScope()
    var pw by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }; var msg by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = { if (!busy) onClose() },
        title = { Text("New backup codes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Your old backup codes will stop working.", fontSize = 13.sp)
                if (hasPw) LsField(pw, { pw = it }, "Password", password = true)
                if (msg.isNotEmpty()) Text(msg, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = { TextButton({
            busy = true; msg = ""
            scope.launch {
                online { repo.twoFaBackup(pw) }.onSuccess { r -> val a = r.optJSONArray("backup_codes"); onCodes(r.str("message"), (0 until (a?.length() ?: 0)).map { a!!.getString(it) }) }.onFailure { msg = friendly(it) }
                busy = false
            }
        }, enabled = !busy && (!hasPw || pw.isNotEmpty())) { Text("Create") } },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel") } })
}

/** Shown once. The codes are not kept on the phone. */
@Composable
private fun BackupCodesDialog(codes: List<String>, onClose: () -> Unit) {
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = {},
        title = { Text("Save your backup codes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Each code works once if you lose your phone. They are shown only now and are not kept in the app.", fontSize = 13.sp)
                codes.chunked(2).forEach { row -> Row(Modifier.fillMaxWidth()) { row.forEach { Text(it, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)) } } }
                OutlinedButton({ clip.setText(AnnotatedString(codes.joinToString("\n"))); copied = true }, Modifier.fillMaxWidth()) { Text(if (copied) "Copied" else "Copy all") }
            }
        },
        confirmButton = { TextButton({ onClose() }) { Text("I've saved them") } })
}

/** Wallet → Fund escrow → Reservation deposit: the Rent/Buy list opens with this prompt. A reservation is paid on the listing's own
 *  Reserve sheet, through the same Wallet / Split-Pay / Card confirmation as Book a Pro. */
@Composable
fun ReserveHintBanner(market: String, onSwitch: () -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.padding(horizontal = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Brand.Ink, shadowElevation = 6.dp) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EventAvailable, null, tint = Color.White); Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Pick a property to reserve", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Open a home and tap Reserve. You pay from your wallet, Split-Pay or card, and the deposit is held in escrow.", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                TextButton(onSwitch, contentPadding = PaddingValues(0.dp)) { Text(if (market == "sell") "Showing homes for sale · show rentals" else "Showing rentals · show homes for sale", color = Color(0xFF8FE3C4), fontSize = 12.sp) }
            }
            IconButton(onClose) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
        }
    }
}
