package com.landlordspaces.app

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat

/** Landlordspaces brand: the website's design tokens (public/css/tokens.css) are the source of truth. Teal from the logo, golden accent used sparingly. */
object Brand {
    val Deep = Color(0xFF08403C)        // --ls-brand-deep
    val Forest = Color(0xFF0B5953)      // --ls-brand-hover
    val Primary = Color(0xFF0F766E)     // --ls-brand (official teal)
    val PrimaryDark = Color(0xFF0B5953) // --ls-brand-hover
    val Mint = Color(0xFF5EEAD4)        // light teal for text and icons on deep green
    val MintSoft = Color(0xFFE6F4F2)    // --ls-brand-tint
    val Gold = Color(0xFFF59E0B)        // --ls-accent
    val Bg = Color(0xFFF6F8F8)          // --ls-surface-alt
    val Card = Color.White
    val Ink = Color(0xFF0F172A)         // --ls-text
    val Muted = Color(0xFF5A6A80)       // --ls-text-muted
    val Line = Color(0xFFE2E8EE)        // --ls-border
    val Danger = Color(0xFFB91C1C)      // --ls-danger
    val Violet = Color(0xFF7C5CE0)
    val Success = Color(0xFF15803D)     // --ls-success
    val SuccessSoft = Color(0xFFDCFCE7)
    val Warn = Color(0xFFB45309)        // --ls-warning
    val WarnSoft = Color(0xFFFEF3C7)

    val Hero = Brush.verticalGradient(listOf(Color(0xFF08403C), Color(0xFF0B5953), Color(0xFF08403C)))
    val Header = Brush.horizontalGradient(listOf(Color(0xFF08403C), Color(0xFF0B5953)))
    val Cta = Brush.horizontalGradient(listOf(Color(0xFF0F766E), Color(0xFF0D9488)))
    val Scrim = Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))
}

private val LsTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

private val LsShapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(14.dp), large = RoundedCornerShape(20.dp),
)

@Composable
fun LsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Brand.Primary, onPrimary = Color.White, secondary = Brand.Mint, onSecondary = Brand.Deep,
            background = Brand.Bg, onBackground = Brand.Ink, surface = Brand.Card, onSurface = Brand.Ink,
            surfaceVariant = Brand.MintSoft, outline = Brand.Line, error = Brand.Danger,
        ),
        typography = LsTypography, shapes = LsShapes, content = content,
    )
}

/** Light icons on green screens, dark icons on white ones. */
/** v3.30.19: how many dark bars (offline, important notice) are at the very top; the phone's clock and icons are white while one is. */
val topBars = androidx.compose.runtime.mutableIntStateOf(0)
@Composable
fun DarkTopBar() {
    androidx.compose.runtime.DisposableEffect(Unit) { topBars.intValue += 1; onDispose { topBars.intValue -= 1 } }
}

@Composable
fun StatusBar(darkBackground: Boolean) {
    val view = LocalView.current
    val under = topBars.intValue > 0
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = !darkBackground && !under
    }
}
