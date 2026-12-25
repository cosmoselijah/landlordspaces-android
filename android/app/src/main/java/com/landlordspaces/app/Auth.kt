package com.landlordspaces.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

@Composable
fun LogoMark(size: Int = 84, onDark: Boolean = false) {
    LsLogo(size.dp, onDark)
}

@Composable
fun Splash(onDone: () -> Unit) {
    StatusBar(darkBackground = true)
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        a.animateTo(1f, tween(700))
        delay(900)
        onDone()
    }
    Box(Modifier.fillMaxSize().background(Brand.Hero), contentAlignment = Alignment.Center) {
        Column(Modifier.alpha(a.value), horizontalAlignment = Alignment.CenterHorizontally) {
            LogoMark(92, onDark = true)
            LsWordmark(32.sp, Color.White, Modifier.padding(top = 18.dp))
            Text("Buy  •  Rent  •  Invest  •  Manage", color = Brand.Mint, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Text("Africa's Smart Real Estate Marketplace", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.padding(top = 28.dp))
        }
    }
}

private class Slide(val art: Int, val title: String, val text: String, val alt: String)

/** v3.19.0: the approved three-screen onboarding (white, mint illustrations, emerald actions). Seen once; Profile can replay it. */
object OnboardingSeen {
    private const val KEY = "onboarding_done_v3"
    fun done(ctx: android.content.Context) = ctx.getSharedPreferences("ls_shell", android.content.Context.MODE_PRIVATE).getBoolean(KEY, false)
    fun mark(ctx: android.content.Context) { ctx.getSharedPreferences("ls_shell", android.content.Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply() }
}

@Composable
fun Onboarding(start: Int = 0, onFinish: () -> Unit) {
    StatusBar(darkBackground = false)
    val ctx = LocalContext.current
    val ink = Color(0xFF17211D); val grey = Color(0xFF555F59); val emerald = Color(0xFF087D59); val off = Color(0xFFD7DDD9)
    val slides = listOf(
        Slide(R.drawable.onb_property, "Find Your\nDream Home", "Browse apartments and properties, connect with trusted agents and get your dream home from the comfort of your home.", "An apartment building with a map pin and a search box"),
        Slide(R.drawable.onb_tenants, "Tenant\nManagement", "Manage tenants, rental activities and property operations in one place, seamlessly connecting landlords, property owners and tenants.", "A property card beside a panel listing tenants, rent and payments, activities and properties"),
        Slide(R.drawable.onb_studio, "LandlordSpaces\nStudio", "Design, customise and visualise your property floor plans with easy and intelligent tools.", "A laptop showing a floor plan, with a design tool icon"),
    )
    val pager = rememberPagerState(initialPage = start, pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    val finish = { OnboardingSeen.mark(ctx); onFinish() }
    androidx.activity.compose.BackHandler(enabled = pager.currentPage > 0) { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Color.White)) {
        val artH = (maxHeight * 0.31f).coerceIn(160.dp, 340.dp)
        val gap = (maxHeight * 0.035f).coerceIn(12.dp, 34.dp)
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp), horizontalArrangement = Arrangement.End) {
                Text("Skip", color = ink, fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Skip the introduction") { finish() }.padding(horizontal = 12.dp, vertical = 10.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                LsLogo(52.dp); LsWordmark(29.sp, Color(0xFF0B4D3B), Modifier.padding(start = 10.dp))
            }
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
              androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                val pageH = maxHeight
                // centred on the page; scrolls only when very large text needs more room than the screen has
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = pageH).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(slides[i].art), slides[i].alt, Modifier.height(artH).fillMaxWidth(), contentScale = androidx.compose.ui.layout.ContentScale.Fit)
                    Spacer(Modifier.height(gap))
                    Text(slides[i].title, color = ink, fontSize = 36.sp, lineHeight = 41.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, letterSpacing = (-0.4).sp, minLines = 2, modifier = Modifier.fillMaxWidth())
                    Text(slides[i].text, color = grey, fontSize = 17.sp, lineHeight = 25.sp, textAlign = TextAlign.Center, minLines = 4, modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).padding(top = 14.dp, bottom = 8.dp))
                }
              }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.Center) {
                repeat(slides.size) { i ->
                    val on = pager.currentPage == i
                    val col by androidx.compose.animation.animateColorAsState(if (on) emerald else off, label = "dot")
                    Box(Modifier.padding(horizontal = 6.dp).size(11.dp).clip(CircleShape).background(col).clickable(onClickLabel = "Screen ${i + 1} of ${slides.size}") { scope.launch { pager.animateScrollToPage(i) } })
                }
            }
            val last = pager.currentPage == slides.size - 1
            Button({ if (last) finish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(58.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color.White)) {
                Text(if (last) "Get Started" else "Next", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 12.dp).size(22.dp))
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

/** A row of modern homes with lit windows, drawn in code. */
@Composable
private fun Street(variant: Int, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width; val h = size.height
        val ground = h * 0.92f
        drawRect(Color(0x1A4ADE80), androidx.compose.ui.geometry.Offset(0f, ground), androidx.compose.ui.geometry.Size(w, h - ground))
        val blocks = listOf(Triple(0.02f, 0.30f, 0.55f), Triple(0.34f, 0.32f, 0.72f), Triple(0.68f, 0.30f, 0.60f))
        blocks.forEachIndexed { k, (x0, bw, bh) ->
            val left = w * x0; val width = w * bw; val top = ground - h * bh
            drawRect(Color(if (k == 1) 0xFF2B3A36 else 0xFF1F2B28), androidx.compose.ui.geometry.Offset(left, top), androidx.compose.ui.geometry.Size(width, ground - top))
            drawRect(Color(0xFF3B4D48), androidx.compose.ui.geometry.Offset(left - width * 0.04f, top - h * 0.025f), androidx.compose.ui.geometry.Size(width * 1.08f, h * 0.03f))
            val rows = 3; val cols = 2
            for (r in 0 until rows) for (c in 0 until cols) {
                val lit = (r + c + k + variant) % 3 != 0
                val ww = width * 0.3f; val wh = (ground - top) * 0.18f
                val wx = left + width * (0.13f + c * 0.44f); val wy = top + (ground - top) * (0.1f + r * 0.29f)
                drawRect(if (lit) Color(0xFFF6C46A) else Color(0xFF34443F), androidx.compose.ui.geometry.Offset(wx, wy), androidx.compose.ui.geometry.Size(ww, wh))
                if (lit) drawRect(Color(0x33F6C46A), androidx.compose.ui.geometry.Offset(wx - ww * 0.15f, wy - wh * 0.15f), androidx.compose.ui.geometry.Size(ww * 1.3f, wh * 1.3f))
            }
        }
        for (t in listOf(0.31f, 0.66f, 0.97f)) {
            drawCircle(Color(0xFF14532D), radius = h * 0.07f, center = androidx.compose.ui.geometry.Offset(w * t, ground - h * 0.07f))
        }
        drawCircle(Color(0xFF4ADE80), radius = h * 0.055f, center = androidx.compose.ui.geometry.Offset(w * 0.5f, h * 0.12f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * 0.012f))
        drawLine(Color(0xFF4ADE80), androidx.compose.ui.geometry.Offset(w * 0.5f + h * 0.04f, h * 0.16f), androidx.compose.ui.geometry.Offset(w * 0.5f + h * 0.085f, h * 0.205f), strokeWidth = h * 0.014f)
    }
}
