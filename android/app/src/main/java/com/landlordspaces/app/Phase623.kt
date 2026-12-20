package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

// v3.28.0 (website phase 623): Reservations and Property Inspections use the same checkout as Book a Pro:
// FundEscrowSheet (Wallet Only, Split-Pay when the total is more than Available, or Card/Bank) → the server confirms the
// payment → the Order Room opens. The rules (deposit, inspection fee, dates) are the website's own (GET /escrow/reserve-options).

@Composable
fun ReservePanel(repo: Repo, propertyId: Int) {
    var o by remember(propertyId) { mutableStateOf<JSONObject?>(null) }
    var open by remember { mutableStateOf("") }
    LaunchedEffect(propertyId) { online { repo.session.fresh("GET", "/escrow/reserve-options/$propertyId") }.onSuccess { o = it } }
    val x = o ?: return
    if (x.str("mine").isNotEmpty()) {
        Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clickable { Nav621.open(EscrowRoomRoute(x.str("mine"))) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Shield, null, tint = Glass.Mint); Text("  You reserved this home · open the Order Room", color = Glass.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        }
        return
    }
    if (!x.optBoolean("on")) return
    val cur = x.str("currency")
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Reserve with a deposit held in escrow", fontWeight = FontWeight.Bold, color = Glass.Text)
        Text(money2(x.optDouble("deposit"), cur) + " (" + x.optInt("pct") + "% of the price)" + (if (!x.isNull("reserved_until") && x.str("reserved_until").isNotEmpty()) " · currently held for someone else until " + x.str("reserved_until") else ""), color = Glass.Text2, fontSize = 12.5.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ open = "reservation" }, Modifier.weight(1f), shape = RoundedCornerShape(22.dp)) { Text("Reserve", color = Brand.Primary, fontWeight = FontWeight.Bold) }
            if (x.optBoolean("inspect_on")) OutlinedButton({ open = "inspect" }, Modifier.weight(1f), shape = RoundedCornerShape(22.dp)) { Text("Property Inspection", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        }
    }
    if (open.isNotEmpty()) ReserveSheet(repo, x, open, { open = "" })
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ReserveSheet(repo: Repo, x: JSONObject, kind0: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var kind by remember { mutableStateOf(kind0) }
    var date by remember { mutableStateOf(x.str("min_date")) }
    var time by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var pay by remember { mutableStateOf(false) }
    val cur = x.str("currency")
    val total = if (kind == "inspect") x.optJSONObject("totals")?.optDouble("inspect") ?: 0.0 else x.optJSONObject("totals")?.optDouble("reservation") ?: 0.0
    val days = remember { val s = java.time.LocalDate.parse(x.str("min_date")); (0 until 14).map { s.plusDays(it.toLong()) } }
    if (pay) {
        FundEscrowSheet(repo, JSONObject().put("kind", kind).put("property_id", x.optInt("property_id")).put("visit_date", date).put("visit_time", time).put("note", note.trim()),
            total, cur, { ref -> pay = false; onClose(); Nav621.open(EscrowRoomRoute(ref)) }) { pay = false }
        return
    }
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 28.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (kind == "inspect") "Book a Property Inspection" else "Reserve this home", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = Brand.Ink)
            listOf("reservation" to "I'll visit myself · " + money2(x.optDouble("deposit"), cur), "inspect" to "Property Inspection · " + money2(x.optDouble("deposit"), cur) + " + " + money2(x.optDouble("inspect_fee"), cur) + " inspection fee")
                .filter { it.first == "reservation" || x.optBoolean("inspect_on") }.forEach { (k, l) ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).border(1.5.dp, if (kind == k) Brand.Primary else Brand.Line, RoundedCornerShape(14.dp)).selectable(kind == k, role = Role.RadioButton) { kind = k }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(kind == k, null); Spacer(Modifier.width(8.dp)); Text(l, color = Brand.Ink, fontSize = 14.sp)
                    }
                }
            if (kind == "inspect") Text("An approved inspector visits for you, checks in at the property and sends photos, a video and a checklist.", color = Brand.Muted, fontSize = 12.5.sp)
            Text("Visit date", fontWeight = FontWeight.Bold, color = Brand.Ink)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                days.forEach { d -> val k = d.toString(); val on = k == date
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) + " " + d.dayOfMonth + " " + d.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK),
                        color = if (on) Color.White else Brand.Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Brand.MintSoft).clickable { date = k }.padding(horizontal = 10.dp, vertical = 7.dp))
                }
                Text("Later…", color = Brand.Primary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).border(1.dp, Brand.Primary, RoundedCornerShape(99.dp)).clickable {
                    val s = java.time.LocalDate.parse(date)
                    android.app.DatePickerDialog(ctx, { _, y, m, dd -> date = java.time.LocalDate.of(y, m + 1, dd).toString() }, s.year, s.monthValue - 1, s.dayOfMonth).apply {
                        datePicker.minDate = java.time.LocalDate.parse(x.str("min_date")).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                        datePicker.maxDate = java.time.LocalDate.parse(x.str("max_date")).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                    }.show()
                }.padding(horizontal = 10.dp, vertical = 7.dp))
            }
            Text("Time (optional)", fontWeight = FontWeight.Bold, color = Brand.Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("" to "Any time", "10:00" to "10:00", "13:00" to "13:00", "16:00" to "16:00").forEach { (k, l) -> val on = k == time
                    Text(l, color = if (on) Color.White else Brand.Ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(99.dp)).background(if (on) Brand.Primary else Brand.MintSoft).clickable { time = k }.padding(horizontal = 10.dp, vertical = 7.dp))
                }
            }
            OutlinedTextField(note, { note = it.take(300) }, Modifier.fillMaxWidth(), label = { Text("Note to the agent (optional)") }, minLines = 2)
            Text("If the agent accepts, the home is held for you until " + x.optInt("hold_days") + " days after your visit date. If the agent declines or does not answer, the full amount comes back to your wallet.", color = Brand.Muted, fontSize = 12.5.sp)
            Row { Text("Total held in escrow", Modifier.weight(1f), color = Brand.Muted); Text(money2(total, cur), fontWeight = FontWeight.ExtraBold, color = Brand.Ink) }
            PrimaryButton("Continue to payment", { pay = true }, Modifier.fillMaxWidth(), enabled = date.isNotEmpty())
        }
    }
}
