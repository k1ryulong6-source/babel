package com.babel.tower.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.R
import com.babel.tower.data.Sound
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.asin
import kotlin.math.floor
import kotlin.math.roundToInt

/** Geometry exported by android/art/export_scene.py (art pixels, 195×422 canvas). */
class SceneData(
    val cur: Int, val fh: Int, val cx: Int,
    val clouds: List<IntArray>,
    val chunks: Map<String, List<List<IntArray>>>,
    val ramps: List<Pair<Int, Int>>,
    val craneX: Int, val craneY0: Int, val hook: Int,
    val brick: Map<String, List<Color>>,
) {
    companion object {
        @Volatile private var cached: SceneData? = null

        fun get(ctx: Context): SceneData = cached ?: load(ctx).also { cached = it }

        private fun ints(e: kotlinx.serialization.json.JsonElement) = e.jsonArray.map { it.jsonPrimitive.int }.toIntArray()

        private fun load(ctx: Context): SceneData {
            val o = Json.parseToJsonElement(ctx.assets.open("scene/scene.json").use { it.readBytes().decodeToString() }).jsonObject
            fun i(k: String, src: JsonObject = o) = (src[k] as JsonPrimitive).int
            val langs = o["langs"]!!.jsonObject
            return SceneData(
                cur = i("cur"), fh = i("fh"), cx = i("cx"),
                clouds = o["clouds"]!!.jsonArray.map { c -> c.jsonObject.let { intArrayOf(i("x", it), i("y", it), i("w", it), i("h", it)) } },
                chunks = langs.mapValues { (_, v) -> v.jsonObject["chunks"]!!.jsonArray.map { ch -> ch.jsonArray.map { ints(it) } } },
                ramps = o["ramps"]!!.jsonArray.map { r -> r.jsonObject.let { i("top", it) to i("R", it) } },
                craneX = i("x", o["crane"]!!.jsonObject), craneY0 = i("y0", o["crane"]!!.jsonObject), hook = i("hook", o["crane"]!!.jsonObject),
                brick = langs.mapValues { (_, v) -> (v.jsonObject["brick"] as JsonArray).map { Color(android.graphics.Color.parseColor(it.jsonPrimitive.content)) } },
            )
        }
    }
}

/** A 10 fps tick for frame-by-frame pixel animation (no easing, as in the art spec). */
@Composable
fun rememberTick(fps: Int = 10): State<Long> = produceState(0L) {
    while (true) { delay(1000L / fps); value++ }
}

private val FLAME = listOf(
    listOf(".y.", "yoy", "oro", ".o."),
    listOf("y..", "oyo", "oro", ".o."),
    listOf("..y", "yoy", "oro", ".o."),
)
private val FLAME_PAL = mapOf('y' to Color(0xFFFFF2A0), 'o' to Color(0xFFFFB43A), 'r' to Color(0xFFFF6A3A))
private val BIRD = listOf(listOf("k...k", ".k.k.", "..k.."), listOf(".....", "kk.kk", "..k.."))
private val ALERT = listOf(".kkkkk.", "kYYkYYk", "kYYkYYk", "kYYYYYk", "kYYkYYk", ".kkkkk.", "...k...")
private val ALERT_PAL = mapOf('k' to C.Out, 'Y' to Color(0xFFFFD34E))

/** State of the "lay a brick" animation: crane lowers the pallet, bricks pop into the wall one by one. */
class BuildAnim {
    var phase by mutableIntStateOf(0)          // 0 idle, 1 lowering, 2 laying, 3 glow, 4 raising, 5 done
    var revealed by mutableIntStateOf(0)
    var hookY by mutableStateOf(0f)
}

@SuppressLint("DiscouragedApi")
@Composable
private fun drawable(name: String): ImageBitmap {
    val ctx = LocalContext.current
    val id = remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName).takeIf { it != 0 } ?: R.drawable.scene_bg }
    return ImageBitmap.imageResource(id)
}

/**
 * The animated outdoor tower. [laid] = lessons laid on the floor under construction (0..6).
 * When [build] is set, the chunk for lesson [laid] is laid with the crane, then [onBuilt] is called.
 */
@Composable
fun TowerScene(
    lang: String,
    laid: Int,
    cracks: Int = 0,
    onCracks: (() -> Unit)? = null,
    build: BuildAnim? = null,
    onBuilt: () -> Unit = {},
    showToday: Boolean = true,
) {
    val ctx = LocalContext.current
    val sd = remember { SceneData.get(ctx) }
    val sfx = LocalSfx.current
    val k = laid.coerceIn(0, 6)
    val bg = drawable("scene_bg")
    val tower = drawable("tower_$lang")
    val top = drawable("top_${lang}_$k")
    val topNext = drawable("top_${lang}_${(k + 1).coerceAtMost(6)}")
    val front = drawable("front_$lang")
    val sprites = drawable("sprites")
    val cloudImgs = (0 until sd.clouds.size).map { drawable("cloud_$it") }
    val tick by rememberTick()
    val chunk = sd.chunks[lang]?.getOrNull(k).orEmpty()
    val brickCol = sd.brick[lang] ?: C.Brick

    if (build != null) {
        LaunchedEffect(build) {
            if (build.phase != 0) return@LaunchedEffect
            build.hookY = sd.hook.toFloat()
            val front0 = chunk.firstOrNull()?.get(1)?.toFloat() ?: (sd.cur + 20f)
            val target = (front0 - 14f).coerceAtLeast(sd.hook.toFloat())
            build.phase = 1
            while (build.hookY < target) { build.hookY += 2f; delay(40) }
            build.phase = 2
            for (i in chunk.indices) {
                build.revealed = i + 1
                if (i % 2 == 0) sfx?.play(Sound.Brick, 0.7f)
                delay(55)
            }
            build.phase = 3
            sfx?.play(Sound.Laid)
            delay(900)
            build.phase = 4
            while (build.hookY > sd.hook) { build.hookY -= 2f; delay(30) }
            build.phase = 5
            onBuilt()
        }
    }
    val alertBox = remember { floatArrayOf(74f, 186f, 14f, 14f) }

    Box(Modifier.fillMaxSize().background(C.Grass)) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(cracks) {
                if (onCracks != null && cracks > 0) detectTapGestures { p ->
                    val s = size.width / 195f
                    val ax = p.x / s; val ay = p.y / s
                    if (ax in (alertBox[0] - 8)..(alertBox[0] + 16) && ay in (alertBox[1] - 8)..(alertBox[1] + 18)) onCracks()
                }
            }
        ) {
            val s = size.width / 195f
            fun img(b: ImageBitmap, x: Float, y: Float) = drawImage(
                b, dstOffset = IntOffset((x * s).roundToInt(), (y * s).roundToInt()),
                dstSize = IntSize((b.width * s).roundToInt(), (b.height * s).roundToInt()), filterQuality = FilterQuality.None,
            )
            fun part(b: ImageBitmap, r: IntArray, dy: Float = 0f) = drawImage(
                b, srcOffset = IntOffset(r[0], r[1]), srcSize = IntSize(r[2], r[3]),
                dstOffset = IntOffset((r[0] * s).roundToInt(), ((r[1] + dy) * s).roundToInt()),
                dstSize = IntSize((r[2] * s).roundToInt(), (r[3] * s).roundToInt()), filterQuality = FilterQuality.None,
            )
            fun px(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(floor(x) * s, floor(y) * s), Size(w * s, h * s))
            fun map(rows: List<String>, pal: Map<Char, Color>, x: Float, y: Float) {
                rows.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> pal[ch]?.let { px(x + i, y + j, 1f, 1f, it) } } }
            }
            fun chibi(col: Int, row: Int, x: Float, feet: Float, flip: Boolean = false) {
                val dst = IntOffset(((x - 4) * s).roundToInt(), ((feet - 9) * s).roundToInt())
                val sz = IntSize((9 * s).roundToInt(), (11 * s).roundToInt())
                val draw: DrawScope.() -> Unit = {
                    drawImage(sprites, IntOffset(col * 9, row * 11), IntSize(9, 11), dst, sz, filterQuality = FilterQuality.None)
                }
                if (flip) scale(-1f, 1f, pivot = Offset(x * s, feet * s)) { draw() } else draw()
            }

            img(bg, 0f, 0f)
            // clouds drift right, wrapping around
            sd.clouds.forEachIndexed { i, c ->
                val speed = 0.5f + 0.25f * i
                val span = 195f + c[2]
                val x = ((c[0] + tick * speed / 10f + c[2]) % span) - c[2]
                img(cloudImgs[i], floor(x), c[1].toFloat())
            }
            // two birds flapping across
            for (b in 0 until 2) {
                val x = ((tick * (1.2f + b * 0.5f) / 2f + b * 90) % 260f) - 30f
                val y = 100f + b * 14f + if ((tick / 6) % 2 == 0L) 0f else 1f
                map(BIRD[((tick / 2 + b) % 2).toInt()], mapOf('k' to C.Out), floor(x), y)
            }
            img(tower, 0f, 0f)
            // people walking up the spiral ramps
            sd.ramps.forEachIndexed { fi, (rt, R) ->
                if (fi == 0 || rt + 30 > 422) return@forEachIndexed
                val x0 = sd.cx - R + 8f
                val range = 2f * R - 16f
                val x = x0 + ((tick / 2f + fi * 37f) % range)
                val u = ((x + 0.5f - sd.cx) / R).coerceIn(-0.999f, 0.999f)
                val feet = floor(rt + 33 - (asin(u) + 1f) * 14f) - 6f
                chibi(((tick / 3) % 2).toInt(), fi % 5, floor(x), feet)
            }
            img(top, 0f, 0f)
            // the floor under construction: bricks being laid now
            if (build != null && build.phase >= 2) {
                for (i in 0 until build.revealed.coerceAtMost(chunk.size)) {
                    val fresh = build.phase == 2 && i >= build.revealed - 2
                    part(topNext, chunk[i], if (fresh) -2f else 0f)
                    if (fresh) px(chunk[i][0] + 1f, chunk[i][1] - 1f, chunk[i][2] - 2f, 1f, Color.White)
                }
                if (build.phase == 3) {
                    val r = chunk.lastOrNull()
                    if (r != null && (tick / 2) % 2 == 0L) {
                        listOf(-3f to -2f, r[2] + 2f to -3f, r[2] + 3f to r[3].toFloat(), -4f to r[3] + 1f, r[2] / 2f to -5f)
                            .forEach { (dx, dy) -> px(r[0] + dx, r[1] + dy, 1f, 1f, Color.White) }
                    }
                }
            } else if (showToday && k < 6 && chunk.isNotEmpty() && build == null) {
                // glowing outline where today's brick goes
                val r = chunk.first()
                if ((tick / 4) % 2 == 0L) {
                    px(r[0] + 1f, r[1] + 1f, r[2] - 2f, r[3] - 2f, C.Gold.copy(alpha = 0.85f))
                    px(r[0] - 2f, r[1] - 2f, 1f, 1f, Color.White); px(r[0] + r[2] + 1f, r[1] - 3f, 1f, 1f, Color.White)
                }
            }
            img(front, 0f, 0f)
            // crane rope + pallet of bricks, gently swaying
            val sway = when ((tick / 5) % 4) { 1L -> 1f; 3L -> -1f; else -> 0f }
            val hookY = if (build != null && build.phase in 1..4) build.hookY else sd.hook.toFloat()
            val hx = sd.craneX + sway
            for (y in sd.craneY0 until hookY.toInt()) px(hx, y.toFloat(), 1f, 1f, Color(0xFFF4E2B8))
            val left = if (build != null && build.phase >= 2) (9 - build.revealed * 9 / maxOf(1, chunk.size)).coerceAtLeast(0) else 9
            px(hx - 7f, hookY + 9f, 14f, 2f, Color(0xFFC98A4E)); px(hx - 8f, hookY + 9f, 1f, 2f, C.Out); px(hx + 7f, hookY + 9f, 1f, 2f, C.Out)
            for (n in 0 until left) {
                val bx = hx - 6f + (n % 3) * 4f
                val by = hookY + 6f - (n / 3) * 3f
                px(bx, by, 4f, 3f, C.Out); px(bx, by, 3f, 2f, brickCol[1]); px(bx, by, 3f, 1f, brickCol[0])
            }
            // workers on the top: one carries bricks to the wall, one hammers on the plank
            val frontX = (chunk.firstOrNull()?.get(0) ?: (sd.cx + 20)).toFloat()
            val pile = sd.cx + 32f
            val baseY = sd.cur + sd.fh - 1f
            if (build != null && build.phase in 2..3) {
                chibi(4 + ((tick / 2) % 2).toInt(), 1, (frontX + 4f).coerceAtMost(pile), baseY)
            } else {
                val path = (pile - frontX).coerceAtLeast(10f)
                val t = (tick / 2f) % (2 * path)
                val goingLeft = t < path
                val x = if (goingLeft) pile - t else frontX + (t - path)
                chibi((if (goingLeft) 2 else 0) + ((tick / 3) % 2).toInt(), 1, floor(x), baseY, flip = goingLeft)
            }
            chibi(4 + ((tick / 3) % 2).toInt(), 0, sd.cx + 60 - 8f, sd.cur + 21f)
            // torch flames
            for (tx in listOf(sd.cx - 56f, sd.cx + 57f)) map(FLAME[((tick + tx.toInt()) % 3).toInt()], FLAME_PAL, tx - 1f, sd.cur + sd.fh + 4f - 6f)
            // cracks on the tower + alert bubble
            if (cracks > 0) {
                val rng = java.util.Random(3)
                for ((cx0, cy0) in listOf(sd.cx - 16 to sd.cur + sd.fh * 2 + 13, sd.cx + 24 to sd.cur + sd.fh * 2 + 19)) {
                    var x = cx0; var y = cy0
                    repeat(8) { px(x.toFloat(), y.toFloat(), 1f, 1f, C.Out); px(x + 1f, y.toFloat(), 1f, 1f, Color(0xFFFFD9B8)); x += rng.nextInt(3) - 1; y += 1 }
                }
                val bob = if ((tick / 5) % 2 == 0L) 0f else -1f
                alertBox[1] = 186f + bob
                ALERT.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> ALERT_PAL[ch]?.let { px(alertBox[0] + i * 2, alertBox[1] + j * 2, 2f, 2f, it) } } }
            }
        }
    }
}
