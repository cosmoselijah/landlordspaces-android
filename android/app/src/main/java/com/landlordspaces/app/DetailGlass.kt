package com.landlordspaces.app

import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Bathtub
import androidx.compose.material.icons.outlined.Bed
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SquareFoot
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
private fun Fact(icon: ImageVector, value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = Brand.Primary)
        Text(value, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = Brand.Ink, maxLines = 1)
        Text(label, fontSize = 11.sp, color = Brand.Muted, maxLines = 1)
    }
}

@Composable
private fun Tag(text: String, bg: Color, fg: Color) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) { Text(text, color = fg, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
}

/** Property details in the Glass UI. Photos, facts, Deal Guard, location with in-app directions, booking a viewing through the website's scheduling engine. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DetailGlass(
    repo: Repo, key: String, wide: Boolean, hinge: Hinge?, onBack: () -> Unit, openListing: (Int) -> Unit, openChat: (Int) -> Unit, openWeb: (String, String) -> Unit,
    inCompare: Boolean, onCompare: (Listing) -> Unit, openMap: (MapTarget, Boolean) -> Unit,
) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember(key) { mutableStateOf<Detail?>(null) }
    var loading by remember(key) { mutableStateOf(true) }
    var error by remember(key) { mutableStateOf("") }
    var saved by remember(key) { mutableStateOf(false) }
    var enquiry by remember(key) { mutableStateOf(false) }
    var ask by remember(key) { mutableStateOf("") }
    var booking by remember(key) { mutableStateOf(false) }
    var notice by remember(key) { mutableStateOf("") }
    fun load() { scope.launch { loading = true; error = ""; online { repo.detail(key) }.onSuccess { d = it; saved = it.base.saved }.onFailure { error = friendly(it) }; loading = false } }
    LaunchedEffect(key) { load() }

    Box(Modifier.fillMaxSize().glassBackground()) {
        val x = d
        if (x == null) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
                if (loading) Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) }
                else GlassPanel(Modifier.fillMaxWidth()) { Text("This property did not load", color = Glass.Text, fontWeight = FontWeight.Bold); Text(error, color = Glass.Text2, fontSize = 13.sp); PrimaryButton("Try again", { load() }) }
            }
            return@Box
        }
        val l = x.base
        val place = x.address.ifEmpty { l.area }
        val target = MapTarget(l.title, place, l.area, l.cover, l.lat, l.lng)

        val gallery: @Composable (Modifier) -> Unit = { m ->
            val photos = x.photos.ifEmpty { listOf(l.cover) }
            val pager = rememberPagerState(pageCount = { photos.size })
            Box(m.clip(RoundedCornerShape(if (wide) 20.dp else 0.dp))) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { i -> AsyncImage(model = photos[i], contentDescription = l.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().background(Glass.E2).clickable { Nav621.open(GalleryRoute(photos, i, l.title)) }) } // v3.27.0: tap for the full-screen gallery
                Box(Modifier.fillMaxWidth().height(96.dp).background(Brush.verticalGradient(listOf(Color(0x99041F1C), Color.Transparent))))
                Row(Modifier.fillMaxWidth().then(if (wide) Modifier else Modifier.statusBarsPadding()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, night = true)
                    Spacer(Modifier.weight(1f))
                    GlassIconButton(Icons.Outlined.Download, "Save photo to phone", {
                        val url = photos.getOrNull(pager.currentPage) ?: ""
                        if (url.isNotEmpty()) scope.launch { android.widget.Toast.makeText(ctx, PhoneStorage.savePhoto(ctx, url, l.title), android.widget.Toast.LENGTH_SHORT).show() }
                    }, night = true)
                    GlassIconButton(Icons.Outlined.Share, "Share", {
                        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, l.title + "\n" + SITE + x.url), "Share property"))
                    }, night = true)
                    GlassIconButton(Icons.Outlined.Flag, "Report this property", { Nav621.open(ReportSubmitRoute("property", l.id.toString())) }, night = true) // v3.26.0
                    GlassIconButton(if (saved) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder, if (saved) "Saved" else "Save", {
                        saved = !saved; scope.launch { online { repo.toggleSave(l.id) }.onSuccess { saved = it } }
                    }, night = true)
                }
                Box(Modifier.align(Alignment.BottomEnd).padding(12.dp).clip(RoundedCornerShape(10.dp)).background(Color(0x99000000)).padding(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("${pager.currentPage + 1} / ${photos.size}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val summary: @Composable () -> Unit = {
            SolidPanel(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (l.verified) Tag("Verified", Brand.SuccessSoft, Brand.Success)
                    Tag(when (l.market) { "rent" -> "To rent"; "buy" -> "Property Request"; else -> "For sale" }, if (l.market == "buy") Brand.WarnSoft else Brand.MintSoft, if (l.market == "buy") Brand.Warn else Brand.PrimaryDark)
                    if (l.featured) Tag("Featured", Brand.WarnSoft, Brand.Warn)
                }
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(l.fromText + l.priceText, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                    if (l.periodText.isNotEmpty()) Text(" / " + l.periodText.removePrefix("/"), fontSize = 13.sp, color = Brand.Muted)
                }
                val approx = Money.approx(LocalContext.current, l.price, l.currency)
                if (approx.isNotEmpty()) Text(approx + " (at the stored exchange rate)", fontSize = 12.5.sp, color = Brand.Muted)
                Text(l.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Brand.Ink)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Outlined.LocationOn, null, Modifier.size(15.dp), tint = Brand.Muted); Text(place, fontSize = 13.sp, color = Brand.Muted)
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, Brand.Line, RoundedCornerShape(10.dp))) {
                    Fact(Icons.Outlined.Bed, l.bedrooms?.toString() ?: "–", "Bedrooms", Modifier.weight(1f))
                    Fact(Icons.Outlined.Bathtub, l.bathrooms?.toString() ?: "–", "Bathrooms", Modifier.weight(1f))
                    Fact(Icons.Outlined.SquareFoot, if (l.size > 0) (Math.round(l.size).toString() + " " + (if (l.sizeUnit == "sqm") "m²" else l.sizeUnit)) else "–", "Size", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Brand.MintSoft).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Shield, null, tint = Brand.Primary)
                    Text("Pay through Deal Guard. Your money is held until you confirm, and released only when the deal is done.", fontSize = 12.5.sp, color = Brand.Ink)
                }
            }
        }
        val actions: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                x.structured?.let { v -> UnitSwitcher9(repo, l.id, v, l.currency, x.own, { Nav621.open(PropertyFormRoute(l.id, add = true)) }) { u -> ask = u; enquiry = true } } // v3.30.21
                AskAiButton("Ask about this property", AskAiRoute("property", l.id.toString(), l.title), Modifier.fillMaxWidth())
                if (notice.isNotEmpty()) SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) }
                if (x.own) PrimaryButton("Manage my properties", { openWeb("My Properties", "/account/listings") }, Modifier.fillMaxWidth())
                else {
                    PrimaryButton("Book a viewing", { booking = true }, Modifier.fillMaxWidth(), icon = Icons.Outlined.CalendarMonth)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.weight(1f).height(48.dp).glass(RoundedCornerShape(24.dp)).clickable { ask = ""; enquiry = true }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(18.dp), tint = Glass.Text); Text("  Message", color = Glass.Text, fontWeight = FontWeight.SemiBold)
                        }
                        Row(Modifier.weight(1f).height(48.dp).glass(RoundedCornerShape(24.dp)).clickable { openMap(target, true) }, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.Directions, null, Modifier.size(18.dp), tint = Glass.Text); Text("  Directions", color = Glass.Text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (!x.own && l.market != "buy") ReservePanel(repo, l.id) // v3.28.0: Reserve / Property Inspection, same checkout as Book a Pro
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar("", l.ownerName, 40.dp)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(l.ownerName.ifEmpty { "Lister" }, fontWeight = FontWeight.Bold, color = Glass.Text)
                            if (l.ownerVerified) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 4.dp).size(15.dp), tint = Glass.Mint)
                        }
                        Text(x.ownerType.replaceFirstChar { it.uppercase() }.ifEmpty { "Lister" } + " · ref " + x.ref, fontSize = 12.sp, color = Glass.Text2)
                    }
                }
                AdPlace(repo.session, "listing_sidebar") { t, u -> openWeb(t, u) }
                if (l.market != "buy") LocationStatusRow(repo, l.id, x.own) { openWeb("Property location", "app:loc:" + l.id) }
                if (l.market == "sell" && l.price > 0) Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clickable { openWeb("Mortgage calculator", "app:mortgage?" + l.price + "&" + l.currency) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Calculate, null, tint = Glass.Mint)
                    Column(Modifier.weight(1f)) { Text("Mortgage calculator", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Monthly payments for this price", fontSize = 12.5.sp, color = Glass.Text2) }
                    Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
                }
                if (x.hasFloorPlan && x.floorPlanUrl.isNotEmpty()) Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clickable { openWeb("Floor plan", x.floorPlanUrl) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.GridView, null, tint = Glass.Mint); Text("Floor plan and 3D walkthrough", color = Glass.Text, fontWeight = FontWeight.SemiBold)
                }
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clickable { onCompare(l) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (inCompare) "In your comparison · tap to remove" else "Add to compare", color = Glass.Text, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        val about: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (x.description.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) {
                    Text("About this property", fontWeight = FontWeight.ExtraBold, color = Glass.Text, fontSize = 15.sp)
                    Text(x.description, color = Glass.Text, fontSize = 13.5.sp, lineHeight = 20.sp)
                }
                if (x.amenities.isNotEmpty()) GlassPanel(Modifier.fillMaxWidth()) {
                    Text("Amenities", fontWeight = FontWeight.ExtraBold, color = Glass.Text, fontSize = 15.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        x.amenities.forEach { a -> Box(Modifier.clip(RoundedCornerShape(8.dp)).background(Glass.Fill2).padding(horizontal = 10.dp, vertical = 5.dp)) { Text(a, color = Glass.Text, fontSize = 12.5.sp) } }
                    }
                }
                DetailFacts(x)
                NearbyPanel(repo, key)
                val pin = target.pin
                if (pin != null) Column(Modifier.fillMaxWidth().glass().padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Location", fontWeight = FontWeight.ExtraBold, color = Glass.Text, fontSize = 15.sp)
                    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(12.dp))) {
                        LeafletMap(pin.first, pin.second, false, Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().clickable { openMap(target, false) })
                    }
                    Text("The pin may show the general area rather than the exact spot, as the lister chose.", color = Glass.Text2, fontSize = 12.sp)
                }
                if (x.similar.isNotEmpty()) {
                    GlassSectionHead("Similar properties")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(x.similar, key = { it.id }) { s -> HomeCard(s, { openListing(s.id) }, {}, Modifier.width(240.dp)) } }
                }
            }
        }

        if (!wide) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                item { gallery(Modifier.fillMaxWidth().height(320.dp)) }
                item { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { summary(); actions(); about() } }
            }
        } else {
            TwoPane(hinge, 0.58f, Modifier.statusBarsPadding().navigationBarsPadding().padding(14.dp),
                start = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { gallery(Modifier.fillMaxWidth().height(340.dp)) }; item { about() } } },
                end = { LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) { item { summary() }; item { actions() } } })
        }

        if (enquiry) EnquiryDialog(repo, l.id, { enquiry = false }, ask) { cid -> enquiry = false; if (cid > 0) openChat(cid) }
        if (booking) ViewingDialog(repo, l.id, { booking = false }) { msg -> booking = false; notice = msg }
    }
}

@Composable
internal fun EnquiryDialog(repo: Repo, propertyId: Int, onClose: () -> Unit, unit: String = "", onSent: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("Hello, I am interested in " + (if (unit.isEmpty()) "this property" else "the $unit at this property") + ". Is it still available?") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { if (Guest.ask != null) { onClose(); Guest.ask?.invoke() } } // v3.30.12: visitors sign in first
    AlertDialog(onDismissRequest = { if (!sending) onClose() }, title = { Text("Message the lister", fontWeight = FontWeight.Bold) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { LsField(text, { text = it }, "Your message", singleLine = false, minLines = 3); if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp) } },
        confirmButton = { TextButton({ sending = true; error = ""; scope.launch { online { repo.enquire(propertyId, text.trim()) }.onSuccess { cid -> sending = false; onSent(cid) }.onFailure { e -> sending = false; error = friendly(e) } } }, enabled = !sending && text.trim().length >= 2) {
            Text(if (sending) "Sending…" else "Send", color = Brand.Primary, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton({ onClose() }, enabled = !sending) { Text("Cancel", color = Brand.Muted) } })
}

/** Booking uses the website's scheduling engine: open times come from the owner's calendar, and the server checks the time is still free when you book. */
@Composable
internal fun ViewingDialog(repo: Repo, propertyId: Int, onClose: () -> Unit, onBooked: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var avail by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("") }
    var visitors by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (Guest.ask != null) { onClose(); Guest.ask?.invoke(); return@LaunchedEffect } // v3.30.12: visitors sign in first
        online { repo.session.callSite("GET", "/api/viewing/$propertyId/availability?days=14").optJSONObject("availability") }
            .onSuccess { avail = it ?: JSONObject() }.onFailure { error = friendly(it) }
    }
    val days = avail?.optJSONObject("days")
    val dates = days?.keys()?.asSequence()?.toList()?.sorted() ?: emptyList()
    val free = avail != null && dates.isEmpty() && avail?.optBoolean("scheduled") != true
    // No calendar set by the owner: ask for a time; the owner accepts or suggests another.
    val freeDates = remember { (1..14).map { java.time.LocalDate.now().plusDays(it.toLong()).toString() } }
    val freeTimes = listOf("09:00", "10:00", "11:00", "12:00", "13:00", "14:00", "15:00", "16:00")
    val shownDates = if (free) freeDates else dates
    val times = if (free) freeTimes else (days?.optJSONArray(date)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList())
    fun label(d: String): String = try { val x = java.time.LocalDate.parse(d); x.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) + " " + x.dayOfMonth + " " + x.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) } catch (e: Exception) { d }

    AlertDialog(onDismissRequest = { if (!busy) onClose() }, title = { Text("Book a viewing", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    avail == null && error.isEmpty() -> Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Brand.Primary) }
                    avail != null && shownDates.isEmpty() -> Text("No open viewing times in the next two weeks. Message the lister to arrange one.", fontSize = 13.sp)
                    avail != null -> {
                        Text(if (free) "Choose a day and time. The lister confirms or suggests another time." else if (avail?.optString("mode") == "instant") "Open times from the lister's calendar. Booking confirms at once." else "Open times from the lister's calendar. The lister confirms your booking.", fontSize = 12.5.sp, color = Brand.Muted)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            shownDates.forEach { dd -> val on = dd == date
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Brand.MintSoft else Color.White).border(if (on) 1.5.dp else 1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(10.dp)).clickable { date = dd; time = "" }.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                    Text(label(dd), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Brand.PrimaryDark else Brand.Ink) } }
                        }
                        if (date.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            times.forEach { t -> val on = t == time
                                Box(Modifier.clip(RoundedCornerShape(10.dp)).background(if (on) Brand.MintSoft else Color.White).border(if (on) 1.5.dp else 1.dp, if (on) Brand.Primary else Brand.Line, RoundedCornerShape(10.dp)).clickable { time = t }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Brand.PrimaryDark else Brand.Ink) } }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Visitors", fontSize = 13.sp, modifier = Modifier.weight(1f))
                            TextButton({ if (visitors > 1) visitors-- }) { Text("−", fontSize = 18.sp) }; Text("$visitors", fontWeight = FontWeight.Bold); TextButton({ if (visitors < 6) visitors++ }) { Text("+", fontSize = 18.sp) }
                        }
                    }
                }
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            TextButton({
                busy = true; error = ""
                scope.launch {
                    online { repo.session.callSite("POST", "/api/viewing/book", JSONObject().put("property_id", propertyId).put("date", date).put("time", time).put("visitors", visitors).put("contact_pref", "in_app")) }
                        .onSuccess { r -> busy = false; onBooked(if (r.optString("status") == "confirmed") "Viewing booked for " + label(date) + " at " + time + "." else "Viewing requested for " + label(date) + " at " + time + ". You will be told when the lister confirms.") }
                        .onFailure { e -> busy = false; error = friendly(e) }
                }
            }, enabled = !busy && date.isNotEmpty() && time.isNotEmpty()) { Text(if (busy) "Booking…" else "Book", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton({ onClose() }, enabled = !busy) { Text("Cancel", color = Brand.Muted) } })
}
