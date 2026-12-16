package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

/* v3.18.0: the Landlordspaces community in the app: discussions and expert answers, replies, saved posts and events.
   Moderation, limits and restrictions are the website's own rules, checked on the server. */

@Composable
private fun TopicCard(t: JSONObject, open: () -> Unit) {
    val au = t.optJSONObject("author") ?: JSONObject()
    SolidPanel(Modifier.fillMaxWidth().clickable { open() }) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (t.optBoolean("pinned")) Pill6("Pinned", Brand.WarnSoft, Brand.Warn)
            if (t.str("section_name").isNotEmpty()) Pill6(t.str("section_name"))
            if (t.str("status") == "answered") Pill6("✓ Answered", Color(0xFFE7F6EF), Color(0xFF087D59))
            else if (t.str("kind") == "question") Pill6("Question", Color(0xFFEFF3F2), Glass.Text2)
        }
        Text(t.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 16.sp, lineHeight = 21.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (t.str("excerpt").isNotEmpty()) Text(t.str("excerpt"), fontSize = 13.5.sp, color = Glass.Text2, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 19.sp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Face(au.str("avatar"), au.str("name"), 26.dp)
            Text(au.str("name") + (if (au.str("expert").isNotEmpty()) " · " + au.str("expert") else ""), fontSize = 12.5.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(15.dp), tint = Glass.Text2); Text("${t.optInt("comments")}", fontSize = 12.5.sp, color = Glass.Text2)
            Icon(Icons.Outlined.ThumbUpOffAlt, null, Modifier.size(15.dp), tint = Glass.Text2); Text("${t.optInt("likes")}", fontSize = 12.5.sp, color = Glass.Text2)
        }
        if (t.str("place").isNotEmpty()) Text("📍 " + t.str("place"), fontSize = 12.sp, color = Glass.Text2)
    }
}

@Composable
private fun EventCard(e: JSONObject, width: androidx.compose.ui.unit.Dp?, open: () -> Unit) {
    val m = if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()
    Column(m.clip(RoundedCornerShape(18.dp)).background(Color.White).clickable { open() }) {
        Box(Modifier.fillMaxWidth().height(110.dp).background(Brush.linearGradient(listOf(Brand.Deep, Brand.Primary)))) {
            if (e.str("cover").isNotEmpty()) AsyncImage(img(e.str("cover")), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Column(Modifier.padding(10.dp).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val s = e.str("starts_at"); val mo = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")
                Text(mo.getOrElse((s.substring(5, 7).toIntOrNull() ?: 1) - 1) { "" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Brand.Primary)
                Text(s.substring(8, 10).trimStart('0'), fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
            }
            if (e.optBoolean("registered")) Text("✓ Going", Modifier.align(Alignment.TopEnd).padding(10.dp).clip(RoundedCornerShape(10.dp)).background(Brand.Success).padding(horizontal = 8.dp, vertical = 3.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(e.str("kind_text").uppercase() + " · " + (if (e.str("mode") == "online") "ONLINE" else e.str("city").uppercase().ifEmpty { "IN PERSON" }), fontSize = 10.5.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold, color = Brand.Primary, maxLines = 1)
            Text(e.str("title"), fontWeight = FontWeight.Bold, color = Brand.Ink, fontSize = 14.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, minLines = 2)
            Text(shortDateTime(e.str("starts_at")) + " UTC", fontSize = 12.sp, color = Glass.Text2)
        }
    }
}

@Composable
fun CommunityScreen(repo: Repo, onBack: () -> Unit, openTopic: (Int) -> Unit, ask: (String) -> Unit, events: () -> Unit, openEvent: (String) -> Unit, mine: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var home by remember { mutableStateOf(repo.session.peek("/community/home?tab=trending")) }
    var tab by remember { mutableStateOf("trending") }
    var section by remember { mutableStateOf("") }
    var q by remember { mutableStateOf("") }
    var topics by remember { mutableStateOf(home?.optJSONArray("topics").objects()) }
    var next by remember { mutableStateOf<Int?>(null) }
    var loading by remember { mutableStateOf(topics.isEmpty()) }
    var error by remember { mutableStateOf("") }
    fun load(page: Int = 1) {
        scope.launch {
            loading = page == 1 && topics.isEmpty()
            val path = if (section.isEmpty() && q.isBlank()) "/community/home?tab=$tab&page=$page" else "/community/topics?section=$section&q=" + android.net.Uri.encode(q.trim()) + "&page=$page"
            online { repo.session.call("GET", path) }.onSuccess { j ->
                if (j.has("sections")) home = j
                val rows = j.optJSONArray("topics").objects(); topics = if (page == 1) rows else topics + rows
                next = if (j.isNull("next")) null else j.optInt("next"); error = ""
            }.onFailure { if (topics.isEmpty()) error = friendly(it) }
            loading = false
        }
    }
    LaunchedEffect(tab, section) { topics = emptyList(); load() }
    val sections = home?.optJSONArray("sections").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        RefreshBox(false, { load() }) {
            LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 100.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { BackTitle("Community", "Ask verified professionals, share what you know", onBack) }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(mine, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.Person, null, Modifier.size(16.dp)); Text(" My community") }
                        OutlinedButton(events, shape = RoundedCornerShape(20.dp)) { Icon(Icons.Outlined.Event, null, Modifier.size(16.dp)); Text(" Events") }
                    }
                }
                item { LsField(q, { q = it }, "Search discussions", icon = Icons.Outlined.Search, trailing = { if (q.isNotBlank()) IconButton({ topics = emptyList(); load() }) { Icon(Icons.Outlined.ArrowForward, "Search", tint = Brand.Primary) } }) }
                if (sections.isNotEmpty()) item { ChoiceRow(listOf("" to "All") + sections.filter { it.str("slug") != "events" }.map { it.str("slug") to it.str("name") }, section, { section = it; q = "" }) }
                if (section.isEmpty() && q.isBlank()) item { ChoiceRow(listOf("trending" to "Trending", "latest" to "Latest", "answered" to "Answered", "following" to "Following"), tab, { tab = it }) }
                val evs = home?.optJSONArray("events").objects()
                if (section.isEmpty() && q.isBlank() && evs.isNotEmpty()) {
                    item { SectionHead("Upcoming events", "See all", events) }
                    item { LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items(evs, key = { it.optInt("id") }) { e -> EventCard(e, 230.dp) { openEvent(e.str("slug")) } } } }
                }
                if (home?.optBoolean("need_login") == true && tab == "following") item { Text("Follow sections and people to see their posts here.", color = Glass.Text2) }
                item { LoadState(loading, error, !loading && error.isEmpty() && topics.isEmpty(), "Nothing here yet. Be the first to ask.") { load() } }
                items(topics, key = { "t" + it.optInt("id") }) { t -> TopicCard(t) { openTopic(t.optInt("id")) } }
                next?.let { n -> item { TextButton({ load(n) }, Modifier.fillMaxWidth()) { Text("Show more", color = Brand.Primary, fontWeight = FontWeight.Bold) } } }
            }
        }
        ExtendedFloatingActionButton({ ask(section) }, Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp), containerColor = Brand.Primary, contentColor = Color.White, shape = RoundedCornerShape(28.dp)) {
            Icon(Icons.Outlined.Edit, null); Text("  Ask or post", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun TopicScreen(repo: Repo, id: Int, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/community/t/$id")) }
    var error by remember { mutableStateOf("") }
    var reply by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", "/community/t/$id") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(id) { load() }
    val j = d
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 150.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Discussion", j?.optJSONObject("topic")?.str("section_name") ?: "", onBack) }
            if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
            val t = j.optJSONObject("topic") ?: JSONObject(); val au = t.optJSONObject("author") ?: JSONObject()
            item { NoticeBar(note) { note = "" } }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Face(au.str("avatar"), au.str("name"), 40.dp)
                        Column(Modifier.weight(1f)) { Text(au.str("name") + if (au.optBoolean("verified")) " ✓" else "", fontWeight = FontWeight.Bold, color = Brand.Ink); Text(listOf(au.str("expert"), shortDate(t.str("created_at"))).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.sp, color = Glass.Text2) }
                        IconButton({ scope.launch { online { repo.session.fresh("POST", "/community/save", JSONObject().put("id", id)) }.onSuccess { load() }.onFailure { note = friendly(it) } } }) {
                            Icon(if (j.optBoolean("saved")) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, "Save", tint = Brand.Primary)
                        }
                        IconButton({ shareText(ctx, t.str("title") + "\n" + SITE + "/community/t/" + id) }) { Icon(Icons.Outlined.Share, "Share", tint = Glass.Text2) }
                    }
                    Text(t.str("title"), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 20.sp, lineHeight = 26.sp)
                    Text(t.str("body"), color = Brand.Ink, fontSize = 15.sp, lineHeight = 22.sp)
                    t.optJSONArray("attachments").objects().forEach { a -> Text("📎 " + a.str("name").ifEmpty { "Attachment" }, color = Brand.Primary, fontSize = 13.5.sp, modifier = Modifier.clickable { openTab(ctx, a.str("url")) }) }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text("${t.optInt("views")} views", fontSize = 12.sp, color = Glass.Text2); if (t.str("place").isNotEmpty()) Text("📍 " + t.str("place"), fontSize = 12.sp, color = Glass.Text2) }
                }
            }
            val cs = j.optJSONArray("comments").objects()
            item { SectionHead(if (cs.isEmpty()) "No replies yet" else "${cs.size} " + if (cs.size == 1) "reply" else "replies") }
            items(cs, key = { it.optInt("id") }) { c ->
                val ca = c.optJSONObject("author") ?: JSONObject()
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (c.optBoolean("best")) Color(0xFFE7F6EF) else Color.White).border(1.dp, if (c.optBoolean("best")) Brand.Success else Brand.Line, RoundedCornerShape(18.dp)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (c.optBoolean("best")) Text("✓ BEST ANSWER", fontSize = 11.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold, color = Brand.Success)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Face(ca.str("avatar"), ca.str("name"), 30.dp)
                        Column(Modifier.weight(1f)) { Text(ca.str("name") + if (ca.optBoolean("verified")) " ✓" else "", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = Brand.Ink); if (ca.str("expert").isNotEmpty()) Text(ca.str("expert"), fontSize = 11.5.sp, color = Brand.Primary) }
                        Text(shortDate(c.str("created_at")), fontSize = 11.5.sp, color = Glass.Text2)
                    }
                    Text(c.str("body"), color = Brand.Ink, fontSize = 14.5.sp, lineHeight = 21.sp)
                    Row(Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                        scope.launch { online { repo.session.fresh("POST", "/community/helpful", JSONObject().put("type", "comment").put("id", c.optInt("id"))) }.onSuccess { load() }.onFailure { note = friendly(it) } }
                    }.padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (c.optBoolean("helpful")) Icons.Outlined.ThumbUp else Icons.Outlined.ThumbUpOffAlt, null, Modifier.size(16.dp), tint = if (c.optBoolean("helpful")) Brand.Primary else Glass.Text2)
                        Text("  Helpful · ${c.optInt("likes")}", fontSize = 12.5.sp, color = Glass.Text2)
                    }
                }
            }
        }
        if (j != null) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.97f)).navigationBarsPadding().imePadding().padding(12.dp)) {
            if (j.optBoolean("can_reply")) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { LsField(reply, { reply = it.take(4000) }, "Write a reply…", singleLine = false) }
                FilledIconButton({
                    if (reply.trim().length >= 2 && !busy) { busy = true; scope.launch {
                        online { repo.session.fresh("POST", "/community/t/$id/reply", JSONObject().put("body", reply.trim())) }.onSuccess { r -> reply = ""; note = r.str("message"); load() }.onFailure { note = friendly(it) }
                        busy = false } }
                }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Brand.Primary), modifier = Modifier.size(50.dp)) { if (busy) CircularProgressIndicator(Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp) else Icon(Icons.Outlined.Send, "Send", tint = Color.White) }
            } else Text(j.str("guard").ifEmpty { "Replies are closed." }, color = Glass.Text2, fontSize = 13.5.sp, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
fun AskScreen(repo: Repo, preset: String, onBack: () -> Unit, posted: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    val sections = remember { repo.session.peek("/community/home?tab=trending")?.optJSONArray("sections").objects().filter { it.optBoolean("postable") } }
    var section by remember { mutableStateOf(preset.takeIf { p -> sections.any { it.str("slug") == p } } ?: "") }
    var kind by remember { mutableStateOf("question") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var state by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var done by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Ask the community", "Be specific: area, budget, what you have tried", onBack) }
            item { NoticeBar(error, true) { error = "" } }
            if (done.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth()) { Text(done, color = Brand.PrimaryDark); PrimaryButton("Back to the community", onBack) } }
            else {
                item { ChoiceRow(listOf("question" to "Ask a question", "discussion" to "Start a discussion"), kind, { kind = it }) }
                item {
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Text("Section", fontWeight = FontWeight.Bold, color = Brand.Ink)
                        if (sections.isEmpty()) Text("Open the community once with internet to load its sections.", color = Glass.Text2, fontSize = 13.sp)
                        ChoiceRow(sections.map { it.str("slug") to it.str("name") }, section, { section = it })
                        LsField(title, { title = it.take(160) }, "Title (at least 8 characters)")
                        LsField(body, { body = it.take(4000) }, "Details", singleLine = false, minLines = 5)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.weight(1f)) { LsField(state, { state = it.take(40) }, "State (optional)") }; Box(Modifier.weight(1f)) { LsField(city, { city = it.take(40) }, "City (optional)") } }
                        Text("Keep it respectful. Do not share phone numbers or bank details in posts.", fontSize = 12.sp, color = Glass.Text2)
                    }
                }
            }
        }
        if (done.isEmpty()) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White.copy(alpha = 0.96f)).navigationBarsPadding().imePadding().padding(16.dp)) {
            PrimaryButton("Post", {
                if (section.isEmpty()) { error = "Choose a section to post in."; return@PrimaryButton }
                if (!busy) { busy = true; scope.launch {
                    online { repo.session.fresh("POST", "/community/ask", JSONObject().put("section", section).put("kind", kind).put("title", title.trim()).put("body", body.trim()).put("state", state.trim()).put("city", city.trim())) }
                        .onSuccess { r -> if (r.optBoolean("pending")) done = r.str("message") else posted(r.optInt("id")) }.onFailure { error = friendly(it) }
                    busy = false } }
            }, enabled = !busy, loading = busy)
        }
    }
}

@Composable
fun EventsScreen(repo: Repo, onBack: () -> Unit, open: (String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf(repo.session.peek("/community/events")) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.call("GET", "/community/events") }.onSuccess { d = it; error = "" }.onFailure { if (d == null) error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val up = d?.optJSONArray("upcoming").objects(); val past = d?.optJSONArray("past").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Events", "Webinars, trainings and meet-ups", onBack) }
            item { LoadState(d == null && error.isEmpty(), error, d != null && up.isEmpty(), "No upcoming events right now.") { load() } }
            items(up, key = { it.optInt("id") }) { e -> EventCard(e, null) { open(e.str("slug")) } }
            if (past.isNotEmpty()) { item { SectionHead("Past events") }; items(past, key = { "p" + it.optInt("id") }) { e -> EventCard(e, null) { open(e.str("slug")) } } }
        }
    }
}

@Composable
fun EventScreen(repo: Repo, slug: String, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var e by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/community/events/" + android.net.Uri.encode(slug)) }.onSuccess { e = it.optJSONObject("event"); error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(slug) { load() }
    val ev = e
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("Event", "", onBack) }
            if (ev == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
            item { EventCard(ev, null) {} }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    Text(ev.str("title"), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink)
                    Text("Starts " + shortDateTime(ev.str("starts_at")) + " UTC" + if (ev.str("ends_at").isNotEmpty()) " · ends " + shortDateTime(ev.str("ends_at")) + " UTC" else "", fontSize = 13.5.sp, color = Glass.Text2)
                    if (ev.str("mode") != "online") Text("📍 " + listOf(ev.str("venue"), ev.str("city"), ev.str("state")).filter { it.isNotEmpty() }.joinToString(", "), fontSize = 13.5.sp, color = Brand.Ink)
                    Text("${ev.optInt("regs")} registered" + if (ev.optInt("capacity") > 0) " of ${ev.optInt("capacity")}" else "", fontSize = 13.sp, color = Glass.Text2)
                    if (ev.str("summary").isNotEmpty()) Text(ev.str("summary"), fontSize = 15.sp, color = Brand.Ink, fontWeight = FontWeight.Medium)
                    if (ev.str("body").isNotEmpty()) Text(ev.str("body").replace(Regex("<[^>]+>"), "").trim(), fontSize = 14.5.sp, color = Brand.Ink, lineHeight = 21.sp)
                    error.takeIf { it.isNotEmpty() }?.let { Text(it, color = Brand.Danger, fontSize = 13.sp) }
                    if (!ev.optBoolean("past")) {
                        if (ev.optBoolean("registered")) {
                            if (ev.str("link").isNotEmpty()) PrimaryButton("Join the event", { openTab(ctx, ev.str("link")) })
                            OutlinedButton({ if (!busy) { busy = true; scope.launch { online { repo.session.fresh("POST", "/community/events/${ev.optInt("id")}/unregister") }.onSuccess { load() }.onFailure { error = friendly(it) }; busy = false } } }, shape = RoundedCornerShape(20.dp)) { Text("Cancel my place") }
                        } else PrimaryButton("Register", { if (!busy) { busy = true; scope.launch { online { repo.session.fresh("POST", "/community/events/${ev.optInt("id")}/register", JSONObject().put("remind", true)) }.onSuccess { load() }.onFailure { error = friendly(it) }; busy = false } } }, loading = busy)
                    } else Text("This event has ended.", color = Glass.Text2)
                }
            }
        }
    }
}

@Composable
fun MyCommunityScreen(repo: Repo, onBack: () -> Unit, openTopic: (Int) -> Unit, openEvent: (String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf("topics") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/community/me") }.onSuccess { d = it; error = "" }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { BackTitle("My community", "Your posts, saved discussions and events", onBack) }
            val j = d
            if (j == null) { item { LoadState(error.isEmpty(), error, false, "") { load() } }; return@LazyColumn }
            val rep = j.optJSONObject("reputation")
            if (rep != null) item { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { rep.keys().asSequence().filter { rep.opt(it) is Number }.take(3).forEach { k -> Pill6(k.replace('_', ' ').replaceFirstChar { it.uppercase() } + ": " + rep.optInt(k)) } } }
            item { ChoiceRow(listOf("topics" to "My posts", "saved" to "Saved", "events" to "My events"), tab, { tab = it }) }
            when (tab) {
                "events" -> { val e = j.optJSONArray("events").objects(); if (e.isEmpty()) item { Text("You have not registered for any events.", color = Glass.Text2) }; items(e, key = { it.optInt("id") }) { ev -> EventCard(ev, null) { openEvent(ev.str("slug")) } } }
                else -> {
                    val t = j.optJSONArray(tab).objects()
                    if (t.isEmpty()) item { Text(if (tab == "saved") "Tap the bookmark on a discussion to keep it here." else "You have not posted yet.", color = Glass.Text2) }
                    items(t, key = { tab + it.optInt("id") }) { x ->
                        if (x.optInt("hidden") == 2) Pill6("Waiting for a moderator", Brand.WarnSoft, Brand.Warn) else if (x.optInt("hidden") == 1) Pill6("Removed by a moderator", Color(0xFFFDECEA), Brand.Danger)
                        TopicCard(x) { openTopic(x.optInt("id")) }
                    }
                }
            }
        }
    }
}
