package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID
import kotlin.math.pow

/* v3.6.0: the Create (+) hub, Wanted ads, the mortgage calculator, language and currency, Rent Savings and the AI button.
 * Everything reads and writes the website's own records through /api/mobile/v1; nothing here is sample data. */

data class NewListingRoute(val market: String) : Screen
data object WantedRoute : Screen
data class MortgageRoute(val price: Double, val currency: String) : Screen
data object PrefsRoute : Screen
data object RentSavingsRoute : Screen

private class CreateItem(val icon: ImageVector, val title: String, val sub: String, val go: () -> Unit)

/** The floating buttons over the tabs: + opens the Create hub; the AI button (Home, Search, Map) opens the assistant. */
@Composable
fun CreateFabs(showAi: Boolean, lift: Boolean, onCreate: () -> Unit, onAi: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.padding(end = 16.dp, bottom = if (lift) 76.dp else 16.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showAi) SmallFloatingActionButton(onClick = onAi, containerColor = Color.White, contentColor = Brand.Primary, shape = CircleShape) {
            Icon(Icons.Outlined.AutoAwesome, "Ask Landlordspaces AI")
        }
        FloatingActionButton(onClick = onCreate, containerColor = Brand.Primary, contentColor = Color.White, shape = CircleShape) {
            Icon(Icons.Outlined.Add, "Create")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateSheet(onDismiss: () -> Unit, listProperty: () -> Unit, postWanted: () -> Unit, requestService: () -> Unit, mortgage: () -> Unit, savings: () -> Unit, wanted: () -> Unit) {
    val items = listOf(
        CreateItem(Icons.Outlined.AddHome, "List a property", "Sell or rent out a property", listProperty),
        CreateItem(Icons.Outlined.PersonSearch, "Post a Property Request", "Tell owners and agents what you are looking for", postWanted),
        CreateItem(Icons.Outlined.Handshake, "Request a service", "Inspectors, professionals, agents and house finding", requestService),
        CreateItem(Icons.Outlined.ManageSearch, "Property Requests", "People looking for a property", wanted),
        CreateItem(Icons.Outlined.Calculate, "Mortgage calculator", "Monthly payments for a price, deposit and rate", mortgage),
        CreateItem(Icons.Outlined.Savings, "Rent Savings goal", "Save towards your rent", savings),
    )
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Create", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink, modifier = Modifier.padding(bottom = 6.dp))
            items.forEach { c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onDismiss(); c.go() }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(c.icon, null, tint = Brand.Primary) }
                    Column(Modifier.weight(1f)) {
                        Text(c.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink)
                        Text(c.sub, fontSize = 12.5.sp, color = Brand.Muted)
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
                }
            }
        }
    }
}

/** A new listing straight from the Create hub; "buy" is a Wanted ad, exactly as on the website. */
@Composable
fun NewListingScreen(session: Session, repo: Repo, market: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var form by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { online { repo.listingForm() }.onSuccess { form = it }.onFailure { error = friendly(it) } }
    val f = form
    if (f == null) {
        Column(Modifier.fillMaxSize().background(Brand.Bg)) {
            StatusBar(darkBackground = false)
            TopBar(if (market == "buy") "Post a Property Request" else "Create property", onClose)
            EmptyState("Getting the form ready", error.ifEmpty { "One moment." })
        }
    } else ListingEditor(session, f, null, ctx, onClose, startMarket = market)
}

/** Wanted ads: people looking for a property (published listings with market "buy" on the website, shown at /buy). */
@Composable
fun WantedGlass(repo: Repo, onBack: () -> Unit, openListing: (Int) -> Unit, postWanted: () -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<Listing>?>(null) }
    var total by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf("") }
    fun load() { error = ""; scope.launch { online { repo.listings(query, "wanted", "", "", "", 1, "&fresh=1") }.onSuccess { rows = it.first; total = it.second.optInt("total", it.first.size) }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Property Requests", "People looking for a property. Have one that fits? Message them.", onBack) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    LsField(query, { query = it }, "Area, type or budget", Modifier.weight(1f), icon = Icons.Outlined.Search)
                    FilledIconButton({ load() }, colors = IconButtonDefaults.filledIconButtonColors(containerColor = Brand.Primary)) { Icon(Icons.Outlined.Search, "Search", tint = Color.White) }
                }
            }
            item { PrimaryButton("Post a Property Request", postWanted, Modifier.fillMaxWidth(), icon = Icons.Outlined.Add) }
            val r = rows
            if (r == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (r != null && r.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No Property Requests" + (if (query.isNotBlank()) " for \"$query\"" else " yet"), fontWeight = FontWeight.Bold, color = Glass.Text); Text("Post one and owners and agents can reach you.", color = Glass.Text2, fontSize = 13.sp) } }
            if (r != null && r.isNotEmpty()) item { Text("$total wanted " + (if (total == 1) "ad" else "ads"), color = Glass.Text2, fontSize = 12.5.sp) }
            if (r != null) items(r, key = { it.id }) { l ->
                SolidPanel(Modifier.fillMaxWidth().clickable { openListing(l.id) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StatusTag("Request", "pending")
                        if (l.type.isNotEmpty()) Text(l.type, fontSize = 12.sp, color = Brand.Muted)
                    }
                    Text(l.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (l.price > 0) Text("Budget " + l.priceText, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Brand.Primary)
                    Text(listOf(l.area, l.ownerName).filter { it.isNotEmpty() }.joinToString(" · "), fontSize = 12.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Mortgage calculator: plain arithmetic on what you enter. The interest rate is yours to enter (from your lender); nothing is assumed. */
@Composable
fun MortgageCalc(price0: Double, currency0: String, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    var price by remember { mutableStateOf(if (price0 > 0) Math.round(price0).toString() else "") }
    val currency = currency0.ifEmpty { "NGN" }
    var depositPct by remember { mutableFloatStateOf(20f) }
    var rate by remember { mutableStateOf("") }
    var years by remember { mutableFloatStateOf(20f) }
    val p = price.replace(",", "").toDoubleOrNull() ?: 0.0
    val r = rate.replace(",", ".").toDoubleOrNull()
    val loan = p * (1 - depositPct / 100.0)
    val n = years.toInt() * 12
    val monthly = if (r == null || loan <= 0 || n <= 0) null else if (r == 0.0) loan / n else { val m = r / 100.0 / 12.0; loan * m / (1 - (1 + m).pow(-n)) }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Mortgage calculator", "An estimate from the numbers you enter", onBack) }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    LsField(price, { v -> price = v.filter { it.isDigit() || it == '.' } }, "Property price ($currency)", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("Deposit: ${depositPct.toInt()}%  ·  " + money2(p * depositPct / 100.0, currency), fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 13.5.sp)
                    Slider(depositPct, { depositPct = Math.round(it).toFloat() }, valueRange = 0f..90f, colors = SliderDefaults.colors(thumbColor = Brand.Primary, activeTrackColor = Brand.Primary))
                    LsField(rate, { v -> rate = v.filter { it.isDigit() || it == '.' } }, "Interest rate per year (%) from your lender", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Text("Term: ${years.toInt()} years", fontWeight = FontWeight.SemiBold, color = Brand.Ink, fontSize = 13.5.sp)
                    Slider(years, { years = Math.round(it).toFloat() }, valueRange = 1f..35f, colors = SliderDefaults.colors(thumbColor = Brand.Primary, activeTrackColor = Brand.Primary))
                }
            }
            item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    if (monthly == null) Text(if (p <= 0) "Enter the property price." else "Enter the interest rate your lender quoted to see the monthly payment.", color = Brand.Muted, fontSize = 13.5.sp)
                    else {
                        Text("Monthly payment", color = Brand.Muted, fontSize = 12.5.sp)
                        Text(money2(monthly, currency), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Brand.Ink)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Loan amount", color = Brand.Muted, fontSize = 13.sp); Text(money2(loan, currency), fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Total repaid", color = Brand.Muted, fontSize = 13.sp); Text(money2(monthly * n, currency), fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Total interest", color = Brand.Muted, fontSize = 13.sp); Text(money2(monthly * n - loan, currency), fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
                    }
                    if (monthly != null) AskAiButton("Explain this result", AskAiRoute("calculator", label = "Mortgage calculator", q = "Explain my monthly payment", values = mapOf("price" to p.toString(), "deposit" to depositPct.toInt().toString(), "rate" to (r ?: 0.0).toString(), "years" to years.toInt().toString())))
                    Text("This is an estimate, not a loan offer. Fees, insurance and the lender's own terms are not included.", fontSize = 12.sp, color = Brand.Muted)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().glass(RoundedCornerShape(14.dp)).clickable { openWeb("Property valuation", "/tools/valuation") }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.QueryStats, null, tint = Glass.Mint)
                    Column(Modifier.weight(1f)) { Text("What is the property worth?", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Open the Landlordspaces valuation tool", fontSize = 12.5.sp, color = Glass.Text2) }
                    Icon(Icons.Outlined.ChevronRight, null, tint = Glass.Text2)
                }
            }
        }
    }
}

@Composable
private fun PickDialog(title: String, options: List<Pair<String, String>>, selected: String, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title, fontWeight = FontWeight.Bold) }, text = {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(options) { (code, name) ->
                Row(Modifier.fillMaxWidth().clickable { onPick(code) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(code == selected, { onPick(code) }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Primary))
                    Text(name, color = Brand.Ink)
                }
            }
        }
    }, confirmButton = { TextButton(onDismiss) { Text("Close", color = Brand.Primary) } })
}

/** Language and display currency, saved on the account so the website uses the same choice. Country stays the registered one. */
@Composable
fun PrefsScreen(repo: Repo, onBack: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var picking by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    fun load() { error = ""; scope.launch { online { repo.session.fresh("GET", "/preferences") }.onSuccess { data = it }.onFailure { error = friendly(it) } } }
    fun save(field: String, value: String) {
        saving = true; notice = ""
        scope.launch {
            online { repo.session.fresh("POST", "/preferences", JSONObject().put(field, value)) }
                .onSuccess { r -> saving = false; notice = r.optString("message", "Saved."); Money.setDisplay(ctx, r.str("currency")); load() }
                .onFailure { e -> saving = false; notice = friendly(e) }
        }
    }
    LaunchedEffect(Unit) { load() }
    val d = data
    val langs = d?.optJSONArray("languages").objects().map { it.str("code") to it.str("name") }
    val curs = d?.optJSONArray("currencies").strings().map { it to it }
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Country, language & currency", "The same settings as your account on the website", onBack) }
            if (d == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (d != null) item {
                SolidPanel(Modifier.fillMaxWidth()) {
                    val row: @Composable (ImageVector, String, String, (() -> Unit)?) -> Unit = { icon, label, value, click ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).then(if (click != null) Modifier.clickable(enabled = !saving) { click() } else Modifier).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(icon, null, tint = Brand.Primary)
                            Column(Modifier.weight(1f)) { Text(label, fontSize = 12.sp, color = Brand.Muted); Text(value, fontWeight = FontWeight.SemiBold, color = Brand.Ink) }
                            if (click != null) Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted) else Icon(Icons.Outlined.Lock, null, Modifier.size(16.dp), tint = Brand.Muted)
                        }
                    }
                    row(Icons.Outlined.Public, "Country", d.str("country").ifEmpty { "Not set" }, null)
                    Text(d.str("note"), fontSize = 12.sp, color = Brand.Muted)
                    HorizontalDivider(color = Brand.Line)
                    row(Icons.Outlined.Translate, "Language", langs.firstOrNull { it.first == d.str("language") }?.second ?: "Automatic (from your country)") { picking = "language" }
                    row(Icons.Outlined.CurrencyExchange, "Display currency", d.str("currency").ifEmpty { "Each listing's own currency" }) { picking = "currency" }
                    if (saving) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Brand.Primary)
                    if (notice.isNotEmpty()) Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp)
                }
            }
            if (d != null) item {
                GlassPanel(Modifier.fillMaxWidth()) {
                    Text("How these work", fontWeight = FontWeight.Bold, color = Glass.Text)
                    Text("Language changes the website and the website pages opened in the app. The app's own screens are in English for now.", color = Glass.Text2, fontSize = 13.sp)
                    Text("With a display currency, prices show an approximate amount in that currency next to the real price, from the exchange rates the website stores. You always pay in the listing's own currency.", color = Glass.Text2, fontSize = 13.sp)
                }
            }
        }
    }
    if (d != null && picking == "language") PickDialog("Language", listOf("" to "Automatic (from your country)") + langs, d.str("language"), { picking = ""; save("language", it) }) { picking = "" }
    if (d != null && picking == "currency") PickDialog("Display currency", listOf("" to "Each listing's own currency") + curs, d.str("currency"), { picking = ""; save("currency", it) }) { picking = "" }
}

/** Display currency kept on the phone, with the website's stored exchange rates, for "≈" amounts beside real prices. */
object Money {
    private const val PREF = "ls_money"
    @Volatile private var rates: JSONObject? = null
    fun display(ctx: android.content.Context): String = ctx.getSharedPreferences(PREF, 0).getString("cur", "") ?: ""
    fun setDisplay(ctx: android.content.Context, cur: String) { ctx.getSharedPreferences(PREF, 0).edit().putString("cur", cur).apply() }
    /** Reads the account's choice and the stored rates; called when the app opens. */
    fun refresh(ctx: android.content.Context, session: Session) {
        runCatching { session.fresh("GET", "/preferences") }.onSuccess { setDisplay(ctx, it.str("currency")) }
        runCatching { session.fresh("GET", "/fx") }.onSuccess { rates = it.optJSONObject("rates") }
    }
    /** "≈ $1,234" for a price in another currency, or "" when there is no choice, no rate, or it is the same currency. */
    fun approx(ctx: android.content.Context, amount: Double, from: String): String {
        val to = display(ctx); val r = rates ?: return ""
        if (to.isEmpty() || to == from || amount <= 0 || !r.has(to) || !r.has(from)) return ""
        val a = r.optDouble(from, 0.0); val b = r.optDouble(to, 0.0)
        if (a <= 0 || b <= 0) return ""
        return "≈ " + money(amount / a * b, to)
    }
}

/** Rent Savings and rent loans. Contributions are paid on the payment provider's page and count only once the provider confirms them. */
@Composable
fun RentSavingsGlass(repo: Repo, onBack: () -> Unit, openWeb: (String, String) -> Unit) {
    StatusBar(darkBackground = false)
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    var paying by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableIntStateOf(0) }
    fun load() { error = ""; scope.launch { online { repo.session.fresh("GET", "/rent-finance") }.onSuccess { data = it }.onFailure { error = friendly(it) } } }
    LaunchedEffect(Unit) { load() }
    fun step(id: Int, what: String) {
        busy = id
        scope.launch {
            online { repo.session.fresh("POST", "/rent-finance/goals/$id/$what", JSONObject()) }
                .onSuccess { busy = 0; notice = it.optString("message"); load() }.onFailure { busy = 0; notice = friendly(it) }
        }
    }
    val d = data
    val goals = d?.optJSONArray("goals").objects()
    val loans = d?.optJSONArray("loans").objects()
    Box(Modifier.fillMaxSize().glassBackground()) {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { BackTitle("Rent Vault", "Save towards your rent, or apply for a Rent Loan", onBack) }
            if (notice.isNotEmpty()) item { SolidPanel(Modifier.fillMaxWidth(), 12.dp) { Text(notice, color = Brand.PrimaryDark, fontSize = 13.sp) } }
            if (d == null && error.isEmpty()) item { Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Glass.Mint) } }
            if (error.isNotEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text(error, color = Glass.Text); PrimaryButton("Try again", { load() }) } }
            if (d != null && d.optBoolean("savings_enabled")) {
                item { GlassSectionHead("Savings goals", "New goal", { creating = true }) }
                if (goals.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No savings goal yet", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Set a target for a home you rent through Landlordspaces and save a little at a time.", color = Glass.Text2, fontSize = 13.sp); PrimaryButton("Create a goal", { creating = true }) } }
                items(goals, key = { "g" + it.optInt("id") }) { g ->
                    val target = g.optDouble("target", 0.0); val saved = g.optDouble("saved", 0.0); val cur = g.str("currency")
                    val open = g.str("status") == "saving" || g.str("status") == "ready"
                    SolidPanel(Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(g.str("title"), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (g.str("property").isNotEmpty()) Text(g.str("property"), fontSize = 12.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusTag(if (g.optBoolean("paused") && open) "Paused" else g.str("status_text").ifEmpty { g.str("status") }, if (g.str("status") == "paid" || g.str("status") == "ready") "completed" else "pending")
                        }
                        Text(money2(saved, cur) + " of " + money2(target, cur), fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
                        LinearProgressIndicator({ if (target > 0) (saved / target).toFloat().coerceIn(0f, 1f) else 0f }, Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)), color = Brand.Primary, trackColor = Brand.MintSoft)
                        Text(listOfNotNull(
                            g.optDouble("per_amount", 0.0).takeIf { it > 0 }?.let { money2(it, cur) + " " + when (g.str("frequency")) { "daily" -> "a day"; "weekly" -> "a week"; else -> "a month" } },
                            g.str("due_date").takeIf { it.isNotEmpty() }?.let { "due $it" },
                        ).joinToString(" · "), fontSize = 12.5.sp, color = Brand.Muted)
                        if (open) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PrimaryButton("Add money", { paying = g }, Modifier.weight(1f), enabled = busy == 0)
                            OutlinedButton({ step(g.optInt("id"), if (g.optBoolean("paused")) "resume" else "pause") }, enabled = busy == 0, modifier = Modifier.height(48.dp)) {
                                if (busy == g.optInt("id")) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Brand.Primary) else Text(if (g.optBoolean("paused")) "Resume" else "Pause", color = Brand.Primary)
                            }
                        }
                        TextButton({ Nav621.open(RentGoalRoute(g.optInt("id"))) }) { Text("Withdraw, pay the landlord or see the statement", color = Brand.Primary, fontSize = 13.sp) } // v3.29.0: native
                    }
                }
            }
            if (d != null && d.optBoolean("loans_enabled")) {
                item { GlassSectionHead("Rent loans", "Apply", { Nav621.open(RentLoanApplyRoute) }) }
                if (loans.isEmpty()) item { GlassPanel(Modifier.fillMaxWidth()) { Text("No rent loan", fontWeight = FontWeight.Bold, color = Glass.Text); Text("Short of rent? Apply on the secure loan form; the decision and repayments show here.", color = Glass.Text2, fontSize = 13.sp); PrimaryButton("Apply for a rent loan", { openWeb("Rent loan", "app:rent-loan") }) } }
                items(loans, key = { "l" + it.optInt("id") }) { l ->
                    val cur = l.str("currency"); val inst = l.optJSONArray("installments").objects()
                    SolidPanel(Modifier.fillMaxWidth().clickable { Nav621.open(RentLoanRoute(l.optInt("id"))) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(money2(l.optDouble("amount", 0.0), cur) + " · " + l.optInt("term_months") + " months", fontWeight = FontWeight.Bold, color = Brand.Ink)
                                if (l.str("property").isNotEmpty()) Text(l.str("property"), fontSize = 12.5.sp, color = Brand.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            StatusTag(l.str("status_text"), l.str("status"))
                        }
                        val next = inst.firstOrNull { it.str("status") != "paid" }
                        if (next != null) Text("Next: " + money2(next.optDouble("amount", 0.0), cur) + (if (next.str("due").isNotEmpty()) " on " + next.str("due") else ""), fontSize = 12.5.sp, color = Brand.Muted)
                        if (inst.isNotEmpty()) Text("${inst.count { it.str("status") == "paid" }} of ${inst.size} repayments made", fontSize = 12.5.sp, color = Brand.Muted)
                    }
                }
            }
            if (d != null && !d.optBoolean("savings_enabled") && !d.optBoolean("loans_enabled")) item { GlassPanel(Modifier.fillMaxWidth()) { Text("Rent Savings and loans are not open in your area yet.", color = Glass.Text) } }
        }
    }
    if (creating) NewGoalDialog(repo, { msg -> creating = false; if (msg.isNotEmpty()) { notice = msg; load() } })
    paying?.let { g -> GoalDepositFlow(repo, g, { msg -> paying = null; if (msg.isNotEmpty()) notice = msg; load() }) }
}

@Composable
private fun NewGoalDialog(repo: Repo, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<JSONObject?>(null) }
    var error by remember { mutableStateOf("") }
    var home by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var due by remember { mutableStateOf("") }
    var freq by remember { mutableStateOf("monthly") }
    var saving by remember { mutableStateOf(false) }
    val key = remember { "g" + UUID.randomUUID().toString().replace("-", "") }
    LaunchedEffect(Unit) { online { repo.session.fresh("GET", "/rent-finance/homes") }.onSuccess { info = it; it.optJSONArray("homes").objects().firstOrNull()?.let { h -> home = h.str("key"); if (h.optDouble("rent", 0.0) > 0) target = Math.round(h.optDouble("rent")).toString() } }.onFailure { error = friendly(it) } }
    val homes = info?.optJSONArray("homes").objects()
    AlertDialog(onDismissRequest = { if (!saving) onClose("") }, title = { Text("New savings goal", fontWeight = FontWeight.Bold) }, text = {
        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val inf = info
            if (inf == null && error.isEmpty()) CircularProgressIndicator(color = Brand.Primary)
            if (inf != null && homes.isEmpty()) Text("A savings goal is for a home you rent through Landlordspaces. Once your tenancy is on Landlordspaces, it shows here.", color = Brand.Muted, fontSize = 13.sp)
            if (homes.isNotEmpty()) {
                Text("Home", fontSize = 12.sp, color = Brand.Muted)
                homes.forEach { h ->
                    Row(Modifier.fillMaxWidth().clickable { home = h.str("key") }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(home == h.str("key"), { home = h.str("key") }, colors = RadioButtonDefaults.colors(selectedColor = Brand.Primary))
                        Column { Text(h.str("title"), fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp); if (h.str("landlord").isNotEmpty()) Text(h.str("landlord"), fontSize = 12.sp, color = Brand.Muted) }
                    }
                }
                LsField(title, { title = it }, "Goal name (e.g. Next year's rent)")
                LsField(target, { v -> target = v.filter { it.isDigit() || it == '.' } }, "Target (" + inf?.str("currency") + ")", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if ((inf?.optDouble("min_goal", 0.0) ?: 0.0) > 0) Text("At least " + money2(inf!!.optDouble("min_goal"), inf.str("currency")), fontSize = 12.sp, color = Brand.Muted)
                LsField(due, { v -> due = v.filter { it.isDigit() || it == '-' }.take(10) }, "Rent due date (YYYY-MM-DD)", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("daily" to "Daily", "weekly" to "Weekly", "monthly" to "Monthly").forEach { (k, v) -> FilterChip(freq == k, { freq = k }, { Text(v) }) }
                }
            }
            if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
        }
    }, confirmButton = {
        TextButton({
            saving = true; error = ""
            scope.launch {
                online { repo.session.fresh("POST", "/rent-finance/goals", JSONObject().put("rental", home).put("title", title).put("target", target).put("due_date", due).put("frequency", freq).put("idempotency_key", key)) }
                    .onSuccess { saving = false; onClose(it.optString("message", "Goal created.")) }.onFailure { e -> saving = false; error = friendly(e) }
            }
        }, enabled = !saving && home.isNotEmpty() && (target.toDoubleOrNull() ?: 0.0) > 0 && due.length == 10) { Text(if (saving) "Saving…" else "Create goal", color = Brand.Primary, fontWeight = FontWeight.Bold) }
    }, dismissButton = { TextButton({ onClose("") }, enabled = !saving) { Text("Cancel", color = Brand.Muted) } })
}

@Composable
internal fun GoalDepositFlow(repo: Repo, g: JSONObject, onClose: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val cur = g.str("currency")
    var amount by remember { mutableStateOf(g.optDouble("per_amount", 0.0).takeIf { it > 0 }?.let { Math.round(it).toString() } ?: "") }
    var starting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var checkout by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var checking by remember { mutableStateOf(false) }
    val key = remember { "d" + UUID.randomUUID().toString().replace("-", "") }
    val value = amount.replace(",", "").toDoubleOrNull() ?: 0.0
    fun confirm(ref: String) {
        checking = true
        scope.launch {
            online { repo.session.fresh("GET", "/payments/" + ref) }
                .onSuccess { r -> checking = false; onClose(r.optString("message", "We are checking the payment.")) }
                .onFailure { checking = false; onClose("We could not reach the server to confirm the payment. Your goal updates when the provider confirms it.") }
        }
    }
    val c = checkout
    if (c == null) {
        AlertDialog(onDismissRequest = { if (!starting) onClose("") }, title = { Text("Add to " + g.str("title"), fontWeight = FontWeight.Bold) }, text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LsField(amount, { v -> amount = v.filter { it.isDigit() || it == '.' } }, "Amount ($cur)", keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Text("You pay on the payment provider's secure page. It counts towards your goal once the provider confirms it.", fontSize = 12.5.sp, color = Brand.Muted)
                if (error.isNotEmpty()) Text(error, color = Brand.Danger, fontSize = 13.sp)
            }
        }, confirmButton = {
            TextButton({
                starting = true; error = ""
                scope.launch {
                    online { repo.session.fresh("POST", "/rent-finance/goals/" + g.optInt("id") + "/deposit", JSONObject().put("amount", value).put("idempotency_key", key)) }
                        .onSuccess { r -> starting = false; checkout = Triple(r.str("checkout_url"), r.str("return_prefix"), r.str("reference")) }
                        .onFailure { e -> starting = false; error = friendly(e) }
                }
            }, enabled = value > 0 && !starting) { Text(if (starting) "One moment…" else "Continue to payment", color = Brand.Primary, fontWeight = FontWeight.Bold) }
        }, dismissButton = { TextButton({ onClose("") }, enabled = !starting) { Text("Cancel", color = Brand.Muted) } })
    } else {
        androidx.compose.ui.window.Dialog(onDismissRequest = { confirm(c.third) }, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
            Column(Modifier.fillMaxSize().background(Color.White)) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Lock, null, Modifier.padding(start = 8.dp).size(16.dp), tint = Brand.Success)
                    Text("Secure payment · " + money2(value, cur), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    TextButton({ confirm(c.third) }) { Text("Close", color = Brand.Primary, fontWeight = FontWeight.SemiBold) }
                }
                if (checking) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) { CircularProgressIndicator(color = Brand.Primary); Text("Confirming the payment…", color = Brand.Muted) }
                } else androidx.compose.ui.viewinterop.AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                    android.webkit.WebView(ctx).apply {
                        layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = object : android.webkit.WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: android.webkit.WebView, request: android.webkit.WebResourceRequest): Boolean {
                                val u = request.url.toString()
                                if (c.second.isNotEmpty() && u.startsWith(c.second)) { confirm(c.third); return true }
                                return false
                            }
                        }
                        loadUrl(c.first)
                    }
                })
            }
        }
    }
}

/** v3.26.0: the one labelled action of the Properties tab (List Property) and the Messages tab (New chat / request). */
@Composable
fun TabFab(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ExtendedFloatingActionButton(onClick = onClick, modifier = modifier.padding(end = 16.dp, bottom = 16.dp), containerColor = Brand.Primary, contentColor = Color.White, shape = CircleShape,
        icon = { Icon(icon, null) }, text = { Text(label, fontWeight = FontWeight.Bold) })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewChatSheet(onDismiss: () -> Unit, findAgent: () -> Unit, propertyRequest: () -> Unit, bookPro: () -> Unit) {
    val items = listOf(
        CreateItem(Icons.Outlined.PersonSearch, "Message an agent or landlord", "Find the person, then tap Message on their profile", findAgent),
        CreateItem(Icons.Outlined.ManageSearch, "Post a Property Request", "Tell owners and agents what you are looking for; they reply here", propertyRequest),
        CreateItem(Icons.Outlined.Handshake, "Book a Pro", "Inspectors, professionals and house finding, paid through escrow", bookPro),
    )
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("New chat or request", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = Brand.Ink, modifier = Modifier.padding(bottom = 6.dp))
            items.forEach { c ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onDismiss(); c.go() }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Brand.MintSoft), contentAlignment = Alignment.Center) { Icon(c.icon, null, tint = Brand.Primary) }
                    Column(Modifier.weight(1f)) { Text(c.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Brand.Ink); Text(c.sub, fontSize = 12.5.sp, color = Brand.Muted) }
                    Icon(Icons.Outlined.ChevronRight, null, tint = Brand.Muted)
                }
            }
        }
    }
}
