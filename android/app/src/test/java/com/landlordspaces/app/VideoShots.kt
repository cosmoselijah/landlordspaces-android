package com.landlordspaces.app

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Pictures of the real Catalogue screens for the advert video, with example properties. Not shipped. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class VideoShots {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun settle(ms: Long) { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { Thread.sleep(250); rule.mainClock.advanceTimeBy(250) }; rule.waitForIdle() }
    private fun repo(): Repo {
        val dir = File(ctx.filesDir, "vid").also { it.mkdirs() }
        listOf("cat-duplex", "cat-bungalow", "cat-flats", "cat-terrace", "cat-shop", "cat-land", "cat-sitting", "cat-bedroom", "cat-kitchen", "catmax").forEach { n -> File(dir, "$n.jpg").writeBytes(javaClass.classLoader!!.getResource("vid/$n.jpg")!!.readBytes()) }
        VIDEO_DIR = "file://" + dir.absolutePath + "/"
        val j = JSONObject(javaClass.classLoader!!.getResource("vid/cat.json")!!.readText()); VIDEO_API = j.keys().asSequence().associateWith { j.getJSONObject(it).toString() }
        val r = Repo(Session(ctx)); VIDEO_API.forEach { (k, v) -> r.session.cachePut("g:$k", v) }; return r
    }
    private fun shot(n: String, body: @androidx.compose.runtime.Composable (Repo) -> Unit) { val r = repo(); rule.mainClock.autoAdvance = false; rule.setContent { LsTheme { body(r) } }; settle(7000); rule.onRoot().captureRoboImage("build/shots/$n.png"); VIDEO_DIR = ""; VIDEO_API = emptyMap() }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1700dp-xhdpi") fun mine() = shot("c_mine") { CataloguesScreen(it, {}, {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h1900dp-xhdpi") fun fresh() = shot("c_new") { CatalogueEditScreen(it, 0, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2500dp-xhdpi") fun full1() = shot("c_full1") { CatalogueEditScreen(it, 1, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2500dp-xhdpi") fun full2() = shot("c_full2") { CatalogueEditScreen(it, 2, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2500dp-xhdpi") fun full3() = shot("c_full3") { CatalogueEditScreen(it, 3, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h4600dp-xhdpi") fun open1() = shot("c_mag") { CatalogueScreen(it, 1, {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2600dp-xhdpi") fun open2() = shot("c_grid") { CatalogueScreen(it, 2, {}, {}, {}) }
    @Test @Config(sdk = [34], qualifiers = "w412dp-h2200dp-xhdpi") fun open3() = shot("c_list") { CatalogueScreen(it, 3, {}, {}, {}) }
}
