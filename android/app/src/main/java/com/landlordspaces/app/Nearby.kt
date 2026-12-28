package com.landlordspaces.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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
