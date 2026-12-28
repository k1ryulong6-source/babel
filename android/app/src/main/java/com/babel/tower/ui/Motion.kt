package com.babel.tower.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * What moves on top of the pages: bricks that fly to where they are laid, sparks, shards and dust, and how an answer
 * tile takes a right or a wrong answer. Everything sits on the art grid (half an art px of u) and moves in hard pixels.
 */

/** Flying bricks and particles over the whole screen; positions are in root px. */
class Fx {
    private class Bit(var x: Float, var y: Float, var vx: Float, var vy: Float, val g: Float, val life: Float, val kind: Int, val c: Color, val s: Float, var t: Float = 0f)
    private class Fly(val a: Offset, val b: Offset, val lift: Float, val w0: Float, val w1: Float, val h1: Float, val col: List<Color>, val dur: Float, val done: () -> Unit, var t: Float)

    private val bits = ArrayList<Bit>()
    private val flies = ArrayList<Fly>()
    private val rnd = Random(4)
    internal var live by mutableStateOf(false)
    internal var tick by mutableIntStateOf(0)
    /** Device px per art px, set by the layer. */
    var u = 4f

    /** Four-point sparks thrown out of a box of [size] around [at] (px). */
    fun sparks(at: Offset, size: Size, colors: List<Color>, n: Int = 14) = repeat(n) {
        val e = rnd.nextFloat() * 2 - 1; val top = rnd.nextBoolean()
        val x = at.x + e * size.width / 2; val y = at.y + (if (top) -1 else 1) * size.height / 2 * (.7f + .3f * rnd.nextFloat())
        bits += Bit(x, y, e * 34 * u, ((if (top) -52f else 14f) - rnd.nextFloat() * 26) * u, 70f * u, .42f + rnd.nextFloat() * .32f, 0, colors[it % colors.size], if (rnd.nextFloat() < .35f) 2f else 1f)
        live = true
    }

    /** Broken bits of glaze falling out of a tile. */
    fun shards(at: Offset, size: Size, colors: List<Color>, n: Int = 14) = repeat(n) {
        bits += Bit(at.x + (rnd.nextFloat() - .5f) * size.width * .8f, at.y + (rnd.nextFloat() - .2f) * size.height * .6f, (rnd.nextFloat() - .5f) * 60 * u, (-20 - rnd.nextFloat() * 40) * u, 260f * u, .45f + rnd.nextFloat() * .3f, 1, colors[it % colors.size], if (rnd.nextFloat() < .4f) 3.5f else 2.5f)
        live = true
    }

    /** Dust kicked up where something lands. */
    fun dust(at: Offset, width: Float, n: Int = 10) = repeat(n) {
        val e = rnd.nextFloat() * 2 - 1
        bits += Bit(at.x + e * width / 2, at.y, e * 22 * u, (-3 - rnd.nextFloat() * 9) * u, 8f * u, .34f + rnd.nextFloat() * .2f, 2, if (it % 3 == 0) Color(0xFFFFF6E0) else Color(0xFFEBD3B0), 2f + rnd.nextInt(2))
        live = true
    }

    /**
     * A brick flies from [a] to [b] in an arc, [w0] art px wide at the start and [w1] x [h1] where it lands, with
     * two after-images and sparks behind it.
     */
    fun fly(a: Offset, b: Offset, col: List<Color>, ms: Int = 460, wait: Int = 0, w0: Float = 18f, w1: Float = 10f, h1: Float = 5f, lift: Float = 30f, done: () -> Unit = {}) {
        flies += Fly(a, b, lift * u, w0, w1, h1, col, ms / 1000f, done, -wait / 1000f)
        live = true
    }

    internal fun step(dt: Float) {
        val it = bits.iterator()
        while (it.hasNext()) {
            val p = it.next(); p.t += dt
            if (p.t >= p.life) { it.remove(); continue }
            p.x += p.vx * dt; p.y += p.vy * dt; p.vy += p.g * dt; p.vx *= (1 - 1.6f * dt).coerceAtLeast(0f)
        }
        val landed = ArrayList<Fly>()
        for (f in flies) {
            f.t += dt
            if (f.t >= f.dur) landed += f
            else if (f.t > 0 && rnd.nextFloat() < dt * 45) { val p = pos(f, f.t / f.dur); bits += Bit(p.x, p.y, (rnd.nextFloat() - .5f) * 16 * u, 6 * u, 20 * u, .3f, 0, if (rnd.nextBoolean()) Color(0xFFFFE27A) else Color.White, 1f) }
        }
        flies.removeAll(landed.toSet())
        landed.forEach { f -> f.done() }
        if (bits.isEmpty() && flies.isEmpty()) live = false
        tick++
    }

    private fun pos(f: Fly, k0: Float): Offset {
        val k = k0.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) * .5f + it * it * .5f }
        val mx = (f.a.x + f.b.x) / 2 + (f.b.x - f.a.x) * .1f; val my = min(f.a.y, f.b.y) - f.lift
        val q = 1 - k
        return Offset(q * q * f.a.x + 2 * q * k * mx + k * k * f.b.x, q * q * f.a.y + 2 * q * k * my + k * k * f.b.y)
    }

    internal fun draw(ds: DrawScope) = with(ds) {
        val h = u / 2
        fun s(v: Float) = (v / h).roundToInt() * h
        fun r(x: Float, y: Float, w: Float, hh: Float, c: Color) = drawRect(c, Offset(s(x), s(y)), Size(max(h, s(w)), max(h, s(hh))))
        for (p in bits) {
            val k = p.t / p.life
            when (p.kind) {
                0 -> {                                           // a spark: cross, then dot
                    val z = p.s * u * (if (k < .55f) 1f else .5f)
                    r(p.x - h / 2, p.y - z, h, 2 * z, p.c); r(p.x - z, p.y - h / 2, 2 * z, h, p.c)
                    if (k < .4f && p.s > 1) r(p.x - u / 2, p.y - u / 2, u, u, Color.White)
                }
                1 -> { val z = p.s * u * (if (k < .7f) 1f else .6f); val a = z * .7f; r(p.x - h, p.y - h, z + 2 * h, a + 2 * h, Color(0xFF7A2E3A)); r(p.x, p.y, z, a, p.c); r(p.x, p.y, z, h, Color.White.copy(alpha = .6f)) }
                else -> { val z = p.s * u * (1 - k * .75f); r(p.x - z / 2, p.y - z * .35f, z, z * .7f, p.c); r(p.x - z * .35f, p.y - z / 2, z * .7f, z, p.c) }
            }
        }
        for (f in flies) if (f.t > 0) for (j in 2 downTo 0) {
            val k = f.t / f.dur - j * .055f
            if (k < 0) continue
            val o = pos(f, k)
            val w = (f.w0 + (f.w1 - f.w0) * k) * u; val hh = max(f.h1, f.w0 / 2 + (f.h1 - f.w0 / 2) * k) * u
            val x = o.x - w / 2; val y = o.y - hh / 2
            if (j > 0) { r(x + j * u, y + j * u / 2, w - 2 * j * u, hh - j * u, f.col[0].copy(alpha = if (j == 1) .5f else .28f)); continue }
            r(x - h, y - h, w + u, hh + u, C.Out)
            r(x, y, w, hh, f.col[1]); r(x, y, w, u / 2, f.col[0]); r(x, y + hh - u, w, u, f.col[2])
            val g = ((f.t * 5) % 1f) * w                        // a glint runs along it
            r(x + g * .8f, y, u, hh, Color.White.copy(alpha = .55f))
        }
    }
}

val LocalFx = staticCompositionLocalOf { Fx() }

@Composable
fun FxLayer(fx: Fx) {
    fx.u = LocalU.current
    LaunchedEffect(fx.live) {
        if (!fx.live) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (fx.live) withFrameNanos { n -> fx.step(((n - last) / 1e9f).coerceIn(0f, .05f)); last = n }
    }
    if (fx.live) Canvas(Modifier.fillMaxSize()) { fx.tick; fx.draw(this) }
}

val SPARK_OK = listOf(Color(0xFFFFE27A), Color.White, Color(0xFFB8F0A0), Color(0xFFFFF6D0))
val SHARD_BAD = listOf(Color(0xFFE8796A), Color(0xFFF7B2A0), Color(0xFFC2504A), Color(0xFFFFE0D0))

/** How an answer tile takes its verdict: [shown] is the state to draw, [p] runs 0..1 while it reacts. */
class AnswerFx internal constructor(val shown: Int, val p: Float)

private const val REACT = 640

/** [state] 0 open, 1 right, 2 picked wrong, 3 other. [late]: the right answer lights up only after the wrong one has cracked. */
@Composable
fun rememberAnswerFx(state: Int, late: Boolean = false): AnswerFx {
    var shown by remember { mutableIntStateOf(state) }
    val a = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == shown) return@LaunchedEffect
        if (late && state == 1) delay(330)
        shown = state
        if (state == 1 || state == 2) { a.snapTo(0f); a.animateTo(1f, tween(REACT, easing = LinearEasing)) } else a.snapTo(1f)
    }
    return AnswerFx(shown, a.value)
}

/** Right: the tile hops and a gleam runs over the wet glaze. Wrong: it shakes and a crack runs down and forks. */
fun Modifier.answerFx(fx: AnswerFx, seed: Int, at: Float = .74f): Modifier = composed {
    val u = LocalU.current
    graphicsLayer {
        val h = u / 2
        when (fx.shown) {
            1 -> if (fx.p < .42f) {
                val k = fx.p / .42f
                val b = sin(k * PI).toFloat()
                translationY = -((b * 5f * u) / h).roundToInt() * h
                val q = if (k < .2f) -.03f * (k / .2f) else .035f * b
                scaleX = 1 - q * .4f; scaleY = 1 + q
            }
            2 -> if (fx.p < .5f) translationX = ((sin(fx.p * 58.0) * (1 - fx.p / .5f) * 4 * u) / h).roundToInt() * h
        }
        alpha = if (fx.shown == 3) .58f else 1f
    }.drawWithContent {
        drawContent()
        if (fx.shown == 1 && fx.p < 1f) gleam(u, ((fx.p - .12f) / .62f))
        if (fx.shown == 2) crack(u, seed, at, (fx.p / .42f).coerceAtMost(1f))
    }
}

/** A slanted band of light crossing a tile, k 0..1. */
fun ContentDrawScope.gleam(u: Float, k: Float, a: Float = .62f) {
    if (k <= 0f || k >= 1f) return
    val span = size.width + size.height + 20 * u
    val x0 = k * span - 16 * u
    clipRect(1.5f * u, 1.5f * u, size.width - 1.5f * u, size.height - 4f * u) {
        var y = 0f
        while (y < size.height) {
            val x = floor((x0 - y * .7f) / u) * u
            drawRect(Color.White.copy(alpha = a), Offset(x, y), Size(8 * u, u))
            drawRect(Color.White.copy(alpha = a * .55f), Offset(x + 10 * u, y), Size(2.5f * u, u))
            y += u
        }
    }
}

/** A crack from the tile's top edge, [k] of its way down; it forks a third of the way. Dark with a pale lip. */
fun DrawScope.crack(u: Float, seed: Int, at: Float, k: Float, dark: Color = Color(0xFF3A2030), lip: Color = Color(0xCCFFF2D2), bottom: Float = 5f, wide: Boolean = false) {
    val h = u / 2
    val rows = ((size.height - bottom * u) / h).toInt()
    val end = (rows * k).toInt()
    val r = java.util.Random(seed.toLong())
    var x = size.width * at / h; var dir = 1
    var fx = 0f; var fork = -1; var run = 1; val r2 = java.util.Random(seed * 7L + 5)
    for (y in 2 until rows) {
        if (y % 5 == 0) dir = if (r.nextInt(3) == 0) dir else -dir
        if (r.nextInt(3) > 0) x += dir * (.5f + r.nextFloat() * .7f)
        if (y == rows / 3) { fork = y; fx = x }
        if (y > end) break
        val w = if (wide || y < rows / 2) 3 else 2
        drawRect(lip, Offset(floor(x + w) * h, y * h), Size(h, h))
        drawRect(dark, Offset(floor(x) * h, y * h), Size(w * h, h))
        if (fork >= 0 && y < rows * .74f) { if ((y - fork) % 4 == 0) run = r2.nextInt(3); val dx = when (run) { 0 -> 0f; 1 -> .8f; else -> 1.9f }; fx -= dx; drawRect(dark, Offset(floor(fx) * h, y * h), Size(max(2f, dx + 1) * h, h)) }
    }
}

/** Comes up into place [i] beats after the page: a short rise with a small bounce. */
fun Modifier.arrive(i: Int, wait: Int = 0, from: Float = 9f): Modifier = composed {
    val u = LocalU.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay((wait + i * 55).toLong()); a.animateTo(1f, spring(dampingRatio = .62f, stiffness = 520f)) }
    graphicsLayer { translationY = ((1 - a.value) * from * 2).roundToInt() * u / 2; alpha = if (a.value > .02f) 1f else 0f }
}

/** Pops up in place [i] beats after the page. */
fun Modifier.popIn(i: Int, wait: Int = 0): Modifier = composed {
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay((wait + i * 60).toLong()); a.animateTo(1f, spring(dampingRatio = .5f, stiffness = 620f)) }
    graphicsLayer { val z = .4f + .6f * a.value; scaleX = z; scaleY = z; alpha = if (a.value > .02f) 1f else 0f }
}

/** Dropped onto the bench from above: falls, thuds, settles. */
fun Modifier.dropIn(height: Float = 46f, onLand: () -> Unit = {}): Modifier = composed {
    val u = LocalU.current
    val a = remember { Animatable(0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(230, easing = { it * it })); onLand(); a.animateTo(2f, tween(190, easing = LinearEasing)) }
    graphicsLayer {
        val v = a.value
        val y = if (v < 1) -(1 - v) * height else -sin((v - 1) * PI).toFloat() * 2.5f
        translationY = (y * 2).roundToInt() * u / 2; alpha = if (v > .02f) 1f else 0f
    }
}

/** Slides in from the side the page was turned to ([dir] 1 forward, -1 back). */
fun Modifier.turnIn(dir: Int): Modifier = composed {
    val u = LocalU.current
    val a = remember { Animatable(if (dir == 0) 1f else 0f) }
    LaunchedEffect(Unit) { a.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
    graphicsLayer { translationX = ((1 - a.value) * dir * 60 * 2).roundToInt() * u / 2; alpha = if (a.value > .02f) 1f else 0f }
}

/** Counts up to [n] once it is shown. */
@Composable
fun countUp(n: Int, wait: Int = 0, ms: Int = 620): Int {
    val a = remember { Animatable(0f) }
    LaunchedEffect(n) { delay(wait.toLong()); a.animateTo(n.toFloat(), tween(ms, easing = FastOutSlowInEasing)) }
    return a.value.roundToInt()
}

/** Every few seconds a gleam crosses the page's main button. */
fun Modifier.gleaming(every: Int = 4200): Modifier = composed {
    val u = LocalU.current
    val t = rememberMillis()
    drawWithContent { drawContent(); gleam(u, ((t % every) - 600) / 700f, .34f) }
}
