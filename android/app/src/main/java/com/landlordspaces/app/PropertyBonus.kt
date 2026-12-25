package com.landlordspaces.app

// v3.30.13 (website phase 650): what a member earns for the properties they add. Every figure comes from the server.

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

data object PropertyBonusRoute : Screen

private val BonusMint = Color(0xFFBFF0E2)

@Composable
private fun BonusFigure(v: String, label: String, m: Modifier) {
    Column(m.clip(RoundedCornerShape(16.dp)).background(Color(0x1FFFFFFF)).padding(12.dp)) {
        Text(v, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(label, fontSize = 12.sp, color = BonusMint)
    }
}

@Composable
fun PropertyBonusScreen(repo: Repo, onBack: () -> Unit, openListingKey: (String) -> Unit, addProperty: () -> Unit, verify: (Int) -> Unit, withdraw: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/property-bonus")) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.call("GET", "/property-bonus") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    ScreenTemplate("Property bonus", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        val cur = x.str("currency").ifEmpty { "NGN" }; val on = x.optBoolean("on"); fun m(k: String) = money(x.optDouble(k, 0.0), cur)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Color(0xFF063B34), Color(0xFF14967F)))).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Earned so far", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = BonusMint)
            Text(m("earned"), fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Text(when {
                on -> "You earn " + m("pays") + " for each property you add once its documents are verified." + (if (x.optDouble("pays_live") > 0) " " + m("pays_live") + " of it comes as soon as it goes live." else "")
                x.optBoolean("staff") -> "Staff accounts do not earn the property bonus." + (if (x.optBoolean("manager")) " You decide who does, and how much." else "")
                else -> "The property bonus is not open for your account right now." + (if (x.optDouble("earned") > 0) " What you already earned stays yours." else "")
            }, fontSize = 14.5.sp, lineHeight = 21.sp, color = Color(0xFFE2F7F0))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { BonusFigure(m("month"), "This month", Modifier.weight(1f)); BonusFigure(m("waiting_total"), "Still to earn", Modifier.weight(1f)); BonusFigure(x.optInt("listings").toString(), "Rewarded", Modifier.weight(1f)) }
        }
        if (on) PrimaryButton("Add a property", addProperty, Modifier.fillMaxWidth())
        if (x.optDouble("earned") > 0) OutlineButton("Withdraw", withdraw, Modifier.fillMaxWidth())
        if (x.optBoolean("manager")) Text("Manage it on the website: Admin, Payouts, Property bonus.", fontSize = 13.sp, color = Brand.Muted)
        val waiting = x.optJSONArray("waiting").objects()
        if (waiting.isNotEmpty()) Card621 {
            Text("Finish these to earn", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
            waiting.forEach { w ->
                Row(Modifier.fillMaxWidth().clickable(enabled = w.str("state") == "verify") { verify(w.optInt("id")) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Text(w.str("title"), fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(w.str("text"), fontSize = 12.5.sp, color = Brand.Muted); if (w.str("state") == "verify") Text("Verify now", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary) }
                    Text(money(w.optDouble("amount", 0.0), cur), fontWeight = FontWeight.ExtraBold, color = Brand.Primary)
                }
            }
        }
        val rows = x.optJSONArray("history").objects()
        Card621 {
            Text("Bonus history", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
            if (rows.isEmpty()) Text("No bonus yet. Each one appears here within a minute of being earned.", fontSize = 13.5.sp, color = Brand.Muted)
            rows.forEach { h ->
                Row(Modifier.fillMaxWidth().clickable(enabled = h.str("slug").isNotEmpty()) { openListingKey(h.str("slug")) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.weight(1f)) { Text(h.str("title"), fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(h.str("what") + " · " + h.str("at").take(10), fontSize = 12.5.sp, color = Brand.Muted) }
                    Text("+" + money(h.optDouble("amount", 0.0), cur), fontWeight = FontWeight.ExtraBold, color = Brand.Primary)
                }
            }
        }
        if (on) Card621 {
            Text("How it works", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
            listOf("Add a real property with your own photos and its map pin.", "Send the ownership documents. Our team checks them.", "The bonus joins your Referral balance, ready to withdraw. Up to " + x.optInt("daily_cap") + " properties are rewarded a day.").forEachIndexed { i, t -> Text((i + 1).toString() + ".  " + t, fontSize = 14.sp, lineHeight = 20.sp, color = Brand.Ink) }
        }
    }
}
