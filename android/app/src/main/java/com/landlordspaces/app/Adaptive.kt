package com.landlordspaces.app

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Android window size classes by width: Compact under 600dp (phones, folded), Medium 600–839dp, Expanded 840dp and up (tablets, unfolded).
 *  Read from the current configuration, so folding, unfolding or rotating re-lays out the same screen without losing its state. */
enum class WidthClass { Compact, Medium, Expanded }

@Composable
fun widthClass(): WidthClass {
    val w = LocalConfiguration.current.screenWidthDp
    return when {
        w < 600 -> WidthClass.Compact
        w < 840 -> WidthClass.Medium
        else -> WidthClass.Expanded
    }
}

/** The two environments of the app. The last one used is remembered, like the Windows app. */
object Env {
    const val MARKET = "market"
    const val WORK = "work"
    private fun prefs(c: Context) = c.getSharedPreferences("ls_shell", Context.MODE_PRIVATE)
    fun get(c: Context): String = if (prefs(c).getString("env", MARKET) == WORK) WORK else MARKET
    fun set(c: Context, v: String) { prefs(c).edit().putString("env", if (v == WORK) WORK else MARKET).apply() }
    fun lastDest(c: Context, env: String): String? = prefs(c).getString("dest_$env", null)
    fun setLastDest(c: Context, env: String, dest: String) { prefs(c).edit().putString("dest_$env", dest).apply() }
}

class NavDest(val key: String, val label: String, val on: ImageVector, val off: ImageVector)

val MARKET_DESTS = listOf(
    NavDest("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    NavDest("search", "Search", Icons.Filled.Search, Icons.Outlined.Search),
    NavDest("map", "Map", Icons.Filled.Map, Icons.Outlined.Map),
    NavDest("saved", "Saved", Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    NavDest("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person),
)
val WORK_DESTS = listOf(
    NavDest("overview", "Overview", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    NavDest("properties", "Properties", Icons.Filled.Apartment, Icons.Outlined.Apartment),
    NavDest("money", "Money", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet),
    NavDest("messages", "Messages", Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NavDest("profile", "Profile", Icons.Filled.Person, Icons.Outlined.Person),
)
fun destsOf(env: String) = if (env == Env.WORK) WORK_DESTS else MARKET_DESTS
fun homeOf(env: String) = if (env == Env.WORK) "overview" else "home"

@Composable
private fun NavBadge(n: Int, modifier: Modifier) {
    if (n <= 0) return
    Box(modifier.defaultMinSize(minWidth = 16.dp, minHeight = 16.dp).clip(CircleShape).background(Brand.Gold), contentAlignment = Alignment.Center) {
        Text(if (n > 99) "99+" else "$n", color = Color(0xFF1F1300), fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Phone bottom bar: five destinations of the current environment. */
@Composable
fun LsNavBar(dests: List<NavDest>, current: String, badges: Map<String, Int>, onPick: (String) -> Unit) {
    Surface(color = Color.White, shadowElevation = 12.dp) {
        Row(Modifier.navigationBarsPadding().fillMaxWidth().height(68.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            dests.forEach { d ->
                val active = d.key == current
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.clip(RoundedCornerShape(16.dp)).semantics { selected = active; role = Role.Tab }.clickable { onPick(d.key) }.padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (active) Brand.MintSoft else Color.Transparent).padding(horizontal = 16.dp, vertical = 4.dp)) {
                            Icon(if (active) d.on else d.off, null, Modifier.size(24.dp), tint = if (active) Brand.Primary else Brand.Muted)
                            NavBadge(badges[d.key] ?: 0, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp))
                        }
                        Text(d.label, fontSize = 11.sp, color = if (active) Brand.Primary else Brand.Muted, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

/** Marketplace / My Workspace switch. On a dark band (phone) or on white (tablet sidebar). */
@Composable
fun EnvToggle(env: String, onEnv: (String) -> Unit, onDark: Boolean, short: Boolean = false, modifier: Modifier = Modifier) {
    val track = if (onDark) Color.White.copy(alpha = 0.12f) else Brand.Bg
    Row(modifier.clip(RoundedCornerShape(10.dp)).background(track).then(if (onDark) Modifier else Modifier.border(1.dp, Brand.Line, RoundedCornerShape(10.dp))).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(Env.MARKET to "Marketplace", Env.WORK to (if (short) "Workspace" else "My Workspace")).forEach { (k, label) ->
            val on = env == k
            Box(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Color.White else Color.Transparent)
                    .semantics { selected = on; role = Role.Tab }.clickable { if (!on) onEnv(k) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (on) Brand.PrimaryDark else if (onDark) Color.White.copy(alpha = 0.85f) else Brand.Muted)
            }
        }
    }
}

/** The thin deep-green band with the environment switch, shown above the first screen of each environment on phones. */
@Composable
fun EnvBand(env: String, onEnv: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().background(Brand.Deep).statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
        EnvToggle(env, onEnv, onDark = true, modifier = Modifier.fillMaxWidth())
    }
}

/** Tablets: a navigation rail (Medium) or a permanent sidebar with labels (Expanded). The environment switch stays in reach. */
@Composable
fun LsSideNav(env: String, current: String, badges: Map<String, Int>, expanded: Boolean, onPick: (String) -> Unit, onEnv: (String) -> Unit) {
    val dests = destsOf(env)
    if (expanded) {
        Column(Modifier.width(248.dp).fillMaxHeight().background(Color.White).statusBarsPadding().navigationBarsPadding().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LsLogo(34.dp)
                Column {
                    Text("Landlordspaces", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Brand.Ink)
                    Text(if (env == Env.WORK) "My Workspace" else "Real estate marketplace", fontSize = 11.sp, color = Brand.Muted)
                }
            }
            EnvToggle(env, onEnv, onDark = false, short = true, modifier = Modifier.fillMaxWidth())
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                dests.forEach { d ->
                    val on = d.key == current
                    Row(
                        Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(8.dp)).background(if (on) Brand.MintSoft else Color.Transparent)
                            .semantics { selected = on; role = Role.Tab }.clickable { onPick(d.key) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(if (on) d.on else d.off, null, Modifier.size(21.dp), tint = if (on) Brand.Primary else Brand.Muted)
                        Text(d.label, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Brand.PrimaryDark else Brand.Ink, modifier = Modifier.weight(1f))
                        NavBadge(badges[d.key] ?: 0, Modifier)
                    }
                }
            }
        }
    } else {
        Column(Modifier.width(88.dp).fillMaxHeight().background(Color.White).statusBarsPadding().navigationBarsPadding().padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            LsLogo(36.dp)
            dests.forEach { d ->
                val on = d.key == current
                Column(Modifier.width(80.dp).clip(RoundedCornerShape(12.dp)).semantics { selected = on; role = Role.Tab }.clickable { onPick(d.key) }.padding(vertical = 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) Brand.MintSoft else Color.Transparent).padding(horizontal = 16.dp, vertical = 5.dp)) {
                        Icon(if (on) d.on else d.off, null, Modifier.size(22.dp), tint = if (on) Brand.Primary else Brand.Muted)
                        NavBadge(badges[d.key] ?: 0, Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-4).dp))
                    }
                    Text(d.label, fontSize = 11.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Brand.Primary else Brand.Muted, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            val other = if (env == Env.WORK) Env.MARKET else Env.WORK
            Column(Modifier.width(80.dp).clip(RoundedCornerShape(12.dp)).clickable { onEnv(other) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(44.dp, 32.dp).clip(RoundedCornerShape(8.dp)).border(1.dp, Brand.Line, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.SwapHoriz, null, Modifier.size(20.dp), tint = Brand.Muted)
                }
                Text(if (env == Env.WORK) "Market" else "Workspace", fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Brand.Muted, maxLines = 1)
            }
        }
    }
}
