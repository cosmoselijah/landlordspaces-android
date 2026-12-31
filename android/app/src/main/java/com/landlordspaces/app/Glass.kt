package com.landlordspaces.app

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker

/** Design tokens for every marketplace and workspace screen (v3.8.0: the light Landlordspaces design).
 *  The names stay from the earlier glass design so every screen changes with these values. */
object Glass {
    val E0 = Color(0xFFF3F7F6)          // page background, lower
    val E1 = Color(0xFFFFFFFF)          // page background, upper
    val E2 = Color(0xFFEAF4F2)
    val Mint = Brand.Primary            // accent: icons, links, progress
    val Text = Brand.Ink
    val Text2 = Color(0xFF5E6E6B)
    val Fill = Color(0xFFFFFFFF)        // card surface
    val Fill2 = Color(0xFFF1F6F5)       // quiet surface
    val Edge = Color(0xFFE2EBE9)        // hairline border
    val Night = Color(0xF7FFFFFF)       // controls over maps and photos
    val Solid = Color(0xFFFFFFFF)       // prices, money, legal and verification text
    val Glow1 = Color(0x1A2DD4BF)
    val Glow2 = Color(0x1410B981)
    val Glow3 = Color(0x0F0F766E)
}

/** The page background: near-white with two faint brand glows. */
fun Modifier.glassBackground(): Modifier = this.drawBehind {
    drawRect(Brush.verticalGradient(listOf(Glass.E1, Glass.E0)))
    drawRect(Brush.radialGradient(listOf(Glass.Glow1, Color.Transparent), center = Offset(size.width * 0.1f, -size.height * 0.05f), radius = size.maxDimension * 0.5f))
    drawRect(Brush.radialGradient(listOf(Glass.Glow2, Color.Transparent), center = Offset(size.width * 1.05f, size.height * 0.35f), radius = size.maxDimension * 0.4f))
}

/** Frosted panel. Translucent over the emerald background, with a thin light edge. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(18.dp), strong: Boolean = false): Modifier =
    this.shadow(if (strong) 0.dp else 1.5.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000)).clip(shape).background(if (strong) Glass.Fill2 else Glass.Fill).border(1.dp, Glass.Edge, shape)

/** Opaque panel for anything that must always be easy to read: prices, balances, statuses, legal and verification text. */
fun Modifier.solid(shape: Shape = RoundedCornerShape(16.dp)): Modifier =
    this.shadow(1.5.dp, shape, ambientColor = Color(0x22000000), spotColor = Color(0x22000000)).clip(shape).background(Glass.Solid).border(1.dp, Glass.Edge, shape)

@Composable
fun GlassPanel(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass().padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
fun SolidPanel(modifier: Modifier = Modifier, padding: Dp = 14.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.solid().padding(padding), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit, badge: Int = 0, size: Dp = 42.dp, night: Boolean = false) {
    Box(Modifier.size(size)) { // v3.17.0: the badge is drawn outside the rounded clip, so it is never cut off
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(if (night) Glass.Night else Glass.Fill).border(1.dp, Glass.Edge, RoundedCornerShape(12.dp))
            .clickable(onClickLabel = label) { onClick() }, contentAlignment = Alignment.Center) {
            if (label == "Ask Max") MaxFace(32.dp, label) else Icon(icon, label, Modifier.size(20.dp), tint = Glass.Text)
        }
        if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).defaultMinSize(18.dp, 18.dp).clip(CircleShape).background(Color(0xFFDC2626)).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
            Text(if (badge > 99) "99+" else "$badge", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

/** Tappable glass search bar (opens the search screen). */
@Composable
fun GlassSearchBar(hint: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 46.dp) {
    Row(modifier.height(height).glass(RoundedCornerShape(14.dp)).clickable { onClick() }.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.Search, null, Modifier.size(19.dp), tint = Glass.Text2)
        Text(hint, color = Glass.Text2, fontSize = 13.5.sp, maxLines = 1)
    }
}

@Composable
fun GlassTile(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.glass(RoundedCornerShape(14.dp)).clickable { onClick() }.padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, Modifier.size(22.dp), tint = Glass.Mint)
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = Glass.Text, maxLines = 1)
    }
}

@Composable
fun GlassSectionHead(title: String, action: String = "", onAction: () -> Unit = {}, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = Glass.Text, modifier = Modifier.weight(1f))
        if (action.isNotEmpty()) Text(action, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, color = Glass.Mint, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onAction() }.padding(6.dp))
    }
}

/** Marketplace / My Workspace switch on glass. */
@Composable
fun GlassEnvSwitch(env: String, onEnv: (String) -> Unit, modifier: Modifier = Modifier, short: Boolean = false) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x0FFFFFFF)).border(1.dp, Glass.Edge, RoundedCornerShape(12.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Env.MARKET to "Marketplace", Env.WORK to (if (short) "Workspace" else "My Workspace")).forEach { (k, label) ->
            val on = env == k
            Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(9.dp)).background(if (on) Color.White else Color.Transparent)
                .semantics { selected = on; role = Role.Tab }.clickable { if (!on) onEnv(k) }, contentAlignment = Alignment.Center) {
                Text(label, fontSize = 12.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, color = if (on) Brand.PrimaryDark else Glass.Text2, maxLines = 1)
            }
        }
    }
}

/** v3.30.15: the height of the floating bar with everything under it. Pages run behind the bar and use this to end clear of it (0 where there is no bar). */
val NavNavy = Color(0xFF1E2A4A)
val LocalNavPad = androidx.compose.runtime.staticCompositionLocalOf { 0.dp }
/** Space to leave at the end of a tab page, so its last row can scroll clear of the floating bar. */
@Composable fun navSpace(least: Dp = 96.dp): Dp = maxOf(LocalNavPad.current + 20.dp, least)

private val BarH = 62.dp
private val Rise = 14.dp
/** The bar's outline: a capsule that swells into a round hill where the chosen tab stands. The hill slides when the tab changes. */
private class HillShape(val cx: Float) : androidx.compose.ui.graphics.Shape {
    override fun createOutline(size: androidx.compose.ui.geometry.Size, layoutDirection: androidx.compose.ui.unit.LayoutDirection, density: androidx.compose.ui.unit.Density): androidx.compose.ui.graphics.Outline {
        val top = with(density) { Rise.toPx() }; val r = with(density) { 32.dp.toPx() }; val c = (size.height - top) / 2
        val bar = androidx.compose.ui.graphics.Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, top, size.width, size.height, c, c)) }
        val hill = androidx.compose.ui.graphics.Path().apply { addOval(androidx.compose.ui.geometry.Rect(cx - r, 0f, cx + r, r * 2)) }
        return androidx.compose.ui.graphics.Outline.Generic(androidx.compose.ui.graphics.Path().apply { op(bar, hill, androidx.compose.ui.graphics.PathOperation.Union) })
    }
}

/** Phone: the bar floats over the page. The chosen tab rises out of it on a teal bubble; the others stay calm line icons with their names. */
@Composable
fun GlassNavBar(dests: List<NavDest>, current: String, badges: Map<String, Int>, onPick: (String) -> Unit) {
    val at = dests.indexOfFirst { it.key == current }.coerceAtLeast(0)
    val pos by androidx.compose.animation.core.animateFloatAsState(at.toFloat(), androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f), label = "tab")
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 8.dp), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.widthIn(max = 520.dp).fillMaxWidth().height(BarH + Rise)) {
            val side = 6.dp; val cell = (maxWidth - side * 2) / dests.size
            val cx = side + cell * (pos + 0.5f)
            val shape = HillShape(with(androidx.compose.ui.platform.LocalDensity.current) { cx.toPx() })
            Box(Modifier.matchParentSize().shadow(16.dp, shape, ambientColor = Color(0x40063B34), spotColor = Color(0x59063B34)).background(Color.White, shape).border(1.dp, Color(0x1F0F766E), shape))
            Box(Modifier.offset(x = cx - 24.dp, y = 8.dp).size(48.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFF17998C), Brand.Primary, Color(0xFF0B4F4A)))).border(1.5.dp, Color(0x66F5C74A), CircleShape))
            Row(Modifier.fillMaxSize().padding(horizontal = side)) {
                dests.forEach { d -> NavItem(d, d.key == current, badges[d.key] ?: 0, Modifier.width(cell).fillMaxHeight()) { onPick(d.key) } }
            }
        }
    }
}

@Composable
private fun NavItem(d: NavDest, on: Boolean, badge: Int, modifier: Modifier, onClick: () -> Unit) {
    val lift by androidx.compose.animation.core.animateDpAsState(if (on) 20.dp else 27.dp, label = "lift")
    Box(modifier.semantics { selected = on; role = Role.Tab }.clickable(interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClickLabel = d.label) { onClick() }) {
        Box(Modifier.align(Alignment.TopCenter).offset(y = lift)) {
            Icon(if (on) d.on else d.off, null, Modifier.size(24.dp), tint = if (on) Color.White else NavNavy)
            if (badge > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-6).dp).defaultMinSize(16.dp, 16.dp).clip(CircleShape).background(Color(0xFFDC2626)).border(1.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
                Text(if (badge > 99) "99+" else "$badge", fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 3.dp))
            }
        }
        val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceAtLeast(1f); val k = minOf(fs, 1.08f) / fs // very large phone text must not push the names into each other
        Text(d.label, fontSize = 11.sp * k, lineHeight = 13.sp * k, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Medium, color = if (on) Brand.Primary else Color(0xFF59647A), maxLines = 1, softWrap = false,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp))
    }
}

/** Tablets and unfolded foldables: a floating glass rail (Medium) or a glass sidebar with labels (Expanded). */
/** A shortcut in the sidebar under the main destinations: opens a screen without changing the tab. */
class SideLink(val icon: ImageVector, val label: String, val badge: Int = 0, val go: () -> Unit)

@Composable
fun GlassSideNav(env: String, current: String, badges: Map<String, Int>, expanded: Boolean, onPick: (String) -> Unit, onEnv: (String) -> Unit, links: List<SideLink> = emptyList(), tabs: List<NavDest>? = null) {
    val dests = tabs ?: destsOf(env)
    if (expanded) {
        Column(Modifier.width(232.dp).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(start = 14.dp, top = 12.dp, bottom = 12.dp)
            .glass(RoundedCornerShape(22.dp)).padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LsLogo(32.dp)
                LsWordmark(17.sp, Glass.Text)
            }
            GlassEnvSwitch(env, onEnv, Modifier.fillMaxWidth(), short = true)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                dests.forEach { d ->
                    val on = d.key == current
                    Row(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp)).background(if (on) Brand.MintSoft else Color.Transparent)
                        .border(1.dp, Color.Transparent, RoundedCornerShape(12.dp))
                        .semantics { selected = on; role = Role.Tab }.clickable { onPick(d.key) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(if (on) d.on else d.off, null, Modifier.size(19.dp), tint = if (on) Glass.Mint else Glass.Text2)
                        Text(d.label, fontSize = 13.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Glass.Mint else Glass.Text, modifier = Modifier.weight(1f))
                        val b = badges[d.key] ?: 0
                        if (b > 0) Box(Modifier.defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(Brand.Gold), contentAlignment = Alignment.Center) { Text("$b", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1F1300), modifier = Modifier.padding(horizontal = 5.dp)) }
                    }
                }
                if (links.isNotEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Glass.Edge))
                    links.forEach { l ->
                        Row(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = l.label) { l.go() }.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(l.icon, null, Modifier.size(19.dp), tint = Glass.Text2)
                            Text(l.label, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, color = Glass.Text, modifier = Modifier.weight(1f), maxLines = 1)
                            if (l.badge > 0) Box(Modifier.defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(Color(0xFFDC2626)), contentAlignment = Alignment.Center) { Text(if (l.badge > 99) "99+" else "${l.badge}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.padding(horizontal = 5.dp)) }
                        }
                    }
                }
            }
        }
    } else {
        Column(Modifier.width(86.dp).fillMaxHeight().statusBarsPadding().navigationBarsPadding().padding(start = 12.dp, top = 12.dp, bottom = 12.dp)
            .glass(RoundedCornerShape(22.dp)).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LsLogo(34.dp)
            dests.forEach { d -> NavItem(d, d.key == current, badges[d.key] ?: 0, Modifier.width(70.dp)) { onPick(d.key) } }
            Spacer(Modifier.weight(1f))
            val other = if (env == Env.WORK) Env.MARKET else Env.WORK
            Column(Modifier.width(70.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnv(other) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp, 32.dp).glass(RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(19.dp), tint = Glass.Text)
                }
                Text(if (env == Env.WORK) "Market" else "Workspace", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Glass.Text2, maxLines = 1)
            }
        }
    }
}

// ---------------------------------------------------------------- foldables (Jetpack WindowManager)

/** Where a foldable's hinge is, if it splits the screen into two sides. Width and position in dp, measured from the window's left edge. */
class Hinge(val left: Dp, val width: Dp)

/** Watches the device posture. On a Galaxy Z Fold opened flat (or half-open like a book) this gives the hinge,
 *  so screens can put one panel on each side and nothing crosses it. Null on phones, tablets and folded devices. */
@Composable
fun rememberHinge(): Hinge? {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    var hinge by remember { mutableStateOf<Hinge?>(null) }
    val activity = ctx as? Activity
    LaunchedEffect(activity) {
        if (activity == null) return@LaunchedEffect
        try {
            WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).collect { info ->
                val f = info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull()
                hinge = if (f != null && f.isSeparating && f.orientation == FoldingFeature.Orientation.VERTICAL) {
                    with(density) { Hinge(f.bounds.left.toDp(), (f.bounds.right - f.bounds.left).toDp().coerceAtLeast(0.dp)) }
                } else null
            }
        } catch (e: Exception) { hinge = null }
    }
    return hinge
}

/** Two panels with the hinge (or a gap) between them. Used on unfolded foldables and on wide tablets.
 *  The panel edge is placed exactly at the hinge, measured from where this layout sits in the window. */
@Composable
fun TwoPane(hinge: Hinge?, startWidthFraction: Float = 0.5f, modifier: Modifier = Modifier, start: @Composable BoxScope.() -> Unit, end: @Composable BoxScope.() -> Unit) {
    val density = LocalDensity.current
    var originX by remember { mutableStateOf(0.dp) }
    val startWidth = if (hinge != null) hinge.left - originX else 0.dp
    val measured = Modifier.onGloballyPositioned { originX = with(density) { it.positionInWindow().x.toDp() } }
    if (hinge != null && startWidth > 160.dp) {
        Row(modifier.fillMaxSize().then(measured)) {
            Box(Modifier.width(startWidth).fillMaxHeight(), content = start)
            Spacer(Modifier.width(hinge.width.coerceAtLeast(12.dp)))
            Box(Modifier.weight(1f).fillMaxHeight(), content = end)
        }
    } else {
        Row(modifier.fillMaxSize().then(measured), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.weight(startWidthFraction).fillMaxHeight(), content = start)
            Box(Modifier.weight(1f - startWidthFraction).fillMaxHeight(), content = end)
        }
    }
}
