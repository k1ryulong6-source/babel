package com.babel.tower.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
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

@Composable
fun Tag(text: String, color: Color = Color(0xFF56B85C), light: Color = Color(0xFF8FE08A), textColor: Color = Color.White) {
    Box(Modifier.pixelNote(color, C.Out).padding(horizontal = up(4), vertical = up(1))) {
        Text(text, style = pixelStyle(11f, textColor))
    }
}

/** Small round speaker button. */
@Composable
fun SpeakButton(onClick: () -> Unit) {
    val sfx = LocalSfx.current
    Box(
        Modifier.size(up(19), up(18)).frame("cream").clickable(remember { MutableInteractionSource() }, indication = null) { sfx?.play(com.babel.tower.data.Sound.Tap); onClick() },
        contentAlignment = Alignment.Center,
    ) { PxIcon("speak", Modifier.offset(y = up(-0.5f))) }
}

/** The small ✗ of a card, the same size as the speaker next to it. */
@Composable
fun CloseKey(onClick: () -> Unit) {
    val ink = C.Sub
    Box(
        Modifier.size(up(19), up(18)).frame("cream").semantics { contentDescription = "关闭" }.clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(up(7)).offset(y = up(-0.5f))) {
            val u = size.width / 7
            for (i in 0 until 7) { drawRect(ink, Offset(i * u, i * u), Size(u, u)); drawRect(ink, Offset((6 - i) * u, i * u), Size(u, u)); if (i < 6) { drawRect(ink, Offset((i + 1) * u, i * u), Size(u, u)); drawRect(ink, Offset((5 - i) * u, i * u), Size(u, u)) } }
        }
    }
}

enum class Tab(val label: String, val icon: List<String>, val ic: String) {
    Home("塔", Icons.TOWER, "tower"), Course("课程", Icons.WALL, "book"), Review("单词", Icons.TROWEL, "cards"), Read("阅读", Icons.BOOK, "scroll")
}

/** The bottom bar: one long plank; the page you are on stands up from it as an orange key. */
@Composable
fun Hotbar(current: Tab, onTab: (Tab) -> Unit, badge: Int = 0) {
    Row(Modifier.fillMaxWidth().padding(horizontal = up(3)).height(up(39))) {
        Box(Modifier.fillMaxWidth().height(up(39))) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(up(34)).frame("cream"))
            Row(Modifier.fillMaxWidth().height(up(39)).padding(horizontal = up(2)), verticalAlignment = Alignment.Bottom) {
                Tab.entries.forEach { t ->
                    val sel = t == current
                    val src = remember { MutableInteractionSource() }
                    Box(
                        Modifier.weight(1f).height(up(if (sel) 38 else 34)).then(if (sel) Modifier.frame("orange") else Modifier)
                            .clickable(src, null) { onTab(t) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = up(if (sel) 4 else 3))) {
                            Box {
                                PxIcon(t.ic)
                                if (t == Tab.Review && badge > 0) {
                                    Box(Modifier.align(Alignment.TopEnd).offset(x = up(10), y = up(-3)).pixelNote(Color(0xFFD9504A), C.Out).padding(horizontal = up(3), vertical = up(1))) {
                                        Text("$badge", style = pixelStyle(12f, Color.White))
                                    }
                                }
                            }
                            Text(t.label, style = pixelStyle(12f, if (sel) Color.White else C.Sub, shadow = sel), maxLines = 1)
                        }
                    }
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
