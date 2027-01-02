package com.landlordspaces.app

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun OfflineBanner(modifier: Modifier = Modifier, waiting: Int = 0, top: Boolean = true) {
    if (top) DarkTopBar()
    Row(modifier.fillMaxWidth().background(Brand.Ink).then(if (top) Modifier.statusBarsPadding() else Modifier).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.WifiOff, null, Modifier.size(14.dp), tint = Color.White)
        Text((if (Net.online()) "  Could not reach Landlordspaces. Showing saved results." else "  You are offline. Showing saved results.") + (if (waiting > 0) " $waiting change(s) will send when you are back online." else ""), color = Color.White, fontSize = 12.sp)
    }
}

/** Floating bar that appears while two or more properties are picked for comparison. */
@Composable
fun CompareBar(count: Int, onOpen: () -> Unit, onClear: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.padding(16.dp), shape = RoundedCornerShape(28.dp), color = Brand.Forest, shadowElevation = 8.dp) {
        Row(Modifier.padding(start = 20.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Compare ($count)", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { onOpen() }.padding(vertical = 10.dp))
            Spacer(Modifier.width(10.dp))
            IconButton(onClear) { Icon(Icons.Filled.Close, "Clear", tint = Color.White) }
        }
    }
}

@Composable
fun CompareScreen(items: List<Listing>, onBack: () -> Unit, onRemove: (Listing) -> Unit, openListing: (Int) -> Unit) {
    StatusBar(darkBackground = false)
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("Compare properties", onBack)
        if (items.size < 2) {
            EmptyState("Pick at least two", "Open a property and tap the compare icon to add it here.")
            return@Column
        }
        val rows = listOf<Pair<String, (Listing) -> String>>(
            "Price" to { l: Listing -> l.priceText + l.periodText },
            "Type" to { l: Listing -> l.type.ifEmpty { "-" } },
            "Bedrooms" to { l: Listing -> (l.bedrooms ?: 0).toString() },
            "Bathrooms" to { l: Listing -> (l.bathrooms ?: 0).toString() },
            "Size" to { l: Listing -> if (l.size > 0) l.size.toInt().toString() + " " + l.sizeUnit else "-" },
            "Parking" to { l: Listing -> (l.parking ?: 0).toString() },
            "Area" to { l: Listing -> l.area.ifEmpty { "-" } },
            "Listed by" to { l: Listing -> l.ownerName.ifEmpty { "-" } },
            "Verified" to { l: Listing -> if (l.verified) "Yes" else "No" },
        )
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(16.dp)) {
            Row {
                Spacer(Modifier.width(92.dp))
                items.forEach { l ->
                    Column(Modifier.width(150.dp).padding(horizontal = 4.dp).clickable { openListing(l.id) }) {
                        if (l.cover.isNotEmpty()) AsyncImage(l.cover, l.title, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxWidth().height(90.dp).background(Brand.MintSoft, RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp)))
                        Text(l.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                        Text("Remove", color = Brand.Danger, fontSize = 12.sp, modifier = Modifier.clickable { onRemove(l) }.padding(vertical = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            rows.forEachIndexed { i, (label, get) ->
                Row(Modifier.background(if (i % 2 == 0) Color.White else Brand.Bg).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Brand.Muted, fontSize = 12.sp, modifier = Modifier.width(92.dp).padding(start = 6.dp))
                    items.forEach { l -> Text(get(l), fontWeight = FontWeight.Medium, fontSize = 13.sp, modifier = Modifier.width(150.dp).padding(horizontal = 4.dp)) }
                }
            }
        }
    }
}


@Composable
fun TenantsScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    fun load() { scope.launch { loading = true; error = ""; online { repo.tenants() }.onSuccess { data = it }.onFailure { error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("Tenant Manager", onBack)
        Loadable(loading, error, { load() }) {
            val s = data?.optJSONObject("summary") ?: JSONObject()
            val units = data?.optJSONArray("units").objects()
            val cur = s.str("currency").ifEmpty { "NGN" }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("Units" to s.optInt("units").toString(), "Occupied" to s.optInt("occupied").toString(), "Vacant" to s.optInt("vacant").toString()).forEach { (l, v) ->
                        Surface(Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 1.dp) {
                            Column(Modifier.padding(14.dp)) { Text(v, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Brand.Primary); Text(l, color = Brand.Muted, fontSize = 12.sp) }
                        }
                    }
                }
                Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Brand.Forest) {
                    Column(Modifier.padding(18.dp)) {
                        Text("Monthly rent roll", color = Color(0xCCFFFFFF), fontSize = 13.sp)
                        Text(money(s.optDouble("rent_month", 0.0), cur), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp)
                    }
                }
                if (units.isEmpty()) EmptyState("No units yet", "Add your buildings and units to track rent and leases.")
                units.forEach { u ->
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 1.dp) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(u.str("name"), fontWeight = FontWeight.Bold)
                                    Text(u.str("building"), color = Brand.Muted, fontSize = 12.sp)
                                }
                                val occ = u.str("status") == "occupied"
                                Surface(shape = RoundedCornerShape(10.dp), color = if (occ) Brand.MintSoft else Color(0xFFFFF3D6)) {
                                    Text(if (occ) "Occupied" else "Vacant", color = if (occ) Brand.Primary else Color(0xFF8A6100), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                }
                            }
                            if (u.str("tenant_name").isNotEmpty()) Text("Tenant: " + u.str("tenant_name"), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                            Text(money(u.optDouble("rent", 0.0), u.str("currency").ifEmpty { cur }) + " rent" + if (u.str("lease_end").isNotEmpty()) "  ·  lease ends " + u.str("lease_end").take(10) else "", color = Brand.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                }
                PrimaryButton("Open full tenant tools", { openWeb("Tenant Manager", "/pro/tenants") }, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
fun ProfileScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var good by remember { mutableStateOf(false) }
    var kyc by remember { mutableStateOf<JSONObject?>(null) } // v3.41.0: NIN state and the details it locks
    LaunchedEffect(Refresh6.tick) {
        online { repo.session.fresh("GET", "/me").getJSONObject("user") }.onSuccess { u -> kyc = u.optJSONObject("kyc"); name = u.str("name"); phone = u.str("phone"); city = u.str("city"); email = u.str("email"); photo = u.str("avatar") }.onFailure { note = friendly(it) }
        loading = false
    }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("My Profile", onBack)
        Loadable(loading, "", {}) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val shut = kyc.lockedKeys(); val open = listOf("name", "phone", "city").filter { it !in shut }
                NinPanel(kyc)
                ProfilePhotoCard(repo, photo, name, "avatar" in shut) // v3.30.0: native photo upload
                if ("name" in shut) LockedLine("Full name", name) else { Text("Full name", fontWeight = FontWeight.SemiBold); LsField(name, { name = it }, "Your name") }
                if (shut.isNotEmpty()) LockedLine("Email", email) else { Text("Email", fontWeight = FontWeight.SemiBold); Text(email, color = Brand.Muted) }
                if ("phone" in shut) LockedLine("Phone", phone) else { Text("Phone", fontWeight = FontWeight.SemiBold); LsField(phone, { phone = it }, "+234…", keyboard = KeyboardOptions(keyboardType = KeyboardType.Phone)) }
                if ("city" in shut) LockedLine("City", city) else { Text("City", fontWeight = FontWeight.SemiBold); LsField(city, { city = it }, "Where you are based") }
                if (shut.isNotEmpty()) Text("Your account is verified, so these details are locked." + (if (open.isNotEmpty()) " A missing detail can be added once." else "") + " Contact support if something must be corrected.", color = Brand.Muted, fontSize = 13.sp, lineHeight = 18.sp)
                if (note.isNotEmpty()) Text(note, color = if (good) Brand.Primary else Brand.Danger, fontSize = 13.sp)
                if (open.isNotEmpty()) PrimaryButton("Save changes", {
                    saving = true; note = ""
                    scope.launch {
                        online { repo.saveProfile(name, phone, city) }
                            .onSuccess { good = true; note = "Saved."; repo.session.name = name; it.optJSONObject("user")?.optJSONObject("kyc")?.let { k -> kyc = k } }
                            .onFailure { good = false; note = friendly(it) }
                        saving = false
                    }
                }, Modifier.fillMaxWidth(), enabled = !saving, loading = saving)
                OutlineButton("Verification badge", { openWeb("Verification", "app:verification") }, Modifier.fillMaxWidth()) // v3.30.0: native
            }
        }
    }
}

@Composable
fun SecurityScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, onSignedOut: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    fun load() { scope.launch { loading = true; error = ""; online { repo.sessions() }.onSuccess { list = it }.onFailure { error = friendly(it) }; loading = false } }
    LaunchedEffect(Unit) { load() }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("Security & Privacy", onBack)
        Loadable(loading, error, { load() }) {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Devices signed in", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                list.forEach { s ->
                    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = Color.White, shadowElevation = 1.dp) {
                        Column(Modifier.padding(14.dp)) {
                            Text(s.str("device_name").ifEmpty { "Android phone" }, fontWeight = FontWeight.SemiBold)
                            Text("App v" + s.str("app_version") + "  ·  last used " + s.str("last_used").take(16), color = Brand.Muted, fontSize = 12.sp)
                        }
                    }
                }
                if (list.isEmpty()) Text("No other devices.", color = Brand.Muted)
                OutlineButton("Sign out of all devices", { confirm = true }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                SecurityNativeSection(repo) // v3.30.0: password and two-step sign-in, natively
                val ctx = LocalContext.current
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Text("Privacy policy", color = Brand.Primary, modifier = Modifier.clickable { openInBrowser(ctx, "$SITE/p/privacy") })
                    Text("Delete account", color = Brand.Danger, modifier = Modifier.clickable { openInBrowser(ctx, "$SITE/delete-account") })
                }
            }
        }
    }
    if (confirm) GlassAction("Sign out everywhere?", "Every phone and browser using the app will need to sign in again, including this one.", "Sign out all", { confirm = false; scope.launch { online { repo.revokeAll() }; repo.session.clear(); onSignedOut() } }, { confirm = false }, danger = true, icon = Gi.ExitToApp)
}

@Composable
fun HelpScreen(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit, openAi: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val faq = listOf(
        "How do I contact an owner?" to "Open a property and tap Contact Agent. Your message appears under Messages.",
        "How do I list a property?" to "Tap List in the bottom bar and follow the steps. Photos can come from your camera or gallery.",
        "Why is a property marked Verified?" to "Verified properties have had the owner or agent checked by our team.",
        "How do I reset my password?" to "On the sign in screen tap Forgot password and follow the email link.",
    )
    var open by remember { mutableStateOf(-1) }
    Column(Modifier.fillMaxSize().background(Brand.Bg)) {
        TopBar("Help & Support", onBack)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Ask Max, our AI assistant", openAi, Modifier.fillMaxWidth())
            faq.forEachIndexed { i, (q, a) ->
                Surface(Modifier.fillMaxWidth().clickable { open = if (open == i) -1 else i }, shape = RoundedCornerShape(14.dp), color = Color.White, shadowElevation = 1.dp) {
                    Column(Modifier.padding(16.dp)) {
                        Text(q, fontWeight = FontWeight.SemiBold)
                        if (open == i) Text(a, color = Brand.Muted, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            // v3.26.0: no email links in the app. Problems go through a support ticket or the Report Center, so every one gets a ticket and a status.
            PrimaryButton("Open a support ticket", { openWeb("Support ticket", "/support/new") }, Modifier.fillMaxWidth())
            OutlineButton("My Reports", { openWeb("My Reports", "app:reports") }, Modifier.fillMaxWidth())
            OutlineButton("Replay the introduction", { openWeb("Introduction", "app:intro") }, Modifier.fillMaxWidth())
            OutlineButton("Help centre", { openWeb("Help centre", "/help") }, Modifier.fillMaxWidth())
        }
    }
}
