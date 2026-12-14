package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

private fun kindIcon(k: String): ImageVector = when (k) {
    "school" -> Icons.Outlined.School; "health" -> Icons.Outlined.LocalHospital; "shop" -> Icons.Outlined.ShoppingCart; "bank" -> Icons.Outlined.AccountBalance
    "transit", "transport" -> Icons.Outlined.DirectionsBus; "food" -> Icons.Outlined.Restaurant; "worship" -> Icons.Outlined.Church; "fuel" -> Icons.Outlined.LocalGasStation
    "safety" -> Icons.Outlined.LocalPolice; "leisure", "park" -> Icons.Outlined.Park; else -> Icons.Outlined.Place
}
private fun col(hex: String): Color = try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { Brand.Primary }
private fun km(v: Double): String = if (v < 1) (Math.round(v * 1000)).toString() + " m" else String.format(java.util.Locale.US, "%.1f km", v).replace(".0 km", " km")

/** Nearby infrastructure from the website's stored OpenStreetMap scan. Distances come rounded from the server when the lister hides the exact spot. */
@Composable
fun NearbyPanel(repo: Repo, key: String) {
    var data by remember(key) { mutableStateOf<JSONObject?>(null) }
    var failed by remember(key) { mutableStateOf(false) }
    var open by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key) { online { repo.session.call("GET", "/listings/$key/nearby") }.onSuccess { data = it }.onFailure { failed = true } }
    val d = data
    if (d == null && !failed) return
    SolidPanel(Modifier.fillMaxWidth()) {
        Text("What is nearby", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink)
        if (d == null) { Text("Nearby places could not be loaded. Check your connection.", fontSize = 13.sp, color = Brand.Muted); return@SolidPanel }
        val groups = d.optJSONArray("groups").objects()
        if (d.str("state") != "ok" || groups.isEmpty()) { Text(d.str("note").ifEmpty { "Nearby places are not available for this property yet." }, fontSize = 13.sp, color = Brand.Muted); return@SolidPanel }
        Text("Within " + d.optDouble("radius_km", 1.5).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } + " km · " + d.str("note"), fontSize = 12.sp, color = Brand.Muted)
        groups.forEach { g ->
            val k = g.str("k"); val count = g.optInt("count"); val items = g.optJSONArray("items").objects()
            val first = items.firstOrNull()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg).clickable(enabled = items.isNotEmpty()) { open = if (open == k) null else k }.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(col(g.str("color")).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(kindIcon(k), null, Modifier.size(19.dp), tint = col(g.str("color"))) }
                    Column(Modifier.weight(1f)) {
                        Text(g.str("label"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Brand.Ink)
                        Text(if (count == 0) "None found nearby" else if (first != null) "Nearest: " + first.str("name") + " · " + km(first.optDouble("km")) else "$count nearby", fontSize = 12.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (count > 0) Text(if (g.optBoolean("more")) "$count+" else "$count", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                }
                if (open == k) items.forEach { x ->
                    Row(Modifier.padding(start = 44.dp)) {
                        Text(x.str("name") + (if (x.str("sub").isNotEmpty()) " · " + x.str("sub") else ""), fontSize = 12.5.sp, color = Brand.Ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(km(x.optDouble("km")), fontSize = 12.5.sp, color = Brand.Muted)
                    }
                }
            }
        }
        Text("Source: OpenStreetMap" + (if (d.str("scanned").isNotEmpty()) ", checked " + d.str("scanned") else "") + ".", fontSize = 11.sp, color = Brand.Muted)
    }
}

/** Everything the listing record holds about the property itself; a fact the lister did not give is left out, never guessed. */
@Composable
fun DetailFacts(x: Detail) {
    val l = x.base
    val rows = listOfNotNull(
        "Type" to l.type.replaceFirstChar { it.uppercase() },
        if (l.market.isNotEmpty()) "Purpose" to (if (l.market == "rent") "For rent" else if (l.market == "sell") "For sale" else l.market) else null,
        l.bedrooms?.let { "Bedrooms" to it.toString() }, l.bathrooms?.let { "Bathrooms" to it.toString() }, x.toilets?.let { "Toilets" to it.toString() },
        l.parking?.let { "Parking spaces" to it.toString() }, if (l.size > 0) "Size" to sizeText(l) else null,
        if (x.furnishing.isNotEmpty()) "Furnishing" to x.furnishing.replace('_', ' ').replaceFirstChar { it.uppercase() } else null,
        if (x.condition.isNotEmpty()) "Condition" to x.condition.replace('_', ' ').replaceFirstChar { it.uppercase() } else null,
        x.yearBuilt?.let { "Year built" to it.toString() }, if (x.address.isNotEmpty()) "Location" to x.address else null,
        if (x.ref.isNotEmpty()) "Reference" to x.ref else null, if (x.views > 0) "Views" to x.views.toString() else null,
    ).filter { it.second.isNotBlank() }
    SolidPanel(Modifier.fillMaxWidth()) {
        Text("Property details", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = Brand.Ink)
        rows.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(k, fontSize = 13.sp, color = Brand.Muted, modifier = Modifier.width(120.dp))
                Text(v, fontSize = 13.sp, color = Brand.Ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            }
        }
    }
}
