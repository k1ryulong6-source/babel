package com.babel.tower.ui

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.babel.core.Answer
import com.babel.core.Cta
import com.babel.core.Grader
import com.babel.core.LessonDoc
import com.babel.core.LessonResult
import com.babel.core.Line
import com.babel.core.QType
import com.babel.core.Question
import com.babel.core.Step
import com.babel.core.stripHtml
import com.babel.tower.data.LessonSession
import com.babel.tower.data.Sound
import com.babel.tower.data.UnitInfo
import kotlinx.coroutines.launch

/**
 * A lesson, page by page. What comes next, what counts as right and what is asked again is [LessonSession]'s business;
 * this only draws it. [startPage] and [preset] are for tests and previews.
 */
@Composable
fun LessonScreen(
    model: AppModel, unit: UnitInfo, index: Int, onClose: () -> Unit, onFinish: (LessonDoc, LessonResult?) -> Unit, startPage: Int = -1,
    exitOnly: Boolean = false, onExitQuiz: () -> Unit = {}, onRestart: () -> Unit = {}, preset: LessonDoc? = null,
) {
    var session by remember { mutableStateOf(preset?.let { model.begin(it, exitOnly).apply { if (startPage >= 0) jump(startPage) } }) }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(unit.id, index) {
        if (preset != null) return@LaunchedEffect
        val l = model.repo.lesson(model.lessonId(unit, index))
        if (l == null) missing = true else session = model.begin(l, exitOnly).apply { if (startPage >= 0) jump(startPage) }
    }
    LessonStage(model, unit, session, if (missing) "这一课还在写" else "正在搬砖…") { s, world ->
        LessonBody(model, unit, s, false, onClose, onFinish, onRestart, world)
    }
}

/** 旧课回顾: the next-day and next-week questions of lessons already laid, as one short run at the storey they built. */
@Composable
fun RecallScreen(model: AppModel, onClose: () -> Unit) {
    val lang = model.progress.lang
    var recall by remember { mutableStateOf<RecallSession?>(null) }
    var result by remember { mutableStateOf<LessonResult?>(null) }
    LaunchedEffect(Unit) { recall = model.recall(lang); if (recall == null) onClose() }
    val unit = remember {
        val from = model.progress.dueRecalls(lang).firstOrNull()?.lesson?.substringBeforeLast('.')
        model.units(lang).firstOrNull { it.id == from } ?: model.next(lang)?.first ?: model.units(lang).lastOrNull()
    } ?: return
    LessonStage(model, unit, recall?.session, "正在搬砖…") { s, world ->
        LessonBody(model, unit, s, true, onClose, { _, r -> recall?.finish(); result = r; if (r == null) onClose() }, {}, world)
    }
    result?.let { r -> RecallResult(r, onClose) }
}

/** The storey this lesson builds, close up, behind the page: the course of bricks grows as the lesson goes on. */
@Composable
private fun LessonStage(model: AppModel, unit: UnitInfo, session: LessonSession?, waiting: String, content: @Composable (LessonSession, TowerWorld) -> Unit) {
    val world = rememberWorld()
    remember(world) { world.site = true; world.anchor = 46.0; world.set(stageFor(model, unit.lang, model.progress.done, focus = unit)); 0 }
    val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wu = constraints.maxWidth / 195f
        LaunchedEffect(top, wu) { world.anchor = 66.0 + top / wu; world.ceiling = 50.0 + top / wu; world.focus() }
        TowerScene(world)
        if (session == null) Text(waiting, style = pixelStyle(14f, Color.White, shadow = true), modifier = Modifier.align(Alignment.Center))
        else content(session, world)
    }
}

/** The main button while a lecture waits for an answer: it takes the learner to the question. */
const val TO_QUESTION = "去答题 ↓"

@Composable
private fun LessonBody(
    model: AppModel, unit: UnitInfo, ses: LessonSession, recall: Boolean, onClose: () -> Unit, onFinish: (LessonDoc, LessonResult?) -> Unit,
    onRestart: () -> Unit, world: TowerWorld,
) {
    val sfx = LocalSfx.current
    val lesson = ses.lesson
    val lang = unit.lang
    var skipAsk by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var tested by remember { mutableStateOf<LessonResult?>(null) }
    /** The 讲义 reader over the lesson's lectures: which one is open. */
    var notes by remember { mutableStateOf<Int?>(null) }
    val here = ses.page
    if (here == null) {
        Text("这一课还没有内容。", style = pixelStyle(14f, Color.White, shadow = true)); return
    }
    val step = here.step
    val pages = ses.pages
    val page = ses.pageIndex
    val q = (step as? Step.Ask)?.question
    val given = ses.given(here.key)
    val ok = given?.verdict?.ok != false
    val lectures = lesson.lectures
    val cta = ses.cta

    val slot = (lesson.id.substringAfterLast('.').toIntOrNull()?.minus(1) ?: 0).coerceIn(0, 5)
    // answered before this screen opened (a lesson gone on with): nobody cheers for those again
    val reacted = remember(lesson.id) { ses.state.given.keys.toHashSet() }
    // the brick of an answered page lies on the rail once it has landed there
    val landed = remember(lesson.id) { mutableStateListOf<Int>().apply { addAll(ses.pages.indices.filter { ses.pages[it].key in reacted }) } }
    // where each answer was given on the screen (px): its brick flies up from there
    val spots = remember(lesson.id) { HashMap<String, Rect>() }
    val rail = remember { Rail() }
    val fx = LocalFx.current
    val laying = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    var turn by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(here.key, given != null) {
        if (q != null && given != null && reacted.add(here.key)) {
            world.react(ok)
            streak = if (ok) streak + 1 else 0
            if (streak == 3) sfx?.play(Sound.Combo3) else if (streak == 5) sfx?.play(Sound.Combo5)
            val from = spots[here.key]
            if (ok && from != null && rail.width > 0) fx.fly(from.center, rail.place(page), laying, wait = 230, w1 = rail.brickWidth()) {
                landed.add(page); sfx?.play(Sound.Lay, 0.6f); fx.dust(rail.place(page), rail.brickWidth() * fx.u, 6)
            } else { kotlinx.coroutines.delay(260); landed.add(page) }
        }
    }
    val progress = ses.fraction
    // going back over old lessons builds nothing: their storey stands
    if (!recall) LaunchedEffect(progress) { world.build = slot to progress.toDouble() }

    // a lecture on this page (or, from the 讲义 button, one read back): taught in the same panel, beat by beat
    val review = notes != null
    val lec = notes?.let { lectures[it] } ?: step as? Step.Lecture
    val paper: Step = if (review) lec!! else step
    val lecScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val shown = lec?.let { ses.shown(it) } ?: 0
    val checking = lec != null && ses.checking(lec)
    // where the panel and each part of the lecture sit, so the next part opens at its first line, not its last
    val spread = remember(here.key, notes) { Spread() }
    LaunchedEffect(here.key, review, shown, checking) {
        if (lec != null && !review && (shown > 1 || checking)) {
            repeat(3) { withFrameNanos { } }
            spread.to(if (checking) "check" else "b${shown - 1}")?.let { lecScroll.animateScrollTo((lecScroll.value + it).coerceAtLeast(0)) }
        }
    }
    val openGiven = if (lec != null && !review) ses.open.keys.filter { ses.given(it) != null } else emptyList()
    val seen = remember(here.key) { openGiven.toHashSet() }
    LaunchedEffect(openGiven.size) {
        // an answer brings its explanation: pull it into view, but never push the question itself off the top
        val key = openGiven.firstOrNull { seen.add(it) } ?: return@LaunchedEffect
        repeat(3) { withFrameNanos { } }
        lecScroll.animateScrollTo((lecScroll.value + spread.reveal(key)).coerceAtLeast(0))
    }
    // while a long explanation is being read the site draws back to a strip and the page takes the room
    val reading = lec != null && (review || shown > 1 || checking)
    val sky by animateFloatAsState(if (reading) 38f else 70f, tween(420), label = "sky")
    val anchor0 = remember { world.anchor }
    LaunchedEffect(reading) { world.anchor = anchor0 - if (reading) 32 else 0; world.refocus() }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        // close, the lesson's sign and the menu over the sky; the storey shows through below them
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
            if (!recall && (!ses.exitOnly || lectures.isNotEmpty())) PixelButton({ menu = true }, Modifier.size(up(26), up(27)).semantics { contentDescription = "菜单" }, pal = Pal.Cream) { PxIcon("menu") }
            else Spacer(Modifier.width(up(26)))
        }
        Spacer(Modifier.height(up(3)))
        StepRail(pages.size, page, lang, { i -> if (i >= page && i !in landed) 0 else ses.mark(i) }, rail = rail)
        // the storey being built shows here; the foreman on it says what this page is about, and reacts
        LaunchedEffect(here.key, given != null, reading) {
            val open = q != null && !q.type.closed
            val line = when {
                given != null && open -> mentorLine(lang, ok, page).first to (if (given.verdict.ok == null) "和参考写法比一比。" else if (ok) "要点都写到了！" else "对照要点再看看。")
                given != null -> mentorLine(lang, ok, page)
                step is Step.Lecture -> step.title to ""
                here.again -> "刚才这题错了，再来一次。" to ""
                q != null -> LessonSession.prompt(q) to ""
                else -> "改一改。" to ""
            }
            if (reading) world.hush() else world.foremanSays(line.first, line.second)
        }
        Box(Modifier.fillMaxWidth().height(up(sky)), contentAlignment = Alignment.TopEnd) {
            if (streak >= 3 && q != null && given != null) key(streak) {
                Row(Modifier.padding(end = up(6), top = up(5)).arrive(0, wait = 420, from = -14f).frame("gold").padding(start = up(6), end = up(7), top = up(4), bottom = up(6)), verticalAlignment = Alignment.CenterVertically) {
                    Flame(); Spacer(Modifier.width(up(3)))
                    Text("连对 $streak", style = pixelStyle(14f, C.Ink))
                }
            }
        }
        // a question's sheet is only as tall as it needs to be and sits by the thumb; the site shows above it
        key(here.key, notes) { BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            val least = (maxHeight - up(98)).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxWidth().then(if (lec != null) Modifier.fillMaxHeight() else Modifier.heightIn(min = least)).padding(horizontal = up(4)).frame("cream").padding(start = up(5), end = up(5), top = up(5), bottom = up(7))) {
                Column(Modifier.fillMaxWidth().onGloballyPositioned { spread.top = it.positionInRoot().y; spread.height = it.size.height.toFloat() }.verticalScroll(if (lec != null) lecScroll else rememberScrollState()).padding(horizontal = up(5))) {
                    Spacer(Modifier.height(up(2)))
                    // the sheet stays; what is written on it slides in from the side the page was turned to
                    Box(Modifier.turnIn(turn)) { SectionWindow(paper, if (here.again && !review) "再来一次" else null) {
                        when (paper) {
                            is Step.Lecture -> LectureContent(model, lang, paper, ses, review, spread) { world.react(it) }
                            is Step.Ask -> QuestionView(paper.question, here.key, ses, lang, model) { spots[here.key] = it }
                            is Step.Revise -> ReviseView(paper, ses)
                        }
                    } }
                    Spacer(Modifier.height(up(if (lec != null) 6 else 2)))
                }
            }
        } }
        val last = cta == Cta.Finish
        val advance: () -> Unit = {
            if (!last) { turn = 1; ses.next(); sfx?.play(Sound.Step) }
            else if (ses.exitOnly) tested = ses.result()
            else onFinish(lesson, ses.result())
        }
        val nextLabel = when { !last -> "继续"; ses.exitOnly -> "交卷"; recall -> "验完了"; else -> "砌上这块砖" }
        // the tile takes its verdict first, then the plank with the explanation comes up
        var verdict by remember(here.key) { mutableStateOf(given != null) }
        LaunchedEffect(here.key, given != null) { if (given != null && !verdict) kotlinx.coroutines.delay(300); verdict = given != null }
        val asking = q != null && !review
        if (asking && given != null && verdict) {
            // answered: the verdict rises from the bottom on a green / red plank, with the way on
            FeedbackSheet(q!!, here.key, ses, lang, page, nextLabel, last, advance)
        } else Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = up(5), end = up(5), top = up(4), bottom = up(3)),
            horizontalArrangement = Arrangement.spacedBy(up(4)),
        ) {
            PixelButton({ if (review) notes = notes!!.let { if (it > 0) it - 1 else null } else { turn = -1; ses.back() } },
                Modifier.width(up(30)).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream, enabled = review || page > 0) { PxIcon("back") }
            val label = when {
                review -> if (notes!! + 1 < lectures.size) "下一份讲义" else "看完了"
                asking && (given != null || cta == Cta.AnswerFirst || cta == Cta.Check) -> if (q?.type == QType.Choice) "选一个答案" else "检查"
                cta == Cta.NextBeat -> "接着讲 · ${shown + 1}/${lec!!.beats.size}"
                cta == Cta.ToChecks -> "讲完了 · 考考我"
                cta == Cta.AnswerFirst -> TO_QUESTION
                else -> nextLabel
            }
            val idle = asking && (given != null || cta == Cta.AnswerFirst)
            BrickButton(
                {
                    when {
                        review -> notes = notes!!.let { if (it + 1 < lectures.size) it + 1 else null }
                        cta == Cta.AnswerFirst -> ses.open.keys.firstOrNull { ses.given(it) == null }?.let(spread::to)?.let { y -> scope.launch { lecScroll.animateScrollTo((lecScroll.value + y).coerceAtLeast(0)) } }
                        cta == Cta.Check -> { ses.next(); sfx?.play(if (ses.given(here.key)?.verdict?.ok != false) Sound.Correct else Sound.Wrong) }
                        cta == Cta.NextBeat || cta == Cta.ToChecks -> { ses.next(); sfx?.play(Sound.Page) }
                        else -> advance()
                    }
                },
                Modifier.weight(1f).heightIn(min = up(32)), enabled = !idle, frame = if (!review && last && !asking) "green" else "orange",
            ) { Text(label, style = pixelStyle(16f, if (idle) Color(0xFF8A6458) else Color.White, shadow = !idle)) }
        }
    }
    if (menu) LessonMenu(
        hasNotes = lectures.isNotEmpty(), canSkip = !ses.exitOnly,
        onDismiss = { menu = false },
        onNotes = { menu = false; notes = lectures.indexOfLast { l -> pages.indexOfFirst { it.step === l } <= page }.coerceAtLeast(0) },
        onSkip = { menu = false; skipAsk = true },
    )
    if (skipAsk) SkipDialog(
        model.sceneBrick(lang),
        onDismiss = { skipAsk = false },
        onSkip = { skipAsk = false; onFinish(lesson, null) },
        onLater = { skipAsk = false; model.progress.skip(lesson.id); onClose() },
    )
    tested?.let { r -> QuizResult(r.right, r.total, r.score >= .8, model.sceneBrick(lang), onLay = { onFinish(lesson, r) }, onLearn = onRestart, onHome = onClose) }
}

/** Where the parts of the page on show sit (px in the window), for scrolling to them. */
class Spread {
    var top = 0f
    var height = 0f
    private val parts = HashMap<String, Pair<Float, Float>>()
    /** Marks a part of the page as [name]. */
    fun mark(name: String) = Modifier.onGloballyPositioned { parts[name] = it.positionInRoot().y.let { y -> y to y + it.size.height } }
    /** How far to scroll for [name] to start at the top of the panel. */
    fun to(name: String): Int? = parts[name]?.let { (it.first - top).toInt() }
    /** How far to scroll for all of [name] to show, or its start if it is too long for that. */
    fun reveal(name: String): Int = parts[name]?.let { (a, b) -> minOf(maxOf(0f, b - top - height), maxOf(0f, a - top)).toInt() } ?: 0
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
            if (scene.isNotEmpty() && scene.length <= 26) {
                Spacer(Modifier.width(up(4)))
                Text(rich(scene), style = pixelStyle(11f, C.Sub), modifier = Modifier.weight(1f))
            }
        }
        if (scene.length > 26) Text(rich(scene), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(3)))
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
    if (step.of != null || step.draft.isNotEmpty()) {
        Spacer(Modifier.height(up(5)))
        Text(if (step.draft.isEmpty()) "你写的（可以直接改）" else "把这段改好", style = pixelStyle(11f, C.Sub))
        Spacer(Modifier.height(up(2)))
        InputBox(ses.revised(step), { ses.revise(step, it) }, enabled = true, minLines = 4)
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

private val GAP = Regex("_{2,}|＿{2,}")

/** A question and the place to answer it. [onSpot] hears where on the screen (px) that is, once it is being answered. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuestionView(q: Question, key: String, ses: LessonSession, lang: String, model: AppModel, onSpot: (Rect) -> Unit = {}) {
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
        if (q.text.isNotEmpty()) {
            // what is typed shows in the sentence's own gap
            var n = 0
            val text = if (q.type != QType.Fill) q.text else q.text.replace(GAP) { val t = if (q.blanks > 1) a.blanks.getOrNull(n++) else a.text; "<b>${t?.ifBlank { null } ?: "＿＿＿"}</b>" }
            val size = if (q.type.closed && q.text.length < 80) 17f else 15f
            Text(rich(text), style = bodyStyle(size, bold = q.type == QType.Choice || q.type == QType.Fill).copy(lineHeight = bodyStyle(size).fontSize * 1.5f))
        }
        if (q.type != QType.Translate && q.zh.isNotEmpty()) Text(rich(q.zh), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(1)))
    }
    if (q.instruction.isNotEmpty()) Text(rich(q.instruction), style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2)))
    if (q.hint.isNotEmpty() && !done) Text("提示：${q.hint}", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2)))
    if (!q.type.closed && !done) (q.needs.map { it.text } + q.rubric).filter { it.isNotEmpty() }.forEach { Text("· $it", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(1))) }
    Spacer(Modifier.height(up(5)))

    when {
        q.type == QType.Choice -> {
            val opts = q.options
            // short answers sit two by two like the words page; long ones are full-width slabs, one under another
            val short = opts.size == 4 && opts.all { stripHtml(it).length <= 9 }
            val pick = { i: Int, box: Rect -> if (!done) { onSpot(box); sfx?.play(if (ses.choose(key, i) == true) Sound.Correct else Sound.Wrong) } }
            val stateOf = { i: Int -> when { !done -> 0; i == q.right -> 1; i == a.choice -> 2; else -> 3 } }
            if (short) opts.indices.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = up(3)), horizontalArrangement = Arrangement.spacedBy(up(3))) {
                    row.forEach { i -> OptionTile(opts[i], null, stateOf(i), Modifier.weight(1f).arrive(i, wait = 90), center = true, late = i != a.choice) { pick(i, it) } }
                }
            } else opts.forEachIndexed { i, o ->
                OptionTile(o, "ABCDEF".getOrElse(i) { ' ' }.toString(), stateOf(i), Modifier.fillMaxWidth().padding(bottom = up(3)).arrive(i, wait = 90), center = false, late = i != a.choice) { pick(i, it) }
            }
        }
        q.type == QType.Order -> {
            Column(Modifier.fillMaxWidth().onGloballyPositioned { onSpot(it.boundsInRoot()) }.heightIn(min = up(20)).pixelNote(Color.White, C.Out).padding(up(4))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                    a.order.forEach { i -> Chip(q.pieces.getOrElse(i) { "" }, Pal.Orange) { ses.type(key, a.copy(order = a.order - i)) } }
                }
            }
            Spacer(Modifier.height(up(4)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                q.pieces.forEachIndexed { i, p -> if (i !in a.order) Chip(p, Pal.Cream) { ses.type(key, a.copy(order = a.order + i)) } }
            }
        }
        else -> Column(Modifier.onGloballyPositioned { onSpot(it.boundsInRoot()) }) {
            if (q.type == QType.Fill && q.blanks > 1) for (i in 0 until q.blanks) {
                if (i > 0) Spacer(Modifier.height(up(3)))
                InputBox(a.blanks.getOrElse(i) { "" }, { t -> ses.type(key, Answer(blanks = List(q.blanks) { j -> if (j == i) t else a.blanks.getOrElse(j) { "" } })) }, enabled = !done, placeholder = "第 ${i + 1} 空")
            } else InputBox(
                a.text, { ses.type(key, Answer(text = it)) }, enabled = !done,
                minLines = if (!q.type.closed) 4 else if (q.type == QType.Fill) 1 else 2, placeholder = if (q.type == QType.Fill) "填空" else "在这里输入",
            )
        }
    }
}

/**
 * An answer as a glazed tile (the words page's tile). It sinks under the finger; right: it hops, turns green and a
 * gleam runs over it; picked wrong: it shakes and cracks. [late]: the right one, shown after a wrong pick.
 */
@Composable
internal fun OptionTile(text: String, letter: String?, state: Int, modifier: Modifier, center: Boolean, late: Boolean = false, onClick: (androidx.compose.ui.geometry.Rect) -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val fx = LocalFx.current
    val box = remember { arrayOf(androidx.compose.ui.geometry.Rect.Zero) }
    val a = rememberAnswerFx(state, late)
    LaunchedEffect(a.shown) {
        if (a.p < 1f) { if (a.shown == 1) fx.sparks(box[0].center, box[0].size, SPARK_OK, if (late) 8 else 18) else if (a.shown == 2) fx.shards(box[0].center, box[0].size, SHARD_BAD) }
    }
    val name = when (a.shown) { 1 -> "tile_ok"; 2 -> "tile_bad"; else -> "tile" }
    val dy = if (pressed && state == 0) up(2) else 0.dp
    val ink = when (a.shown) { 1 -> Color(0xFF1E5A2A); 2 -> Color(0xFF8A2A2E); else -> C.Ink }
    Row(
        modifier.onGloballyPositioned { box[0] = it.boundsInRoot() }.heightIn(min = up(if (center) 34 else 30)).offset(y = dy).answerFx(a, text.length)
            .frame(name).clickable(src, null, enabled = state == 0) { onClick(box[0]) }
            .padding(start = up(6), end = up(6), top = up(4), bottom = up(8)),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = if (center) Arrangement.Center else Arrangement.Start,
    ) {
        if (letter != null) {
            Box(Modifier.size(up(12)).pixelNote(if (a.shown == 1) Color(0xFF3E9A4E) else if (a.shown == 2) Color(0xFFB8483A) else Color(0xFFD98A3A), C.Out), contentAlignment = Alignment.Center) {
                Text(if (a.shown == 1) "✓" else if (a.shown == 2) "✗" else letter, style = pixelStyle(11f, Color.White, shadow = true))
            }
            Spacer(Modifier.width(up(5)))
        }
        Text(rich(text), style = bodyStyle(if (center) 17f else 15f, ink), textAlign = if (center) TextAlign.Center else TextAlign.Start, modifier = if (center) Modifier else Modifier.weight(1f))
    }
}

@Composable
private fun Chip(text: String, pal: BtnPal, onClick: () -> Unit) {
    PixelButton(onClick, Modifier.heightIn(min = up(22)), pal = pal) {
        Text(text, style = bodyStyle(15f, pal.text))
    }
}

/** The verdict in a few words. */
private fun headOf(q: Question, ok: Boolean?, close: Boolean) = when {
    ok == null -> "写好了，和参考写法比一比"
    !q.type.closed -> if (ok) "要点都写到了" else "对照要点再看看"
    ok -> "答对了"
    q.type == QType.Choice -> "选错了"
    close -> "差一点点"
    else -> "还不对"
}

/** Why an answer was right or wrong, the points it made, and the text to compare it with. [bare]: no box or heading of its own. */
@Composable
internal fun Feedback(q: Question, key: String, ses: LessonSession, lang: String, bare: Boolean = false) {
    val g = ses.given(key) ?: return
    val v = g.verdict
    val ok = v.ok != false
    val open = !q.type.closed
    Column(Modifier.fillMaxWidth()) {
        val right = if (q.type == QType.Choice && !ok) q.why.getOrNull(q.right).orEmpty() else ""
        if (!bare || v.hint.isNotEmpty() || right.isNotEmpty()) Column(if (bare) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().pixelNote(if (ok) Color(0xFFE2F4D8) else Color(0xFFFBE0D8), if (ok) Color(0xFF8CC47E) else Color(0xFFE59A8A)).padding(horizontal = up(5), vertical = up(4))) {
            if (!bare) Text((if (ok) "✓ " else "✗ ") + headOf(q, v.ok, v.close), style = pixelStyle(13f, if (ok) C.Good else C.Bad))
            if (v.hint.isNotEmpty()) { if (!bare) Spacer(Modifier.height(up(2))); Text(rich(v.hint), style = bodyStyle(if (q.type == QType.Choice) 15f else 14f, if (ok || q.type == QType.Choice) C.Ink else C.Bad)) }
            if (right.isNotEmpty()) { Spacer(Modifier.height(up(2))); Text(rich("正确：$right"), style = bodyStyle(14f, C.Good)) }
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
        if (!bare && q.type != QType.Choice && !ok) { Spacer(Modifier.height(up(4))); Second(q, key, ses) }
    }
}

/** A wrong typed answer: fix it, or say it was right all the same (where the answer list can't know). */
@Composable
private fun Second(q: Question, key: String, ses: LessonSession) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(up(3))) {
        PixelButton({ ses.retry(key) }, Modifier.weight(1f).heightIn(min = up(24)), pal = Pal.Cream) { Text("改一改", style = pixelStyle(12f)) }
        if (Grader.arguable(q)) PixelButton({ ses.judge(key, true) }, Modifier.weight(1f).heightIn(min = up(24)), pal = Pal.Cream) { Text("我写的也对", style = pixelStyle(12f)) }
    }
}

@Composable
private fun Overlay(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) {
    HydraulicSheet(onDismiss) { close -> content(close) }
}

/** The verdict on an answered page: a green or red plank from the bottom with why, and the button onward. */
@Composable
private fun FeedbackSheet(q: Question, key: String, ses: LessonSession, lang: String, page: Int, label: String, last: Boolean, onNext: () -> Unit) {
    val v = ses.given(key)?.verdict ?: return
    val ok = v.ok != false
    val rise = remember(page) { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(page) { rise.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = .74f, stiffness = 480f)) }
    // it grows out of the button's place, pushing the page up as it comes, so nothing jumps
    val least = with(LocalDensity.current) { up(39).roundToPx() }
    Column(
        Modifier.fillMaxWidth().layout { m, c ->
            val p = m.measure(c); val h = (least + (p.height - least) * (1 - rise.value)).toInt()
            layout(p.width, h.coerceIn(minOf(least, p.height), p.height)) { p.place(0, 0) }
        }
            .frame(if (ok) "good" else "bad").padding(start = up(8), end = up(8), top = up(6), bottom = up(5)),
    ) {
        val head = headOf(q, v.ok, v.close)
        Row(verticalAlignment = Alignment.CenterVertically) {
            // the verdict is stamped on: a seal that comes down hard
            val stamp = remember(page) { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(page) { kotlinx.coroutines.delay(170); stamp.animateTo(1f, tween(150, easing = { it * it })) }
            Box(
                Modifier.graphicsLayer { val z = 2.4f - 1.4f * stamp.value; scaleX = z; scaleY = z; alpha = if (stamp.value <= 0f) 0f else 1f }
                    .size(up(17)).pixelNote(if (ok) Color(0xFF3E9A4E) else Color(0xFFC2504A), C.Out),
                contentAlignment = Alignment.Center,
            ) { Text(if (ok) "✓" else "✗", style = pixelStyle(15f, Color.White, shadow = true)) }
            Spacer(Modifier.width(up(4)))
            Text(head, style = pixelStyle(17f, if (ok) Color(0xFF2E7A3E) else Color(0xFFA2382E)))
            Spacer(Modifier.weight(1f))
            Text(mentorLine(lang, ok, page).first, style = pixelStyle(11f, if (ok) Color(0xFF4F8A4A) else Color(0xFFB8665A)), maxLines = 1)
        }
        Spacer(Modifier.height(up(3)))
        Column(Modifier.fillMaxWidth().heightIn(max = up(110)).verticalScroll(rememberScrollState())) {
            Feedback(q, key, ses, lang, bare = true)
        }
        Spacer(Modifier.height(up(5)))
        if (q.type != QType.Choice && !ok) { Second(q, key, ses); Spacer(Modifier.height(up(4))) }
        BrickButton(onNext, Modifier.fillMaxWidth().heightIn(min = up(32)), frame = if (last || ok) "green" else "orange") {
            Text(label, style = pixelStyle(16f, Color.White, shadow = true))
        }
    }
}

/** The ⋯ menu of a lesson: read the lecture notes back, or skip the lesson. */
@Composable
private fun LessonMenu(hasNotes: Boolean, canSkip: Boolean, onDismiss: () -> Unit, onNotes: () -> Unit, onSkip: () -> Unit) {
    Overlay(onDismiss) { close ->
        if (hasNotes) {
            PixelButton({ close(onNotes) }, Modifier.fillMaxWidth().heightIn(min = up(30)), pal = Pal.Cream) {
                Row(verticalAlignment = Alignment.CenterVertically) { PxIcon("scroll"); Spacer(Modifier.width(up(3))); Text("翻讲义", style = pixelStyle(14f)) }
            }
            Spacer(Modifier.height(up(4)))
        }
        if (canSkip) {
            PixelButton({ close(onSkip) }, Modifier.fillMaxWidth().heightIn(min = up(30)), pal = Pal.Cream) {
                Row(verticalAlignment = Alignment.CenterVertically) { PxIcon("skip"); Spacer(Modifier.width(up(3))); Text("跳过这一课", style = pixelStyle(14f)) }
            }
            Spacer(Modifier.height(up(4)))
        }
        PixelButton({ close {} }, Modifier.fillMaxWidth().heightIn(min = up(26)), pal = Pal.Cream) { Text("继续学", style = pixelStyle(13f)) }
    }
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

/** Old lessons gone over: how many still sit, and what happens with the rest. */
@Composable
private fun RecallResult(r: LessonResult, onHome: () -> Unit) {
    Overlay({}) { close ->
        Text(if (r.score >= .6) "旧砖还结实" else "有几块松了", style = pixelStyle(17f, if (r.score >= .6) C.Good else C.Bad))
        Spacer(Modifier.height(up(2)))
        Text("答对 ${r.right} / ${r.total} 题" + if (r.score >= .6) "。" else "，三天后再验一次。", style = bodyStyle(14f))
        Spacer(Modifier.height(up(7)))
        BrickButton({ close(onHome) }, Modifier.fillMaxWidth().heightIn(min = up(30))) { Text("回单词页", style = pixelStyle(14f, Color.White, shadow = true)) }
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
