package com.landlordspaces.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.30.18: the pieces of the Verification screen. The server decides everything shown here; the phone only asks and shows. */

private val Gold = Color(0xFFE9C46A)

internal suspend fun receiptPdf(ctx: Context, s: Session, ref: String): String = savePdf(ctx, s, "/verification/receipts/" + java.net.URLEncoder.encode(ref, "UTF-8") + ".pdf", "Landlordspaces-receipt-$ref.pdf")

/** The membership card of an active badge. */
@Composable
internal fun MemberCard(c: JSONObject, auto: JSONObject, onAuto: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(16.dp); val rule = Gold.copy(alpha = 0.5f); val soft = Color(0xFFD5ECE8)
    Column(Modifier.fillMaxWidth().clip(shape).background(Brand.Primary).background(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.13f), Color.Transparent), center = androidx.compose.ui.geometry.Offset(1000f, 0f), radius = 900f)).border(1.5.dp, Gold, shape).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(60.dp).border(1.5.dp, Gold, CircleShape).padding(4.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFFBE8B0), Color(0xFFD9A521)))), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.WorkspacePremium, null, Modifier.size(30.dp), tint = Color(0xFF5B3D00)) }
            Column(Modifier.weight(1f)) {
                Text("Landlordspaces · Active", color = Color(0xFFFDE9B5), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Text(c.str("tier"), color = Color.White, fontSize = 22.sp, lineHeight = 27.sp, fontWeight = FontWeight.ExtraBold)
                Text(c.str("holder"), color = Color(0xFFE6F4F2), fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
        Fact("Certificate number", c.str("certificate").ifEmpty { "Not issued yet" }, soft)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Fact("Active plan", c.str("plan"), soft, Modifier.weight(1f)); Fact("Verified", shortDate(c.str("verified_on")).ifEmpty { "Not recorded" }, soft, Modifier.weight(1f)); Fact("Expires", if (c.str("expires_on").isEmpty()) "Never" else shortDate(c.str("expires_on")), soft, Modifier.weight(1f))
        }
        if (!c.isNull("days_left")) {
            val left = c.optInt("days_left")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("$left day${if (left == 1) "" else "s"} remaining", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) { Box(Modifier.fillMaxHeight().fillMaxWidth((c.optInt("percent_left", 100) / 100f).coerceIn(0.02f, 1f)).clip(CircleShape).background(Gold)) }
            }
        } else if (c.optBoolean("awarded")) Text("Awarded by Landlordspaces, with no end date.", color = Color(0xFFE6F4F2), fontSize = 13.5.sp)
        if (auto.optBoolean("possible")) {
            val on = auto.optBoolean("on")
            Box(Modifier.fillMaxWidth().height(1.dp).background(rule))
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch) { onAuto(it) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Auto-renew", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(if (on) "${auto.str("amount_text")} from your wallet, ${auto.optInt("days_before")} days before it ends" else "Off. We remind you before it ends.", color = Color(0xFFE6F4F2), fontSize = 13.sp, lineHeight = 17.sp)
                }
                Spacer(Modifier.width(12.dp))
                Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Gold, checkedThumbColor = Color.White, uncheckedTrackColor = Color.White.copy(alpha = 0.3f), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent))
            }
        }
    }
}
@Composable
private fun Fact(label: String, value: String, soft: Color, modifier: Modifier = Modifier) = Column(modifier) { Text(label, color = soft, fontSize = 12.sp); Text(value, color = Color.White, fontSize = 14.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold) }

/** Certificate, receipts, extend, public display. */
@Composable
internal fun BadgeActions(m: JSONObject, busy: Boolean, certificate: () -> Unit, open: (String) -> Unit) {
    val n = m.optJSONArray("receipts")?.length() ?: 0; val dis = m.optJSONArray("display").objects(); val ren = m.optJSONObject("renew") ?: JSONObject()
    val a = listOf(
        Act(Icons.Outlined.Download, "Download certificate", if (busy) "Downloading…" else "Numbered PDF") { if (!busy) certificate() },
        Act(Icons.Outlined.ReceiptLong, "Subscription receipts", when (n) { 0 -> "None yet"; 1 -> "1 receipt"; else -> "$n receipts" }) { open("receipts") },
        Act(Icons.Outlined.Autorenew, "Extend or renew", if (ren.str("expires_on").isEmpty()) "No end date" else if (ren.optBoolean("window_open")) "Window open now" else "Add more time") { open("extend") },
        Act(Icons.Outlined.Visibility, "Manage public display", if (dis.isEmpty()) "Nothing on file" else "${dis.count { it.optBoolean("on") }} of ${dis.size} shown") { open("display") })
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        a.chunked(2).forEach { pair -> Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { x -> Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 104.dp).clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable(role = Role.Button) { x.go() }.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(x.icon, null, Modifier.size(24.dp), tint = Brand.Primary)
                Column { Text(x.title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 18.sp, color = Brand.Ink); Text(x.sub, fontSize = 12.5.sp, color = Brand.Muted) }
            } }
        } }
    }
}
private class Act(val icon: ImageVector, val title: String, val sub: String, val go: () -> Unit)

@Composable
internal fun PerksPanel(title: String, perks: List<JSONObject>) = SolidPanel(Modifier.fillMaxWidth(), 16.dp) {
    Text(title, fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 17.sp)
    perks.forEach { p -> Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(when (p.str("icon")) { "badge" -> Icons.Outlined.Verified; "bolt" -> Icons.Outlined.Bolt; "chart" -> Icons.Outlined.TrendingUp; "shield" -> Icons.Outlined.Shield; "file" -> Icons.Outlined.Description; else -> Icons.Outlined.Lock }, null, Modifier.size(22.dp), tint = Brand.Primary)
        Column(Modifier.weight(1f)) { Text(p.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 14.5.sp); Text(p.str("text"), fontSize = 13.sp, lineHeight = 18.sp, color = Glass.Text2) }
    } }
}

/** Where a member without an active badge stands. */
@Composable
internal fun StateCard(j: JSONObject) {
    val state = j.str("state"); val warm = listOf(Color(0xFF7A4A00), Color(0xFFA85A06))
    val (title, sub, grad) = when (state) {
        "pending" -> Triple("Being checked", "Our team is reviewing what you sent. We will notify you when it is done.", listOf(Color(0xFF7A4F00), Color(0xFF9A6410)))
        "rejected" -> Triple("Not approved", j.str("reason").ifEmpty { "Your last request was not approved. You can apply again." }, listOf(Color(0xFF8E1F1F), Color(0xFFB42318)))
        "expired" -> Triple("Your badge has ended", if (j.str("grace").isNotEmpty()) "You keep it until " + shortDate(j.str("grace")) + ". Renew before then or it is removed." else "Renew to show your badge again.", warm)
        "attention" -> Triple("Needs attention", j.str("reason").ifEmpty { "Something on your account needs updating first." }, warm)
        else -> Triple("Not verified yet", "The badge shows buyers and tenants that Landlordspaces checked who you are.", listOf(Brand.Deep, Brand.Forest))
    }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.linearGradient(grad)).padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(when (state) { "pending" -> Icons.Outlined.HourglassTop; "rejected" -> Icons.Outlined.ErrorOutline; else -> Icons.Outlined.Shield }, null, Modifier.size(36.dp), tint = Color.White)
        Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 21.sp); Text(sub, color = Color.White, fontSize = 13.5.sp, lineHeight = 19.sp) }
    }
}

/** How long and how to pay. [o] is the server's offer; [blocked] says what must be done first, then the button leads there. */
@Composable
internal fun BadgePay(repo: Repo, o: JSONObject, cta: String, agree: String, blocked: String = "", onBlocked: () -> Unit = {}, onDone: (String) -> Unit) {
    val g = LocalGc.current; val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val terms = o.optJSONArray("terms").objects()
    if (terms.isEmpty()) { Text("We cannot show a price in your currency yet. Please contact support.", color = g.muted, fontSize = 14.sp); return }
    var term by remember { mutableIntStateOf((terms.firstOrNull { it.optInt("months") == 12 } ?: terms.last()).optInt("months")) }
    var how by remember { mutableStateOf("") }
    var ok by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf("") }
    val t = terms.firstOrNull { it.optInt("months") == term } ?: terms.last()
    val ways = t.optJSONArray("ways").strings()
    if (how !in ways) how = ways.firstOrNull() ?: ""
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            terms.forEach { x -> val on = x.optInt("months") == term; val sh = RoundedCornerShape(12.dp)
                Column(Modifier.weight(1f).fillMaxHeight().clip(sh).background(if (on && blocked.isEmpty()) g.focus.copy(alpha = 0.12f) else g.cell).border(if (on && blocked.isEmpty()) 2.dp else 1.dp, if (on && blocked.isEmpty()) g.focus else g.cellLine, sh)
                    .selectable(on, enabled = blocked.isEmpty() && !busy, role = Role.RadioButton) { term = x.optInt("months"); err = "" }.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(x.str("label"), color = g.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (x.optDouble("price", 0.0) > 0) x.str("price_text") else "Free", color = g.ink, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold)
                    Text(if (x.str("ends").isNotEmpty()) "Until " + shortDate(x.str("ends")) else if (x.str("save").isNotEmpty()) "Save " + x.str("save") else "One payment", color = g.muted, fontSize = 11.5.sp, lineHeight = 15.sp)
                } }
        }
        if (blocked.isNotEmpty()) { Text(blocked, color = g.muted, fontSize = 14.sp, lineHeight = 20.sp); PrimaryButton(cta, onBlocked, Modifier.fillMaxWidth()); return@Column }
        ways.forEach { w -> val on = w == how; val sh = RoundedCornerShape(12.dp)
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).clip(sh).background(g.cell).border(if (on) 2.dp else 1.dp, if (on) g.focus else g.cellLine, sh).selectable(on, enabled = !busy, role = Role.RadioButton) { how = w }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(when (w) { "wallet" -> Icons.Outlined.AccountBalanceWallet; "split" -> Icons.Outlined.CallSplit; else -> Icons.Outlined.CreditCard }, null, Modifier.size(20.dp), tint = g.link); Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(when (w) { "wallet" -> "Wallet"; "split" -> "Split-Pay"; else -> "Card, bank transfer or USSD" }, color = g.ink, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(when (w) { "wallet" -> "You have " + o.str("available_text"); "split" -> t.str("from_wallet_text") + " from wallet, " + t.str("rest_text") + " by card or bank"; else -> "Paid securely through Flutterwave" }, color = g.muted, fontSize = 12.5.sp, lineHeight = 17.sp)
                }
                RadioButton(on, null, colors = RadioButtonDefaults.colors(selectedColor = g.focus, unselectedColor = g.muted))
            } }
        if (ways.isEmpty()) Text("Card payments are not available right now and your wallet holds ${o.str("available_text")}. Add money to your wallet first.", color = g.muted, fontSize = 14.sp, lineHeight = 20.sp)
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(ok, role = Role.Checkbox) { ok = it }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(ok, null, colors = CheckboxDefaults.colors(checkedColor = Color(0xFF0F766E), uncheckedColor = g.muted)); Spacer(Modifier.width(10.dp)); Text(agree, color = g.muted, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f))
        }
        if (err.isNotEmpty()) Text(err, color = g.bad, fontSize = 13.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold)
        PrimaryButton(if (cta == "Pay") "Pay " + t.str("price_text") else cta, {
            if (!busy) { busy = true; err = ""; scope.launch {
                online { repo.session.fresh("POST", "/verification/pay", JSONObject().put("term", term).put("how", how)) }
                    .onSuccess { r -> if (r.str("url").isNotEmpty()) openTab(ctx, r.str("url")); onDone(r.str("message")) }.onFailure { err = friendly(it) }
                busy = false } }
        }, Modifier.fillMaxWidth(), enabled = ok && how.isNotEmpty(), loading = busy)
    }
}

/** A sheet of its own words and buttons on the app's one frosted card. */
@Composable
private fun BadgeSheet(title: String, text: String, icon: ImageVector, onClose: () -> Unit, close: String = "Close", content: @Composable ColumnScope.() -> Unit) = if (LocalNoWindow.current) BadgeSheetCard(title, text, icon, onClose, close, content) else GlassWindow(false, onClose) { BadgeSheetCard(title, text, icon, onClose, close, content) }
/** True only in the design pictures, where a separate window cannot be captured. */
internal val LocalNoWindow = staticCompositionLocalOf { false }

@Composable
private fun BadgeSheetCard(title: String, text: String, icon: ImageVector, onClose: () -> Unit, close: String, content: @Composable ColumnScope.() -> Unit) {
    val g = LocalGc.current; val sh = RoundedCornerShape(16.dp)
    Box(Modifier.widthIn(max = 440.dp).fillMaxWidth().clip(sh).background(g.card).border(1.dp, g.line, sh).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) { }) {
        Column(Modifier.fillMaxWidth().verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(g.tint(false)), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(24.dp), tint = g.link) }
            Spacer(Modifier.height(12.dp)); Text(title, color = g.ink, fontSize = 19.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (text.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Text(text, color = g.muted, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center) }
            Spacer(Modifier.height(16.dp)); content()
            Box(Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onClose() }, contentAlignment = Alignment.Center) { Text(close, color = g.muted, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
internal fun ExtendSheet(repo: Repo, r: JSONObject, docsUntil: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    val last = r.optJSONArray("terms").objects().lastOrNull()?.str("ends").orEmpty()
    BadgeSheet("Extend or renew", r.str("note") + if (docsUntil.isNotEmpty() && last > docsUntil) " Your documents need checking again by " + shortDate(docsUntil) + ", whichever term you choose." else "", Icons.Outlined.Autorenew, onClose, if (r.optBoolean("possible")) "Not now" else "Close") {
        if (r.optBoolean("possible")) BadgePay(repo, r, "Pay", "I understand the badge can be removed if the rules are broken.", onDone = onDone)
    }
}

@Composable
internal fun ReceiptsSheet(repo: Repo, rows: List<JSONObject>, awarded: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); var busy by remember { mutableStateOf("") }; var said by remember { mutableStateOf("") }
    BadgeSheet("Subscription receipts", if (rows.isEmpty()) (if (awarded) "Your badge was awarded by Landlordspaces, so there is no payment to show." else "There are no badge payments on your account yet.") else "", Icons.Outlined.ReceiptLong, onClose) {
        val g = LocalGc.current
        rows.forEach { r ->
            HorizontalDivider(color = g.cellLine)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Column(Modifier.weight(1f)) { Text(r.str("title"), color = g.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp); Text(shortDate(r.str("date")) + " · " + r.str("method"), color = g.muted, fontSize = 12.5.sp, lineHeight = 17.sp); Text(r.str("ref"), color = g.muted, fontSize = 12.sp) }
                Spacer(Modifier.width(10.dp)); Column(horizontalAlignment = Alignment.End) { Text(r.str("amount_text"), color = g.ink, fontWeight = FontWeight.Bold, fontSize = 14.5.sp); Text(r.str("status_text"), color = g.muted, fontSize = 12.5.sp) }
            }
            Row(Modifier.fillMaxWidth()) {
                TextButton({ if (busy.isEmpty()) { busy = r.str("ref"); scope.launch { said = receiptPdf(ctx, repo.session, r.str("ref")); busy = "" } } }) { Text(if (busy == r.str("ref")) "Downloading…" else "Open or print", color = g.link, fontWeight = FontWeight.Bold) }
                TextButton({ runCatching { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Landlordspaces receipt ${r.str("ref")}: ${r.str("share")}"), "Share receipt")) } }) { Text("Share", color = g.link, fontWeight = FontWeight.Bold) }
            }
        }
        if (said.isNotEmpty()) Text(said, color = g.muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun DisplaySheet(repo: Repo, first: List<JSONObject>, onClose: () -> Unit) {
    val scope = rememberCoroutineScope(); var rows by remember { mutableStateOf(first) }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf("") }
    BadgeSheet("Manage public display", if (rows.isEmpty()) "There is no registration or licence number on your account. It is added when our team checks a document that carries one." else "Choose what visitors see on your public profile. Your certificate still carries these numbers.", Icons.Outlined.Visibility, onClose, "Done") {
        val g = LocalGc.current
        rows.forEach { r -> val on = r.optBoolean("on")
            HorizontalDivider(color = g.cellLine)
            Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).toggleable(on, enabled = !busy, role = Role.Switch) { v -> busy = true; err = ""; scope.launch {
                online { repo.session.fresh("POST", "/verification/display", JSONObject().put("key", r.str("key")).put("on", v)) }.onSuccess { rows = it.optJSONArray("display").objects() }.onFailure { err = friendly(it) }; busy = false } }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(r.str("label"), color = g.ink, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp); Text(r.str("value"), color = g.muted, fontSize = 13.sp) }
                Spacer(Modifier.width(12.dp)); Switch(on, null, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF0F766E), checkedThumbColor = Color.White, uncheckedTrackColor = Color(0xFF94A3B8), uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent, disabledUncheckedTrackColor = Color(0xFF94A3B8), disabledUncheckedThumbColor = Color.White))
            }
        }
        if (err.isNotEmpty()) Text(err, color = g.bad, fontSize = 13.5.sp)
    }
}

/** Confirms the phone number with a one-time code. The code is made and checked by the server only. */
@Composable
internal fun PhoneSheet(repo: Repo, p: JSONObject, openProfile: () -> Unit, onClose: () -> Unit, onDone: (String) -> Unit) {
    val scope = rememberCoroutineScope(); val number = p.str("number")
    var sent by remember { mutableStateOf<JSONObject?>(null) }; var code by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var err by remember { mutableStateOf("") }; var wait by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(wait) { if (wait > 0) { delay(1000); wait-- } }
    LaunchedEffect(sent) { if (sent != null) { delay(150); runCatching { focus.requestFocus() } } }
    fun send() { if (busy) return; busy = true; err = ""; scope.launch { online { repo.session.fresh("POST", "/verification/phone/send", JSONObject()) }.onSuccess { sent = it; code = ""; wait = 60 }.onFailure { err = friendly(it) }; busy = false } }
    fun check(c: String) { if (busy || c.length != 6) return; busy = true; err = ""; scope.launch { online { repo.session.fresh("POST", "/verification/phone/verify", JSONObject().put("code", c)) }.onSuccess { onDone(it.str("message")) }.onFailure { err = friendly(it); code = "" }; busy = false } }
    val s = sent
    when {
        !p.optBoolean("valid") -> GlassAction("Confirm your phone number", if (number.isEmpty()) "Add your phone number first, with its country code." else "Save your number with its country code first, for example +234 803 000 0000.", if (number.isEmpty()) "Add my number" else "Edit my number", { onClose(); openProfile() }, onClose, icon = Icons.Outlined.Phone)
        !p.optBoolean("can_send") -> GlassAction("Confirm your phone number", "Phone codes are not switched on for Landlordspaces yet, so $number cannot be confirmed today. Your badge does not depend on it.", "OK", onClose, onClose, icon = Icons.Outlined.Phone, cancel = "Close")
        s == null -> GlassAction("Confirm your phone number", "We send a 6-digit code to $number.", "Send the code", { send() }, onClose, icon = Icons.Outlined.Phone, busy = busy, error = err)
        else -> GlassAction("Enter the code", "We sent it " + (if (s.str("channel") == "whatsapp") "on WhatsApp" else "by text message") + " to " + s.str("masked").ifEmpty { number } + ". It works for ${s.optInt("expires_min", 10)} minutes.", "Confirm", { check(code) }, onClose, icon = Icons.Outlined.Phone, busy = busy, error = err, enabled = code.length == 6) {
            GlassBoxes(code, { v -> val was = code; code = v; if (v.length == 6 && v != was) check(v) }, 6, false, err.isNotEmpty() && code.isEmpty(), !busy, "6-digit code", focus) { check(code) }
            TextButton({ send() }, enabled = wait == 0 && !busy) { Text(if (wait > 0) "Send a new code (${wait}s)" else "Send a new code", color = LocalGc.current.link, fontWeight = FontWeight.SemiBold) }
        }
    }
}
