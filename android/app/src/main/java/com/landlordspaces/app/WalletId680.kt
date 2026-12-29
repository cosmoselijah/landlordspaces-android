package com.landlordspaces.app

// v3.32.0 (website phase 680), v3.34.0 (phase 682): the BVN activates a naira wallet; the NIN is for KYC. The website decides who is asked and runs the
// check. The app does not keep the numbers: they live only in this screen until they are sent.

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

data object WalletIdRoute : Screen

/** On the wallet: what is needed, and one button. */
@Composable
internal fun WalletIdCard(rule: JSONObject?) {
    if (rule?.optBoolean("need") != true) return
    val wait = rule.optBoolean("waiting")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFFBEB)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (wait) "We are checking your BVN" else "Activate your wallet with your BVN", color = Color(0xFF78350F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Your wallet opens as soon as your BVN is confirmed. Your money is safe and can still come in.", color = Color(0xFF92400E), fontSize = 13.5.sp, lineHeight = 19.sp)
        PrimaryButton(if (wait) "See the status" else "Activate my wallet", { Nav621.open(WalletIdRoute) }, Modifier.fillMaxWidth())
    }
}

/** v3.33.0 (website phase 681): the member types only the number. The record gives the name and the other details and fills in the profile. */
@Composable
fun WalletIdScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { val w = (ctx as? Activity)?.window; w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE); onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } } // no screenshots of ID numbers
    var d by remember { mutableStateOf(d0) }; var error by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf("") }
    fun load() { if (d0 != null) return; scope.launch { online { repo.session.fresh("GET", "/identity") }.onSuccess { d = it.optJSONObject("identity"); error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    fun send(type: String, number: String, kind: String) { if (busy.isNotEmpty()) return; busy = type; note = ""; scope.launch {
        online { repo.session.fresh("POST", "/identity", JSONObject().put("type", type).put("number", number).put("kind", kind).put("consent", true)) }
            .onSuccess { bad = false; note = it.str("message"); d = it.optJSONObject("identity"); Refresh6.tick += 1 }.onFailure { bad = true; note = friendly(it); load() }
        busy = "" } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate(if (d?.optBoolean("wallet_need") == true) "Activate your wallet" else "My identity", onBack, false, { load() }) {
        val v = d; if (v == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        if (!v.optBoolean("nigeria") || !v.optBoolean("available")) { StateLine((if (v.optBoolean("nigeria")) "Instant checks are not switched on yet." else "NIN, BVN and CAC are Nigerian records.") + " You can still get verified by uploading your ID."); PrimaryButton("Upload my ID", { Nav621.open(VerifyApplyRoute) }, Modifier.fillMaxWidth()); return@ScreenTemplate }
        val need = v.optBoolean("wallet_need")
        if (need) Text("Your wallet opens as soon as your BVN is confirmed." + (if (v.str("balance").isNotEmpty()) " You have ${v.str("balance")} waiting in it." else "") + " Your money is safe and can still come in.", color = Brand.Ink, fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
        Text("Type the number only. We get your details from the official record, so there is nothing else to fill in.", color = Brand.Ink, fontSize = 15.sp, lineHeight = 22.sp)
        (if (need) listOf("bvn", "nin", "cac") else listOf("nin", "bvn", "cac")).forEach { k -> if (k != "cac" || v.optBoolean("show_cac")) key(k) { IdCard681(k, v, busy) { n, kind -> send(k, n, kind) } } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Lock, null, Modifier.size(17.dp), tint = Brand.Muted); Text("Your numbers are kept encrypted, and every opening by our staff is recorded. A BVN alone does not give anyone access to your bank account. Landlordspaces never asks for these numbers by phone, email or chat.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
    }
}

@Composable
private fun IdCard681(k: String, v: JSONObject, busy: String, send: (String, String) -> Unit) = Card621 {
    val c = v.optJSONObject(k) ?: JSONObject(); val s = c.str("state")
    var number by remember { mutableStateOf("") }; var agree by remember { mutableStateOf(false) }; var kind by remember { mutableStateOf("RC") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(when (s) { "done" -> Icons.Outlined.CheckCircle; "todo" -> Icons.Outlined.RadioButtonUnchecked; else -> Icons.Outlined.HourglassEmpty }, null, Modifier.size(22.dp), tint = when (s) { "done" -> Brand.Success; "todo" -> Brand.Muted; else -> Brand.Warn })
        Text(if (k == "cac") "Company (CAC)" else k.uppercase(), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(when (s) { "done" -> "Confirmed ••" + c.str("last4"); "review" -> "Our team is checking"; "duplicate" -> "Used on another account"; else -> "Not confirmed yet" }, color = Brand.Muted, fontSize = 13.sp)
    }
    if (k == "cac" && v.str("company").isNotEmpty()) Text(v.str("company"), color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    if (s == "review") { Text(if (k == "cac") "We will tell you when our team has confirmed that you act for this company." else "We will tell you when it is done.", color = Brand.Muted, fontSize = 13.5.sp, lineHeight = 19.sp); return@Card621 }
    if (s == "done") {
        if (k == "nin" && v.optJSONArray("filled").objects().isNotEmpty()) {
            v.optJSONArray("filled").objects().forEach { f -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(f.str("label"), color = Brand.Muted, fontSize = 14.sp, modifier = Modifier.weight(1f)); Text(f.str("value"), color = Brand.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) } }
            Text("From your NIN record. To change these, contact support.", color = Brand.Muted, fontSize = 13.sp)
        }
        return@Card621
    }
    Text(when (k) { "nin" -> "For identity checks (KYC). It fills in your name, date of birth and gender on your profile."; "bvn" -> "Activates your wallet. If your NIN is confirmed too, both must be the same person."; else -> "Fills in your company name and number. Our team confirms that you act for the company." }, color = Brand.Muted, fontSize = 14.sp, lineHeight = 20.sp)
    if (k == "bvn" && v.optBoolean("bvn_after_nin")) { Text("Confirm your NIN first.", color = Brand.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); return@Card621 }
    if (k == "cac") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("RC" to "Company", "BN" to "Business name", "IT" to "Trustees").forEach { (x, l) -> FilterChip(kind == x, { kind = x }, { Text(l, fontSize = 13.sp) }) } }
    PfField(if (k == "cac") "Registration number" else "Your " + k.uppercase(), number, { t -> number = t.filter { it.isDigit() } }, if (k == "cac") 9 else 11, hint = if (k == "cac") "The number on your CAC certificate." else c.str("hint"), kind = KeyboardType.Number)
    if (k != "cac") Text("The name on your ${k.uppercase()} must be the name on your account: " + v.str("account_name") + ".", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
    PfTick(v.str("consent"), agree) { agree = it }
    PrimaryButton(if (busy == k) "Checking…" else when (k) { "nin" -> "Check my NIN"; "bvn" -> "Check my BVN"; else -> "Check my company" }, { send(number, kind) }, Modifier.fillMaxWidth(), enabled = busy.isEmpty() && agree && (if (k == "cac") number.length >= 4 else number.length == 11), loading = busy == k)
}
