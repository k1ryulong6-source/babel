package com.babel.tower.ui

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Sound
import com.babel.tower.data.arr
import com.babel.tower.data.obj
import com.babel.tower.data.rows
import com.babel.tower.data.s
import com.babel.tower.data.strList
import com.babel.tower.data.stripHtml
import kotlinx.serialization.json.JsonObject

/** One thing the teacher says: talk, examples (sentence, translation, what to notice), a table, wrong→right, a tip, a question. */
data class Beat(
    val say: String, val ex: List<List<String>> = emptyList(), val table: List<List<String>> = emptyList(),
    val bad: List<List<String>> = emptyList(), val note: String? = null, val pause: JsonObject? = null,
)

/** A grammar point as the teacher teaches it (spec: docs/LESSON_V3.md §2.1 on the course branch). */
data class Lecture(val title: String, val board: String, val contrast: Boolean, val beats: List<Beat>, val checks: List<JsonObject>)

/** v3 `lecture` steps as they are; old v2 `teach` steps (body / ex / err / ask) become a short lecture. */
fun lectureOf(step: JsonObject): Lecture? = when (step.s("t")) {
    "lecture" -> Lecture(
        step.s("title").orEmpty(), step.s("board") ?: step.s("title").orEmpty(), step.s("kind") == "contrast",
        step.arr("beats")?.mapNotNull { it as? JsonObject }?.map { b ->
            Beat(b.s("say").orEmpty(), b["ex"].rows(), b["table"].rows(), b["bad"].rows(), b.s("note"), b.obj("pause"))
        }.orEmpty(),
        step.arr("check")?.mapNotNull { it as? JsonObject } ?: listOfNotNull(step.obj("check")),
    )
    "teach" -> {
        val body = step["body"].strList()
        val ex = step["ex"].rows() + step["ex2"].rows()
        val beats = body.mapIndexed { i, line -> Beat(line, ex = if (i == 0) ex else emptyList()) }.ifEmpty { listOf(Beat("", ex = ex)) } +
            listOfNotNull(step["err"].rows().takeIf { it.isNotEmpty() }?.let { Beat("这几个错误最常见，对照看一下：", bad = it) })
        Lecture(step.s("title").orEmpty(), step.s("title").orEmpty(), false, beats, listOfNotNull(step.obj("ask")))
    }
    else -> null
}

/** How far the learner got through a lecture: beats shown, and the answers to its pauses and checks. */
class LectureUi {
    var shown by mutableIntStateOf(1)
    var phase by mutableIntStateOf(0)          // 0 = being taught, 1 = the checks after it
    val sub = HashMap<String, StepUi>()
    fun ui(k: String) = sub.getOrPut(k) { StepUi() }
}

/**
 * 老师讲课: the classroom, the point written on the chalkboard, the teacher at the board explaining it one beat at a
 * time in a speech panel below (stopping to ask a question now and then), then a check or two that it was understood.
 * [review]: read straight through, everything shown, nothing to answer (the 讲义 button).
 */
@Composable
fun LectureView(
    model: AppModel, lang: String, lec: Lecture, ui: LectureUi, header: String, sub: String,
    onClose: () -> Unit, onBack: (() -> Unit)?, onDone: () -> Unit, review: Boolean = false, doneLabel: String = "继续",
) {
    val sfx = LocalSfx.current
    val world = rememberWorld()
    remember(world, lang) { world.place = "classroom"; world.site = true; world.set(stageFor(model, lang, model.progress.done)); 0 }
    val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)
    val shown = if (review) lec.beats.size else ui.shown.coerceIn(1, maxOf(1, lec.beats.size))
    val beat = lec.beats.getOrNull(shown - 1)
    val pauseUi = beat?.pause?.let { ui.ui("p${shown - 1}") }
    val blocked = !review && ui.phase == 0 && pauseUi != null && !pauseUi.submitted
    LaunchedEffect(shown, ui.phase) { world.talk(if (ui.phase == 0) (600.0 + (beat?.say?.length ?: 0) * 55.0).coerceAtMost(5000.0) else 1200.0) }
    val scroll = rememberScrollState()
    LaunchedEffect(shown, ui.phase, pauseUi?.submitted) { if (!review && shown > 1 || ui.phase == 1) scroll.animateScrollTo(scroll.maxValue) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wu = constraints.maxWidth / 195f
        val topU = top / wu
        LaunchedEffect(topU) { world.look(18.0 + topU) }
        TowerScene(world)
        // the point, chalked on the board (written out letter by letter when it changes)
        Board(lec, Modifier.offset(x = up(44), y = up((36 + topU).toInt())).size(up(121), up(76)))
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
                PixelButton(onClose, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("x") }
                Spacer(Modifier.width(up(4)))
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.frame("wood").padding(start = up(7), end = up(7), top = up(3), bottom = up(5)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(header, style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sub, style = pixelStyle(11f, Color(0xFFFFE6B8), shadow = true))
                    }
                }
                Spacer(Modifier.width(up(30)))
            }
            Spacer(Modifier.height(up(150)))
            // the speech panel, its tail pointing up at the teacher
            Box(Modifier.weight(1f).padding(horizontal = up(4))) {
                Column(Modifier.fillMaxSize().padding(top = up(5)).frame("cream").padding(start = up(5), end = up(5), top = up(5), bottom = up(4))) {
                    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = up(5))) {
                        Spacer(Modifier.height(up(2)))
                        lec.beats.take(shown).forEachIndexed { i, b ->
                            if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = up(5)).height(up(1)).background(Color(0xFFEAD7B4)))
                            BeatView(model, lang, b, if (review) null else b.pause?.let { ui.ui("p$i") }, review)
                        }
                        if (!review && ui.phase == 1) {
                            Spacer(Modifier.height(up(6)))
                            Box(Modifier.pixelNote(Color(0xFF4FA85A), C.Out).padding(horizontal = up(4), vertical = up(1))) {
                                Text(if (lec.checks.size > 1) "讲完了，考考你（${lec.checks.size} 题）" else "讲完了，考考你", style = pixelStyle(12f, Color.White, shadow = true))
                            }
                            lec.checks.forEachIndexed { i, q ->
                                val st = ui.ui("c$i")
                                Spacer(Modifier.height(up(4)))
                                Question(q, st, lang, model)
                                if (q.s("t") != "c" && !st.submitted) {
                                    PixelButton({ evaluate(q, st); sfx?.play(if (st.correct == true) Sound.Correct else Sound.Wrong) }, Modifier.heightIn(min = up(24)), enabled = st.text.isNotBlank() || st.order.isNotEmpty(), pal = Pal.Orange) {
                                        Text("检查", style = pixelStyle(13f, Color.White, shadow = true))
                                    }
                                }
                                if (st.submitted) { Spacer(Modifier.height(up(3))); Feedback(q, st, lang, i, null) }
                                LaunchedEffect(st.submitted) { if (st.submitted) world.react(st.correct == true) }
                            }
                        }
                        Spacer(Modifier.height(up(6)))
                    }
                }
                Canvas(Modifier.offset(x = up(22)).size(up(14), up(7))) {
                    val u = size.width / 14
                    for (j in 0 until 7) {
                        val w = (j + 1) * 2f - 1
                        drawRect(Color(0xFF4A2A48), Offset((7 - w / 2 - 1) * u, j * u), Size((w + 2) * u, u))
                        drawRect(Color(0xFFFFF6E2), Offset((7 - w / 2) * u, j * u), Size(w * u, u))
                    }
                }
            }
            // bottom: back, and the teacher's next line / the checks / on to the practice
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = up(5), end = up(5), top = up(4), bottom = up(3)), horizontalArrangement = Arrangement.spacedBy(up(4))) {
                PixelButton({
                    when {
                        review -> onBack?.invoke() ?: onClose()
                        ui.phase == 1 -> ui.phase = 0
                        ui.shown > 1 -> ui.shown--
                        else -> onBack?.invoke()
                    }
                }, Modifier.width(up(30)).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream, enabled = review || ui.phase == 1 || ui.shown > 1 || onBack != null) { PxIcon("back") }
                val checksDone = lec.checks.all { ui.ui("c${lec.checks.indexOf(it)}").submitted }
                val label = when {
                    review -> "看完了"
                    blocked -> "先回答老师的问题"
                    ui.phase == 0 && shown < lec.beats.size -> "接着讲 · ${shown + 1}/${lec.beats.size}"
                    ui.phase == 0 && lec.checks.isNotEmpty() -> "讲完了 · 考考我"
                    ui.phase == 1 && !checksDone -> "先答完上面的题"
                    else -> doneLabel
                }
                BrickButton({
                    when {
                        review -> onDone()
                        ui.phase == 0 && shown < lec.beats.size -> { ui.shown = shown + 1; sfx?.play(Sound.Page) }
                        ui.phase == 0 && lec.checks.isNotEmpty() -> { ui.phase = 1; sfx?.play(Sound.Step) }
                        else -> onDone()
                    }
                }, Modifier.weight(1f).heightIn(min = up(32)).semantics { contentDescription = "讲课下一步" },
                    enabled = !blocked && !(ui.phase == 1 && !checksDone), frame = if (label == doneLabel) "green" else "orange") {
                    Text(label, style = pixelStyle(15f, Color.White, shadow = true))
                }
            }
        }
    }
}

/** The chalkboard: the lecture's title small in yellow chalk, its key pattern big in white, chalked in as it changes. */
@Composable
private fun Board(lec: Lecture, modifier: Modifier) {
    val text = lec.board
    val n by animateIntAsState(text.length, tween(text.length * 45, easing = LinearEasing), label = "chalk")
    var start by remember(text) { mutableIntStateOf(0) }
    LaunchedEffect(text) { start = 1 }
    Column(modifier.padding(horizontal = up(4), vertical = up(3)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (lec.contrast) "对比 · ${lec.title}" else lec.title, style = pixelStyle(12f, Color(0xFFFFE27A)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(up(2)))
        Box(Modifier.width(up(60)).height(up(1)).background(Color(0x66FFFFFF)))
        Spacer(Modifier.weight(1f))
        Text(stripHtml(text).take(if (start == 0) 0 else n), style = pixelStyle(if (text.length > 22) 13f else 16f, Color(0xFFF6F8F0)), textAlign = TextAlign.Center, maxLines = 3)
        Spacer(Modifier.weight(1f))
    }
}

/** One beat: what the teacher says, then its examples, table, wrong→right pairs, tip, and a question if it stops to ask. */
@Composable
private fun BeatView(model: AppModel, lang: String, b: Beat, pause: StepUi?, review: Boolean) {
    val sfx = LocalSfx.current
    if (b.say.isNotBlank()) Text(rich(b.say), style = bodyStyle(15f).copy(lineHeight = bodyStyle(15f).fontSize * 1.55f))
    if (b.ex.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        Column(Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(horizontal = up(4), vertical = up(3))) {
            b.ex.forEachIndexed { i, row ->
                if (i > 0) Spacer(Modifier.height(up(3)))
                Row(verticalAlignment = Alignment.Top) {
                    SpeakButton { model.speaker.say(stripHtml(row.getOrElse(0) { "" }), lang) }
                    Spacer(Modifier.width(up(4)))
                    Column(Modifier.weight(1f).padding(top = up(1))) {
                        Text(rich(row.getOrElse(0) { "" }), style = bodyStyle(16f))
                        row.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { Text(rich(it), style = bodyStyle(12f, C.Sub)) }
                        row.getOrNull(2)?.takeIf { it.isNotBlank() }?.let {
                            Row(Modifier.padding(top = up(1)), verticalAlignment = Alignment.Top) {
                                Box(Modifier.pixelNote(Color(0xFFF2A93A), C.Out).padding(horizontal = up(2))) { Text("看点", style = pixelStyle(9f, Color.White, shadow = true)) }
                                Spacer(Modifier.width(up(2)))
                                Text(rich(it), style = bodyStyle(12f, Color(0xFF8A5A2E)), modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
    if (b.table.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        val cols = b.table.maxOf { it.size }
        Column(Modifier.fillMaxWidth().pixelNote(Color.White, C.Out)) {
            b.table.forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(if (r == 0) Color(0xFFF6DAA8) else if (r % 2 == 0) Color(0xFFFFF8EA) else Color.White)) {
                    for (c in 0 until cols) {
                        if (c > 0) Box(Modifier.width(up(1)).fillMaxHeight().background(Color(0xFFEAD7B4)))
                        Text(rich(row.getOrElse(c) { "" }), style = if (r == 0) pixelStyle(12f) else bodyStyle(14f), modifier = Modifier.weight(1f).padding(horizontal = up(3), vertical = up(2)))
                    }
                }
            }
        }
    }
    if (b.bad.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        b.bad.forEach { e ->
            Column(Modifier.fillMaxWidth().padding(vertical = up(2))) {
                Text("✗ " + stripHtml(e.getOrElse(0) { "" }), style = bodyStyle(15f, C.Bad).copy(textDecoration = TextDecoration.LineThrough))
                Text("✓ " + stripHtml(e.getOrElse(1) { "" }), style = bodyStyle(15f, C.Good))
                e.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { Text(rich(it), style = bodyStyle(12f, C.Sub)) }
            }
        }
    }
    b.note?.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(up(4)))
        Row(Modifier.fillMaxWidth().pixelNote(Color(0xFFFFF2A8), C.Out).padding(horizontal = up(4), vertical = up(3)), verticalAlignment = Alignment.Top) {
            Text("贴士", style = pixelStyle(11f, Color(0xFFB0641A)))
            Spacer(Modifier.width(up(3)))
            Text(rich(it), style = bodyStyle(13f), modifier = Modifier.weight(1f))
        }
    }
    if (pause != null && b.pause != null) {
        Spacer(Modifier.height(up(5)))
        Box(Modifier.pixelNote(Color(0xFF4F7BD8), C.Out).padding(horizontal = up(4), vertical = up(1))) { Text("老师问", style = pixelStyle(11f, Color.White, shadow = true)) }
        Spacer(Modifier.height(up(3)))
        Question(b.pause, pause, lang, model)
        if (b.pause.s("t") != "c" && !pause.submitted) {
            PixelButton({ evaluate(b.pause, pause); sfx?.play(if (pause.correct == true) Sound.Correct else Sound.Wrong) }, Modifier.heightIn(min = up(24)), enabled = pause.text.isNotBlank(), pal = Pal.Orange) {
                Text("检查", style = pixelStyle(13f, Color.White, shadow = true))
            }
        }
        if (pause.submitted) { Spacer(Modifier.height(up(3))); Feedback(b.pause, pause, lang, 0, null) }
    }
}
