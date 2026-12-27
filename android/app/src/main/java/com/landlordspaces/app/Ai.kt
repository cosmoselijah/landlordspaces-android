package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** v3.30.33: Max, the AI assistant, has a face. Used wherever the sparkle icon stood for "Ask AI". */
@Composable
internal fun MaxFace(size: androidx.compose.ui.unit.Dp, label: String? = null, modifier: Modifier = Modifier) =
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.max_face), label, modifier.size(size).clip(CircleShape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)

class AiMsg(val mine: Boolean, val text: String, val actions: List<Pair<String, String>> = emptyList(), val suggest: List<String> = emptyList(), val id: Long = 0, val title: String = "")

/** One block of an answer: a title, a step, a point, a fact, a tip or plain words. */
internal data class AiLine(val kind: Char, val text: String, val extra: String = "")
internal fun aiLines(raw: String): List<AiLine> = raw.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }.mapNotNull { l ->
    val fact = Regex("^\\|\\s*(.+?)\\s*\\|\\s*(.+?)\\s*\\|?$").find(l); val step = Regex("^(\\d+)[.)]\\s+(.*)$").find(l)
    when {
        Regex("^[\\s|:-]+$").matches(l) -> null
        l.startsWith("#") -> AiLine('h', l.trimStart('#').trim())
        l.startsWith(">") -> AiLine('t', l.drop(1).trim())
        fact != null -> AiLine('f', fact.groupValues[1], fact.groupValues[2])
        step != null -> AiLine('s', step.groupValues[2], step.groupValues[1])
        l.startsWith("- ") || l.startsWith("• ") -> AiLine('p', l.drop(2).trim())
        else -> AiLine('x', l)
    }
}
private fun bold(s: String) = androidx.compose.ui.text.buildAnnotatedString { s.split("**").forEachIndexed { i, x -> if (i % 2 == 1) { pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)); append(x); pop() } else append(x) } }

/** v3.30.34: Max's answer laid out like the website's: topic, facts in two columns, numbered steps, points and one tip. */
@Composable
internal fun MaxAnswer(text: String, title: String = "", modifier: Modifier = Modifier) {
    val lines = remember(text) { aiLines(text) }; val b = androidx.compose.ui.text.font.FontWeight.Bold
    Column(modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        if (title.isNotEmpty()) Text(title, color = Brand.PrimaryDark, fontSize = 11.sp, fontWeight = b, modifier = Modifier.clip(CircleShape).background(Brand.MintSoft).padding(horizontal = 9.dp, vertical = 3.dp))
        var i = 0
        while (i < lines.size) {
            val l = lines[i]
            if (l.kind == 'f') {
                var e = i; while (e < lines.size && lines[e].kind == 'f') e++
                val rows = lines.subList(i, e)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Brand.Bg)) {
                    rows.forEachIndexed { n, r ->
                        if (n > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White))
                        Row(Modifier.fillMaxWidth().padding(horizontal = 11.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(bold(r.text), color = Brand.Ink, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = b, modifier = Modifier.weight(0.38f)); Text(bold(r.extra), color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.weight(0.62f))
                        }
                    }
                }
                i = e; continue
            }
            when (l.kind) {
                'h' -> Text(bold(l.text), color = Brand.Ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = b, modifier = Modifier.padding(top = 5.dp))
                's' -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.padding(top = 1.dp).size(21.dp).clip(CircleShape).background(Brand.Primary), contentAlignment = Alignment.Center) { Text(l.extra, color = Color.White, fontSize = 11.5.sp, lineHeight = 13.sp, fontWeight = b) }
                    Text(bold(l.text), color = Brand.Ink, fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                }
                'p' -> Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Box(Modifier.padding(top = 8.dp, start = 3.dp).size(6.dp).clip(CircleShape).background(Brand.Primary))
                    Text(bold(l.text), color = Brand.Ink, fontSize = 14.5.sp, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                }
                't' -> Text(bold(l.text), color = Brand.Ink, fontSize = 13.5.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFFEF3DC)).padding(horizontal = 12.dp, vertical = 9.dp))
                else -> Text(bold(l.text), color = Brand.Ink, fontSize = 15.sp, lineHeight = 21.sp)
            }
            i++
        }
    }
}

/** Max, the Landlordspaces AI assistant, inside the app: same brain as the website's "Ask Max", shown as a normal chat. */
@Composable
fun AiScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, openListing: (Int) -> Unit, about: AskAiRoute? = null) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf(AiMsg(false, "Hello! I am Max, your Landlordspaces AI assistant. Ask me about finding, renting, buying or listing a property, or about using the app.", suggest = when (about?.type) { "property" -> listOf("What is the price?", "Is this property verified?", "Which amenities does it have?"); "calculator" -> listOf("Explain my monthly payment", "How much interest will I pay?"); "wallet" -> listOf("How do I withdraw money?", "What is escrow?", "How do I add money to my wallet?"); "search" -> listOf("2 bedroom flat to rent in Lagos", "Is it safe to pay a deposit?"); else -> listOf("How do I list a property?", "How do I get verified?", "Is it safe to pay a deposit?") })) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val list = rememberLazyListState()
    // a long answer opens at its first line, not its last
    LaunchedEffect(msgs.size, busy) { if (msgs.isNotEmpty()) list.animateScrollToItem(if (!busy && !msgs.last().mine && msgs.size > 1) msgs.size - 2 else msgs.size) }
    val rated = remember { androidx.compose.runtime.mutableStateMapOf<Long, Boolean>() }

    fun ask(q: String) {
        val question = q.trim()
        if (question.isEmpty() || busy) return
        val history = msgs.filter { it.text.isNotEmpty() }.map { (if (it.mine) "user" else "assistant") to it.text }
        msgs.add(AiMsg(true, question)); text = ""; busy = true
        scope.launch {
            online { repo.guide(question, history, about) }
                .onSuccess { j ->
                    val reply = j.str("text")
                    if (reply.isEmpty()) msgs.add(AiMsg(false, j.str("message").ifEmpty { "I could not answer that. Please try again, or contact support." }))
                    else msgs.add(AiMsg(false, reply, j.optJSONArray("actions").objects().map { it.str("label") to it.str("url") }, j.optJSONArray("suggest").strings().take(3), j.optLong("id"), j.str("title")))
                }
                .onFailure { msgs.add(AiMsg(false, friendly(it))) }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (!about?.q.isNullOrBlank()) ask(about!!.q) }
    fun go(label: String, url: String) {
        val m = Regex("^/property/([^/?#]+)").find(url)
        if (url.startsWith("/")) { if (m != null) { val id = m.groupValues[1].toIntOrNull(); if (id != null) openListing(id) else openWeb(label, url) } else openWeb(label, url) }
    }

    Column(Modifier.fillMaxSize().background(Brand.Bg).imePadding()) {
        TopBar("Ask Max", onBack)
        if (!about?.label.isNullOrEmpty()) Text("About: " + about!!.label, color = Brand.PrimaryDark, fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().background(Brand.MintSoft).padding(horizontal = 16.dp, vertical = 8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(msgs) { m ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!m.mine) MaxFace(32.dp)
                Column(Modifier.weight(1f), horizontalAlignment = if (m.mine) Alignment.End else Alignment.Start) {
                    Surface(shape = RoundedCornerShape(18.dp), color = if (m.mine) Brand.Primary else Color.White, shadowElevation = if (m.mine) 0.dp else 1.dp, modifier = Modifier.widthIn(max = 420.dp)) {
                        if (!m.mine) MaxAnswer(m.text, m.title)
                        else Text(m.text, color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                    m.actions.forEach { (label, url) ->
                        Surface(shape = RoundedCornerShape(14.dp), color = Brand.MintSoft, modifier = Modifier.padding(top = 6.dp).clickable { go(label, url) }) {
                            Text(label, color = Brand.PrimaryDark, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                    if (!m.mine && m.id > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                        val v = rated[m.id]
                        Text(if (v == null) "Did this help?" else "Thank you", color = Brand.Muted, fontSize = 12.sp)
                        listOf(true to "Yes, it helped", false to "No, it did not help").forEach { (up, label) ->
                            IconButton({ rated[m.id] = up; scope.launch { online { repo.guideRate(m.id, up) } } }) { Icon(if (up) Icons.Outlined.ThumbUp else Icons.Outlined.ThumbDown, label, Modifier.size(17.dp), tint = if (v == up) Brand.Primary else Brand.Muted) }
                        }
                    }
                    if (m === msgs.last()) m.suggest.forEach { q ->
                        Surface(shape = RoundedCornerShape(14.dp), color = Color.White, border = androidx.compose.foundation.BorderStroke(1.dp, Brand.Line), modifier = Modifier.padding(top = 6.dp).clickable { ask(q) }) {
                            Text(q, color = Brand.Primary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp))
                        }
                    }
                }
                }
            }
            if (busy) item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { MaxFace(32.dp); Text("Max is typing…", color = Brand.Muted, fontSize = 13.sp) } }
        }
        Surface(shadowElevation = 8.dp, color = Color.White) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    LsField(text, { text = it }, "Ask Max about property or the app", keyboard = KeyboardOptions(imeAction = ImeAction.Send))
                }
                IconButton({ ask(text) }, enabled = text.isNotBlank() && !busy) { Icon(Icons.AutoMirrored.Filled.Send, "Send", tint = if (text.isNotBlank() && !busy) Brand.Primary else Brand.Muted) }
            }
            Text("Questions are saved with your account and approximate location to improve the answers. Never type a PIN or code.", color = Brand.Muted, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp))
            }
        }
    }
}
