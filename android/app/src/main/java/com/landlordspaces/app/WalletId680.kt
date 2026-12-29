package com.landlordspaces.app

// v3.32.0 (website phase 680): BVN and NIN before a naira wallet is used. The website decides who is asked, runs the check and never keeps the full
// numbers. The app does not keep them either: they live only in this screen until they are sent.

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

/** 21011990 -> 21/01/1990 while typing. */
internal fun dobTyped(t: String): String { val d = t.filter { it.isDigit() }.take(8); return buildString { d.forEachIndexed { i, c -> if (i == 2 || i == 4) append('/'); append(c) } } }

/** On the wallet: what is needed, and one button. */
@Composable
internal fun WalletIdCard(rule: JSONObject?) {
    if (rule?.optBoolean("need") != true) return
    val wait = rule.optBoolean("waiting")
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFFFBEB)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (wait) "We are checking your identity" else "Confirm your BVN and NIN to use your wallet", color = Color(0xFF78350F), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text("Your balance is safe and money can still come in.", color = Color(0xFF92400E), fontSize = 13.5.sp, lineHeight = 19.sp)
        PrimaryButton(if (wait) "See the status" else "Confirm my identity", { Nav621.open(WalletIdRoute) }, Modifier.fillMaxWidth())
    }
}

@Composable
fun WalletIdScreen(repo: Repo, onBack: () -> Unit, d0: JSONObject? = null) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    DisposableEffect(Unit) { val w = (ctx as? Activity)?.window; w?.addFlags(WindowManager.LayoutParams.FLAG_SECURE); onDispose { w?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) } } // no screenshots of ID numbers
    var d by remember { mutableStateOf(d0) }; var error by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var bad by remember { mutableStateOf(false) }; var busy by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(d0?.str("name").orEmpty()) }; var dob by remember { mutableStateOf("") }; var bvn by remember { mutableStateOf("") }; var nin by remember { mutableStateOf("") }; var agree by remember { mutableStateOf(false) }
    fun load() { if (d0 != null) return; scope.launch { online { repo.session.fresh("GET", "/wallet/identity") }.onSuccess { val v = it.optJSONObject("identity"); if (name.isEmpty()) name = v?.str("name").orEmpty(); d = v; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Confirm my identity", onBack, false, { load() }) {
        val v = d; if (v == null) { if (error.isEmpty()) StateLine("Loading…") else StateLine(error, true) { load() }; return@ScreenTemplate }
        if (note.isNotEmpty()) NoticeBar(note, bad) { note = "" }
        if (!v.optBoolean("need")) { StateLine("Your wallet is open. There is nothing to confirm."); PrimaryButton("Back to my wallet", onBack, Modifier.fillMaxWidth()); return@ScreenTemplate }
        Text("We ask for your BVN and NIN once, so nobody can open a wallet in your name. A BVN alone does not give anyone access to your bank account.", color = Brand.Ink, fontSize = 15.sp, lineHeight = 22.sp)
        Card621 { listOf("bvn", "nin").forEach { k ->
            val s = if (v.optBoolean("differ")) "review" else v.str(k); val end = v.optJSONObject("last4")?.str(k).orEmpty()
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(when (s) { "done" -> Icons.Outlined.CheckCircle; "review" -> Icons.Outlined.HourglassEmpty; else -> Icons.Outlined.RadioButtonUnchecked }, null, Modifier.size(22.dp), tint = when (s) { "done" -> Brand.Success; "review" -> Brand.Warn; else -> Brand.Muted })
                Text(k.uppercase(), color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(when (s) { "done" -> "Confirmed"; "review" -> "Our team is checking"; else -> "Not confirmed yet" } + if (end.isNotEmpty()) " ••$end" else "", color = Brand.Muted, fontSize = 13.sp)
            } } }
        if (v.optBoolean("waiting")) { StateLine("Our team is checking your details. We will tell you when your wallet is open."); return@ScreenTemplate }
        PfField("Full name, as on your BVN and NIN", name, { name = it }, 120)
        PfField("Date of birth", dob.filter { it.isDigit() }, { t -> dob = t.filter { it.isDigit() } }, 8, hint = if (dob.isEmpty()) "Day, month, year: 8 digits, for example 21011990" else dobTyped(dob), kind = KeyboardType.Number)
        if (v.str("bvn") == "todo") PfField("BVN", bvn, { t -> bvn = t.filter { it.isDigit() } }, 11, hint = v.optJSONObject("hints")?.str("bvn").orEmpty(), kind = KeyboardType.Number)
        if (v.str("nin") == "todo") PfField("NIN", nin, { t -> nin = t.filter { it.isDigit() } }, 11, hint = v.optJSONObject("hints")?.str("nin").orEmpty(), kind = KeyboardType.Number)
        PfTick(v.str("consent"), agree) { agree = it }
        val ready = name.trim().contains(" ") && dob.length == 8 && agree && (v.str("bvn") != "todo" || bvn.length == 11) && (v.str("nin") != "todo" || nin.length == 11)
        PrimaryButton(if (busy) "Checking…" else "Check and open my wallet", { if (!busy) { busy = true; note = ""; scope.launch {
            online { repo.session.fresh("POST", "/wallet/identity", JSONObject().put("name", name.trim()).put("dob", dobTyped(dob)).put("bvn", bvn).put("nin", nin).put("consent", true)) }
                .onSuccess { bad = false; note = it.str("message"); d = it.optJSONObject("identity"); bvn = ""; nin = ""; Refresh6.tick += 1 }.onFailure { bad = true; note = friendly(it); load() }
            busy = false } } }, Modifier.fillMaxWidth(), enabled = ready && !busy, loading = busy)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Lock, null, Modifier.size(17.dp), tint = Brand.Muted); Text("We do not keep the full numbers, only the last 4 digits. Landlordspaces never asks for them by phone, email or chat.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp) }
    }
}
