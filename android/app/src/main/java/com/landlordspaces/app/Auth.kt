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
fun LogoMark(size: Int = 84) {
    LsLogo(size.dp)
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
            LogoMark(92)
            LsWordmark(32.sp, Color.White, Modifier.padding(top = 18.dp))
            Text("Buy  •  Rent  •  Invest  •  Manage", color = Brand.Mint, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
            Text("Africa's Smart Real Estate Marketplace", color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp, modifier = Modifier.padding(top = 28.dp))
        }
    }
}

private class Slide(val title: String, val text: String)

@Composable
fun Onboarding(onFinish: () -> Unit) {
    // v3.8.0: dark emerald welcome slides, official logo, drawn street of homes (no stock photos).
    StatusBar(darkBackground = true)
    val slides = listOf(
        Slide("Find verified properties you can trust", "Search, rent or buy with confidence, wherever you are."),
        Slide("List, manage and get paid", "List properties, answer messages and viewings, manage tenants and keep deposits safe with Deal Guard."),
        Slide("Your wallet and services together", "Pay, save towards rent and book inspectors, agents and professionals in one app."),
    )
    val pager = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xFF0B3D2E), Color(0xFF07261D), Color(0xFF041510))))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                Text("Skip", color = Color.White.copy(alpha = 0.75f), modifier = Modifier.clickable { onFinish() }.padding(8.dp))
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) { LogoMark(52); LsWordmark(30.sp, Color.White, Modifier.padding(start = 12.dp)) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                Column(Modifier.fillMaxSize().padding(horizontal = 26.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Street(i, Modifier.fillMaxWidth().weight(1f).padding(vertical = 18.dp))
                    Text(slides[i].title, color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                    Text(slides[i].text, color = Color.White.copy(alpha = 0.78f), fontSize = 16.sp, textAlign = TextAlign.Center, lineHeight = 23.sp, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalArrangement = Arrangement.Center) {
                repeat(slides.size) { i ->
                    Box(Modifier.padding(5.dp).size(11.dp).clip(CircleShape).background(if (pager.currentPage == i) Color(0xFF4ADE80) else Color.White.copy(alpha = 0.28f))
                        .clickable(onClickLabel = "Slide ${i + 1}") { scope.launch { pager.animateScrollToPage(i) } })
                }
            }
            Button({ if (pager.currentPage == slides.size - 1) onFinish() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(58.dp), shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF34A853), contentColor = Color.White)) {
                Text(if (pager.currentPage == slides.size - 1) "Get started" else "Next", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 10.dp))
            }
            Spacer(Modifier.height(22.dp))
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
