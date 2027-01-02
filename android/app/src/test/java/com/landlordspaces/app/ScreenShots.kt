package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Design check only (not shipped): renders the new screens on the build machine with the live public website data,
 *  signed out, at phone sizes. The pictures are uploaded with the build so the layout can be looked at before release. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenShots {
    @get:Rule val rule = createComposeRule()
    private fun settle(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { Thread.sleep(250); rule.mainClock.advanceTimeBy(250) } ; rule.waitForIdle() }
    private fun repo() = Repo(Session(ApplicationProvider.getApplicationContext()))

    // v3.30.12: the website homepage in the app, drawn from a saved copy of the development website's answer
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    private fun shotHome(name: String, guest: Boolean, empty: Boolean = false) {
        val r = repo(); r.session.cachePut("home649", if (!empty) res("home649.json") else org.json.JSONObject(res("home649.json")).put("latest", org.json.JSONArray()).put("featured", org.json.JSONArray()).put("ads", org.json.JSONObject()).toString())
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(MARKET_DESTS, "home", emptyMap()) {} }) { p -> androidx.compose.runtime.CompositionLocalProvider(LocalNavPad provides p.calculateBottomPadding()) { HomeFull(r, false, { _, _ -> }, {}, {}, if (guest) null else ({}), {}) } } } }
        settle(9000)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun home() = shotHome("home_phone", true)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h5600dp-hdpi") fun homeLong() = shotHome("home_long", false)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1900dp-xhdpi") fun homeEmpty() = shotHome("home_empty", true, true) // v3.30.32: Agent Max where there are no homes
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun homeSmall() = shotHome("home_small", false)
    // v3.30.15: welcome page, and My Workspace without the wallet card
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi") fun welcomeMember() { rule.setContent { LsTheme { WelcomeScreen({}, {}, still = true, member = true, name = "Elijah") } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/welcome_member.png") }
    private fun welcome(name: String) { rule.setContent { LsTheme { WelcomeScreen({}, {}, still = true) } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun welcomePage() = welcome("welcome")
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") fun welcomeSmall() = welcome("welcome_small")
    private fun work(name: String, big: Boolean) {
        val r = repo(); r.session.cachePut("wh:brief616", res("work652.json")); if (big) org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(WORK_DESTS, if (big) "profile" else "overview", mapOf("messages" to 3)) {} }) { p -> androidx.compose.runtime.CompositionLocalProvider(LocalNavPad provides p.calculateBottomPadding()) { WorkHome(r, false, null, Env.WORK, {}, {}, {}, {}, {}, {}, { _, _ -> }) } } } }
        settle(4000)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun workspace() = work("workspace", false)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun workspaceBigText() = work("workspace_big", true)
    // v3.30.14: the shared confirmation card (drawn without its window, over a page, so it can be captured)
    private fun glass(name: String, dark: Boolean, card: @androidx.compose.runtime.Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Box(Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) { repeat(6) { k -> Box(Modifier.weight(1f).fillMaxSize().then(Modifier.background(if (k % 2 == 0) Brand.Primary else Brand.MintSoft))) } }
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF020617).copy(alpha = if (dark) 0.65f else 0.35f)))
            androidx.compose.runtime.CompositionLocalProvider(LocalGc provides GcColors(dark, false)) { GlassStage(false, {}) { card() } }
        } } }
        settle(1500)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    // v3.30.18: Verification with an active badge, ready to buy, not ready, expired; and the two main sheets
    private fun badge(name: String, k: String, big: Boolean = false) {
        val r = repo(); r.session.cachePut("g:/verification", res("verify655_$k.json")); if (big) org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { VerificationScreen(r, {}, {}, {}) } }
        settle(3000)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2300dp-hdpi") fun badgeActive() = badge("badge_active", "a")
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1500dp-hdpi") fun badgeActiveBig() = badge("badge_active_big", "a", true)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2000dp-hdpi") fun badgeBuy() = badge("badge_buy", "r")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2000dp-hdpi") fun badgeNone() = badge("badge_none", "n")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1500dp-hdpi") fun badgeExpired() = badge("badge_expired", "e")
    private fun badgeSheet(name: String, dark: Boolean, body: @androidx.compose.runtime.Composable (org.json.JSONObject) -> Unit) = glass(name, dark) { androidx.compose.runtime.CompositionLocalProvider(LocalNoWindow provides true) { body(org.json.JSONObject(res("verify655_a.json")).getJSONObject("member")) } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-hdpi") fun badgeExtend() = badgeSheet("badge_extend", false) { ExtendSheet(repo(), it.getJSONObject("renew"), "", {}) {} }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-hdpi") fun badgeReceipts() = badgeSheet("badge_receipts", true) { ReceiptsSheet(repo(), it.optJSONArray("receipts").objects(), false) {} }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-hdpi") fun badgeDisplay() = badgeSheet("badge_display", false) { DisplaySheet(repo(), it.optJSONArray("display").objects()) {} }
    // v3.30.16: campaign windows, a sponsored card and the assistant opened from a property
    private fun camp(kind: String, title: String, body: String, cta: String, image: String = "") = org.json.JSONObject().put("kind", kind).put("title", title).put("body", body).put("cta", cta).put("url", if (cta.isEmpty()) "" else "/services").put("image", image)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h800dp-xhdpi") fun campDaily() = glass("camp_daily", true) { CampaignCard(camp("daily", "Rent receipts are now automatic", "Every confirmed rent payment makes its own receipt.\nYou will find it in your wallet.", "Open my wallet"), false, false, "", {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h800dp-xhdpi") fun campForce() = glass("camp_force", false) { CampaignCard(camp("force", "Update your bank details by Friday", "Check your bank account so your withdrawals are not delayed.", "Check my bank details"), false, false, "", {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h800dp-xhdpi") fun campHero() = glass("camp_hero", false) { CampaignCard(camp("hero", "Find a home near your work", "Search by travel time on the new map.", "Open the map", "https://example.invalid/a.jpg"), false, false, "", {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h800dp-xhdpi") fun askAbout() {
        val r = repo(); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { androidx.compose.foundation.layout.Column { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { AiScreen(r, {}, { _, _ -> }, {}, AskAiRoute("property", "1", "3 bedroom flat, Lekki Phase 1")) }
            AdCard(org.json.JSONObject().put("title", "Moving house this month?").put("body", "Verified movers in your city.").put("cta", "Book a mover").put("advertiser", "Swift Movers").put("image", ""), androidx.compose.ui.Modifier, {}) {} } } }
        settle(1500); rule.onRoot().captureRoboImage("build/shots/ask_about.png")
    }
    /** v3.30.34: one of Max's detailed answers, on a small phone. */
    @Test @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun maxAnswer() {
        rule.setContent { LsTheme { androidx.compose.material3.Surface(color = androidx.compose.ui.graphics.Color.White) { MaxAnswer("Withdrawals go to a bank account in your own name.\n\n| Smallest | \u20A61,000 |\n| Automatic up to | \u20A6500,000 a day, usually within minutes |\n\n## Step by step\n1. Set your 4-digit wallet PIN in Wallet, under Security, if you have not.\n2. Add your bank account. We confirm the name with the bank.\n3. Tap Withdraw, enter the **amount** and your PIN.\n\n## Good to know\n- Every movement has a reference and a receipt.\n\n> Never tell anyone your PIN, not even our staff.", "Wallet and payments") } } }
        settle(1000); rule.onRoot().captureRoboImage("build/shots/max_answer.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h700dp-xhdpi") fun glassCode() = glass("glass_code", false) { GlassCodePreview(false, "Confirm it is you", "Enter the 6-digit code from your authenticator app to continue.", "Continue", "", "You will be asked again after a period of inactivity.") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h700dp-xhdpi") fun glassPin() = glass("glass_pin", true) { GlassCodePreview(true, "Release the payment?", "\u20A6150,000 goes to Ada Homes. This cannot be undone.", "Release payment", "Wrong PIN. 4 tries left.", "") }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h560dp-xhdpi") fun glassDelete() = glass("glass_delete", false) { GlassCard(androidx.compose.material.icons.Icons.Outlined.DeleteOutline, "Delete this catalogue?", "The link stops working for anyone you sent it to. Your listings are not affected.", "Delete", {}, {}, danger = true, cancel = "Keep") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2000dp-xhdpi")
    fun myProperties() {
        val r = repo(); val c = ApplicationProvider.getApplicationContext<android.content.Context>(); val j = org.json.JSONObject(res("closed649.json"))
        c.getSharedPreferences("ls_studio", 0).edit().putString("items649:live", j.optJSONArray("items").toString()).putString("counts649", "{\"live\":9,\"closed\":1,\"paused\":0,\"draft\":0,\"views\":15526}").commit()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { ListScreen(r.session, r, { _, _ -> }, {}) } }
        settle(6000)
        rule.onRoot().captureRoboImage("build/shots/my_properties.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
    fun showroomCover() {
        val r = repo(); r.session.cachePut("g:/showroom/999999999", res("showroom650.json"))
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { ShowroomScreen(r, 999999999, {}, {}, {}) {} } }
        settle(7000)
        rule.onRoot().captureRoboImage("build/shots/showroom_cover.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h5200dp-hdpi")
    fun showroomLong() {
        val r = repo(); r.session.cachePut("g:/showroom/999999999", res("showroom650.json"))
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Box(Modifier.fillMaxSize()) { ShowroomScreen(r, 999999999, {}, {}, {}) {} } } }
        settle(9000)
        rule.onRoot().captureRoboImage("build/shots/showroom_long.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1100dp-xhdpi")
    fun propertyBonus() {
        val r = repo(); r.session.cachePut("g:/property-bonus", res("bonus650.json"))
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { androidx.compose.foundation.layout.Column { PropertyBonusScreen(r, {}, {}, {}, {}, {}) } } }
        settle(4000)
        rule.onRoot().captureRoboImage("build/shots/property_bonus.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h260dp-xhdpi")
    fun places() {
        val l = org.json.JSONArray("[{\"main\":\"12 Rumuekini Road\",\"secondary\":\"Port Harcourt, Rivers\",\"source\":\"yours\"},{\"main\":\"Rumuekini\",\"secondary\":\"Port Harcourt, Rivers, Nigeria\",\"source\":\"map\"}]").objects()
        rule.setContent { LsTheme { androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column { l.forEach { PlaceRow(it) {} } } } } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/places.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h400dp-xhdpi")
    fun relist() {
        rule.setContent { LsTheme { Box(Modifier.padding(androidx.compose.ui.unit.Dp(16f))) { RelistPrompt(org.json.JSONObject().put("title", "3 bedroom flat in Lekki").put("status_label", "Rented").put("date", "10 May 2026"), {}, {}) } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/relist.png")
    }

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun search() {
        val r = repo()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { SearchGlass(r, false, null, "", "", "", {}) } }
        settle(10000)
        rule.onRoot().captureRoboImage("build/shots/search.png")
    }

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun onboarding() {
        rule.setContent { LsTheme { Onboarding {} } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/onboarding.png")
    }

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun wallet() {
        val r = repo()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { DarkWallet(r, { _, _ -> }, {}, {}, {}, {}, {}) } }
        settle(6000)
        rule.onRoot().captureRoboImage("build/shots/wallet_signed_out.png")
    }

    // ---- v3.18.0 catalogue samples (design check only): real published listings from landlordspaces.com, arranged the
    // way the catalogue API returns them, put in the phone's saved copy so the screens draw them while signed out.
    private fun sample(accent: String, layout: String, title: String, client: String, take: Int): Pair<org.json.JSONObject, Int> {
        val all = Api.request("GET", "/listings?per=30&market=rent&country=Nigeria", null).optJSONArray("listings").objects() + Api.request("GET", "/listings?per=30&market=sell&country=Nigeria", null).optJSONArray("listings").objects()
        val withPic = all.filter { it.str("cover").isNotEmpty() }
        val owner = withPic.groupBy { it.optJSONObject("owner")?.optInt("id") ?: 0 }.maxByOrNull { it.value.size }!!
        val mine = owner.value.take(take)
        val out = org.json.JSONArray()
        mine.forEach { l ->
            val d = try { Api.request("GET", "/listings/" + l.optInt("id"), null) } catch (e: Exception) { org.json.JSONObject() }
            val det = d.optJSONObject("listing") ?: d
            val imgs = det.optJSONArray("images") ?: det.optJSONArray("photos") ?: org.json.JSONArray().put(l.str("cover"))
            val facts = org.json.JSONArray()
            if (l.optInt("bedrooms") > 0) facts.put("${l.optInt("bedrooms")} beds"); if (l.optInt("bathrooms") > 0) facts.put("${l.optInt("bathrooms")} baths")
            if (l.optDouble("size", 0.0) > 0) facts.put("${l.optDouble("size").toLong()} ${l.str("size_unit")}")
            val per = when (l.str("period").lowercase()) { "year", "yearly", "annum" -> "per year"; "month", "monthly" -> "per month"; "night" -> "per night"; else -> "" }
            out.put(org.json.JSONObject().put("id", l.optInt("id")).put("slug", l.str("slug")).put("title", l.str("title")).put("market", l.str("market")).put("cover", l.str("cover"))
                .put("price_text", if (l.optDouble("price", 0.0) > 0) money(l.optDouble("price"), l.str("currency")) else "Price on request").put("period_text", if (l.str("market") == "rent") per else "")
                .put("market_text", if (l.str("market") == "rent") "For rent" else "For sale").put("type_text", l.str("type").replaceFirstChar { it.uppercase() }).put("place", l.str("area"))
                .put("facts", facts).put("excerpt", det.str("description").replace(Regex("\\s+"), " ").take(300)).put("gallery", imgs).put("negotiable", l.optBoolean("negotiable")).put("verified", l.optBoolean("verified")))
        }
        val o = mine.first().optJSONObject("owner") ?: org.json.JSONObject()
        val agent = org.json.JSONObject().put("name", o.str("name")).put("avatar", o.str("avatar")).put("verified", o.optBoolean("verified")).put("type", "Real Estate Agent").put("city", mine.first().str("area"))
        val c = org.json.JSONObject().put("id", 1).put("title", title).put("client", client).put("intro", "As we discussed, here are the homes that fit your budget and preferred areas. Tap any property for full details, or message me to book viewings this week.")
            .put("layout", layout).put("accent", accent).put("show_prices", true).put("count", out.length()).put("gone", 0).put("views", 7).put("pdfs", 2).put("last_viewed_at", "2026-12-16 18:40:00")
            .put("url", "https://landlordspaces.com/catalogue/sample").put("covers", org.json.JSONArray(mine.take(4).map { it.str("cover") })).put("agent", agent).put("listings", out)
        return c to (owner.key)
    }
    private fun shootCatalogue(name: String, accent: String, layout: String, title: String, client: String) {
        val r = repo(); val (c, _) = sample(accent, layout, title, client, 6)
        r.session.cachePut("g:/catalogues/1", org.json.JSONObject().put("ok", true).put("catalogue", c).toString())
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { CatalogueScreen(r, 1, {}, {}, {}) } }
        settle(9000)
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h3600dp-xxhdpi")
    fun catalogueMagazine() = shootCatalogue("catalogue_magazine", "teal", "magazine", "Lekki homes for Mrs Okafor", "Mrs Adaeze Okafor")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2400dp-xxhdpi")
    fun catalogueGallery() = shootCatalogue("catalogue_gallery", "navy", "grid", "Family homes, Lagos", "The Bello family")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2000dp-xxhdpi")
    fun catalogueList() = shootCatalogue("catalogue_list", "gold", "list", "Shortlist for Mr Danjuma", "Mr Ibrahim Danjuma")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun catalogueFirstScreen() = shootCatalogue("catalogue_phone", "teal", "magazine", "Lekki homes for Mrs Okafor", "Mrs Adaeze Okafor")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1600dp-xxhdpi")
    fun catalogueList2() {
        val r = repo(); val (c, _) = sample("teal", "magazine", "Lekki homes for Mrs Okafor", "Mrs Adaeze Okafor", 6)
        val c2 = org.json.JSONObject(c.toString()).put("id", 2).put("title", "Family homes, Lagos").put("client", "The Bello family").put("accent", "navy").put("views", 3).put("count", 4)
        val c3 = org.json.JSONObject(c.toString()).put("id", 3).put("title", "Shortlist for Mr Danjuma").put("client", "Mr Ibrahim Danjuma").put("accent", "gold").put("views", 0).put("count", 3)
        r.session.cachePut("g:/catalogues", org.json.JSONObject().put("ok", true).put("catalogues", org.json.JSONArray().put(c).put(c2).put(c3)).toString())
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { CataloguesScreen(r, {}, {}, {}, {}) } }
        settle(9000)
        rule.onRoot().captureRoboImage("build/shots/catalogue_my_list.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2600dp-xxhdpi")
    fun showroom() {
        val r = repo(); val (c, owner) = sample("teal", "magazine", "x", "", 10)
        val ls = c.optJSONArray("listings").objects()
        val secs = org.json.JSONArray()
        listOf("rent" to "For rent", "sell" to "For sale").forEach { (m, t) -> val x = ls.filter { it.str("market") == m }; if (x.isNotEmpty()) secs.put(org.json.JSONObject().put("key", m).put("title", t).put("count", x.size).put("listings", org.json.JSONArray(x))) }
        val j = org.json.JSONObject().put("ok", true).put("agent", c.optJSONObject("agent")).put("self", false).put("stats", org.json.JSONObject().put("active", ls.size).put("closed", 0).put("cities", ls.map { it.str("place") }.toSet().size))
            .put("spotlight", ls.first()).put("sections", secs).put("closed", org.json.JSONArray()).put("web", "")
        r.session.cachePut("g:/showroom/$owner", j.toString())
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { ShowroomScreen(r, owner, {}, {}, {}) {} } }
        settle(9000)
        rule.onRoot().captureRoboImage("build/shots/showroom.png")
    }

    // ---- v3.19.0 onboarding: each screen, a small phone and large text
    private fun onb(name: String, page: Int) { rule.setContent { LsTheme { Onboarding(page) {} } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi") fun onb1() = onb("onb_1", 0)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi") fun onb2() = onb("onb_2", 1)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi") fun onb3() = onb("onb_3", 2)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi") fun onbSmall() = onb("onb_small", 1)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi") fun onbBigText() { org.robolectric.RuntimeEnvironment.setFontScale(1.3f); onb("onb_bigtext", 1) }

    // ---- v3.30.19: signing out keeps the public homepage, and "no internet" is said only when the phone has none
    @Test @Config(sdk = [34]) fun signOutKeepsHome() {
        val se = Session(ApplicationProvider.getApplicationContext())
        val h = org.json.JSONObject(res("home649.json")).put("signed_in", true); h.getJSONArray("latest").optJSONObject(0)?.put("saved", true)
        se.cachePut("home649", h.toString()); se.cachePut("g:/me", "{\"name\":\"Ada\"}"); se.offline = true
        se.clear()
        val left = org.json.JSONObject(se.cacheGet("home649")!!)
        check(!left.toString().contains("\"saved\":true")) { "saved marks stayed" }; check(!left.getBoolean("signed_in")); check(left.getJSONArray("latest").length() == h.getJSONArray("latest").length())
        check(se.cacheGet("g:/me") == null) { "personal data stayed" }; check(!se.offline)
    }
    @Test @Config(sdk = [34]) fun honestReasons() {
        val lost = java.io.IOException("unexpected end of stream"); val slow = java.net.SocketTimeoutException()
        check(Net.why(lost, false).startsWith("No connection")); check(!Net.why(lost, true).contains("internet")); check(Net.why(slow, true).contains("too long")); check(!Net.why(IllegalStateException(), true).contains("onnection"))
        check(Net.again("GET", lost, 0, true)); check(!Net.again("GET", lost, 1, true)); check(!Net.again("POST", lost, 0, true)); check(!Net.again("GET", lost, 0, false)); check(!Net.again("GET", slow, 0, true))
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun homeOfflineBar() {
        val r = repo(); r.session.cachePut("home649", res("home649.json")); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { androidx.compose.foundation.layout.Column { OfflineBanner(); HomeFull(r, false, { _, _ -> }, {}, {}, null, {}) } } }
        settle(4000); rule.onRoot().captureRoboImage("build/shots/home_offline.png")
    }

    // ---- v3.30.20: the Online switch ends only when it is switched off, and every part of the app shares one set of sign-in keys
    @Test @Config(sdk = [34]) fun oneSetOfKeys() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); val a = Session(c); val b = Session(c)
        try { a.access = "one"; check(b.access == "one"); b.access = "two"; b.refresh = "r2"; check(a.access == "two" && a.refresh == "r2") } finally { a.clear() }
        check(!b.signedIn())
    }
    @Test @Config(sdk = [34]) fun staysOnline() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        fun later() = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(20))
        later(); ProOnline.goOnline(c); check(ProOnline.isOn(c) && !ProOnline.told(c)); later(); ProOnline.follow(c, false); check(ProOnline.isOn(c)) { "went off before the website knew" }
        ProOnline.setTold(c); ProOnline.follow(c, true); check(ProOnline.isOn(c)); ProOnline.follow(c, false); check(!ProOnline.isOn(c)) { "did not follow the other device" }
        ProOnline.follow(c, true); check(!ProOnline.isOn(c)) { "an old answer undid the last change" }; later(); ProOnline.follow(c, true); check(ProOnline.isOn(c) && ProOnline.told(c)); ProOnline.offHere(c); check(!ProOnline.isOn(c))
    }

    // v3.30.21: units, fees and totals. The expected sums come from the website's own answer (units659.json, form659.json).
    private fun demo9(): Struct9 { val u = org.json.JSONObject(res("form659.json")); return Struct9().also { it.load(u.optJSONArray("units"), u.optJSONObject("facts")) } }
    @Test @Config(sdk = [34]) fun unitSums() {
        val s = Struct9(); val f = org.json.JSONObject("{\"fees\":{\"agent\":{\"t\":\"pct\",\"v\":10},\"legal\":{\"t\":\"pct\",\"v\":10},\"caution\":{\"t\":\"amt\",\"v\":100000,\"refundable\":true},\"service\":{\"t\":\"amt\",\"v\":60000,\"note\":\"Security\"},\"inspection\":{\"t\":\"none\"},\"renewal\":{\"same\":true},\"other\":[{\"label\":\"development\",\"t\":\"amt\",\"v\":25000}]}}")
        s.load(org.json.JSONArray("[{\"kind\":\"self_contain\",\"price\":350000,\"period\":\"year\",\"total\":4,\"open\":2}]"), f)
        val site = org.json.JSONObject(res("units659.json")).getJSONArray("units").getJSONObject(0).getJSONObject("totals"); val c = s.cost(s.units[0], "rent")!!
        check(c.move == site.getDouble("move_in")) { "move-in ${c.move}" }; check(c.renew == site.getDouble("renewal")) { "renewal ${c.renew}" }
        val m = s.missing("rent", "House", emptyMap(), 0, 4).map { it.key }; check(m.containsAll(listOf("condition", "bathrooms", "floor", "avail", "city", "pin", "photos", "power"))) { m.toString() }; check("agent" !in m && "renewal" !in m && "confirm" !in m)
        s.fees.other.add(Fee9("amt", 5000.0).also { it.label = "other"; it.name = "Drink money" }); check(s.missing("rent", "House", emptyMap(), 4).any { it.key == "reason" }) { "slang accepted" }
        val j = s.put(org.json.JSONObject()); val b = Struct9().also { it.load(org.json.JSONArray(j.getString("units_json")), org.json.JSONObject(j.getString("facts_json"))) }; check(b.cost(b.units[0], "rent")!!.move == c.move + 5000) { "round trip" }
        val full = demo9(); check(full.missing(if (org.json.JSONObject(res("form659.json")).getJSONObject("fields").getString("market") == "sell") "sell" else "rent", "House", mapOf("state" to true, "city" to true, "neighbourhood" to true, "landmarks" to true, "pin" to true, "confirm" to true), 4).isEmpty()) { "a published property should have nothing missing: " + full.missing("rent", "House", emptyMap(), 4).map { it.key } }
    }
    private fun scroll9(name: String, body: @androidx.compose.runtime.Composable () -> Unit) { rule.setContent { LsTheme { androidx.compose.material3.Surface { androidx.compose.foundation.layout.Column(Modifier.padding(androidx.compose.ui.unit.Dp(16f)), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.ui.unit.Dp(12f))) { body() } } } }; rule.waitForIdle(); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h2600dp-xhdpi") fun unitsForm() { val s = demo9(); s.open = 0; scroll9("units_form") { UnitsStep9(s, "rent", "House", "NGN", emptyList()) } }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi") fun unitsEmpty() = scroll9("units_empty") { UnitsStep9(Struct9(), "rent", "House", "NGN", emptyList()) }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1300dp-xhdpi") fun unitsPage() { val r = repo(); scroll9("units_page") { UnitSwitcher9(r, 1, org.json.JSONObject(res("units659.json")), "NGN", false, {}) {} } }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi") fun unitsAccess() { val s = Struct9(); scroll9("units_access") { Missing9(s.missing("rent", "House", emptyMap(), 1)) {}; AccessStep9(s, "House", emptySet()) } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun listForm() {
        val r = repo(); val c = ApplicationProvider.getApplicationContext<android.content.Context>(); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { ListingEditor(r.session, org.json.JSONObject("{\"types\":[\"House\",\"Apartment\",\"Flat\",\"Room\",\"Land\",\"Shop\"],\"structured\":true,\"min_photos\":4}"), null, c, {}, "rent") } }; settle(2500); rule.onRoot().captureRoboImage("build/shots/list_form.png")
    }

    // v3.30.22: videos first, then photos; cards know their pictures and place
    private val card660 = "{\"id\":7,\"title\":\"2 bedroom flat\",\"market\":\"rent\",\"price\":2000000,\"cover\":\"/uploads/a.webp\",\"pics\":[\"/uploads/b.webp\",\"/uploads/c.webp\"],\"video\":\"/uploads/v.mp4\",\"lat\":4.84,\"lng\":7.03,\"photos_list\":[\"/uploads/a.webp\",\"/uploads/b.webp\"],\"videos\":[{\"url\":\"/uploads/v.mp4\",\"poster\":\"\"}]}"
    @Test @Config(sdk = [34]) fun movingMedia() {
        val x = Detail.from(org.json.JSONObject().put("listing", org.json.JSONObject(card660))); val s = shotsOf(x)
        check(s.map { it.video } == listOf(true, false, false)) { "order" }; check(s[0].url == SITE + "/uploads/v.mp4" && s[0].poster == SITE + "/uploads/a.webp"); check(x.base.pics.size == 2 && x.base.lat == 4.84 && x.base.lng == 7.03)
        check(nextIndex(2, 3) == 0 && nextIndex(0, 3) == 1 && nextIndex(0, 0) == 0); val old = Listing.from(org.json.JSONObject("{\"id\":1}")); check(old.pics.isEmpty() && old.video.isEmpty())
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h320dp-xhdpi") fun galleryMoves() {
        val shots = listOf(Shot660("", true), Shot660("", false), Shot660("", false)); var page = -1; rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { val p = androidx.compose.foundation.pager.rememberPagerState { shots.size }; page = p.currentPage; androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { MovingGallery(shots, p, "Flat") {} } } } }
        settle(1000); rule.onRoot().captureRoboImage("build/shots/gallery_moves.png")
    }
    @Test @Config(sdk = [34]) fun photosSlide() {
        val shots = List(3) { Shot660("", false) }; var page = -1; rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { val p = androidx.compose.foundation.pager.rememberPagerState { shots.size }; page = p.settledPage; androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) { MovingGallery(shots, p, "Flat") {} } } }
        settle(1500); check(page == 0) { "moved too early" }; settle(6000); check(page == 1) { "photos did not slide: $page" }
    }

    // v3.30.23: Floor Plan Studio, drawn from the development website's answers
    private fun plan661(name: String, body: @androidx.compose.runtime.Composable (Repo) -> Unit) { val r = repo(); rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { body(r) } }; settle(2500); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    private fun plans(edit: (org.json.JSONObject) -> Unit = {}) = org.json.JSONObject(res("plans661.json")).also(edit)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1900dp-xhdpi") fun planStudioReady() = plan661("plan_ready") { PlanStudioScreen(it, {}, {}, plans { p -> p.put("designs", org.json.JSONArray()) }) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1500dp-xhdpi") fun planStudioMine() = plan661("plan_mine") { PlanStudioScreen(it, {}, {}, plans()) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2400dp-xhdpi") fun planOne() = plan661("plan_one") { r -> val p = org.json.JSONObject(res("plan661.json")); PlanScreen(r, PlanRoute("d", p.getInt("id")), {}, { _, _ -> }, p) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun planPresent() = plan661("plan_present") { r -> val p = org.json.JSONObject(res("plan661.json")); PlanShowScreen(r, PlanShowRoute("d", p.getInt("id")), {}, p) }

    // The full home page ends with the document check, for visitors and members alike.
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun homeEnd() {
        val r = repo(); r.session.cachePut("home649", res("home649.json")); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { androidx.compose.runtime.CompositionLocalProvider(LocalNavPad provides androidx.compose.ui.unit.Dp(90f)) { HomeFull(r, false, { _, _ -> }, {}, {}, null, {}) } } }; settle(6000)
        val list = rule.onAllNodes(androidx.compose.ui.test.hasScrollToNodeAction())[0].fetchSemanticsNode(); val go = list.config[androidx.compose.ui.semantics.SemanticsActions.ScrollToIndex].action!!
        for (i in 0 until 60) { val ok = runCatching { rule.runOnUiThread { go(i) } }.isSuccess; settle(120); if (!ok) break }
        settle(1500); rule.onRoot().captureRoboImage("build/shots/home_end.png"); check(rule.onAllNodes(androidx.compose.ui.test.hasText("Verify a document")).fetchSemanticsNodes().isNotEmpty()) { "the document check is not at the end of the page" }
    }
    // v3.30.24: the document check, with the development website's own answers
    @Test @Config(sdk = [34]) fun docLinks() {
        check(docRoute("/verify") == DocCheckRoute("") && docRoute("$SITE/verify/agreement/TA-2026-00001")!!.text == "$SITE/verify/agreement/TA-2026-00001" && docRoute("/verify/txn/LST-1?c=AB")!!.text == "$SITE/verify/txn/LST-1?c=AB" && docRoute("/verify?q=TA-1")!!.text.endsWith("?q=TA-1"))
        check(listOf("/verify-email", "/verify-email/abc", "/account/verify-profile", "/account/listings/3/verify", "/property/verify", "/verify/unknown/x").all { docRoute(it) == null }); check(native603("$SITE/verify-certificate/LS-LV-26-ABCD2345") is DocCheckRoute); check(Guest.may(DocCheckRoute()))
    }
    @Test @Config(sdk = [34]) @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE) fun docQr() {
        fun qr(t: String, px: Int): android.graphics.Bitmap { val m = com.google.zxing.qrcode.QRCodeWriter().encode(t, com.google.zxing.BarcodeFormat.QR_CODE, px, px); val b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888); for (x in 0 until px) for (y in 0 until px) b.setPixel(x, y, if (m[x, y]) -0x1000000 else -1); return b }
        val t = "$SITE/verify/statement/LS-ST-202612-ABCDEF?c=196BEE8977"; check(findQr(qr(t, 400)) == t) { "plain code" }
        val page = android.graphics.Bitmap.createBitmap(1240, 1754, android.graphics.Bitmap.Config.ARGB_8888); page.eraseColor(-1); android.graphics.Canvas(page).drawBitmap(qr(t, 200), 90f, 1480f, null); check(findQr(page) == t) { "code in the corner of a page" }
        val none = android.graphics.Bitmap.createBitmap(600, 600, android.graphics.Bitmap.Config.ARGB_8888); none.eraseColor(-1); check(findQr(none) == "")
    }
    private fun doc663(name: String, k: String) = plan661(name) { r -> DocCheckScreen(r, DocCheckRoute(), {}, if (k.isEmpty()) null else org.json.JSONObject(res("doc663.json")).getJSONObject(k)) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1250dp-xhdpi") fun docStart() = doc663("doc_start", "")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1250dp-xhdpi") fun docGood() = doc663("doc_good", "good")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1000dp-xhdpi") fun docFalse() = doc663("doc_false", "false")
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1000dp-xhdpi") fun docAsk() = doc663("doc_ask", "ask")

    // v3.30.25: the exact-location detector
    private val spot = Spot(4.815556, 7.049812, 3.8f, 18.0, 0, true)
    @Test @Config(sdk = [34]) fun spotMath() {
        check(SpotMath.plus(spot.copy(lat = 47.365590, lng = 8.524997)) == "8FVC9G8F+6X") { SpotMath.plus(spot.copy(lat = 47.365590, lng = 8.524997)) }
        check(SpotMath.dms(spot.copy(lat = 51.5007, lng = -0.1246)) == "51°30′02.52″N  0°07′28.56″W") { SpotMath.dms(spot.copy(lat = 51.5007, lng = -0.1246)) }
        check(SpotMath.pair(spot) == "4.815556, 7.049812" && SpotMath.acc(3.84f) == "±3.8 m" && SpotMath.acc(41.6f) == "±42 m")
        val a = spot.copy(acc = 5f, at = 1000)
        check(SpotMath.better(null, a) && SpotMath.better(a, a.copy(acc = 4f)) && !SpotMath.better(a, a.copy(acc = 40f, at = 3000))) { "a rough reading must not replace a sharp one" }
        check(SpotMath.better(a, a.copy(acc = 6f, at = 2000)) && SpotMath.better(a, a.copy(acc = 40f, at = 30_000)) && SpotMath.better(a, a.copy(lat = a.lat + 0.001, acc = 30f, at = 2000))) { "a moving phone must be followed" }
        check(Math.abs(SpotMath.metres(a, a.copy(lat = a.lat + 0.001)) - 111.2) < 0.5); check(Guest.may(SpotRoute))
        SpotFinder.spot.value = null; SpotFinder.feed(a.copy(acc = 60f)); check(SpotFinder.state.value == "searching"); SpotFinder.feed(a); check(SpotFinder.state.value == "locked" && SpotFinder.spot.value == a); SpotFinder.spot.value = null; SpotFinder.state.value = "idle"
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); SpotKeep.hold(c, spot, "Gate"); check(SpotKeep.held(c)!!.getString("name") == "Gate" && Math.abs(SpotKeep.held(c)!!.getDouble("lat") - spot.lat) < 1e-9); SpotKeep.drop(c); check(SpotKeep.held(c) == null)
    }
    private fun spotShot(name: String, ui: @androidx.compose.runtime.Composable () -> Unit) { rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { ui() } }; settle(1200); rule.onRoot().captureRoboImage("build/shots/$name.png") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1250dp-xhdpi") fun spotScreen() = spotShot("spot_screen") { SpotScreen(repo().session, false, {}, {}, spot, org.json.JSONArray("[{\"name\":\"Plot 12 gate\",\"lat\":4.8156,\"lng\":7.0498}]")) }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun spotSmall() = spotShot("spot_small") { SpotScreen(repo().session, true, {}, {}, spot) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun spotCard() = spotShot("spot_card") { SpotQuick({}, spot) {} }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun spotOffer() = spotShot("spot_offer") { Box(Modifier.fillMaxSize().background(Brand.Bg)) { SpotOffer(true, {}, {}) } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun spotAsk() = spotShot("spot_ask") { SpotScreen(repo().session, true, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun spotBeacon() = spotShot("spot_beacon") { Scaffold(bottomBar = { GlassNavBar(MARKET_DESTS, "home", emptyMap()) {} }) { p -> Box(Modifier.fillMaxSize().background(Brand.Bg)) { SpotBeacon(Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(bottom = p.calculateBottomPadding()), true) {} } } }

    // v3.30.35: publishing from 1 to 100
    private fun board(name: String, b: Board673) = spotShot(name) { PublishBoard(b, {}, {}, {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun publishGoing() = board("publish_going", Board673(47, 1, "Publishing your property", "Uploading 5.2 MB of 11.4 MB", "3 of 7", true, ""))
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun publishLive() = board("publish_live", Board673(100, 4, "Your property is live", "It is on Landlordspaces now, and people can find it. A confirmation email is on its way.", "7 of 7", true, "live"))
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun publishFix() = board("publish_fix", Board673(96, 3, "Not published yet", "Your property is saved as a draft. Confirm the map pin.", "7 of 7", true, "fix"))
    @Test @Config(sdk = [34]) fun publishMath() {
        val dir = java.io.File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "m673").apply { mkdirs() }
        val f = (1..4).map { java.io.File(dir, "gal_$it.jpg").apply { writeBytes(ByteArray(1000)) }.path }
        val d = Draft("t", org.json.JSONObject(), f.toMutableList(), "queued", 0, 0, "", 0L); check(Up673.percent(d) == 1)
        d.state = "sending"; check(Up673.percent(d) == 4); d.serverId = 9; check(Up673.percent(d) == 6)
        d.fields.put("_sent", org.json.JSONArray(listOf(f[2]))); check(Up673.percent(d) == 27) { Up673.percent(d) }; Up673.flying[f[0]] = 1000; check(Up673.percent(d) in 45..47) { Up673.percent(d) }; Up673.flying.clear()
        d.fields.put("_sent", org.json.JSONArray(f)); check(Up673.percent(d) == 90); d.note = "Publishing"; check(Up673.percent(d) == 96); check(boardOf(d, true, true).stage == 3)
        d.state = "sent"; d.fields.put("_pub", "published"); check(boardOf(d, true, true).end == "live"); d.fields.put("_pub", "no"); check(boardOf(d, true, true).end == "fix"); check(boardOf(d, false, true).end == "ok"); d.fields.put("_pub", "nin"); check(boardOf(d, true, true).end == "nin"); d.state = "failed"; check(boardOf(d, true, true).title == "Verify your NIN to list more")
    }

    // v3.30.36: Nearby infrastructure, the same circle and tap-to-open categories as the website (sample places, for this test only)
    private fun near(exact: Boolean): org.json.JSONObject {
        val kinds = listOf(listOf("school", "Schools", "#0f766e", "5"), listOf("health", "Hospitals and clinics", "#d97706", "3"), listOf("shop", "Shops and markets", "#f59e0b", "2"), listOf("bank", "Banks and ATMs", "#14b8a6", "2"), listOf("transit", "Transport", "#0b5953", "1"), listOf("worship", "Places of worship", "#0d9488", "3"), listOf("safety", "Police and fire", "#115e59", "1"), listOf("food", "Restaurants and cafes", "#b45309", "0"))
        var z = 0; val gs = org.json.JSONArray()
        kinds.forEach { k -> val it = org.json.JSONArray(); repeat(k[3].toInt()) { i -> z++; it.put(org.json.JSONObject().put("name", "SAMPLE " + k[1] + " " + (i + 1)).put("sub", "Sample").put("km", if (exact) 0.25 + (z * 0.35) % 1.2 else 0.25 * (1 + z % 5)).apply { if (exact) put("dir", (z * 75) % 360) }) }; gs.put(org.json.JSONObject().put("k", k[0]).put("label", k[1]).put("color", k[2]).put("count", k[3].toInt()).put("more", false).put("items", it)) }
        return org.json.JSONObject().put("state", "ok").put("radius_km", 1.5).put("groups", gs).put("scanned", "2026-12-28").put("note", if (exact) "Measured from the property's map pin." else "Measured from the property's map pin. Distances are rounded because the lister shows only the general area.")
    }
    private fun nearShot(name: String, exact: Boolean, open: String?, pick: Int?, big: Boolean = false) { if (big) org.robolectric.RuntimeEnvironment.setFontScale(1.3f); spotShot(name) { Box(Modifier.fillMaxSize().background(Brand.Bg).padding(androidx.compose.ui.unit.Dp(12f))) { NearbyCard(near(exact), false, false, open, pick) {} } } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1150dp-xhdpi") fun nearAll() = nearShot("near_all", true, null, null)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun nearOpen() = nearShot("near_open", true, "health", 1)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1300dp-xhdpi") fun nearBig() = nearShot("near_big", false, null, null, true)
    @Test @Config(sdk = [34], qualifiers = "w840dp-h760dp-hdpi") fun nearWide() = nearShot("near_wide", false, "school", 2)
    @Test @Config(sdk = [34]) fun nearMath() {
        check(Near674.dist(0.35) == "350 m" && Near674.dist(1.35) == "1.35 km" && Near674.dist(1.0) == "1 km" && Near674.dist(1.5) == "1.5 km") { Near674.dist(1.35) }
        check(Near674.way(0) == "north" && Near674.way(90) == "east" && Near674.way(355) == "north" && Near674.way(225) == "south-west")
        val a = Near674.places(near(true)); val b = Near674.places(near(false)); check(a.size == 17 && b.size == 17)
        check(a.all { Math.abs(Math.hypot(it.x.toDouble(), it.y.toDouble()) - (it.km / 1.5).coerceIn(0.2, 1.0)) < 1e-3 }) { "true distances" }; check(b.all { it.dir == null }) { "a hidden spot has no direction" }
    }

    // v3.31.0: professional portfolios, from the development website's answers with example pictures
    private fun pf679(name: String, body: @androidx.compose.runtime.Composable (Repo, org.json.JSONObject) -> Unit) {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); val cl = javaClass.classLoader!!
        coil.Coil.setImageLoader(coil.ImageLoader.Builder(c).components { add(object : coil.intercept.Interceptor { override suspend fun intercept(chain: coil.intercept.Interceptor.Chain): coil.request.ImageResult {
            val b = cl.getResourceAsStream("pf679/" + chain.request.data.toString().substringAfterLast("/"))?.use { android.graphics.BitmapFactory.decodeStream(it) }
            return if (b == null) coil.request.ErrorResult(null, chain.request, IllegalStateException("no picture")) else coil.request.SuccessResult(android.graphics.drawable.BitmapDrawable(c.resources, b), chain.request, coil.decode.DataSource.MEMORY)
        } }) }.build())
        val r = repo(); val all = org.json.JSONObject(res("pf679.json")); rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalInspectionMode provides true) { body(r, all) } } }; settle(3000); rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h3400dp-xhdpi") fun pfList() = pf679("pf_list") { r, a -> PortfoliosScreen(r, PortfoliosRoute(), {}, a.getJSONObject("list")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h4300dp-xhdpi") fun pfShow() = pf679("pf_show") { r, a -> PortfolioScreen(r, PortfolioRoute("example-interiors"), {}, { _, _ -> }, a.getJSONObject("show")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun pfShowPhone() = pf679("pf_show_phone") { r, a -> PortfolioScreen(r, PortfolioRoute("example-interiors"), {}, { _, _ -> }, a.getJSONObject("show")) }
    @Test @Config(sdk = [34], qualifiers = "w900dp-h1300dp-hdpi") fun pfShowWide() = pf679("pf_show_wide") { r, a -> PortfolioScreen(r, PortfolioRoute("example-interiors"), {}, { _, _ -> }, a.getJSONObject("show")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h4200dp-xhdpi") fun pfProject() = pf679("pf_project") { r, a -> PfProjectScreen(r, PfProjectRoute("example-interiors", "x"), {}, { _, _ -> }, a.getJSONObject("project")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2900dp-xhdpi") fun pfMine() = pf679("pf_mine") { r, a -> MyPortfolioScreen(r, {}, a.getJSONObject("mine")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi") fun pfStart() = pf679("pf_start") { r, _ -> MyPortfolioScreen(r, {}, org.json.JSONObject("{\"state\":\"none\"}")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h3300dp-xhdpi") fun pfEdit() = pf679("pf_edit") { r, a -> PfEditScreen(r, a.getJSONObject("edit").getJSONObject("project").getInt("id"), {}, a.getJSONObject("edit")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1900dp-xhdpi") fun pfProfile() = pf679("pf_profile") { r, a -> PfProfileScreen(r, {}, a.getJSONObject("profile")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h3200dp-xhdpi") fun pfConfirm() = pf679("pf_confirm") { r, a -> PfConfirmScreen(r, "a".repeat(48), {}, a.getJSONObject("confirm")) }
    @Test @Config(sdk = [34]) fun pfLinks() {
        val t = "a1".repeat(24)
        check(native679("$SITE/portfolio/ada-studio?spot=4") == PortfolioRoute("ada-studio", 4) && native679("/portfolio/ada-studio/kitchen") == PfProjectRoute("ada-studio", "kitchen") && native679("/portfolio/confirm/$t") == PfConfirmRoute(t) && native679("/portfolio/confirm/short") == null)
        check(native679("/portfolios?cat=interior&place=Port+Harcourt") == PortfoliosRoute(false, "interior", "Port Harcourt") && native679("/portfolios/saved") == PortfoliosRoute(true) && native679("/account/portfolio") == MyPortfolioRoute && native679("/account/portfolio/projects/new") == PfEditRoute(0) && native679("/account/portfolio/projects/7") == PfEditRoute(7) && native679("/account/portfolio/messages/3") == PfChatRoute(3))
        check(listOf("/", "/services", "/property/portfolio", "/account/listings", "https://example.com/portfolio/x", "/admin/portfolios").all { native679(it) == null }); check(Guest.may(PortfolioRoute("a")) && Guest.may(PfConfirmRoute(t)) && !Guest.may(MyPortfolioRoute) && !Guest.may(PortfoliosRoute(true)) && !Guest.may(PfChatRoute(1)))
        check(native606("/portfolios", "", "") == null && native603("/account/portfolio") == null)
    }

    // v3.33.0: the number only, the record gives the rest
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1200dp-xhdpi") fun idCentre() = pf679("id_centre") { r, _ -> IdCentreScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"not_started","label":"Not verified","tone":"n","can_start":true,"can_replace":false,"why":"","consent":"I agree that Landlordspaces may verify my identity using my NIN through its licensed partner for KYC purposes, and fill in my profile from the record. My data is encrypted and will be used only for account verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits, printed on your NIMC slip."},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":true,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1100dp-xhdpi") fun idCentre2() = pf679("id_centre2") { r, _ -> IdCentreScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"verified","label":"Verified","tone":"ok","last4":"4321","on":"30/12/2026","can_start":false,"why":"","filled":[{"label":"First name","value":"Ada"},{"label":"Last name","value":"Example"},{"label":"Date of birth","value":"21/01/1990"}]},"bvn":{"status":"review","label":"Requires review","tone":"warn","can_start":false,"can_replace":true,"wallet_open":false,"wallet_label":"Wallet not active","why":"The name on this BVN is not the name on your account. Our team will check it and tell you. If you typed the wrong number, you can enter it again.","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1150dp-xhdpi") fun idNin() = pf679("id_nin") { r, _ -> IdNinScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"not_started","label":"Not verified","tone":"n","can_start":true,"can_replace":false,"why":"","consent":"I agree that Landlordspaces may verify my identity using my NIN through its licensed partner for KYC purposes, and fill in my profile from the record. My data is encrypted and will be used only for account verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits, printed on your NIMC slip."},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1150dp-xhdpi") fun idNinName() = pf679("id_nin_name") { r, _ -> IdNinScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":false,"full":"Ada Example"},"nin":{"status":"not_started","label":"Not verified","tone":"n","can_start":true,"can_replace":false,"why":"","consent":"I agree that Landlordspaces may verify my identity using my NIN through its licensed partner for KYC purposes, and fill in my profile from the record. My data is encrypted and will be used only for account verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits, printed on your NIMC slip."},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h950dp-xhdpi") fun idNinDone() = pf679("id_nin_done") { r, _ -> IdNinScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"verified","label":"Verified","tone":"ok","last4":"4321","on":"30/12/2026","can_start":false,"why":"","filled":[{"label":"First name","value":"Ada"},{"label":"Last name","value":"Example"},{"label":"Date of birth","value":"21/01/1990"}]},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1200dp-xhdpi") fun walletId() = pf679("wallet_id") { r, _ -> WalletIdScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"not_started","label":"Not verified","tone":"n","can_start":true,"can_replace":false,"why":"","consent":"I agree that Landlordspaces may verify my identity using my NIN through its licensed partner for KYC purposes, and fill in my profile from the record. My data is encrypted and will be used only for account verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits, printed on your NIMC slip."},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi") fun walletIdReview() = pf679("wallet_id_review") { r, _ -> WalletIdScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"verified","label":"Verified","tone":"ok","last4":"4321","on":"30/12/2026","can_start":false,"why":"","filled":[{"label":"First name","value":"Ada"},{"label":"Last name","value":"Example"},{"label":"Date of birth","value":"21/01/1990"}]},"bvn":{"status":"review","label":"Requires review","tone":"warn","can_start":false,"can_replace":true,"wallet_open":false,"wallet_label":"Wallet not active","why":"The name on this BVN is not the name on your account. Our team will check it and tell you. If you typed the wrong number, you can enter it again.","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":false,"state":"todo","name":"","consent":""}}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h800dp-xhdpi") fun idCompany() = pf679("id_company") { r, _ -> IdCompanyScreen(r, {}, org.json.JSONObject("""{"available":true,"nigeria":true,"name":{"first":"Ada","middle":"","last":"Example","complete":true,"full":"Ada Example"},"nin":{"status":"not_started","label":"Not verified","tone":"n","can_start":true,"can_replace":false,"why":"","consent":"I agree that Landlordspaces may verify my identity using my NIN through its licensed partner for KYC purposes, and fill in my profile from the record. My data is encrypted and will be used only for account verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits, printed on your NIMC slip."},"bvn":{"status":"not_started","label":"Required","tone":"n","can_start":true,"can_replace":false,"why":"","wallet_open":false,"wallet_label":"Wallet not active","balance":"₦75,000","consent":"I agree that Landlordspaces may verify my bank identity using my BVN through its licensed partner to activate my wallet. My data is encrypted and will be used only for wallet verification, in line with the Nigeria Data Protection Act (2023).","hint":"11 digits. Dial *565*0# on the phone linked to your bank."},"company":{"show":true,"state":"todo","name":"","consent":""}}""")) }
    // v3.41.0: the NIN on the profile, a locked profile, and the stop after 3 properties
    private fun kyc(x: String) = org.json.JSONObject(x)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi") fun nin711() = pf679("nin711") { _, _ -> androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(Brand.Bg).padding(androidx.compose.ui.unit.Dp(16f)), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(androidx.compose.ui.unit.Dp(12f))) {
        val ok = kyc("""{"show":true,"verified":true,"status":"verified","last4":"4821","locked":["name","phone","city","avatar"]}""")
        NinPanel(kyc("""{"show":true,"verified":false,"status":"not_started","text":"You have listed 3 properties. Verify to list more."}""")) {}; NinPanel(null) {}; NinPanel(kyc("""{"show":false,"verified":false,"status":"not_started"}""")) {}; NinPanel(ok) {}
        LockedLine("Full name", "Ada Example"); LockedLine("Email", "ada@example.invalid"); LockedLine("Phone", "+234 800 000 0000"); LockedLine("City", "Port Harcourt"); check("city" in ok.lockedKeys() && ok.ninVerified() && !(null as org.json.JSONObject?).ninVerified()) } }
    @Test @Config(sdk = [34]) fun idLinks() { check(native603("/account/identity") == IdCentreRoute && native603("/account/identity?for=wallet") == WalletIdRoute && native603("$SITE/account/identity/nin") == IdNinRoute && native603("/account/wallet/activate") == WalletIdRoute && native603("/account/identity/company") == IdCompanyRoute) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h460dp-xhdpi") fun walletIdCard() = pf679("wallet_id_card") { _, _ -> WalletIdCard(org.json.JSONObject("""{"need":true}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h340dp-xhdpi") fun walletIdCard2() = pf679("wallet_id_card2") { _, _ -> WalletIdCard(org.json.JSONObject("""{"need":true,"waiting":true}""")) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h560dp-xhdpi") fun appOutdated() = pf679("app_outdated") { _, _ -> AppUpdateCard(AppUpdate.Info(110, "3.34.0", "https://example.com/a.apk", 18_000_000, "", listOf("Your BVN activates your wallet"), false, "This version of the app is outdated. Some new features and account upgrades are missing until you update."), "idle", false) }

    // v3.37.0: one bottom bar, Marketplace and My Workspace, Explore, All tools and the role sheet
    private fun shell(name: String, big: Boolean = false, tab: String = "home", body: @androidx.compose.runtime.Composable (Repo) -> Unit) {
        val r = repo(); r.session.cachePut("home649", res("home649.json")); if (big) org.robolectric.RuntimeEnvironment.setFontScale(1.3f)
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(TABS702, tab, emptyMap()) {} }) { p -> androidx.compose.runtime.CompositionLocalProvider(LocalNavPad provides p.calculateBottomPadding()) { body(r) } } } }
        settle(4000); rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    private fun ws702(name: String, who: String, big: Boolean = false) = shell(name, big) { r -> r.session.cachePut("shell702", res("shell702_$who.json"))
        androidx.compose.foundation.layout.Column(Modifier.background(androidx.compose.ui.graphics.Color.White)) { Header702(false, "Example Member", "", 4, 12, {}, {}, {}, {}) {}; Switch702(Env.WORK, {}, Modifier.padding(androidx.compose.ui.unit.Dp(12f))); Workspace702(r, false, { _, _ -> }) {} } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s702Phone() = ws702("s702_phone", "landlord")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1500dp-xhdpi") fun s702Landlord() = ws702("s702_landlord", "landlord")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1600dp-xhdpi") fun s702Agent() = ws702("s702_agent", "agent")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1400dp-xhdpi") fun s702Pro() = ws702("s702_pro", "pro")
    @Test @Config(sdk = [34], qualifiers = "w360dp-h1700dp-xhdpi") fun s702Big() = ws702("s702_big", "tenant", true)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s702Home() = shell("s702_home") { r -> androidx.compose.foundation.layout.Column(Modifier.background(androidx.compose.ui.graphics.Color.White)) { Header702(true, "", "", 0, 0, {}, {}, {}, {}) {}; Switch702(Env.MARKET, {}, Modifier.padding(androidx.compose.ui.unit.Dp(12f))); HomeFull(r, false, { _, _ -> }, {}, {}, null, {}, bare = true) } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1900dp-xhdpi") fun s702Explore() = shell("s702_explore", tab = "explore") { Explore702(false, { _, _ -> }, {}) {} }
    @Test @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi") fun s702ExploreBig() = shell("s702_explore_big", true, "explore") { Explore702(false, { _, _ -> }, {}) {} }
    @Test @Config(sdk = [34], qualifiers = "w900dp-h1000dp-hdpi") fun s702Wide() = shell("s702_wide") { r -> r.session.cachePut("shell702", res("shell702_landlord.json")); Workspace702(r, true, { _, _ -> }) {} }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1500dp-xhdpi") fun s702Tools() = shell("s702_tools") { r -> r.session.cachePut("shell702", res("shell702_landlord.json")); AllTools702Screen(r, {}, { _, _ -> }, "rent") }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h900dp-xhdpi") fun s702Roles() { rule.setContent { LsTheme { androidx.compose.foundation.layout.Column(Modifier.background(androidx.compose.ui.graphics.Color.White).padding(androidx.compose.ui.unit.Dp(16f))) { Roles702(org.json.JSONObject(res("shell702_agent.json")).optJSONArray("roles").objects(), false, "", { _, _ -> }) {} } } }; settle(800); rule.onRoot().captureRoboImage("build/shots/s702_roles.png") }
    /** The real shell, as a visitor: every tab is tapped, the bar stays the same, Explore opens the results and the arrow leads back; private places ask for sign-in. */
    /** The clock stands still in these tests: let the change through, draw, and look again. */
    private fun steps702(n: Int) = repeat(n) { rule.waitForIdle(); rule.mainClock.advanceTimeBy(200); Thread.sleep(40) }.also { rule.waitForIdle() }
    private fun texts702() = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("all") { true }).fetchSemanticsNodes().mapNotNull { n -> val t = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("/") { it.text }; val l = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label; if (t == null && l == null) null else (t ?: "") + (if (l != null) "[" + l + "]" else "") }.joinToString(" ; ").take(1800)
    private fun clickLabel702(t: String) = androidx.compose.ui.test.SemanticsMatcher("click label " + t) { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == t }
    private fun walk(name: String) {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); Guest.forget(); val asked = mutableListOf<String>(); val s = Session(c)
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { MainShell(s, androidx.compose.runtime.mutableStateOf<String?>(null), guest = true, onSignIn = { asked.add(it) }) {} } }
        fun tap(t: String) { val all = rule.onAllNodes(clickLabel702(t).or(androidx.compose.ui.test.hasText(t))); all[all.fetchSemanticsNodes().size - 1].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); steps702(5) }
        fun bar() { for (t in TABS702) check(rule.onAllNodes(androidx.compose.ui.test.hasText(t.label)).fetchSemanticsNodes().isNotEmpty()) { "tab missing: " + t.label } }
        settle(3000); bar(); tap("Explore"); bar(); check(rule.onAllNodes(androidx.compose.ui.test.hasText("People and services")).fetchSemanticsNodes().isNotEmpty()) { "Explore did not open" }
        rule.onRoot().captureRoboImage("build/shots/$name.png")
        tap("Search"); settle(1500); check(rule.onAllNodes(androidx.compose.ui.test.hasText("People and services")).fetchSemanticsNodes().isEmpty()) { "search results did not open; on the screen: " + texts702() }; bar()
        tap("Explore"); check(rule.onAllNodes(androidx.compose.ui.test.hasText("People and services")).fetchSemanticsNodes().isNotEmpty()) { "Explore did not come back" }
        tap("Saved"); check(asked.size == 1) { "Saved should ask a visitor to sign in" }; tap("Profile"); check(asked.size == 2) { "Profile should ask a visitor to sign in" }
        tap("Home"); bar(); tap(if (name.endsWith("tablet")) "Workspace" else "My Workspace"); check(asked.size == 3) { "My Workspace should ask a visitor to sign in" }; Guest.forget()
        java.io.File("build/shots/$name.ok").writeText("ok")
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s702Walk() = walk("s702_walk")
    @Test @Config(sdk = [34], qualifiers = "w1000dp-h800dp-hdpi") fun s702WalkTablet() = walk("s702_walk_tablet")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1100dp-xhdpi") fun s702Open() = shell("s702_open") { r -> androidx.compose.foundation.layout.Column(Modifier.background(Brand.Bg).padding(androidx.compose.ui.unit.Dp(16f))) { Sections702(org.json.JSONObject(res("shell702_landlord.json")), "properties", {}) { _, _ -> } } }
    /** My Workspace as a member (no server): the page keeps its place while tabs change, and every single tool opens a screen and comes back. */
    @Test @Config(sdk = [34], qualifiers = "w412dp-h5200dp-mdpi") fun s702Tour() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>(); Guest.forget(); val s = Session(c); val d = org.json.JSONObject(res("shell702_landlord.json")); s.cachePut("shell702", d.toString()); SpotKeep.offerDone(c); runCatching { androidx.work.WorkManager.initialize(c, androidx.work.Configuration.Builder().build()) }
        var backs: androidx.activity.OnBackPressedDispatcher? = null
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { backs = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher; MainShell(s, androidx.compose.runtime.mutableStateOf<String?>(null)) {} } }
        fun has(t: String) = rule.onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().isNotEmpty()
        fun tap(t: String) { val all = rule.onAllNodes(clickLabel702(t).or(androidx.compose.ui.test.hasText(t).and(androidx.compose.ui.test.hasClickAction()))); all[all.fetchSemanticsNodes().size - 1].performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); steps702(4) }
        fun back() { rule.runOnUiThread { backs!!.onBackPressed() }; steps702(4) }
        fun print() = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("all") { true }).fetchSemanticsNodes().size
        settle(2500); tap("My Workspace"); check(has("Manage")) { "My Workspace did not open" }
        tap("Explore"); check(!has("Manage")); back(); check(has("Manage")) { "Back from Explore should return to My Workspace; on the screen: " + texts702() }
        tap("Tenants"); check(has("Rent receipts")) { "a section did not open" }
        val bad = mutableListOf<String>(); var n = 0
        d.optJSONArray("tools").objects().forEach { t ->
            val l = t.str("label")
            if (!has("What do you want to do?")) tap("All tools")
            val before = print()
            val e = runCatching { tap(l) }.exceptionOrNull()
            if (e != null) bad.add(l + ": " + e.message.orEmpty().take(120)) else if (t.str("to") != "app:tab-saved") { if (print() == before) bad.add("$l: nothing opened"); back(); if (!has("What do you want to do?")) bad.add("$l: Back did not return") } else { check(!has("What do you want to do?")); tap("Home") }
            n++
        }
        java.io.File("build/shots/s702_tour.txt").writeText("$n tools opened, ${bad.size} problems\n" + bad.joinToString("\n"))
        check(bad.isEmpty()) { "TOUR " + bad.joinToString(" | ") }
    }

    // v3.38.0: the neighbourhood map. Sample places from the website's own service running on a test machine; the map engine itself is tested on the emulator.
    private fun near703(f: String) = Answer703(org.json.JSONObject(res(f)))
    private fun state703(f: String, r: Int = 2000, set: (Near703State) -> Unit = {}): Near703State { Near703.forget(); Near703.testing = true; Near703.radius = 2000; return Near703.state("15").apply { title = "SAMPLE 4 bedroom duplex"; price = "\u20a6250,000,000"; areaName = "Victoria Island, Lagos"; choose(r); put(near703(f)); legs = mapOf("n2368" to Near703.legs(org.json.JSONObject(res("near703_leg_a.json"))), "n2300" to Near703.legs(org.json.JSONObject(res("near703_leg_b.json")))); set(this) } }
    private fun big703(name: String, f: String = "near703_2km.json", r: Int = 2000, font: Float = 1f, set: (Near703State) -> Unit = {}) { if (font != 1f) org.robolectric.RuntimeEnvironment.setFontScale(font); state703(f, r, set); spotShot(name) { Box(Modifier.fillMaxSize()) { NearMapScreen(null, "15", null, {}) {} } } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1500dp-xhdpi") fun s703Section() { state703("near703_2km.json"); spotShot("s703_section") { Box(Modifier.fillMaxSize().background(Brand.Bg).padding(androidx.compose.ui.unit.Dp(14f))) { NearSection703(null, "15", MapTarget("SAMPLE home", "", "Lagos", "", 6.4248, 3.4121), "\u20a6250,000,000") } } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Phone() = big703("s703_phone")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Closed() = big703("s703_closed") { it.sheet = 0 }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Full() = big703("s703_full") { it.sheet = 2 }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Wide10() = big703("s703_10km", "near703_10km.json", 10000)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Place() = big703("s703_place") { it.open("health"); it.pick("n2368"); it.sheet = 2 }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Compare() = big703("s703_two") { it.compare("n2368"); it.compare("n2300"); it.view = "cmp" }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Hidden() = big703("s703_hidden", "near703_hidden.json")
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun s703Big() = big703("s703_big", font = 1.4f)
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-hdpi") fun s703Tablet() = big703("s703_tablet") { it.open("school") }
    @Test @Config(sdk = [34], qualifiers = "w915dp-h412dp-xhdpi") fun s703Turned() = big703("s703_turned") { it.open("health"); it.pick("n2368") }
    @Test @Config(sdk = [34], qualifiers = "w740dp-h840dp-hdpi") fun s703Fold() { state703("near703_2km.json"); spotShot("s703_fold") { Box(Modifier.fillMaxSize()) { NearMapScreen(null, "15", Hinge(androidx.compose.ui.unit.Dp(360f), androidx.compose.ui.unit.Dp(20f)), {}) {} } } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s703Offline() { Near703.forget(); Near703.testing = true; Near703.state("15").trouble = "offline"; spotShot("s703_offline") { Box(Modifier.fillMaxSize()) { NearMapScreen(null, "15", null, {}) {} } } }
    @Test @Config(sdk = [34]) fun s703Rules() {
        val a = near703("near703_10km.json"); check(a.spots.size == 773 && a.kinds.size == 10 && !a.area && a.three != null) { a.spots.size }; val s = state703("near703_10km.json", 10000)
        fun straight(p: Spot703): Double { val r = 6371000.0; val x = Math.toRadians(p.lat - a.home!!.lat); val y = Math.toRadians(p.lng - a.home!!.lng); val h = Math.sin(x / 2) * Math.sin(x / 2) + Math.cos(Math.toRadians(p.lat)) * Math.cos(Math.toRadians(a.home!!.lat)) * Math.sin(y / 2) * Math.sin(y / 2); return 2 * r * Math.asin(Math.sqrt(h)) }
        check(a.spots.all { Math.abs(straight(it) - it.m) < 3 + it.m * 0.002 }) { "distance" }
        for (r in Near703.RADII) { s.choose(r); check(s.inside.all { it.m <= r } && s.inside.size == a.spots.count { it.m <= r }) { "radius $r" } }; check(Near703.radius == 10000)
        s.choose(1000); s.open("health"); check(s.shown.isNotEmpty() && s.shown.all { it.k == "health" && it.m <= 1000 }); s.pick("n2368"); check(s.view == "place"); check(s.back() && s.view == "list"); check(s.back() && s.view == "home" && s.kind == null); s.sheet = 1; check(!s.back())
        s.pick("n2300"); s.choose(500); check(s.sel == null && s.view == "home") { "a place outside the new distance is let go" }
        s.choose(10000); val ids = a.spots.take(5).map { it.id }; check(ids.take(4).all { s.compare(it) } && !s.compare(ids[4]) && s.compare(ids[0]) && s.cmp.size == 3)
        val g = Near703.group(a.spots, 46f, 1000f, 1000f, setOf(ids[0])) { Pair(500f + ((it.lng - a.home!!.lng) * 4000).toFloat(), 500f - ((it.lat - a.home!!.lat) * 4000).toFloat()) }; check(g.sumOf { it.all.size } == 773 && g.count { it.alone } == 1 && g.first { it.alone }.all.size == 1) { g.sumOf { it.all.size } }
        for (i in g.indices) for (j in 0 until i) if (!g[i].alone && !g[j].alone) check(Math.hypot((g[i].x - g[j].x).toDouble(), (g[i].y - g[j].y).toDouble()) >= 46) { "two groups touch" }
        check(Near703.dist(340, false) == "340 m" && Near703.dist(1350, false) == "1.4 km" && Near703.dist(12, false) == "10 m" && Near703.dist(1609, true) == "1.0 mi" && Near703.dist(100, true) == "330 ft" && Near703.mins(311) == "5 min" && Near703.mins(3900) == "1 h 5 min") { Near703.dist(1350, false) + Near703.dist(1609, true) + Near703.dist(100, true) }
        val l = Near703.unpack("_p~iF~ps|U_ulLnnqC_mqNvxq`@"); check(l.size == 3 && l[0] == Pair(38.5, -120.2) && l[2] == Pair(43.252, -126.453)) { l }; check(Near703.day("2026-12-31") == "31 Dec 2026"); check(near703("near703_hidden.json").area)
        // the circle always stands in the free part of the map, whatever covers its sides
        for ((w, h, f) in listOf(Triple(1080, 2000, intArrayOf(220, 180, 180, 980)), Triple(2560, 1400, intArrayOf(220, 180, 180, 80)), Triple(720, 1100, intArrayOf(168, 140, 140, 560)))) for (r in Near703.RADII) { val rg = Near703.ring(a.home!!.lat, a.home!!.lng, r.toDouble()); val q = Near703.project(rg, Near703.aim(rg, w, h, f, 2.6f, 17.5), w, h, 2.6f); for (i in rg.indices) check(q[i * 2] in f[0] - 1f..w - f[2] + 1f && q[i * 2 + 1] in f[1] - 1f..h - f[3] + 1f) { "$w $h $r ${q[i * 2]} ${q[i * 2 + 1]}" } }
        val st = org.json.JSONObject(Near703.style(a.map!!, true)); check(st.getJSONArray("layers").length() == 3 && st.getJSONObject("sources").getJSONObject("road").getJSONArray("tiles").getString(0).startsWith("https://"))
    }
    /** Reading the answer: waits while the website reads the map, keeps the last answer without a connection, and steps aside on a website that does not have the map yet. */
    @Test @Config(sdk = [34]) fun s703Load() = kotlinx.coroutines.runBlocking {
        val kept = HashMap<String, String>(); val asked = mutableListOf<String>(); val full = res("near703_2km.json"); var n = 0
        fun net(f: (String) -> org.json.JSONObject) = Net703({ asked += it; f(it) }, { k, v -> kept[k] = v }, { kept[it] })
        Near703.forget(); Near703.radius = 2000; var s = Near703.state("15"); val wait = org.json.JSONObject(full).put("state", "pending").put("again", 2).put("items", org.json.JSONArray())
        s.load(net { if (n++ == 0) wait else org.json.JSONObject(full) }) { true }; check(s.inside.size == 34 && s.trouble == "" && asked.size == 2 && kept.keys == setOf("near703:15:2000")) { asked }
        s.choose(500); s.load(net { error("no new question is needed for a smaller distance") }) { true }; check(s.inside.all { it.m <= 500 } && asked.size == 2)
        Near703.forget(); Near703.radius = 2000; s = Near703.state("15"); val j = kotlinx.coroutines.withTimeoutOrNull(2500) { s.load(net { throw java.io.IOException("offline") }) { true } }; check(j == null && s.inside.size == 34 && s.data!!.saved && s.trouble == "offline") { s.trouble }
        Near703.forget(); s = Near703.state("15"); s.load(net { throw ApiError("not_found", "x", 404) }) { true }; check(s.missing)
    }

    // v3.39.0: navigation. Real routes of the routing engine on real roads (central Helsinki); the property is a sample
    private fun j704(f: String) = org.json.JSONObject(res(f))
    private fun nav704(name: String, route: String? = "nav704_drive.json", at: Double = -1.0, there: Boolean = false, info: String = "nav704_info.json", mode: String = "drive", font: Float = 1f, hinge: Hinge? = null, set: () -> Unit = {}) {
        if (font != 1f) org.robolectric.RuntimeEnvironment.setFontScale(font); Near703.testing = true; val c = ApplicationProvider.getApplicationContext<android.content.Context>(); val i = j704(info)
        Trip704.stageFor(c, i, route?.let { j704(it) }, MapTarget(i.getJSONObject("property").getString("title"), "", "", "", null, null, "15"), at, there, mode); set()
        spotShot(name) { Box(Modifier.fillMaxSize()) { NavScreen704(Net704({ i }, { _, _ -> i }, { i }, { _, _ -> }, { null }), null, hinge, false, false, {}, {}, {}) {} } } }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s704Plan() = nav704("s704_plan", "nav704_alts.json")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1700dp-xhdpi") fun s704PlanLong() = nav704("s704_plan_long", "nav704_alts.json")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s704Hidden() = nav704("s704_hidden", "nav704_private.json", info = "nav704_hidden.json")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s704Go() = nav704("s704_go", at = 160.0)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s704Then() = nav704("s704_then", at = 5.0)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi") fun s704There() = nav704("s704_there", at = 1475.0, there = true)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun s704Big() = nav704("s704_big", at = 160.0, font = 1.4f)
    @Test @Config(sdk = [34], qualifiers = "w360dp-h740dp-xhdpi") fun s704BigPlan() = nav704("s704_big_plan", "nav704_alts.json", font = 1.4f)
    @Test @Config(sdk = [34], qualifiers = "w915dp-h412dp-xhdpi") fun s704Turned() = nav704("s704_turned", at = 160.0)
    @Test @Config(sdk = [34], qualifiers = "w915dp-h412dp-xhdpi") fun s704TurnedPlan() = nav704("s704_turned_plan", "nav704_alts.json")
    @Test @Config(sdk = [34], qualifiers = "w800dp-h1280dp-hdpi") fun s704Tablet() = nav704("s704_tablet", "nav704_alts.json")
    @Test @Config(sdk = [34], qualifiers = "w1280dp-h800dp-hdpi") fun s704TabletGo() = nav704("s704_tablet_go", at = 160.0)
    @Test @Config(sdk = [34], qualifiers = "w740dp-h840dp-hdpi") fun s704Fold() = nav704("s704_fold", at = 160.0, hinge = Hinge(androidx.compose.ui.unit.Dp(360f), androidx.compose.ui.unit.Dp(20f)))
    @Test @Config(sdk = [34], qualifiers = "w740dp-h840dp-hdpi") fun s704FoldThere() = nav704("s704_fold_there", at = 1475.0, there = true, hinge = Hinge(androidx.compose.ui.unit.Dp(360f), androidx.compose.ui.unit.Dp(20f)))
    @Test @Config(sdk = [34], qualifiers = "w412dp-h200dp-xhdpi") fun s704Bar() { Near703.testing = true; val c = ApplicationProvider.getApplicationContext<android.content.Context>(); Trip704.stageFor(c, j704("nav704_info.json"), j704("nav704_drive.json"), MapTarget("SAMPLE", "", "", "", null, null, "15"), 160.0); spotShot("s704_bar") { Box(Modifier.fillMaxSize().background(Brand.Bg).padding(androidx.compose.ui.unit.Dp(14f))) { NavBar704(Modifier) {} } } }
    /** The phone's rules and the website's rules must say the same words at the same moments, on the same journeys. */
    @Test @Config(sdk = [34]) fun s704Rules() {
        val j = j704("nav704_journeys.json"); val a = j.getJSONArray("journeys"); val bad = mutableListOf<String>(); check(a.length() >= 12)
        for (k in 0 until a.length()) { val x = a.getJSONObject(k); val e = Engine704(Path704(x.getJSONObject("route")), x.getString("mode"), j.getJSONObject("words").getJSONObject(x.getString("lang")), x.getString("units") == "mi"); val said = org.json.JSONArray().put(e.begin("Test Home")); val off = org.json.JSONArray(); val marks = mutableListOf<String>(); val roads = org.json.JSONArray(); var road = ""; var arr = -1; val f = x.getJSONArray("fixes")
            for (i in 0 until f.length()) { val p = f.getJSONObject(i); val o = e.update(Fix704(p.getDouble("lat"), p.getDouble("lng"), p.getDouble("acc"), p.getDouble("speed").takeIf { it >= 0 }, p.getDouble("heading").takeIf { it >= 0 }, p.getLong("t"))); if (o.road.isNotEmpty() && o.road != road) { road = o.road; roads.put(road) }; o.say?.let { said.put("$i: $it") }; if (o.off) { off.put(i); if (x.getBoolean("fail")) e.failed(p.getLong("t")) }; if (o.arrived && arr < 0) arr = i; if (i % 10 == 0) marks += "[$i,${o.step},${Math.round(o.at)},${Math.round(o.left)},${Math.round(o.seconds)}]" }
            val w = x.getJSONObject("expect"); if (said.toString() != w.getJSONArray("said").toString()) bad += x.getString("name") + " words " + said + " not " + w.getJSONArray("said"); if (off.toString() != w.getJSONArray("off").toString() || arr != w.getInt("arrived")) bad += x.getString("name") + " off $off arrived $arr"; if (roads.toString() != w.getJSONArray("roads").toString()) bad += x.getString("name") + " roads $roads"; if (marks.joinToString(",", "[", "]") != w.getJSONArray("marks").toString()) bad += x.getString("name") + " places $marks" }
        java.io.File("build/shots").mkdirs(); java.io.File("build/shots/s704_rules.txt").writeText("NAVRULES ${a.length()} journeys, ${bad.size} different\n" + bad.joinToString("\n") { it.take(1500) } + "\n"); check(bad.isEmpty()) { bad.size }
        val p = Path704(j704("nav704_alts.json").getJSONArray("routes").getJSONObject(1)); check(p.tags == listOf("Alternative") && p.delay == null && p.slow.isEmpty() && p.steps.last().turn == "arrive"); check(Core704.meters(90.0, false) == "90 m" && Core704.meters(6400.0, false) == "6.4 km" && Core704.meters(161.0, true) == "550 ft" && Core704.minutes(2880.0) == "48 min" && Core704.minutes(3700.0) == "1 h 2 min") { Core704.meters(161.0, true) }
    }
}
