package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.R
import com.babel.tower.data.Langs
import com.babel.tower.data.UnitInfo
import kotlin.math.asin

private sealed interface Floor {
    data class Stage(val title: String, val laid: Int, val total: Int) : Floor
    data class Level(val u: UnitInfo, val no: Int) : Floor
}

private const val TW = 168   // tower width in art px
private const val FLOOR_H = 46

/** Course map: the tower in cross-section, first unit at the bottom. Each floor is a unit, each lesson a brick in it. */
@Composable
fun CourseScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit) {
    val p = model.progress
    val lang = p.lang
    val units = model.units(lang)
    val next = model.next(lang)
    val cracked = p.crackedLessons()
    val floors = buildList<Floor> {
        var last = ""
        units.forEachIndexed { i, u ->
            if (u.stageTitle != last) {
                last = u.stageTitle
                val su = units.filter { it.stageTitle == last }
                add(Floor.Stage(last, su.sumOf { s -> (0 until s.n).count { model.lessonId(s, it) in p.done } }, su.sumOf { it.n }))
            }
            add(Floor.Level(u, i + 1))
        }
    }
    val state = rememberLazyListState()
    LaunchedEffect(units.size) {
        val i = floors.indexOfFirst { it is Floor.Level && it.u == next?.first }
        if (i > 0) state.scrollToItem(maxOf(0, i - 1))
    }
    val curIdx = units.indexOf(next?.first)
    val tick by rememberTick(5)

    Box(Modifier.fillMaxSize()) {
        Image(
            drawable("bg_$lang"), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter, filterQuality = FilterQuality.None,
        )
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(up(4)).pixelPanel().padding(start = up(8), end = up(8), top = up(5), bottom = up(7)), verticalAlignment = Alignment.CenterVertically) {
                Text("${Langs.long(lang)}之塔", style = pixelStyle(16f))
                Spacer(Modifier.weight(1f))
                Text("${model.laidCount(lang)} / ${model.totalCount(lang)} 块", style = pixelStyle(12f, C.Sub))
            }
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(), state = state, reverseLayout = true,
                contentPadding = PaddingValues(top = up(30), bottom = up(4)), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                items(floors) { f ->
                    when (f) {
                        is Floor.Stage -> StageBand(f)
                        is Floor.Level -> {
                            val idx = f.no - 1
                            FloorRow(model, f.u, f.no, cracked, next, built = (0 until f.u.n).any { model.lessonId(f.u, it) in p.done } || idx == curIdx, current = idx == curIdx, tick = tick, onLesson = onLesson)
                        }
                    }
                }
            }
            Spacer(Modifier.height(up(3)))
            Hotbar(Tab.Course, onTab, badge = p.dueCards(lang).size)
        }
    }
}

@Composable
private fun StageBand(s: Floor.Stage) {
    Box(Modifier.width(up(TW + 12)).padding(vertical = up(1)).pixelNote(Color(0xFFD9443F), C.Out).padding(horizontal = up(6), vertical = up(3)), contentAlignment = Alignment.Center) {
        Text("${s.title}  ${s.laid}/${s.total}", style = pixelStyle(12f, Color(0xFFFFE27A)), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FloorRow(
    model: AppModel, u: UnitInfo, no: Int, cracked: Set<String>, next: Pair<UnitInfo, Int>?,
    built: Boolean, current: Boolean, tick: Long, onLesson: (UnitInfo, Int) -> Unit,
) {
    val bc = model.sceneBrick(u.lang)
    val uu = LocalU.current
    Box(Modifier.width(up(TW + 16)).height(up(FLOOR_H))) {
        // masonry of the floor, shaded like a round tower; future floors are only a dashed outline
        Canvas(Modifier.fillMaxSize()) {
            val ox = 8
            fun r(x: Int, y: Int, w: Int, h: Int, c: Color) = drawRect(c, Offset(x * uu, y * uu), Size(w * uu, h * uu))
            if (!built) {
                // not built yet: a faint ghost of the floor with scaffold poles
                drawImage(
                    floorBitmap(bc, no % 3), dstOffset = androidx.compose.ui.unit.IntOffset((ox * uu).toInt(), 0),
                    dstSize = androidx.compose.ui.unit.IntSize((TW * uu).toInt(), (FLOOR_H * uu).toInt()), alpha = 0.22f, filterQuality = FilterQuality.None,
                )
                for (y in 0 until FLOOR_H step 2) { r(ox - 2, y, 1, 1, Color(0xCCFFF3D6)); r(ox + TW + 1, y, 1, 1, Color(0xCCFFF3D6)) }
                return@Canvas
            }
            r(ox - 1, 0, TW + 2, FLOOR_H, C.Out)
            drawImage(
                floorBitmap(bc, no % 3), dstOffset = androidx.compose.ui.unit.IntOffset((ox * uu).toInt(), 0),
                dstSize = androidx.compose.ui.unit.IntSize((TW * uu).toInt(), (FLOOR_H * uu).toInt()), filterQuality = FilterQuality.None,
            )
            if (current) {
                // scaffold poles beside the floor being built
                for (y in 0 until FLOOR_H) { r(1, y, 2, 1, Color(0xFFD9A066)); r(TW + 13, y, 2, 1, Color(0xFFA86E3E)) }
                r(0, 6, 4, 2, Color(0xFFF2D79A)); r(TW + 12, 6, 4, 2, Color(0xFFF2D79A))
            }
        }
        Column(Modifier.fillMaxSize().padding(start = up(14), end = up(14), top = up(4)), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.pixelNote(if (built) C.Paper else Color(0x66FFF3D6), C.Out).padding(horizontal = up(4), vertical = up(1))) {
                Text("$no  ${u.title}", style = pixelStyle(11f, if (built) C.Ink else C.Ink.copy(alpha = 0.6f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(up(4)))
            Row(horizontalArrangement = Arrangement.spacedBy(up(2))) {
                for (i in 0 until u.n) {
                    val id = model.lessonId(u, i)
                    val st = when {
                        id in cracked -> BrickState.Cracked
                        id in model.progress.done -> BrickState.Done
                        next?.first == u && next.second == i -> if (tick % 2 == 0L) BrickState.Next else BrickState.Todo
                        else -> BrickState.Todo
                    }
                    Clickable({ onLesson(u, i) }) {
                        Box(if (built) Modifier.pixelNote(Color(0x55000000), Color(0x77000000)) else Modifier) {
                            Brick(st, 22, 14, dash = Color(0xFFFFF3D6), seed = no * 7 + i, colors = bc)
                        }
                    }
                }
            }
        }
    }
}

private val floorCache = HashMap<String, ImageBitmap>()

/** Masonry of one floor (TW×FLOOR_H art px), shaded like the round tower; cached per colour set and bond offset. */
private fun floorBitmap(bc: List<Color>, variant: Int): ImageBitmap = floorCache.getOrPut("${bc[1].value}-$variant") {
    val mortar = listOf(0xFFF7D2A8, 0xFFE6AE86, 0xFFB07668, 0xFF6E3A50).map { it.toInt() }
    val stone = listOf(0xFFFFF1D2, 0xFFF2D7A6, 0xFFCDA678, 0xFF93705E).map { it.toInt() }
    val brick = bc.map { android.graphics.Color.argb(255, (it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt()) }
    val px = IntArray(TW * FLOOR_H)
    fun sx(x: Int) = asin(((x + 0.5f) / TW * 2 - 1).coerceIn(-0.999f, 0.999f)) * 60f
    for (x in 0 until TW) {
        val uq = (x + 0.5f) / TW * 2 - 1
        val band = when { uq < -0.62f -> 0; uq < 0.28f -> 1; uq < 0.72f -> 2; else -> 3 }
        for (y in 0 until FLOOR_H - 4) {
            val course = y / 4; val row = y % 4
            val off = (course % 2) * 4.5f + variant * 3
            val bi = kotlin.math.floor((sx(x) + off) / 9f).toInt()
            val bp = kotlin.math.floor((sx(x - 1) + off) / 9f).toInt()
            val h = Math.floorMod(bi * 7919 + course * 104729 + variant * 31, 17)
            val b = if (h == 0 && band < 3) band + 1 else if (h == 1 && band > 0) band - 1 else band
            px[y * TW + x] = if (row == 3 || bi != bp) mortar[band] else if (row == 0 && b > 0 && band < 2) brick[b - 1] else brick[b]
        }
        px[(FLOOR_H - 4) * TW + x] = stone[maxOf(0, band - 1)]
        px[(FLOOR_H - 3) * TW + x] = stone[band]
        px[(FLOOR_H - 2) * TW + x] = stone[minOf(3, band + 1)]
        px[(FLOOR_H - 1) * TW + x] = mortar[3]
    }
    val bmp = android.graphics.Bitmap.createBitmap(px, TW, FLOOR_H, android.graphics.Bitmap.Config.ARGB_8888)
    bmp.asImageBitmap()
}
