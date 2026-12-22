package com.babel.tower.ui

import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.drawBehind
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
    val voice: String? = null,   // accent for this beat's example speakers, e.g. "es-MX" when two accents are compared
)

/** A grammar point as the teacher teaches it (spec: docs/LESSON_V3.md §2.1 on the course branch). */
data class Lecture(val title: String, val board: String, val contrast: Boolean, val beats: List<Beat>, val checks: List<JsonObject>)

/** v3 `lecture` steps as they are; old v2 `teach` steps (body / ex / err / ask) become a short lecture. */
fun lectureOf(step: JsonObject): Lecture? = when (step.s("t")) {
    "lecture" -> Lecture(
        step.s("title").orEmpty(), step.s("board") ?: step.s("title").orEmpty(), step.s("kind") == "contrast",
        step.arr("beats")?.mapNotNull { it as? JsonObject }?.map { b ->
            Beat(b.s("say").orEmpty(), b["ex"].rows(), b["table"].rows(), b["bad"].rows(), b.s("note"), b.obj("pause"), b.s("voice"))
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
    val sub = androidx.compose.runtime.mutableStateMapOf<String, StepUi>()
    val tops = HashMap<Int, Float>()           // where each part starts on screen (-1: the checks)
    fun ui(k: String) = sub.getOrPut(k) { StepUi() }
}

/** The main button while a lecture waits for an answer: it takes the learner to the question. */
const val TO_QUESTION = "去答题 ↓"

/** What the main button says while a lecture is on the page; null once it is done (the page's own label then). */
fun lectureLabel(lec: Lecture, ui: LectureUi, review: Boolean): String? {
    val shown = if (review) lec.beats.size else ui.shown.coerceIn(1, maxOf(1, lec.beats.size))
    val blocked = !review && ui.phase == 0 && lec.beats.getOrNull(shown - 1)?.pause != null && !ui.ui("p${shown - 1}").submitted
    return when {
        review -> null
        blocked -> TO_QUESTION
        ui.phase == 0 && shown < lec.beats.size -> "接着讲 · ${shown + 1}/${lec.beats.size}"
        ui.phase == 0 && lec.checks.isNotEmpty() -> "讲完了 · 考考我"
        ui.phase == 1 && !lec.checks.indices.all { ui.ui("c$it").submitted } -> TO_QUESTION
        else -> null
    }
}

/** The main button pressed while [lectureLabel] is not null: the next beat, or on to the checks. Returns false when blocked. */
fun lectureNext(lec: Lecture, ui: LectureUi): Boolean {
    val shown = ui.shown.coerceIn(1, maxOf(1, lec.beats.size))
    return when {
        ui.phase == 0 && lec.beats.getOrNull(shown - 1)?.pause != null && !ui.ui("p${shown - 1}").submitted -> false
        ui.phase == 0 && shown < lec.beats.size -> { ui.shown = shown + 1; true }
        ui.phase == 0 && lec.checks.isNotEmpty() -> { ui.phase = 1; true }
        else -> false
    }
}

/** The back button on a lecture page: un-show the last beat first. Returns false when there is nothing left to take back. */
fun lectureBack(ui: LectureUi): Boolean = when {
    ui.phase == 1 -> { ui.phase = 0; true }
    ui.shown > 1 -> { ui.shown--; true }
    else -> false
}

/**
 * A grammar point taught in the lesson's own panel: its key pattern, then the explanation one beat at a time (stopping
 * to ask a question now and then), then a check or two that it was understood.
 * [review]: read straight through, everything shown, nothing to answer (the 讲义 button).
 */
@Composable
fun LectureContent(model: AppModel, lang: String, lec: Lecture, ui: LectureUi, review: Boolean, onAnswer: (Boolean) -> Unit = {}) {
    val sfx = LocalSfx.current
    val shown = if (review) lec.beats.size else ui.shown.coerceIn(1, maxOf(1, lec.beats.size))
    Column(Modifier.fillMaxWidth()) {
        Text((if (lec.contrast) "对比 · " else "") + lec.title, style = bodyStyle(19f, bold = true))
        if (lec.board.isNotBlank() && lec.board != lec.title) {
            Spacer(Modifier.height(up(4)))
            Blueprint(lec.board)
        }
        Spacer(Modifier.height(up(6)))
        lec.beats.take(shown).forEachIndexed { i, b ->
            if (i > 0) Spacer(Modifier.height(up(9)))
            Box(Modifier.onGloballyPositioned { ui.tops[i] = it.positionInRoot().y }) { BeatMark(i + 1, lec.beats.size) }
            val pause = if (review) null else b.pause?.let { ui.ui("p$i") }
            BeatView(model, lang, b, pause, review)
            if (pause != null) LaunchedEffect(pause.submitted) { if (pause.submitted) onAnswer(pause.correct == true) }
        }
        if (!review && ui.phase == 1) {
            Spacer(Modifier.height(up(6)))
            Box(Modifier.onGloballyPositioned { ui.tops[-1] = it.positionInRoot().y }.pixelNote(Color(0xFF4FA85A), C.Out).padding(horizontal = up(4), vertical = up(1))) {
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
                LaunchedEffect(st.submitted) { if (st.submitted) onAnswer(st.correct == true) }
            }
        }
    }
}

/** The pattern of a grammar point drawn like a site blueprint: white on squared blue paper. */
@Composable
private fun Blueprint(text: String) {
    val u = LocalU.current
    Column(Modifier.fillMaxWidth().drawBehind {
        drawRect(Color(0xFF2B2748))
        drawRect(Color(0xFF3F6FB4), Offset(u, u), Size(size.width - 2 * u, size.height - 2 * u))
        val step = 6 * u
        var x = u + step
        while (x < size.width - u) { drawRect(Color(0x22FFFFFF), Offset(x, u), Size(u / 2, size.height - 2 * u)); x += step }
        var y = u + step
        while (y < size.height - u) { drawRect(Color(0x22FFFFFF), Offset(u, y), Size(size.width - 2 * u, u / 2)); y += step }
        drawRect(Color(0x55FFFFFF), Offset(3 * u, 3 * u), Size(size.width - 6 * u, u / 2))
        drawRect(Color(0x55FFFFFF), Offset(3 * u, size.height - 3.5f * u), Size(size.width - 6 * u, u / 2))
        drawRect(Color(0x55FFFFFF), Offset(3 * u, 3 * u), Size(u / 2, size.height - 6 * u))
        drawRect(Color(0x55FFFFFF), Offset(size.width - 3.5f * u, 3 * u), Size(u / 2, size.height - 6 * u))
    }.padding(horizontal = up(8), vertical = up(6))) {
        Text("句型图纸", style = pixelStyle(10f, Color(0xFFBFD6F5)))
        Spacer(Modifier.height(up(2)))
        text.split('｜', '|', '\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
            Text(rich(it, Color(0xFFFFE27A)), style = bodyStyle(16f, Color.White).copy(lineHeight = bodyStyle(16f).fontSize * 1.45f), modifier = Modifier.padding(vertical = up(1)))
        }
    }
}

/** A small brick with the beat's number, so a long explanation reads in counted steps. */
@Composable
private fun BeatMark(n: Int, of: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = up(3))) {
        Box(Modifier.size(up(14), up(9)).pixelNote(Color(0xFFDB7148), C.Out), contentAlignment = Alignment.Center) {
            Text("$n", style = pixelStyle(10f, Color.White, shadow = true))
        }
        Spacer(Modifier.width(up(3)))
        Box(Modifier.weight(1f).height(up(1)).background(Color(0xFFEAD7B4)))
        Spacer(Modifier.width(up(3)))
        Text("$n/$of", style = pixelStyle(9f, C.Dash))
    }
}

/** One beat: what the teacher says, then its examples, table, wrong→right pairs, tip, and a question if it stops to ask. */
@Composable
private fun BeatView(model: AppModel, lang: String, b: Beat, pause: StepUi?, review: Boolean) {
    val sfx = LocalSfx.current
    if (b.say.isNotBlank()) Text(rich(b.say), style = bodyStyle(16f).copy(lineHeight = bodyStyle(16f).fontSize * 1.6f))
    if (b.ex.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        Column(Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(horizontal = up(4), vertical = up(3))) {
            b.ex.forEachIndexed { i, row ->
                if (i > 0) Spacer(Modifier.height(up(3)))
                Row(verticalAlignment = Alignment.Top) {
                    SpeakButton { model.speaker.say(stripHtml(row.getOrElse(0) { "" }), lang, b.voice) }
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
        Box(Modifier.pixelNote(Color(0xFF4F7BD8), C.Out).padding(horizontal = up(4), vertical = up(1))) { Text("想一想", style = pixelStyle(11f, Color.White, shadow = true)) }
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
