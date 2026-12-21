package com.landlordspaces.app

// v3.30.3 (website phase 628): the lister's 1-tap "Still available?" check. Listings that are not confirmed lose freshness in
// search, then pause; confirming keeps them live (or puts a paused one back), "Mark rented/sold" takes them out of search.

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject

data class StillAvailableRoute(val id: Int) : Screen

@Composable
fun StillAvailableScreen(repo: Repo, id: Int, onBack: () -> Unit, openListing: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf("") }
    var askNo by remember { mutableStateOf(false) }
    fun load() { busy = true; scope.launch { online { repo.session.fresh("GET", "/listings/$id/still-available") }.onSuccess { d = it.optJSONObject("listing"); error = "" }.onFailure { error = friendly(it) }; busy = false } }
    LaunchedEffect(Unit) { load() }
    fun answer(a: String) { busy = true; msg = ""; scope.launch { online { repo.session.fresh("POST", "/listings/$id/still-available", JSONObject().put("answer", a)) }.onSuccess { msg = it.str("message"); d = it.optJSONObject("listing") ?: d }.onFailure { msg = friendly(it) }; busy = false } }
    ScreenTemplate("Still available?", onBack, busy, { load() }) {
        val x = d
        if (x == null) { if (error.isNotEmpty()) StateLine(error, true) { load() } else StateLine("Loading…"); return@ScreenTemplate }
        Card621 {
            Text(x.str("title"), fontWeight = FontWeight.ExtraBold, color = Brand.Ink, fontSize = 17.sp)
            Text(if (x.optBoolean("paused_by_check")) "This listing was paused because it was not confirmed for " + x.optInt("days") + " days. Confirm it to put it back live."
                else "Last shown available " + x.optInt("days") + " day" + (if (x.optInt("days") == 1) "" else "s") + " ago. Confirming keeps it fresh in search; unconfirmed listings sink, then pause.", color = Brand.Muted, fontSize = 13.5.sp)
            if (msg.isNotEmpty()) Text(msg, color = Brand.PrimaryDark, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            if (x.optBoolean("can_answer")) {
                PrimaryButton("Yes, keep it live", { answer("yes") }, Modifier.fillMaxWidth(), enabled = !busy)
                OutlineButton(x.str("no_label").ifEmpty { "Mark rented or sold" }, { askNo = true }, Modifier.fillMaxWidth())
            } else Text("This listing is " + x.str("status") + ", so there is nothing to confirm.", color = Brand.Muted, fontSize = 13.sp)
            if (x.str("status") == "published" && x.str("slug").isNotEmpty()) TextButton({ openListing(x.str("slug")) }) { Text("View the listing") }
        }
    }
    if (askNo) AlertDialog(onDismissRequest = { askNo = false }, title = { Text((d?.str("no_label") ?: "Mark rented") + "?") },
        text = { Text("It will no longer show in search.") },
        confirmButton = { TextButton({ askNo = false; answer("no") }) { Text("Yes") } }, dismissButton = { TextButton({ askNo = false }) { Text("Cancel") } })
}
