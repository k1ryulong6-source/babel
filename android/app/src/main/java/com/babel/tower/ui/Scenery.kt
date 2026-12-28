package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A drawable by name (art exported to res/drawable-nodpi). */
@android.annotation.SuppressLint("DiscouragedApi")
@Composable
fun drawable(name: String): androidx.compose.ui.graphics.ImageBitmap {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val id = remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName).takeIf { it != 0 } ?: com.babel.tower.R.drawable.w_sky_ja }
    return androidx.compose.ui.graphics.ImageBitmap.imageResource(id)
}

/** A clock for the chrome's own little animations (ms since first frame). */
@Composable
fun rememberMillis(): Long {
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { val s = withFrameMillis { it }; while (true) withFrameMillis { t = it - s } }
    return t
}

/**
 * The dusk sky of a language behind the pages that are not the tower itself (course map, words, reading,
 * dictionary): the same sunset, horizon and drifting clouds as the home scene, at the same pixel size.
 */
@Composable
fun DuskBackdrop(lang: String, modifier: Modifier = Modifier) {
    val sky = drawable("w_sky_$lang")
    val clouds = (0..2).map { drawable("w_cloud_$it") }
    val fill = Color(TowerWorld.FILL[lang] ?: TowerWorld.FILL.getValue("ja"))
    var t by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { val s = withFrameMillis { it }; while (true) withFrameMillis { t = it - s } }
    Canvas(modifier.fillMaxSize()) {
        val k = size.width / 390f                       // device px per art px
        val hw = size.height / k / 2                    // screen height in world units
        val y0 = min(0f, (hw - 490f)).let { floor(it * 2) / 2 }
        drawRect(fill)
        fun img(b: androidx.compose.ui.graphics.ImageBitmap, x: Float, y: Float, w: Float, h: Float) = drawImage(
            b, dstOffset = IntOffset((x * 2 * k).roundToInt(), (y * 2 * k).roundToInt()),
            dstSize = IntSize((w * 2 * k).roundToInt(), (h * 2 * k).roundToInt()), filterQuality = FilterQuality.None,
        )
        img(sky, 0f, y0, 195f, 490f)
        for ((i, x, y, v) in listOf(Cl(0, 20f, 34f, .0016f), Cl(1, 120f, 70f, .0024f), Cl(2, 60f, 16f, .003f))) {
            val b = clouds[i]
            val X = ((x + t * v + 64) % 262) - 64
            img(b, floor(X * 2) / 2, y + y0 * .2f + 30, b.width / 2f, b.height / 2f)
        }
    }
}

private data class Cl(val i: Int, val x: Float, val y: Float, val v: Float)

/** Who teaches each language (their busts come from People.mentor). */
fun mentorName(lang: String) = when (lang) { "ja" -> "棟梁 源さん"; "es" -> "Maestra Lola"; else -> "Mr. Hobbs" }

/** What the mentor says after an answer: a short line in the target language and its gloss. */
fun mentorLine(lang: String, ok: Boolean, n: Int): Pair<String, String> {
    val right = when (lang) {
        "ja" -> listOf("いいね！" to "好！", "その調子！" to "就是这个劲！", "見事だ。" to "漂亮。", "ばっちり！" to "完美！")
        "es" -> listOf("¡Olé!" to "好！", "¡Muy bien!" to "很好！", "¡Eso es!" to "就是这样！", "¡Perfecto!" to "完美！")
        else -> listOf("Spot on!" to "正中！", "Splendid!" to "漂亮！", "Well done!" to "干得好！", "Brilliant!" to "绝了！")
    }
    val wrong = when (lang) {
        "ja" -> listOf("おっと。" to "哎呀。", "惜しい！" to "差一点！", "もう一度見てごらん。" to "再看一眼。")
        "es" -> listOf("¡Ay, casi!" to "哎，差一点！", "Mira otra vez." to "再看一眼。", "¡Uy!" to "哎呀！")
        else -> listOf("Not quite." to "还差一点。", "Oops!" to "哎呀！", "Have another look." to "再看一眼。")
    }
    val l = if (ok) right else wrong
    return l[Math.floorMod(n, l.size)]
}

/**
 * The mentor's head and shoulders (cropped from the 136×128 bust) at a whole number of device px per art px,
 * talking (mouth moves) for a while after [talkKey] changes, blinking now and then.
 */
@Composable
fun MentorAvatar(lang: String, mood: String, modifier: Modifier = Modifier, scale: Int = 0, talk: Boolean = false) {
    val s = if (scale > 0) scale else max(1, (frameScale() * 0.67f).roundToInt())
    val t = rememberMillis()
    val fr = if (mood == "idle" || mood == "talk") {
        val blink = (t / 130) % 26 == 6L
        when { blink -> 6; talk && t < 1600 -> ((t / 150) % 2).toInt(); else -> 0 }
    } else ((t / 260) % 2).toInt().let { if (it == 1) 2 else 0 }
    val m = if (talk && t < 1600 && mood == "idle") "talk" else mood
    val bm = remember(lang, m, fr) { People.mentor(lang, m, fr).asImageBitmap() }
    val top = 18; val h = 86
    val d = LocalDensity.current
    Canvas(modifier.size(with(d) { (136 * s).toDp() }, with(d) { (h * s).toDp() })) {
        drawImage(bm, srcOffset = IntOffset(0, top), srcSize = IntSize(136, h), dstOffset = IntOffset.Zero, dstSize = IntSize(136 * s, h * s), filterQuality = FilterQuality.None)
    }
}

/** Mentor avatar with a speech bubble: name, the line, and anything under it. */
@Composable
fun MentorSays(lang: String, mood: String, line: Pair<String, String>?, modifier: Modifier = Modifier, talk: Boolean = true, content: @Composable () -> Unit = {}) {
    Row(modifier, verticalAlignment = Alignment.Top) {
        MentorAvatar(lang, mood, Modifier.padding(top = up(1)), talk = talk)
        Spacer(Modifier.width(up(2)))
        Column(Modifier.weight(1f).frame("white").padding(start = up(6), end = up(6), top = up(4), bottom = up(6))) {
            Text(mentorName(lang), style = pixelStyle(11f, C.Sub))
            if (line != null) {
                Text(line.first, style = pixelStyle(15f, if (mood == "worry") C.Bad else if (mood == "happy") C.Good else C.Ink))
                if (line.second.isNotEmpty()) Text(line.second, style = pixelStyle(11f, C.Sub))
            }
            content()
        }
    }
}

/** A wooden title sign (frame "wood") with white lettering. */
@Composable
fun WoodTitle(text: String, modifier: Modifier = Modifier, sub: String? = null, size: Float = 15f) {
    Column(modifier.frame("wood").padding(start = up(7), end = up(7), top = up(4), bottom = up(6)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, style = pixelStyle(size, Color.White, shadow = true), maxLines = 2)
        if (sub != null) Text(sub, style = pixelStyle(11f, Color(0xFFFFE6B8), shadow = true))
    }
}

private val RAIL_WOOD = listOf(0xFF7A4632, 0xFFE0A666, 0xFFFFE6B8, 0xFFA8703E, 0xFFCC9054).map { Color(duskGrade(it.toInt())) }

/** Where the bricks of a [StepRail] lie on the screen, so an answer's brick can fly to its place. */
class Rail {
    internal var at = Offset.Zero
    internal var width = 0f
    internal var n = 0
    /** Middle of brick [i]'s place, root px. */
    fun place(i: Int): Offset { val u = width / 195f; val (x, bw) = cells(n); return Offset(at.x + (x + i * (bw + 1) + bw / 2) * u, at.y + 3.5f * u) }
    fun brickWidth() = cells(n).second
    internal fun cells(n: Int): Pair<Float, Float> { val bw = ((183f - 4 - (n - 1)) / n.coerceAtLeast(1)).coerceAtMost(14f); return (97.5f - (bw * n + (n - 1)) / 2) to bw }
}

/**
 * The lesson's steps as bricks on a wooden plank: laid (done), cracked (answered wrong), the current one
 * blinking gold, the rest empty slots. A brick that has just been laid drops into its place and settles.
 */
@Composable
fun StepRail(n: Int, cur: Int, lang: String, state: (Int) -> Int, modifier: Modifier = Modifier, rail: Rail = remember { Rail() }) {
    val t = rememberMillis()
    val br = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    val was = remember(n) { IntArray(n) { state(it) } }
    val born = remember(n) { LongArray(n) { -10_000L } }
    for (i in 0 until n) { val st = state(i); if (st != was[i]) { if (was[i] == 0 || st == 1) born[i] = t; was[i] = st } }
    rail.n = n
    Canvas(modifier.fillMaxWidth().height(up(11)).onGloballyPositioned { rail.at = it.positionInRoot(); rail.width = it.size.width.toFloat() }) {
        val u = size.width / 195f
        fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset((x * 2).roundToInt() * u / 2, (y * 2).roundToInt() * u / 2), Size((w * 2).roundToInt() * u / 2, (h * 2).roundToInt() * u / 2))
        val x0 = 6f; val w = 183f
        r(x0, 6f, w, 5f, RAIL_WOOD[0]); r(x0 + .5f, 6.5f, w - 1, 4f, RAIL_WOOD[1]); r(x0 + .5f, 6.5f, w - 1, .5f, RAIL_WOOD[2]); r(x0 + .5f, 9.5f, w - 1, .5f, RAIL_WOOD[3])
        if (n <= 0) return@Canvas
        val (left, bw) = rail.cells(n)
        var x = left
        for (i in 0 until n) {
            val st = state(i)
            when {
                i == cur && st == 0 -> {
                    val on = (t / 420) % 2 == 0L
                    r(x, 1f, bw, 5f, Color(0x66000000))
                    if (on) { r(x, 1f, bw, .5f, C.Gold); r(x, 5.5f, bw, .5f, C.Gold); r(x, 1f, .5f, 5f, C.Gold); r(x + bw - .5f, 1f, .5f, 5f, C.Gold) }
                }
                st == 0 -> r(x, 1f, bw, 5f, Color(0x55000000))
                else -> {
                    val age = t - born[i]
                    val dy = when { age < 90 -> -5f * (1 - age / 90f); age < 200 -> -1.5f * sin((age - 90) / 110f * 3.14f); else -> 0f }
                    val lit = age in 90..260
                    r(x, 1f, bw, 5f, Color(0x55000000))
                    r(x, 1f + dy, bw, 5f, C.Out); r(x + .5f, 1.5f + dy, bw - 1, 4f, if (lit) br[0] else br[1]); r(x + .5f, 1.5f + dy, bw - 1, .5f, if (lit) Color.White else br[0]); r(x + .5f, 5f + dy, bw - 1, .5f, br[2])
                    if (st == 2) { val cx = x + bw / 2; r(cx, 1.5f + dy, .5f, 1.5f, C.Out); r(cx - .5f, 3f + dy, .5f, 1f, C.Out); r(cx, 4f + dy, .5f, 1.5f, C.Out) }
                }
            }
            x += bw + 1
        }
    }
}

/**
 * A big brick slab in the language's brick colours (a few courses of bricks with mortar), for a word to be
 * learned or repaired; [cracked] draws a crack across it.
 */
@Composable
fun BrickSlab(lang: String, modifier: Modifier = Modifier, cracked: Boolean = false, colors: List<Color>? = null, content: @Composable BoxScope.() -> Unit) {
    val br = colors ?: (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    val mortar = Color(duskGrade(0xFFF6E2B0.toInt())); val dark = Color(duskGrade(0xFF4A2C40.toInt()))
    val uu = LocalU.current
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val u = uu
            val W = (size.width / u).toInt(); val H = (size.height / u).toInt()
            fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x * u, y * u), Size(w * u, h * u))
            r(0f, 0f, W.toFloat(), H.toFloat(), C.Out)
            r(1f, 1f, W - 2f, H - 2f, mortar)
            val ch = 7f; val bw = 16f
            var y = 1.5f; var row = 0
            while (y < H - 2) {
                var x = 1.5f - (row % 2) * bw / 2
                val h = min(ch - 1, H - 1.5f - y)
                var j = 0
                while (x < W - 1.5f) {
                    val a = max(1.5f, x); val b = min(W - 1.5f, x + bw - 1)
                    if (b > a && h > 0) {
                        val hsh = Math.floorMod(row * 31 + j * 17, 7)
                        val c = if (hsh == 0) br[2] else if (hsh == 1) br[0] else br[1]
                        r(a, y, b - a, h, c); r(a, y, b - a, .5f, br[0]); r(a, y + h - .5f, b - a, .5f, br[2])
                    }
                    x += bw; j++
                }
                y += ch; row++
            }
            if (cracked) {
                val zig = listOf(0f, 1f, 1f, 0f, -1f, 0f, 1f, 2f, 1f, 0f, 0f, 1f)
                for (cx in listOf(W * .28f, W * .7f)) {
                    var yy = 2f; var i = 0
                    while (yy < H - 3) { r(cx + zig[i % zig.size], yy, 1.5f, 1.5f, dark); r(cx + zig[i % zig.size] + 1.5f, yy, .5f, 1f, Color(0xFFFFE6C8)); yy += 1.5f; i++ }
                }
            }
            // a dark vignette so white lettering stays readable (not on pale clay, which carries dark lettering)
            if (colors == null) r(1f, 1f, W - 2f, H - 2f, Color(0x22000000))
        }
        content()
    }
}

/**
 * A room of its own behind a page (r_kiln_<lang>, r_archive_<lang>): drawn 390 art px wide across the screen,
 * its art row [y0] at the top. [tile] repeats under the picture when the screen is taller. [fire] = the kiln's
 * mouth (art x, y of its centre, half width): flickering flames and sparks drift up from it.
 */
@Composable
fun RoomBackdrop(name: String, modifier: Modifier = Modifier, y0: Float = 0f, tile: String? = null, fire: Triple<Float, Float, Float>? = null) {
    val img = drawable(name)
    val tl = tile?.let { drawable(it) }
    val t = if (fire != null) rememberMillis() else 0L
    val fillC = remember(img) { val px = img.asAndroidBitmap(); Color(px.getPixel(px.width / 2, px.height - 1)) }
    Canvas(modifier.fillMaxSize()) {
        val k = size.width / 390f
        fun sy(y: Float) = ((y - y0) * k).roundToInt()
        drawRect(fillC)
        drawImage(img, dstOffset = IntOffset(0, sy(0f)), dstSize = IntSize(size.width.roundToInt(), (img.height * k).roundToInt()), filterQuality = FilterQuality.None)
        if (tl != null) {
            var y = img.height.toFloat()
            while (sy(y) < size.height) {
                drawImage(tl, dstOffset = IntOffset(0, sy(y)), dstSize = IntSize(size.width.roundToInt(), (tl.height * k).roundToInt()), filterQuality = FilterQuality.None)
                y += tl.height
            }
        }
        if (fire != null) {
            val (fx, fy, fw) = fire
            fun px(x: Float, y: Float, c: Color, s: Float = 1f) = drawRect(c, Offset((floor(x) * k), ((floor(y) - y0) * k)), Size(s * k, s * k))
            // flames licking up inside the mouth
            val fr = (t / 110).toInt()
            val r = java.util.Random(fr.toLong())
            for (i in 0 until 26) {
                val x = fx - fw + r.nextFloat() * fw * 2
                val h = 6 + r.nextInt(16)
                val base = fy + 30
                for (j in 0 until h step 2) px(x, base - j - r.nextInt(3), if (j < h / 3) Color(0xFFFFF0B0) else if (j < h * 2 / 3) Color(0xFFFFC24E) else Color(0xFFF78A36))
            }
            // sparks: each lives 2.4 s, drifting up and sideways from the mouth
            for (i in 0 until 14) {
                val life = 2400L
                val ph = (t + i * 977L) % life
                val a = ph / life.toFloat()
                val rr = java.util.Random((t + i * 977L) / life * 31 + i)
                val x = fx - fw * .6f + rr.nextFloat() * fw * 1.2f + kotlin.math.sin(a * 6f + i) * 4
                val y = fy - fw * .9f - a * 120
                if (a < .85f) px(x, y, if (a < .4f) Color(0xFFFFF0B0) else Color(0xFFFFB347))
            }
        }
    }
}

/** Unfired clay, for a new word's brick (dark lettering). */
val CLAY_BRICK = listOf(0xFFFBE6BE, 0xFFEDCB94, 0xFFD3A86E, 0xFFA87C52).map { Color(duskGrade(it.toInt())) }
