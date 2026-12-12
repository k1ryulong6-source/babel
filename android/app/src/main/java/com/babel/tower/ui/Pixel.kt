package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.babel.tower.R
import kotlin.math.max
import kotlin.math.roundToInt

/** Colours of the v4 daytime design (see app-design/pixel-gen-v4/clean.py). */
object C {
    val Out = Color(0xFF3B2340)
    val Shadow = Color(0xFF1C1028)
    val Paper = Color(0xFFFFF3D6)
    val PaperEdge = Color(0xFFE9CFA2)
    val Note = Color(0xFFFFE6BC)
    val NoteEdge = Color(0xFFE0B67E)
    val Portrait = Color(0xFFFFE3B0)
    val Ink = Color(0xFF3B2340)
    val Sub = Color(0xFF8A6458)
    val Dash = Color(0xFFC9A884)
    val Wall = Color(0xFFB57D66)
    val Sky = Color(0xFF69B9E0)
    val Grass = Color(0xFF2E6A3E)
    val Floor = Color(0xFFB87A42)
    val Good = Color(0xFF3E9A4E)
    val Bad = Color(0xFFB8483A)
    val Gold = Color(0xFFFFE27A)
    val Brick = listOf(Color(0xFFF09A6A), Color(0xFFDB7148), Color(0xFFB6503F), Color(0xFF86394A))
}

data class BtnPal(val base: Color, val light: Color, val dark: Color, val text: Color = Color.White, val frame: String = "")

object Pal {
    val Orange = BtnPal(Color(0xFFF28A2E), Color(0xFFFFC15E), Color(0xFFC25A1E), frame = "orange")
    val Cream = BtnPal(Color(0xFFFFF3D6), Color(0xFFFFFFFF), Color(0xFFE9CFA2), C.Ink, frame = "cream")
    val Red = BtnPal(Color(0xFFF27A6A), Color(0xFFFFAA9A), Color(0xFFB8483A), frame = "bad")
    val Green = BtnPal(Color(0xFF6CCB6A), Color(0xFFA8EE96), Color(0xFF3E9A4E), frame = "green")
    val Yellow = BtnPal(Color(0xFFFFC93C), Color(0xFFFFE98A), Color(0xFFD0981E), C.Ink, frame = "gold")
    val Gray = BtnPal(Color(0xFFD8CBB8), Color(0xFFEDE3D3), Color(0xFFB0A08C), Color(0xFF8A7A6A), frame = "paper")
    fun lang(code: String) = when (code) {
        "ja" -> BtnPal(Color(0xFFE2584E), Color(0xFFFF8A7A), Color(0xFFA8323A), frame = "ja")
        "es" -> BtnPal(Color(0xFFF2A23A), Color(0xFFFFCB6E), Color(0xFFC2741E), frame = "es")
        else -> BtnPal(Color(0xFF4F7BD8), Color(0xFF86A8F0), Color(0xFF2E54A8), frame = "en")
    }
}

/** Device pixels per art pixel (the v4 art is 195 art px wide). Always a whole number. */
val LocalU = staticCompositionLocalOf { 4f }

val PixelFont = FontFamily(Font(R.font.fusion_pixel))

/** n art pixels as Dp. */
@Composable
fun up(n: Number): Dp = with(LocalDensity.current) { (n.toFloat() * LocalU.current).toDp() }

/** A pixel-font size that lands on a whole multiple of the font's 12px grid, close to [dp]. */
@Composable
fun pixelSize(dp: Float): TextUnit {
    // sized on the art-pixel grid (u device px per art px, 2 art px = one 1/390 of the width), not on the
    // screen density: text keeps the same proportion to the frames and buttons on every phone
    val d = LocalDensity.current
    val u = LocalU.current
    val k = max(1, kotlin.math.floor(dp * u / 24f + 0.72f).toInt())
    return (12f * k / (d.density * d.fontScale)).sp
}

@Composable
fun pixelStyle(dp: Float = 14f, color: Color = C.Ink, shadow: Boolean = false): TextStyle {
    val size = pixelSize(dp)
    val u = LocalU.current
    return TextStyle(
        fontFamily = PixelFont, fontSize = size, lineHeight = size * 1.25f, color = color,
        shadow = if (shadow) Shadow(C.Out, Offset(u * 0.75f, u * 0.75f), 0f) else null,
    )
}

/** Body text uses the same pixel font (one typeface everywhere), with a looser line height. */
@Composable
fun bodyStyle(size: Float = 15f, color: Color = C.Ink, bold: Boolean = false): TextStyle {
    val st = pixelStyle(size, if (bold && color == C.Ink) Color(0xFF2A1830) else color)
    return st.copy(lineHeight = st.fontSize * 1.45f)
}

/** Sound effects, available to every composable (null in previews). */
val LocalSfx = staticCompositionLocalOf<com.babel.tower.data.Sfx?> { null }

/** Device px per source px of the v8 UI frames (drawn at 390 px per screen width): a whole number. */
@Composable
fun frameScale(): Float = max(1f, (LocalU.current / 2f).roundToInt().toFloat())

/**
 * Nine-slice frame from the v8 mockup's UI set (res/drawable-nodpi/ui_<name>.png, 36x40, 12 px borders; "pop" has
 * a 24 px wooden header). Corners stay crisp at [k] device px per source px; edges and centre stretch.
 */
fun DrawScope.nine(img: ImageBitmap, k: Float, top: Int = 12, side: Int = 12, bottom: Int = 12, alpha: Float = 1f) {
    val W = size.width.roundToInt(); val H = size.height.roundToInt()
    val sw = img.width; val sh = img.height
    val l = (side * k).roundToInt(); val r = (side * k).roundToInt(); val t = (top * k).roundToInt(); val b = (bottom * k).roundToInt()
    if (W < l + r || H < t + b) return
    val sx = intArrayOf(0, side, sw - side, sw); val sy = intArrayOf(0, top, sh - bottom, sh)
    val dx = intArrayOf(0, l, W - r, W); val dy = intArrayOf(0, t, H - b, H)
    for (j in 0 until 3) for (i in 0 until 3) {
        val w = sx[i + 1] - sx[i]; val h = sy[j + 1] - sy[j]
        val dw = dx[i + 1] - dx[i]; val dh = dy[j + 1] - dy[j]
        if (w <= 0 || h <= 0 || dw <= 0 || dh <= 0) continue
        drawImage(img, IntOffset(sx[i], sy[j]), IntSize(w, h), IntOffset(dx[i], dy[j]), IntSize(dw, dh), alpha = alpha, filterQuality = FilterQuality.None)
    }
}

/** A panel / bubble drawn with one of the v8 frames. */
fun Modifier.frame(name: String, alpha: Float = 1f): Modifier = composed {
    val img = drawable("ui_$name")
    val k = frameScale()
    drawBehind { nine(img, k, top = if (name == "pop") 24 else 12, alpha = alpha) }
}

/** Fills a w×h art-pixel rect whose corners are stepped by [cut] (one entry per row from the edge). */
fun DrawScope.stepRect(x: Float, y: Float, w: Int, h: Int, u: Float, cut: IntArray, color: Color) {
    if (w <= 0 || h <= 0) return
    val n = cut.size
    if (h < 2 * n + 1) {
        drawRect(color, Offset(x, y), Size(w * u, h * u)); return
    }
    for (k in 0 until n) {
        val c = cut[k]
        drawRect(color, Offset(x + c * u, y + k * u), Size((w - 2 * c) * u, u))
        drawRect(color, Offset(x + c * u, y + (h - 1 - k) * u), Size((w - 2 * c) * u, u))
    }
    drawRect(color, Offset(x, y + n * u), Size(w * u, (h - 2 * n) * u))
}

private val PANEL_CUT = intArrayOf(3, 1, 1)
private val BTN_CUT = intArrayOf(2, 1)

/** Chunky panel: 2px dark ring with stepped corners, bevel and a hard drop shadow. */
fun Modifier.pixelPanel(
    fill: Color = C.Paper,
    edge: Color = C.PaperEdge,
    light: Color = Color.White,
    ring: Color = C.Out,
    shadow: Boolean = true,
): Modifier = composed {
    val u = LocalU.current
    if (fill == C.Paper && ring == C.Out) return@composed Modifier.frame(if (shadow) "cream" else "paper")
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        if (w < 8 || h < 8) return@drawBehind
        if (shadow) stepRect(2 * u, 3 * u, w, h, u, PANEL_CUT, C.Shadow)
        stepRect(0f, 0f, w, h, u, PANEL_CUT, ring)
        stepRect(2 * u, 2 * u, w - 4, h - 4, u, PANEL_CUT, fill)
        drawRect(light, Offset(4 * u, 2 * u), Size((w - 8) * u, u))
        drawRect(edge, Offset(4 * u, (h - 4) * u), Size((w - 8) * u, 2 * u))
    }
}

/** Flat inset box (example sentences, answers, inputs): 1px ring, no shadow. */
fun Modifier.pixelNote(fill: Color = C.Note, ring: Color = C.NoteEdge): Modifier = composed {
    val u = LocalU.current
    drawBehind {
        val w = (size.width / u).toInt()
        val h = (size.height / u).toInt()
        if (w < 4 || h < 4) return@drawBehind
        stepRect(0f, 0f, w, h, u, intArrayOf(1), ring)
        stepRect(u, u, w - 2, h - 2, u, intArrayOf(), fill)
        drawRect(Color.White, Offset(u, u), Size((w - 2) * u, u))
    }
}

private fun DrawScope.buttonBody(w: Int, h: Int, u: Float, pal: BtnPal) {
    stepRect(0f, 0f, w, h, u, BTN_CUT, C.Out)
    stepRect(2 * u, 2 * u, w - 4, h - 4, u, BTN_CUT, pal.base)
    clipRect(top = (h - 6) * u) { stepRect(2 * u, 2 * u, w - 4, h - 4, u, BTN_CUT, pal.dark) }
    drawRect(pal.light, Offset(4 * u, 3 * u), Size((w - 8) * u, u))
    drawRect(pal.light, Offset(3 * u, 4 * u), Size(2 * u, u))
    drawRect(Color.White, Offset((w - 6) * u, 4 * u), Size(u, u))
    drawRect(Color.White, Offset((w - 8) * u, 4 * u), Size(u, u))
}

/** Chunky button that sinks 2 art px when pressed. */
@Composable
fun PixelButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pal: BtnPal = Pal.Orange,
    enabled: Boolean = true,
    raised: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val u = LocalU.current
    val sfx = LocalSfx.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sink = if (pressed || !raised) 2 else 0
    val p = if (enabled) pal else Pal.Gray
    val img = if (p.frame.isNotEmpty()) drawable("ui_${p.frame}") else null
    val k = frameScale()
    Box(
        modifier
            .clickable(src, indication = null, enabled = enabled, onClick = { sfx?.play(com.babel.tower.data.Sound.Tap); onClick() })
            .drawBehind {
                val w = (size.width / u).toInt()
                val h = (size.height / u).toInt() - 2
                if (w < 8 || h < 8) return@drawBehind
                if (img != null) {
                    translate(top = sink * u) {
                        val hh = size.height - 2 * u
                        inset(0f, 0f, 0f, size.height - hh) { nine(img, k, alpha = if (enabled) 1f else 0.7f) }
                        if (pressed) drawRect(Color.Black.copy(alpha = 0.06f), Offset(k, k), Size(size.width - 2 * k, hh - 2 * k))
                    }
                    return@drawBehind
                }
                if (sink == 0) drawRect(C.Shadow, Offset(u, h * u), Size((w - 2) * u, 2 * u))
                translate(top = sink * u) { buttonBody(w, h, u, p) }
            }
            .offset { IntOffset(0, (sink * u).toInt()) }
            .padding(start = up(6), end = up(6), top = up(4), bottom = up(9)),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Draws a character-map sprite (see FOREMAN) at the current art-pixel scale. */
@Composable
fun Sprite(rows: List<String>, pal: Map<Char, Color>, modifier: Modifier = Modifier, scale: Int = 1) {
    val u = LocalU.current * scale
    val w = rows.maxOf { it.length }
    Canvas(modifier.size(with(LocalDensity.current) { (w * u).toDp() }, with(LocalDensity.current) { (rows.size * u).toDp() })) {
        rows.forEachIndexed { j, row ->
            row.forEachIndexed { i, ch ->
                pal[ch]?.let { drawRect(it, Offset(i * u, j * u), Size(u, u)) }
            }
        }
    }
}

val FOREMAN = listOf(
    ".....kkkkkkkk.......",
    "...kkYYYYYYYYkk.....",
    "..kYYwYYYYYYYYYk....",
    "..kYwYYYYYYYYYYk....",
    ".kYYYYYYYYYYYYYYk...",
    "kkkkkkkkkkkkkkkkkk..",
    ".kSSSSSSSSSSSSSSk...",
    ".kSSkkSSSSSSkkSSk...",
    ".kSSweSSSSSSweSSk...",
    "kSSSSSSSnnSSSSSSSk..",
    "kSsSSSSnnnnSSSSsSk..",
    ".kSSMMMMMMMMMMSSk...",
    ".kSSMMMkkkkMMMMSk...",
    "..kSSSSSkkSSSSSk....",
    "...kkSSSSSSSSkk.....",
    "....kBBkkkkkBBk.....",
    "..kkBBBBOOOBBBBkk...",
    ".kBBBBBBOOOBBBBBBk..",
    ".kBBbBBBBOBBBBbBBk..",
    ".kBBbBBBBBBBBBbBBk..",
)
val FOREMAN_PAL = mapOf(
    'k' to Color(0xFF3B2340), 'Y' to Color(0xFFFFC93C), 'w' to Color(0xFFFFF3B0), 'S' to Color(0xFFFFC9A0),
    's' to Color(0xFFFF9A8A), 'n' to Color(0xFFE89A78), 'M' to Color(0xFFF4F0EA), 'e' to Color(0xFF2A1830),
    'B' to Color(0xFF3E6FC8), 'b' to Color(0xFF6A95E8), 'O' to Color(0xFFF28A2E),
)

/** Foreman portrait in its framed box (24×24 art px). */
@Composable
fun ForemanPortrait(modifier: Modifier = Modifier) {
    Box(modifier.size(up(24)).pixelNote(C.Portrait, C.Out), contentAlignment = Alignment.Center) {
        Sprite(FOREMAN, FOREMAN_PAL, Modifier.offset(x = up(1)))
    }
}

/** Little pixel icons used on the hotbar and buttons. */
object Icons {
    val WALL = listOf("kkkkkkkk", "kYYkYYYk", "kkkkkkkk", "kYYYkYYk", "kkkkkkkk", "kYYkYYYk", "kkkkkkkk", "........")
    val MENU = listOf("........", "kkkkkkkk", "kWWWWWWk", "kkkkkkkk", "kWWWWWWk", "kkkkkkkk", "kWWWWWWk", "kkkkkkkk")
    val TOWER = listOf("...kk...", "..kYYk..", ".kYYYYk.", ".kYkkYk.", ".kYYYYk.", "kYYkkYYk", "kYYYYYYk", "kkkkkkkk")
    val BOOK = listOf("kkkk.kkk", "kWWkkWWk", "kWWkkWWk", "kWWkkWWk", "kWWkkWWk", "kWWkkWWk", "kkkkkkkk", "........")
    val TROWEL = listOf("....kkk.", "...kWWWk", "..kWWWk.", ".kWWWk..", "..kkk...", ".kO.....", "kO......", "k.......")
    val GLASS = listOf(".kkkk...", "kWWWWk..", "kWWWWk..", "kWWWWk..", ".kkkkO..", ".....kO.", "......kO", ".......k")
    val SPEAK = listOf("...k....", "..kk.k..", "kkWk..k.", "kWWk.k.k", "kWWk.k.k", "kkWk..k.", "..kk.k..", "...k....")
    val pal = mapOf('k' to C.Out, 'Y' to Color(0xFFF09A6A), 'W' to Color.White, 'O' to Color(0xFFF28A2E))
}


/** A button drawn as one big brick (the app's main actions: lay a brick, skip choices, language). */
@Composable
fun BrickButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    colors: List<Color> = C.Brick,
    enabled: Boolean = true,
    frame: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val u = LocalU.current
    val sfx = LocalSfx.current
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sink = if (pressed) 2 else 0
    val col = if (enabled) colors else listOf(Color(0xFFE6DCCB), Color(0xFFD0C2AE), Color(0xFFB0A08C), Color(0xFF8A7A6A))
    val fname = when {
        !enabled -> "paper"
        frame != null -> frame
        else -> when (colors.getOrNull(1)?.value) {
            Color(0xFFD23C36).value -> "ja"; Color(0xFFE0874E).value -> "es"; Color(0xFF4F70B8).value -> "en"
            Color(0xFFD2BC96).value -> "wood"; else -> "orange"
        }
    }
    val img = drawable("ui_$fname")
    val k = frameScale()
    Box(
        modifier
            .clickable(src, indication = null, enabled = enabled, onClick = { sfx?.play(com.babel.tower.data.Sound.Brick); onClick() })
            .drawBehind {
                val w = (size.width / u).toInt()
                val h = (size.height / u).toInt() - 3
                if (w < 8 || h < 6) return@drawBehind
                if (true) {
                    translate(top = sink * u) {
                        val hh = size.height - 2 * u
                        inset(0f, 0f, 0f, size.height - hh) { nine(img, k) }
                        if (pressed) drawRect(Color.Black.copy(alpha = 0.06f), Offset(k, k), Size(size.width - 2 * k, hh - 2 * k))
                    }
                    return@drawBehind
                }
                if (sink == 0) drawRect(C.Shadow, Offset(2 * u, (h) * u), Size((w - 2) * u, 3 * u))
                translate(top = sink * u) {
                    fun r(x: Int, y: Int, ww: Int, hh: Int, c: Color) = drawRect(c, Offset(x * u, y * u), Size(ww * u, hh * u))
                    r(0, 0, w, h, C.Out)
                    r(1, 1, w - 2, h - 2, col[1])
                    r(1, 1, w - 2, 1, col[0])
                    r(1, 2, 1, h - 4, col[0])
                    r(1, h - 3, w - 2, 2, col[2])
                    r(w - 3, 2, 2, h - 4, col[2])
                    // pores in the clay, fixed pattern
                    var k = 0
                    var x = 5
                    while (x < w - 6) {
                        val y = 3 + (k * 7 % maxOf(1, h - 7))
                        r(x, y, 1, 1, col[2]); if (k % 3 == 0) r(x + 1, y, 1, 1, col[0])
                        x += 9 + (k % 3) * 4; k++
                    }
                    r(3, 3, 2, 1, Color.White)
                }
            }
            .offset { IntOffset(0, (sink * u).toInt()) }
            .padding(start = up(6), end = up(6), top = up(3), bottom = up(7)),
        contentAlignment = Alignment.Center,
        content = content,
    )
}
