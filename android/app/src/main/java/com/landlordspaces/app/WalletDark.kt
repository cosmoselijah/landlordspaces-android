package com.landlordspaces.app

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/* v3.8.0: the dark emerald wallet. Balances come only from the ledger (/wallet); every action is the website's own:
 * Receive = add money through the payment provider, Pay = send to your bank (and the ways to pay for Landlordspaces items),
 * Scan = check a Landlordspaces receipt or statement QR code, Earn = the referral programme. There is no member-to-member transfer. */

private object WD {
    val Top = Color(0xFF0B4F43)
    val Mid = Color(0xFF0A2E28)
    val Base = Color(0xFF0D1112)
    val Card = Color(0xFF171C1D)
    val Card2 = Color(0xFF1E2526)
    val Line = Color(0x26FFFFFF)
    val Text = Color(0xFFF4F7F6)
    val Text2 = Color(0xA6F4F7F6)
    val Green = Color(0xFF34D399)
    val Amber = Color(0xFFFBBF24)
    val Red = Color(0xFFF87171)
}

private fun Modifier.walletBackground(): Modifier = this.drawBehind {
    drawRect(WD.Base)
    drawRect(Brush.verticalGradient(0f to WD.Top, 0.32f to WD.Mid, 0.62f to WD.Base))
    // Fine diagonal lines in the top band, as in the reference design.
    val step = 18f
    var x = -size.height * 0.45f
    while (x < size.width) {
        drawLine(Color(0x0FFFFFFF), Offset(x, 0f), Offset(x + size.height * 0.45f, size.height * 0.45f), 1.2f)
        x += step
    }
    drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.36f to Color.Transparent, 0.5f to WD.Base))
}

private fun walletStatus(s: String): Pair<String, Color> = when (s) {
    "successful", "completed", "paid", "released" -> "Successful" to WD.Green
    "failed", "failed_returned", "reversed", "cancelled", "declined" -> "Failed" to WD.Red
    else -> "Pending" to WD.Amber
}

/** Saves a PDF from the API: into Downloads (Android 10 and later) and opens it. Reports only what really happened. */
suspend fun savePdf(ctx: Context, session: Session, path: String, name: String): String = withContext(Dispatchers.IO) {
    val bytes = try { session.download(path) } catch (e: ApiError) { return@withContext e.message ?: "The file could not be downloaded." } catch (e: Exception) { return@withContext "No connection. Try again when you are online." }
    if (bytes.size < 5 || String(bytes, 0, 4) != "%PDF") return@withContext "The file could not be downloaded. Please try again."
    var saved = false
    if (Build.VERSION.SDK_INT >= 29) try {
        val v = ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, "application/pdf"); put(MediaStore.Downloads.IS_PENDING, 1) }
        val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)
        if (uri != null) {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            ctx.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            saved = true
        }
    } catch (e: Exception) { saved = false }
    val f = java.io.File(ctx.cacheDir, name); f.writeBytes(bytes)
    withContext(Dispatchers.Main) {
        try {
            val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Open PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { }
    }
    if (saved) "Saved to Downloads: $name" else "Opened $name. Use Share or Save in the PDF viewer to keep a copy."
}

@Composable
fun ReceiptButton(repo: Repo, ref: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    TextButton({ busy = true; scope.launch { val m = savePdf(ctx, repo.session, "/wallet/transactions/" + java.net.URLEncoder.encode(ref, "UTF-8") + "/receipt.pdf", "Landlordspaces-receipt-$ref.pdf"); busy = false; Toast.makeText(ctx, m, Toast.LENGTH_LONG).show() } }, enabled = !busy) {
        Text(if (busy) "Downloading…" else "Download receipt", color = Brand.Primary)
    }
}

@Composable
private fun DarkAction(icon: ImageVector, label: String, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Column(modifier.height(86.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x14FFFFFF)).border(1.dp, WD.Line, RoundedCornerShape(18.dp))
        .clickable(enabled = enabled, onClickLabel = label) { onClick() }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(icon, null, Modifier.size(24.dp), tint = WD.Text.copy(alpha = if (enabled) 1f else 0.4f))
        Spacer(Modifier.height(8.dp))
        Text(label, color = WD.Text.copy(alpha = if (enabled) 1f else 0.4f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun DarkRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WD.Card).border(1.dp, WD.Line, RoundedCornerShape(16.dp)).clickable { onClick() }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.size(20.dp), tint = WD.Green)
        Column(Modifier.weight(1f)) { Text(title, color = WD.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp); if (sub.isNotEmpty()) Text(sub, color = WD.Text2, fontSize = 12.sp, maxLines = 2) }
        Icon(Icons.Outlined.ChevronRight, null, tint = WD.Text2)
    }
}

@Composable
private fun DarkTx(t: JSONObject, hidden: Boolean, onClick: () -> Unit) {
    val inflow = t.str("direction") == "in"
    val (label, color) = walletStatus(t.str("status"))
    Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(0x1AFFFFFF)), contentAlignment = Alignment.Center) {
            Icon(if (inflow) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast, null, Modifier.size(17.dp), tint = if (inflow) WD.Green else WD.Text)
        }
        Column(Modifier.weight(1f)) {
            Text(t.str("title"), color = WD.Text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(shortTime(t.str("occurred_at")), color = WD.Text2, fontSize = 12.sp, maxLines = 1)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(if (hidden) "••••" else (if (inflow) "+" else "−") + money2(t.optDouble("amount", 0.0), t.str("currency")), color = if (inflow) WD.Green else WD.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(label, color = color, fontSize = 11.5.sp)
        }
    }
}

/** The phone wallet. Wide screens keep the two-pane wallet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DarkWallet(repo: Repo, openWeb: (String, String) -> Unit, openNotifications: () -> Unit, openProfile: () -> Unit, openDeals: () -> Unit, openSavings: () -> Unit, openListingKey: (String) -> Unit, openReferral: () -> Unit = {}) {
    StatusBar(darkBackground = true)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }
    var hidden by rememberSaveable { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var avatar by remember { mutableStateOf(repo.session.cacheGet("hm:avatar") ?: "") }
    var unread by remember { mutableIntStateOf(0) }
    var earn by remember { mutableStateOf<JSONObject?>(null) }
    var sheet by remember { mutableStateOf("") }
    var withdrawing by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var openRef by rememberSaveable { mutableStateOf<String?>(null) }
    var scanResult by remember { mutableStateOf<JSONObject?>(null) }
    var scanText by remember { mutableStateOf("") }

    fun load() {
        scope.launch {
            error = ""
            online { repo.wallet() }.onSuccess { data = it }.onFailure { e -> error = if (e is ApiError && e.status == 404) "The wallet needs the latest website update. Please try again later." else friendly(e) }
            loading = false
        }
        scope.launch { online { repo.walletTxns(1, "") }.onSuccess { rows = it.optJSONArray("rows").objects() } }
        scope.launch { online { repo.home() }.onSuccess { unread = it.optJSONObject("kpi")?.optInt("unread_notifications") ?: 0 } }
        scope.launch { online { repo.me() }.onSuccess { avatar = img(it.str("avatar")) } }
        scope.launch { online { repo.session.fresh("GET", "/earn") }.onSuccess { earn = it } }
    }
    LaunchedEffect(Unit) { load() }
    val balances = data?.optJSONArray("balances").objects().sortedBy { if (it.str("currency") == "NGN") 0 else 1 }
    val frozen = data?.optBoolean("frozen") == true
    val banks = data?.optJSONArray("banks").objects()
    val open = data?.optJSONArray("open_withdrawals").objects()
    val moving = open.any { it.str("status") in listOf("queued", "approved", "sending") }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        repeat(60) { delay(5000); online { repo.wallet() }.onSuccess { w -> data = w }; if (data?.optJSONArray("open_withdrawals").objects().none { it.str("status") in listOf("queued", "approved", "sending") }) { load(); return@LaunchedEffect } }
    }
    val pager = rememberPagerState { maxOf(1, balances.size) }
    val bal = balances.getOrNull(pager.currentPage)
    val cur = bal?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"

    fun handleScan(raw: String) {
        scanResult = null; scanText = raw
        val u = try { android.net.Uri.parse(raw) } catch (e: Exception) { null }
        val host = u?.host ?: ""
        if (u == null || !(host == "landlordspaces.com" || host.endsWith(".landlordspaces.com"))) { sheet = "scan"; return }
        val segs = u.pathSegments
        when {
            segs.size >= 3 && segs[0] == "verify" && (segs[1] == "txn" || segs[1] == "statement") -> {
                val kind = if (segs[1] == "txn") "receipt" else "statement"
                sheet = "scan"
                scope.launch {
                    online { repo.session.open("GET", "/verify?kind=$kind&ref=" + java.net.URLEncoder.encode(segs[2], "UTF-8") + "&c=" + java.net.URLEncoder.encode(u.getQueryParameter("c") ?: "", "UTF-8")) }
                        .onSuccess { scanResult = it }.onFailure { e -> scanResult = JSONObject().put("ok", false).put("message", friendly(e)) }
                }
            }
            segs.size >= 2 && (segs[0] == "property" || segs[0] == "p" || segs[0] == "listing") -> openListingKey(segs[1])
            segs.size >= 2 && segs[0] == "r" -> { scanResult = JSONObject().put("ok", true).put("kind", "referral").put("code", segs[1]); sheet = "scan" }
            else -> openWeb("Landlordspaces", u.encodedPath ?: "/")
        }
    }
    fun startScan() {
        try {
            val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder().setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
            com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
                .addOnSuccessListener { b -> handleScan(b.rawValue ?: "") }
                .addOnCanceledListener { }
                .addOnFailureListener { e -> Toast.makeText(ctx, "The scanner could not start on this phone (" + (e.message ?: "Google Play services needed") + ").", Toast.LENGTH_LONG).show() }
        } catch (e: Exception) { Toast.makeText(ctx, "The QR scanner is not available on this phone.", Toast.LENGTH_LONG).show() }
    }

    Box(Modifier.fillMaxSize().walletBackground()) {
        RefreshBox(loading, { load() }) { LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = LocalNavPad.current + 96.dp)) { // clear of the floating bar and the + button
            item {
                Row(Modifier.statusBarsPadding().padding(top = 10.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(CircleShape).clickable(onClickLabel = "Profile") { openProfile() }) { Avatar(avatar, repo.session.name, 42.dp) }
                    Text("Wallet", color = WD.Text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, modifier = Modifier.weight(1f).padding(start = 12.dp))
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x1FFFFFFF)).clickable(onClickLabel = "Notifications") { openNotifications() }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Notifications, "Notifications", Modifier.size(21.dp), tint = WD.Text)
                        if (unread > 0) Box(Modifier.align(Alignment.TopEnd).size(9.dp).clip(CircleShape).background(WD.Red))
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().padding(top = 34.dp, bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("TOTAL BALANCE", color = WD.Text2, fontSize = 13.sp, letterSpacing = 1.2.sp)
                        IconButton({ hidden = !hidden }, Modifier.size(32.dp)) { Icon(if (hidden) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, if (hidden) "Show balance" else "Hide balance", Modifier.size(18.dp), tint = WD.Text2) }
                    }
                    if (loading && data == null) CircularProgressIndicator(color = WD.Green, modifier = Modifier.padding(20.dp))
                    else if (data == null) {
                        Text(error.ifEmpty { "The wallet could not be loaded." }, color = WD.Text, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(16.dp))
                        OutlinedButton({ loading = true; load() }, border = BorderStroke(1.dp, WD.Line)) { Text("Try again", color = WD.Text) }
                    } else {
                        HorizontalPager(pager, Modifier.fillMaxWidth()) { i ->
                            val b = balances.getOrNull(i)
                            val c = b?.str("currency")?.ifEmpty { "NGN" } ?: "NGN"
                            val full = money2(b?.optDouble("available", 0.0) ?: 0.0, c)
                            val sym = full.takeWhile { !it.isDigit() && it != '-' }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                if (hidden) Text("••••••", color = WD.Text, fontSize = 52.sp, fontWeight = FontWeight.Light)
                                else { Text(sym, color = WD.Text2, fontSize = 40.sp, fontWeight = FontWeight.Light); Text(full.removePrefix(sym), color = WD.Text, fontSize = 54.sp, fontWeight = FontWeight.Light, maxLines = 1) }
                            }
                        }
                        Text("Available · $cur", color = WD.Text2, fontSize = 12.5.sp)
                        if (balances.size > 1) Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            repeat(balances.size) { i -> Box(Modifier.size(if (i == pager.currentPage) 7.dp else 5.dp).clip(CircleShape).background(if (i == pager.currentPage) WD.Text else WD.Text2.copy(alpha = 0.5f)).clickable { scope.launch { pager.animateScrollToPage(i) } }) }
                        }
                        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Pending", color = WD.Text2, fontSize = 11.5.sp); Text(if (hidden) "••••" else money2(bal?.optDouble("pending", 0.0) ?: 0.0, cur), color = WD.Amber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("Held in Deal Guard", color = WD.Text2, fontSize = 11.5.sp); Text(if (hidden) "••••" else money2(bal?.optDouble("held", 0.0) ?: 0.0, cur), color = WD.Text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                        }
                        if (frozen) Text("Your wallet is paused while our team checks your account. Contact support for help.", color = WD.Amber, fontSize = 12.5.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            if (data != null) item {
                Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DarkAction(Icons.Outlined.SouthWest, "Receive", Modifier.weight(1f), !frozen) { sheet = "receive" }
                    DarkAction(Icons.Outlined.NorthEast, "Pay", Modifier.weight(1f), !frozen) { sheet = "pay" }
                    DarkAction(Icons.Outlined.QrCodeScanner, "Scan", Modifier.weight(1f)) { startScan() }
                    DarkAction(Icons.Outlined.CardGiftcard, "Earn", Modifier.weight(1f)) { openReferral() }
                }
            }
            if (notice.isNotEmpty()) item { Text(notice, color = WD.Green, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp)) }
            items(open, key = { "w" + it.optInt("id") }) { p ->
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(WD.Card).border(1.dp, WD.Line, RoundedCornerShape(16.dp)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Withdrawal to " + p.str("bank"), color = WD.Text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(p.str("status_text").ifEmpty { "Processing" } + " · Ref " + p.str("reference"), color = WD.Amber, fontSize = 12.sp)
                        if (p.str("review_reason").isNotEmpty()) Text(p.str("review_reason"), color = WD.Text2, fontSize = 12.sp)
                    }
                    Text(money2(p.optDouble("amount", 0.0), p.str("currency")), color = WD.Text, fontWeight = FontWeight.SemiBold)
                }
            }
            earn?.takeIf { it.optBoolean("open") && it.str("code").isNotEmpty() }?.let { e ->
                item {
                    Row(Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(WD.Card).border(1.dp, WD.Line, RoundedCornerShape(18.dp)).clickable { openReferral() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Refer & earn", color = WD.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text("Earn rewards when people you invite join and list on Landlordspaces. Your code: " + e.str("code"), color = WD.Text2, fontSize = 12.5.sp)
                        }
                        Icon(Icons.Outlined.Handshake, null, Modifier.size(40.dp), tint = WD.Text2)
                    }
                }
            }
            if (data != null) item {
                Row(Modifier.padding(top = 22.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Recent transactions", color = WD.Text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text("View all", color = WD.Green, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { sheet = "all" }.padding(6.dp))
                }
            }
            if (data != null && rows.isEmpty()) item { Text("No transactions yet. Money in and out of your wallet shows here.", color = WD.Text2, fontSize = 13.sp, modifier = Modifier.padding(vertical = 10.dp)) }
            items(rows.take(6), key = { "t" + it.str("ref") }) { t -> DarkTx(t, hidden) { openRef = t.str("ref") } }
            if (data != null) item {
                Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    DarkRow(Icons.Outlined.Description, "Statements", "Download a statement as PDF") { sheet = "statements" }
                    DarkRow(Icons.Outlined.AccountBalance, "Bank accounts", if (banks.isEmpty()) "Add the account you withdraw to" else banks.size.toString() + " saved") { sheet = "banks" }
                    DarkRow(Icons.Outlined.Savings, "Rent Savings & loans", "Save towards rent, or see your loan") { openSavings() }
                    DarkRow(Icons.Outlined.Shield, "Deals & Deal Guard", "Deposits held safely until the deal completes") { openDeals() }
                }
            }
        } }
    }

    // ---------------------------------------------------------------- sheets
    if (sheet.isNotEmpty()) ModalBottomSheet(onDismissRequest = { sheet = ""; scanResult = null }, containerColor = WD.Card, contentColor = WD.Text) {
        Column(Modifier.fillMaxWidth().heightIn(max = 640.dp).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (sheet) {
                "receive" -> ReceiveSheet(repo, cur, { sheet = ""; adding = true })
                "pay" -> {
                    SheetTitle("Pay")
                    DarkRow(Icons.Outlined.AccountBalance, "Send to my bank account", "Withdraw from your available balance") { sheet = ""; if (banks.isEmpty()) sheet = "banks" else withdrawing = true }
                    DarkRow(Icons.Outlined.Shield, "Pay a Deal Guard deposit", "Open your deals to pay a deposit that is due") { sheet = ""; openDeals() }
                    DarkRow(Icons.Outlined.Savings, "Pay into Rent Savings", "Add to a savings goal") { sheet = ""; openSavings() }
                    Text("Sending money to another member is not available on Landlordspaces.", color = WD.Text2, fontSize = 12.sp)
                }
                "earn" -> EarnSheet(earn)
                "statements" -> StatementsSheet(repo, cur)
                "banks" -> BanksSheet(repo) { load() }
                "all" -> AllTxSheet(repo, hidden) { r -> openRef = r }
                "scan" -> {
                    SheetTitle("Scan result")
                    val r = scanResult
                    if (r == null && scanText.isNotEmpty() && !(scanText.contains("landlordspaces.com"))) {
                        Text("This QR code is not from Landlordspaces, so the app does not open it.", color = WD.Text)
                        Text(scanText, color = WD.Text2, fontSize = 12.sp, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    } else if (r == null) CircularProgressIndicator(color = WD.Green)
                    else if (r.str("kind") == "referral") { Text("This is a Landlordspaces referral link (code " + r.str("code") + "). New members use it when they sign up.", color = WD.Text) }
                    else if (!r.optBoolean("ok")) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.ErrorOutline, null, tint = WD.Red); Text("Not confirmed", color = WD.Red, fontWeight = FontWeight.Bold) }
                        Text(r.optString("message", "No Landlordspaces document matches this code. It may have been altered."), color = WD.Text)
                    } else {
                        val d = r.optJSONObject("receipt") ?: r.optJSONObject("statement") ?: JSONObject()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Icon(Icons.Outlined.Verified, null, tint = WD.Green); Text("Genuine Landlordspaces " + r.str("kind"), color = WD.Green, fontWeight = FontWeight.Bold) }
                        d.keys().asSequence().filter { d.opt(it) is String || d.opt(it) is Number }.forEach { k ->
                            Row { Text(k.replace('_', ' ').replaceFirstChar { it.uppercase() }, color = WD.Text2, fontSize = 13.sp, modifier = Modifier.width(120.dp)); Text(d.opt(k).toString(), color = WD.Text, fontSize = 13.sp) }
                        }
                        Text("Checked just now against the Landlordspaces ledger.", color = WD.Text2, fontSize = 12.sp)
                    }
                    OutlinedButton({ sheet = ""; startScan() }, border = BorderStroke(1.dp, WD.Line)) { Text("Scan another", color = WD.Text) }
                }
            }
        }
    }
    if (withdrawing && data != null) WithdrawDialog(repo, cur, bal?.optDouble("available", 0.0) ?: 0.0, data?.optDouble("min_withdrawal", 0.0) ?: 0.0, banks) { msg -> withdrawing = false; if (msg.isNotEmpty()) { notice = msg; load() } }
    if (adding) AddMoneyFlow(repo, cur) { msg -> adding = false; if (msg.isNotEmpty()) { notice = msg; load() } }
    openRef?.let { ref -> TxDialog(repo, ref) { openRef = null } }
}

@Composable private fun SheetTitle(t: String) = Text(t, color = WD.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold)

@Composable
private fun ReceiveSheet(repo: Repo, cur: String, addMoney: () -> Unit) {
    var dep by remember { mutableStateOf<List<JSONObject>?>(null) }
    LaunchedEffect(Unit) { online { repo.walletTxns(1, "deposit") }.onSuccess { dep = it.optJSONArray("rows").objects() } }
    SheetTitle("Receive")
    Text("Add money to your wallet by card, bank transfer or USSD on the payment provider's secure page. The money shows here once the provider confirms it.", color = WD.Text2, fontSize = 13.sp)
    Button({ addMoney() }, Modifier.fillMaxWidth().height(50.dp), colors = ButtonDefaults.buttonColors(containerColor = WD.Green, contentColor = Color(0xFF05201A))) { Text("Add money ($cur)", fontWeight = FontWeight.Bold) }
    Text("Deposit history", color = WD.Text, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    val d = dep
    if (d == null) CircularProgressIndicator(color = WD.Green) else if (d.isEmpty()) Text("No deposits yet.", color = WD.Text2, fontSize = 13.sp)
    else d.take(10).forEach { t -> DarkTx(t, false) { } }
}

@Composable
private fun EarnSheet(e: JSONObject?) {
    val ctx = LocalContext.current
    SheetTitle("Earn")
    if (e == null) { CircularProgressIndicator(color = WD.Green); return }
    if (!e.optBoolean("open") && e.str("code").isEmpty()) { Text(e.str("title"), color = WD.Text, fontWeight = FontWeight.SemiBold); Text(e.str("message"), color = WD.Text2, fontSize = 13.sp); return }
    val cur = e.str("currency").ifEmpty { "NGN" }
    Text("Share your link. When people you invite join and list properties, you earn rewards, paid as the programme rules say.", color = WD.Text2, fontSize = 13.sp)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WD.Card2).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text("Your code", color = WD.Text2, fontSize = 12.sp); Text(e.str("code"), color = WD.Text, fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp) }
        TextButton({
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "Join me on Landlordspaces: " + e.str("link")), "Share your link"))
        }) { Icon(Icons.Outlined.Share, null, tint = WD.Green); Text("  Share", color = WD.Green) }
    }
    Text(e.str("link"), color = WD.Text2, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("Earned" to e.optDouble("earned", 0.0), "Pending" to e.optDouble("pending", 0.0), "Available" to e.optDouble("available", 0.0)).forEach { (l, v) ->
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(WD.Card2).padding(10.dp)) { Text(l, color = WD.Text2, fontSize = 11.5.sp); Text(money2(v, cur), color = WD.Text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
        }
    }
    Text("${e.optInt("referred")} people joined with your link", color = WD.Text2, fontSize = 13.sp)
    val rates = e.optJSONArray("rates").objects()
    if (rates.isNotEmpty()) { Text("How you earn", color = WD.Text, fontWeight = FontWeight.SemiBold); rates.forEach { r -> Text("• " + r.str("label") + ": " + money2(r.optDouble("amount", 0.0), cur), color = WD.Text2, fontSize = 13.sp) } }
    if (e.str("processing_note").isNotEmpty()) Text(e.str("processing_note"), color = WD.Text2, fontSize = 12.sp)
    val act = e.optJSONArray("activity").objects()
    if (act.isNotEmpty()) { Text("Recent rewards", color = WD.Text, fontWeight = FontWeight.SemiBold); act.take(8).forEach { a -> Row { Text(a.str("note"), color = WD.Text, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis); Text("+" + money2(a.optDouble("amount", 0.0), cur), color = WD.Green, fontSize = 13.sp) } } }
}

@Composable
private fun StatementsSheet(repo: Repo, cur: String) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<JSONObject>?>(null) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf("") }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/wallet/statements") }.onSuccess { list = it.optJSONArray("statements").objects() }.onFailure { msg = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    val months = remember { (0 until 12).map { i -> java.time.YearMonth.now().minusMonths(i.toLong()) } }
    SheetTitle("Statements")
    Text("A statement is made from the ledger for the month you choose, with a QR code anyone can scan to check it.", color = WD.Text2, fontSize = 13.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        months.forEach { m ->
            val key = m.toString()
            OutlinedButton({
                busy = key; msg = ""
                scope.launch {
                    online { repo.session.fresh("POST", "/wallet/statements", JSONObject().put("kind", "monthly").put("month", key).put("currency", cur)) }
                        .onSuccess { r -> val ref = r.optJSONObject("statement")?.str("ref") ?: ""; msg = savePdf(ctx, repo.session, "/wallet/statements/" + java.net.URLEncoder.encode(ref, "UTF-8") + ".pdf", "Landlordspaces-statement-$ref.pdf"); load() }
                        .onFailure { e -> msg = friendly(e) }
                    busy = ""
                }
            }, enabled = busy.isEmpty(), border = BorderStroke(1.dp, WD.Line)) { Text(if (busy == key) "Making…" else m.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.UK) + " " + m.year, color = WD.Text, fontSize = 13.sp) }
        }
    }
    if (msg.isNotEmpty()) Text(msg, color = WD.Green, fontSize = 13.sp)
    Text("Issued statements", color = WD.Text, fontWeight = FontWeight.SemiBold)
    val l = list
    if (l == null) CircularProgressIndicator(color = WD.Green) else if (l.isEmpty()) Text("None yet.", color = WD.Text2, fontSize = 13.sp)
    else l.take(12).forEach { s ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { scope.launch { msg = savePdf(ctx, repo.session, "/wallet/statements/" + java.net.URLEncoder.encode(s.str("ref"), "UTF-8") + ".pdf", "Landlordspaces-statement-" + s.str("ref") + ".pdf") } }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.PictureAsPdf, null, tint = WD.Green)
            Column(Modifier.weight(1f).padding(start = 10.dp)) { Text(s.str("period"), color = WD.Text, fontSize = 13.5.sp); Text(s.str("wallet") + " · " + s.str("currency") + " · " + s.optInt("lines") + " lines", color = WD.Text2, fontSize = 12.sp) }
            Icon(Icons.Outlined.Download, "Download", tint = WD.Text2)
        }
    }
}

@Composable
private fun BanksSheet(repo: Repo, changed: () -> Unit) {
    val scope = rememberCoroutineScope()
    var d by remember { mutableStateOf<JSONObject?>(null) }
    var msg by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var bank by remember { mutableStateOf<JSONObject?>(null) }
    var acct by remember { mutableStateOf("") }
    var find by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun load() { scope.launch { online { repo.session.fresh("GET", "/wallet/banks") }.onSuccess { d = it }.onFailure { msg = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun act(path: String, body: JSONObject = JSONObject()) { busy = true; scope.launch { online { repo.session.fresh("POST", path, body) }.onSuccess { msg = it.optString("message"); adding = false; acct = ""; bank = null; load(); changed() }.onFailure { msg = friendly(it) }; busy = false } }
    SheetTitle("Bank accounts")
    if (msg.isNotEmpty()) Text(msg, color = WD.Green, fontSize = 13.sp)
    val x = d
    if (x == null) { CircularProgressIndicator(color = WD.Green); return }
    val mine = x.optJSONArray("banks").objects()
    if (mine.isEmpty() && !adding) Text("No bank account yet. Add the account in your own name that you withdraw to.", color = WD.Text2, fontSize = 13.sp)
    mine.forEach { b ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(WD.Card2).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(b.str("bank_name") + " " + b.str("account"), color = WD.Text, fontWeight = FontWeight.SemiBold)
            Text(b.str("account_name") + (if (!b.optBoolean("confirmed")) " · not confirmed by the bank" else if (!b.optBoolean("name_matches")) " · name differs from your account, checked before payment" else ""), color = WD.Text2, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (b.optBoolean("is_default")) Text("Default", color = WD.Green, fontSize = 12.5.sp) else Text("Make default", color = WD.Green, fontSize = 12.5.sp, modifier = Modifier.clickable(enabled = !busy) { act("/wallet/banks/" + b.optInt("id") + "/default") })
                Text("Remove", color = WD.Red, fontSize = 12.5.sp, modifier = Modifier.clickable(enabled = !busy) { act("/wallet/banks/" + b.optInt("id") + "/remove") })
            }
        }
    }
    if (!adding) OutlinedButton({ adding = true; msg = "" }, border = BorderStroke(1.dp, WD.Line)) { Icon(Icons.Outlined.Add, null, tint = WD.Text); Text("  Add a bank account", color = WD.Text) }
    else {
        val all = x.optJSONArray("bank_list").objects()
        val b = bank
        if (b == null) {
            OutlinedTextField(find, { find = it }, label = { Text("Find your bank") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = WD.Text, unfocusedTextColor = WD.Text, focusedBorderColor = WD.Green, unfocusedBorderColor = WD.Line, focusedLabelColor = WD.Green, unfocusedLabelColor = WD.Text2, cursorColor = WD.Green))
            all.filter { find.isBlank() || it.str("name").contains(find.trim(), true) }.take(25).forEach { k ->
                Text(k.str("name"), color = WD.Text, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().clickable { bank = k }.padding(vertical = 9.dp))
            }
        } else {
            Text(b.str("name") + "  (change)", color = WD.Green, modifier = Modifier.clickable { bank = null })
            OutlinedTextField(acct, { v -> acct = v.filter { it.isDigit() }.take(10) }, label = { Text("10-digit account number") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = WD.Text, unfocusedTextColor = WD.Text, focusedBorderColor = WD.Green, unfocusedBorderColor = WD.Line, focusedLabelColor = WD.Green, unfocusedLabelColor = WD.Text2, cursorColor = WD.Green))
            Text("We ask your bank for the account name and save the name it gives.", color = WD.Text2, fontSize = 12.sp)
            Button({ act("/wallet/banks", JSONObject().put("bank_code", b.str("code")).put("account_number", acct)) }, enabled = acct.length == 10 && !busy, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = WD.Green, contentColor = Color(0xFF05201A))) { Text(if (busy) "Checking with the bank…" else "Check and save", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun AllTxSheet(repo: Repo, hidden: Boolean, open: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var pages by remember { mutableIntStateOf(1) }
    var filter by remember { mutableStateOf("") }
    LaunchedEffect(filter) { online { repo.walletTxns(1, filter) }.onSuccess { rows = it.optJSONArray("rows").objects(); page = 1; pages = it.optInt("pages", 1) } }
    SheetTitle("All transactions")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("" to "All", "deposit" to "Money in", "withdrawal" to "Withdrawals", "payment" to "Payments", "refund" to "Refunds").forEach { (k, t) ->
            Text(t, color = if (filter == k) Color(0xFF05201A) else WD.Text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (filter == k) WD.Green else WD.Card2).clickable { filter = k }.padding(horizontal = 12.dp, vertical = 7.dp))
        }
    }
    if (rows.isEmpty()) Text("No transactions here.", color = WD.Text2, fontSize = 13.sp)
    rows.forEach { t -> DarkTx(t, hidden) { open(t.str("ref")) } }
    if (page < pages) TextButton({ scope.launch { online { repo.walletTxns(page + 1, filter) }.onSuccess { rows = rows + it.optJSONArray("rows").objects(); page += 1 } } }) { Text("Show more", color = WD.Green) }
}
