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
import androidx.compose.ui.graphics.BlendMode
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
import kotlin.math.sin
import kotlin.math.sqrt

// v8 materials: wood, brass, outline (graded to dusk like the scene)
private fun dc(hex: Long) = Color(duskGrade(hex.toInt()))
private val WD = listOf(0xFFFFE0A8, 0xFFF2C27E, 0xFFD9A066, 0xFFB9814E, 0xFF8E5A36, 0xFF6A3E2C).map { dc(it) }
private val BRASS = listOf(0xFFFFF1A8, 0xFFFFD45A, 0xFFE0A436, 0xFFA8702A).map { dc(it) }
private val OL = dc(0xFF4A2A48)
private val DUST = listOf(Color(0xFFD9AE9A), Color(0xFFF2D6B4), Color(0xFFFFF4DA))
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
    /** A round puff of dust, lit from the upper left, in half-unit rows. */
    fun puff(x: Float, y: Float, r: Float) {
        for ((d, q, c) in listOf(Triple(0f, 1f, DUST[0]), Triple(-.12f, .84f, DUST[1]), Triple(-.26f, .5f, DUST[2]))) {
            val R = r * q; var j = -R
            while (j <= R) { val w = sqrt(max(0f, R * R - j * j)); r(x + d * r - w, y + d * r + j, 2 * w, .5f, c); j += .5f }
        }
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
    const val SHUT = 0.30f    // the two leaves meet
    const val LOCK = 0.40f    // the bounce is over; a gleam runs over the crest
    const val SWAP = 0.50f    // page swapped behind the closed gate
    const val OPEN = 0.56f    // leaves start to part
}

private fun seg01(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)

/** What blows out of the gate when it opens: cherry petals, orange blossom and leaves, autumn leaves. */
private val PETALS = mapOf(
    "ja" to listOf(0xFFFFD6DE, 0xFFFFB3C4, 0xFFF28CA8, 0xFFFFF0F0), "es" to listOf(0xFFFFF6E0, 0xFFFFC65A, 0xFFF08A3A, 0xFF8FB05A), "en" to listOf(0xFFF2B04A, 0xFFD9703A, 0xFFB84A3A, 0xFFE8D27A),
).mapValues { (_, v) -> v.map { Color(it) } }

/**
 * Page change: the two leaves of the language's gate (gate.py) drop and rise on their chains, faster and faster,
 * and slam: the seam throws dust, everything jolts, the hanging plaque with the destination swings, a gleam runs
 * over the crest that locks them. The page is swapped behind them; then they pull apart, evening light bursts
 * out of the seam and petals blow through.
 */
@Composable
fun GateSwap(p: Float, lang: String, label: String, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val top = drawable("w_gate_t_$lang")
    val bot = drawable("w_gate_b_$lang")
    val glow = drawable("w_ball")
    val tm = rememberTextMeasurer()
    val style = pixelStyle(22f, C.Ink)
    Box(Modifier.fillMaxSize()) {
        if (p < Gate.SWAP) old() else new()
        Canvas(Modifier.fillMaxSize()) {
            val opening = p >= Gate.OPEN
            val c = when {
                p < Gate.SHUT -> seg01(p, 0f, Gate.SHUT).let { it * it * (.35f + .65f * it) }
                !opening -> 1f
                // they lean in for a moment before they go
                else -> seg01(p, Gate.OPEN, 1f).let { t -> 1f - (if (t < .12f) 0f else ((t - .12f) / .88f).let { it * it * (3 - 2 * it) }) }
            }
            if (c <= 0f) return@Canvas
            val wu = size.width / 195f
            val pen = WorldPen(this, wu)
            val Hw = size.height / wu
            val half = floor(Hw / 2 - 6)
            val hit = (p - Gate.SHUT) / (Gate.LOCK - Gate.SHUT)
            val dy = when { hit < 0 || hit > 1 -> 0f; hit < .25f -> 2.5f; hit < .5f -> -1.5f; hit < .75f -> 1f; else -> 0f }
            val off = ((half + 12) * (1 - c) * 2).roundToInt() / 2f
            val by = half + off + dy                              // top edge of the lower leaf
            val ty = half + 6 - 217 - off + dy                    // top of the upper leaf, its lower edge 6 past the seam
            val edge = ty + 217
            // the page behind falls into the leaves' shadow
            if (off > 1) {
                for ((d, a) in listOf(0f to .34f, 7f to .22f, 15f to .12f)) pen.r(0f, edge + d, 195f, if (d < 7) 7f else 8f, Color(0xFF2A1238).copy(alpha = a))
                for ((d, a) in listOf(5f to .26f, 10f to .13f)) pen.r(0f, by - d, 195f, 5f, Color(0xFF2A1238).copy(alpha = a))
                pen.r(0f, edge, 195f, by - edge, Color(0xFF2A1238).copy(alpha = (.30f * c * 5).roundToInt() / 5f))
            }
            // leaves; tall screens repeat the picture outward
            if (by + 217 < Hw) pen.img(bot, 0f, by + 217 - 40, 195f, 217f)
            pen.img(bot, 0f, by, 195f, 217f)
            if (ty > 0) pen.img(top, 0f, ty - 217 + 50, 195f, 217f)
            pen.img(top, 0f, ty, 195f, 217f)
            // evening light through the parting seam: a hot line, then a flare that fades as the gap grows
            if (opening) {
                val t = seg01(p, Gate.OPEN, Gate.OPEN + .36f)
                val k = if (t < .2f) t / .2f else if (t < .5f) 1f else 1 - (t - .5f) / .5f
                if (k > 0) {
                    for (i in 0 until 5) { val a = (.62f - i * .12f) * k; val hh = 3f + i * 5f; pen.r(0f, edge - hh, 195f, hh, Color(0xFFFFC46A).copy(alpha = a * .55f)); pen.r(0f, by, 195f, hh, Color(0xFFFFC46A).copy(alpha = a * .55f)) }
                    if (off < 16) pen.r(0f, edge - 1, 195f, max(2f, by - edge + 2), Color(0xFFFFF4CC).copy(alpha = k))
                    val R = 118f * (.6f + .4f * k)
                    drawImage(glow, dstOffset = IntOffset(((97.5f - R) * wu).roundToInt(), ((half + 3 - R * .55f) * wu).roundToInt()), dstSize = IntSize((2 * R * wu).roundToInt(), (1.1f * R * wu).roundToInt()), alpha = k * .9f, blendMode = BlendMode.Screen, filterQuality = FilterQuality.None)
                }
            }
            // a gleam runs over the crest while it locks
            seg01(p, Gate.LOCK - .02f, Gate.OPEN).let { t ->
                if (t > 0 && t < 1) {
                    val cy = half + 6f
                    var y = -21f
                    while (y <= 21f) {
                        val w = sqrt(max(0f, 21.5f * 21.5f - y * y)); val x = -34 + 68 * t - y * .5f
                        val a0 = max(-w, x); val a1 = minOf(w, x + 7); val b0 = max(-w, x + 9); val b1 = minOf(w, x + 11)
                        if (a1 > a0) pen.r(97.5f + a0, cy + y, a1 - a0, .5f, Color.White.copy(alpha = .62f)); if (b1 > b0) pen.r(97.5f + b0, cy + y, b1 - b0, .5f, Color.White.copy(alpha = .4f))
                        y += .5f
                    }
                }
            }
            // the destination plaque on two chains; it swings when the leaves slam and when they pull away
            if (label.isNotEmpty()) {
                val lay = tm.measure(label, style)
                val tw = lay.size.width / wu + 22
                val sw = when {
                    p >= Gate.OPEN -> seg01(p, Gate.OPEN, 1f).let { sin(it * 9f) * 5f * (1 - it) }
                    p >= Gate.SHUT -> seg01(p, Gate.SHUT, Gate.OPEN).let { sin(it * 11f) * 6f * (1 - it) }
                    else -> -sin(p / Gate.SHUT * 3.1f) * 2f
                }
                val px = floor(97.5f - tw / 2 + sw); val py = ty + 118
                val ph = lay.size.height / wu + 11
                for ((x0, x1) in listOf(97.5f - tw / 2 + 9 to px + 9, 97.5f + tw / 2 - 11 to px + tw - 11)) {
                    pen.r(x0 - 2, py - 27, 6f, 5f, OL); pen.r(x0 - 1.5f, py - 26.5f, 5f, 4f, BRASS[2]); pen.r(x0 - 1.5f, py - 26.5f, 5f, 1f, BRASS[0])
                    for (i in 0..5) { val k = i / 5f; val x = x0 + (x1 - x0) * k; val y = py - 22 + 22 * k; pen.r(x - .5f, y - .5f, 3f, 4f, OL); pen.r(x, y, 2f, 3f, if (i % 2 == 0) BRASS[1] else BRASS[2]) }
                }
                pen.r(px + 3, py + 4, tw, ph, Color(0xFF2A1238).copy(alpha = .38f))
                pen.r(px - 1, py, tw + 2, ph, OL); pen.r(px, py - 1, tw, ph + 2, OL)
                pen.r(px, py, tw, ph, WD[4]); pen.r(px, py, tw, 1f, WD[1]); pen.r(px, py, 1f, ph, WD[2]); pen.r(px, py + ph - 1.5f, tw, 1.5f, WD[5])
                pen.r(px + 3, py + 3, tw - 6, ph - 6, OL); pen.r(px + 3.5f, py + 3.5f, tw - 7, ph - 7, Color(0xFFFFF1D2)); pen.r(px + 3.5f, py + 3.5f, tw - 7, 1f, Color.White); pen.r(px + 3.5f, py + ph - 6, tw - 7, 2f, Color(0xFFEBCB9A))
                for (x in listOf(px + 1, px + tw - 2.5f)) for (y in listOf(py + 1.5f, py + ph - 3.5f)) { pen.r(x, y, 1.5f, 1.5f, BRASS[1]); pen.r(x, y, .5f, .5f, BRASS[0]) }
                drawText(lay, topLeft = Offset(((px + 11) * wu).roundToInt().toFloat(), ((py + 5f) * wu).roundToInt().toFloat()))
            }
            // dust rolls out of the seam when the leaves meet: round puffs that swell, drift and thin out
            if (p in Gate.SHUT..(Gate.SHUT + 0.3f)) {
                val t = seg01(p, Gate.SHUT, Gate.SHUT + 0.3f)
                val rnd = java.util.Random(5)
                // billows: a big puff with smaller ones leaning on it, larger towards the walls
                repeat(12) { i ->
                    val side = if (i % 2 == 0) -1 else 1
                    val bx = 6 + i * 16.6f + rnd.nextFloat() * 9; val sp = .55f + rnd.nextFloat() * .7f
                    val big = (5.5f + abs(bx - 97) / 97 * 5f + rnd.nextFloat() * 2.5f) * (if (t < .22f) .45f + t * 2.5f else 1 - (t - .22f) / .78f)
                    val e = 1 - (1 - t) * (1 - t)
                    val cx = bx + (bx - 97) * .16f * e; val cy = half + 6 + side * (3 + 22 * sp * e)
                    for ((ox, oy, q) in listOf(Triple(-.95f, .15f, .62f), Triple(1f, .1f, .7f), Triple(.35f, -.55f, .72f), Triple(0f, 0f, 1f))) if (big * q > .8f) pen.puff(cx + ox * big, cy + side * oy * -big, big * q)
                }
                val chips = java.util.Random(9)
                repeat(18) {
                    val x0 = 10 + chips.nextFloat() * 175; val vx = (chips.nextFloat() - .5f) * 70; val vy = -30 - chips.nextFloat() * 70
                    val q = t * .55f; val y = half + 4 + vy * q + 190 * q * q
                    pen.r(x0 + vx * q, y, 2f, 1.5f, OL); pen.r(x0 + vx * q, y, 1.5f, 1f, if (it % 2 == 0) BRASS[1] else WD[1])
                }
            }
            // petals ride out on the draught
            if (opening) {
                val t = seg01(p, Gate.OPEN + .03f, 1f)
                val rnd = java.util.Random(21); val pal = PETALS[lang] ?: PETALS.getValue("ja")
                repeat(46) { i ->
                    val x0 = rnd.nextFloat() * 195; val born = rnd.nextFloat() * .22f; val sp = .45f + rnd.nextFloat() * .9f; val dir = if (rnd.nextFloat() < .5f) -1 else 1; val ph = rnd.nextFloat() * 6
                    val q = ((t - born) / (1 - born)).coerceIn(0f, 1f)
                    if (q > 0f && q < .98f) {
                        val e = 1 - (1 - q) * (1 - q)
                        val x = x0 + (x0 - 97) * .35f * e + sin(q * 9 + ph) * 5 + 16 * q; val y = half + 6 + dir * 130 * sp * e + 46 * q * q
                        val flat = sin(q * 16 + ph) ; val col = pal[i % pal.size]
                        val big = if (q < .75f) 1f else .6f
                        if (flat > .3f) { pen.r(x, y, 3f * big, 1.5f, col); pen.r(x + .5f, y - .5f, 2f * big, 2.5f, col) }
                        else if (flat > -.4f) { pen.r(x, y, 2f * big, 2f * big, col); pen.r(x + 1, y + 1, 1.5f * big, 1.5f * big, col) }
                        else pen.r(x, y, 2.5f * big, .5f, col)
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
