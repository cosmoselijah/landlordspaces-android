package com.landlordspaces.app

import android.content.Intent
import android.graphics.Point
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import kotlin.math.abs
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith

/** v3.38.0: the neighbourhood map on a real Android system (an emulator on the build machine), with the real map engine, real streets and real touches.
 *  The places are samples made by the website's own service on a test machine. Every step is written to steps.txt, and pictures are kept. */
@RunWith(AndroidJUnit4::class)
class NearMapPhoneTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val dev = UiDevice.getInstance(ins); private val app = ins.targetContext
    private val lines = mutableListOf<String>(); private var bad = 0
    private fun sh(c: String): String = dev.executeShellCommand(c)
    private fun ok(name: String, good: Boolean, more: Any? = "") { if (!good) bad++; lines += (if (good) "PASS " else "FAIL ") + name + (if (good && more == "") "" else "  [$more]"); android.util.Log.i("NEAR703", lines.last()) }
    private fun shot(n: String) { calm(); sh("screencap -p /data/local/tmp/near/$n.png") }
    private fun res(n: String) = ins.context.assets.open(n).bufferedReader().readText()
    private fun <T> ui(f: () -> T): T { var r: Result<T>? = null; ins.runOnMainSync { r = runCatching(f) }; return r!!.getOrThrow() }
    private fun until(ms: Long, f: () -> Boolean): Boolean { val end = System.currentTimeMillis() + ms; while (System.currentTimeMillis() < end) { if (try { ui(f) } catch (e: Exception) { false }) return true; Thread.sleep(150) }; return false }
    private val s get() = Near703.state("15"); private val m get() = Map703.last
    /** What the page itself hands to a screen reader at this moment: the words and where they stand. Read straight from the page, because the test tool keeps old copies. */
    private fun page(): List<Pair<String, android.graphics.Rect>> = ui { val out = mutableListOf<Pair<String, android.graphics.Rect>>(); fun find(v: android.view.View): android.view.View? { if (v.javaClass.name.endsWith("AndroidComposeView")) return v; if (v is android.view.ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }; return null }
        val p = find(NearHost703.now!!.window.decorView)?.accessibilityNodeProvider; val seen = HashSet<Int>(); val f = android.view.accessibility.AccessibilityNodeInfo::class.java.getMethod("getChildId", Int::class.java)
        fun walk(id: Int) { if (!seen.add(id)) return; val n = p?.createAccessibilityNodeInfo(id) ?: return; if (n.isVisibleToUser) { val b = android.graphics.Rect(); n.getBoundsInScreen(b); listOfNotNull(n.text, n.contentDescription).forEach { out += Pair(it.toString(), b) } }; for (i in 0 until n.childCount) walk(((f.invoke(n, i) as Long) shr 32).toInt()) }
        walk(-1); out }
    private fun words() = page().joinToString(" | ") { it.first }
    private fun on(t: String) = page().any { it.first == t }
    private fun tap(t: String, wait: Long = 8000): Boolean { calm(); val end = System.currentTimeMillis() + wait; while (System.currentTimeMillis() < end) { page().firstOrNull { it.first == t && it.second.height() > 0 }?.let { dev.click(it.second.centerX(), it.second.centerY()); return true }; Thread.sleep(250) }; lines += "     not on the screen: $t; there is: " + words().take(500); return false }
    /** A message of the test phone itself ("... isn't responding") is closed; it is not part of the app. */
    private fun calm() { repeat(3) { val o = dev.findObject(By.res("android", "aerr_wait")) ?: dev.findObject(By.res("android", "aerr_close")) ?: return; if (dev.findObject(By.textContains("Landlord")) == null || dev.findObject(By.textContains("isn't responding"))?.text?.contains("Landlord") != true) lines += "     a message of the test phone was closed" else ok("the app answers", false, "ANR"); o.click(); Thread.sleep(600) } }
    private fun open() { app.startActivity(Intent(app, NearHost703::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)) }
    private fun settled(ms: Long = 4000) { Thread.sleep(ms) }
    /** Where the map stands on the glass, so a finger can be put on a pin. */
    private fun onGlass(x: Float, y: Float): Point { val at = IntArray(2); ui { m!!.view!!.getLocationOnScreen(at) }; return Point((at[0] + x).toInt(), (at[1] + y).toInt()) }

    private fun clear(): Boolean = ui { val e = m!!.edge!!; val v = m!!.view!!; val f = m!!.pad(); (0 until 49).all { e[it * 2] >= f[0] - 8 && e[it * 2] <= v.width - f[2] + 8 && e[it * 2 + 1] >= f[1] - 8 && e[it * 2 + 1] <= v.height - f[3] + 8 } }
    private fun clearText() = ui { "centre ${m!!.centre} of ${m!!.view!!.width}x${m!!.view!!.height}, free ${m!!.pad().toList()}" }
    /** Looks at the glass itself: near the middle of each pin and number there must be the colour it should have. */
    private fun seen(name: String) {
        calm()
        val pic = android.os.ParcelFileDescriptor.AutoCloseInputStream(ins.uiAutomation.executeShellCommand("screencap -p")).use { android.graphics.BitmapFactory.decodeStream(it) }; val f = ui { m!!.pad() }; val d = app.resources.displayMetrics.density; val pw = dev.displayWidth.toFloat(); val ph = dev.displayHeight.toFloat(); val k = minOf(pic.width / pw, pic.height / ph); val ox = (pic.width - pw * k) / 2; val oy = (pic.height - ph * k) / 2; var good = 0; var all = 0; val miss = mutableListOf<String>()
        ui { val v = m!!.view!!; val c = m!!.centre!!; m!!.dotsNow().forEachIndexed { i, x -> val p = m!!.frame!!.pins[i]; val q = m!!.middle(p); if (q.x < f[0] || q.x > v.width - f[2] || q.y < f[1] || q.y > v.height - f[3] || (q - c).getDistance() < 70 * d) return@forEachIndexed; all++
            val want = if (p.round) intArrayOf(13, 105, 97) else s.data!!.kind(x.all[0].k).argb.let { intArrayOf(android.graphics.Color.red(it), android.graphics.Color.green(it), android.graphics.Color.blue(it)) }; val at = IntArray(2); v.getLocationOnScreen(at); var near = 0; val r = (15 * d).toInt()
            for (dx in -r..r step 3) for (dy in -r..r step 3) { val px = ((at[0] + q.x + dx) * k + ox).toInt(); val py = ((at[1] + q.y + dy) * k + oy).toInt(); if (px in 0 until pic.width && py in 0 until pic.height) { val g = pic.getPixel(px, py); if (abs(android.graphics.Color.red(g) - want[0]) + abs(android.graphics.Color.green(g) - want[1]) + abs(android.graphics.Color.blue(g) - want[2]) < 60) near++ } }
            if (near > 25) good++ else miss += "${x.all[0].k}x${x.all.size}:$near" } }
        ok(name, all > 0 && good >= all * .8, "$good of $all; $miss")
    }

    @Test fun everything() {
        sh("mkdir -p /data/local/tmp/near"); Near703.testing = false; var asks = 0
        NearHost703.net = Net703({ p -> asks++; when { "travel" in p -> JSONObject(res(if ("n2368" in p) "near703_leg_a.json" else "near703_leg_b.json")); "radius=10000" in p || "radius=5000" in p -> JSONObject(res("near703_10km.json")); else -> JSONObject(res("near703_2km.json")) } }, { _, _ -> }, { null })
        try {
            open(); until(20000) { NearHost703.now != null }; settled(2500); calm(); ok("the property page shows the section", run { val end = System.currentTimeMillis() + 15000; var y = false; while (!y && System.currentTimeMillis() < end) { y = on("Nearby infrastructure"); if (!y) { Thread.sleep(400); calm() } }; y })
            ok("the map engine starts and draws its style", until(40000) { m?.ready == true }, m?.ready); ok("no permission is asked for when the map opens", dev.findObject(By.pkg("com.android.permissioncontroller")) == null && dev.findObject(By.pkg("com.google.android.permissioncontroller")) == null && dev.findObject(By.pkg("com.android.packageinstaller")) == null)
            settled(9000); shot("e01_section"); ok("the section's map stands on the property", until(5000) { val c = m!!.centre!!; val v = m!!.view!!; abs(c.x - v.width / 2) < v.width * .08 && abs(c.y - v.height / 2) < v.height * .08 }, ui { "${m?.centre} ${m?.view?.width}x${m?.view?.height}" })
            val p0 = ui { m!!.map!!.cameraPosition.target!!.latitude }; dev.swipe(dev.displayWidth / 2, (dev.displayHeight * .55).toInt(), dev.displayWidth / 2, (dev.displayHeight * .40).toInt(), 12); settled(900); ok("one finger scrolls the page, not the small map", abs((m?.map?.let { x -> ui { x.cameraPosition.target!!.latitude } } ?: p0) - p0) < 1e-6)
            ui { NearHost703.stack.add(NearMapRoute("15")); s.camera = null }; ok("the big map opens", until(30000) { m?.inline == false && m?.ready == true && m!!.shownNow() > 0 }); settled(9000); shot("e02_big")
            ok("every place inside the circle is on the map, as a pin or in a number", until(8000) { m!!.shownNow() == s.inside.size }, ui { "${m!!.shownNow()} of ${s.inside.size}" }); ok("the logo, the rings and the pins are in the style", ui { m!!.layersNow() }.containsAll(listOf("n7-ring-l", "road", "sat")), ui { m!!.layersNow() })
            ok("the circle stands above the sheet and beside the buttons", clear(), clearText()); seen("the pins and numbers can really be seen")
            // a finger on a pin
            val free = ui { m!!.pad() }; val hit = ui { val fr = m!!.frame!!; val v = m!!.view!!; m!!.dotsNow().indices.first { i -> val q = m!!.middle(fr.pins[i]); m!!.dotsNow()[i].all.size == 1 && q.x > free[0] && q.x < v.width - free[2] && q.y > free[1] && q.y < v.height - free[3] && (q - m!!.centre!!).getDistance() > 45 * m!!.density } }; val pin = ui { m!!.dotsNow()[hit] }; val pq = ui { m!!.middle(m!!.frame!!.pins[hit]) }; val at = onGlass(pq.x, pq.y); dev.click(at.x, at.y)
            ok("a tap on a pin opens that place", until(6000) { s.view == "place" && s.sel == pin.all[0].id }, "${s.view} ${s.sel} wanted ${pin.all[0].id}"); settled(3500); shot("e03_place"); ok("its name, straight line, walking and driving are on the screen", on(pin.all[0].name) && on("Straight line") && on("Walking") && on("Driving"))
            ui { s.back(); s.back(); s.pick("n2368") }; until(6000) { s.legs["n2368"] != null }; settled(1200); ui { s.sheet = 2 }; settled(900); ok("Show drive draws the road", tap("Show drive") && until(4000) { s.route?.way == "drive" }); ui { s.sheet = 1 }; settled(3000); shot("e04_drive"); ui { s.sheet = 2 }; settled(900); ok("Compare", tap("Compare") && until(3000) { s.cmp == listOf("n2368") })
            ok("Directions leaves for the directions page", tap("Directions") && dev.wait(Until.hasObject(By.textStartsWith("DIRECTIONS TO")), 6000)); dev.pressBack(); ok("and back again nothing is lost", until(20000) { m?.inline == false && m?.ready == true && s.sel == "n2368" && s.view == "place" && s.cmp.size == 1 }); settled(3000); shot("e05_back")
            ui { s.view = "list"; s.kind = "health"; s.sel = null; s.pick("n2300"); s.compare("n2300") }; settled(1000); ui { s.sel = null; s.view = "cmp"; m!!.see(s.cmp.mapNotNull { s.spot(it) }.map { Pair(it.lat, it.lng) }) }; settled(3500); shot("e06_compare"); ok("two places are compared", on("Closest")); ui { s.cmp = emptyList(); s.back(); m!!.fit() }; settled(1500)
            // the sheet, with a finger
            fun grip(): Int { calm(); return page().firstOrNull { "places within" in it.first }?.second?.centerY() ?: run { lines += "     no line on the sheet"; dev.displayHeight / 2 } }; val x = dev.displayWidth / 2
            ui { s.sheet = 1 }; settled(900); shot("e06b_before"); val said = words(); ok("a screen reader hears what is on the screen now", said.contains("34 places within 2 km") && !said.contains("Comparing"), said.take(300)); dev.drag(x, grip(), x, (dev.displayHeight * .16).toInt(), 40); ok("the sheet is pulled open", until(4000) { s.sheet == 2 }, "${s.sheet} ${s.view} grip ${grip()} of ${dev.displayHeight}"); settled(900); shot("e07_open"); dev.drag(x, grip(), x, (dev.displayHeight * .97).toInt(), 40); ok("and pushed closed", until(4000) { s.sheet == 0 }, s.sheet); settled(900); shot("e08_closed")
            // the list moves the sheet too, and what is remembered is always what is seen
            val top = { grip() }
            val low = top(); ui { s.sheet = 1 }; settled(900); val mid = top(); dev.drag(x, (dev.displayHeight * .8).toInt(), x, (dev.displayHeight * .35).toInt(), 30); ok("pulling the list opens the sheet", until(4000) { s.sheet == 2 }, s.sheet); settled(900); val high = top(); dev.drag(x, (dev.displayHeight * .4).toInt(), x, (dev.displayHeight * .75).toInt(), 30); settled(1200); val now = top(); val want = ui { listOf(low, mid, high)[s.sheet] }; ok("the sheet stands where it says", abs(now - want) < dev.displayHeight * .04, "sheet ${s.sheet} at $now, wanted $want; $low $mid $high"); repeat(3) { dev.swipe(x, top(), x, (dev.displayHeight * (if (it % 2 == 0) .9 else .2)).toInt(), 5) }; settled(1500); val end = top(); ok("also after quick flicks", abs(end - ui { listOf(low, mid, high)[s.sheet] }) < dev.displayHeight * .04, "sheet ${s.sheet} at $end"); ui { s.sheet = 0 }; settled(900)
            // moving and zooming the map
            val z0 = ui { m!!.zoom }; val t0 = ui { m!!.map!!.cameraPosition.target!!.longitude }; dev.swipe((x * 1.3).toInt(), (dev.displayHeight * .62).toInt(), (x * .7).toInt(), (dev.displayHeight * .62).toInt(), 20); settled(1800); ok("one finger moves the big map", abs(ui { m!!.map!!.cameraPosition.target!!.longitude } - t0) > 1e-5); tap("Zoom in"); settled(1500); ok("Zoom in works", ui { m!!.zoom } > z0 + .5, "$z0 ${ui { m!!.zoom }}")
            val o = ui { val c = m!!.centre!!; val a = m!!.map!!.projection.toScreenLocation(org.maplibre.android.geometry.LatLng(s.data!!.home!!.lat, s.data!!.home!!.lng)); abs(c.x - a.x) + abs(c.y - a.y) }; ok("the logo stays on its spot on the ground", o < 3, o); tap("Back to the property"); settled(1500)
            // distance
            ok("10 km", tap("Within 10 km") && until(15000) { s.r == 10000 && s.inside.size == 773 }, s.inside.size); settled(6000); shot("e09_10km"); ok("all 773 are there, in numbers", until(5000) { m!!.shownNow() == 773 }, ui { m!!.shownNow() }); ok("few drawings for many places", ui { m!!.dotsNow().size } < 220, ui { m!!.dotsNow().size }); val before = asks; tap("Within 1 km"); settled(2500); ok("a smaller distance asks nothing new and shows nothing beyond it", asks == before && ui { s.inside.all { it.m <= 1000 } && m!!.shownNow() <= s.inside.size }, "$before $asks")
            // views
            ui { s.sheet = 1 }; ok("Satellite", tap("Satellite") && until(5000) { s.mode == "sat" }); settled(9000); shot("e10_satellite"); seen("the pins stay on the satellite picture"); ok("3D is offered", tap("3D")); val three = until(25000) { m!!.isThree() }; settled(9000); shot("e11_3d"); ok(if (three) "3D opens, tilted, with the same places" else "3D could not be reached; the normal map is back by itself", if (three) ui { m!!.tilted && m!!.shownNow() > 0 } else until(20000) { s.mode == "map" }, ui { s.mode + " " + m!!.note }); tap("Map"); ok("back to the flat map", until(12000) { s.mode == "map" && !m!!.isThree() && m!!.ready && m!!.layersNow().contains("n7-ring-l") }); settled(2500)
            // a turn of the phone; the page is made again on purpose
            ui { s.open("school") }; settled(800); dev.setOrientationLeft(); ok("turned: same distance and category", until(25000) { m?.ready == true && s.r == 1000 && s.kind == "school" && s.view == "list" && m!!.view!!.width > 0 }); settled(6000); shot("e12_turned"); dev.setOrientationNatural(); ok("and back", until(25000) { m?.ready == true && s.kind == "school" }); settled(4000); ok("the circle finds its place again", clear(), clearText())
            // away and back
            dev.pressHome(); settled(1500); val b1 = Waves703.count; settled(3000); val b2 = Waves703.count; ok("the waves stop in the background", b1 == b2, "$b1 $b2"); sh("am send-trim-memory ${app.packageName} MODERATE"); settled(800); open(); ok("back from the home screen", until(20000) { m?.ready == true && s.kind == "school" }); settled(1500); val b3 = Waves703.count; settled(1500); ok("the waves run again, at about 25 a second or less", Waves703.count > b3 && Waves703.count - b3 <= 45, Waves703.count - b3); shot("e13_again"); sh("am send-trim-memory ${app.packageName} RUNNING_CRITICAL"); settled(800); ok("low memory is survived", ui { m!!.ready })
            // no network
            sh("svc wifi disable"); sh("svc data disable"); settled(3500); tap("Within 2 km"); ui { m!!.fit() }; settled(2500); ok("without a network the places, the list and the map page stay", ui { s.inside.size == 34 && m!!.shownNow() > 0 }); shot("e14_no_network"); sh("svc wifi enable"); sh("svc data enable"); settled(5000)
            // the reason comes before the system's question
            sh("pm revoke ${app.packageName} android.permission.ACCESS_FINE_LOCATION"); if (tap("Show my position")) { ok("the reason for asking the location is shown first", dev.wait(Until.hasObject(By.text("Show where you are?")), 5000) == true); shot("e15_why"); dev.findObject(By.text("Not now"))?.click() } else ok("the position button is there", false)
            // open and close many times
            val mem0 = pss(); repeat(10) { ui { NearHost703.stack.clear() }; Thread.sleep(700); ui { NearHost703.stack.add(NearMapRoute("15")) }; until(15000) { m?.inline == false && m?.ready == true }; Thread.sleep(500) }; System.gc(); settled(2500); val mem1 = pss(); ok("ten times open and closed: memory does not pile up", mem1 - mem0 < 160_000, "${mem0 / 1024} MB, then ${mem1 / 1024} MB")
            // other screens
            for ((n, size) in listOf("e16_tablet" to Triple("1600x2560", 320, false), "e17_tablet_wide" to Triple("2560x1600", 320, false), "e18_fold_open" to Triple("1812x2176", 420, false), "e19_fold_closed" to Triple("904x2316", 420, false), "e20_small_phone" to Triple("720x1280", 320, false))) {
                sh("wm size ${size.first}"); sh("wm density ${size.second}"); settled(3500); open(); ui { if (s.kind != null) { s.view = "home"; s.kind = null }; s.sheet = 1 }; val good = until(30000) { m?.inline == false && m?.ready == true && m!!.view!!.width > 0 }; settled(1500); ui { m!!.fit() }; settled(7000); shot(n); ok("$n: the circle stands in the free part of the map", good && clear(), clearText()); seen("$n: the pins can be seen") }
            sh("wm size reset"); sh("wm density reset")
        } catch (e: Throwable) { ok("no crash", false, e.stackTraceToString().take(1500)) } finally { sh("wm size reset"); sh("wm density reset"); dev.unfreezeRotation(); lines += "${lines.count { it.startsWith("PASS") }} of ${lines.count { it.startsWith("PASS") || it.startsWith("FAIL") }} passed on Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT})"; lines.flatMap { it.lines() }.forEach { android.util.Log.i("NEARSTEP", it) } }
        check(bad == 0) { lines.filter { it.startsWith("FAIL") }.joinToString("\n") }
    }
    private fun pss(): Int { val i = android.os.Debug.MemoryInfo(); android.os.Debug.getMemoryInfo(i); return i.totalPss }
}
