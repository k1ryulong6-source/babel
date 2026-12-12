package com.babel.tower.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.R
import com.babel.tower.data.Sound
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.asin
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Geometry exported by android/art/export_tower.py (art pixels on a 195-wide screen). */
class TowerData(
    val cx: Int, val r: Int, val fh: Int, val gy: Int, val capTop: Int, val rigUp: Int, val baseTop: Int,
    val clouds: List<IntArray>, val langs: Map<String, LangTower>,
) {
    class LangTower(
        val surf: Int, val brick: List<Color>, val chunks: List<List<IntArray>>,
        val craneX: Int, val craneY0: Int, val hook: Int, val pile: Int,
    )

    companion object {
        @Volatile private var cached: TowerData? = null
        fun get(ctx: Context): TowerData = cached ?: load(ctx).also { cached = it }

        private fun ints(e: kotlinx.serialization.json.JsonElement) = e.jsonArray.map { it.jsonPrimitive.int }.toIntArray()
        private fun col(s: String) = Color(android.graphics.Color.parseColor(s))

        private fun load(ctx: Context): TowerData {
            val o = Json.parseToJsonElement(ctx.assets.open("scene/tower.json").use { it.readBytes().decodeToString() }).jsonObject
            fun i(k: String, src: JsonObject = o) = (src[k] as JsonPrimitive).int
            return TowerData(
                cx = i("cx"), r = i("r"), fh = i("fh"), gy = i("gy"), capTop = i("capTop"), rigUp = i("rigUp"), baseTop = i("baseTop"),
                clouds = o["clouds"]!!.jsonArray.map { ints(it) },
                langs = o["langs"]!!.jsonObject.mapValues { (_, v) ->
                    val m = v.jsonObject
                    val cr = m["crane"]!!.jsonObject
                    LangTower(
                        surf = i("surf", m), brick = m["brick"]!!.jsonArray.map { col(it.jsonPrimitive.content) },
                        chunks = m["chunks"]!!.jsonArray.map { ch -> ch.jsonArray.map { ints(it) } },
                        craneX = i("x", cr), craneY0 = i("y0", cr), hook = i("hook", cr), pile = i("pile", m),
                    )
                },
            )
        }
    }
}

/** State of the "lay a brick" animation for lesson [lesson] of floor [floor]. */
class BuildAnim(val floor: Int, val lesson: Int) {
    var phase by mutableIntStateOf(0)          // 0 idle, 1 lowering, 2 laying, 3 glow, 4 raising, 5 done
    var revealed by mutableIntStateOf(0)
    var hook by mutableStateOf(0f)              // hook depth below the rig top, art px
}

/** Lessons laid per floor (one floor per unit, course order). */
fun towerFloors(model: AppModel, lang: String, done: Set<String>): List<BooleanArray> =
    model.units(lang).map { u -> BooleanArray(6) { k -> k >= u.n || model.lessonId(u, k) in done } }

private class Actor(val id: String, var x: Float = 0f, var feet: Float = 0f, var phrase: Boolean = true)

private class Bubble(val text: String, val zh: String, val actor: String, val until: Long)

internal val PHRASES = mapOf(
    "ja" to listOf("がんばって！" to "加油！", "いい天気だね" to "天气真好啊", "あと少し！" to "就差一点了！", "お疲れさま！" to "辛苦啦！",
        "レンガ、もう一個！" to "再来一块砖！", "今日も積もう" to "今天也来砌吧", "すごいね！" to "真厉害！", "ちょっと休憩" to "歇一会儿"),
    "es" to listOf("¡Ánimo!" to "加油！", "¡Qué calor!" to "好热啊！", "¡Un ladrillo más!" to "再来一块砖！", "¡Muy bien!" to "很好！",
        "¿Qué tal?" to "最近怎么样？", "¡Vamos!" to "走起！", "Hace buen día." to "今天天气不错。", "¡Olé!" to "好样的！"),
    "en" to listOf("Cheers!" to "谢啦！", "Lovely weather!" to "天气真好！", "One more brick!" to "再来一块砖！", "Keep it up!" to "继续加油！",
        "Fancy a cuppa?" to "来杯茶吗？", "Brilliant!" to "太棒了！", "Nearly there!" to "快到了！", "Mind your step!" to "小心脚下！"),
)
private val PET_CALL = mapOf("ja" to ("にゃー" to "喵～"), "es" to ("¡Clac, clac!" to "（白鹳敲嘴）"), "en" to ("Coo, coo!" to "咕咕～"))

private val FLAME = listOf(listOf(".y.", "yoy", "oro", ".o."), listOf("y..", "oyo", "oro", ".o."), listOf("..y", "yoy", "oro", ".o."))
private val FLAME_PAL = mapOf('y' to Color(0xFFFFF2A0), 'o' to Color(0xFFFFB43A), 'r' to Color(0xFFFF6A3A))
private val BIRD = listOf(listOf("k...k", ".k.k.", "..k.."), listOf(".....", "kk.kk", "..k.."))
private val ALERT = listOf(".kkkkk.", "kYYkYYk", "kYYkYYk", "kYYYYYk", "kYYkYYk", ".kkkkk.", "...k...")
private val ALERT_PAL = mapOf('k' to C.Out, 'Y' to Color(0xFFFFD34E))
private val JUMP = floatArrayOf(0f, -3f, -5f, -6f, -6f, -5f, -3f, 0f, 0f, -1f, 0f)

@SuppressLint("DiscouragedApi")
@Composable
fun drawable(name: String): ImageBitmap {
    val ctx = LocalContext.current
    val id = remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName).takeIf { it != 0 } ?: R.drawable.bg_ja }
    return ImageBitmap.imageResource(id)
}

/** A 10 fps tick for frame-by-frame pixel animation (no easing, as in the art spec). */
@Composable
fun rememberTick(fps: Int = 10): androidx.compose.runtime.State<Long> = androidx.compose.runtime.produceState(0L) {
    while (true) { delay(1000L / fps); value++ }
}

/**
 * The living tower: one storey per unit, built from the bottom up. Finished storeys carry their cornice and
 * decorations; a storey with some lessons laid shows those bricks inside a faint outline of the whole storey.
 * The crane rig stands on the highest storey being worked on and the camera follows it as the tower grows.
 * Builders walk the ramps; tap any of them (or the pet) and they react and say something in the language.
 */
@Composable
fun TowerView(
    model: AppModel,
    lang: String,
    done: Set<String>,
    today: Pair<Int, Int>? = null,
    cracks: Int = 0,
    onCracks: (() -> Unit)? = null,
    build: BuildAnim? = null,
    onBuilt: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val td = remember { TowerData.get(ctx) }
    val lt = td.langs[lang] ?: td.langs.values.first()
    val sfx = LocalSfx.current
    val floors = remember(lang, done, model.index) { towerFloors(model, lang, done) }
    val nFloors = floors.size
    val topTouched = floors.indexOfLast { f -> f.any { it } && !f.all { it } }.let { a -> max(a, floors.indexOfLast { f -> f.all { it } }) }
    var rigFloor = listOfNotNull(topTouched, today?.first, build?.floor).maxOrNull()?.coerceAtLeast(0) ?: 0
    if (rigFloor < nFloors && floors.getOrNull(rigFloor)?.all { it } == true && rigFloor + 1 < nFloors) rigFloor += 1
    val focus = build?.floor ?: rigFloor
    fun floorTopW(i: Int) = (td.gy - (i + 1) * td.fh).toFloat()
    // camera: keep the rig in view; make sure the focus storey is on screen too
    var target = max(0f, 124f - floorTopW(rigFloor))
    if (floorTopW(focus) + td.fh + target > 372f) target = 372f - td.fh - floorTopW(focus)
    val cam = remember(lang) { Animatable(target) }
    LaunchedEffect(target) { if (cam.value != target) { sfx?.play(Sound.Whoosh, 0.35f); cam.animateTo(target, tween(900)) } }

    val bg = drawable("bg_$lang")
    val base = drawable("base_$lang")
    val floorImg = (0 until 3).map { drawable("floor_${lang}_$it") }
    val capImg = (0 until 3).map { drawable("cap_${lang}_$it") }
    val rig = drawable("rig_$lang")
    val people = drawable("people_$lang")
    val cloudImgs = td.clouds.indices.map { drawable("cloud_$it") }
    val tick by rememberTick()

    val actors = remember { HashMap<String, Actor>() }
    var react by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var bubble by remember { mutableStateOf<Bubble?>(null) }
    val alertBox = remember { floatArrayOf(-100f, -100f) }
    var sizePx by remember { mutableStateOf(IntSize(1, 1)) }

    if (build != null) {
        LaunchedEffect(build) {
            if (build.phase != 0) return@LaunchedEffect
            val chunk = lt.chunks[build.lesson]
            val rigTop = floorTopW(rigFloor) - td.rigUp
            val front = floorTopW(build.floor) + (chunk.firstOrNull()?.get(1) ?: 0)
            val depth = (front - 12f - rigTop).coerceAtLeast(lt.hook.toFloat())
            build.hook = lt.hook.toFloat()
            delay(350)
            build.phase = 1
            sfx?.play(Sound.CraneLower, 0.7f)
            while (build.hook < depth) { build.hook += 2f; delay(30) }
            build.phase = 2
            for (i in chunk.indices) {
                build.revealed = i + 1
                if (i % 3 == 0) sfx?.play(Sound.Lay, 0.7f)
                delay(45)
            }
            build.phase = 3
            sfx?.play(Sound.Laid)
            if (towerFloors(model, lang, done + model.lessonId(model.units(lang)[build.floor], build.lesson)).getOrNull(build.floor)?.all { it } == true) {
                delay(500); sfx?.play(Sound.FloorDone)
            }
            delay(1000)
            build.phase = 4
            while (build.hook > lt.hook) { build.hook -= 3f; delay(25) }
            build.phase = 5
            onBuilt()
        }
    }

    fun tap(ax: Float, ay: Float) {
        if (onCracks != null && cracks > 0 && ax in (alertBox[0] - 8)..(alertBox[0] + 22) && ay in (alertBox[1] - 8)..(alertBox[1] + 22)) { onCracks(); return }
        val hit = actors.values.filter { ax in (it.x - 8)..(it.x + 8) && ay in (it.feet - 18)..(it.feet + 3) }.minByOrNull { kotlin.math.abs(it.x - ax) } ?: return
        react = hit.id to tick
        sfx?.play(Sound.Jump, 0.8f)
        if (hit.id == "pet") {
            sfx?.play(Sound.Bird, 0.6f)
            val (t, zh) = PET_CALL[lang] ?: return
            bubble = Bubble(t, zh, hit.id, tick + 22)
        } else {
            val list = PHRASES[lang] ?: return
            val (t, zh) = list[((tick / 3 + hit.id.hashCode()) % list.size).toInt().let { if (it < 0) it + list.size else it }]
            bubble = Bubble(t, zh, hit.id, tick + 30)
            sfx?.play(Sound.Hello, 0.7f)
            model.speaker.say(t, lang)
        }
    }

    Box(modifier.fillMaxSize().background(C.Grass).onSizeChanged { sizePx = it }) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(cracks, lang) {
                detectTapGestures { p -> val s = size.width / 195f; tap(p.x / s, p.y / s) }
            }
        ) {
            val s = size.width / 195f
            val camY = cam.value
            fun img(b: ImageBitmap, x: Float, y: Float, alpha: Float = 1f) = drawImage(
                b, dstOffset = IntOffset((x * s).roundToInt(), (floor(y) * s).roundToInt()),
                dstSize = IntSize((b.width * s).roundToInt(), (b.height * s).roundToInt()), alpha = alpha, filterQuality = FilterQuality.None,
            )
            fun part(b: ImageBitmap, r: IntArray, top: Float, dy: Float = 0f) {
                val x0 = r[0].coerceAtLeast(0); val y0 = r[1].coerceAtLeast(0)
                val w = min(r[2], b.width - x0); val h = min(r[3], b.height - y0)
                if (w <= 0 || h <= 0) return
                drawImage(
                    b, srcOffset = IntOffset(x0, y0), srcSize = IntSize(w, h),
                    dstOffset = IntOffset((x0 * s).roundToInt(), ((floor(top) + y0 + dy) * s).roundToInt()),
                    dstSize = IntSize((w * s).roundToInt(), (h * s).roundToInt()), filterQuality = FilterQuality.None,
                )
            }
            fun px(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(floor(x) * s, floor(y) * s), Size(w * s, h * s))
            fun map(rows: List<String>, pal: Map<Char, Color>, x: Float, y: Float) {
                rows.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> pal[ch]?.let { px(x + i, y + j, 1f, 1f, it) } } }
            }
            fun sprite(row: Int, frame: Int, x: Float, feet: Float, flip: Boolean = false) {
                val dst = IntOffset(((floor(x) - 6) * s).roundToInt(), ((floor(feet) - 15) * s).roundToInt())
                val sz = IntSize((12 * s).roundToInt(), (16 * s).roundToInt())
                val draw: DrawScope.() -> Unit = { drawImage(people, IntOffset(frame * 12, row * 16), IntSize(12, 16), dst, sz, filterQuality = FilterQuality.None) }
                if (flip) scale(-1f, 1f, pivot = Offset(floor(x) * s, feet * s)) { draw() } else draw()
            }
            /** draw an actor, with the tap reaction (jump + cheer/talk frames) layered on top of its routine */
            fun actor(id: String, row: Int, frame: Int, x: Float, feet: Float, flip: Boolean = false, phrase: Boolean = true) {
                val a = actors.getOrPut(id) { Actor(id) }
                a.x = x; a.feet = feet; a.phrase = phrase
                val r = react
                if (r != null && r.first == id && tick - r.second < 26) {
                    val t = (tick - r.second).toInt()
                    val dy = if (t < JUMP.size) JUMP[t] else 0f
                    val f = if (row == 4) (if (t < 6) 9 else 8) else (if (t < 8) 13 else if ((t / 2) % 2 == 0) 15 else 14)
                    sprite(row, f, x, feet + dy, flip)
                } else sprite(row, frame, x, feet, flip)
            }

            img(bg, 0f, 0f)
            // drifting clouds
            td.clouds.forEachIndexed { i, c ->
                val speed = 0.5f + 0.25f * i
                val span = 195f + c[2]
                val x = ((c[0] + tick * speed / 10f + c[2]) % span) - c[2]
                img(cloudImgs[i], floor(x), c[1].toFloat())
            }
            for (b in 0 until 2) {
                val x = ((tick * (1.2f + b * 0.5f) / 2f + b * 90) % 260f) - 30f
                val y = 96f + b * 16f + if ((tick / 6) % 2 == 0L) 0f else 1f
                map(BIRD[((tick / 2 + b) % 2).toInt()], mapOf('k' to C.Out), floor(x), y)
            }
            // falling cherry petals in Japan
            if (lang == "ja") for (k in 0 until 7) {
                val x = ((k * 53 + tick * (0.6f + k * 0.07f)) % 220f) - 10f
                val y = ((k * 97 + tick * (1.1f + (k % 3) * 0.3f)) % 430f)
                val wob = if (((tick / 4) + k) % 2 == 0L) 0f else 1f
                px(x + wob, y, 2f, 1f, Color(0xFFFFC2D6)); px(x + wob, y + 1, 1f, 1f, Color(0xFFF08CB0))
            }
            img(base, 0f, td.gy - td.baseTop + camY)
            // storeys
            val built = BooleanArray(6)
            for (i in 0..min(rigFloor, nFloors - 1)) {
                val top = floorTopW(i) + camY
                if (top > 430 || top < -td.fh - 60) continue
                val v = variant(lang, i)
                val f = floors[i]
                val isBuild = build != null && build.floor == i
                for (k in 0 until 6) built[k] = f[k] && !(isBuild && k == build!!.lesson && build.phase < 3)
                if (built.all { it }) img(floorImg[v], 0f, top)
                else {
                    img(floorImg[v], 0f, top, alpha = 0.2f)
                    for (k in 0 until 6) if (built[k]) lt.chunks[k].forEach { part(floorImg[v], it, top) }
                    if (isBuild && build!!.phase >= 2) {
                        val ch = lt.chunks[build.lesson]
                        for (j in 0 until build.revealed.coerceAtMost(ch.size)) {
                            val fresh = build.phase == 2 && j >= build.revealed - 2
                            part(floorImg[v], ch[j], top, if (fresh) -2f else 0f)
                            if (fresh) px(ch[j][0] + 1f, top + ch[j][1] - 1f, ch[j][2] - 2f, 1f, Color.White)
                        }
                    }
                    // today's slot glows
                    if (today != null && today.first == i && build == null && (tick / 5) % 2 == 0L) {
                        lt.chunks[today.second].forEach { r -> px(r[0] + 1f, top + r[1] + 1f, r[2] - 2f, r[3] - 2f, C.Gold.copy(alpha = 0.45f)) }
                    }
                }
            }
            // walkers on finished storeys
            for (i in 0..min(rigFloor, nFloors - 1)) {
                val top = floorTopW(i) + camY
                if (top > 430 || top < -td.fh) continue
                if (!floors[i].all { it }) continue
                val range = 2f * td.r - 24f
                val t = (tick / 2f + i * 41f) % (2 * range)
                val goingRight = t < range
                val x = td.cx - td.r + 12f + if (goingRight) t else 2 * range - t
                val u = ((x + 0.5f - td.cx) / td.r).coerceIn(-0.999f, 0.999f)
                val feet = top + floor(33 - (asin(u) + 1f) * 14f) - lt.surf
                val row = i % 4
                actor("walk$i", row, if (row == 1 && i % 3 == 0) 6 + ((tick / 2) % 4).toInt() else 2 + ((tick / 2) % 4).toInt(), x, feet, flip = !goingRight)
            }
            // cornices / eaves of finished storeys
            for (i in 0..min(rigFloor, nFloors - 1)) {
                val top = floorTopW(i) + camY
                if (top > 430 || top < -60) continue
                val f = floors[i]
                val isBuild = build != null && build.floor == i
                val complete = f.all { it } && !(isBuild && build!!.phase < 3)
                if (complete) {
                    img(capImg[variant(lang, i)], 0f, top - td.capTop)
                    if (isBuild && build!!.phase == 3 && (tick / 2) % 2 == 0L) px(td.cx - td.r - 4f, top - 2f, 2f * td.r + 8f, 3f, Color.White.copy(alpha = 0.8f))
                }
            }
            // the rig on the storey under construction
            val rTop = floorTopW(rigFloor) + camY - td.rigUp
            img(rig, 0f, rTop)
            val sway = when ((tick / 5) % 4) { 1L -> 1f; 3L -> -1f; else -> 0f }
            val hookDepth = if (build != null && build.phase in 1..4) build.hook else lt.hook.toFloat()
            val hx = lt.craneX + sway
            val hookY = rTop + hookDepth
            for (y in (rTop + lt.craneY0).toInt() until hookY.toInt()) px(hx, y.toFloat(), 1f, 1f, Color(0xFFF4E2B8))
            val chunkN = build?.let { lt.chunks[it.lesson].size } ?: 1
            val left = if (build != null && build.phase >= 2) (9 - build.revealed * 9 / max(1, chunkN)).coerceAtLeast(0) else 9
            px(hx - 7f, hookY + 9f, 14f, 2f, Color(0xFFC98A4E)); px(hx - 8f, hookY + 9f, 1f, 2f, C.Out); px(hx + 7f, hookY + 9f, 1f, 2f, C.Out)
            for (n in 0 until left) {
                val bx = hx - 6f + (n % 3) * 4f
                val by = hookY + 6f - (n / 3) * 3f
                px(bx, by, 4f, 3f, C.Out); px(bx, by, 3f, 2f, lt.brick[1]); px(bx, by, 3f, 1f, lt.brick[0])
            }
            // builders at the construction storey
            val floorBase = floorTopW(rigFloor) + camY + td.fh - 1f
            val nextK = floors.getOrNull(rigFloor)?.indexOfFirst { !it }?.takeIf { it >= 0 } ?: 0
            val frontX = (lt.chunks[nextK].firstOrNull()?.get(0) ?: td.cx).toFloat() + 4f
            val pile = lt.pile.toFloat()
            if (build != null && build.phase in 2..3) {
                actor("mason", 0, 10 + ((tick / 2) % 3).toInt(), (frontX + 6f).coerceAtMost(pile - 8f), floorBase)
            } else {
                val path = (pile - frontX).coerceAtLeast(10f)
                val t = (tick / 2f) % (2 * path)
                val goingLeft = t < path
                val x = if (goingLeft) pile - t else frontX + (t - path)
                actor("carrier", 1, (if (goingLeft) 6 else 2) + ((tick / 2) % 4).toInt(), floor(x), floorBase, flip = goingLeft)
                actor("mason", 0, 10 + ((tick / 3) % 3).toInt(), frontX - 6f, floorBase)
            }
            // foreman on the plank with the plans, blinking now and then
            val fIdle = when { (tick % 40) in 0..1 -> 1; (tick % 60) in 20..27 -> 15; else -> 0 }
            actor("boss", 2, fIdle, td.cx + td.r - 8f, floorTopW(rigFloor) + camY + 22f, flip = true)
            // a visitor strolling on the plaza while the base is on screen
            val plazaY = td.gy + 30f + camY
            if (plazaY < 430) {
                val t = (tick / 3f) % 300f
                val goingRight = t < 150
                val x = 22f + if (goingRight) t else 300 - t
                actor("visitor", 3, 2 + ((tick / 3) % 4).toInt(), x, plazaY, flip = !goingRight)
            }
            // the pet: cat on the top eave, stork on the crane beam, pigeon on the plaza
            when (lang) {
                "ja" -> {
                    val topDone = (0..min(rigFloor, nFloors - 1)).lastOrNull { floors[it].all { b -> b } }
                    val y = if (topDone != null) floorTopW(topDone) + camY - 6f else plazaY
                    val f = when { (tick % 80) < 30 -> 11; (tick % 50) in 0..1 -> 1; (tick % 24) < 4 -> 2 + ((tick / 2) % 2).toInt(); else -> 0 }
                    actor("pet", 4, f, td.cx - 44f, y, phrase = false)
                }
                "es" -> {
                    val f = when { (tick % 70) in 0..9 -> 8; (tick % 45) in 0..1 -> 1; else -> 0 }
                    actor("pet", 4, f, td.cx - 44f, rTop - 1f, phrase = false)
                }
                else -> {
                    val f = when { (tick % 30) < 6 -> 2 + ((tick / 2) % 2).toInt(); (tick % 52) in 0..1 -> 1; else -> 0 }
                    actor("pet", 4, f, 130f + ((tick / 20) % 3) * 4f, plazaY + 6f, flip = (tick / 20) % 2 == 0L, phrase = false)
                }
            }
            // torches beside the rig
            for (tx in listOf(td.cx - td.r + 4f, td.cx + td.r - 3f)) map(FLAME[((tick + tx.toInt()) % 3).toInt()], FLAME_PAL, tx - 1f, floorBase - 10f)
            // cracks: drawn on the highest finished storey in view
            val crackFloor = (0..min(rigFloor, nFloors - 1)).lastOrNull { floors[it].all { b -> b } && floorTopW(it) + camY in 60f..380f }
            if (cracks > 0 && crackFloor != null) {
                val top = floorTopW(crackFloor) + camY
                val rng = java.util.Random(3)
                for ((cx0, cy0) in listOf(td.cx - 16 to top + 13, td.cx + 24 to top + 19)) {
                    var x = cx0.toFloat(); var y = cy0
                    repeat(8) { px(x, y, 1f, 1f, C.Out); px(x + 1f, y, 1f, 1f, Color(0xFFFFD9B8)); x += rng.nextInt(3) - 1; y += 1 }
                }
                val bob = if ((tick / 5) % 2 == 0L) 0f else -1f
                alertBox[0] = td.cx - 30f; alertBox[1] = top + 2f + bob
                ALERT.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> ALERT_PAL[ch]?.let { px(alertBox[0] + i * 2, alertBox[1] + j * 2, 2f, 2f, it) } } }
            } else { alertBox[0] = -100f; alertBox[1] = -100f }
        }
        // speech bubble over the tapped builder
        val b = bubble
        if (b != null && tick < b.until) {
            val a = actors[b.actor]
            if (a != null) {
                val s = sizePx.width / 195f
                Column(
                    Modifier.offset { tick; IntOffset(((a.x - 30f).coerceIn(2f, 120f) * s).roundToInt(), ((a.feet - 40f) * s).roundToInt()) }
                        .widthIn(max = up(80)).pixelNote(Color.White, C.Out).padding(horizontal = up(3), vertical = up(2)),
                ) {
                    Text(b.text, style = pixelStyle(12f))
                    Text(b.zh, style = pixelStyle(11f, C.Sub))
                }
            }
        }
    }
}

private fun variant(lang: String, i: Int) = if (lang == "en") (if (i % 5 == 4) 2 else i % 2) else i % 3
