package com.landlordspaces.app

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * v3.17.0: pull down to refresh, Landlordspaces style. As you pull, a small white disc with the house logo slides down while an
 * emerald-to-amber ring fills around it; at full stretch the house gives a little pop and the phone ticks once, so you know
 * letting go will refresh. While loading, the ring turns and the house breathes. It hides as soon as the fresh data is in.
 *   busy: true while the screen is loading (the indicator stays until it is false; at least 0.7 s so it never flickers).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(busy: Boolean, onRefresh: () -> Unit, modifier: Modifier = Modifier.fillMaxSize(), content: @Composable BoxScope.() -> Unit) {
    val state = rememberPullToRefreshState()
    var refreshing by remember { mutableStateOf(false) }
    val busyNow by rememberUpdatedState(busy)
    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        delay(700)
        withTimeoutOrNull(10_000) { snapshotFlow { busyNow }.first { !it } }
        refreshing = false
    }
    PullToRefreshBox(
        isRefreshing = refreshing, onRefresh = { refreshing = true; onRefresh() }, state = state, modifier = modifier,
        indicator = { HouseIndicator(state, refreshing, Modifier.align(Alignment.TopCenter)) },
    ) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HouseIndicator(state: PullToRefreshState, refreshing: Boolean, modifier: Modifier) {
    val f = state.distanceFraction
    val haptic = LocalHapticFeedback.current
    var ticked by remember { mutableStateOf(false) }
    LaunchedEffect(f >= 1f) { if (f >= 1f && !ticked && !refreshing) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); ticked = true } else if (f < 0.6f) ticked = false }
    if (f <= 0f && !refreshing) return
    val spin = rememberInfiniteTransition(label = "ls-refresh")
    val angle by spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    val breath by spin.animateFloat(0.92f, 1.06f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
    val pull = f.coerceIn(0f, 1.6f)
    val y = if (refreshing) 64f else 18f + 58f * minOf(pull, 1f) + 14f * (pull - 1f).coerceAtLeast(0f)
    val pop by animateFloatAsState(if (f >= 1f && !refreshing) 1.12f else 1f, spring(dampingRatio = 0.45f, stiffness = 500f), label = "pop")
    Box(
        modifier.offset(y = y.dp - 24.dp).size(48.dp)
            .graphicsLayer { alpha = if (refreshing) 1f else (pull * 1.6f).coerceAtMost(1f); val s = if (refreshing) breath else 0.7f + 0.3f * minOf(pull, 1f); scaleX = s * pop; scaleY = s * pop }
            .shadow(8.dp, CircleShape).clip(CircleShape).background(Color.White)
            .semantics { contentDescription = if (refreshing) "Refreshing" else if (f >= 1f) "Release to refresh" else "Pull to refresh" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(42.dp)) {
            val sw = 3.2.dp.toPx(); val inset = sw / 2
            val ring = Brush.sweepGradient(listOf(Color(0xFF087D59), Color(0xFF12B886), Color(0xFFF2A900), Color(0xFF087D59)))
            drawArc(Color(0xFFE6ECE9), 0f, 360f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw))
            if (refreshing) drawArc(ring, angle - 90f, 110f, false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
            else drawArc(ring, -90f, 360f * minOf(pull, 1f), false, Offset(inset, inset), Size(size.width - sw, size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
        }
        Image(painterResource(R.drawable.ls_logo), null, Modifier.size(26.dp).graphicsLayer { rotationZ = if (refreshing) 0f else (minOf(pull, 1f) - 1f) * 25f })
    }
}
