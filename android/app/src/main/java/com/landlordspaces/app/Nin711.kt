package com.landlordspaces.app

// v3.41.0 (website phase 711): the NIN on the profile. After 3 properties the NIN must be verified before the next one, and a verified profile is locked.
// The website decides both (src/ninrule711.js); the app shows what it says and refuses nothing by itself.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** Which details of the profile the website has locked. Empty for an older website. */
internal fun JSONObject?.lockedKeys(): Set<String> { val a = this?.optJSONArray("locked") ?: return emptySet(); return (0 until a.length()).map { a.optString(it) }.toSet() }

internal fun JSONObject?.ninVerified(): Boolean = this?.optBoolean("verified") == true

/** One line about the NIN: what it says, and whether there is something to do. */
internal fun ninLine(k: JSONObject?): Triple<String, String, String> = when {
    k.ninVerified() -> Triple("Account Verified", "NIN •••• " + k!!.str("last4"), "")
    k?.str("status") == "pending" || k?.str("status") == "review" -> Triple("Your NIN is being checked", "We will tell you when it is done.", "See status")
    else -> Triple("Verify with NIN", k?.str("text").orEmpty().ifEmpty { "Confirm who you are with your National Identification Number." }, "Verify now")
}

/** On the Profile tab and at the top of My Profile. Members of another country have no NIN, so the website hides it for them. */
@Composable
internal fun NinPanel(k: JSONObject?, go: () -> Unit = { Nav621.open(IdNinRoute) }) {
    if (k != null && !k.optBoolean("show", true) && !k.ninVerified()) return
    val (title, text, act) = ninLine(k); val ok = k.ninVerified()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (ok) Color(0xFFF1FAF7) else Color.White).border(1.dp, if (ok) Color(0xFFBFE0D8) else Brand.Gold, RoundedCornerShape(16.dp)).clickable(role = Role.Button) { go() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (ok) Brand.Primary else Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(if (ok) Icons.Outlined.Check else Icons.Outlined.Fingerprint, null, Modifier.size(24.dp), tint = if (ok) Color.White else Brand.Primary) }
        Column(Modifier.weight(1f)) {
            Text(title, color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 15.5.sp)
            Text(text, color = if (ok) Brand.PrimaryDark else Brand.Muted, fontWeight = if (ok) FontWeight.Bold else FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
        }
        if (act.isNotEmpty()) Text(act, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(Brand.Primary).padding(horizontal = 14.dp, vertical = 9.dp))
        else Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Brand.Muted)
    }
}

/** A detail that can no longer be changed. */
@Composable
internal fun LockedLine(label: String, value: String) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFFF1F5F4)).border(1.dp, Color(0xFFD5DEDB), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) { Text(label, color = Brand.Muted, fontSize = 12.5.sp); Text(value.ifEmpty { "Not given" }, color = Brand.Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp) }
    Icon(Icons.Outlined.Lock, "Locked", Modifier.size(18.dp), tint = Brand.Muted)
}

/** Shown when the website says that the NIN must come first. */
object NinGate { var text by mutableStateOf(""); fun on(e: Throwable): Boolean { if ((e as? ApiError)?.code != "nin") return false; text = e.message.orEmpty(); return true } }

@Composable
internal fun NinAsk(text: String, onVerify: () -> Unit, onClose: () -> Unit, request: (() -> Unit)? = null) =
    GlassAction("Verify your NIN to list more", text, "Verify with NIN", onVerify, onClose, icon = Icons.Outlined.Fingerprint, cancel = "Close") {
        if (request != null) TextButton(request, Modifier.fillMaxWidth()) { Text("Post a property request instead", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
    }

/** One dialog for every place in the app where a property is published. */
@Composable
internal fun NinGateHost() { if (NinGate.text.isNotEmpty()) NinAsk(NinGate.text, { NinGate.text = ""; Nav621.open(IdNinRoute) }, { NinGate.text = "" }) }
