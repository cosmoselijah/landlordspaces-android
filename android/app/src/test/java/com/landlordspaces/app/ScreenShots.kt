package com.landlordspaces.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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

    @Test @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
    fun home() {
        val r = repo()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(MARKET_DESTS, "home", mapOf("home" to 0)) {} }) { p -> Box(Modifier.fillMaxSize().padding(p)) { MarketHome(r, false, null, Env.MARKET, {}, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {}, {}) } } } }
        settle(12000)
        rule.onRoot().captureRoboImage("build/shots/home_phone.png")
    }

    @Test @Config(sdk = [34], qualifiers = "w412dp-h4200dp-xxhdpi")
    fun homeLong() {
        val r = repo()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { MarketHome(r, false, null, Env.MARKET, {}, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {}, {}) } }
        settle(15000)
        rule.onRoot().captureRoboImage("build/shots/home_long.png")
    }

    @Test @Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
    fun homeSmall() {
        val r = repo()
        rule.mainClock.autoAdvance = false
        rule.setContent { LsTheme { Scaffold(bottomBar = { GlassNavBar(MARKET_DESTS, "home", emptyMap()) {} }) { p -> Box(Modifier.fillMaxSize().padding(p)) { MarketHome(r, false, null, Env.MARKET, {}, {}, { _, _, _ -> }, { _, _ -> }, {}, {}, {}, {}) } } } }
        settle(12000)
        rule.onRoot().captureRoboImage("build/shots/home_small.png")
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
}
