package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.babel.tower.R
import com.babel.tower.data.decodeEntities

enum class BrickState { Done, Cracked, Next, Todo, Wrong }

private val CRACKED = listOf(Color(0xFFC2704E), Color(0xFF9A4A44), Color(0xFF86394A))
private val GLOW = listOf(Color.White, C.Gold, Color(0xFFF2A93A))

private fun DrawScope.dashedBox(w: Int, h: Int, u: Float, c: Color) {
    for (i in 0 until w step 2) {
        drawRect(c, Offset(i * u, 0f), Size(u, u)); drawRect(c, Offset(i * u, (h - 1) * u), Size(u, u))
    }
    for (j in 0 until h step 2) {
        drawRect(c, Offset(0f, j * u), Size(u, u)); drawRect(c, Offset((w - 1) * u, j * u), Size(u, u))
    }
}

/** A brick of w×h art px in one of the learning states (laid / cracked / today's / empty slot). */
@Composable
fun Brick(state: BrickState, w: Int, h: Int, modifier: Modifier = Modifier, dash: Color = C.Dash, seed: Int = 0, colors: List<Color> = C.Brick) {
    val u = LocalU.current
    Canvas(modifier.size(up(w + 1), up(h + 1))) {
        if (state == BrickState.Todo) { dashedBox(w, h, u, dash); return@Canvas }
        val col = when (state) {
            BrickState.Done -> colors
            BrickState.Cracked, BrickState.Wrong -> CRACKED
            else -> GLOW
        }
        val ring = if (state == BrickState.Next) Color.White else C.Out
        drawRect(ring, Offset.Zero, Size(w * u, h * u))
        drawRect(col[1], Offset(u, u), Size((w - 2) * u, (h - 2) * u))
        drawRect(col[0], Offset(u, u), Size((w - 2) * u, u))
        if (h >= 8) {
            drawRect(col[2], Offset(u, (h - 3) * u), Size((w - 2) * u, 2 * u))
            drawRect(col[2], Offset((w - 4) * u, 2 * u), Size(3 * u, (h - 4) * u))
        } else if (h >= 5) drawRect(col[2], Offset(u, (h - 2) * u), Size((w - 2) * u, u))
        if (state == BrickState.Cracked || state == BrickState.Wrong) {
            var x = w / 2
            val r = java.util.Random(seed.toLong())
            for (y in 1 until h - 1) {
                drawRect(Color(0xFF2A1830), Offset(x * u, y * u), Size(u, u))
                x = (x + r.nextInt(3) - 1).coerceIn(1, w - 2)
            }
        }
    }
}

/** Interior of the tower (warm brick wall + wooden floor) behind the lesson / repair / dictionary screens. */
@Composable
fun RoomBackground() {
    Box(Modifier.fillMaxSize().background(C.Floor)) {
        Image(
            ImageBitmap.imageResource(R.drawable.room_wall), null,
            Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter,
            filterQuality = FilterQuality.None,
        )
    }
}

@Composable
fun Tag(text: String, color: Color = Color(0xFF56B85C), light: Color = Color(0xFF8FE08A), textColor: Color = Color.White) {
    Box(Modifier.pixelNote(color, C.Out).padding(horizontal = up(4), vertical = up(1))) {
        Text(text, style = pixelStyle(11f, textColor))
    }
}

/** Small round speaker button. */
@Composable
fun SpeakButton(onClick: () -> Unit) {
    PixelButton(onClick, Modifier.size(up(20), up(18)), pal = Pal.lang("ja")) {
        Sprite(Icons.SPEAK, mapOf('k' to Color.White, 'W' to Color.White))
    }
}

enum class Tab(val label: String, val icon: List<String>, val ic: String) {
    Home("塔", Icons.TOWER, "tower"), Course("课程", Icons.WALL, "book"), Review("修补", Icons.TROWEL, "hammer"), Read("阅读", Icons.BOOK, "scroll")
}

@Composable
fun Hotbar(current: Tab, onTab: (Tab) -> Unit, badge: Int = 0) {
    Row(Modifier.fillMaxWidth().padding(horizontal = up(3)), horizontalArrangement = Arrangement.spacedBy(up(2))) {
        Tab.entries.forEach { t ->
            val sel = t == current
            PixelButton({ onTab(t) }, Modifier.weight(1f).height(up(32)), pal = if (sel) Pal.Orange else Pal.Cream) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box {
                        PxIcon(t.ic)
                        if (t == Tab.Review && badge > 0) {
                            Box(Modifier.align(Alignment.TopEnd).offset(x = up(7), y = up(-3)).pixelNote(Color(0xFFF07A2E), C.Out).padding(horizontal = up(2))) {
                                Text("$badge", style = pixelStyle(10f, Color.White, shadow = true))
                            }
                        }
                    }
                    Text(t.label, style = pixelStyle(12f, if (sel) Color.White else C.Ink, shadow = sel), maxLines = 1)
                }
            }
        }
    }
}

/** One of the 24 px v8 UI icons (see People.icon), at the frame scale. */
@Composable
fun PxIcon(name: String, modifier: Modifier = Modifier) {
    val k = frameScale()
    val bm = remember(name) { People.icon(name).asImageBitmap() }
    val d = with(LocalDensity.current) { (24 * k).toDp() }
    Canvas(modifier.size(d)) {
        drawImage(bm, dstOffset = IntOffset.Zero, dstSize = IntSize((24 * k).toInt(), (24 * k).toInt()), filterQuality = FilterQuality.None)
    }
}

/** Foreman speaking: portrait + name + content. */
@Composable
fun ForemanSays(modifier: Modifier = Modifier, name: String = "老石匠", content: @Composable () -> Unit) {
    Row(modifier) {
        ForemanPortrait()
        Spacer(Modifier.width(up(5)))
        Column(Modifier.weight(1f)) {
            Text(name, style = pixelStyle(12f, C.Sub))
            Spacer(Modifier.height(up(1)))
            content()
        }
    }
}

/** Minimal HTML used in the course data (<b>, <i>, <u>, <br>) → AnnotatedString. */
fun rich(src: String, accent: Color = Color(0xFFB6503F)): AnnotatedString = buildAnnotatedString {
    val re = Regex("<(/?)([a-zA-Z]+)[^>]*>")
    var pos = 0
    var bold = 0; var ital = 0; var under = 0
    fun push(text: String) {
        if (text.isEmpty()) return
        val t = decodeEntities(text)
        if (bold > 0 || ital > 0 || under > 0) {
            withStyle(
                SpanStyle(
                    color = if (bold > 0) accent else Color.Unspecified,
                    fontStyle = if (ital > 0) FontStyle.Italic else null,
                    textDecoration = if (under > 0) TextDecoration.Underline else null,
                )
            ) { append(t) }
        } else append(t)
    }
    for (m in re.findAll(src)) {
        push(src.substring(pos, m.range.first))
        val close = m.groupValues[1] == "/"
        val d = if (close) -1 else 1
        when (m.groupValues[2].lowercase()) {
            "b", "strong" -> bold = (bold + d).coerceAtLeast(0)
            "i", "em" -> ital = (ital + d).coerceAtLeast(0)
            "u" -> under = (under + d).coerceAtLeast(0)
            "br" -> append("\n")
        }
        pos = m.range.last + 1
    }
    push(src.substring(pos))
}

@Composable
fun Clickable(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.clickable(onClick = onClick)) { content() }
}
