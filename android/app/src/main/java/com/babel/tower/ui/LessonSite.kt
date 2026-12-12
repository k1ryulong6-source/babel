package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.data.Sound
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Height of the lesson's construction strip, art px. */
const val SITE_H = 66

/**
 * The storey this lesson builds, seen up close: each finished step lays more of the lesson's bricks,
 * the mason hammers at the front, the carrier fetches bricks, the foreman cheers a right answer and
 * scratches his head at a wrong one. Builders talk when tapped.
 */
@Composable
fun LessonSite(
    model: AppModel, lang: String, floorIdx: Int, slot: Int, done: Set<String>,
    progress: Float, mood: Int, moodKey: Int, modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    val td = remember { TowerData.get(ctx) }
    val lt = td.langs[lang] ?: td.langs.values.first()
    val floors = remember(lang, done, model.index) { towerFloors(model, lang, done) }
    val bg = drawable("bg_$lang")
    val base = drawable("base_$lang")
    val floorImg = (0 until 3).map { drawable("floor_${lang}_$it") }
    val rig = drawable("rig_$lang")
    val people = drawable("people_$lang")
    val clouds = td.clouds.indices.map { drawable("cloud_$it") }
    val tick by rememberTick()
    val sfx = LocalSfx.current

    val chunk = lt.chunks[slot.coerceIn(0, 5)]
    val shown = ceil(chunk.size * progress.coerceIn(0f, 1f)).toInt()
    var prevShown by remember { mutableStateOf(shown) }
    var freshAt by remember { mutableLongStateOf(-100L) }
    var freshFrom by remember { mutableStateOf(0) }
    LaunchedEffect(shown) {
        if (shown > prevShown) { freshFrom = prevShown; freshAt = tick; sfx?.play(Sound.Lay, 0.6f) }
        prevShown = shown
    }
    var moodAt by remember { mutableLongStateOf(-100L) }
    LaunchedEffect(moodKey) { if (moodKey > 0) moodAt = tick }
    var talk by remember { mutableStateOf<Triple<String, String, Long>?>(null) }
    var talker by remember { mutableStateOf(Offset.Zero) }
    var width by remember { mutableStateOf(1) }

    val top = 22f                       // storey top inside the strip
    val v = if (lang == "en") (if (floorIdx % 5 == 4) 2 else floorIdx % 2) else floorIdx % 3
    val front = (chunk.getOrNull((shown - 1).coerceAtLeast(0))?.let { it[0] + it[2] } ?: (td.cx - td.r + 6)).toFloat()
    val foot = top + td.fh - 1f
    val bossX = td.cx + td.r - 8f
    val bossFeet = top + 22f

    Box(modifier.fillMaxWidth().height(up(SITE_H)).onSizeChanged { width = it.width }) {
        Canvas(Modifier.fillMaxWidth().height(up(SITE_H)).pointerInput(lang) {
            detectTapGestures { p ->
                val s = size.width / 195f
                val x = p.x / s
                val list = PHRASES[lang] ?: return@detectTapGestures
                val (t, zh) = list[((tick / 3) % list.size).toInt()]
                talk = Triple(t, zh, tick + 30)
                talker = if (x > td.cx + 20) Offset(bossX, bossFeet) else Offset((front + 6f).coerceAtMost(td.cx + td.r - 20f), foot)
                moodAt = tick; sfx?.play(Sound.Hello, 0.7f)
                model.speaker.say(t, lang)
            }
        }) {
            val s = size.width / 195f
            clipRect {
                fun img(b: ImageBitmap, x: Float, y: Float, alpha: Float = 1f) = drawImage(
                    b, dstOffset = IntOffset((x * s).roundToInt(), (floor(y) * s).roundToInt()),
                    dstSize = IntSize((b.width * s).roundToInt(), (b.height * s).roundToInt()), alpha = alpha, filterQuality = FilterQuality.None,
                )
                fun part(b: ImageBitmap, r: IntArray, y: Float) {
                    val w = minOf(r[2], b.width - r[0]); val h = minOf(r[3], b.height - r[1])
                    if (w <= 0 || h <= 0) return
                    drawImage(b, IntOffset(r[0], r[1]), IntSize(w, h), IntOffset((r[0] * s).roundToInt(), ((floor(y) + r[1]) * s).roundToInt()),
                        IntSize((w * s).roundToInt(), (h * s).roundToInt()), filterQuality = FilterQuality.None)
                }
                fun px(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(floor(x) * s, floor(y) * s), Size(w * s, h * s))
                fun sprite(row: Int, frame: Int, x: Float, feet: Float, flip: Boolean = false) {
                    val dst = IntOffset(((floor(x) - 6) * s).roundToInt(), ((floor(feet) - 15) * s).roundToInt())
                    val sz = IntSize((12 * s).roundToInt(), (16 * s).roundToInt())
                    val d: DrawScope.() -> Unit = { drawImage(people, IntOffset(frame * 12, row * 16), IntSize(12, 16), dst, sz, filterQuality = FilterQuality.None) }
                    if (flip) scale(-1f, 1f, pivot = Offset(floor(x) * s, feet * s)) { d() } else d()
                }

                // sky and hills: the higher the storey, the more sky
                val bgY = minOf(0f, top + td.fh - td.gy + floorIdx * 10f)
                img(bg, 0f, bgY)
                td.clouds.forEachIndexed { i, c ->
                    val span = 195f + c[2]
                    val x = ((c[0] + tick * (0.5f + 0.25f * i) / 10f + c[2]) % span) - c[2]
                    img(clouds[i], floor(x), (c[1] % 30).toFloat() - 14f)
                }
                // what it stands on
                if (floorIdx == 0) img(base, 0f, top + td.fh - td.baseTop)
                else img(floorImg[if (lang == "en") (if ((floorIdx - 1) % 5 == 4) 2 else (floorIdx - 1) % 2) else (floorIdx - 1) % 3], 0f, top + td.fh)
                // the scaffold behind
                img(rig, 0f, top - td.rigUp)
                // this storey: ghost, other lessons' bricks, this lesson's bricks so far
                val f = floors.getOrNull(floorIdx)
                img(floorImg[v], 0f, top, alpha = 0.14f)
                for (k in 0 until 6) if (k != slot && f?.getOrNull(k) == true) lt.chunks[k].forEach { part(floorImg[v], it, top) }
                val age = tick - freshAt
                for (j in 0 until shown.coerceAtMost(chunk.size)) {
                    val fresh = j >= freshFrom && age < 6
                    val dy = if (fresh) (-6f + age).coerceAtMost(0f) else 0f
                    part(floorImg[v], chunk[j], top + dy)
                    if (fresh && age < 4) px(chunk[j][0] + 1f, top + dy + chunk[j][1] - 1f, chunk[j][2] - 2f, 1f, Color.White)
                }
                // the rest of this lesson's slot glows faintly
                if ((tick / 5) % 2 == 0L) for (j in shown until chunk.size) chunk[j].let { r -> px(r[0] + 1f, top + r[1] + 1f, r[2] - 2f, r[3] - 2f, C.Gold.copy(alpha = 0.35f)) }
                // sparkles on a fresh course of bricks
                if (age in 0..9) for (k in 0 until 4) {
                    val r = chunk.getOrNull((freshFrom + k * 3).coerceAtMost(chunk.size - 1)) ?: continue
                    val sx = r[0] + (k * 5 % maxOf(1, r[2])).toFloat(); val sy = top + r[1] - 3f - age / 2f - k
                    px(sx, sy - 1, 1f, 3f, Color.White); px(sx - 1, sy, 3f, 1f, Color.White)
                }
                // builders
                val mAge = tick - moodAt
                val hop = if (mAge in 0..7) floatArrayOf(0f, -3f, -5f, -6f, -5f, -3f, -1f, 0f)[mAge.toInt()] else 0f
                val pile = lt.pile.toFloat()
                val masonX = (front + 6f).coerceIn(td.cx - td.r + 10f, pile - 10f)
                if (mood == 1 && mAge < 14) sprite(0, if (mAge < 8) 13 else 14, masonX, foot + hop)
                else sprite(0, 10 + ((tick / 2) % 3).toInt(), masonX, foot)
                val path = (pile - masonX - 8f).coerceAtLeast(10f)
                val t = (tick / 2f) % (2 * path)
                val goingLeft = t < path
                val cx = if (goingLeft) pile - t else masonX + 8f + (t - path)
                sprite(1, (if (goingLeft) 6 else 2) + ((tick / 2) % 4).toInt(), floor(cx), foot, flip = goingLeft)
                val bossFrame = when {
                    mood == 1 && mAge < 16 -> if (mAge < 8) 13 else 14
                    mood == 2 && mAge < 18 -> 15
                    (tick % 40) in 0..1 -> 1
                    else -> 0
                }
                sprite(2, bossFrame, bossX, bossFeet + if (mood == 1) hop else 0f, flip = true)
                if (mood == 2 && mAge < 18) { // sweat drop and a question mark over the foreman
                    px(bossX + 4f, bossFeet - 17f + (mAge % 6) / 2f, 1f, 2f, Color(0xFF8FD3FF))
                    val qx = bossX - 2f; val qy = bossFeet - 25f
                    listOf(".kk.", "k..k", "..k.", ".k..", "....", ".k..").forEachIndexed { j, row -> row.forEachIndexed { i, ch -> if (ch == 'k') px(qx + i, qy + j, 1f, 1f, C.Out) } }
                }
                if (mood == 1 && mAge < 16) { // a little heart of approval
                    val hx = bossX - 3f; val hy = bossFeet - 24f - mAge / 3f
                    listOf("rr.rr", "rrrrr", ".rrr.", "..r..").forEachIndexed { j, row -> row.forEachIndexed { i, ch -> if (ch == 'r') px(hx + i, hy + j, 1f, 1f, Color(0xFFF2584A)) } }
                }
            }
        }
        val tk = talk
        if (tk != null && tick < tk.third) {
            val s = width / 195f
            Column(
                Modifier.offset { tick; IntOffset(((talker.x - 30f).coerceIn(2f, 112f) * s).roundToInt(), ((talker.y - 38f).coerceAtLeast(1f) * s).roundToInt()) }
                    .widthIn(max = up(84)).pixelNote(Color.White, C.Out).padding(horizontal = up(3), vertical = up(2)),
            ) {
                Text(tk.first, style = pixelStyle(12f))
                Text(tk.second, style = pixelStyle(11f, C.Sub))
            }
        }
    }
}

/**
 * Steel I-beam under the site strip: rivets, and one slot per step of the lesson
 * (done = brick, wrong = cracked brick, current = blinking gold).
 */
fun Modifier.stepBeam(n: Int, page: Int, state: (Int) -> Int, tick: Long): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        fun r(x: Float, y: Float, ww: Float, hh: Float, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
        r(0f, 0f, w.toFloat(), h.toFloat(), C.Out)
        r(0f, 1f, w.toFloat(), h - 2f, Color(0xFF5C6B7E))
        r(0f, 1f, w.toFloat(), 1f, Color(0xFF9BAEC2))
        r(0f, h - 3f, w.toFloat(), 1f, Color(0xFF3E4A5C))
        var x = 3
        while (x < w - 2) { r(x.toFloat(), 3f, 1f, 1f, Color(0xFFC8D6E4)); r(x.toFloat(), h - 5f, 1f, 1f, Color(0xFFC8D6E4)); x += 10 }
        if (n <= 0) return@drawBehind
        val left = 8f; val right = w - 8f
        val slot = (right - left) / n
        val bw = maxOf(1f, floor(slot) - 1f)
        for (i in 0 until n) {
            val sx = left + floor(i * slot)
            val y = 5f; val bh = h - 10f
            when (state(i)) {
                1 -> { r(sx, y, bw, bh, Color(0xFF86394A)); r(sx, y, bw, 1f, Color(0xFFF09A6A)); r(sx, y + 1, bw, bh - 2, Color(0xFFDB7148)) }
                2 -> { r(sx, y, bw, bh, Color(0xFF5A2A3A)); r(sx, y + 1, bw, bh - 2, Color(0xFF86394A)) }
                else -> r(sx, y + bh / 2 - 0.5f, bw, 1f, Color(0xFF3E4A5C))
            }
            if (i == page && (tick / 4) % 2 == 0L) { r(sx - 1, y - 1, bw + 2, 1f, C.Gold); r(sx - 1, y + bh, bw + 2, 1f, C.Gold) }
        }
    }
}

/** Warm site-office wall: vertical planks with grain and nail heads, behind the lesson. */
fun Modifier.plankWall(): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt() + 1
        val h = (size.height / u).toInt() + 1
        fun r(x: Int, y: Int, ww: Int, hh: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
        r(0, 0, w, h, Color(0xFFD9A66A))
        var x = 0; var k = 0
        while (x < w) {
            val pw = 15 + (k % 3)
            val tone = listOf(Color(0xFFD9A66A), Color(0xFFD29C5E), Color(0xFFDDAE74))[k % 3]
            r(x, 0, pw, h, tone)
            r(x, 0, 1, h, Color(0xFFB07A44))
            r(x + 1, 0, 1, h, Color(0xFFE8BE88))
            var y = 7 + (k * 13) % 23
            while (y < h) { r(x + 4 + (y % 5), y, 3 + (y % 4), 1, Color(0xFFC08A50)); y += 19 + (k % 4) * 3 }
            var ny = 10 + (k * 7) % 20
            while (ny < h) { r(x + 3, ny, 1, 1, Color(0xFF8A5A30)); r(x + pw - 3, ny, 1, 1, Color(0xFF8A5A30)); ny += 60 }
            x += pw; k++
        }
    }
}

/**
 * A framed window in the section's colour: 1 px outline, 2 px coloured frame with highlight,
 * gold rivets in the corners, a name tab on top and cream paper inside.
 */
fun Modifier.kWindow(color: Color, light: Color, dark: Color, paper: Color = C.Paper): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        if (w < 12 || h < 12) return@drawBehind
        fun r(x: Int, y: Int, ww: Int, hh: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
        r(2, 3, w - 1, h - 2, C.Shadow)                    // hard shadow
        r(1, 0, w - 2, h, C.Out); r(0, 1, w, h - 2, C.Out)
        r(1, 1, w - 2, h - 2, color)
        r(2, 1, w - 4, 1, light); r(1, 2, 1, h - 4, light)
        r(2, h - 2, w - 4, 1, dark); r(w - 2, 2, 1, h - 4, dark)
        r(3, 3, w - 6, h - 6, C.Out)
        r(4, 4, w - 8, h - 8, paper)
        r(4, 4, w - 8, 1, Color.White)
        r(4, h - 6, w - 8, 2, C.PaperEdge)
        for ((cx, cy) in listOf(2 to 2, w - 3 to 2, 2 to h - 3, w - 3 to h - 3)) r(cx, cy, 1, 1, C.Gold)
    }
}

/** Name tab sitting on top of a [kWindow]. */
fun Modifier.kTab(color: Color, light: Color): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        fun r(x: Int, y: Int, ww: Int, hh: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
        r(2, 0, w - 4, h, C.Out); r(1, 1, w - 2, h, C.Out); r(0, 2, w, h, C.Out)
        r(2, 1, w - 4, h, color); r(1, 2, w - 2, h, color)
        r(2, 1, w - 4, 1, light); r(1, 2, 1, h - 2, light)
    }
}

/** Wooden sign board, nailed at both ends (lesson title over the site). */
fun Modifier.woodSign(): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        fun r(x: Int, y: Int, ww: Int, hh: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
        r(1, 2, w - 1, h - 1, C.Shadow.copy(alpha = 0.6f))
        r(1, 0, w - 2, h - 1, C.Out); r(0, 1, w, h - 3, C.Out)
        r(1, 1, w - 2, h - 3, Color(0xFFA0643A))
        r(1, 1, w - 2, 1, Color(0xFFD4935A))
        r(1, h / 2, w - 2, 1, Color(0xFF8A5230))
        r(1, h - 3, w - 2, 1, Color(0xFF6A3E22))
        r(3, 3, 1, 1, C.Gold); r(w - 4, 3, 1, 1, C.Gold)
    }
}
