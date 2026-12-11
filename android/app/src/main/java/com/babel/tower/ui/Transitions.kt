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
import androidx.compose.ui.graphics.drawscope.scale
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

/** Page-change timeline (p 0..1), shared with App for the sound cues. */
object Gate {
    const val SHUT = 0.28f    // the two doors meet
    const val LOCK = 0.36f    // recoil done, lock wheels start turning
    const val SWAP = 0.50f    // page swapped behind the closed doors
    const val OPEN = 0.58f    // doors start to part
}

private fun seg01(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

private val DOOR = Color(0xFF575A75)
private val DOOR_D = Color(0xFF44465E)
private val DOOR_L = Color(0xFF6C7090)
private val GREEN = Color(0xFF6CCB5F)
private val RED = Color(0xFFE2584E)

/**
 * Page change: hydraulic blast doors. Two steel doors are driven in from the top and bottom by chrome rams and
 * slam shut with a clang, the lock wheels spin, the lamp turns from red to green and steam jets out of the seam;
 * the page is swapped behind them and the doors slowly part again.
 */
@Composable
fun GateSwap(p: Float, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val u = LocalU.current
    Box(Modifier.fillMaxSize()) {
        if (p < Gate.SWAP) old() else new()
        Canvas(Modifier.fillMaxSize()) {
            val W = size.width; val H = size.height
            fun q(v: Float) = floor(v / u) * u
            // closed fraction: fast ease-in slam, small recoil, hold, slow ease-in-out opening
            val c = when {
                p < Gate.SHUT -> seg01(p, 0f, Gate.SHUT).let { it * it }
                p < Gate.LOCK -> 1f - 0.035f * sin(seg01(p, Gate.SHUT, Gate.LOCK) * 3.1416f)
                p < Gate.OPEN -> 1f
                else -> 1f - seg01(p, Gate.OPEN, 1f).let { it * it * (3 - 2 * it) }
            }
            if (c <= 0f) return@Canvas
            val shake = if (p in Gate.SHUT..Gate.SHUT + 0.05f) (if (((p * 200).toInt()) % 2 == 0) u else -u) else 0f
            val half = q(H / 2)
            val edgeTop = q(half * c) + shake           // bottom edge of the top door
            val edgeBot = H - q((H - half) * c) + shake // top edge of the bottom door
            val spin = when {
                p < Gate.LOCK -> 0f
                p < Gate.SWAP -> seg01(p, Gate.LOCK, Gate.SWAP)
                p < Gate.OPEN -> 1f
                else -> 1f - seg01(p, Gate.OPEN, 0.8f)
            }
            val locked = p >= Gate.LOCK + 0.1f && p < 0.9f

            /** One door. [edge] is its leading edge; [down] = true for the top door (it extends upward from edge). */
            fun door(edge: Float, down: Boolean) {
                val top = if (down) -4 * u else edge
                val bot = if (down) edge else H + 4 * u
                // shadow cast onto the page
                if (down) px(Color.Black.copy(alpha = 0.3f), 0f, edge, W, 4 * u, u) else px(Color.Black.copy(alpha = 0.3f), 0f, edge - 4 * u, W, 4 * u, u)
                px(DOOR, 0f, top, W, bot - top, u)
                // horizontal panel seams counted from the leading edge so they travel with the door
                var k = 1
                while (true) {
                    val y = if (down) edge - (14 + 26 * k) * u else edge + (14 + 26 * k) * u
                    if (y < top - 26 * u || y > bot + 26 * u) break
                    px(DOOR_D, 0f, y, W, u, u); px(DOOR_L, 0f, y + u, W, u, u)
                    for (rx in listOf(10f * u, W - 11 * u)) px(DOOR_D, rx, y - 4 * u, u, u, u)
                    k++
                }
                // side rams: chrome rods running down each door edge
                for (rx in listOf(3f * u, W - 7 * u)) {
                    px(HAZ, rx - u, top, 5 * u, bot - top, u)
                    px(CHROME, rx, top, 3 * u, bot - top, u)
                    px(Color.White, rx, top, u, bot - top, u)
                    // rod end clamp near the leading edge
                    val cy = if (down) edge - 22 * u else edge + 14 * u
                    px(HAZ, rx - 2 * u, cy, 7 * u, 8 * u, u); px(STEEL, rx - u, cy + u, 5 * u, 6 * u, u)
                }
                // leading edge: steel lip + hazard stripe + interlocking teeth
                val lip = if (down) edge - 14 * u else edge
                px(HAZ, 0f, lip, W, 14 * u, u)
                px(DOOR_D, 0f, lip + u, W, 12 * u, u)
                val sy = if (down) lip + 2 * u else lip + 6 * u
                var x = -6f * u; var j = 0
                while (x < W) {
                    for (r in 0 until 6) px(if (j % 2 == 0) YEL else HAZ, x + r * u, sy + r * u, 6 * u, u, u)
                    x += 6 * u; j++
                }
                val ty = if (down) lip + 9 * u else lip + u
                var tx = if (down) 4f * u else 16f * u
                while (tx < W) { px(STEEL_DD, tx, ty, 8 * u, 4 * u, u); px(DOOR_L, tx, ty, 8 * u, u, u); tx += 24 * u }
                // lock wheel
                val wy = if (down) lip - 11 * u else lip + 25 * u
                val wx = q(W / 2)
                for (dy in -10..10) {
                    val hw = sqrt((100 - dy * dy).toFloat()).toInt()
                    px(HAZ, wx - hw * u, wy + dy * u, (2 * hw + 1) * u, u, u)
                }
                for (dy in -9..9) {
                    val hw = sqrt((81 - dy * dy).toFloat()).toInt()
                    px(STEEL, wx - hw * u, wy + dy * u, (2 * hw + 1) * u, u, u)
                }
                for (dy in -6..6) {
                    val hw = sqrt((36 - dy * dy).toFloat()).toInt()
                    px(DOOR_D, wx - hw * u, wy + dy * u, (2 * hw + 1) * u, u, u)
                }
                val ang = spin * 1.5708f + (if (down) 0f else 0.7854f)
                for (s in 0 until 4) {
                    val a = ang + s * 1.5708f
                    for (r in 1..8) px(CHROME, wx + cos(a) * r * u, wy + sin(a) * r * u, u, u, u)
                }
                px(HAZ, wx - u, wy - u, 3 * u, 3 * u, u)
                if (down) {
                    val lamp = if (locked) GREEN else RED
                    px(HAZ, wx - 2 * u, wy - 3 * u, 5 * u, 5 * u, u); px(lamp, wx - u, wy - 2 * u, 3 * u, 3 * u, u)
                    if (locked) px(GREEN.copy(alpha = 0.35f), wx - 5 * u, wy - 6 * u, 11 * u, 2 * u, u)
                }
            }
            door(edgeTop, true)
            door(edgeBot, false)
            // latch bolts across the seam once locked
            if (p > Gate.LOCK && c > 0.98f) {
                val e = seg01(p, Gate.LOCK, Gate.LOCK + 0.08f) * (1 - seg01(p, Gate.OPEN - 0.04f, Gate.OPEN))
                for (bx in listOf(W * 0.25f, W * 0.75f)) {
                    val by = edgeTop - 4 * u
                    val len = 8 * u * e
                    px(HAZ, q(bx) - 3 * u, by, 7 * u, len + 2 * u, u); px(STEEL, q(bx) - 2 * u, by, 5 * u, len + u, u)
                }
            }
            // steam jetting from the seam
            if (p in Gate.SHUT..Gate.OPEN + 0.08f) {
                val t = seg01(p, Gate.SHUT, Gate.OPEN + 0.08f)
                val seam = (edgeTop + edgeBot) / 2
                for (i in 0 until 9) {
                    val bx = W * (0.08f + i * 0.105f)
                    val ph = ((t * 3 + i * 0.37f) % 1f)
                    val dirY = if (i % 2 == 0) -1 else 1
                    val a = (1 - ph) * (1 - t * 0.6f)
                    px(Color.White.copy(alpha = 0.8f * a), bx + (ph * 6 - 3) * u, seam + dirY * (2 + ph * 14) * u, 3 * u, 3 * u, u)
                    px(Color.White.copy(alpha = 0.5f * a), bx + (ph * 9) * u, seam + dirY * (4 + ph * 20) * u, 2 * u, 2 * u, u)
                }
            }
        }
    }
}
