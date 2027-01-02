package com.landlordspaces.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private fun JSONArray?.texts(): List<String> {
    val out = ArrayList<String>()
    if (this != null) for (i in 0 until length()) out.add(optString(i))
    return out
}

internal fun statusText(d: Draft): String = when (d.state) {
    "queued" -> "Waiting for network. It will send by itself."
    "sending" -> d.note.ifBlank { "Sending..." }
    "sent" -> d.note.ifBlank { "Saved to your account as a draft. Open My Properties and tap Publish now." }
    "failed" -> d.note.ifBlank { "The server could not accept this property." }
    else -> d.note.ifBlank { "Draft saved on this phone." }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ListingEditor(session: Session, form: JSONObject, existing: Draft?, ctx: android.content.Context, onClose: () -> Unit, startMarket: String = "") {
    val scope = rememberCoroutineScope()
    val formNew = form.has("structured"); val strict9 = form.optBoolean("structured", false); val minPhotos = form.optInt("min_photos", 0); val teamCheck = form.optBoolean("media_review", false)
    var going by remember { mutableStateOf<Pair<String, Boolean>?>(null) }; var made by remember { mutableStateOf(existing) } // v3.30.35: the publishing screen
    // v3.41.0: after 3 properties the NIN comes first. Asked fresh, so a member who has just verified is not stopped.
    var ninText by remember { mutableStateOf("") }
    if (existing == null) LaunchedEffect(Unit) { online { session.fresh("GET", "/listing-form") }.onSuccess { ninText = it.optJSONObject("nin")?.optString("message").orEmpty() } }
    val markets = form.optJSONArray("markets").texts().ifEmpty { listOf("sell", "rent", "buy") }
    val types = form.optJSONArray("types").texts()
    val currencies = form.optJSONArray("currencies").texts().ifEmpty { listOf("NGN") }
    val amenityList = form.optJSONArray("amenities").texts()
    val furnishList = form.optJSONArray("furnishing").texts()
    val defaults = form.optJSONObject("defaults") ?: JSONObject()
    val f = existing?.fields ?: JSONObject()

    var title by remember { mutableStateOf(f.optString("title")) }
    var description by remember { mutableStateOf(f.optString("description")) }
    var market by remember { mutableStateOf(f.optString("market").ifEmpty { startMarket.takeIf { it in markets } ?: markets.first() }) }
    var type by remember { mutableStateOf(f.optString("type")) }
    if (ninText.isNotEmpty() && market != "buy") NinAsk(ninText, { onClose(); Nav621.open(IdNinRoute) }, onClose, if ("buy" in markets) ({ market = "buy" }) else null)
    var price by remember { mutableStateOf(f.optString("price")) }
    var currency by remember { mutableStateOf(f.optString("currency").ifEmpty { defaults.optString("currency", currencies.first()) }) }
    var period by remember { mutableStateOf(f.optString("price_period").ifEmpty { "year" }) }
    var negotiable by remember { mutableStateOf(f.optBoolean("negotiable", false)) }
    var beds by remember { mutableStateOf(f.optString("bedrooms")) }
    var baths by remember { mutableStateOf(f.optString("bathrooms")) }
    var toilets by remember { mutableStateOf(f.optString("toilets")) }
    var parking by remember { mutableStateOf(f.optString("parking")) }
    var furnishing by remember { mutableStateOf(f.optString("furnishing")) }
    var city by remember { mutableStateOf(f.optString("city").ifEmpty { defaults.optString("city") }) }
    var state by remember { mutableStateOf(f.optString("state").ifEmpty { defaults.optString("state") }) }
    var address by remember { mutableStateOf(f.optString("address")) }
    var pinLat by remember { mutableStateOf(if (f.has("lat") && !f.isNull("lat")) f.optDouble("lat") else null) }
    var pinLng by remember { mutableStateOf(if (f.has("lng") && !f.isNull("lng")) f.optDouble("lng") else null) }
    // v3.30.21: units, fees and building facts (Units659.kt). A draft written with an older version becomes a property with one unit.
    val st = remember { Struct9().also { s -> if (f.has("units_json")) s.load(try { JSONArray(f.optString("units_json")) } catch (e: Exception) { null }, try { JSONObject(f.optString("facts_json")) } catch (e: Exception) { null })
        else if (f.optString("price").isNotEmpty() || f.optString("bedrooms").isNotEmpty()) s.units.add(Unit9(JSONObject().put("kind", when (type.lowercase()) { "house" -> "house"; "apartment", "flat" -> "flat"; "room" -> "room"; "office" -> "office"; "shop" -> "shop"; "warehouse" -> "warehouse"; "land" -> "land"; else -> "other" }).put("bedrooms", beds.toIntOrNull() ?: JSONObject.NULL).put("bathrooms", baths.toIntOrNull() ?: JSONObject.NULL).put("price", price.toDoubleOrNull() ?: JSONObject.NULL).put("period", if (market == "rent") period else JSONObject.NULL).put("avail", "now"))) } }
    var hood by remember { mutableStateOf(f.optString("neighbourhood")) }
    var landmark by remember { mutableStateOf(f.optString("landmarks")) }
    var titleAuto by remember { mutableStateOf(f.optString("title").isEmpty() || f.optString("title_auto") == "1") }
    var privacy by remember { mutableStateOf(f.optString("location_privacy").ifEmpty { "area" }) }
    var pinConfirmed by remember { mutableStateOf(f.optBoolean("loc_consent")) }
    val amenities = remember { mutableStateListOf<String>().also { l -> f.optJSONArray("amenities").texts().forEach { l.add(it) } } }
    val photos = remember { mutableStateListOf<String>().also { l -> existing?.photos?.forEach { l.add(it) } } }
    val addedNow = remember { mutableListOf<String>() }
    val removedOld = remember { mutableListOf<String>() }
    var adding by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    // v3.27.0: the List Property wizard, one step at a time; ownership documents travel with the draft and go up after it is sent
    var step by rememberSaveable { mutableIntStateOf(0) }
    // v3.30.12: a similar listing this member closed before is offered for reuse once type, bedrooms and place are known. It never blocks.
    var similar by remember { mutableStateOf<JSONObject?>(null) }
    var different by remember { mutableStateOf(f.optBoolean("different_unit")) }
    var unitLabel by remember { mutableStateOf(f.optString("unit_label")) }
    var ownership by remember { mutableStateOf(f.optString("ownership_info")) }
    val docs = remember { mutableStateListOf<Pair<String, String>>().also { l -> f.optJSONArray("_docs")?.let { a -> for (i in 0 until a.length()) a.optJSONObject(i)?.let { o -> l.add(o.optString("path") to o.optString("type")) } } } }
    var docType by remember { mutableStateOf(DOC_TYPES622.first()) }
    val docPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val saved = withContext(Dispatchers.IO) { uris.take(5 - docs.size).mapNotNull { u -> Drafts.keepDoc(ctx, u) } }
            saved.forEach { docs.add(it to docType) }
        }
    }

    // v3.30.7: four ways to add media. Camera photos and videos are labelled cam_ (they can go live at once), gallery ones gal_ (a quick team check).
    val photoCount = { photos.count { !Drafts.isVideo(it) } }
    val videoCount = { photos.count { Drafts.isVideo(it) } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            adding = true
            val room = 20 - photoCount()
            val paths = withContext(Dispatchers.IO) { uris.take(room).mapNotNull { Drafts.addPhoto(ctx, it, false) } }
            paths.forEach { photos.add(it); addedNow.add(it) }
            adding = false
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            adding = true; error = ""
            for (u in uris.take(MAX_VIDEOS - videoCount())) {
                val (path, why) = withContext(Dispatchers.IO) { Drafts.addVideo(ctx, u, false) }
                if (path != null) { photos.add(path); addedNow.add(path) } else error = why
            }
            adding = false
        }
    }

    // Native camera: written to the app's private cache, then kept with the draft and labelled as taken with the camera.
    var shot by remember { mutableStateOf<android.net.Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = shot
        if (ok && u != null && photoCount() < 20) scope.launch {
            adding = true
            val path = withContext(Dispatchers.IO) { Drafts.addPhoto(ctx, u, true) }
            if (path != null) { photos.add(path); addedNow.add(path) }
            try { ctx.contentResolver.delete(u, null, null) } catch (e: Exception) { }
            adding = false
        }
    }
    var clip by remember { mutableStateOf<android.net.Uri?>(null) }
    val recorder = rememberLauncherForActivityResult(RecordVideo()) { ok ->
        val u = clip
        if (ok && u != null && videoCount() < MAX_VIDEOS) scope.launch {
            adding = true; error = ""
            val (path, why) = withContext(Dispatchers.IO) { Drafts.addVideo(ctx, u, true) }
            if (path != null) { photos.add(path); addedNow.add(path) } else error = why
            try { ctx.contentResolver.delete(u, null, null) } catch (e: Exception) { }
            adding = false
        }
    }
    fun takePhoto() {
        try {
            val f = File(ctx.cacheDir, "cam_" + System.currentTimeMillis() + ".jpg")
            val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            shot = u
            camera.launch(u)
        } catch (e: Exception) { error = "The camera could not open on this phone." }
    }
    fun recordVideo() {
        try {
            val f = File(ctx.cacheDir, "vid_" + System.currentTimeMillis() + ".mp4")
            val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            clip = u
            recorder.launch(u)
        } catch (e: Exception) { error = "The video camera could not open on this phone." }
    }

    fun cancel() {
        addedNow.forEach { try { File(it).delete() } catch (e: Exception) { } }
        onClose()
    }

    val firstPhoto = photos.firstOrNull { !Drafts.isVideo(it) }
    if (market != "buy") beds = st.units.firstOrNull()?.bedrooms?.toString() ?: ""
    fun miss() = if (market == "buy") emptyList() else st.missing(market, type, mapOf("state" to state.isNotBlank(), "city" to city.isNotBlank(), "neighbourhood" to hood.isNotBlank(), "landmarks" to (address.isNotBlank() || landmark.isNotBlank()), "pin" to (pinLat != null), "confirm" to pinConfirmed), photoCount(), minPhotos)
    LaunchedEffect(type, beds, market, pinLat, pinLng, address, city, step >= 2, firstPhoto, different) {
        if (step < 2 || different || (existing?.serverId ?: 0) > 0) { similar = null; return@LaunchedEffect }
        delay(900)
        online { findRelist(session, type, beds, market, pinLat, pinLng, address, city, firstPhoto) }.onSuccess { similar = it }
    }

    fun commit(send: Boolean, publish: Boolean = false) {
        val best = st.units.filter { (it.price ?: 0.0) > 0 }.minByOrNull { it.price!! }
        val n = if (market == "buy") price.replace(",", "").trim().toDoubleOrNull() else best?.price ?: 0.0
        error = if (market != "buy") (if (type.isEmpty()) "Choose a property type." else if (send && st.units.isEmpty()) "Add at least one unit." else if (send && city.isBlank()) "Enter the city." else "") else when {
            title.trim().length < 8 -> "Give the property a descriptive title (at least 8 characters)."
            description.trim().length < 30 -> "Add a description of at least 30 characters."
            type.isEmpty() -> "Choose a property type."
            n == null || n < 0 -> "Enter a valid price."
            city.trim().isEmpty() -> "Enter the city."
            else -> ""
        }
        if (error.isNotEmpty()) { step = if (type.isEmpty()) 0 else if (market != "buy") (if (st.units.isEmpty()) 1 else 2) else if (city.trim().isEmpty() && title.trim().length >= 8 && description.trim().length >= 30 && n != null && n >= 0) 2 else 1; return }
        val j = JSONObject()
            .put("title", title.trim()).put("description", description.trim()).put("market", market).put("type", type)
            .put("price", n).put("currency", currency).put("negotiable", negotiable)
            .put("bedrooms", beds).put("bathrooms", baths).put("toilets", toilets).put("parking", parking)
            .put("furnishing", furnishing).put("country", defaults.optString("country")).put("state", state.trim()).put("city", city.trim()).put("address", address.trim())
            .put("amenities", JSONArray(amenities.toList()))
        if (market != "buy") {
            st.put(j).put("draft", true).put("neighbourhood", hood.trim()).put("landmarks", landmark.trim()).put("title_auto", if (titleAuto || title.isBlank()) "1" else "").put("bedrooms", best?.bedrooms ?: beds).put("bathrooms", best?.bathrooms ?: "").put("parking", st.parking ?: "").put("furnishing", best?.furnishing ?: "")
            val name = (st.units.firstOrNull()?.name ?: type) + (if (market == "sell") " for sale" else " to rent") + (if (city.isBlank()) "" else " in " + city.trim())
            if (titleAuto || title.isBlank()) j.put("title", name) // shown in My Properties until the website writes the final title
            if (!formNew && description.trim().length < 30) j.put("description", (description.trim() + " " + name + ". Contact us on Landlordspaces for a viewing.").trim())
        }
        if (market == "rent") j.put("price_period", best?.period ?: period)
        if (ownership.isNotBlank()) j.put("ownership_info", ownership.trim())
        if (docs.isNotEmpty() && market != "buy") j.put("_docs", JSONArray(docs.map { JSONObject().put("path", it.first).put("type", it.second) }))
        j.put("location_privacy", privacy)
        if (pinLat != null && pinLng != null) { j.put("lat", pinLat).put("lng", pinLng); if (pinConfirmed) j.put("loc_consent", true) }
        if (different) { j.put("different_unit", true); if (unitLabel.isNotBlank()) j.put("unit_label", unitLabel.trim()) }
        if (send && publish) j.put("_publish", true) // v3.30.6: publish as soon as it is uploaded
        removedOld.forEach { try { File(it).delete() } catch (e: Exception) { } }
        val d = made?.let { Drafts.get(ctx, it.id) ?: it } ?: Draft(java.util.UUID.randomUUID().toString(), j, mutableListOf(), "draft", 0, 0, "", 0L)
        d.fields.optJSONArray("_sent")?.let { j.put("_sent", it) }
        d.fields = j; made = d
        d.photos = photos.toMutableList()
        d.state = if (send) "queued" else "draft"
        d.note = ""
        Drafts.save(ctx, d)
        addedNow.clear() // these files belong to the draft now
        if (send) going = d.id to publish else onClose()
    }

    going?.let { (id, pub) -> PublishScreen(session, id, pub, onEdit = { going = null }, onClose = onClose); return }
    val steps = if (market == "buy") listOf("Listing type", "Details & budget", "Location", "Photos & videos", "Review & publish")
        else listOf("Property", "Units & price", "Location", "Photos & videos", "Ownership documents", "Check & publish")
    val last = steps.size - 1
    if (step > last) step = last
    val name = steps[step]
    fun next() {
        val n = price.replace(",", "").trim().toDoubleOrNull()
        error = when (name) {
            "Listing type" -> if (type.isEmpty()) "Choose a property type." else ""
            "Details & price", "Details & budget" -> when {
                title.trim().length < 8 -> "Give the property a descriptive title (at least 8 characters)."
                description.trim().length < 30 -> "Add a description of at least 30 characters."
                n == null || n < 0 -> "Enter a valid price."
                else -> "" }
            "Location", "Location & pin" -> if (city.trim().isEmpty()) "Enter the city." else ""
            "Property" -> if (type.isEmpty()) "Choose a property type." else ""
            else -> ""
        }
        if (error.isEmpty() && step < last) step += 1
    }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        StatusBar(darkBackground = false)
        TopBar(if (existing == null) "List Property" else "Edit property", { if (step > 0) { step -= 1; error = "" } else cancel() })
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Step " + (step + 1) + " of " + steps.size + " · " + name, fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 15.sp)
            LinearProgressIndicator(progress = { (step + 1f) / steps.size }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp), color = Brand.Primary, trackColor = Brand.MintSoft)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            similar?.let { m -> if (step >= 2) RelistPrompt(m, { cancel(); Nav621.open(PropertyFormRoute(m.optInt("id"), add = m.optBoolean("add_unit"), relist = !m.optBoolean("add_unit"))) }) { different = true; similar = null } }
            if (different && step >= 2 && market != "buy") {
                LsField(unitLabel, { unitLabel = it.take(40) }, "Unit name (optional), for example Flat 2B")
                Text("Only you see the unit name.", color = Brand.Muted, fontSize = 12.5.sp)
            }
            val left = if (market == "buy") emptyList() else miss()
            when (name) {
                "Property" -> {
                    Paste9(session) { o ->
                        o.str("market").let { if (it == "sell" || it == "rent") market = it }; types.firstOrNull { it.equals(o.str("type"), true) }?.let { type = it }; if (o.str("currency") in currencies) currency = o.str("currency")
                        if (o.str("neighbourhood").isNotEmpty()) hood = o.str("neighbourhood"); if (o.str("city").isNotEmpty()) city = o.str("city"); if (o.str("landmarks").isNotEmpty()) landmark = o.str("landmarks"); if (o.str("description").isNotEmpty()) description = o.str("description"); st.merge(o)
                    }
                    PropertyStep9(st, market, type, types, emptySet(), { market = it }, { type = it })
                    TextButton({ market = "buy"; step = 0 }) { Text("Looking for a property instead? Post a request", color = Brand.Primary) }
                }
                "Units & price" -> {
                    UnitsStep9(st, market, type, currency, left.filter { it.step == 1 })
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill(if (negotiable) "Price is negotiable" else "Price is fixed", negotiable, { negotiable = !negotiable }); currencies.forEach { c -> Pill(c, currency == c, { currency = c }) } }
                }
                "Check & publish" -> {
                    if (strict9) Missing9(left) { m -> step = m.step; m.unit?.let { st.open = it; st.view = it } }
                    Building9(st.units.map { Floor9(it.name, it.price?.let { p -> money(p, currency) } ?: "", it.open, it.total, it.rank) }, st.view, Modifier.fillMaxWidth()) { st.view = it }
                    st.units.getOrNull(st.view)?.let { u -> st.cost(u, market)?.let { c -> CostBox9(u.name, c, currency, u.period, market == "sell", (u.fees ?: st.fees).inspection.let { i -> if (i.t == null) null else i.worth(0.0) }) } }
                    Pill("Write the title for me", titleAuto, { titleAuto = !titleAuto })
                    if (!titleAuto) LsField(title, { title = it.take(140) }, "Title")
                    LsField(description, { description = it.take(6000) }, "Anything else to say? (optional)", singleLine = false, minLines = 4)
                    if (amenityList.isNotEmpty()) { Text("Features", fontWeight = FontWeight.SemiBold, color = Brand.Ink); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { amenityList.forEach { a -> Pill(a, amenities.contains(a), { if (amenities.contains(a)) amenities.remove(a) else amenities.add(a) }) } } }
                    if (teamCheck && photos.isNotEmpty()) Text(if (photos.all { Drafts.sourceOf(it) == "camera" }) "Every photo and video was taken with the camera here, so it goes live as soon as it is published." else "Some photos or videos come from the gallery, so our team gives the property a quick check before it goes live.", color = Brand.Muted, fontSize = 12.5.sp)
                }
                "Listing type" -> {
                    Text("Saved on this phone as you go. Nothing needs a connection until you press Save and send.", color = Brand.Muted, fontSize = 13.sp)
                    Text("What are you doing?", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        markets.forEach { m -> Pill(when (m) { "sell" -> "Sell"; "rent" -> "Rent out"; "buy" -> "Property Request"; else -> m }, market == m, { market = m }) }
                    }
                    Text("Property type", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        types.forEach { t -> Pill(t, type == t, { type = t }) }
                    }
                }
                "Details & price", "Details & budget" -> {
                    LsField(title, { title = it }, "Title, for example: 3 bedroom flat in Lekki")
                    LsField(description, { description = it }, "Describe the property (at least 30 characters)", singleLine = false, minLines = 4)
                    LsField(price, { price = it }, if (market == "buy") "Budget" else "Price", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        currencies.forEach { c -> Pill(c, currency == c, { currency = c }) }
                    }
                    if (market == "rent") {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("year", "month", "week", "night").forEach { p -> Pill("per $p", period == p, { period = p }) }
                        }
                    }
                    Pill(if (negotiable) "Price is negotiable" else "Price is fixed", negotiable, { negotiable = !negotiable })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { LsField(beds, { beds = it }, "Bedrooms", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                        Box(Modifier.weight(1f)) { LsField(baths, { baths = it }, "Bathrooms", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { LsField(toilets, { toilets = it }, "Toilets", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                        Box(Modifier.weight(1f)) { LsField(parking, { parking = it }, "Parking spaces", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number)) }
                    }
                    if (furnishList.isNotEmpty()) {
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            furnishList.forEach { x -> Pill(x.replaceFirstChar { it.uppercase() }, furnishing == x, { furnishing = if (furnishing == x) "" else x }) }
                        }
                    }
                    if (amenityList.isNotEmpty()) {
                        Text("Features", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            amenityList.forEach { a -> Pill(a, amenities.contains(a), { if (amenities.contains(a)) amenities.remove(a) else amenities.add(a) }) }
                        }
                    }
                }
                "Location", "Location & pin" -> {
                    LsField(city, { city = it }, "City")
                    LsField(state, { state = it }, "State or region")
                    if (market != "buy") LsField(hood, { hood = it.take(80) }, "Neighbourhood, e.g. Woji")
                    LsField(address, { address = it }, if (market == "buy") "Street or area (optional)" else "Street or address")
                    if (market != "buy") LsField(landmark, { landmark = it.take(120) }, "Nearest landmark")
                    if (market != "buy") PinSection(session, pinLat, pinLng, listOf(address, city).filter { it.isNotBlank() }.joinToString(", "), privacy, pinConfirmed,
                        { p -> pinLat = p.lat; pinLng = p.lng; pinConfirmed = false }, { privacy = it }, { pinConfirmed = it })
                    if (market != "buy") AccessStep9(st, type, left.map { it.key }.toSet())
                }
                "Photos & videos" -> {
                    if (market != "buy") Text(if (minPhotos > 0) "At least $minPhotos clear, real photos: front, sitting room, bedroom, kitchen or bathroom." else "Optional. You can publish now and add photos later. Homes with clear, real photos get more enquiries.", color = if (photoCount() < minPhotos) Brand.Warn else Brand.Muted, fontSize = 13.sp)
                    MediaStep(photos.toList(), adding, photoCount(), videoCount(),
                        onCamera = { if (!adding && photoCount() < 20) takePhoto() },
                        onRecord = { if (!adding && videoCount() < MAX_VIDEOS) recordVideo() else if (videoCount() >= MAX_VIDEOS) error = "You can add up to $MAX_VIDEOS videos." },
                        onPhotos = { if (!adding && photoCount() < 20) picker.launch("image/*") },
                        onVideos = { if (!adding && videoCount() < MAX_VIDEOS) videoPicker.launch("video/*") else if (videoCount() >= MAX_VIDEOS) error = "You can add up to $MAX_VIDEOS videos." },
                        onRemove = { p -> photos.remove(p); if (addedNow.contains(p)) { addedNow.remove(p); try { File(p).delete() } catch (e: Exception) { } } else removedOld.add(p) },
                        onCover = { p -> photos.remove(p); photos.add(0, p) })
                }
                "Ownership documents" -> {
                    Text("Who owns the property, and which title document does it have?", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    LsField(ownership, { ownership = it.take(400) }, "For example: Owned by me, Certificate of Occupancy", singleLine = false, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Lock, null, tint = Brand.Primary, modifier = Modifier.size(18.dp))
                        Text("Documents are optional and private: only our verification team sees them. A property gets the Verified badge after they are reviewed; it is not a legal guarantee.", color = Brand.Muted, fontSize = 12.5.sp)
                    }
                    Text("Document type", fontWeight = FontWeight.SemiBold, color = Brand.Ink)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DOC_TYPES622.forEach { t -> Pill(t, docType == t, { docType = t }) }
                    }
                    docs.toList().forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Description, null, tint = Brand.Primary, modifier = Modifier.size(18.dp))
                            Text(d.second + " · " + File(d.first).name.substringAfter("_"), Modifier.weight(1f).padding(start = 6.dp), fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1)
                            TextButton({ docs.remove(d); try { File(d.first).delete() } catch (e: Exception) { } }) { Text("Remove", color = Brand.Danger) }
                        }
                    }
                    if (docs.size < 5) OutlineButton("Add " + docType + " (photo or PDF)", { docPicker.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")) }, Modifier.fillMaxWidth())
                    Text("You can also add documents later from My Properties.", color = Brand.Muted, fontSize = 12.5.sp)
                }
                else -> {
                    Text("Check before you send", fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 17.sp)
                    val n = price.replace(",", "").trim().toDoubleOrNull()
                    listOf(
                        "Listing type" to (when (market) { "sell" -> "For sale"; "rent" -> "To rent"; else -> "Property Request" } + " · " + type.ifEmpty { "not chosen" }),
                        "Title" to title.ifBlank { "missing" },
                        (if (market == "buy") "Budget" else "Price") to (if (n != null) currency + " " + String.format(java.util.Locale.UK, "%,.0f", n) + (if (market == "rent") " per $period" else "") else "missing"),
                        "Location" to listOf(address, city, state).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { "missing" },
                        "Map pin" to (if (market == "buy") "not needed" else if (pinLat != null) (if (pinConfirmed) "set and confirmed" else "set") else "not set"),
                        "Photos & videos" to (photos.count { !Drafts.isVideo(it) }.toString() + " photos · " + photos.count { Drafts.isVideo(it) } + " videos · " + photos.count { Drafts.sourceOf(it) == "camera" } + " from the camera"),
                    ).plus(if (market != "buy") listOf("Ownership documents" to (if (docs.isEmpty()) "none yet" else docs.size.toString() + " to send")) else emptyList()).forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) { Text(k, Modifier.weight(0.42f), color = Brand.Muted, fontSize = 13.5.sp); Text(v, Modifier.weight(0.58f), color = if (v == "missing") Brand.Danger else Brand.Ink, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    Text("Publish now uploads it and puts it live with the same checks as the website" + (if (market != "buy") " (confirm the map pin if you placed one)" else "") + ". With no connection it waits and publishes by itself when you are back online. A property flagged by our checks is held for a quick team review.", color = Brand.Muted, fontSize = 12.5.sp)
                    if (market != "buy" && photos.none { !Drafts.isVideo(it) }) Text("No photos yet. You can publish without them and add them later.", color = Brand.Muted, fontSize = 13.sp)
                    if (teamCheck && photos.isNotEmpty()) Text(if (photos.all { Drafts.sourceOf(it) == "camera" }) "⚡ Every photo and video was taken with the camera here, so it goes live as soon as it is published."
                        else "Some photos or videos come from the gallery, so our team gives the property a quick check before it goes live.", color = Brand.Muted, fontSize = 12.5.sp)
                    if (market != "buy" && pinLat != null && !pinConfirmed) Text("Tick \"I confirm this pin is the exact property\" on the Location step, or the property stays a draft.", color = Brand.Danger, fontSize = 13.sp)
                }
            }
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step < last) PrimaryButton("Next: " + steps[step + 1], { next() }, Modifier.fillMaxWidth())
            else {
                val m = if (strict9) miss() else emptyList()
                if (m.isNotEmpty()) PrimaryButton("${m.size} answer" + (if (m.size == 1) "" else "s") + " left", { step = m[0].step; m[0].unit?.let { st.open = it; st.view = it } }, Modifier.fillMaxWidth())
                else PrimaryButton("Publish now", { commit(true, publish = true) }, Modifier.fillMaxWidth())
                OutlineButton("Send to my account as a draft", { commit(true) }, Modifier.fillMaxWidth())
                OutlineButton("Save draft on phone only", { commit(false) }, Modifier.fillMaxWidth())
            }
        }
    }
}

/** The website's Verify listing document types (views/account/verify.ejs). */
internal val DOC_TYPES622 = listOf("Certificate of Occupancy", "Deed of Assignment", "Title deed", "Survey plan", "Governor’s consent", "Tenancy / management agreement", "Government ID", "Utility bill", "Other")
