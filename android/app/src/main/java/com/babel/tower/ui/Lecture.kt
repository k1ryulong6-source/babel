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
import com.babel.core.Beat
import com.babel.core.QType
import com.babel.core.Question
import com.babel.core.Step
import com.babel.core.stripHtml
import com.babel.tower.data.LessonSession
import com.babel.tower.data.Sound

/**
 * A grammar point taught in the lesson's own panel: its key pattern, then the explanation one beat at a time (stopping
 * to ask a question now and then), then a check or two that it was understood.
 * [review]: read straight through, everything shown, nothing to answer (the 讲义 button).
 */
@Composable
fun LectureContent(model: AppModel, lang: String, lec: Step.Lecture, ses: LessonSession, review: Boolean, spread: Spread, onAnswer: (Boolean) -> Unit = {}) {
    val shown = if (review) lec.beats.size else ses.shown(lec)
    Column(Modifier.fillMaxWidth()) {
        Text((if (lec.contrast) "对比 · " else "") + lec.title, style = bodyStyle(19f, bold = true))
        if (lec.board.isNotBlank() && lec.board != lec.title) {
            Spacer(Modifier.height(up(4)))
            Blueprint(lec.board)
        }
        Spacer(Modifier.height(up(6)))
        lec.beats.take(shown).forEachIndexed { i, b ->
            if (i > 0) Spacer(Modifier.height(up(9)))
            Box(spread.mark("b$i")) { BeatMark(i + 1, lec.beats.size) }
            BeatView(model, lang, b)
            if (!review) b.pause?.let { q ->
                Spacer(Modifier.height(up(5)))
                Column(spread.mark("${lec.id}/p$i")) {
                    Box(Modifier.pixelNote(Color(0xFF4F7BD8), C.Out).padding(horizontal = up(4), vertical = up(1))) { Text("想一想", style = pixelStyle(11f, Color.White, shadow = true)) }
                    Spacer(Modifier.height(up(3)))
                    InlineQuestion(model, lang, q, "${lec.id}/p$i", ses, onAnswer)
                }
            }
        }
        if (!review && ses.checking(lec)) {
            Spacer(Modifier.height(up(6)))
            Box(spread.mark("check").pixelNote(Color(0xFF4FA85A), C.Out).padding(horizontal = up(4), vertical = up(1))) {
                Text(if (lec.checks.size > 1) "讲完了，考考你（${lec.checks.size} 题）" else "讲完了，考考你", style = pixelStyle(12f, Color.White, shadow = true))
            }
            lec.checks.forEachIndexed { i, q ->
                Spacer(Modifier.height(up(if (i == 0) 4 else 8)))
                Column(spread.mark("${lec.id}/c$i")) { InlineQuestion(model, lang, q, "${lec.id}/c$i", ses, onAnswer) }
            }
        }
    }
}

/** A question inside a lecture, with its own 检查 button. */
@Composable
private fun InlineQuestion(model: AppModel, lang: String, q: Question, key: String, ses: LessonSession, onAnswer: (Boolean) -> Unit) {
    val sfx = LocalSfx.current
    val given = ses.given(key)
    val before = remember { given != null }
    QuestionView(q, key, ses, lang, model)
    if (q.type != QType.Choice && given == null) {
        Spacer(Modifier.height(up(3)))
        PixelButton({ val ok = ses.hand(key) != false; sfx?.play(if (ok) Sound.Correct else Sound.Wrong) }, Modifier.heightIn(min = up(24)), enabled = ses.draft(key).given(q), pal = Pal.Orange) {
            Text("检查", style = pixelStyle(13f, Color.White, shadow = true))
        }
    }
    if (given != null) { Spacer(Modifier.height(up(3))); Feedback(q, key, ses, lang) }
    LaunchedEffect(given != null) { if (given != null && !before) onAnswer(given.verdict.ok != false) }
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

/** One beat: what the teacher says, then its examples, table, wrong→right pairs and tip. */
@Composable
private fun BeatView(model: AppModel, lang: String, b: Beat) {
    if (b.say.isNotBlank()) Text(rich(b.say), style = bodyStyle(16f).copy(lineHeight = bodyStyle(16f).fontSize * 1.6f))
    if (b.examples.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        Column(Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(horizontal = up(4), vertical = up(3))) {
            b.examples.forEachIndexed { i, x ->
                if (i > 0) Spacer(Modifier.height(up(3)))
                Row(verticalAlignment = Alignment.Top) {
                    SpeakButton { model.speaker.say(stripHtml(x.text), lang, b.voice) }
                    Spacer(Modifier.width(up(4)))
                    Column(Modifier.weight(1f).padding(top = up(1))) {
                        Text(rich(x.text), style = bodyStyle(16f))
                        if (x.zh.isNotBlank()) Text(rich(x.zh), style = bodyStyle(12f, C.Sub))
                        x.look.takeIf { it.isNotBlank() }?.let {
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
    if (b.mistakes.isNotEmpty()) {
        Spacer(Modifier.height(up(4)))
        b.mistakes.forEach { e ->
            Column(Modifier.fillMaxWidth().padding(vertical = up(2))) {
                Text("✗ " + stripHtml(e.wrong), style = bodyStyle(15f, C.Bad).copy(textDecoration = TextDecoration.LineThrough))
                Text("✓ " + stripHtml(e.right), style = bodyStyle(15f, C.Good))
                e.why.takeIf { it.isNotBlank() }?.let { Text(rich(it), style = bodyStyle(12f, C.Sub)) }
            }
        }
    }
    b.note.takeIf { it.isNotBlank() }?.let {
        Spacer(Modifier.height(up(4)))
        Row(Modifier.fillMaxWidth().pixelNote(Color(0xFFFFF2A8), C.Out).padding(horizontal = up(4), vertical = up(3)), verticalAlignment = Alignment.Top) {
            Text("贴士", style = pixelStyle(11f, Color(0xFFB0641A)))
            Spacer(Modifier.width(up(3)))
            Text(rich(it), style = bodyStyle(13f), modifier = Modifier.weight(1f))
        }
    }
}
