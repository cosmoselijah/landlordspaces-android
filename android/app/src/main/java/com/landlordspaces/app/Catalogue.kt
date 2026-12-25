package com.landlordspaces.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* v3.18.0: catalogues. An agent picks some of their published listings and shares them as one beautiful catalogue
   (a link that opens a magazine-style page, and a branded PDF). Prices, photos and availability are read live from the
   listings by the server every time; nothing is copied or typed in here. */

/** The five catalogue colours: main, deep, soft background (the same table as the website). */
private val ACCENTS = mapOf(
    "teal" to Triple(Color(0xFF0B6B5C), Color(0xFF074A40), Color(0xFFE8F3F0)),
    "navy" to Triple(Color(0xFF1D3A6B), Color(0xFF12264A), Color(0xFFE9EEF7)),
    "gold" to Triple(Color(0xFFA8761C), Color(0xFF6E4C10), Color(0xFFF8F1E3)),
    "charcoal" to Triple(Color(0xFF2F3437), Color(0xFF16191B), Color(0xFFEEF0F1)),
    "rose" to Triple(Color(0xFFA3345A), Color(0xFF6C1F3B), Color(0xFFF8EAEF)),
)
private fun acc(k: String) = ACCENTS[k] ?: ACCENTS.getValue("teal")
private val Serif = FontFamily.Serif
private const val SERIF_W = 600

private fun shareLine(c: JSONObject, agent: String): String {
    val n = c.optInt("count")
    return c.str("title") + "\n" + n + (if (n == 1) " property" else " properties") + (if (agent.isNotEmpty()) " from $agent" else "") + (if (c.str("client").isNotEmpty()) ", prepared for " + c.str("client") else "") + "\n" + c.str("url")
}

/** Downloads the catalogue PDF and opens the share sheet with it. Reports only what really happened. */
suspend fun sharePdf(ctx: Context, session: Session, path: String, name: String, text: String): String = withContext(Dispatchers.IO) {
    val bytes = try { session.download(path) } catch (e: ApiError) { return@withContext e.message ?: "The PDF could not be made." } catch (e: Exception) { return@withContext "No connection. Try again when you are online." }
    if (bytes.size < 5 || String(bytes, 0, 4) != "%PDF") return@withContext "The PDF could not be made. Please try again."
    val f = java.io.File(ctx.cacheDir, name); f.writeBytes(bytes)
    withContext(Dispatchers.Main) {
        runCatching {
            val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, u).putExtra(Intent.EXTRA_TEXT, text).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(i, "Share PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
    ""
}
private fun pdfName(title: String) = title.replace(Regex("[^\\w -]"), "").trim().replace(Regex("\\s+"), "-").take(60).ifEmpty { "catalogue" } + ".pdf"

// ===================================================================== my catalogues
@Composable
fun CataloguesScreen(repo: Repo, onBack: () -> Unit, open: (Int) -> Unit, create: () -> Unit, showroom: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(repo.session.peek("/catalogues")?.optJSONArray("catalogues").objects()) }
    var loading by remember { mutableStateOf(rows.isEmpty()) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", "/catalogues") }.onSuccess { rows = it.optJSONArray("catalogues").objects(); error = "" }.onFailure { if (rows.isEmpty()) error = friendly(it) }; loading = false } }
    LaunchedEffect(Refresh6.tick) { load() }
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item { BackTitle("Catalogues", "Share your listings as one beautiful catalogue", onBack) }
                item {
                    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Forest, Color(0xFF0F766E)))).padding(20.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PROPERTY CATALOGUES", color = Brand.Mint, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
                            Text("Pick listings, share one link", color = Color.White, fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 26.sp, lineHeight = 30.sp)
                            Text("Your clients get a magazine-style page and a branded PDF. Prices and availability always come live from your listings.", color = Color.White.copy(alpha = 0.88f), fontSize = 14.sp, lineHeight = 20.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(create, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand.Deep), shape = RoundedCornerShape(22.dp)) { Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text(" New catalogue", fontWeight = FontWeight.Bold) }
                                OutlinedButton(showroom, border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.7f)), shape = RoundedCornerShape(22.dp)) { Text("My showroom", color = Color.White) }
                            }
                        }
                    }
                }
                item { NoticeBar(note) { note = "" } }
                if (rows.isEmpty()) item { LoadState(loading, error, true, "No catalogues yet. Tap New catalogue, pick the listings you want to send, and share the link on WhatsApp or as a PDF.") { loading = true; load() } }
                items(rows, key = { it.optInt("id") }) { c ->
                    val a = acc(c.str("accent"))
                    SolidPanel(Modifier.fillMaxWidth().clickable { open(c.optInt("id")) }, 0.dp) {
                        Mosaic(c.optJSONArray("covers").strings(), a.third)
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(c.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 20.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (c.str("client").isNotEmpty()) Text("For " + c.str("client"), fontSize = 13.5.sp, color = Glass.Text2)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Pill6("${c.optInt("count")} " + if (c.optInt("count") == 1) "property" else "properties", a.third, a.second)
                                Pill6("${c.optInt("views")} " + if (c.optInt("views") == 1) "view" else "views", Color(0xFFF1F4F3), Glass.Text2)
                                if (c.optInt("gone") > 0) Pill6("${c.optInt("gone")} off market", Brand.WarnSoft, Brand.Warn)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SmallAction(Icons.Outlined.Share, "Share", Modifier.weight(1f)) { shareText(ctx, shareLine(c, repo.session.name), c.str("title")) }
                                SmallAction(Icons.Outlined.PictureAsPdf, "PDF", Modifier.weight(1f)) { scope.launch { note = sharePdf(ctx, repo.session, "/catalogues/${c.optInt("id")}/pdf", pdfName(c.str("title")), shareLine(c, repo.session.name)) } }
                                SmallAction(Icons.Outlined.Visibility, "Open", Modifier.weight(1f)) { open(c.optInt("id")) }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(40.dp)) }
            }
        }
    }
}

@Composable
private fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFF1F6F5)).clickable { onClick() }.padding(vertical = 10.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(17.dp), tint = Brand.Primary); Text(" $label", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink)
    }
}

/** One large picture and up to three small ones: how a catalogue looks at a glance. */
@Composable
private fun Mosaic(covers: List<String>, soft: Color) {
    Row(Modifier.fillMaxWidth().height(170.dp).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AsyncImage(img(covers.getOrElse(0) { "" }), null, Modifier.weight(2f).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(soft), contentScale = ContentScale.Crop)
        if (covers.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            covers.drop(1).take(2).forEach { AsyncImage(img(it), null, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(soft), contentScale = ContentScale.Crop) }
            if (covers.size == 2) Spacer(Modifier.weight(1f))
        }
    }
}

// ===================================================================== builder
@Composable
fun CatalogueEditScreen(repo: Repo, id: Int, onBack: () -> Unit, saved: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var listings by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var client by remember { mutableStateOf("") }
    var intro by remember { mutableStateOf("") }
    var layout by remember { mutableStateOf("magazine") }
    var accent by remember { mutableStateOf("teal") }
    var prices by remember { mutableStateOf(true) }
    val picked = remember { mutableStateListOf<Int>() }
    var filter by remember { mutableStateOf("all") }
    var search by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var max by remember { mutableStateOf(30) }
    fun load() {
        scope.launch {
            loading = true
            online { repo.session.fresh("GET", "/catalogues/listings") }.onSuccess { listings = it.optJSONArray("listings").objects(); max = it.optInt("max_items", 30); error = "" }.onFailure { error = friendly(it) }
            if (id > 0) online { repo.session.fresh("GET", "/catalogues/$id") }.onSuccess { j ->
                val c = j.optJSONObject("catalogue") ?: JSONObject()
                title = c.str("title"); client = c.str("client"); intro = c.str("intro"); layout = c.str("layout").ifEmpty { "magazine" }; accent = c.str("accent").ifEmpty { "teal" }; prices = c.optBoolean("show_prices", true)
                picked.clear(); val a = c.optJSONArray("ids") ?: JSONArray(); for (i in 0 until a.length()) picked.add(a.optInt(i))
            }.onFailure { error = friendly(it) }
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }
    val byId = listings.associateBy { it.optInt("id") }
    val a = acc(accent)
    fun save() {
        if (busy) return
        if (title.trim().length < 3) { error = "Give the catalogue a title (at least 3 characters)."; return }
        if (picked.isEmpty()) { error = "Choose at least one listing."; return }
        busy = true; error = ""
        val body = JSONObject().put("title", title.trim()).put("client", client.trim()).put("intro", intro.trim()).put("layout", layout).put("accent", accent).put("show_prices", prices).put("ids", JSONArray(picked.toList()))
        scope.launch {
            online { if (id > 0) repo.session.fresh("PUT", "/catalogues/$id", body) else repo.session.fresh("POST", "/catalogues", body) }
                .onSuccess { Refresh6.tick++; saved(it.optJSONObject("catalogue")?.optInt("id") ?: id) }
                .onFailure { error = friendly(it) }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { BackTitle(if (id > 0) "Edit catalogue" else "New catalogue", "Choose the listings, then the look", onBack) }
            if (loading) item { LoadState(true, "", false, "") {} }
            if (!loading && listings.isEmpty() && error.isEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text("You have no published listings yet. A catalogue is made from your published listings, so publish a property first.", color = Glass.Text2) } }
            item { NoticeBar(error, true) { error = "" } }
            if (!loading && listings.isNotEmpty()) {
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Details", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        LsField(title, { title = it.take(90) }, "Title, e.g. 3-bed homes in Lekki for Mrs Okafor")
                        LsField(client, { client = it.take(80) }, "Prepared for (optional)")
                        LsField(intro, { intro = it.take(600) }, "A short note to your client (optional)", singleLine = false, minLines = 3)
                    }
                }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Look", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("magazine" to "Magazine", "grid" to "Gallery", "list" to "List").forEach { (k, l) -> LayoutTile(k, l, layout == k, a, Modifier.weight(1f)) { layout = k } }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Colour", fontSize = 14.sp, color = Glass.Text2)
                            ACCENTS.forEach { (k, v) ->
                                Box(Modifier.size(34.dp).clip(CircleShape).background(v.first).border(if (accent == k) 3.dp else 0.dp, if (accent == k) v.third else Color.Transparent, CircleShape).clickable { accent = k }, contentAlignment = Alignment.Center) {
                                    if (accent == k) Icon(Icons.Outlined.Check, null, Modifier.size(18.dp), tint = Color.White)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) { Text("Show prices", fontWeight = FontWeight.SemiBold, color = Brand.Ink); Text("Turn off to share prices on request", fontSize = 12.5.sp, color = Glass.Text2) }
                            Switch(prices, { prices = it }, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Primary))
                        }
                    }
                }
                if (picked.isNotEmpty()) item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("In this catalogue (${picked.size}) · in this order", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        picked.toList().forEachIndexed { i, pid ->
                            val l = byId[pid] ?: return@forEachIndexed
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(String.format("%02d", i + 1), fontFamily = Serif, fontWeight = FontWeight.Bold, color = a.first, fontSize = 18.sp)
                                AsyncImage(img(l.str("cover")), null, Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)).background(a.third), contentScale = ContentScale.Crop)
                                Text(l.str("title"), Modifier.weight(1f), fontSize = 13.5.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                IconButton({ move(picked, i, -1) }, enabled = i > 0, modifier = Modifier.size(34.dp)) { Icon(Icons.Outlined.KeyboardArrowUp, "Move up", tint = if (i > 0) Brand.Ink else Brand.Line) }
                                IconButton({ move(picked, i, 1) }, enabled = i < picked.size - 1, modifier = Modifier.size(34.dp)) { Icon(Icons.Outlined.KeyboardArrowDown, "Move down", tint = if (i < picked.size - 1) Brand.Ink else Brand.Line) }
                                IconButton({ picked.remove(pid) }, modifier = Modifier.size(34.dp)) { Icon(Icons.Outlined.Close, "Remove", tint = Brand.Danger) }
                            }
                        }
                    }
                }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHead("Your published listings", if (picked.size < listings.size) "Select all" else "Clear") {
                            if (picked.size < listings.size) listings.take(max).forEach { if (!picked.contains(it.optInt("id"))) picked.add(it.optInt("id")) } else picked.clear()
                        }
                        LsField(search, { search = it }, "Search your listings", icon = Icons.Outlined.Search)
                        ChoiceRow(listOf("all" to "All", "rent" to "For rent", "sell" to "For sale"), filter, { filter = it })
                    }
                }
                val shown = listings.filter { (filter == "all" || it.str("market") == filter) && (search.isBlank() || (it.str("title") + " " + it.str("place")).contains(search.trim(), true)) }
                items(shown, key = { it.optInt("id") }) { l ->
                    val pid = l.optInt("id"); val on = picked.contains(pid); val at = picked.indexOf(pid)
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).border(if (on) 2.dp else 1.dp, if (on) a.first else Brand.Line, RoundedCornerShape(18.dp))
                        .clickable { if (on) picked.remove(pid) else if (picked.size < max) picked.add(pid) else error = "A catalogue can hold up to $max listings." }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box {
                            AsyncImage(img(l.str("cover")), null, Modifier.size(86.dp).clip(RoundedCornerShape(14.dp)).background(a.third), contentScale = ContentScale.Crop)
                            if (on) Box(Modifier.padding(6.dp).size(26.dp).clip(CircleShape).background(a.first), contentAlignment = Alignment.Center) { Text("${at + 1}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(l.str("market_text").uppercase() + " · " + l.str("type_text").uppercase(), fontSize = 10.5.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = a.first)
                            Text(l.str("title"), fontWeight = FontWeight.SemiBold, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 14.5.sp)
                            Text(l.str("place"), fontSize = 12.5.sp, color = Glass.Text2, maxLines = 1)
                            Text(l.str("price_text") + (if (l.str("period_text").isNotEmpty()) " " + l.str("period_text") else ""), fontWeight = FontWeight.Bold, color = a.second, fontSize = 14.sp)
                        }
                        Icon(if (on) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked, null, tint = if (on) a.first else Brand.Line)
                    }
                }
            }
        }
        if (!loading && listings.isNotEmpty()) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.96f)).navigationBarsPadding().padding(16.dp)) {
            PrimaryButton(if (picked.isEmpty()) "Choose listings" else (if (id > 0) "Save changes" else "Create catalogue") + " · ${picked.size}", { save() }, enabled = picked.isNotEmpty() && !busy, loading = busy)
        }
    }
}
private fun move(l: SnapshotStateList<Int>, i: Int, d: Int) { val j = i + d; if (j < 0 || j >= l.size) return; val x = l[i]; l[i] = l[j]; l[j] = x }

/** A small drawing of each layout so the agent sees what they are choosing. */
@Composable
private fun LayoutTile(k: String, label: String, on: Boolean, a: Triple<Color, Color, Color>, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(if (on) a.third else Color(0xFFF6F8F8)).border(if (on) 2.dp else 1.dp, if (on) a.first else Brand.Line, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(58.dp)) {
            val c = if (on) a.first else Color(0xFFB9C4C1); val s = if (on) a.first.copy(alpha = 0.35f) else Color(0xFFDCE3E1)
            when (k) {
                "magazine" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { Box(Modifier.fillMaxWidth().height(30.dp).clip(RoundedCornerShape(6.dp)).background(c)); Box(Modifier.fillMaxWidth(0.8f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(s)); Box(Modifier.fillMaxWidth(0.5f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(s)) }
                "grid" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { repeat(2) { Box(Modifier.weight(1f).height(25.dp).clip(RoundedCornerShape(5.dp)).background(c)) } } } }
                else -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(16.dp).clip(RoundedCornerShape(4.dp)).background(c)); Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(s)) } } }
            }
        }
        Text(label, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) a.second else Glass.Text2)
    }
}

// ===================================================================== the catalogue, as the client sees it
@Composable
fun CatalogueScreen(repo: Repo, id: Int, onBack: () -> Unit, edit: () -> Unit, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    var c by remember { mutableStateOf<JSONObject?>(repo.session.peek("/catalogues/$id")?.optJSONObject("catalogue")) }
    var error by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var pdfBusy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.call("GET", "/catalogues/$id") }.onSuccess { c = it.optJSONObject("catalogue"); error = "" }.onFailure { if (c == null) error = friendly(it) } } }
    LaunchedEffect(id) { load() }
    val cat = c
    if (cat == null) {
        Column(Modifier.fillMaxSize().glassBackground().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { BackTitle("Catalogue", "", onBack); LoadState(error.isEmpty(), error, false, "") { error = ""; load() } }
        return
    }
    val a = acc(cat.str("accent")); val ag = cat.optJSONObject("agent") ?: JSONObject()
    val items = cat.optJSONArray("listings").objects(); val layout = cat.str("layout"); val prices = cat.optBoolean("show_prices", true)
    val hero = items.firstOrNull()?.let { it.optJSONArray("gallery").strings().firstOrNull() ?: it.str("cover") } ?: ""
    val agentName = ag.str("name").ifEmpty { repo.session.name }
    Box(Modifier.fillMaxSize().background(Color(0xFFFBFAF7))) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 110.dp)) {
            item {
                Box(Modifier.fillMaxWidth().height(440.dp).background(a.second)) {
                    if (hero.isNotEmpty()) AsyncImage(img(hero), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.25f), 0.35f to Color.Transparent, 1f to Color(0xE6081411))))
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack, night = true)
                        Spacer(Modifier.weight(1f))
                        GlassIconButton(Icons.Outlined.Edit, "Edit", edit, night = true)
                        Spacer(Modifier.width(8.dp))
                        Box { GlassIconButton(Icons.Outlined.MoreVert, "More", { menu = true }, night = true)
                            DropdownMenu(menu, { menu = false }) {
                                DropdownMenuItem({ Text("Copy link") }, { menu = false; clip.setText(AnnotatedString(cat.str("url"))); note = "Link copied." }, leadingIcon = { Icon(Icons.Outlined.Link, null) })
                                DropdownMenuItem({ Text("Open on the web") }, { menu = false; openTab(ctx, cat.str("url")) }, leadingIcon = { Icon(Icons.Outlined.OpenInBrowser, null) })
                                DropdownMenuItem({ Text("Delete catalogue", color = Brand.Danger) }, { menu = false; deleting = true }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null, tint = Brand.Danger) })
                            }
                        }
                    }
                    Column(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("PROPERTY CATALOGUE · ${items.size} " + if (items.size == 1) "PROPERTY" else "PROPERTIES", color = Color.White.copy(alpha = 0.9f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                        Text(cat.str("title"), color = Color.White, fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 32.sp, lineHeight = 36.sp)
                        if (cat.str("client").isNotEmpty()) Text("Prepared for " + cat.str("client"), color = Color.White.copy(alpha = 0.9f), fontSize = 14.5.sp)
                        Row(Modifier.padding(top = 6.dp).clip(RoundedCornerShape(30.dp)).background(Color.White.copy(alpha = 0.16f)).padding(start = 6.dp, end = 14.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Face(ag.str("logo").ifEmpty { ag.str("avatar") }, agentName, 36.dp)
                            Column { Text(agentName + if (ag.optBoolean("verified")) "  ✓" else "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp); Text(listOf(ag.str("badge").ifEmpty { ag.str("type") }, ag.str("city")).filter { it.isNotEmpty() }.joinToString(" · "), color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp) }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatBox("${cat.optInt("views")}", if (cat.optInt("views") == 1) "client view" else "client views", a, Modifier.weight(1f))
                    StatBox("${cat.optInt("pdfs")}", "PDF opens", a, Modifier.weight(1f))
                    StatBox(cat.str("last_viewed_at").let { if (it.isEmpty()) "—" else shortDate(it) }, "last viewed", a, Modifier.weight(1.3f))
                }
            }
            item { Box(Modifier.padding(horizontal = 16.dp)) { NoticeBar(note) { note = "" } } }
            if (cat.optInt("gone") > 0) item { Text("${cat.optInt("gone")} of your listings in this catalogue are no longer published, so clients do not see them.", Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Brand.WarnSoft).padding(12.dp), color = Brand.Warn, fontSize = 13.5.sp) }
            item {
                Text(cat.str("intro").ifEmpty { "A hand-picked selection of ${items.size} " + (if (items.size == 1) "property" else "properties") + " from $agentName." }, Modifier.padding(horizontal = 20.dp, vertical = 10.dp), fontFamily = Serif, fontSize = 19.sp, lineHeight = 28.sp, color = Color(0xFF24332F))
            }
            if (items.isEmpty()) item { Text("None of the listings in this catalogue are published right now. Edit it to choose others.", Modifier.padding(20.dp), color = Glass.Text2) }
            if (layout == "magazine" && items.size > 2) item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(items) { i, l -> Column(Modifier.width(120.dp).clickable { openListing(l.optInt("id")) }) {
                        Box { AsyncImage(img(l.str("cover")), null, Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(12.dp)).background(a.third), contentScale = ContentScale.Crop)
                            Text(String.format("%02d", i + 1), Modifier.padding(6.dp).clip(RoundedCornerShape(6.dp)).background(Color.White).padding(horizontal = 6.dp, vertical = 2.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = a.second) }
                        Text(l.str("title"), fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    } }
                }
            }
            when (layout) {
                "grid" -> items(items.chunked(2)) { pair ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { l -> GridCard(l, a, prices, Modifier.weight(1f)) { openListing(l.optInt("id")) } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                "list" -> itemsIndexed(items) { _, l -> ListRow(l, a, prices) { openListing(l.optInt("id")) } }
                else -> itemsIndexed(items) { i, l -> Spread(i, l, a, prices) { openListing(l.optInt("id")) } }
            }
            item {
                Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(a.second).padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Face(ag.str("logo").ifEmpty { ag.str("avatar") }, agentName, 54.dp)
                        Column { Text(agentName, color = Color.White, fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 21.sp); Text(listOf(ag.str("badge").ifEmpty { ag.str("type") }, ag.str("city")).filter { it.isNotEmpty() }.joinToString(" · "), color = Color.White.copy(alpha = 0.85f), fontSize = 13.sp) }
                    }
                    val contact = listOf(ag.str("phone"), ag.str("whatsapp"), ag.str("email")).filter { it.isNotEmpty() }
                    Text(if (contact.isEmpty()) "Clients see a contact button only for details you have made public on your profile. Add a public phone or WhatsApp number in your profile so clients can reach you from the catalogue." else "Clients see: " + contact.joinToString(" · "), color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, lineHeight = 18.sp)
                }
            }
        }
        // the share bar
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.97f)).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ shareWhatsApp(ctx, shareLine(cat, agentName)) }, Modifier.weight(1f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1FA855)), shape = RoundedCornerShape(25.dp)) { Text("WhatsApp", fontWeight = FontWeight.Bold) }
            Button({ shareText(ctx, shareLine(cat, agentName), cat.str("title")) }, Modifier.weight(1f).height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = a.first), shape = RoundedCornerShape(25.dp)) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Text(" Share", fontWeight = FontWeight.Bold) }
            OutlinedButton({ if (!pdfBusy) { pdfBusy = true; scope.launch { note = sharePdf(ctx, repo.session, "/catalogues/$id/pdf", pdfName(cat.str("title")), shareLine(cat, agentName)); pdfBusy = false } } }, Modifier.weight(0.8f).height(50.dp), shape = RoundedCornerShape(25.dp), border = BorderStroke(1.5.dp, a.first)) {
                if (pdfBusy) CircularProgressIndicator(Modifier.size(18.dp), color = a.first, strokeWidth = 2.dp) else Text("PDF", color = a.first, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false }, title = { Text("Delete this catalogue?") }, text = { Text("The link stops working for anyone you sent it to. Your listings are not affected.") },
        confirmButton = { TextButton({ deleting = false; scope.launch { online { repo.session.fresh("DELETE", "/catalogues/$id") }.onSuccess { Refresh6.tick++; onBack() }.onFailure { note = friendly(it) } } }) { Text("Delete", color = Brand.Danger) } },
        dismissButton = { TextButton({ deleting = false }) { Text("Keep") } })
}

@Composable
private fun StatBox(v: String, label: String, a: Triple<Color, Color, Color>, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(a.third).padding(12.dp)) {
        Text(v, fontWeight = FontWeight.ExtraBold, color = a.second, fontSize = 18.sp, maxLines = 1)
        Text(label, fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1)
    }
}

@Composable
private fun PriceLine(l: JSONObject, a: Triple<Color, Color, Color>, size: Int) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(l.str("price_text"), fontWeight = FontWeight.ExtraBold, color = a.second, fontSize = size.sp)
        val extra = listOf(l.str("period_text"), if (l.optBoolean("negotiable")) "negotiable" else "").filter { it.isNotEmpty() }.joinToString(" · ")
        if (extra.isNotEmpty()) Text("  $extra", fontSize = 12.5.sp, color = Glass.Text2, modifier = Modifier.padding(bottom = 2.dp))
    }
}

@Composable
private fun Facts(l: JSONObject, a: Triple<Color, Color, Color>, max: Int = 8) {
    val f = l.optJSONArray("facts").strings().take(max)
    if (f.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { f.forEach { Pill6(it, a.third, a.second) } }
}

/** Magazine layout: a photo you can swipe, a big number, and the story of the home. */
@Composable
private fun Spread(i: Int, l: JSONObject, a: Triple<Color, Color, Color>, prices: Boolean, open: () -> Unit) {
    val pics = l.optJSONArray("gallery").strings().ifEmpty { listOf(l.str("cover")) }
    val pager = rememberPagerState { pics.size }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1.25f).clip(RoundedCornerShape(22.dp)).background(a.third)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { p -> AsyncImage(img(pics[p]), l.str("title"), Modifier.fillMaxSize().clickable { open() }, contentScale = ContentScale.Crop) }
            if (pics.size > 1) Row(Modifier.align(Alignment.BottomCenter).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(pics.size) { d -> Box(Modifier.size(if (d == pager.currentPage) 7.dp else 6.dp).clip(CircleShape).background(if (d == pager.currentPage) Color.White else Color.White.copy(alpha = 0.5f))) }
            }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
            Text(String.format("%02d", i + 1), fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 40.sp, color = a.first)
            Text((l.str("market_text") + " · " + l.str("type_text")).uppercase(), fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold, color = a.first, modifier = Modifier.padding(bottom = 9.dp))
        }
        Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 23.sp, lineHeight = 28.sp, color = Color(0xFF14231F))
        Text(l.str("place"), color = Glass.Text2, fontSize = 14.sp)
        if (prices) PriceLine(l, a, 22)
        Facts(l, a)
        if (l.str("excerpt").isNotEmpty()) Text(l.str("excerpt"), color = Color(0xFF33433E), fontSize = 14.5.sp, lineHeight = 21.sp)
        TextButton(open, contentPadding = PaddingValues(0.dp)) { Text("View the full property  →", color = a.first, fontWeight = FontWeight.Bold) }
        HorizontalDivider(color = Brand.Line, modifier = Modifier.padding(top = 8.dp))
    }
}

/** Gallery layout: tall photo cards two by two. */
@Composable
private fun GridCard(l: JSONObject, a: Triple<Color, Color, Color>, prices: Boolean, modifier: Modifier, open: () -> Unit) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { open() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.82f).background(a.third)) {
            AsyncImage(img(l.str("cover")), l.str("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Text(l.str("market_text"), Modifier.padding(8.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = a.second)
            if (prices) Text(l.str("price_text"), Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(10.dp)).background(a.second).padding(horizontal = 8.dp, vertical = 4.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
        }
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 15.sp, lineHeight = 19.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(l.str("place"), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(l.optJSONArray("facts").strings().take(3).joinToString(" · "), fontSize = 11.5.sp, color = a.second, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** List layout: compact rows for quick comparison. */
@Composable
private fun ListRow(l: JSONObject, a: Triple<Color, Color, Color>, prices: Boolean, open: () -> Unit) {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { open() }.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(img(l.str("cover")), null, Modifier.size(104.dp).clip(RoundedCornerShape(14.dp)).background(a.third), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text((l.str("market_text") + " · " + l.str("type_text")).uppercase(), fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = a.first)
            Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 16.sp, lineHeight = 20.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(l.str("place"), fontSize = 12.sp, color = Glass.Text2, maxLines = 1)
            if (prices) PriceLine(l, a, 15)
            Text(l.optJSONArray("facts").strings().take(4).joinToString(" · "), fontSize = 11.5.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ===================================================================== showroom: a lister's live portfolio as a magazine (v3.30.13)
private val Paper = Color(0xFFFBFAF7)
private val MagInk = Color(0xFF14231F)

private fun issueLine(ym: String, city: String): String {
    val m = runCatching { java.time.YearMonth.parse(ym).format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", java.util.Locale.UK)) }.getOrDefault("")
    return listOf(m, city).filter { it.isNotEmpty() }.joinToString("  ·  ")
}

/** Small round button that stays readable on a photo. */
@Composable
private fun CoverIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.38f)).clickable(onClickLabel = label) { onClick() }, contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White) }
}

@Composable
private fun MagHead(small: String, title: String) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 34.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.width(44.dp).height(3.dp).background(Brand.Gold))
        Text(title, fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 32.sp, lineHeight = 37.sp, color = MagInk)
        if (small.isNotEmpty()) Text(small, fontSize = 13.5.sp, color = Glass.Text2)
    }
}

/** The opening story of a section: one photo from edge to edge, with the words set over its foot. */
@Composable
private fun MagLead(l: JSONObject, open: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable { open() }) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.9f).background(Color(0xFFE8F3F0))) {
            AsyncImage(img(l.optJSONArray("gallery").strings().firstOrNull() ?: l.str("cover")), l.str("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color(0xE6071F1B))))
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 25.sp, lineHeight = 30.sp, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(l.str("place"), fontSize = 13.5.sp, color = Color(0xFFD9EFE9))
                Text((l.str("price_text") + " " + l.str("period_text")).trim(), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Color.White)
            }
        }
        val words = l.str("excerpt"); val facts = l.optJSONArray("facts").strings()
        if (words.isNotEmpty() || facts.isNotEmpty()) Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (facts.isNotEmpty()) Text(facts.joinToString("   ·   "), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Brand.Primary)
            if (words.isNotEmpty()) Text(words, fontFamily = Serif, fontSize = 16.sp, lineHeight = 25.sp, color = Color(0xFF33433E), maxLines = 5, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** A quieter page: photo and words side by side, swapping sides down the page. */
@Composable
private fun MagRow(l: JSONObject, flip: Boolean, open: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { open() }.padding(horizontal = 20.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val photo: @Composable (Modifier) -> Unit = { m -> AsyncImage(img(l.str("cover")), l.str("title"), m.aspectRatio(0.82f).clip(RoundedCornerShape(if (flip) 28.dp else 6.dp, if (flip) 6.dp else 28.dp, 6.dp, 6.dp)).background(Color(0xFFE8F3F0)), contentScale = ContentScale.Crop) }
        val words: @Composable (Modifier) -> Unit = { m -> Column(m, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 18.sp, lineHeight = 23.sp, color = MagInk, maxLines = 4, overflow = TextOverflow.Ellipsis)
            Text(l.str("place"), fontSize = 12.5.sp, color = Glass.Text2, maxLines = 2)
            Text(l.str("price_text"), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Brand.PrimaryDark)
            if (l.str("period_text").isNotEmpty()) Text(l.str("period_text"), fontSize = 12.sp, color = Glass.Text2)
            Text(l.optJSONArray("facts").strings().take(3).joinToString(" · "), fontSize = 12.5.sp, color = Glass.Text2)
        } }
        if (flip) { words(Modifier.weight(1f)); photo(Modifier.weight(1.1f)) } else { photo(Modifier.weight(1.1f)); words(Modifier.weight(1f)) }
    }
}

@Composable
fun ShowroomScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (Int) -> Unit, addProperty: () -> Unit = {}, makeCatalogue: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val key = if (id == 0) "me" else id.toString()
    var d by remember { mutableStateOf(repo.session.peek("/showroom/$key")) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.open("GET", "/showroom/$key") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(key) { load() }
    val j = d
    StatusBar(darkBackground = j != null)
    if (j == null) { Column(Modifier.fillMaxSize().glassBackground().statusBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { BackTitle("Showroom", "", onBack); LoadState(error.isEmpty(), error, false, "") { error = ""; load() } }; return }
    val ag = j.optJSONObject("agent") ?: JSONObject(); val st = j.optJSONObject("stats") ?: JSONObject(); val self = j.optBoolean("self")
    val spot = j.optJSONObject("spotlight"); val sections = j.optJSONArray("sections").objects(); val closed = j.optJSONArray("closed").objects()
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val share: () -> Unit = { shareText(ctx, ag.str("name") + " on Landlordspaces\n" + j.str("web")) }

    val pages = ArrayList<Pair<String, @Composable () -> Unit>>()
    fun page(k: String, body: @Composable () -> Unit) { pages.add(Pair(k, body)) }
    // the letter
    page("letter") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Face(ag.str("logo").ifEmpty { ag.str("avatar") }, ag.str("name"), 60.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Text(ag.str("name"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 21.sp, lineHeight = 25.sp, color = MagInk, modifier = Modifier.weight(1f, false)); if (ag.optBoolean("verified")) Icon(Icons.Outlined.Verified, "Verified", Modifier.padding(start = 6.dp).size(18.dp), tint = Brand.Primary) }
                    Text(listOf(ag.str("type"), ag.str("city")).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 13.sp, color = Glass.Text2)
                }
            }
            if (j.str("about").isNotEmpty()) Text(j.str("about"), fontFamily = Serif, fontSize = 18.sp, lineHeight = 28.sp, color = Color(0xFF33433E))
            val n = st.optInt("active"); val c = st.optInt("closed")
            Text(listOf(if (n == 0) "No property on the market right now" else if (n == 1) "1 property on the market" else "$n properties on the market", if (c > 0) "$c let or sold" else "").filter { it.isNotEmpty() }.joinToString(", "), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Brand.PrimaryDark)
        }
    }
    if (sections.size > 1) page("contents") {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 6.dp)) {
            sections.forEach { s ->
                HorizontalDivider(color = Color(0xFFE3E0D7))
                Row(Modifier.fillMaxWidth().clickable { val at = pages.indexOfFirst { it.first == "s-" + s.str("key") }; if (at >= 0) scope.launch { list.animateScrollToItem(at + 1) } }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.str("title"), fontFamily = Serif, fontSize = 19.sp, color = MagInk, modifier = Modifier.weight(1f)); Text(s.optInt("count").toString(), fontFamily = Serif, fontSize = 19.sp, color = Brand.Primary)
                }
            }
            HorizontalDivider(color = Color(0xFFE3E0D7))
        }
    }
    sections.forEach { s ->
        val rows = s.optJSONArray("listings").objects(); val k = s.str("key"); val n = s.optInt("count")
        page("s-$k") { MagHead(if (n == 1) "1 property" else "$n properties", s.str("title")) }
        rows.forEachIndexed { i, l -> page("$k-" + l.optInt("id")) { if (i % 5 == 0) MagLead(l) { openListing(l.optInt("id")) } else MagRow(l, i % 2 == 0) { openListing(l.optInt("id")) } } }
    }
    if (closed.isNotEmpty()) page("closed") {
        Column { MagHead("", "Recently let & sold"); LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { items(closed, key = { it.optInt("id") }) { l -> ShelfCard(l, acc("teal"), l.str("closed_text")) { } } } }
    }
    // the back cover
    page("back") {
        Column(Modifier.padding(top = 40.dp).fillMaxWidth().background(Brush.verticalGradient(listOf(Brand.Forest, Brand.Deep))).padding(horizontal = 20.dp, vertical = 34.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (self) (if (sections.isEmpty()) "Your first page is waiting" else "Share your showroom") else if (sections.isEmpty()) "Nothing listed today" else "Like what you see?", fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 28.sp, lineHeight = 33.sp, color = Color.White)
            Text(if (self) (if (sections.isEmpty()) "Publish a property and it appears here by itself, with its photos and price." else "New listings appear by themselves. Closed ones move to the back.") else if (sections.isEmpty()) "New properties from " + ag.str("name") + " will appear here." else "Talk to " + ag.str("name") + " about any of these properties.", fontSize = 15.sp, lineHeight = 22.sp, color = Color(0xFFD9EFE9))
            val light = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Brand.Deep); val wide = Modifier.fillMaxWidth().height(52.dp)
            if (self) {
                Button(addProperty, wide, colors = light, shape = RoundedCornerShape(26.dp)) { Text("Add a property", fontWeight = FontWeight.Bold) }
                if (sections.isNotEmpty()) OutlinedButton(makeCatalogue, wide, border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.7f)), shape = RoundedCornerShape(26.dp)) { Text("Make a catalogue for a client", color = Color.White) }
                if (sections.isNotEmpty() && j.str("web").isNotEmpty()) OutlinedButton(share, wide, border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.7f)), shape = RoundedCornerShape(26.dp)) { Text("Share my showroom", color = Color.White) }
            } else {
                if (ag.str("whatsapp").isNotEmpty()) Button({ whatsAppTo(ctx, ag.str("whatsapp"), "Hello ${ag.str("name")}, I saw your properties on Landlordspaces.") }, wide, colors = light, shape = RoundedCornerShape(26.dp)) { Text("WhatsApp", fontWeight = FontWeight.Bold) }
                if (ag.str("phone").isNotEmpty()) OutlinedButton({ dial(ctx, ag.str("phone")) }, wide, border = BorderStroke(1.2.dp, Color.White.copy(alpha = 0.7f)), shape = RoundedCornerShape(26.dp)) { Text("Call", color = Color.White) }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Paper)) {
        LazyColumn(Modifier.fillMaxSize(), state = list) {
            item(key = "cover") {
                Box(Modifier.fillMaxWidth().height(minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * (if (spot != null) 0.9f else 0.55f), 860f).dp).background(Brush.verticalGradient(listOf(Brand.Forest, Brand.Deep))).clickable(enabled = spot != null) { spot?.let { openListing(it.optInt("id")) } }) {
                    if (spot != null) {
                        AsyncImage(img(spot.optJSONArray("gallery").strings().firstOrNull() ?: spot.str("cover")), spot.str("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0xB3071F1B), 0.34f to Color(0x26071F1B), 0.55f to Color(0x26071F1B), 1f to Color(0xF2071F1B))))
                    }
                    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 58.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Showroom", fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 62.sp, lineHeight = 66.sp, letterSpacing = (-1.5).sp, color = Color.White, maxLines = 1)
                        Text(issueLine(j.str("issue"), ag.str("city")), fontSize = 13.sp, color = Color.White.copy(alpha = 0.92f))
                    }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.width(44.dp).height(3.dp).background(Brand.Gold))
                        Text(spot?.str("title") ?: ag.str("name"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 31.sp, lineHeight = 36.sp, color = Color.White, maxLines = 4, overflow = TextOverflow.Ellipsis)
                        if (spot != null) Text(listOf(spot.str("place"), (spot.str("price_text") + " " + spot.str("period_text")).trim()).filter { it.isNotEmpty() }.joinToString("  ·  "), fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFD9EFE9))
                        if (spot != null) Text("By " + ag.str("name"), fontSize = 13.5.sp, color = Color.White.copy(alpha = 0.85f))
                    }
                }
            }
            items(pages, key = { it.first }) { it.second() }
            item(key = "end") { Spacer(Modifier.fillMaxWidth().background(Brand.Deep).navigationBarsPadding()) }
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            CoverIcon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", onBack)
            if (j.str("web").isNotEmpty()) CoverIcon(Icons.Outlined.Share, "Share", share)
        }
    }
}

@Composable
private fun ShelfCard(l: JSONObject, a: Triple<Color, Color, Color>, closed: String, open: () -> Unit) {
    Column(Modifier.width(220.dp).clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { open() }) {
        Box(Modifier.fillMaxWidth().height(250.dp).background(a.third)) {
            AsyncImage(img(l.str("cover")), l.str("title"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (closed.isNotEmpty()) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.45f)))
            Text(if (closed.isNotEmpty()) closed.uppercase() else l.str("price_text"), Modifier.align(Alignment.BottomStart).padding(10.dp).clip(RoundedCornerShape(12.dp)).background(if (closed.isNotEmpty()) Brand.Ink else a.second).padding(horizontal = 10.dp, vertical = 5.dp), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (l.optBoolean("verified")) Text("✓ Verified", Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(horizontal = 8.dp, vertical = 3.dp), color = Brand.Success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(l.str("title"), fontFamily = Serif, fontWeight = FontWeight(SERIF_W), fontSize = 15.5.sp, lineHeight = 19.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            Text(l.str("place"), fontSize = 12.sp, color = Glass.Text2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(l.optJSONArray("facts").strings().take(3).joinToString(" · "), fontSize = 12.sp, color = a.second, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
