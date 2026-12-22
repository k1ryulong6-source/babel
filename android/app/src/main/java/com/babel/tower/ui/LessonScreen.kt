package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Sound
import com.babel.tower.data.UnitInfo
import com.babel.core.Answer
import com.babel.core.Cta
import com.babel.core.LessonDoc
import com.babel.core.LessonResult
import com.babel.core.Line
import com.babel.core.QType
import com.babel.core.Question
import com.babel.core.Step
import com.babel.core.Grader
import com.babel.tower.data.LessonSession

/**
 * A lesson, page by page. What comes next, what counts as right and what is asked again is [LessonSession]'s business;
 * this only draws it. [startPage] and [preset] are for tests and previews.
 */
@Composable
fun LessonScreen(
    model: AppModel, unit: UnitInfo, index: Int, onClose: () -> Unit, onFinish: (LessonDoc, LessonResult?) -> Unit, startPage: Int = -1,
    exitOnly: Boolean = false, onExitQuiz: () -> Unit = {}, onRestart: () -> Unit = {}, preset: LessonDoc? = null,
) {
    var session by remember { mutableStateOf(preset?.let { model.begin(it, exitOnly) }) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(unit.id, index) {
        if (preset == null) model.repo.lesson(model.lessonId(unit, index)).let { l -> if (l == null) missing = true else session = model.begin(l, exitOnly).apply { if (startPage >= 0) jump(startPage) } }
        else if (startPage >= 0) session?.jump(startPage)
    }
    LessonStage(model, unit, session, if (missing) "这一课还在写" else "正在搬砖…") { s, world ->
        LessonBody(model, unit, s, onClose, onFinish, onExitQuiz, onRestart, world)
    }
}

/** 旧课回顾: the next-day and next-week questions of lessons already laid, as one short run. */
@Composable
fun RecallScreen(model: AppModel, onClose: () -> Unit) {
    val lang = model.progress.lang
    var recall by remember { mutableStateOf<RecallSession?>(null) }
    LaunchedEffect(Unit) { recall = model.recall(lang); if (recall == null) onClose() }
    val unit = remember { model.next(lang)?.first ?: model.units(lang).lastOrNull() } ?: return
    LessonStage(model, unit, recall?.session, "正在搬砖…") { s, world ->
        LessonBody(model, unit, s, onClose, { _, _ -> recall?.finish(); onClose() }, {}, {}, world)
    }
}

/** The storey this lesson builds, close up, behind the page: the course of bricks grows as the lesson goes on. */
@Composable
private fun LessonStage(model: AppModel, unit: UnitInfo, session: LessonSession?, waiting: String, content: @Composable (LessonSession, TowerWorld) -> Unit) {
    val world = rememberWorld()
    remember(world) { world.site = true; world.anchor = 46.0; world.set(stageFor(model, unit.lang, model.progress.done, focus = unit)); 0 }
    val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wu = constraints.maxWidth / 195f
        LaunchedEffect(top, wu) { world.anchor = 66.0 + top / wu; world.focus() }
        TowerScene(world)
        if (session == null) Text(waiting, style = pixelStyle(14f, Color.White, shadow = true), modifier = Modifier.align(Alignment.Center))
        else content(session, world)
    }
}

@Composable
private fun LessonBody(
    model: AppModel, unit: UnitInfo, ses: LessonSession, onClose: () -> Unit, onFinish: (LessonDoc, LessonResult?) -> Unit,
    onExitQuiz: () -> Unit, onRestart: () -> Unit, world: TowerWorld,
) {
    val sfx = LocalSfx.current
    val lesson = ses.lesson
    val lang = unit.lang
    var skipAsk by remember { mutableStateOf(false) }
    var tested by remember { mutableStateOf<LessonResult?>(null) }
    /** The 讲义 reader over the lesson's lectures: which one is open. */
    var notes by remember { mutableStateOf<Int?>(null) }
    val here = ses.page
    if (here == null) { Text("这一课还没有内容。", style = pixelStyle(14f, Color.White, shadow = true)); return }
    val step = here.step
    val pages = ses.pages
    val page = ses.pageIndex
    val q = (step as? Step.Ask)?.question
    val given = ses.given(here.key)
    val ok = given?.verdict?.ok != false
    val lectures = lesson.lectures

    val slot = (lesson.id.substringAfterLast('.').toIntOrNull()?.minus(1) ?: 0).coerceIn(0, 5)
    val reacted = remember(lesson.id) { HashSet<String>() }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(here.key, given != null) {
        if (q != null && given != null && reacted.add(here.key)) {
            world.react(ok)
            streak = if (ok) streak + 1 else 0
            if (streak == 3) sfx?.play(Sound.Combo3) else if (streak == 5) sfx?.play(Sound.Combo5)
        }
    }
    val progress = ses.fraction
    LaunchedEffect(progress) { world.build = slot to progress.toDouble() }

    // a lecture on this page (or, from the 讲义 button, one read back): taught in the same panel, beat by beat
    val review = notes != null
    val lec = notes?.let { lectures[it] } ?: step as? Step.Lecture
    val shownStep = if (review) lec!! else step
    val lecScroll = rememberScrollState()
    val shown = lec?.let { ses.shown(it) } ?: 0
    val checking = lec != null && ses.checking(lec)
    LaunchedEffect(lec?.id, review, shown, checking, ses.state.given.size) {
        if (lec != null && !review && (shown > 1 || checking)) lecScroll.animateScrollTo(lecScroll.maxValue)
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        // close, the lesson's sign and the skip brick over the sky; the storey shows through below them
        Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
            PixelButton(onClose, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("x") }
            Spacer(Modifier.width(up(4)))
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.frame("wood").padding(start = up(7), end = up(7), top = up(3), bottom = up(5)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (ses.exitOnly) "出口小测 · ${lesson.title}" else lesson.title, style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(notes?.let { "讲义 · ${it + 1}/${lectures.size}" } ?: "${page + 1} / ${pages.size}", style = pixelStyle(11f, Color(0xFFFFE6B8), shadow = true))
                }
            }
            Spacer(Modifier.width(up(4)))
            if (lectures.isNotEmpty() && !ses.exitOnly) {
                PixelButton({ notes = lectures.indexOfLast { l -> pages.indexOfFirst { it.step === l } <= page }.coerceAtLeast(0) }, Modifier.size(up(26), up(27)).semantics { contentDescription = "讲义" }, pal = Pal.Cream) { PxIcon("scroll") }
                Spacer(Modifier.width(up(3)))
            }
            if (!ses.exitOnly && lesson.lectures.isNotEmpty()) PixelButton({ skipAsk = true }, Modifier.size(up(26), up(27)).semantics { contentDescription = "跳过" }, pal = Pal.Cream) { PxIcon("skip") }
            else Spacer(Modifier.width(up(26)))
        }
        Spacer(Modifier.height(up(3)))
        StepRail(pages.size, page, lang, { i -> ses.mark(i) })
        // the storey being built shows here; the foreman on it says what this page is about, and reacts
        LaunchedEffect(here.key, given != null) {
            val open = q != null && !q.type.closed
            val line = when {
                given != null && open -> mentorLine(lang, ok, page).first to (if (given.verdict.ok == null) "和参考写法比一比。" else if (ok) "要点都写到了！" else "对照要点再看看。")
                given != null -> mentorLine(lang, ok, page)
                step is Step.Lecture -> step.title to ""
                here.again -> "刚才这题错了，再来一次。" to ""
                q != null -> LessonSession.prompt(q) to ""
                else -> "改一改。" to ""
            }
            world.foremanSays(line.first, line.second)
        }
        Spacer(Modifier.height(up(70)))
        key(here.key, notes) {
            Column(Modifier.weight(1f).padding(horizontal = up(4)).frame("cream").padding(start = up(5), end = up(5), top = up(5), bottom = up(5))) {
                Column(Modifier.fillMaxSize().verticalScroll(if (lec != null) lecScroll else rememberScrollState()).padding(horizontal = up(5))) {
                    Spacer(Modifier.height(up(2)))
                    SectionWindow(shownStep, if (here.again && !review) "再来一次" else null) {
                        when (shownStep) {
                            is Step.Lecture -> LectureContent(model, lang, shownStep, ses, review) { world.react(it) }
                            is Step.Ask -> QuestionView(shownStep.question, here.key, ses, lang, model)
                            is Step.Revise -> ReviseView(shownStep, ses)
                        }
                    }
                    if (!review && q != null && given != null) {
                        Spacer(Modifier.height(up(4)))
                        Feedback(q, here.key, ses, lang, page)
                    }
                    Spacer(Modifier.height(up(6)))
                }
            }
        }
        // bottom: back + main action
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = up(5), end = up(5), top = up(4), bottom = up(3)),
            horizontalArrangement = Arrangement.spacedBy(up(4)),
        ) {
            PixelButton({ if (review) notes = notes!!.let { if (it > 0) it - 1 else null } else ses.back() },
                Modifier.width(up(30)).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream, enabled = review || page > 0) { PxIcon("back") }
            val cta = ses.cta
            val label = when {
                review -> if (notes!! + 1 < lectures.size) "下一份讲义" else "看完了"
                cta == Cta.NextBeat -> "接着讲 · ${shown + 1}/${lec!!.beats.size}"
                cta == Cta.ToChecks -> "讲完了 · 考考我"
                cta == Cta.AnswerFirst -> if (step is Step.Lecture) "先答完上面的题" else if (q?.type == QType.Choice) "选一个答案" else "检查"
                cta == Cta.Check -> "检查"
                cta == Cta.Finish -> if (ses.exitOnly) "交卷" else if (lesson.lectures.isEmpty()) "回顾完了" else "砌上这块砖"
                else -> "继续"
            }
            BrickButton(
                {
                    if (review) notes = notes!!.let { if (it + 1 < lectures.size) it + 1 else null }
                    else when (cta) {
                        Cta.Finish -> if (ses.exitOnly) tested = ses.result() else onFinish(lesson, ses.result())
                        Cta.Check -> { ses.next(); sfx?.play(if (ses.given(here.key)?.verdict?.ok != false) Sound.Correct else Sound.Wrong) }
                        else -> { ses.next(); sfx?.play(if (cta == Cta.Next) Sound.Step else Sound.Page) }
                    }
                },
                Modifier.weight(1f).heightIn(min = up(32)), enabled = review || cta != Cta.AnswerFirst,
                frame = if (!review && cta == Cta.Finish) "green" else "orange",
            ) { Text(label, style = pixelStyle(16f, Color.White, shadow = true)) }
        }
    }
    if (skipAsk) SkipDialog(
        model.sceneBrick(lang),
        onDismiss = { skipAsk = false },
        onSkip = { skipAsk = false; onFinish(lesson, null) },
        onLater = { skipAsk = false; model.progress.skip(lesson.id); onClose() },
    )
    tested?.let { r ->
        QuizResult(r.right, r.total, r.score >= .8, model.sceneBrick(lang), onLay = { onFinish(lesson, r) }, onLearn = onRestart, onHome = onClose)
    }
}

private data class Sec(val label: String, val color: Color, val light: Color, val dark: Color)

private fun sectionOf(step: Step): Sec {
    val act = step.label.ifEmpty { if (step is Step.Lecture) "理解" else "练习" }
    return when (step.section) {
        "retrieve" -> Sec(act, Color(0xFF4F7BD8), Color(0xFF86A8F0), Color(0xFF2E54A8))
        "input" -> Sec(act, Color(0xFF4FA85A), Color(0xFF8FE08A), Color(0xFF2E7A3E))
        "teach" -> Sec(act, Color(0xFFE8922E), Color(0xFFFFC46A), Color(0xFFB0641A))
        "practice" -> Sec(act, Color(0xFFD9504A), Color(0xFFFF8A7A), Color(0xFF9A2E34))
        "output" -> Sec(act, Color(0xFF8A5AC8), Color(0xFFB892F0), Color(0xFF5E3A96))
        else -> Sec(act, Color(0xFF9A6038), Color(0xFFC98A4E), Color(0xFF6A3E22))
    }
}

/** The step under a coloured tag naming its section, with the scene line. */
@Composable
private fun SectionWindow(step: Step, tag: String?, content: @Composable ColumnScope.() -> Unit) {
    val sec = sectionOf(step)
    val scene = when (step) { is Step.Ask -> step.question.scene; is Step.Revise -> step.scene; else -> "" }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.pixelNote(sec.color, C.Out).padding(start = up(4), end = up(4), top = up(1), bottom = up(1))) {
                Text(tag ?: sec.label, style = pixelStyle(12f, Color.White, shadow = true))
            }
            if (scene.isNotEmpty() && scene.length <= 40) {
                Spacer(Modifier.width(up(4)))
                Text(scene, style = pixelStyle(11f, C.Sub), modifier = Modifier.weight(1f))
            }
        }
        if (scene.length > 40) Text(rich(scene), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(3)))
        Spacer(Modifier.height(up(5)))
        content()
    }
}

@Composable
private fun Lines(lines: List<Line>, lang: String, voice: String, model: AppModel) {
    var showZh by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().pixelNote().padding(horizontal = up(5), vertical = up(4))) {
        lines.forEach { l ->
            if (l.text.isBlank()) { Spacer(Modifier.height(up(4))); return@forEach }
            Row(Modifier.padding(vertical = up(1)), verticalAlignment = Alignment.Top) {
                SpeakButton { model.speaker.say(l.text, lang, voice) }
                Spacer(Modifier.width(up(4)))
                Column(Modifier.weight(1f).padding(top = up(1))) {
                    if (l.who.isNotEmpty()) Text(l.who, style = pixelStyle(11f, C.Sub))
                    Text(rich(l.text), style = bodyStyle(16f))
                    if (showZh && l.zh.isNotBlank()) Text(rich(l.zh), style = bodyStyle(12f, C.Sub))
                }
            }
        }
        if (lines.any { it.zh.isNotBlank() }) {
            Text(if (showZh) "收起译文" else "看译文", style = pixelStyle(11f, C.Sub), modifier = Modifier.clickable { showZh = !showZh }.padding(top = up(2)))
        }
    }
    Spacer(Modifier.height(up(5)))
}

/** Going back over one's own text: the checklist, and the text itself to be changed. */
@Composable
private fun ReviseView(step: Step.Revise, ses: LessonSession) {
    if (step.text.isNotEmpty()) { Text(rich(step.text), style = bodyStyle(14f)); Spacer(Modifier.height(up(4))) }
    val ticks = ses.state.ticks[step.id].orEmpty()
    step.checks.forEachIndexed { i, c ->
        Row(Modifier.fillMaxWidth().clickable { ses.tick(step, i) }.padding(vertical = up(1)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(up(9)).pixelNote(if (i in ticks) Color(0xFF6CCB6A) else Color.White, C.Out), contentAlignment = Alignment.Center) {
                if (i in ticks) Text("✓", style = pixelStyle(9f, Color.White))
            }
            Spacer(Modifier.width(up(4)))
            Text(rich(c), style = bodyStyle(14f), modifier = Modifier.weight(1f))
        }
    }
    val text = ses.revised(step)
    if (step.of != null || step.draft.isNotEmpty()) {
        Spacer(Modifier.height(up(5)))
        Text(if (step.draft.isEmpty()) "你写的（可以直接改）" else "把这段改好", style = pixelStyle(11f, C.Sub))
        Spacer(Modifier.height(up(2)))
        InputBox(text, { ses.revise(step, it) }, enabled = true, minLines = 4)
        ses.mistakes(step).forEach { Text("· " + it, style = bodyStyle(13f, C.Bad), modifier = Modifier.padding(top = up(2))) }
    }
    if (step.model.isNotEmpty() && step.checks.indices.all { it in ticks }) {
        Spacer(Modifier.height(up(4)))
        Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) { Text("参考写法", style = pixelStyle(11f, C.Sub)); Text(rich(step.model), style = bodyStyle(15f)) }
    }
}

@Composable
private fun InputBox(value: String, onChange: (String) -> Unit, enabled: Boolean, minLines: Int = 1, placeholder: String = "在这里输入") {
    BasicTextField(
        value, onChange, enabled = enabled, textStyle = bodyStyle(16f), minLines = minLines,
        modifier = Modifier.fillMaxWidth().heightIn(min = up(20)).pixelNote(if (enabled) Color.White else C.Note, C.Out).padding(horizontal = up(4), vertical = up(4)),
        decorationBox = { inner -> Box { if (value.isEmpty()) Text(placeholder, style = bodyStyle(16f, C.Dash)); inner() } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuestionView(q: Question, key: String, ses: LessonSession, lang: String, model: AppModel) {
    val sfx = LocalSfx.current
    val given = ses.given(key)
    val a = given?.answer ?: ses.draft(key)
    val done = given != null
    if (q.lines.isNotEmpty()) Lines(q.lines, lang, q.voice, model)
    if (q.type == QType.Dictation) {
        // what is read out: the question's own line if it has one, else the answer itself; it plays once on open
        val line = q.say.ifEmpty { q.answers.firstOrNull().orEmpty() }
        LaunchedEffect(line) { if (!done) model.speaker.say(line, lang, q.voice) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SpeakButton { model.speaker.say(line, lang, q.voice) }
            Spacer(Modifier.width(up(4)))
            Text("听写：听句子，把它写下来", style = pixelStyle(13f), modifier = Modifier.weight(1f))
        }
        if (q.zh.isNotEmpty()) Text("提示：${q.zh}", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2)))
    } else {
        if (q.say.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = up(4))) {
                SpeakButton { model.speaker.say(q.say, lang, q.voice) }
                Spacer(Modifier.width(up(4)))
                Text(if (done) q.say else "先听，再回答（点喇叭可以重播）", style = bodyStyle(14f, if (done) C.Ink else C.Sub), modifier = Modifier.weight(1f))
            }
            LaunchedEffect(q.say) { if (!done) model.speaker.say(q.say, lang, q.voice) }
        }
        if (q.type == QType.Translate) {
            Text("翻译成${com.babel.tower.data.Langs.long(lang)}", style = pixelStyle(11f, C.Sub))
            if (q.zh.isNotEmpty()) Text(rich(q.zh), style = bodyStyle(17f, bold = true))
        }
        if (q.text.isNotEmpty()) Text(rich(q.text), style = bodyStyle(if (q.type.closed && q.text.length < 80) 17f else 15f, bold = q.type == QType.Choice || q.type == QType.Fill))
        if (q.type != QType.Translate && q.zh.isNotEmpty()) Text(rich(q.zh), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(1)))
    }
    if (q.instruction.isNotEmpty()) Text(rich(q.instruction), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2)))
    if (q.hint.isNotEmpty() && !done) Text("提示：${q.hint}", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2)))
    if (!q.type.closed && !done) (q.needs.map { it.text } + q.rubric).filter { it.isNotEmpty() }.forEach { Text("· $it", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(1))) }
    Spacer(Modifier.height(up(5)))

    when {
        q.type == QType.Choice -> q.options.forEachIndexed { i, o ->
            val pal = when { !done -> Pal.Cream; i == q.right -> Pal.Green; i == a.choice -> Pal.Red; else -> Pal.Cream }
            PixelButton(
                { if (!done) sfx?.play(if (ses.choose(key, i) == true) Sound.Correct else Sound.Wrong) },
                Modifier.fillMaxWidth().heightIn(min = up(24)).padding(bottom = up(3)), pal = pal, raised = !(done && (i == q.right || i == a.choice)),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(up(12)).pixelNote(if (pal == Pal.Cream) Pal.lang(lang).base else Color.White.copy(alpha = 0.25f), C.Out), contentAlignment = Alignment.Center) {
                        Text("ABCDEF".getOrElse(i) { ' ' }.toString(), style = pixelStyle(11f, Color.White, shadow = true))
                    }
                    Spacer(Modifier.width(up(4)))
                    Text(rich(o), style = bodyStyle(15f, if (pal == Pal.Cream) C.Ink else Color.White), modifier = Modifier.weight(1f))
                    if (done && i == q.right) Text("✓", style = pixelStyle(13f, Color.White))
                    else if (done && i == a.choice) Text("✗", style = pixelStyle(13f, Color.White))
                }
            }
        }
        q.type == QType.Order -> {
            Column(Modifier.fillMaxWidth().heightIn(min = up(20)).pixelNote(Color.White, C.Out).padding(up(4))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                    a.order.forEach { i -> Chip(q.pieces.getOrElse(i) { "" }, Pal.Orange) { ses.type(key, a.copy(order = a.order - i)) } }
                }
            }
            Spacer(Modifier.height(up(4)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                q.pieces.forEachIndexed { i, p -> if (i !in a.order) Chip(p, Pal.Cream) { ses.type(key, a.copy(order = a.order + i)) } }
            }
        }
        q.type == QType.Fill && q.blanks > 1 -> for (i in 0 until q.blanks) {
            InputBox(a.blanks.getOrElse(i) { "" }, { t -> ses.type(key, Answer(blanks = List(q.blanks) { j -> if (j == i) t else a.blanks.getOrElse(j) { "" } })) }, enabled = !done, placeholder = "第 ${i + 1} 空")
            Spacer(Modifier.height(up(3)))
        }
        else -> InputBox(a.text, { ses.type(key, Answer(text = it)) }, enabled = !done, minLines = if (!q.type.closed) 4 else if (q.type == QType.Fill) 1 else 2, placeholder = if (q.type == QType.Fill) "填空" else "在这里输入")
    }
}

@Composable
private fun Chip(text: String, pal: BtnPal, onClick: () -> Unit) {
    PixelButton(onClick, Modifier.heightIn(min = up(22)), pal = pal) {
        Text(text, style = bodyStyle(15f, pal.text))
    }
}

@Composable
internal fun Feedback(q: Question, key: String, ses: LessonSession, lang: String, page: Int) {
    val g = ses.given(key) ?: return
    val v = g.verdict
    val ok = v.ok != false
    val open = !q.type.closed
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().pixelNote(if (ok) Color(0xFFE2F4D8) else Color(0xFFFBE0D8), if (ok) Color(0xFF8CC47E) else Color(0xFFE59A8A)).padding(horizontal = up(5), vertical = up(4))) {
            val label = when {
                v.ok == null -> "写好了，和参考写法比一比"
                open -> if (ok) "要点都写到了！" else "对照下面的要点再看看。"
                ok -> "答对了"
                q.type == QType.Choice -> "选错了"
                v.close -> "差一点点"
                else -> "还不对"
            }
            Text(if (ok) "✓ $label" else "✗ $label", style = pixelStyle(13f, if (ok) C.Good else C.Bad))
            if (v.hint.isNotEmpty()) { Spacer(Modifier.height(up(2))); Text(rich(v.hint), style = bodyStyle(14f, if (ok || q.type == QType.Choice) C.Ink else C.Bad)) }
            if (q.type == QType.Choice && !ok) q.why.getOrNull(q.right)?.takeIf { it.isNotEmpty() }?.let { Spacer(Modifier.height(up(2))); Text(rich("正确：$it"), style = bodyStyle(14f, C.Good)) }
        }
        if (open || !ok) q.needs.forEachIndexed { i, n ->
            val pass = v.met.getOrElse(i) { false }
            if (n.text.isNotEmpty()) Text((if (pass) "✓ " else "✗ ") + n.text, style = bodyStyle(13f, if (pass) C.Good else C.Bad), modifier = Modifier.padding(top = up(2)))
        }
        if (open) q.rubric.forEach { Text("□ $it", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2))) }
        // a right answer needs no other one next to it, unless it was put differently
        val model = when {
            q.type == QType.Choice -> ""
            open -> q.model
            !ok -> v.nearest.ifEmpty { q.answers.firstOrNull().orEmpty() }
            else -> q.model.takeIf { Grader.key(it, q.type, lang) != Grader.key(g.answer.line(q), q.type, lang) }.orEmpty()
        }
        if (model.isNotEmpty()) {
            Spacer(Modifier.height(up(4)))
            Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) {
                Text(if (open) "参考写法" else if (ok) "也可以这样写" else "参考答案", style = pixelStyle(11f, C.Sub))
                Text(rich(model), style = bodyStyle(15f))
            }
        }
        if (q.explain.isNotEmpty()) { Spacer(Modifier.height(up(3))); Text(rich(q.explain), style = bodyStyle(13f, C.Sub)) }
        if (q.type != QType.Choice && !ok) {
            Spacer(Modifier.height(up(4)))
            Row(horizontalArrangement = Arrangement.spacedBy(up(3))) {
                PixelButton({ ses.retry(key) }, Modifier.weight(1f).heightIn(min = up(24)), pal = Pal.Cream) { Text("改一改再交", style = pixelStyle(12f)) }
                if (Grader.arguable(q)) PixelButton({ ses.judge(key, true) }, Modifier.weight(1f).heightIn(min = up(24)), pal = Pal.Cream) { Text("我写的也对", style = pixelStyle(12f)) }
            }
        }
    }
}

@Composable
private fun Overlay(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) {
    HydraulicSheet(onDismiss) { close -> content(close) }
}

@Composable
private fun SkipDialog(bricks: List<Color>, onDismiss: () -> Unit, onSkip: () -> Unit, onLater: () -> Unit) {
    Overlay(onDismiss) { close ->
        Text("跳过这一课？", style = pixelStyle(16f))
        Spacer(Modifier.height(up(7)))
        BrickButton({ close(onSkip) }, Modifier.fillMaxWidth().heightIn(min = up(30)), colors = bricks) { Text("跳过", style = pixelStyle(14f, Color.White, shadow = true)) }
        Spacer(Modifier.height(up(4)))
        BrickButton({ close(onLater) }, Modifier.fillMaxWidth().heightIn(min = up(30)), colors = listOf(Color(0xFFE8D7B8), Color(0xFFD2BC96), Color(0xFFAE9672), Color(0xFF7E6A52))) {
            Text("以后再学", style = pixelStyle(13f, C.Ink))
        }
        Spacer(Modifier.height(up(4)))
        PixelButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = up(26)), pal = Pal.Cream) { Text("继续学", style = pixelStyle(13f)) }
    }
}

@Composable
private fun QuizResult(ok: Int, n: Int, pass: Boolean, bricks: List<Color>, onLay: () -> Unit, onLearn: () -> Unit, onHome: () -> Unit) {
    Overlay({}) { _ ->
        Text(if (pass) "小测通过！" else "还差一点", style = pixelStyle(17f, if (pass) C.Good else C.Bad))
        Spacer(Modifier.height(up(2)))
        Text("答对 $ok / $n 题" + if (pass) "，这块砖可以砌上了。" else "，要答对八成才算会了。", style = bodyStyle(14f))
        Spacer(Modifier.height(up(7)))
        if (pass) {
            BrickButton(onLay, Modifier.fillMaxWidth().heightIn(min = up(30)), colors = bricks) { Text("砌上这块砖", style = pixelStyle(14f, Color.White, shadow = true)) }
        } else {
            BrickButton(onLearn, Modifier.fillMaxWidth().heightIn(min = up(30)), colors = bricks) { Text("从头学这一课", style = pixelStyle(14f, Color.White, shadow = true)) }
            Spacer(Modifier.height(up(4)))
            PixelButton(onHome, Modifier.fillMaxWidth().heightIn(min = up(26)), pal = Pal.Cream) { Text("回到塔下", style = pixelStyle(13f)) }
        }
    }
}

/** A small grey heading inside the page, with a rule after it. */
@Composable
internal fun Heading(text: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = up(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = pixelStyle(11f, C.Sub))
        Spacer(Modifier.width(up(3)))
        Box(Modifier.weight(1f).height(up(1)).background(C.PaperEdge))
    }
}
