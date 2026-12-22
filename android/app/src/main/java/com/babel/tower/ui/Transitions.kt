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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.data.Sound
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

// v8 materials: wood, brass, outline (graded to dusk like the scene)
private fun dc(hex: Long) = Color(duskGrade(hex.toInt()))
private val WD = listOf(0xFFFFE0A8, 0xFFF2C27E, 0xFFD9A066, 0xFFB9814E, 0xFF8E5A36, 0xFF6A3E2C).map { dc(it) }
private val BRASS = listOf(0xFFFFF1A8, 0xFFFFD45A, 0xFFE0A436, 0xFFA8702A).map { dc(it) }
private val OL = dc(0xFF4A2A48)
private val ROPE = listOf(dc(0xFFE8C890), dc(0xFFC89A5E), dc(0xFFFFF0C8))

/**
 * Draws in world units (195 per screen width) snapped to the 390-wide art grid, like the tower scene.
 * [u] = device px per world unit.
 */
private class WorldPen(val ds: DrawScope, val u: Float) {
    private fun s(v: Float) = (v * 2).roundToInt() * u / 2
    fun r(x: Float, y: Float, w: Float, h: Float, c: Color) {
        if (w <= 0 || h <= 0) return
        val x0 = s(x); val y0 = s(y); val x1 = s(x + w); val y1 = s(y + h)
        ds.drawRect(c, Offset(x0, y0), Size(max(x1 - x0, u / 2), max(y1 - y0, u / 2)))
    }
    fun img(b: ImageBitmap, x: Float, y: Float, w: Float, h: Float) {
        val x0 = s(x).roundToInt(); val y0 = s(y).roundToInt()
        ds.drawImage(b, dstOffset = IntOffset(x0, y0), dstSize = IntSize(s(x + w).roundToInt() - x0, s(y + h).roundToInt() - y0), filterQuality = FilterQuality.None)
    }
}

/**
 * Second-level menus rise from the bottom on a wooden scissor lift (v8): the brick plinth slides in, the
 * scissor arms push the panel up (it overshoots and settles), the wooden beam carries it; closing lowers it again.
 * [content] gets `close(after)`: runs the lowering, then [onClose], then `after`.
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
        sfx?.play(Sound.LiftUp, 0.9f)
        ext.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 260f))
    }
    val close: (() -> Unit) -> Unit = { after ->
        if (!closing) {
            closing = true
            scope.launch {
                sfx?.play(Sound.LiftDown, 0.9f)
                ext.animateTo(0f, tween(210, easing = FastOutLinearInEasing))
                base.animateTo(0f, tween(90, easing = LinearEasing))
                onClose(); after()
            }
        }
    }
    BackHandler { close {} }
    val shown = (base.value * 0.4f + ext.value.coerceIn(0f, 1f) * 0.6f)
    val brick = TowerWorld.BR[LocalLang.current] ?: TowerWorld.BR.getValue("ja")
    Box(Modifier.fillMaxSize()) {
        if (scrim) Box(
            Modifier.fillMaxSize().background(Color(0xFF2A1830).copy(alpha = 0.45f * shown))
                .clickable(remember { MutableInteractionSource() }, indication = null) { close {} }
        )
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            var panelH by remember { mutableIntStateOf(0) }
            val baseH = 22 * u
            val gap = 40 * u
            val baseShift = (1 - base.value) * (baseH + 6 * u)
            val e = ext.value
            val lift = floor((baseH - baseShift + (-(panelH + 8 * u)) * (1 - e) + gap * e) / u) * u
            // scissor arms and guide posts, behind the panel
            Canvas(Modifier.fillMaxSize()) {
                val wu = size.width / 195f
                val pen = WorldPen(this, wu)
                val H = size.height / wu
                val pb = (size.height - lift) / wu           // panel bottom, world units
                val plinth = H - baseH / wu + baseShift / wu
                val h = H - pb
                if (h > 3) {
                    val L = 78f
                    val sh = h / 2
                    val wd = if (sh < L) sqrt(L * L - sh * sh) else 0f
                    val xl = 97.5f - wd / 2; val xr = 97.5f + wd / 2
                    fun arm(x0: Float, y0: Float, x1: Float, y1: Float, back: Boolean) {
                        val n = ceil(max(abs(x1 - x0), abs(y1 - y0)) * 2).toInt().coerceAtLeast(1)
                        for ((o, t, c) in listOf(Triple(-3f, 6f, OL), Triple(-2.5f, 5f, if (back) WD[3] else WD[2]), Triple(-2.5f, 1.5f, if (back) WD[2] else WD[1]), Triple(1.5f, 1f, WD[4])))
                            for (i in 0..n) { val k = i / n.toFloat(); pen.r(x0 + (x1 - x0) * k + o, y0 + (y1 - y0) * k + o, t, t, c) }
                    }
                    for (k in 0 until 2) {
                        val y0 = pb + k * sh; val y1 = y0 + sh
                        arm(xr, y0, xl, y1, true); arm(xl, y0, xr, y1, false)
                        for ((x, y) in listOf(xl to y0, xr to y0, xl to y1, xr to y1, 97.5f to (y0 + y1) / 2)) {
                            pen.r(x - 3.5f, y - 3.5f, 7f, 7f, OL); pen.r(x - 3f, y - 3f, 6f, 6f, BRASS[2]); pen.r(x - 3f, y - 3f, 4f, 4f, BRASS[1])
                            pen.r(x - 2.5f, y - 2.5f, 1.5f, 1.5f, BRASS[0]); pen.r(x - .5f, y - .5f, 1.5f, 1.5f, BRASS[3])
                        }
                    }
                    // wooden guide posts with rope lashings
                    for (cx in listOf(22f, 164f)) {
                        if (pb < plinth) {
                            val l = plinth - pb
                            pen.r(cx, pb, 8f, l, OL); pen.r(cx + .5f, pb, 7f, l, WD[2]); pen.r(cx + 1, pb, 1.5f, l, WD[1]); pen.r(cx + 6, pb, 1f, l, WD[4])
                            var y = pb + 10
                            while (y < plinth) {
                                pen.r(cx - .5f, y, 9f, 4f, OL); pen.r(cx, y + .5f, 8f, 3f, ROPE[0]); pen.r(cx, y + .5f, 8f, 1f, ROPE[2])
                                pen.r(cx + 2, y + .5f, 1f, 3f, ROPE[1]); pen.r(cx + 5, y + .5f, 1f, 3f, ROPE[1]); y += 26
                            }
                        }
                    }
                    // platform beam under the panel
                    pen.r(6f, pb - 2, 183f, 8f, OL); pen.r(6.5f, pb - 1.5f, 182f, 7f, WD[2]); pen.r(6.5f, pb - 1.5f, 182f, 1.5f, WD[1]); pen.r(6.5f, pb + 4, 182f, 1.5f, WD[4])
                    var x = 14f
                    while (x < 186) { pen.r(x, pb + 1, 2f, 2f, BRASS[3]); pen.r(x, pb + 1, 1.5f, 1.5f, BRASS[1]); x += 14 }
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = up(4))
                    .onSizeChanged { panelH = it.height }
                    // hidden until measured: the first frame has no height yet and would show the panel in place
                    .graphicsLayer { translationY = -lift; alpha = if (panelH == 0) 0f else 1f }
                    .frame("pop")
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(start = up(9), end = up(9), top = up(16), bottom = up(10)),
            ) { content(close) }
            // the brick plinth the lift stands on, in front of the panel's lowered position
            Canvas(Modifier.fillMaxSize()) {
                val wu = size.width / 195f
                val pen = WorldPen(this, wu)
                val H = size.height / wu
                val top = H - baseH / wu + baseShift / wu
                val l = H + 40 - top
                pen.r(4f, top - 1, 187f, l + 1, OL); pen.r(5f, top, 185f, l, dc(0xFFF4E2C0))
                var y = top + 1; var row = 0
                while (y < H + 40) {
                    var x = 5f - (row % 2) * 8
                    while (x < 190) {
                        val X = max(5f, x); val w = minOf(x + 15, 190f) - X
                        if (w > 0) { pen.r(X, y, w, 6f, brick[1].toColor()); pen.r(X, y, w, 1f, brick[0].toColor()); pen.r(X, y + 5, w, 1f, brick[2].toColor()) }
                        x += 16
                    }
                    y += 7; row++
                }
            }
        }
    }
}

private fun Int.toColor() = Color(this)

/** Page-change timeline (p 0..1), shared with App for the sound cues. */
object Gate {
    const val SHUT = 0.28f    // the two leaves meet
    const val LOCK = 0.36f    // bounce done, the lamp turns green
    const val SWAP = 0.50f    // page swapped behind the closed gate
    const val OPEN = 0.58f    // leaves start to part
}

private fun seg01(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

/**
 * Page change (v8): two wooden gate leaves on ropes close from top and bottom: planks, Z-braces and brass strap
 * hinges, a lip of the language's bricks along the seam and a brass medallion split between them. A plaque with
 * the destination hangs from the top leaf (pixel font); dust puffs out of the seam when they meet, the lamp turns
 * green, the page is swapped behind them and they part again.
 */
@Composable
fun GateSwap(p: Float, lang: String, label: String, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val top = drawable("w_gate_t_$lang")
    val bot = drawable("w_gate_b_$lang")
    val tm = rememberTextMeasurer()
    val style = pixelStyle(17f, C.Ink)
    Box(Modifier.fillMaxSize()) {
        if (p < Gate.SWAP) old() else new()
        Canvas(Modifier.fillMaxSize()) {
            val c = when {
                p < Gate.SHUT -> seg01(p, 0f, Gate.SHUT).let { it * it }
                p < Gate.OPEN -> 1f
                else -> 1f - seg01(p, Gate.OPEN, 1f).let { it * it * (3 - 2 * it) }
            }
            if (c <= 0f) return@Canvas
            val wu = size.width / 195f
            val pen = WorldPen(this, wu)
            val Hw = size.height / wu
            val half = floor(Hw / 2 - 6)
            val dy = when {
                p in Gate.SHUT..(Gate.SHUT + 0.045f) -> 2f
                p in (Gate.SHUT + 0.045f)..(Gate.SHUT + 0.085f) -> -1f
                else -> 0f
            }
            val off = ((half + 10) * (1 - c)).roundToInt().toFloat()
            // ropes the leaves hang from
            for (x in listOf(22f, 169f)) {
                val y1 = half + 6 - 217 - off + 217 - 2
                var y = 0f
                while (y < minOf(y1, Hw)) { pen.r(x - .5f, y + dy, 4f, 2f, OL); pen.r(x, y + dy, 3f, 2f, if ((y / 2).toInt() % 2 == 1) ROPE[0] else ROPE[1]); y += 2 }
                var y2 = half + off + 2
                while (y2 < Hw) { pen.r(x - .5f, y2 + dy, 4f, 2f, OL); pen.r(x, y2 + dy, 3f, 2f, if ((y2 / 2).toInt() % 2 == 1) ROPE[0] else ROPE[1]); y2 += 2 }
            }
            // bottom leaf (top edge at the seam), repeated downward for tall screens
            var by = half + off + dy
            pen.img(bot, 0f, by, 195f, 217f)
            if (by + 217 < Hw) pen.img(bot, 0f, by + 217 - 40, 195f, 217f)
            // top leaf (bottom edge 6 px past the seam), repeated upward
            val ty = half + 6 - 217 - off + dy
            if (ty > 0) pen.img(top, 0f, ty - 217 + 50, 195f, 217f)
            pen.img(top, 0f, ty, 195f, 217f)
            // the destination plaque
            if (label.isNotEmpty()) {
                val lay = tm.measure(label, style)
                val tw = lay.size.width / wu + 20
                val px = floor(97.5f - tw / 2)
                val py = ty + 128
                for (cx in listOf(px + 8, px + tw - 10)) { var y = py - 28; while (y < py) { pen.r(cx - .5f, y, 3f, 3f, OL); pen.r(cx, y + .5f, 2f, 2f, BRASS[1]); y += 3 } }
                val ph = lay.size.height / wu + 8
                pen.r(px - 1, py - 1, tw + 2, ph + 2, OL); pen.r(px, py, tw, ph, dc(0xFFFFF3D6)); pen.r(px, py, tw, 1.5f, Color.White)
                pen.r(px, py + ph - 3, tw, 3f, dc(0xFFE9CFA2)); pen.r(px + 2, py + 2, 2f, 2f, BRASS[2]); pen.r(px + tw - 4, py + 2, 2f, 2f, BRASS[2])
                drawText(lay, topLeft = Offset(((px + 10) * wu).roundToInt().toFloat(), ((py + 3) * wu).roundToInt().toFloat()))
            }
            if (c > 0.98f) {
                val green = p >= Gate.LOCK
                val Y = half - 17 + dy
                pen.r(93f, Y - 1, 10f, 10f, OL)
                pen.r(94f, Y, 8f, 8f, if (green) Color(0xFF5CE07A) else Color(0xFFFF5A50))
                pen.r(95f, Y + 1, 3f, 2f, if (green) Color(0xFFC8FFD0) else Color(0xFFFFC8C0))
                pen.r(94f, Y + 6.5f, 8f, 1.5f, if (green) Color(0xFF2E9A54) else Color(0xFFB8283E))
            }
            // dust out of the seam when the leaves meet
            if (p in Gate.SHUT..(Gate.SHUT + 0.2f)) {
                val t = seg01(p, Gate.SHUT, Gate.SHUT + 0.2f)
                val rnd = java.util.Random(5)
                repeat(26) {
                    val x0 = 10 + rnd.nextFloat() * 175; val y0 = half + 6 + rnd.nextFloat() * 4 - 2
                    val vx = (rnd.nextFloat() - .5f) * 60; val vy = (rnd.nextFloat() - .5f) * 90
                    val s = if (rnd.nextFloat() < .4f) 2f else 1f
                    val life = 1 - t
                    if (life > 0) {
                        val x = x0 + vx * t * .5f; val y = y0 + vy * t * .5f
                        val col = if (life > .5f) dc(0xFFFFF8E8) else dc(0xFFEAD6B4)
                        pen.r(x + .5f, y, s * 1.5f, s * 1.5f + 1, col); pen.r(x, y + .5f, s * 1.5f + 1, s * 1.5f, col)
                    }
                }
            }
        }
    }
}

/** A quick card from the bottom edge (looking a word up while reading): no lift, no scrim, the page stays readable. */
@Composable
fun DockSheet(onClose: () -> Unit, content: @Composable ColumnScope.(close: (after: () -> Unit) -> Unit) -> Unit) {
    val y = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { y.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 700f)) }
    val close: (() -> Unit) -> Unit = { after -> scope.launch { y.animateTo(1f, tween(120)); onClose(); after() } }
    BackHandler { close {} }
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = up(2)).graphicsLayer { translationY = y.value * size.height }
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .frame("pop").padding(start = up(9), end = up(9), top = up(16), bottom = up(9)),
        ) { content(close) }
    }
}
