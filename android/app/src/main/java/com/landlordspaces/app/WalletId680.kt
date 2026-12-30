package com.landlordspaces.app

// v3.35.0 (website phase 685): two separate checks. The NIN confirms who the member is (KYC). The BVN activates the wallet. Each has its own screen, consent
// and status, and neither asks for the other. The website runs the check and decides the status; the app only shows it. The app does not keep the numbers:
// they live only in their screen until they are sent.

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID


data object WalletIdRoute : Screen // the BVN screen
data object IdCentreRoute : Screen
data object IdNinRoute : Screen
data object IdCompanyRoute : Screen

/** On the wallet: what is needed, and one button. */
@Composable
internal fun WalletIdCard(rule: JSONObject?) {
    if (rule?.optBoolean("need") != true) return
    val wait = rule.optBoolean("waiting")
    Card621(Modifier) { // v3.36.0: what the wallet is for and what to do, in steps
        Column(Modifier.fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (wait) "Wallet review in progress" else "Activate your wallet", color = Brand.Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
            Text(if (wait) "We are reviewing your details. You do not need to do anything now. We will notify you when your wallet is ready." else "Use it to add money, pay safely, save for rent and withdraw to your bank.", color = Brand.Muted, fontSize = 14.5.sp, lineHeight = 21.sp)
            if (!wait) listOf("Confirm your first and last name", "Enter your 11-digit BVN", "Start using your wallet").forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Text("${i + 1}", color = Brand.Primary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
                    Text(t, color = Brand.Ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                }
            }
            PrimaryButton(if (wait) "See the status" else "Activate my wallet", { Nav621.open(WalletIdRoute) }, Modifier.fillMaxWidth())
            Text(if (wait) "You can still receive money while we complete it." else "Any money you already have here is safe. You can use it after activation.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

// ---------------------------------------------------------------- shared pieces
@Composable
private fun NoShots() { val ctx = LocalContext.current; DisposableEffect(Unit) { val w = (ctx as? Activity)?.window; w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE); onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } } } // no screenshots of ID numbers

private fun toneOf(t: String, plain: Pair<Color, Color>) = when (t) { "ok" -> Brand.SuccessSoft to Color(0xFF166534); "bad" -> Color(0xFFFEE2E2) to Brand.Danger; "warn" -> Brand.WarnSoft to Color(0xFF92400E); else -> plain }

@Composable
private fun StatusPill(label: String, look: Pair<Color, Color>) = Row(Modifier.clip(RoundedCornerShape(99.dp)).background(look.first).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(look.second)); Text(label, color = look.second, fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun Tag85(text: String, gold: Boolean = false) = Text(text, color = if (gold) Color(0xFF92400E) else Brand.PrimaryDark, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (gold) Brand.WarnSoft else Brand.MintSoft).padding(horizontal = 11.dp, vertical = 4.dp))

@Composable
private fun Note85(icon: ImageVector, text: String) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.MintSoft).padding(14.dp), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
    Icon(icon, null, Modifier.size(20.dp), tint = Brand.Primary); Text(text, color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp)
}

@Composable
private fun Badge85(icon: ImageVector, done: Boolean) = Box(Modifier.size(92.dp), contentAlignment = Alignment.Center) {
    Box(Modifier.size(80.dp).clip(RoundedCornerShape(22.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(44.dp), tint = Brand.Primary) }
    if (done) Box(Modifier.align(Alignment.BottomEnd).size(30.dp).clip(CircleShape).background(Color.White).padding(3.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = Color.White) }
}

@Composable
private fun Line85(label: String, value: String) = Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(label, color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(value, color = Brand.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, modifier = Modifier.weight(1.3f)) }

/** Loads the two statuses. Every screen here reads the same answer, so they always agree. */
private class Centre85(val repo: Repo, d0: JSONObject?) { var d by mutableStateOf(d0); var error by mutableStateOf("")
    suspend fun load() { online { repo.session.fresh("GET", "/verification/centre") }.onSuccess { d = it.optJSONObject("centre") ?: d; error = if (d == null) "This page is not available right now. Please try again." else "" }.onFailure { if (d == null) error = friendly(it) } } }

// ---------------------------------------------------------------- the Verification Centre: two cards, no numbers
@Composable
fun IdCentreScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    val scope = rememberCoroutineScope(); val c = remember { Centre85(repo, d0) }; fun load() { if (d0 == null) scope.launch { c.load() } }
    LaunchedEffect(Refresh6.tick) { load() }
    ScreenTemplate("Verification Centre", onBack, false, { load() }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brand.Header).padding(20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("Two separate checks", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.semantics { heading() })
            Text("Manage your identity and wallet verification independently.", color = Color(0xFFE6F4F2), fontSize = 14.sp, lineHeight = 20.sp)
        }
        val v = c.d; if (v == null) { if (c.error.isEmpty()) StateLine("Loading…") else StateLine(c.error, true) { load() }; return@ScreenTemplate }
        val can = v.optBoolean("available") && v.optBoolean("nigeria")
        if (!can) { Note85(Icons.Outlined.Info, if (v.optBoolean("nigeria")) "Instant checks are not available right now. You can still upload your ID for our team to check." else "The NIN and BVN are Nigerian numbers, so your country does not need them. You can still upload your ID for our team to check."); PrimaryButton("Upload my ID", { Nav621.open(VerifyApplyRoute) }, Modifier.fillMaxWidth()) }
        val nin = v.optJSONObject("nin") ?: JSONObject(); val bvn = v.optJSONObject("bvn") ?: JSONObject(); val open = bvn.optBoolean("wallet_open")
        Card85(Icons.Outlined.Fingerprint, "Identity verification", "NIN · KYC", "Verify your identity using your National Identification Number to complete your KYC profile.", nin, Color(0xFFFEE2E2) to Brand.Danger, "", can, "Verify NIN", "View verification information", false) { Nav621.open(IdNinRoute) }
        Card85(Icons.Outlined.AccountBalanceWallet, if (bvn.str("status") == "verified") "Wallet verification" else "Activate your wallet", "BVN · Wallet", "Confirm your bank identity using your Bank Verification Number to unlock wallet access.", bvn, Brand.WarnSoft to Color(0xFF92400E), bvn.str("wallet_label"), can, "Verify BVN", "View wallet verification", !open) { Nav621.open(WalletIdRoute) }
        v.optJSONObject("company")?.takeIf { it.optBoolean("show") }?.let { x ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(16.dp)).clickable { Nav621.open(IdCompanyRoute) }.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.BusinessCenter, null, Modifier.size(22.dp), tint = Brand.Primary)
                Column(Modifier.weight(1f)) { Text("Company (CAC)", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text(when (x.str("state")) { "done" -> "Confirmed: " + x.str("name"); "review" -> "Our team is confirming that you act for " + x.str("name"); else -> "Confirm the company you act for" }, color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
                Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
            }
        }
        Note85(Icons.Outlined.Shield, "Your information is encrypted and handled in line with the Nigeria Data Protection Act (2023). Landlordspaces never asks for these numbers by phone, email or chat.")
    }
}

@Composable
private fun Card85(icon: ImageVector, title: String, tag: String, text: String, v: JSONObject, plain: Pair<Color, Color>, more: String, can: Boolean, go: String, see: String, strong: Boolean, open: () -> Unit) {
    val s = v.str("status"); val start = can && v.optBoolean("can_start"); val label = if (!start) see else when (s) { "not_started" -> go; "reverify" -> "$go again"; else -> "Try again" }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(Color.White).border(1.dp, Brand.Line, RoundedCornerShape(18.dp))) {
        Box(Modifier.width(5.dp).fillMaxHeight().background(Brand.Gold))
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(15.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(icon, null, Modifier.size(30.dp), tint = Brand.Primary) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(title, color = Brand.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.semantics { heading() }); Tag85(tag); Text(text, color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                    StatusPill(v.str("label"), toneOf(v.str("tone"), plain))
                    val line = listOf(v.str("on").let { if (it.isEmpty()) "" else "on $it" }, more).filter { it.isNotEmpty() }.joinToString(" · "); if (line.isNotEmpty()) Text(line, color = Brand.Muted, fontSize = 13.sp)
                    if (v.str("why").isNotEmpty()) Text(v.str("why"), color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
            if (strong && start) PrimaryButton(label, open, Modifier.fillMaxWidth()) else OutlinedButton(open, Modifier.fillMaxWidth().height(50.dp), shape = RoundedCornerShape(26.dp), border = androidx.compose.foundation.BorderStroke(1.5.dp, Brand.Primary)) { Text(label, color = Brand.Primary, fontWeight = FontWeight.Bold, fontSize = 15.sp) }
        }
    }
}

// ---------------------------------------------------------------- one screen for one number
@Composable
fun IdNinScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) = One85(repo, onBack, true, d0)

@Composable
fun WalletIdScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) = One85(repo, onBack, false, d0)

@Composable
private fun One85(repo: Repo, onBack: () -> Unit, kyc: Boolean, d0: JSONObject?) {
    NoShots(); val scope = rememberCoroutineScope(); val c = remember { Centre85(repo, d0) }; val n = if (kyc) "NIN" else "BVN"; val icon = if (kyc) Icons.Outlined.Fingerprint else Icons.Outlined.AccountBalanceWallet
    var number by remember { mutableStateOf("") }; var agree by remember { mutableStateOf(false) }; var again by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf("") }; var won by remember { mutableStateOf("") }
    var key by remember { mutableStateOf(UUID.randomUUID().toString()) } // the same key goes again after a lost connection, so a repeat is not a second check
    fun load() { if (d0 == null) scope.launch { c.load() } }
    fun send(replace: Boolean) { if (busy) return; busy = true; bad = ""; scope.launch {
        online { repo.session.fresh("POST", if (kyc) "/verification/nin" else "/wallet/activate", JSONObject().put("number", number).put("consent", agree).put("replace", replace).put("request_key", key)) }
            .onSuccess { j -> j.optJSONObject("centre")?.let { c.d = it }; key = UUID.randomUUID().toString(); if (j.optBoolean("done")) { won = j.str("message"); number = "" } else { bad = j.str("message"); if (j.str("status") in listOf("failed", "review", "unavailable")) { bad = ""; number = ""; agree = false; again = false } }; Refresh6.tick += 1 }
            .onFailure { bad = friendly(it) }
        busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate(if (kyc) "Identity verification" else "Wallet verification", onBack, false, { if (!busy) load() }) {
        val d = c.d; if (d == null) { if (c.error.isEmpty()) StateLine("Loading…") else StateLine(c.error, true) { load() }; return@ScreenTemplate }
        val v = d.optJSONObject(if (kyc) "nin" else "bvn") ?: JSONObject(); val s = v.str("status"); val ok = s == "verified"; val open = d.optJSONObject("bvn")?.optBoolean("wallet_open") == true; val nm = d.optJSONObject("name") ?: JSONObject()
        Card621 {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (busy) { CircularProgressIndicator(Modifier.size(72.dp), color = Brand.Primary, trackColor = Brand.MintSoft, strokeWidth = 6.dp); Text("Checking the official record", color = Brand.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold); Text("This usually takes a few seconds. Please keep this screen open.", color = Brand.Muted, fontSize = 14.sp, textAlign = TextAlign.Center); return@Column }
                if (won.isNotEmpty()) { Won85(); Title85(if (kyc) "Identity verified" else "Wallet activated"); Text(won, color = Brand.Muted, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center); PrimaryButton(if (kyc) "See my details" else "Open my wallet", { won = ""; if (!kyc) Nav621.open(WalletRoute) }, Modifier.fillMaxWidth()); return@Column }
                Badge85(icon, ok); Title85(if (ok) { if (kyc) "Your identity is verified" else if (open) "Your wallet is active" else "Your BVN is verified" } else if (kyc) "Verify your identity" else "Activate your wallet"); Tag85(if (kyc) "Identity verification" else "Wallet verification", !kyc)
                if (ok) {
                    Column(Modifier.fillMaxWidth()) {
                        Line85("Status", "Verified"); Line85(n, "Ends in " + v.str("last4")); Line85("Verified on", v.str("on"))
                        if (kyc) v.optJSONArray("filled").objects().forEach { Line85(it.str("label"), it.str("value")) } else { Line85("Wallet", v.str("wallet_label")); if (v.str("activated_on").isNotEmpty()) Line85("Activated on", v.str("activated_on")) }
                    }
                    if (kyc) Text("These details come from your NIN record. To change them, contact support.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
                    else if (open) PrimaryButton("Open my wallet", { Nav621.open(WalletRoute) }, Modifier.fillMaxWidth()) else Text("Your wallet is on hold. Please contact support.", color = Brand.Muted, fontSize = 13.5.sp)
                    return@Column
                }
                Text((if (kyc) "Use your National Identification Number to complete your KYC profile." else "Confirm your bank identity to unlock wallet access.") + (if (!kyc && v.str("balance").isNotEmpty()) " Your balance of ${v.str("balance")} will be available after activation." else ""), color = Brand.Muted, fontSize = 15.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                if (s != "not_started" && s.isNotEmpty()) { val look = toneOf(v.str("tone"), Brand.MintSoft to Brand.PrimaryDark); Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(look.first).padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(v.str("label"), color = look.second, fontWeight = FontWeight.Bold, fontSize = 14.5.sp); Text(if (s == "pending") "Your check is running. Pull down to refresh in a minute." else v.str("why"), color = look.second, fontSize = 13.5.sp, lineHeight = 19.sp) } }
                if (!d.optBoolean("available") || !d.optBoolean("nigeria")) { Note85(Icons.Outlined.Info, if (d.optBoolean("nigeria")) "Instant checks are not available right now. Please try again later." else "The $n is a Nigerian number, so your country does not need it."); return@Column }
                val replace = v.optBoolean("can_replace"); if (!v.optBoolean("can_start") && !replace) return@Column
                if (!nm.optBoolean("complete")) { Name85(repo, nm) { c.d = it }; return@Column }
                if (replace && !again) { TextButton({ again = true }) { Text("I typed the wrong number", color = Brand.Primary, fontWeight = FontWeight.Bold) }; return@Column }
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(n, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    OutlinedTextField(number, { t -> number = t.filter { it.isDigit() }.take(11); bad = "" }, Modifier.fillMaxWidth().semantics { contentDescription = "Your $n" }, singleLine = true, shape = RoundedCornerShape(14.dp), placeholder = { Text("Enter 11-digit $n", color = Brand.Muted) }, leadingIcon = { Icon(if (kyc) Icons.Outlined.Person else Icons.Outlined.AccountBalance, null, tint = Brand.Muted) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = bad.isNotEmpty(), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Brand.Primary, unfocusedBorderColor = Color(0xFFAEBBB7), focusedContainerColor = Color.White, unfocusedContainerColor = Color.White))
                    Text(v.str("hint"), color = Brand.Muted, fontSize = 12.5.sp, lineHeight = 17.sp)
                    Text("Compared with your profile name: " + nm.str("full"), color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp)
                }
                PfTick(v.str("consent"), agree) { agree = it }
                if (bad.isNotEmpty()) Text(bad, color = Brand.Danger, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth())
                PrimaryButton(if (kyc) "Continue securely" else "Verify BVN", { send(replace) }, Modifier.fillMaxWidth(), enabled = agree && number.length == 11, icon = if (kyc) Icons.Outlined.Lock else Icons.Outlined.Shield)
            }
        }
        Card621 {
            Text(if (kyc) "Why we ask for your NIN" else "Why we ask for your BVN", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Text(if (kyc) "It confirms that you are who you say you are, and fills in your name, date of birth and gender on your profile. It does not open your wallet." else "It confirms that the wallet and the bank accounts you withdraw to belong to you. A BVN alone does not let anyone use your bank account. It does not complete your KYC.", color = Brand.Muted, fontSize = 13.5.sp, lineHeight = 19.sp)
            Text("Your number goes only to our licensed verification partner. It is kept encrypted, and each opening by our authorised senior staff is recorded.", color = Brand.Muted, fontSize = 13.5.sp, lineHeight = 19.sp)
        }
        Note85(if (kyc) Icons.Outlined.Shield else Icons.Outlined.Info, if (kyc) "Wallet activation is managed separately with your BVN." else "NIN verification is managed separately in Identity verification.")
    }
}

@Composable
private fun Title85(t: String) = Text(t, color = Brand.Ink, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })

@Composable
private fun Won85() { var on by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { on = true }; val z by animateFloatAsState(if (on) 1f else .4f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "won")
    Box(Modifier.size(112.dp).scale(z).clip(CircleShape).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Box(Modifier.size(88.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Check, null, Modifier.size(50.dp), tint = Color.White) } } }

/** First and last name are needed before any check; the middle name is not. */
@Composable
private fun Name85(repo: Repo, nm: JSONObject, saved: (JSONObject) -> Unit) {
    val scope = rememberCoroutineScope(); var a by remember { mutableStateOf(nm.str("first")) }; var m by remember { mutableStateOf(nm.str("middle")) }; var z by remember { mutableStateOf(nm.str("last")) }; var busy by remember { mutableStateOf(false) }; var bad by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Step 1 of 2: your legal name", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp); Text("We compare it with the official record. Use your own name, not a business name.", color = Brand.Muted, fontSize = 13.5.sp, lineHeight = 19.sp)
        PfField("First name", a, { a = it }, 50); PfField("Middle name (optional)", m, { m = it }, 50); PfField("Last name (surname)", z, { z = it }, 50)
        if (bad.isNotEmpty()) Text(bad, color = Brand.Danger, fontSize = 13.5.sp)
        PrimaryButton("Save and continue", { if (!busy) { busy = true; bad = ""; scope.launch { online { repo.session.fresh("POST", "/verification/name", JSONObject().put("first_name", a).put("middle_name", m).put("last_name", z)) }.onSuccess { j -> j.optJSONObject("centre")?.let(saved) }.onFailure { bad = friendly(it) }; busy = false } } }, Modifier.fillMaxWidth(), enabled = a.isNotBlank() && z.isNotBlank(), loading = busy)
    }
}

// ---------------------------------------------------------------- the company (CAC)
@Composable
fun IdCompanyScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    NoShots(); val scope = rememberCoroutineScope(); val c = remember { Centre85(repo, d0) }; var number by remember { mutableStateOf("") }; var agree by remember { mutableStateOf(false) }; var kind by remember { mutableStateOf("RC") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }
    fun load() { if (d0 == null) scope.launch { c.load() } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Confirm your company", onBack, false, { load() }) {
        val x = c.d?.optJSONObject("company"); if (x == null) { if (c.error.isEmpty()) StateLine("Loading…") else StateLine(c.error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        Card621 {
            when (x.str("state")) {
                "done" -> { Line85("Status", "Verified"); Line85("Company", x.str("name")); Line85("Number", "Ends in " + x.str("last4")) }
                "review" -> { Text(x.str("name"), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp); Text("We will tell you when our team has confirmed that you act for this company.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp) }
                else -> {
                    Text("It fills in your company name and number. Our team confirms that you act for the company.", color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("RC" to "Company", "BN" to "Business name", "IT" to "Trustees").forEach { (k, l) -> FilterChip(kind == k, { kind = k }, { Text(l, fontSize = 13.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.MintSoft, selectedLabelColor = Brand.PrimaryDark)) } }
                    PfField("Registration number", number, { t -> number = t.filter { it.isDigit() } }, 9, hint = "The number on your CAC certificate.", kind = KeyboardType.Number)
                    PfTick(x.str("consent"), agree) { agree = it }
                    PrimaryButton("Check my company", { if (!busy) { busy = true; note = ""; scope.launch { online { repo.session.fresh("POST", "/identity", JSONObject().put("type", "cac").put("number", number).put("kind", kind).put("consent", true)) }.onSuccess { bad = false; note = it.str("message"); c.load() }.onFailure { bad = true; note = friendly(it) }; busy = false } } }, Modifier.fillMaxWidth(), enabled = agree && number.length >= 4, loading = busy)
                }
            }
        }
    }
}
