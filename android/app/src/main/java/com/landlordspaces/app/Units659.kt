package com.landlordspaces.app

// v3.30.21 (website phase 659): one property can hold a whole building. Every kind of unit has its own rooms, floor, rent, fees and count.
// The sums and the list of missing answers follow the website's rules (src/listing659.js), and the server checks everything again.

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class PropertyFormRoute(val id: Int, val add: Boolean = false, val relist: Boolean = false) : Screen

/** Edit a property on this phone. Property requests (wanted ads) keep their own page. */
internal fun editProperty9(id: Int, market: String, add: Boolean = false, relist: Boolean = false) = Nav621.open(if (market == "buy") PageRoute("Edit request", "/account/listings/$id/edit" + (if (relist) "?relist=1" else "")) else PropertyFormRoute(id, add, relist))

internal val KINDS9 = linkedMapOf("self_contain" to "Self contain", "room" to "Single room", "parlour" to "Room and parlour", "flat" to "Flat", "duplex" to "Duplex", "bungalow" to "Bungalow", "house" to "House", "shop" to "Shop", "office" to "Office", "warehouse" to "Warehouse", "other" to "Space")
private val HOME9 = setOf("self_contain", "room", "parlour", "flat", "duplex", "bungalow", "house")
private val ONE9 = setOf("self_contain", "room", "parlour")
private val FLOOR9 = linkedMapOf("ground" to "Ground floor", "ground_under" to "Ground floor (under upper floor)", "upstairs" to "Upstairs", "number" to "Floor number", "multiple" to "More than one floor")
private val COND9 = linkedMapOf("newly_built" to "Newly built", "renovated" to "Renovated", "move_in_ready" to "Move-in ready", "needs_work" to "Needs work")
private val POWER9 = linkedMapOf("estate_247" to "24/7 estate power", "band_a" to "Grid Band A (20+ hrs a day)", "reliable" to "Reliable grid", "standard" to "Standard grid", "solar" to "Solar / inverter", "none" to "No power yet")
private val WATER9 = linkedMapOf("borehole" to "Borehole", "mains" to "Public mains", "treated" to "Treated estate water", "well" to "Well", "tanker" to "Tanker supply", "none" to "No water yet")
private val ROAD9 = linkedMapOf("paved" to "Paved / tarred", "graded" to "Graded", "unpaved" to "Unpaved")
private val SEC9 = linkedMapOf("fenced" to "Fenced", "gated" to "Gated", "post" to "Security post", "cctv" to "CCTV", "none" to "None")
private val OTHER9 = linkedMapOf("community" to "Community fee", "development" to "Development levy", "utility" to "Utility setup", "other" to "Other")
private val SLANG9 = Regex("\\b(drinks?|kola|for\\s+the\\s+boys|boys\\s*(money|fee)?|appreciation|settlement|settle|runs|bribe|egunje|weekend\\s+money)\\b", RegexOption.IGNORE_CASE)
private val LAND9 = Regex("^(land|plot|farm)$", RegexOption.IGNORE_CASE)
private fun JSONObject.numOr(k: String): Double? = if (!has(k) || isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
private fun JSONObject.intOr(k: String): Int? = numOr(k)?.toInt()
private fun JSONObject.txt(k: String): String? = if (!has(k) || isNull(k)) null else optString(k).ifEmpty { null }

/** t: none, amt or pct. Nothing chosen (null) means not answered, never "free". */
class Fee9(t: String? = null, v: Double? = null) {
    var t by mutableStateOf(t); var v by mutableStateOf(v); var refundable by mutableStateOf<Boolean?>(null); var note by mutableStateOf(""); var label by mutableStateOf(""); var name by mutableStateOf("")
    fun ok() = t == "none" || (t != null && (v ?: 0.0) > 0)
    fun worth(base: Double): Double = when (t) { "pct" -> Math.round(base * (v ?: 0.0)) / 100.0; "amt" -> v ?: 0.0; else -> 0.0 }
    fun json(): Any = if (t == null) JSONObject.NULL else JSONObject().put("t", t).put("v", v ?: JSONObject.NULL).also { o -> refundable?.let { o.put("refundable", it) }; if (note.isNotBlank()) o.put("note", note.trim()); if (label.isNotEmpty()) o.put("label", label).put("name", name.trim()) }
    companion object { fun of(o: JSONObject?): Fee9 = Fee9(o?.txt("t"), o?.numOr("v")).also { f -> if (o != null) { if (o.has("refundable") && !o.isNull("refundable")) f.refundable = o.optBoolean("refundable"); f.note = o.txt("note") ?: ""; f.label = o.txt("label") ?: ""; f.name = o.txt("name") ?: "" } } }
}
class Fees9 {
    var agent = Fee9(); var legal = Fee9(); var caution = Fee9(); var service = Fee9(); var inspection = Fee9(); val other = mutableStateListOf<Fee9>()
    var renewSame by mutableStateOf<Boolean?>(null); var renew by mutableStateOf<Double?>(null)
    fun json(): JSONObject = JSONObject().put("agent", agent.json()).put("legal", legal.json()).put("caution", caution.json()).put("service", service.json()).put("inspection", inspection.json())
        .put("renewal", when (renewSame) { true -> JSONObject().put("same", true); false -> JSONObject().put("same", false).put("v", renew ?: JSONObject.NULL); null -> JSONObject.NULL }).put("other", JSONArray(other.map { it.json() }.filter { it is JSONObject }))
    companion object {
        fun of(o: JSONObject?): Fees9 = Fees9().also { f ->
            if (o == null) return@also
            f.agent = Fee9.of(o.optJSONObject("agent")); f.legal = Fee9.of(o.optJSONObject("legal")); f.caution = Fee9.of(o.optJSONObject("caution")); f.service = Fee9.of(o.optJSONObject("service")); f.inspection = Fee9.of(o.optJSONObject("inspection"))
            o.optJSONObject("renewal")?.let { r -> f.renewSame = r.optBoolean("same"); f.renew = r.numOr("v") }
            o.optJSONArray("other").objects().forEach { x -> f.other.add(Fee9.of(x)) }
        }
    }
}
class Unit9(o: JSONObject = JSONObject()) {
    val id = o.optInt("id"); var kind by mutableStateOf(o.txt("kind")); var label by mutableStateOf(o.txt("label") ?: ""); var bedrooms by mutableStateOf(o.intOr("bedrooms")); var bathrooms by mutableStateOf(o.intOr("bathrooms")); var toilets by mutableStateOf(o.intOr("toilets"))
    var floor by mutableStateOf(o.txt("floor")); var floorNo by mutableStateOf(o.intOr("floor_no")); var size by mutableStateOf(o.numOr("size")); var sizeUnit by mutableStateOf(o.txt("size_unit") ?: "sqm"); var furnishing by mutableStateOf(o.txt("furnishing")); var price by mutableStateOf(o.numOr("price")); var period by mutableStateOf(o.txt("period"))
    var total by mutableStateOf(o.intOr("total") ?: 1); var open by mutableStateOf(o.intOr("open") ?: o.intOr("total") ?: 1); var avail by mutableStateOf(o.txt("avail")); var note by mutableStateOf(o.txt("note") ?: ""); var fees by mutableStateOf(o.optJSONObject("fees")?.let { Fees9.of(it) })
    val name: String get() { val b = bedrooms ?: 0; return when { kind == "land" -> "Land"; kind in ONE9 -> KINDS9[kind]!!; kind in HOME9 && b > 0 -> "$b-Bedroom ${KINDS9[kind]}"; else -> KINDS9[kind] ?: "New unit" } }
    val floorText: String get() = if (floor == "number") floorNo?.let { "Floor $it" } ?: "" else FLOOR9[floor] ?: ""
    val rank: Int get() = when (floor) { "number" -> 10 + (floorNo ?: 0); "upstairs" -> 9; "multiple" -> 8; else -> 1 }
    fun json(): JSONObject = JSONObject().also { j -> if (id > 0) j.put("id", id)
        listOf("kind" to kind, "label" to label.trim().ifEmpty { null }, "bedrooms" to bedrooms, "bathrooms" to bathrooms, "toilets" to toilets, "floor" to floor, "floor_no" to floorNo, "size" to size, "size_unit" to sizeUnit, "furnishing" to furnishing, "price" to price, "period" to period, "total" to total, "open" to open, "avail" to avail, "note" to note.trim().ifEmpty { null }, "fees" to fees?.json()).forEach { (k, v) -> if (v != null) j.put(k, v) } }
}
class Cost9(val rows: List<Pair<String, Double>>, val move: Double, val renew: Double?)
class Miss9(val key: String, val label: String, val step: Int, val unit: Int? = null)

/** The structured answers of one property, shared by the new-property wizard and the edit screen. */
class Struct9 {
    val units = mutableStateListOf<Unit9>(); var fees by mutableStateOf(Fees9()); var condition by mutableStateOf<String?>(null); var power by mutableStateOf<String?>(null); var water by mutableStateOf<String?>(null); var road by mutableStateOf<String?>(null)
    val security = mutableStateListOf<String>(); var parking by mutableStateOf<Int?>(null); var floors by mutableStateOf<Int?>(null); var shortlet by mutableStateOf(false); var open by mutableIntStateOf(-1); var view by mutableIntStateOf(0)

    fun load(us: JSONArray?, f: JSONObject?) {
        units.clear(); us.objects().forEach { units.add(Unit9(it)) }; val x = f ?: JSONObject(); fees = Fees9.of(x.optJSONObject("fees")); condition = x.txt("condition"); power = x.txt("power"); water = x.txt("water"); road = x.txt("road")
        security.clear(); x.optJSONArray("security")?.let { a -> for (i in 0 until a.length()) security.add(a.optString(i)) }; parking = x.intOr("parking"); floors = x.intOr("floors"); shortlet = x.optBoolean("shortlet"); open = -1; view = 0
    }
    /** A pasted advert only adds what it says; answers already given stay. */
    fun merge(o: JSONObject) {
        val f = o.optJSONObject("facts") ?: JSONObject(); val n = Fees9.of(f.optJSONObject("fees")); if (n.agent.t != null) fees.agent = n.agent; if (n.legal.t != null) fees.legal = n.legal; if (n.caution.t != null) fees.caution = n.caution; if (n.service.t != null) fees.service = n.service; if (n.inspection.t != null) fees.inspection = n.inspection
        if (n.renewSame != null) { fees.renewSame = n.renewSame; fees.renew = n.renew }; if (n.other.isNotEmpty()) { fees.other.clear(); fees.other.addAll(n.other) }; fees = Fees9.of(fees.json())
        f.txt("condition")?.let { condition = it }; f.txt("power")?.let { power = it }; f.txt("water")?.let { water = it }; f.txt("road")?.let { road = it }; f.intOr("parking")?.let { parking = it }; f.optJSONArray("security")?.let { a -> if (a.length() > 0) { security.clear(); for (i in 0 until a.length()) security.add(a.optString(i)) } }; if (f.optBoolean("shortlet")) shortlet = true
        val us = o.optJSONArray("units").objects(); if (us.isNotEmpty()) { units.clear(); us.forEach { u -> units.add(Unit9(u).also { if (it.avail == null) it.avail = "now"; if (it.kind == "self_contain" && it.bathrooms == null) it.bathrooms = 1 }) }; open = -1; view = 0 }
    }
    fun facts(): JSONObject = JSONObject().put("condition", condition ?: JSONObject.NULL).put("power", power ?: JSONObject.NULL).put("water", water ?: JSONObject.NULL).put("road", road ?: JSONObject.NULL).put("security", JSONArray(security.toList())).put("parking", parking ?: JSONObject.NULL).put("floors", floors ?: JSONObject.NULL).put("shortlet", shortlet).put("fees", fees.json())
    fun put(j: JSONObject): JSONObject = j.put("units_json", JSONArray(units.map { it.json() }).toString()).put("facts_json", facts().toString())
    fun cost(u: Unit9, market: String): Cost9? {
        val b = u.price ?: return null; if (b <= 0) return null; val f = u.fees ?: fees; val sell = market == "sell"; val r = ArrayList<Pair<String, Double>>(); r.add((if (sell) "Price" else "Rent") to b)
        fun add(l: String, x: Fee9) { if (x.t == "none" || (x.t != null && x.v != null)) r.add(l + (if (x.t == "pct") " (" + trim(x.v!!) + "%)" else "") to x.worth(b)) }
        add("Agent fee", f.agent); add("Legal fee", f.legal); if (!sell) add("Caution deposit" + (if (f.caution.t != "none" && f.caution.refundable == true) ", refundable" else ""), f.caution); add("Service charge", f.service); f.other.forEach { add(if (it.label == "other") it.name.ifBlank { "Other" } else OTHER9[it.label] ?: "Other", it) }
        val rent = if (sell || u.period !in setOf("year", "month") || f.renewSame == null) null else if (f.renewSame == true) b else f.renew; return Cost9(r, r.sumOf { it.second }, rent?.let { it + f.service.worth(b) })
    }
    fun missing(market: String, type: String, place: Map<String, Boolean>, photos: Int, min: Int = 0): List<Miss9> {
        val m = ArrayList<Miss9>(); val land = LAND9.matches(type); val sell = market == "sell"; fun need(ok: Boolean, k: String, l: String, s: Int, u: Int? = null) { if (!ok) m.add(Miss9(k, l, s, u)) }
        need(type.isNotEmpty(), "type", "Property type", 0); if (!land) need(condition != null, "condition", "Condition", 0); if (units.isEmpty()) need(false, "unit", "At least one unit", 1) else need(units.any { it.open > 0 }, "open", "How many are available", 1, 0)
        fun fees(x: Fees9, n: String, u: Int?) { need(x.agent.ok(), "agent", "Agent fee$n", 1, u); need(x.legal.ok(), "legal", "Legal fee$n", 1, u)
            if (!sell) { need(x.caution.ok(), "caution", "Caution deposit$n", 1, u); if (x.caution.t != null && x.caution.t != "none") need(x.caution.refundable != null, "refundable", "Is the caution refundable?$n", 1, u); need(x.service.ok(), "service", "Service charge$n", 1, u); if (x.service.t != null && x.service.t != "none") need(x.service.note.isNotBlank(), "service_note", "What the service charge covers$n", 1, u); if (!shortlet) need(x.renewSame == true || (x.renew ?: 0.0) > 0, "renewal", "Renewal rent$n", 1, u) }
            need(x.inspection.ok(), "inspection", "Inspection fee$n", 1, u); x.other.forEach { o -> need((o.v ?: 0.0) > 0, "other", "Amount of the extra fee$n", 1, u); if (o.label == "other") need(o.name.trim().length > 2 && !SLANG9.containsMatchIn(o.name), "reason", if (SLANG9.containsMatchIn(o.name)) "A proper name for “${o.name}”" else "What the extra fee is for$n", 1, u) } }
        units.forEachIndexed { i, u -> val n = if (units.size > 1) " (${u.name})" else ""; need(u.kind != null, "kind", "Kind of unit$n", 1, i); if (u.kind in HOME9) need(u.bedrooms != null, "bedrooms", "Bedrooms$n", 1, i); if (!land) { need(u.bathrooms != null, "bathrooms", "Bathrooms$n", 1, i); need(u.floor != null && (u.floor != "number" || u.floorNo != null), "floor", "Floor$n", 1, i) } else need((u.size ?: 0.0) > 0, "size", "Land size", 1, i)
            need((u.price ?: 0.0) > 0, "price", (if (sell) "Price" else "Rent") + n, 1, i); if (!sell) need(u.period != null, "period", "Rent period$n", 1, i); need(u.avail != null, "avail", "When it is available$n", 1, i); u.fees?.let { fees(it, n, i) } }
        if (units.any { it.fees == null }) fees(fees, "", null)
        listOf("state" to "State", "city" to "City", "neighbourhood" to "Neighbourhood", "landmarks" to "Street or landmark", "pin" to "Map pin", "confirm" to "Confirm the pin").forEach { (k, l) -> if (k != "confirm" || place["pin"] == true) need(place[k] == true, k, l, 2) }
        need(road != null, "road", "Road", 2); if (!land) { need(power != null, "power", "Power", 2); need(water != null, "water", "Water", 2); need(security.isNotEmpty(), "security", "Security (or None)", 2); need(parking != null, "parking", "Parking spaces (0 is fine)", 2) }
        need(photos >= min, "photos", if (photos > 0) "${min - photos} more photo" + (if (min - photos == 1) "" else "s") else "At least $min photos", 3); return m
    }
    fun fresh(kind: String, beds: Int?, market: String) { units.add(Unit9(JSONObject().put("kind", kind)).also { it.bedrooms = beds; it.avail = "now"; it.period = if (market == "sell") null else if (shortlet) "night" else units.lastOrNull()?.period ?: "year"; if (kind == "self_contain") it.bathrooms = 1 }); open = units.size - 1; view = open }
}
private fun trim(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

// ---------------------------------------------------------------- small controls
@Composable private fun Lab(t: String, need: Boolean = false) = Text(t, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = if (need) Brand.Warn else Brand.Ink)
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun Picks(o: Map<String, String>, on: (String) -> Boolean, pick: (String) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { o.forEach { (k, v) -> Pill(v, on(k), { pick(k) }) } }
@Composable private fun Step9(label: String, v: Int?, min: Int = 0, max: Int = 5000, need: Boolean = false, modifier: Modifier = Modifier, set: (Int) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Lab(label, need)
        Row(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, if (need) Brand.Gold else Brand.Line, RoundedCornerShape(12.dp)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clickable { set(((v ?: (min + 1)) - 1).coerceIn(min, max)) }.semantics { contentDescription = "Less $label" }, contentAlignment = Alignment.Center) { Text("−", fontSize = 20.sp, color = Brand.Ink) }
            Text(v?.toString() ?: "–", Modifier.widthIn(min = 30.dp), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            Box(Modifier.size(44.dp).clickable { set(((v ?: (min - 1).coerceAtLeast(0)) + 1).coerceIn(min, max)) }.semantics { contentDescription = "More $label" }, contentAlignment = Alignment.Center) { Text("+", fontSize = 20.sp, color = Brand.Ink) }
        }
    }
}
@Composable private fun Amount9(v: Double?, label: String, modifier: Modifier = Modifier, set: (Double?) -> Unit) {
    var s by remember { mutableStateOf(v?.let { trim(it) } ?: "") }
    LaunchedEffect(v) { if (s.replace(",", "").toDoubleOrNull() != v) s = v?.let { trim(it) } ?: "" }
    Column(modifier) { LsField(s, { x -> s = x.filter { it.isDigit() || it == '.' || it == ',' }.take(16); set(s.replace(",", "").toDoubleOrNull()) }, label, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)); if ((v ?: 0.0) >= 1000) Text(String.format(java.util.Locale.UK, "%,.0f", v), Modifier.padding(start = 4.dp, top = 3.dp), color = Brand.PrimaryDark, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
}
@Composable private fun Drop9(label: String, o: Map<String, String>, v: String?, need: Boolean = false, modifier: Modifier = Modifier, set: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Lab(label, need)
        Box {
            Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, if (need) Brand.Gold else Brand.Line, RoundedCornerShape(12.dp)).clickable { open = true }.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(o[v] ?: "Choose", Modifier.weight(1f), color = if (v == null) Brand.Muted else Brand.Ink, fontSize = 14.sp); Icon(Icons.Outlined.ExpandMore, null, tint = Brand.Muted)
            }
            DropdownMenu(open, { open = false }) { o.forEach { (k, t) -> DropdownMenuItem({ Text(t) }, { set(k); open = false }) } }
        }
    }
}

// ---------------------------------------------------------------- the building: each kind of unit is a floor, lit windows are the free units
@Composable internal fun Windows9(open: Int, total: Int, max: Int = 10) {
    val t = minOf(total, max); val lit = if (total > t) maxOf(if (open > 0) 1 else 0, Math.round(open * t / total.toFloat())) else open
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { repeat(t) { i -> Box(Modifier.size(12.dp, 15.dp).clip(RoundedCornerShape(2.dp)).background(if (i < lit) Color(0xFFFBBF24) else Color(0x33FFFFFF))) } }
}
class Floor9(val name: String, val right: String, val open: Int, val total: Int, val rank: Int)
@Composable internal fun Building9(floors: List<Floor9>, on: Int, modifier: Modifier = Modifier, pick: ((Int) -> Unit)? = null) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color(0xFFDDF0EB)).padding(top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(20.dp).clip(CutCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(Brand.Primary))
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
            if (floors.isEmpty()) Box(Modifier.fillMaxWidth().height(64.dp).background(Brand.Deep), contentAlignment = Alignment.Center) { Text("Your units appear here", color = Color.White, fontSize = 12.5.sp) }
            floors.withIndex().sortedWith(compareByDescending<IndexedValue<Floor9>> { it.value.rank }.thenBy { it.index }).forEach { (i, f) ->
                Column(Modifier.fillMaxWidth().background(if (i == on && floors.size > 1) Brand.Primary else Brand.Deep).then(if (pick != null) Modifier.clickable(onClickLabel = "Show " + f.name) { pick(i) } else Modifier).padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row { Text(f.name, Modifier.weight(1f), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp); Text(f.right, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                    Row(verticalAlignment = Alignment.CenterVertically) { Windows9(f.open, f.total); Spacer(Modifier.weight(1f)); Text(if (f.open > 0) "${f.open} free" else "Taken", color = Color.White, fontSize = 11.5.sp) }
                }
                Box(Modifier.fillMaxWidth().height(2.dp).background(Brand.Primary))
            }
        }
        Box(Modifier.fillMaxWidth().height(8.dp).background(Color(0xFF9CC8A4)))
    }
}
@Composable internal fun CostBox9(title: String, c: Cost9, currency: String, period: String?, sell: Boolean, inspection: Double?) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        if (title.isNotEmpty()) Text(title, fontWeight = FontWeight.Bold, color = Brand.Ink)
        c.rows.forEach { (l, v) -> Row { Text(l, Modifier.weight(1f), color = Brand.Muted, fontSize = 13.5.sp); Text(if (v == 0.0) "None" else money(v, currency), color = Brand.Ink, fontSize = 13.5.sp) } }
        HorizontalDivider(color = Color(0x330F766E))
        Row { Text(if (sell) "Total to buy" else if (period == "night" || period == "week") "Total for one $period" else "Total to move in", Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text(money(c.move, currency), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.PrimaryDark) }
        c.renew?.let { Row { Text(if (period == "month") "Each later month" else "Each later year", Modifier.weight(1f), color = Brand.Muted, fontSize = 13.5.sp); Text(money(it, currency), color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) } }
        inspection?.let { Row { Text("Inspection fee, before viewing", Modifier.weight(1f), color = Brand.Muted, fontSize = 13.5.sp); Text(if (it == 0.0) "Free" else money(it, currency), color = Brand.Ink, fontSize = 13.5.sp) } }
    }
}

// ---------------------------------------------------------------- fees
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FeeLine9(title: String, hint: String, f: Fee9, sym: String, need: Boolean, free: Boolean = false, noPct: Boolean = false, extra: @Composable ColumnScope.() -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column { Lab(title, need); if (hint.isNotEmpty()) Text(hint, color = Brand.Muted, fontSize = 12.sp) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { Pill(if (free) "Free" else "None", f.t == "none", { f.t = "none"; f.v = null }); Pill(sym, f.t == "amt", { f.t = "amt" }); if (!noPct) Pill("%", f.t == "pct", { f.t = "pct" }) }
        if (f.t != null && f.t != "none") { Amount9(f.v, if (f.t == "pct") "Percent of the price" else "Amount", Modifier.fillMaxWidth()) { f.v = it }; extra() }
    }
    HorizontalDivider(color = Brand.Line)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Fees9Form(f: Fees9, currency: String, sell: Boolean, stay: Boolean, need: Set<String>) {
    val sym = money(0.0, currency).filter { !it.isDigit() && it != '.' && it != ',' }.trim().ifEmpty { currency }
    FeeLine9("Agent fee", "", f.agent, sym, "agent" in need); FeeLine9("Legal fee", "Agreement and documents", f.legal, sym, "legal" in need)
    if (!sell) {
        FeeLine9("Caution deposit", "Kept against damage", f.caution, sym, "caution" in need) { Lab("Given back at the end?", "refundable" in need); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Refundable", f.caution.refundable == true, { f.caution.refundable = true }); Pill("Not refundable", f.caution.refundable == false, { f.caution.refundable = false }) } }
        FeeLine9("Service charge", "Paid every year", f.service, sym, "service" in need) { LsField(f.service.note, { f.service.note = it.take(120) }, "What it covers, e.g. security, waste, light") }
        if (!stay) { Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Column { Lab("Renewal rent", "renewal" in need); Text("From the second year", color = Brand.Muted, fontSize = 12.sp) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Same as rent", f.renewSame == true, { f.renewSame = true }); Pill("Different", f.renewSame == false, { f.renewSame = false }) }; if (f.renewSame == false) Amount9(f.renew, "Renewal rent", Modifier.fillMaxWidth()) { f.renew = it } }; HorizontalDivider(color = Brand.Line) }
    }
    FeeLine9("Inspection fee", "Paid before viewing", f.inspection, sym, "inspection" in need, free = true, noPct = true)
    f.other.toList().forEach { o -> Column(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) { Lab(if (o.label == "other") "Other fee" else OTHER9[o.label] ?: "Other fee"); Spacer(Modifier.weight(1f)); TextButton({ f.other.remove(o) }) { Text("Remove", color = Brand.Danger) } }
        if (o.label == "other") LsField(o.name, { o.name = it.take(60) }, "What is it for?"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill(sym, o.t == "amt", { o.t = "amt" }); Pill("%", o.t == "pct", { o.t = "pct" }) }; Amount9(o.v, if (o.t == "pct") "Percent" else "Amount", Modifier.fillMaxWidth()) { o.v = it } }; HorizontalDivider(color = Brand.Line) }
    Text("Add a fee", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { OTHER9.forEach { (k, v) -> if (k == "other" || f.other.none { it.label == k }) Pill("+ $v", false, { f.other.add(Fee9("amt").also { it.label = k }) }) } }
}

// ---------------------------------------------------------------- units
private val QUICK9 = listOf(Triple("Self contain", "self_contain", 1), Triple("1 bedroom", "flat", 1), Triple("2 bedroom", "flat", 2), Triple("3 bedroom", "flat", 3), Triple("4 bedroom", "flat", 4), Triple("Single room", "room", 1), Triple("Duplex", "duplex", 4), Triple("Shop", "shop", null), Triple("Office", "office", null), Triple("Other", "other", null))
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun UnitsStep9(s: Struct9, market: String, type: String, currency: String, miss: List<Miss9>) {
    val land = LAND9.matches(type); val sell = market == "sell"
    LaunchedEffect(land) { if (land && s.units.none { it.kind == "land" }) { s.units.clear(); s.fresh("land", null, market); s.units[0].period = if (sell) null else "year" } else if (!land && s.units.any { it.kind == "land" }) { s.units.clear(); s.open = -1 } }
    if (!land) { Text("Add every kind of unit in this property. Each has its own rent and its own count.", color = Brand.Muted, fontSize = 13.sp)
        Building9(s.units.map { Floor9(it.name, it.price?.let { p -> money(p, currency) } ?: "", it.open, it.total, it.rank) }, s.view, Modifier.fillMaxWidth(), if (s.units.isEmpty()) null else ({ s.view = it; s.open = it })) }
    s.units.toList().forEachIndexed { i, u -> UnitCard9(s, u, i, land, market, currency, miss.filter { it.unit == i }.map { it.key }.toSet()) }
    if (!land) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brand.MintSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (s.units.isEmpty()) "What is inside? Tap to add" else "Add another unit", fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { QUICK9.forEach { (t, k, b) -> Pill("+ $t", false, { s.fresh(k, b, market) }) } }
    }
    if (s.units.any { it.fees == null }) SolidPanel(Modifier.fillMaxWidth()) {
        Text(if (s.units.size > 1) "Fees for every unit" else "Fees", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink); Text(if (s.units.size > 1) "A unit can have its own fees: open it and choose Own fees." else "Answer each line. “None” is a good answer.", color = Brand.Muted, fontSize = 12.5.sp)
        Fees9Form(s.fees, currency, sell, s.shortlet, miss.filter { it.unit == null }.map { it.key }.toSet())
    }
    s.units.getOrNull(s.view)?.let { u -> s.cost(u, market)?.let { c -> CostBox9(if (s.units.size > 1) u.name else "", c, currency, u.period, sell, null) } }
}
@Composable private fun UnitCard9(s: Struct9, u: Unit9, i: Int, land: Boolean, market: String, currency: String, need: Set<String>) {
    val isOpen = s.open == i; val sell = market == "sell"; val c = s.cost(u, market); val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(if (isOpen) 1.5.dp else 1.dp, if (isOpen) Brand.Primary else if (need.isNotEmpty()) Brand.Gold else Brand.Line, RoundedCornerShape(18.dp))) {
        Row(Modifier.fillMaxWidth().clickable { s.open = if (isOpen) -1 else i; s.view = i }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(u.name + (if (u.label.isNotBlank()) " · " + u.label else ""), fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text(listOf(u.floorText, u.bathrooms?.let { "$it bath" } ?: "", if (land) "" else "${u.open} of ${u.total} available").filter { it.isNotEmpty() }.joinToString(" · "), color = Brand.Muted, fontSize = 12.5.sp) }
            Column(horizontalAlignment = Alignment.End) { Text(u.price?.let { money(it, currency) } ?: "Add price", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); if (c != null && !sell) Text(money(c.move, currency) + " to move in", color = Brand.Muted, fontSize = 12.sp) else if (need.isNotEmpty()) Text("${need.size} to answer", color = Brand.Warn, fontSize = 12.sp) }
        }
        if (isOpen) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!land) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Drop9("Kind of unit", KINDS9, u.kind, "kind" in need, Modifier.weight(1f)) { u.kind = it; if (it in ONE9) u.bedrooms = 1 else if (it !in HOME9) u.bedrooms = null }; Drop9("Floor", FLOOR9, u.floor, "floor" in need, Modifier.weight(1f)) { u.floor = it } }
                if (u.floor == "number") Step9("Which floor?", u.floorNo, 0, 200, u.floorNo == null) { u.floorNo = it }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (u.kind in HOME9 && u.kind !in ONE9) Step9("Bedrooms", u.bedrooms, 0, 60, "bedrooms" in need, Modifier.weight(1f)) { u.bedrooms = it }; Step9("Bathrooms", u.bathrooms, 0, 60, "bathrooms" in need, Modifier.weight(1f)) { u.bathrooms = it } }
            }
            Lab(if (sell) "Price" else "Rent", "price" in need); Amount9(u.price, "Amount in $currency", Modifier.fillMaxWidth()) { u.price = it }
            if (!sell) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (if (s.shortlet) listOf("night", "week") else listOf("year", "month")).forEach { p -> Pill("per $p", u.period == p, { u.period = p }) } }
            Lab("Available", "avail" in need)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Now", u.avail == "now", { u.avail = "now" }); Pill(if (u.avail != null && u.avail != "now") "From ${u.avail}" else "From a date", u.avail != null && u.avail != "now", {
                val d = java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_MONTH, 14) }; android.app.DatePickerDialog(ctx, { _, y, m, day -> u.avail = String.format(java.util.Locale.US, "%04d-%02d-%02d", y, m + 1, day) }, d.get(java.util.Calendar.YEAR), d.get(java.util.Calendar.MONTH), d.get(java.util.Calendar.DAY_OF_MONTH)).show() }) }
            if (!land) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Step9("How many like this", u.total, 1, 5000, false, Modifier.weight(1f)) { n -> u.open = (u.open + n - u.total).coerceIn(0, n); u.total = n }; Step9("Available now", u.open, 0, u.total, "open" in need, Modifier.weight(1f)) { u.open = it } }
            if (!land) { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Step9("Toilets", u.toilets, 0, 60, false, Modifier.weight(1f)) { u.toilets = it }; Spacer(Modifier.weight(1f)) }
                Lab("Furnishing"); Picks(linkedMapOf("unfurnished" to "Unfurnished", "semi-furnished" to "Semi", "furnished" to "Furnished"), { u.furnishing == it }) { u.furnishing = if (u.furnishing == it) null else it } }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) { Amount9(u.size, if (land) "Land size" else "Size (optional)", Modifier.weight(1f)) { u.size = it }; Drop9("Measured in", linkedMapOf("sqm" to "sqm", "sqft" to "sq ft", "plot" to "plot", "acre" to "acre", "hectare" to "hectare"), u.sizeUnit, false, Modifier.weight(0.7f)) { u.sizeUnit = it } }
            LsField(u.note, { u.note = it.take(300) }, "Note (optional), e.g. big kitchen, balcony")
            if (s.units.size > 1) { Lab("Fees"); Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Same as the others", u.fees == null, { u.fees = null }); Pill("Own fees", u.fees != null, { if (u.fees == null) u.fees = Fees9.of(s.fees.json()) }) }; u.fees?.let { Fees9Form(it, currency, sell, s.shortlet, need) } }
            PrimaryButton("Done", { s.open = -1 }, Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { if (!land) OutlineButton("Copy this unit", { s.units.add(i + 1, Unit9(u.json().apply { remove("id") })); s.open = i + 1; s.view = i + 1 }, Modifier.weight(1f)); if (s.units.size > 1) OutlineButton("Remove", { s.units.removeAt(i); s.open = -1; s.view = 0 }, Modifier.weight(1f)) }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun PropertyStep9(s: Struct9, market: String, type: String, types: List<String>, need: Set<String>, setMarket: (String) -> Unit, setType: (String) -> Unit) {
    Lab("Purpose"); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) {
        fun set(m: String, stay: Boolean) { setMarket(m); s.shortlet = stay; s.units.forEach { it.period = if (m == "sell") null else if (stay) "night" else if (it.period in setOf("year", "month")) it.period else "year" } }
        Pill("For rent", market == "rent" && !s.shortlet, { set("rent", false) }); Pill("For sale", market == "sell", { set("sell", false) }); Pill("Short stay", market == "rent" && s.shortlet, { set("rent", true) }) }
    Lab("Property type", "type" in need); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { types.forEach { t -> Pill(t, type == t, { setType(t) }) } }
    Text("Several kinds of units in one place? Choose Building. You add each kind of unit in the next step.", color = Brand.Muted, fontSize = 12.5.sp)
    if (!LAND9.matches(type)) { Lab("Condition", "condition" in need); Picks(COND9, { s.condition == it }) { s.condition = it }; Step9("Floors in the building (optional)", s.floors, 1, 200) { s.floors = it } }
}
@Composable internal fun AccessStep9(s: Struct9, type: String, need: Set<String>) {
    val land = LAND9.matches(type); Text("Power, water and access", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.Ink)
    if (!land) { Lab("Power", "power" in need); Picks(POWER9, { s.power == it }) { s.power = it }; Lab("Water", "water" in need); Picks(WATER9, { s.water == it }) { s.water = it } }
    Lab("Road", "road" in need); Picks(ROAD9, { s.road == it }) { s.road = it }
    if (!land) { Lab("Security (choose all that apply)", "security" in need); Picks(SEC9, { it in s.security }) { k -> if (k == "none") { val on = "none" in s.security; s.security.clear(); if (!on) s.security.add("none") } else { s.security.remove("none"); if (k in s.security) s.security.remove(k) else s.security.add(k) } }; Step9("Parking spaces", s.parking, 0, 9999, "parking" in need) { s.parking = it } }
}
/** Paste an advert: the website reads it and fills the form. */
@Composable internal fun Paste9(session: Session, onRead: (JSONObject) -> Unit) {
    var open by remember { mutableStateOf(false) }; var text by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brand.MintSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(Icons.Outlined.ContentPaste, null, tint = Brand.Primary); Column(Modifier.weight(1f)) { Text("Paste from WhatsApp", fontWeight = FontWeight.ExtraBold, color = Brand.Ink); Text(note.ifEmpty { "We fill the form for you" }, color = Brand.Muted, fontSize = 12.5.sp) }; Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = Brand.Muted) }
        if (open) { LsField(text, { text = it.take(8000) }, "Paste your advert here", singleLine = false, minLines = 5)
            PrimaryButton("Fill the form", { busy = true; note = "Reading…"; scope.launch { online { session.fresh("POST", "/listings/read-text", JSONObject().put("text", text)) }.onSuccess { onRead(it); note = "Filled " + it.optInt("found") + " details. Check them below."; open = false }.onFailure { note = friendly(it) }; busy = false } }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && !busy, loading = busy) }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Missing9(m: List<Miss9>, jump: (Miss9) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (m.isEmpty()) Brand.MintSoft else Brand.WarnSoft).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (m.isEmpty()) "Everything is in. You can publish." else "${m.size} answer" + (if (m.size == 1) " is" else "s are") + " still needed. Tap one to answer it.", fontWeight = FontWeight.Bold, color = if (m.isEmpty()) Brand.PrimaryDark else Brand.Warn)
        if (m.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy((-4).dp)) { m.forEach { x -> Pill(x.label, false, { jump(x) }) } }
    }
}

// ---------------------------------------------------------------- edit a property already on the server, or add a unit to it
@Composable
fun PropertyFormScreen(session: Session, repo: Repo, r: PropertyFormRoute, onClose: () -> Unit, openPage: (String, String) -> Unit) {
    val scope = rememberCoroutineScope(); val s = remember { Struct9() }; var o by remember { mutableStateOf<JSONObject?>(null) }; var types by remember { mutableStateOf<List<String>>(emptyList()) }; var error by remember { mutableStateOf("") }; var busy by remember { mutableStateOf(false) }; var note by remember { mutableStateOf("") }
    var market by remember { mutableStateOf("rent") }; var type by remember { mutableStateOf("") }; val t = remember { mutableStateMapOf<String, String>() }; var lat by remember { mutableStateOf<Double?>(null) }; var lng by remember { mutableStateOf<Double?>(null) }; var sure by remember { mutableStateOf(false) }; var tab by remember { mutableIntStateOf(if (r.add) 1 else 0) }; var autoTitle by remember { mutableStateOf(false) }
    val ctx = androidx.compose.ui.platform.LocalContext.current; var sending by remember { mutableStateOf(false) }; var added by remember { mutableIntStateOf(0) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty() && !sending) scope.launch {
        sending = true; for (u in uris.take(20)) { val p = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Drafts.addPhoto(ctx, u, false) } ?: continue; online { session.uploadMedia("/listings/${r.id}/media", java.io.File(p), "photos", "image/jpeg", "gallery") }.onSuccess { added++ }.onFailure { note = friendly(it) }; try { java.io.File(p).delete() } catch (e: Exception) { } }; sending = false } }
    fun load() { error = ""; scope.launch { online { repo.listingForm() }.onSuccess { f -> types = f.optJSONArray("types").strings() }; online { session.fresh("GET", "/listings/${r.id}/form") }.onSuccess { j -> val f = j.optJSONObject("fields") ?: JSONObject(); if (f.str("market") == "buy") { onClose(); editProperty9(r.id, "buy", relist = r.relist); return@onSuccess }; market = if (f.str("market") == "sell") "sell" else "rent"; type = f.str("type"); listOf("title", "description", "currency", "country", "state", "city", "neighbourhood", "address", "landmarks", "location_privacy").forEach { k -> t[k] = f.str(k) }; lat = if (f.isNull("lat")) null else f.optDouble("lat"); lng = if (f.isNull("lng")) null else f.optDouble("lng"); sure = f.optBoolean("loc_consent"); s.load(j.optJSONArray("units"), j.optJSONObject("facts")); added = 0; o = j }.onFailure { error = friendly(it) } } }
    LaunchedEffect(r.id) { load() }
    val j = o; Column(Modifier.fillMaxSize().background(Color.White)) {
        StatusBar(darkBackground = false); TopBar(if (r.relist) "Relist property" else "Edit property", onClose)
        if (j == null) { EmptyState("Getting your property", error.ifEmpty { "One moment." }); if (error.isNotEmpty()) PrimaryButton("Try again", { load() }, Modifier.padding(16.dp).fillMaxWidth()); return@Column }
        val photos = j.optInt("photos") + added; val cur = t["currency"]?.ifEmpty { "NGN" } ?: "NGN"
        val miss = s.missing(market, type, mapOf("state" to !t["state"].isNullOrBlank(), "city" to !t["city"].isNullOrBlank(), "neighbourhood" to !t["neighbourhood"].isNullOrBlank(), "landmarks" to (!t["landmarks"].isNullOrBlank() || !t["address"].isNullOrBlank()), "pin" to (lat != null && lng != null), "confirm" to sure), photos, j.optInt("min_photos", 4)); val need = miss.map { it.key }.toSet(); val live = j.str("status") == "published"
        fun save(publish: Boolean) { busy = true; note = ""; scope.launch {
            val b = s.put(JSONObject().put("market", market).put("type", type).put("draft", !live).put("title", t["title"]).put("title_auto", if (autoTitle || t["title"].isNullOrBlank()) "1" else "").put("description", t["description"]).put("currency", cur).put("country", t["country"]).put("state", t["state"]).put("city", t["city"]).put("neighbourhood", t["neighbourhood"]).put("address", t["address"]).put("landmarks", t["landmarks"]).put("location_privacy", t["location_privacy"]).put("negotiable", j.optJSONObject("fields")?.optBoolean("negotiable") == true)); if (lat != null && lng != null) { b.put("lat", lat).put("lng", lng); if (sure) b.put("loc_consent", true) }
            online { session.fresh("POST", "/listings/${r.id}/form", b) }.onSuccess { x -> if (!publish) { note = x.str("message").ifEmpty { "Saved." }; load() } else online { session.fresh("POST", if (r.relist) "/listings/${r.id}/relist" else "/listings/${r.id}/publish", JSONObject()) }.onSuccess { y -> note = y.str("message").ifEmpty { "Your property is live." }; load() }.onFailure { note = "Saved. " + friendly(it); NinGate.on(it) } }.onFailure { note = friendly(it) }; busy = false } }
        ScrollableTabRow(tab, containerColor = Color.White, contentColor = Brand.Primary, edgePadding = 8.dp) { listOf("Property", "Units & price", "Location", "Text").forEachIndexed { i, n -> Tab(tab == i, { tab = i }, text = { Text(n + (miss.count { m -> m.step == i }.let { c -> if (c > 0) " ($c)" else "" }), fontWeight = FontWeight.Bold) }) } }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (note.isNotEmpty()) NoticeBar(note) { note = "" }
            when (tab) {
                0 -> { PropertyStep9(s, market, type, types.ifEmpty { listOf(type) }, need, { market = it }, { type = it }); Lab("Photos: $photos", "photos" in need); PrimaryButton(if (sending) "Adding photos…" else "Add photos", { picker.launch("image/*") }, Modifier.fillMaxWidth(), enabled = !sending, loading = sending); OutlineButton("Arrange or remove photos", { openPage("Photos and videos", "/account/listings/${r.id}/edit" + (if (r.relist) "?relist=1" else "")) }, Modifier.fillMaxWidth()); if ("photos" in need) Text("At least ${j.optInt("min_photos", 4)} photos are needed.", color = Brand.Warn, fontSize = 13.sp) }
                1 -> UnitsStep9(s, market, type, cur, miss.filter { it.step == 1 })
                2 -> { listOf("state" to "State", "city" to "City or town", "neighbourhood" to "Neighbourhood", "address" to "Street or address", "landmarks" to "Nearest landmark").forEach { (k, l) -> LsField(t[k] ?: "", { t[k] = it.take(120) }, l + if (k in need) " (needed)" else "") }; PinSection(session, lat, lng, listOf(t["address"], t["neighbourhood"], t["city"]).filter { !it.isNullOrBlank() }.joinToString(", "), t["location_privacy"]?.ifEmpty { "area" } ?: "area", sure, { p -> lat = p.lat; lng = p.lng; sure = false }, { t["location_privacy"] = it }, { sure = it }); AccessStep9(s, type, need) }
                else -> { Pill("Write the title for me", autoTitle, { autoTitle = !autoTitle }); if (!autoTitle) LsField(t["title"] ?: "", { t["title"] = it.take(140) }, "Title"); LsField(t["description"] ?: "", { t["description"] = it.take(6000) }, "Description (optional)", singleLine = false, minLines = 6); Missing9(miss) { m -> tab = minOf(m.step, 2); if (m.step == 3) tab = 0; m.unit?.let { s.open = it; s.view = it } } }
            }
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (live) PrimaryButton("Save changes", { save(false) }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy)
            else { PrimaryButton(if (miss.isEmpty()) (if (r.relist) "Save and relist" else "Save and publish") else "${miss.size} answers left", { if (miss.isEmpty()) save(true) else { val m = miss.first(); tab = if (m.step == 3) 0 else m.step; m.unit?.let { s.open = it; s.view = it } } }, Modifier.fillMaxWidth(), enabled = !busy, loading = busy); OutlineButton("Save", { if (!busy) save(false) }, Modifier.fillMaxWidth()) }
        }
    }
}

// ---------------------------------------------------------------- the public page: choose a unit, see its true cost
@Composable
internal fun UnitSwitcher9(repo: Repo, id: Int, v: JSONObject, currency: String, own: Boolean, edit: () -> Unit, ask: (String) -> Unit) {
    val us = v.optJSONArray("units").objects(); if (us.isEmpty()) return; val multi = v.optBoolean("multi"); val sell = v.str("market") == "sell"; val scope = rememberCoroutineScope()
    var on by remember(id) { mutableIntStateOf(us.indices.filter { us[it].optInt("open") > 0 }.minByOrNull { us[it].optDouble("price") } ?: 0) }; val open = remember(id) { mutableStateListOf<Int>().also { l -> us.forEach { l.add(it.optInt("open")) } } }; var msg by remember { mutableStateOf("") }
    SolidPanel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Bottom) { Text(if (multi) "Choose your unit" else "What it costs", Modifier.weight(1f), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink); if (v.optInt("total") > 1) Text("${open.sum()} of ${v.optInt("total")} available", color = Brand.Muted, fontSize = 13.sp) }
        if (multi) Building9(us.mapIndexed { i, u -> val f = u.str("floor"); Floor9(u.str("name") + (if (u.str("label").isNotEmpty()) " · " + u.str("label") else ""), money(u.optDouble("price"), currency), open[i], u.optInt("total", 1), Regex("^Floor (\\d+)").find(f)?.let { 10 + it.groupValues[1].toInt() } ?: if (f == "Upstairs") 9 else 1) }, on, Modifier.fillMaxWidth()) { on = it }
        val u = us[on]; val t = u.optJSONObject("totals"); fun plural(n: Int, w: String) = "$n $w" + if (n == 1) "" else "s"
        if (multi) Text(u.str("name") + (if (u.str("label").isNotEmpty()) " · " + u.str("label") else ""), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 16.sp)
        Text(listOf(u.str("floor"), if (u.isNull("bedrooms")) "" else plural(u.optInt("bedrooms"), "bedroom"), if (u.isNull("bathrooms")) "" else plural(u.optInt("bathrooms"), "bathroom"), u.str("furnishing"), u.str("avail")).filter { it.isNotEmpty() }.joinToString(" · "), color = Brand.Muted, fontSize = 13.sp)
        if (u.str("note").isNotEmpty()) Text(u.str("note"), color = Brand.Ink, fontSize = 13.5.sp)
        if (t != null) CostBox9("", Cost9(t.optJSONArray("rows").objects().map { r -> (r.str("label") + (if (r.isNull("pct") || !r.has("pct")) "" else " (" + trim(r.optDouble("pct")) + "%)") + (if (r.str("note").isNotEmpty()) ", " + r.str("note") else "")) to r.optDouble("amount") }, t.optDouble("move_in"), if (t.isNull("renewal")) null else t.optDouble("renewal")), currency, u.str("period").ifEmpty { null }, sell, if (t.isNull("inspection")) null else t.optDouble("inspection"))
        val ph = u.optJSONArray("photos").strings(); if (ph.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { ph.take(3).forEach { p -> coil.compose.AsyncImage(img(p), u.str("name"), Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(10.dp)), contentScale = androidx.compose.ui.layout.ContentScale.Crop) } }
        if (own) { Step9("Available now, of ${u.optInt("total", 1)}", open[on], 0, u.optInt("total", 1)) { n -> val i = on; val was = open[i]; if (n != was) { open[i] = n; scope.launch { online { repo.session.fresh("POST", "/listings/$id/units/${u.optInt("id")}/open", JSONObject().put("open", n)) }.onSuccess { msg = "Saved." }.onFailure { open[i] = was; msg = friendly(it) } } } }; if (msg.isNotEmpty()) Text(msg, color = Brand.Muted, fontSize = 12.5.sp); OutlineButton("Edit, or add another unit", edit, Modifier.fillMaxWidth()) }
        else if (multi && open[on] > 0) OutlineButton("Ask about this unit", { ask(u.str("name")) }, Modifier.fillMaxWidth())
        val fx = v.optJSONArray("facts").objects(); if (fx.isNotEmpty()) { HorizontalDivider(color = Brand.Line); fx.forEach { f -> Row { Text(f.str("label"), Modifier.weight(0.35f), color = Brand.Muted, fontSize = 13.5.sp); Text(f.str("value"), Modifier.weight(0.65f), color = Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) } } }
    }
}
