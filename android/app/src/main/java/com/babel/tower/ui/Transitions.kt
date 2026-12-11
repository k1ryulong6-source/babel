package com.babel.tower.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import com.babel.tower.data.Sound
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private val STEEL = Color(0xFF8E96A8)
private val STEEL_D = Color(0xFF4A4E6E)
private val STEEL_DD = Color(0xFF34324E)
private val CHROME = Color(0xFFDDE2EA)
private val YEL = Color(0xFFF2C230)
private val YEL_D = Color(0xFFC8901E)
private val HAZ = Color(0xFF2A1830)

private fun DrawScope.px(c: Color, x: Float, y: Float, w: Float, h: Float, u: Float) {
    drawRect(c, Offset(floor(x / u) * u, floor(y / u) * u), Size(w, h))
}

private fun DrawScope.stamp(x0: Float, y0: Float, x1: Float, y1: Float, s: Float, c: Color, u: Float) {
    val n = maxOf(1, (hypot(x1 - x0, y1 - y0) / u).toInt())
    for (k in 0..n) { val t = k / n.toFloat(); px(c, x0 + (x1 - x0) * t - s / 2, y0 + (y1 - y0) * t - s / 2, s, s, u) }
}

/**
 * Second-level menus pop up from the bottom on a hydraulic lift: a steel base slides in, two pistons shoot the
 * panel up with a hiss, it overshoots and bounces on the rods, then locks with a clunk. Closing lets the
 * pressure out and the panel sinks back into the base. The pistons stay visible under the open panel.
 * [content] gets `close(after)`: runs the retract animation, then [onClose], then `after`.
 */
@Composable
fun HydraulicSheet(
    onClose: () -> Unit,
    scrim: Boolean = true,
    content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit,
) {
    val u = LocalU.current
    val sfx = LocalSfx.current
    val scope = rememberCoroutineScope()
    val base = remember { Animatable(0f) }
    val ext = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        base.animateTo(1f, tween(110, easing = LinearEasing))
        sfx?.play(Sound.Hiss, 0.8f)
        launch { snapshotFlow { ext.value >= 0.97f }.first { it }; sfx?.play(Sound.Clunk) }
        ext.animateTo(1f, spring(dampingRatio = 0.38f, stiffness = 240f))
    }
    val close: (() -> Unit) -> Unit = { after ->
        if (!closing) {
            closing = true
            scope.launch {
                sfx?.play(Sound.Hiss, 0.5f)
                ext.animateTo(0f, tween(210, easing = FastOutLinearInEasing))
                base.animateTo(0f, tween(90, easing = LinearEasing))
                sfx?.play(Sound.Clunk, 0.6f)
                onClose(); after()
            }
        }
    }
    BackHandler { close {} }
    val shown = (base.value * 0.4f + ext.value.coerceIn(0f, 1f) * 0.6f)
    Box(Modifier.fillMaxSize()) {
        if (scrim) Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * shown))
                .clickable(remember { MutableInteractionSource() }, indication = null) { close {} }
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            var panelH by remember { mutableIntStateOf(0) }
            val baseH = 15 * u
            val gap = 42 * u
            val baseShift = (1 - base.value) * (baseH + 6 * u)
            val e = ext.value
            val lift = floor((baseH - baseShift + (-(panelH + 8 * u)) * (1 - e) + gap * e) / u) * u
            val barrel = 17 * u
            // pistons, behind the panel
            Canvas(Modifier.fillMaxSize()) {
                val H = size.height; val W = size.width
                val baseTop = H - baseH + baseShift
                val panelBottom = H - lift
                val barrelTop = baseTop - barrel
                // scissor lever between the pistons: X arms of fixed length, narrowing as the panel rises
                if (panelBottom < baseTop - 2 * u) {
                    val h = baseTop - panelBottom
                    val L = 84 * u
                    val dx = sqrt((L * L - h * h).coerceAtLeast(64 * u * u))
                    val mid = W / 2
                    for (s in listOf(-1f, 1f)) {
                        val x0 = mid - s * dx / 2; val x1 = mid + s * dx / 2
                        stamp(x0, baseTop, x1, panelBottom + 2 * u, 7 * u, HAZ, u)
                        stamp(x0, baseTop, x1, panelBottom + 2 * u, 5 * u, if (s < 0) YEL else YEL_D, u)
                    }
                    px(HAZ, mid - 3 * u, (baseTop + panelBottom) / 2 - 2 * u, 7 * u, 6 * u, u)
                    px(STEEL, mid - 2 * u, (baseTop + panelBottom) / 2 - u, 5 * u, 4 * u, u)
                }
                for (fx in listOf(0.2f, 0.8f)) {
                    val cx = floor(W * fx / u) * u
                    // rod (chrome) from barrel up to the panel
                    if (panelBottom < barrelTop) {
                        px(HAZ, cx - 3 * u, panelBottom, 7 * u, barrelTop - panelBottom, u)
                        px(CHROME, cx - 2 * u, panelBottom, 5 * u, barrelTop - panelBottom, u)
                        px(Color.White, cx - 2 * u, panelBottom, u, barrelTop - panelBottom, u)
                        px(STEEL, cx + 2 * u, panelBottom, u, barrelTop - panelBottom, u)
                        // clevis bracket bolted under the panel
                        px(HAZ, cx - 8 * u, panelBottom - 2 * u, 17 * u, 7 * u, u)
                        px(YEL, cx - 7 * u, panelBottom - u, 15 * u, 5 * u, u)
                        px(YEL_D, cx - 7 * u, panelBottom + 3 * u, 15 * u, u, u)
                        px(STEEL_D, cx - u, panelBottom + u, 3 * u, 3 * u, u)
                    }
                    // barrel
                    px(HAZ, cx - 7 * u, barrelTop - u, 15 * u, barrel + u, u)
                    px(STEEL_D, cx - 6 * u, barrelTop, 13 * u, barrel, u)
                    px(STEEL, cx - 5 * u, barrelTop, 3 * u, barrel, u)
                    px(YEL, cx - 6 * u, barrelTop, 13 * u, 3 * u, u)
                    px(HAZ, cx - 6 * u, barrelTop + 3 * u, 13 * u, u, u)
                    px(YEL_D, cx - 6 * u, barrelTop + barrel - 4 * u, 13 * u, 2 * u, u)
                    // steam puffs while the pressure moves
                    val moving = (e in 0.02f..0.85f) || (closing && e > 0.05f)
                    if (moving) {
                        val t = (e * 7f) % 1f
                        for (s in listOf(-1, 1)) {
                            val sx = cx + s * (8 + 6 * t) * u
                            val sy = barrelTop + 2 * u - t * 10 * u
                            px(Color.White.copy(alpha = 0.75f * (1 - t)), sx - u, sy, 3 * u, 3 * u, u)
                            px(Color.White.copy(alpha = 0.5f * (1 - t)), sx + s * 3 * u, sy - 3 * u, 2 * u, 2 * u, u)
                        }
                    }
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = up(4))
                    .onSizeChanged { panelH = it.height }
                    .graphicsLayer { translationY = -lift }
                    .pixelPanel()
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(start = up(9), end = up(9), top = up(8), bottom = up(10)),
            ) { content(close) }
            // the base the lift stands on, in front of the panel's lowered position
            Canvas(Modifier.fillMaxSize()) {
                val H = size.height; val W = size.width
                val top = H - baseH + baseShift
                val deep = H + 60 * u
                px(HAZ, 0f, top, W, deep - top, u)
                px(STEEL_D, 0f, top + u, W, deep - top, u)
                px(STEEL, 0f, top + u, W, u, u)
                // hazard band
                var x = -6f * u; var k = 0
                while (x < W) {
                    for (r in 0 until 4) px(if (k % 2 == 0) YEL else HAZ, x + r * u, top + (3 + r) * u, 6 * u, u, u)
                    x += 6 * u; k++
                }
                px(HAZ, 0f, top + 7 * u, W, u, u)
                var rx = 5f * u
                while (rx < W) { px(STEEL, rx, top + 10 * u, u, u, u); rx += 16 * u }
                // pump with a pressure gauge in the middle; hoses to both barrels
                val cx = floor(W / 2 / u) * u
                for (fx in listOf(0.2f, 0.8f)) {
                    val bx = floor(W * fx / u) * u
                    val hy = top - 3 * u
                    val (a, b) = if (bx < cx) bx + 7 * u to cx - 11 * u else cx + 11 * u to bx - 7 * u
                    px(HAZ, a, hy - u, b - a, 4 * u, u); px(Color(0xFF2E2A3C), a, hy, b - a, 2 * u, u)
                }
                px(HAZ, cx - 12 * u, top - 12 * u, 25 * u, 13 * u, u)
                px(YEL, cx - 11 * u, top - 11 * u, 23 * u, 11 * u, u)
                px(YEL_D, cx - 11 * u, top - 3 * u, 23 * u, 2 * u, u)
                px(HAZ, cx - 5 * u, top - 10 * u, 11 * u, 9 * u, u)
                px(Color(0xFFF4EEDC), cx - 4 * u, top - 9 * u, 9 * u, 7 * u, u)
                val ang = -2.6f + 2.2f * e.coerceIn(0f, 1.3f)
                for (r in 0..3) px(Color(0xFFE2584E), cx + cos(ang) * r * u, top - 4 * u + sin(ang) * r * u, u, u, u)
                px(HAZ, cx, top - 4 * u, u, u, u)
            }
        }
    }
}

/** Page change: a short pixel-snapped slide. dir = 1 the new page comes in from the right. */
@Composable
fun PageSlide(p: Float, dir: Int, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val u = LocalU.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat()
        val e = 1 - (1 - p) * (1 - p)
        val step = 2 * u
        val ox = floor(-dir * W * e / step) * step
        val nx = floor(dir * W * (1 - e) / step) * step
        Box(Modifier.fillMaxSize().offset { IntOffset(ox.toInt(), 0) }) { old() }
        Box(Modifier.fillMaxSize().offset { IntOffset(nx.toInt(), 0) }) { new() }
    }
}
