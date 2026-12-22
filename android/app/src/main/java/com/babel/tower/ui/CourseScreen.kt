package com.babel.tower.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.babel.tower.data.Langs
import com.babel.tower.data.Lesson
import com.babel.tower.data.StageInfo
import com.babel.tower.data.UnitInfo
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val FH = 38
private const val CTOP = 18

/** A storey whose lessons are not written yet: shown under a tarpaulin, closed. */
val UnitInfo.closed get() = file == null

/** Where each lesson stands: 0 todo, 1 laid, 2 cracked, 3 next, 4 put off. */
private fun lessonState(model: AppModel, u: UnitInfo, i: Int, cracked: Set<String>, next: Pair<UnitInfo, Int>?): Int {
    val id = model.lessonId(u, i)
    return when {
        id in cracked && id in model.progress.done -> 2
        id in model.progress.done -> 1
        next?.first == u && next.second == i -> 3
        id in model.progress.skipped -> 4
        else -> 0
    }
}

/**
 * 课程: the whole tower of the language as a map, in the home scene's art — each semester a section of
 * storeys (finished facades, scaffolds with the courses laid so far) on a stone tier with its sign, the base
 * with the door at the bottom. Tap a storey for its six lessons.
 */
@Composable
fun CourseScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit, planOpen: Boolean = false) {
    val p = model.progress
    val lang = p.lang
    val info = model.index?.langs?.get(lang)
    val stages = info?.stages.orEmpty()
    val units = model.units(lang)
    val next = model.next(lang)
    val cracked = p.crackedLessons(lang)
    var open by remember { mutableStateOf<UnitInfo?>(null) }
    var plan by remember { mutableStateOf(planOpen) }
    val scope = rememberCoroutineScope()
    val state = rememberLazyListState()
    // items, bottom first: base, then per stage its storeys and its sign
    val curStage = stages.indexOfFirst { s -> s.units.any { it == next?.first } }.coerceAtLeast(0)
    LaunchedEffect(stages.size) { if (curStage > 0) state.scrollToItem(1 + curStage * 2) }

    Box(Modifier.fillMaxSize()) {
        DuskBackdrop(lang)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            // the sign doubles as the lift: tap it for the plan of the whole tower, semester by semester
            Clickable({ plan = true }, Modifier.align(Alignment.CenterHorizontally).padding(top = up(5), bottom = up(3))) {
                WoodTitle("${Langs.long(lang)}之塔 ▾", sub = "已砌 ${model.laidCount(lang)} / ${model.totalCount(lang)} 块")
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                Modifier.fillMaxSize(), state = state, reverseLayout = true,
                contentPadding = PaddingValues(top = up(24), bottom = up(24)), horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                item { TowerBase(lang) }
                stages.forEachIndexed { si, sg ->
                    item { StageBlock(model, lang, sg, units, cracked, next, onOpen = { open = it }) }
                    item { StageSign(model, sg, si) }
                }
            }
                Box(Modifier.align(Alignment.BottomCenter)) { Hotbar(Tab.Course, onTab, badge = p.dueCards(lang).size) }
            }
        }
        if (plan) PlanSheet(model, stages, curStage, onClose = { plan = false }) { si -> scope.launch { state.scrollToItem(1 + si * 2) } }
        open?.let { u -> FloorSheet(model, u, units.indexOf(u) + 1, cracked, next, onClose = { open = null }, onLesson = onLesson) }
    }
}

private class Pen(val ds: DrawScope, val u: Float, val ox: Float) {
    fun img(b: ImageBitmap, sx: Int, sy: Int, sw: Int, sh: Int, x: Float, y: Float, w: Float, h: Float, alpha: Float = 1f) = ds.drawImage(
        b, IntOffset(sx, sy), IntSize(sw, sh), IntOffset((ox + x * u).roundToInt(), (y * u).roundToInt()), IntSize((w * u).roundToInt(), (h * u).roundToInt()),
        alpha = alpha, filterQuality = FilterQuality.None,
    )
    fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = ds.drawRect(c, Offset(ox + x * u, y * u), Size(w * u, h * u))
}

@Composable
private fun TowerBase(lang: String) {
    val ground = drawable("w_ground_$lang"); val base = drawable("w_base_$lang"); val props = drawable("w_props_$lang")
    val uu = LocalU.current
    // the first 18 units (grass behind, tree tops) reach up behind the first storey, so the tower stands on its base
    Canvas(Modifier.fillMaxWidth().height(up(52))) {
        // the land fills the screen's width whatever the pixel grid, and runs on below, behind the bottom bar
        val land = Pen(this, size.width / 195f, 0f)
        land.img(ground, 0, 0, 390, 140, 0f, -18f, 195f, 70f)
        for (k in 0 until 6) land.img(ground, 0, 128, 390, 12, 0f, 52f + 6 * k, 195f, 6f)
        land.img(props, 0, 0, 390, 140, 0f, -18f, 195f, 70f)
        land.img(base, 0, 0, 390, 48, 0f, 0f, 195f, 24f)
    }
}

@Composable
private fun StageSign(model: AppModel, sg: StageInfo, si: Int) {
    val tier = drawable("w_tier_${model.progress.lang}")
    val uu = LocalU.current
    val laid = sg.units.sumOf { u -> (0 until u.n).count { model.lessonId(u, it) in model.progress.done } }
    val total = sg.units.sumOf { it.n }
    Box(Modifier.fillMaxWidth().height(up(26)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val pen = Pen(this, uu, (size.width - 195 * uu) / 2)
            pen.img(tier, 0, 0, 390, 24, 0f, 14f, 195f, 12f)
        }
        Row(Modifier.align(Alignment.TopCenter).widthIn(max = up(170)).frame("wood").padding(start = up(6), end = up(6), top = up(2), bottom = up(4)), verticalAlignment = Alignment.CenterVertically) {
            Text(sg.title, style = pixelStyle(11f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(up(4)))
            Text("$laid/$total", style = pixelStyle(11f, Color(0xFFFFE6B8), shadow = true))
        }
    }
}

/** One semester: its storeys drawn top-down (so each storey's eaves overlap the one above, as on the home tower). */
@Composable
private fun StageBlock(model: AppModel, lang: String, sg: StageInfo, all: List<UnitInfo>, cracked: Set<String>, next: Pair<UnitInfo, Int>?, onOpen: (UnitInfo) -> Unit) {
    val floors = drawable("w_floors_$lang")
    val uu = LocalU.current
    val us = sg.units.take(10)
    val n = us.size
    val cnt = us.map { u -> (0 until u.n).count { model.lessonId(u, it) in model.progress.done } }
    val reached = us.indexOfFirst { it == next?.first }.let { if (it >= 0) it else if (cnt.any { c -> c > 0 }) n - 1 else -1 }
    val br = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    Box(Modifier.fillMaxWidth().height(up(n * FH + CTOP))) {
        Canvas(Modifier.fillMaxSize()) {
            val pen = Pen(this, uu, (size.width - 195 * uu) / 2)
            for (f in n downTo 1) {
                val y = (CTOP + (n - f) * FH).toFloat()
                val k = cnt[f - 1]
                val ghost = k == 0 && f - 1 > reached
                if (k >= 6) pen.img(floors, 0, 120 * (f - 1), 390, 120, 0f, y - CTOP, 195f, 60f)
                else {
                    pen.img(floors, 780, 120 * (f - 1), 390, 120, 0f, y - CTOP, 195f, 60f, alpha = if (ghost) .6f else 1f)
                    if (k > 0) pen.img(floors, 390, ((60 * (f - 1) + CTOP + FH - 6 * k) * 2), 390, 12 * k, 0f, y + FH - 6 * k, 195f, 6f * k)
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(top = up(CTOP))) {
            for (f in n downTo 1) {
                val u = us[f - 1]
                val no = all.indexOf(u) + 1
                val here = u == next?.first
                Box(
                    Modifier.fillMaxWidth().height(up(FH)).clickable(enabled = !u.closed, interactionSource = remember { MutableInteractionSource() }, indication = null) { onOpen(u) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (u.closed) Tarp("$no  ${u.title}")
                    else Column(
                        Modifier.widthIn(min = up(74), max = up(130)).then(if (here) Modifier.frame("orange") else Modifier.pixelNote(C.Paper, C.Out))
                            .padding(start = up(5), end = up(5), top = up(if (here) 4 else 3), bottom = up(if (here) 6 else 4)), horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("$no  ${u.title}", style = pixelStyle(12f, if (here) Color.White else C.Ink, shadow = here), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(up(2)))
                        Row(horizontalArrangement = Arrangement.spacedBy(up(1))) {
                            for (i in 0 until u.n) MiniBrick(lessonState(model, u, i, cracked, next), br)
                        }
                    }
                }
            }
        }
    }
}

/** A storey not open yet: striped tarpaulin with its name, 未上线. */
@Composable
private fun Tarp(name: String) {
    val u = LocalU.current
    Column(Modifier.widthIn(min = up(74), max = up(130)).drawBehind {
        drawRect(C.Out)
        drawRect(Color(0xFF6E86A8), Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u))
        var x = u
        var k = 0
        while (x < size.width - u) { if (k % 2 == 0) drawRect(Color(0xFF7F98BA), Offset(x, u), Size(minOf(8 * u, size.width - u - x), size.height - 2 * u)); x += 8 * u; k++ }
        drawRect(Color(0xFFA9BED8), Offset(u, u), Size(size.width - 2 * u, u))
        for (cx in listOf(3 * u, size.width - 5 * u)) { drawRect(C.Out, Offset(cx, 3 * u), Size(2 * u, 2 * u)); drawRect(Color(0xFFFFE27A), Offset(cx, 3 * u), Size(u, u)) }
    }.padding(start = up(8), end = up(8), top = up(3), bottom = up(4)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(name, style = pixelStyle(12f, Color(0xFFE8F0FA), shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("未上线", style = pixelStyle(10f, Color(0xFFCDDBEE)))
    }
}

/** The plan of the tower: every semester with how far it is; tap one to ride there. */
@Composable
private fun PlanSheet(model: AppModel, stages: List<StageInfo>, cur: Int, onClose: () -> Unit, onGo: (Int) -> Unit) {
    val bc = model.sceneBrick(model.progress.lang)
    HydraulicSheet(onClose) { close ->
        Text("去哪一学期", style = pixelStyle(16f))
        Spacer(Modifier.height(up(4)))
        Column(Modifier.heightIn(max = up(235)).verticalScroll(rememberScrollState())) {
            for (si in stages.indices.reversed()) {
                val sg = stages[si]
                val laid = sg.units.sumOf { u -> (0 until u.n).count { model.lessonId(u, it) in model.progress.done } }
                val total = sg.units.sumOf { it.n }
                PixelButton({ close { onGo(si) } }, Modifier.fillMaxWidth().heightIn(min = up(26)).padding(bottom = up(2)), pal = if (si == cur) Pal.Orange else Pal.Cream) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(sg.title, style = pixelStyle(13f, if (si == cur) Color.White else C.Ink, shadow = si == cur), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(up(4)))
                        BrickBar(if (total == 0) 0f else laid / total.toFloat(), Modifier.width(up(40)), n = 6, colors = bc)
                        Spacer(Modifier.width(up(3)))
                        Text("$laid/$total", style = pixelStyle(11f, if (si == cur) Color.White else C.Sub), modifier = Modifier.widthIn(min = up(22)))
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniBrick(st: Int, br: List<Color>) {
    val t = rememberMillis()
    Canvas(Modifier.size(up(9), up(5))) {
        val u = size.width / 9
        fun r(x: Float, y: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(x * u, y * u), Size(w * u, h * u))
        when (st) {
            1, 2 -> {
                r(0f, 0f, 9f, 5f, C.Out); r(.5f, .5f, 8f, 4f, br[1]); r(.5f, .5f, 8f, .5f, br[0]); r(.5f, 4f, 8f, .5f, br[2])
                if (st == 2) { r(4f, .5f, .5f, 1.5f, C.Out); r(3.5f, 2f, .5f, 1f, C.Out); r(4f, 3f, .5f, 1.5f, C.Out) }
            }
            3 -> { r(0f, 0f, 9f, 5f, if ((t / 420) % 2 == 0L) C.Gold else Color(0xFFF2A93A)); r(.5f, .5f, 8f, 4f, Color(0x88FFFFFF)) }
            4 -> { r(0f, 0f, 9f, 5f, Color(0xFF8A7A6A)); r(.5f, .5f, 8f, 4f, Color(0xFFD8CBB8)) }
            else -> { r(0f, 0f, 9f, 5f, Color(0xFFB8A48C)); r(.5f, .5f, 8f, 4f, Color(0xFFF2E6D0)) }
        }
    }
}

/** The six lessons of a storey on the lift: laid, cracked (learn it again to repair), next, put off, to do. */
@Composable
private fun FloorSheet(model: AppModel, u: UnitInfo, no: Int, cracked: Set<String>, next: Pair<UnitInfo, Int>?, onClose: () -> Unit, onLesson: (UnitInfo, Int) -> Unit) {
    var lessons by remember(u) { mutableStateOf<List<Lesson>>(emptyList()) }
    LaunchedEffect(u) { lessons = model.repo.loadUnit(u)?.lessons.orEmpty() }
    val br = (TowerWorld.BR[u.lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    HydraulicSheet(onClose) { close ->
        Text("第 $no 层 · ${u.title}", style = pixelStyle(15f))
        if (u.goal.isNotBlank()) { Spacer(Modifier.height(up(2))); Text(u.goal, style = bodyStyle(12f, C.Sub), maxLines = 3, overflow = TextOverflow.Ellipsis) }
        Spacer(Modifier.height(up(5)))
        for (i in 0 until u.n) {
            val st = lessonState(model, u, i, cracked, next)
            val title = lessons.getOrNull(i)?.title ?: "第 ${i + 1} 课"
            PixelButton({ close { onLesson(u, i) } }, Modifier.fillMaxWidth().heightIn(min = up(26)).padding(bottom = up(2)), pal = if (st == 3) Pal.Orange else Pal.Cream) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    MiniBrick(st, br)
                    Spacer(Modifier.width(up(4)))
                    Text(title, style = pixelStyle(13f, if (st == 3) Color.White else C.Ink, shadow = st == 3), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(when (st) { 1 -> "已砌"; 2 -> "裂缝·去修补"; 3 -> "下一块"; 4 -> "以后再学"; else -> "" },
                        style = pixelStyle(11f, when (st) { 2 -> C.Bad; 3 -> Color.White; else -> C.Sub }))
                }
            }
        }
    }
}
