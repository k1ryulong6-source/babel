package com.babel.tower.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.data.Sound
import com.babel.tower.data.UnitInfo
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** The language whose materials the chrome uses (bricks on the lift plinth, the gate's brick lip). */
val LocalLang = staticCompositionLocalOf { "ja" }

/**
 * The stage (段) of [lang] that the scene shows: the one holding [focus] (default: the next lesson), with the
 * lessons of [done] laid. Earlier stages become the stone tiers under it.
 */
fun stageFor(model: AppModel, lang: String, done: Set<String>, focus: UnitInfo? = null): Stage {
    val info = model.index?.langs?.get(lang) ?: return Stage(lang, 8, emptyList(), 1, 0, emptyList())
    if (info.stages.isEmpty()) return Stage(lang, 8, emptyList(), 1, 0, emptyList())
    // the unit the next lesson builds (carries on from the last lesson laid)
    val next = focus ?: model.next(lang, done)?.first
    var si = if (next == null) info.stages.lastIndex else info.stages.indexOfFirst { s -> s.units.any { it.id == next.id } }
    if (si < 0) si = 0
    val stg = info.stages[si]
    val units = stg.units.take(10)
    val doneList = units.map { u -> (0 until u.n).filter { model.lessonId(u, it) in done }.toSet() }
    val cur = next?.let { n -> units.indexOfFirst { it.id == n.id } }?.takeIf { it >= 0 }?.plus(1) ?: units.size
    val cracks = model.progress.crackedLessons(lang)
    val cracked = units.map { u -> (0 until u.n).filter { model.lessonId(u, it) in cracks && model.lessonId(u, it) in done }.toSet() }
    return Stage(lang, units.size, doneList, cur, si, units.map { it.title }, cracked)
}

@Composable
fun rememberWorld(): TowerWorld {
    val ctx = LocalContext.current
    return remember { TowerWorld(ctx.resources, ctx.packageName) }
}

/**
 * Hosts a [TowerWorld]: runs its frame clock, scales its 390-wide bitmap to the screen width with hard pixels,
 * routes taps / drags to it and lays its signs, speech bubbles and "+1"s on top in the pixel font.
 */
@Composable
fun TowerScene(world: TowerWorld, modifier: Modifier = Modifier) {
    val sfx = LocalSfx.current
    var t by remember { mutableDoubleStateOf(world.now) }
    LaunchedEffect(world) {
        world.onSound = { name -> Sound.entries.firstOrNull { it.key == name }?.let { sfx?.play(it, 0.8f) } }
        val base = world.now
        val start = withFrameMillis { it }
        while (true) withFrameMillis { t = base + (it - start).toDouble() }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wpx = constraints.maxWidth.coerceAtLeast(1)
        val hpx = constraints.maxHeight.coerceAtLeast(1)
        val wh = ceil(hpx.toDouble() * 195 / wpx).toInt().coerceAtLeast(100)
        val bm = remember(wh) { Bitmap.createBitmap(390, wh * 2, Bitmap.Config.ARGB_8888) }
        val img = remember(bm) { bm.asImageBitmap() }
        val s = wpx / 195f
        Canvas(
            Modifier.fillMaxSize().pointerInput(world) {
                awaitEachGesture {
                    val d = awaitFirstDown(requireUnconsumed = false)
                    val k = size.width / 195.0
                    world.down(d.position.y / k)
                    var last = d.position
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == d.id } ?: break
                        last = ch.position
                        if (!ch.pressed) break
                        world.move(ch.position.y / k)
                    }
                    world.up(last.x / k, last.y / k)
                }
            }
        ) {
            world.render(bm, t)
            drawImage(img, srcOffset = IntOffset.Zero, srcSize = IntSize(390, wh * 2), dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.roundToInt(), (wh * 2 * size.width / 390f).roundToInt()), filterQuality = FilterQuality.None)
        }
        // overlays
        val now = t
        for (o in world.overlays.toList()) {
            val age = now - o.t
            when (o.kind) {
                Overlay.SIGN -> {
                    // drops in from the top, bounces, hangs, goes back up (2.4 s, in 40 steps)
                    val k = floor(age / 2400 * 40) / 40
                    val y = when {
                        k < .12 -> -95 + (100) * (k / .12)
                        k < .17 -> 5 - 7.5 * ((k - .12) / .05)
                        k < .21 -> -2.5 + 2.5 * ((k - .17) / .04)
                        k < .86 -> 0.0
                        else -> -95 * ((k - .86) / .14)
                    }
                    Column(
                        Modifier.align(Alignment.TopCenter).layout { m, c ->
                            val p = m.measure(c)
                            layout(p.width, p.height) { p.place(0, ((38 + y) * s).roundToInt()) }
                        }.width(up(120)).frame("wood").padding(horizontal = up(6), vertical = up(6)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(o.a, style = signStyle(17f), textAlign = TextAlign.Center)
                        if (o.b.isNotEmpty()) Text(o.b, style = signStyle(12f), textAlign = TextAlign.Center)
                    }
                }
                Overlay.SAY, Overlay.HOLD -> {
                    val pop = if (age < 180) (0.4 + 0.68 * (age / 108).coerceAtMost(1.0)).let { if (age > 108) 1.08 - 0.08 * ((age - 108) / 72) else it } else 1.0
                    Column(
                        Modifier.layout { m, c ->
                            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                            val cx = o.x * s
                            val x = (cx - p.width / 2f).coerceIn(4 * s, wpx - p.width - 4 * s)
                            val y = (o.y * s - p.height).coerceAtLeast((world.ceiling * s).toFloat())
                            layout(p.width, p.height) { p.placeWithLayer(x.roundToInt(), y.roundToInt()) { scaleX = pop.toFloat(); scaleY = pop.toFloat(); transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f) } }
                        }.widthIn(max = up(135)).frame("cream").padding(start = up(6), end = up(6), top = up(4), bottom = up(5)),
                    ) {
                        Text(o.a, style = pixelStyle(13f))
                        if (o.b.isNotEmpty()) Text(o.b, style = pixelStyle(11f, C.Sub))
                    }
                }
                Overlay.PLUS -> {
                    val k = (age / 1200).coerceIn(0.0, 1.0)
                    val dy = if (k < .7) -20 * (k / .7) else -20 - 6 * ((k - .7) / .3)
                    val alpha = if (k < .7) 1f else (1 - (k - .7) / .3).toFloat()
                    Text(
                        "+1", style = pixelStyle(17f, Color.White.copy(alpha = alpha), shadow = true),
                        modifier = Modifier.layout { m, c ->
                            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                            layout(p.width, p.height) { p.place((o.x * s).roundToInt(), ((o.y + floor(dy)) * s).roundToInt()) }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun signStyle(size: Float) = pixelStyle(size, Color.White).let { st ->
    val u = LocalU.current
    st.copy(shadow = Shadow(Color(0xFF7A4632), Offset(u * 0.75f, u * 0.75f), 0f))
}
