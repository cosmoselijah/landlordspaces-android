package com.landlordspaces.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddHome
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the real List Property screens for the advert video, with an example property. Not shipped. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun settle(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { Thread.sleep(250); rule.mainClock.advanceTimeBy(250) }; rule.waitForIdle() }
    private fun res(n: String) = javaClass.classLoader!!.getResource(n)!!.readText()
    private fun shot(n: String) = rule.onRoot().captureRoboImage("build/shots/$n.png")
    private fun pics(): List<String> {
        val dir = File(ctx.filesDir, "vid").also { it.mkdirs() }
        val b = android.graphics.BitmapFactory.decodeResource(ctx.resources, R.drawable.studio_building); val w = b.width; val h = b.height
        val cuts = listOf(intArrayOf(0, 0, w, h), intArrayOf(w * 40 / 100, h * 5 / 100, w * 45 / 100, h * 45 / 100), intArrayOf(w * 48 / 100, h * 48 / 100, w * 45 / 100, h * 40 / 100), intArrayOf(0, h * 50 / 100, w * 50 / 100, h * 50 / 100))
        return cuts.mapIndexed { i, c -> File(dir, "cam_$i.jpg").also { f -> f.outputStream().use { o -> android.graphics.Bitmap.createBitmap(b, c[0], c[1], c[2], c[3]).compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, o) } }.absolutePath }
    }
    private fun draft(): Draft {
        val s = JSONObject(res("form659.json")); val u = s.getJSONArray("units").getJSONObject(1).put("kind", "house").put("bedrooms", 4).put("bathrooms", 4).put("price", 3500000).put("move_in", 4300000).put("renewal", 3500000).put("floor", "ground").put("toilets", 5)
        val x = s.getJSONObject("facts").put("parking", 4).put("security", JSONArray(listOf("fenced", "gated"))); x.getJSONObject("fees").put("agent", JSONObject().put("t", "pct").put("v", 5)).put("legal", JSONObject().put("t", "pct").put("v", 5))
        val f = JSONObject().put("market", "rent").put("type", "House").put("currency", "NGN").put("price", 3500000).put("price_period", "year").put("bedrooms", "4").put("city", "Port Harcourt").put("state", "Rivers").put("neighbourhood", "Woji").put("address", "Example Street").put("landmarks", "Woji town hall")
            .put("lat", 4.8242).put("lng", 7.0534).put("loc_consent", true).put("location_privacy", "area").put("units_json", JSONArray().put(u).toString()).put("facts_json", x.toString())
        return Draft("video", f, pics().toMutableList(), "draft", 0, 0, "", 0L)
    }
    private fun form() = JSONObject("{\"types\":[\"House\",\"Apartment\",\"Flat\",\"Room\",\"Land\",\"Shop\"],\"structured\":true,\"min_photos\":4}")
    private fun wizard(tag: String) {
        val s = Session(ctx); val d = draft(); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { ListingEditor(s, form(), d, ctx, {}, "rent") } }; settle(2500); shot("v_${tag}_1")
        listOf("Next: Units & price", "Next: Location", "Next: Photos & videos", "Next: Ownership documents", "Next: Check & publish").forEachIndexed { i, t -> rule.onNodeWithText(t).performClick(); settle(3000); shot("v_${tag}_${i + 2}") }
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi") fun phone() = wizard("phone")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2200dp-xhdpi") fun tall() = wizard("tall")
    @Test @Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi") fun properties() {
        val r = Repo(Session(ctx)); val j = JSONObject(res("closed649.json"))
        ctx.getSharedPreferences("ls_studio", 0).edit().putString("items649:live", j.optJSONArray("items").toString()).putString("counts649", "{\"live\":0,\"closed\":0,\"paused\":0,\"draft\":0,\"views\":0}").commit(); rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(WORK_DESTS, "properties", emptyMap()) {} }) { p -> CompositionLocalProvider(LocalNavPad provides p.calculateBottomPadding()) {
            Box(Modifier.fillMaxSize()) { ListScreen(r.session, r, { _, _ -> }, {}); TabFab("List Property", Icons.Outlined.AddHome, {}, Modifier.align(Alignment.BottomEnd).padding(bottom = LocalNavPad.current)) } } } } }
        settle(6000); shot("v_props")
    }
    private fun card(n: String, ok: Boolean) {
        val p = pics(); val l = Listing(7, "4 bedroom house to rent in Woji", "rent", "House", 3500000.0, "NGN", "year", 4, 4, 4, 0.0, "sqm", "Woji, Port Harcourt", "file://" + p[0], 4, ok, false, false, "", false, moveIn = 4300000.0)
        rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { Box(Modifier.background(androidx.compose.ui.graphics.Color(0xFFF3F7F6)).padding(16.dp)) { ListingCard(l, {}, {}, Modifier.fillMaxWidth()) } } }; settle(3000); shot(n)
    }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h420dp-xhdpi") fun cardPlain() = card("v_card", false)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h420dp-xhdpi") fun cardVerified() = card("v_card_ok", true)
    @Test @Config(sdk = [34], qualifiers = "w412dp-h892dp-xhdpi") fun wallet() {
        ctx.getSharedPreferences("ls_wallet610", 0).edit().putBoolean("hide", true).commit()
        VIDEO_WALLET = "{\"currency\":\"NGN\",\"currencies\":[\"NGN\"],\"balances\":{\"available\":0,\"held\":0,\"on_the_way\":0,\"withdrawn\":0},\"pay\":{\"on\":true,\"choices\":[]},\"auto_earnings\":true,\"earnings\":{\"total\":0,\"month\":0,\"zero\":true},\"rows\":[],\"pages\":1}"
        val r = Repo(Session(ctx)); rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { Wallet610Screen(r, { _, _ -> }, {}, {}, {}, {}) } }; settle(4000); shot("v_wallet"); VIDEO_WALLET = null
    }
}
