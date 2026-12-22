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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Lesson
import com.babel.tower.data.Sound
import com.babel.tower.data.UnitInfo
import com.babel.tower.data.arr
import com.babel.tower.data.int
import com.babel.tower.data.normFill
import com.babel.tower.data.normOrder
import com.babel.tower.data.normTranslate
import com.babel.tower.data.obj
import com.babel.tower.data.rows
import com.babel.tower.data.s
import com.babel.tower.data.str
import com.babel.tower.data.strList
import com.babel.tower.data.stripHtml
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Answer state of one page; kept for the whole lesson so paging back shows what was answered. */
class StepUi {
    var choice by mutableIntStateOf(-1)
    var text by mutableStateOf("")
    var submitted by mutableStateOf(false)
    var correct by mutableStateOf<Boolean?>(null)
    var hint by mutableStateOf<String?>(null)
    var showZh by mutableStateOf(false)
    val order = mutableStateListOf<Int>()
    val checks = mutableStateListOf<Boolean>()
    /** Where the answer was given on the screen (px): its brick flies up from here. */
    var at: androidx.compose.ui.geometry.Rect? = null
}

private val INPUT = setOf("f", "rw", "tr", "dict", "free", "write", "o")
private val CHOICE = setOf("c")

/** The part of a step that asks something: the step itself, or a teach step's embedded `ask`. */
fun questionOf(step: JsonObject): JsonObject? = when (step.s("t")) {
    in CHOICE, in INPUT -> step
    "teach" -> step.obj("ask")
    else -> null
}

private fun regexes(q: JsonObject, key: String, label: String): List<Pair<Regex?, String>> =
    q.arr(key)?.mapNotNull { e ->
        val o = e as? JsonObject ?: return@mapNotNull null
        val re = o.s("re")?.let { runCatching { Regex(it) }.getOrNull() }
        re to (o.s(label) ?: "")
    } ?: emptyList()

fun evaluate(q: JsonObject, s: StepUi) {
    val t = q.s("t")
    val text = if (t == "o") orderText(q, s) else s.text.trim()
    val answers = q["a"].strList()
    val needs = regexes(q, "need", "label")
    s.checks.clear()
    s.checks.addAll(needs.map { it.first?.containsMatchIn(text) ?: false })
    s.correct = when (t) {
        "f" -> answers.any { normFill(it) == normFill(text) }
        "o" -> normOrder(text) == normOrder(q.s("a").orEmpty())
        "free", "write" -> s.checks.all { it }
        "dict" -> answers.any { normTranslate(it) == normTranslate(text) }
        else -> answers.any { normTranslate(it) == normTranslate(text) } || (needs.isNotEmpty() && s.checks.all { it })
    }
    s.hint = if (s.correct == true) null else regexes(q, "errs", "hint").firstOrNull { it.first?.containsMatchIn(text) == true }?.second
    s.submitted = true
}

private fun orderText(q: JsonObject, s: StepUi): String {
    val pieces = q["p"].strList()
    return s.order.joinToString(" ") { pieces.getOrElse(it) { "" } }
}

fun needsAnswer(q: JsonObject?, s: StepUi) = q != null && !s.submitted

@Composable
fun LessonScreen(
    model: AppModel, unit: UnitInfo, index: Int, onClose: () -> Unit, onFinish: (Lesson) -> Unit, startPage: Int = 0,
    exitOnly: Boolean = false, onExitQuiz: () -> Unit = {}, onRestart: () -> Unit = {}, preset: Lesson? = null,
) {
    var lesson by remember { mutableStateOf(preset) }
    LaunchedEffect(unit.id, index) { if (preset == null) lesson = model.repo.loadUnit(unit)?.lessons?.getOrNull(index) }
    val l = lesson
    // the storey this lesson builds, close up, behind the page: the course of bricks grows as the lesson goes on
    val world = rememberWorld()
    remember(world) { world.site = true; world.anchor = 46.0; world.set(stageFor(model, unit.lang, model.progress.done, focus = unit)); 0 }
    val top = WindowInsets.safeDrawing.getTop(LocalDensity.current)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wu = constraints.maxWidth / 195f
        LaunchedEffect(top, wu) { world.anchor = 66.0 + top / wu; world.ceiling = 50.0 + top / wu; world.focus() }
        TowerScene(world)
        if (l == null) {
            Text("正在搬砖…", style = pixelStyle(14f, Color.White, shadow = true), modifier = Modifier.align(Alignment.Center))
        } else {
            LessonBody(model, unit, l, onClose, onFinish, startPage, exitOnly, onExitQuiz, onRestart, world)
        }
    }
}

@Composable
private fun LessonBody(
    model: AppModel, unit: UnitInfo, lesson: Lesson, onClose: () -> Unit, onFinish: (Lesson) -> Unit, startPage: Int,
    exitOnly: Boolean, onExitQuiz: () -> Unit, onRestart: () -> Unit, world: TowerWorld,
) {
    val sfx = LocalSfx.current
    val steps = remember(lesson.id, exitOnly) {
        val all = lesson.raw.arr("steps")?.mapNotNull { it as? JsonObject }.orEmpty()
        if (!exitOnly) all else all.filter { it.s("sec") == "exit" }.ifEmpty { all.filter { questionOf(it) != null }.takeLast(5) }
    }
    var result by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val states = remember(lesson.id) { List(steps.size) { StepUi() } }
    var page by remember(lesson.id) { mutableIntStateOf(startPage.coerceIn(0, maxOf(0, steps.size - 1))) }
    var skipAsk by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val lang = unit.lang
    // the teacher's lectures (v3 `lecture`, or old `teach` steps read as short lectures) and the 讲义 reader over them
    val lectures = remember(lesson.id, exitOnly) { steps.map { if (exitOnly) null else lectureOf(it) } }
    val lectureUis = remember(lesson.id) { List(steps.size) { LectureUi() } }
    val lecturePages = lectures.indices.filter { lectures[it] != null }
    var notes by remember { mutableStateOf<Int?>(null) }
    if (steps.isEmpty()) {
        Text("这一课还没有内容。", style = pixelStyle(14f, Color.White, shadow = true)); return
    }
    val step = steps[page]
    val st = states[page]
    val q = if (lectures[page] != null) null else questionOf(step)

    val units = model.units(lang)
    val floorIdx = units.indexOfFirst { it.id == unit.id }.coerceAtLeast(0)
    val slot = (lesson.id.substringAfterLast('.').toIntOrNull()?.minus(1) ?: 0).coerceIn(0, 5)
    val reacted = remember(lesson.id) { HashSet<Int>() }
    // the brick of an answered page lies on the rail once it has landed there
    val landed = remember(lesson.id) { androidx.compose.runtime.mutableStateListOf<Int>() }
    val rail = remember { Rail() }
    val fx = LocalFx.current
    val laying = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    var turn by remember { mutableIntStateOf(0) }
    var mood by remember { mutableIntStateOf(0) }
    var moodKey by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(page, st.submitted) {
        if (q != null && st.submitted && reacted.add(page)) {
            mood = if (st.correct == true) 1 else 2; moodKey++
            world.react(st.correct == true)
            streak = if (st.correct == true) streak + 1 else 0
            if (streak == 3) sfx?.play(Sound.Combo3) else if (streak == 5) sfx?.play(Sound.Combo5)
            val at = page; val from = st.at
            if (st.correct == true && from != null && rail.width > 0) fx.fly(from.center, rail.place(at), laying, wait = 230, w1 = rail.brickWidth()) {
                landed.add(at); sfx?.play(Sound.Lay, 0.6f); fx.dust(rail.place(at), rail.brickWidth() * fx.u, 6)
            } else { kotlinx.coroutines.delay(260); landed.add(at) }
        }
    }
    val progress = (page + if (q == null || st.submitted) 1 else 0).toFloat() / steps.size
    LaunchedEffect(progress) { world.build = slot to progress.toDouble() }

    // a lecture on this page (or, from the 讲义 button, one read back): taught in the same panel, beat by beat
    val review = notes != null
    val lecPage = notes?.let { lecturePages[it] } ?: page
    val lec = lectures[lecPage]
    val lui = lectureUis[lecPage]
    val lecScroll = rememberScrollState()
    val toQuestion = androidx.compose.runtime.rememberCoroutineScope()
    // where the panel and each part of the lecture sit, so the next part opens at its first line, not its last
    var panelY by remember { mutableStateOf(0f) }
    LaunchedEffect(lecPage, review, lui.shown, lui.phase) {
        if (lec != null && !review && (lui.shown > 1 || lui.phase == 1)) {
            repeat(3) { withFrameNanos { } }
            val y = lui.tops[if (lui.phase == 1) -1 else lui.shown - 1] ?: return@LaunchedEffect
            lecScroll.animateScrollTo((lecScroll.value + y - panelY).toInt().coerceAtLeast(0))
        }
    }
    LaunchedEffect(lui.sub.values.count { it.submitted }) {
        if (lec != null && !review && lui.sub.values.any { it.submitted }) { repeat(3) { withFrameNanos { } }; lecScroll.animateScrollTo(lecScroll.maxValue) }
    }
    // while a long explanation is being read the site draws back to a strip and the page takes the room
    val reading = lec != null && (review || lui.shown > 1 || lui.phase == 1)
    val sky by animateFloatAsState(if (reading) 38f else 70f, tween(420), label = "sky")
    val anchor0 = remember { world.anchor }
    LaunchedEffect(reading) { world.anchor = anchor0 - if (reading) 32 else 0; world.refocus() }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        // close, the lesson's sign and the skip brick over the sky; the storey shows through below them
        Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
            PixelButton(onClose, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("x") }
            Spacer(Modifier.width(up(4)))
            Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.frame("wood").padding(start = up(7), end = up(7), top = up(3), bottom = up(5)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (exitOnly) "出口小测 · ${lesson.title}" else lesson.title, style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(notes?.let { "讲义 · ${it + 1}/${lecturePages.size}" } ?: "${page + 1} / ${steps.size}", style = pixelStyle(11f, Color(0xFFFFE6B8), shadow = true))
                }
            }
            Spacer(Modifier.width(up(4)))
            if (!exitOnly || lecturePages.isNotEmpty()) PixelButton({ menu = true }, Modifier.size(up(26), up(27)).semantics { contentDescription = "菜单" }, pal = Pal.Cream) { PxIcon("menu") }
            else Spacer(Modifier.width(up(26)))
        }
        Spacer(Modifier.height(up(3)))
        StepRail(steps.size, page, lang, { i -> val s = states[i]; when { i >= page && i !in landed -> 0; s.correct == false -> 2; i < page || s.submitted -> 1; else -> 0 } }, rail = rail)
        // the storey being built shows here; the foreman on it says what this page is about, and reacts
        LaunchedEffect(page, st.submitted, reading) {
            val answered = q != null && st.submitted
            val ok = st.correct == true
            val line = when {
                answered && (q?.s("t") == "free" || q?.s("t") == "write") -> mentorLine(lang, ok, page).first to (if (ok) "要点都写到了！" else "对照要点再看看。")
                answered -> mentorLine(lang, ok, page)
                step.s("t") == "teach" || step.s("t") == "lecture" -> (step.s("title") ?: sectionOf(step).label) to ""
                else -> promptFor(q) to ""
            }
            if (reading) world.hush() else world.foremanSays(line.first, line.second)
        }
        Box(Modifier.fillMaxWidth().height(up(sky)), contentAlignment = Alignment.TopEnd) {
            if (streak >= 3 && q != null && st.submitted) key(streak) {
                Row(Modifier.padding(end = up(6), top = up(5)).arrive(0, wait = 420, from = -14f).frame("gold").padding(start = up(6), end = up(7), top = up(4), bottom = up(6)), verticalAlignment = Alignment.CenterVertically) {
                    Flame(); Spacer(Modifier.width(up(3)))
                    Text("连对 $streak", style = pixelStyle(14f, C.Ink))
                }
            }
        }
        // a question's sheet is only as tall as it needs to be and sits by the thumb; the site shows above it
        key(page, notes) { BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            val least = (maxHeight - up(98)).coerceAtLeast(0.dp)
            Column(Modifier.fillMaxWidth().then(if (lec != null) Modifier.fillMaxHeight() else Modifier.heightIn(min = least)).padding(horizontal = up(4)).frame("cream").padding(start = up(5), end = up(5), top = up(5), bottom = up(7))) {
                Column(Modifier.fillMaxWidth().onGloballyPositioned { panelY = it.positionInRoot().y }.verticalScroll(if (lec != null) lecScroll else rememberScrollState()).padding(horizontal = up(5))) {
                    Spacer(Modifier.height(up(2)))
                    // the sheet stays; what is written on it slides in from the side the page was turned to
                    Box(Modifier.turnIn(turn)) { SectionWindow(steps[lecPage], lecPage, steps.size) {
                        if (lec != null) LectureContent(model, lang, lec, lui, review) { world.react(it) }
                        else StepContent(step, st, states, steps, lang, model)
                    } }
                    Spacer(Modifier.height(up(if (lec != null) 6 else 2)))
                }
            }
        } }
        val last = page == steps.size - 1
        val waiting = needsAnswer(q, st)
        val isChoice = q?.s("t") in CHOICE
        val canCheck = when {
            !waiting -> true
            isChoice -> false
            q?.s("t") == "o" -> st.order.size == q["p"].strList().size
            else -> st.text.isNotBlank()
        }
        val lecLabel = if (lec != null && !review) lectureLabel(lec, lui, false) else null
        val nextLabel = when { last && exitOnly -> "交卷"; last -> "砌上这块砖"; else -> "继续" }
        val advance: () -> Unit = {
            when {
                last && exitOnly -> {
                    val qs = steps.indices.filter { questionOf(steps[it]) != null }
                    result = qs.count { states[it].correct == true } to qs.size
                }
                last -> onFinish(lesson)
                else -> { turn = 1; page++; sfx?.play(Sound.Step) }
            }
        }
        // the tile takes its verdict first, then the plank with the explanation comes up
        var verdict by remember(page) { mutableStateOf(st.submitted) }
        LaunchedEffect(page, st.submitted) { if (st.submitted && !verdict) kotlinx.coroutines.delay(300); verdict = st.submitted }
        val pending = q != null && st.submitted && !verdict && lec == null && !review
        if (q != null && st.submitted && verdict && lec == null && !review) {
            // answered: the verdict rises from the bottom on a green / red plank, with the way on
            FeedbackSheet(q, st, lang, page, nextLabel, last, advance,
                onRetry = if (q.s("t") in INPUT && st.correct != true) ({ st.submitted = false; st.hint = null; st.correct = null }) else null)
        } else Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = up(5), end = up(5), top = up(4), bottom = up(3)),
            horizontalArrangement = Arrangement.spacedBy(up(4)),
        ) {
            PixelButton({
                when {
                    review -> notes = notes!!.let { if (it > 0) it - 1 else null }
                    lec != null && lectureBack(lui) -> {}
                    page > 0 -> { turn = -1; page-- }
                }
            }, Modifier.width(up(30)).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream, enabled = review || page > 0 || (lec != null && (lui.shown > 1 || lui.phase == 1))) {
                PxIcon("back")
            }
            val label = when {
                review -> if (notes!! + 1 < lecturePages.size) "下一份讲义" else "看完了"
                lecLabel != null -> lecLabel
                (waiting || pending) && isChoice -> "选一个答案"
                waiting || pending -> "检查"
                else -> nextLabel
            }
            val idle = pending || !review && lecLabel == null && !canCheck
            BrickButton(
                {
                    when {
                        review -> notes = notes!!.let { if (it + 1 < lecturePages.size) it + 1 else null }
                        lecLabel == TO_QUESTION -> toQuestion.launch { lecScroll.animateScrollTo(lecScroll.maxValue) }
                        lecLabel != null -> if (lectureNext(lec!!, lui)) sfx?.play(Sound.Page)
                        waiting && q != null -> { evaluate(q, st); sfx?.play(if (st.correct == true) Sound.Correct else Sound.Wrong) }
                        else -> advance()
                    }
                },
                Modifier.weight(1f).heightIn(min = up(32)), enabled = !idle,
                frame = if (!review && lecLabel == null && last && !waiting && !pending) "green" else "orange",
            ) { Text(label, style = pixelStyle(16f, if (idle) Color(0xFF8A6458) else Color.White, shadow = !idle)) }
        }
    }
    if (menu) LessonMenu(
        hasNotes = lecturePages.isNotEmpty(), canSkip = !exitOnly,
        onDismiss = { menu = false },
        onNotes = { menu = false; notes = lecturePages.indexOfLast { it <= page }.coerceAtLeast(0) },
        onSkip = { menu = false; skipAsk = true },
    )
    if (skipAsk) SkipDialog(
        model.sceneBrick(lang),
        onDismiss = { skipAsk = false },
        onSkip = { skipAsk = false; onFinish(lesson) },
        onLater = { skipAsk = false; model.progress.skip(lesson.id); onClose() },
    )
    result?.let { (ok, n) ->
        val pass = n == 0 || ok * 5 >= n * 4
        QuizResult(ok, n, pass, model.sceneBrick(lang), onLay = { onFinish(lesson) }, onLearn = onRestart, onHome = onClose)
    }
}

private data class Sec(val label: String, val color: Color, val light: Color, val dark: Color)

private fun sectionOf(step: JsonObject): Sec {
    val act = step.s("act") ?: when (step.s("t")) { "teach", "lecture" -> "理解"; else -> "练习" }
    return when (step.s("sec")) {
        "retrieve" -> Sec(act, Color(0xFF4F7BD8), Color(0xFF86A8F0), Color(0xFF2E54A8))
        "input" -> Sec(act, Color(0xFF4FA85A), Color(0xFF8FE08A), Color(0xFF2E7A3E))
        "notice" -> Sec(act, Color(0xFFE8922E), Color(0xFFFFC46A), Color(0xFFB0641A))
        "practice" -> Sec(act, Color(0xFFD9504A), Color(0xFFFF8A7A), Color(0xFF9A2E34))
        "output" -> Sec(act, Color(0xFF8A5AC8), Color(0xFFB892F0), Color(0xFF5E3A96))
        else -> Sec(act, Color(0xFF9A6038), Color(0xFFC98A4E), Color(0xFF6A3E22))
    }
}

/** The step under a coloured tag naming its section, with the page count and the scene line. */
@Composable
private fun SectionWindow(step: JsonObject, page: Int, total: Int, content: @Composable ColumnScope.() -> Unit) {
    val sec = sectionOf(step)
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.pixelNote(sec.color, C.Out).padding(start = up(4), end = up(4), top = up(1), bottom = up(1))) {
                Text(sec.label, style = pixelStyle(12f, Color.White, shadow = true))
            }
            step.s("ctx")?.let {
                Spacer(Modifier.width(up(4)))
                Text(it, style = pixelStyle(11f, C.Sub), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(up(5)))
        content()
    }
}

@Composable
private fun Lines(lines: List<List<String>>, st: StepUi, lang: String, model: AppModel) {
    Column(Modifier.fillMaxWidth().pixelNote().padding(horizontal = up(5), vertical = up(4))) {
        lines.forEach { row ->
            val target = row.getOrElse(0) { "" }
            val zh = row.getOrElse(1) { "" }
            Row(Modifier.padding(vertical = up(1)), verticalAlignment = Alignment.Top) {
                SpeakButton { model.speaker.say(target, lang) }
                Spacer(Modifier.width(up(4)))
                Column(Modifier.weight(1f).padding(top = up(1))) {
                    Text(rich(target), style = bodyStyle(16f))
                    if (st.showZh && zh.isNotBlank()) Text(rich(zh), style = bodyStyle(12f, C.Sub))
                }
            }
        }
        if (lines.any { it.size > 1 && it[1].isNotBlank() }) {
            Text(
                if (st.showZh) "收起译文" else "看译文",
                style = pixelStyle(11f, C.Sub), modifier = Modifier.clickable { st.showZh = !st.showZh }.padding(top = up(2)),
            )
        }
    }
    Spacer(Modifier.height(up(5)))
}

@Composable
private fun StepContent(step: JsonObject, st: StepUi, states: List<StepUi>, steps: List<JsonObject>, lang: String, model: AppModel) {
    val t = step.s("t")
    step["lines"].rows().takeIf { it.isNotEmpty() }?.let { Lines(it, st, lang, model) }
    when (t) {
        "teach" -> {
            step["body"].strList().forEach { Text(rich(it), style = bodyStyle(15f), modifier = Modifier.padding(bottom = up(4))) }
            val ex = step["ex"].rows() + step["ex2"].rows()
            if (ex.isNotEmpty()) {
                Spacer(Modifier.height(up(2)))
                Heading("例句")
                ex.forEach { row ->
                    Row(Modifier.padding(vertical = up(2)), verticalAlignment = Alignment.Top) {
                        SpeakButton { model.speaker.say(row.getOrElse(0) { "" }, lang) }
                        Spacer(Modifier.width(up(4)))
                        Column(Modifier.weight(1f).padding(top = up(1))) {
                            Text(rich(row.getOrElse(0) { "" }), style = bodyStyle(16f))
                            row.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { Text(rich(it), style = bodyStyle(12f, C.Sub)) }
                        }
                    }
                }
            }
            val errs = step["err"].rows()
            if (errs.isNotEmpty()) {
                Spacer(Modifier.height(up(5)))
                Heading("常见错误")
                errs.forEach { e ->
                    Column(Modifier.fillMaxWidth().padding(vertical = up(2))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("✗ " + stripHtml(e.getOrElse(0) { "" }), style = bodyStyle(15f, C.Bad))
                            Text("  →  ", style = pixelStyle(12f, C.Dash))
                            Text("✓ " + stripHtml(e.getOrElse(1) { "" }), style = bodyStyle(15f, C.Good))
                        }
                        e.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { Text(it, style = bodyStyle(12f, C.Sub)) }
                    }
                }
            }
            step.obj("ask")?.let { ask ->
                Spacer(Modifier.height(up(5)))
                Heading("马上试试")
                Question(ask, st, lang, model)
            }
        }
        "revise" -> {
            val of = step.s("of")
            val srcIdx = steps.indexOfFirst { it.s("id") == of }
            step.s("ins")?.let { Text(it, style = bodyStyle(14f)); Spacer(Modifier.height(up(4))) }
            val items = step["check"].strList()
            if (st.checks.size != items.size) { st.checks.clear(); st.checks.addAll(items.map { false }) }
            items.forEachIndexed { i, c ->
                Row(Modifier.fillMaxWidth().clickable { st.checks[i] = !st.checks[i] }.padding(vertical = up(1)), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(up(9)).pixelNote(if (st.checks.getOrElse(i) { false }) Color(0xFF6CCB6A) else Color.White, C.Out), contentAlignment = Alignment.Center) {
                        if (st.checks.getOrElse(i) { false }) Text("✓", style = pixelStyle(9f, Color.White))
                    }
                    Spacer(Modifier.width(up(4)))
                    Text(c, style = bodyStyle(14f))
                }
            }
            if (srcIdx >= 0) {
                Spacer(Modifier.height(up(5)))
                Text("你写的（可以直接改）", style = pixelStyle(11f, C.Sub))
                Spacer(Modifier.height(up(2)))
                InputBox(states[srcIdx].text, { states[srcIdx].text = it }, enabled = true, minLines = 4)
            }
        }
        in CHOICE, in INPUT -> Question(step, st, lang, model)
        else -> Text(stripHtml(step.toString()), style = bodyStyle(13f, C.Sub))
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
internal fun Question(q: JsonObject, st: StepUi, lang: String, model: AppModel) {
    val sfx = LocalSfx.current
    val t = q.s("t")
    val voice = q.s("voice")
    q.s("say")?.takeIf { t != "dict" }?.let { say ->
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = up(4))) {
            SpeakButton { model.speaker.say(say, lang, voice) }
            Spacer(Modifier.width(up(4)))
            Text(if (st.submitted) say else "先听，再回答（点喇叭可以重播）", style = bodyStyle(14f, if (st.submitted) C.Ink else C.Sub), modifier = Modifier.weight(1f))
        }
        LaunchedEffect(say) { model.speaker.say(say, lang, voice) }
    }
    when (t) {
        "dict" -> {
            // what is read out: the question's `say` line if it has one, else the answer itself; it plays once on open
            val line = q.s("say") ?: q.s("a") ?: q["a"].strList().firstOrNull().orEmpty()
            LaunchedEffect(line) { if (!st.submitted) model.speaker.say(line, lang, voice) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                SpeakButton { model.speaker.say(line, lang, voice) }
                Spacer(Modifier.width(up(4)))
                Text("听写：听句子，把它写下来", style = pixelStyle(13f), modifier = Modifier.weight(1f))
            }
            q.s("zh")?.let { Text("提示：$it", style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2))) }
        }
        "tr" -> {
            Text("翻译成${com.babel.tower.data.Langs.long(lang)}", style = pixelStyle(11f, C.Sub))
            Text(q.s("zh").orEmpty(), style = bodyStyle(17f, bold = true))
        }
        "write" -> {
            Text(rich(q.s("prompt").orEmpty()), style = bodyStyle(15f))
            val needs = regexes(q, "need", "label")
            if (needs.isNotEmpty() && !st.submitted) {
                Spacer(Modifier.height(up(3)))
                needs.forEach { Text("· ${it.second}", style = bodyStyle(13f, C.Sub)) }
            }
        }
        else -> q.s("q")?.let {
            val gap = if (t == "f" && st.text.isNotBlank()) st.text else "＿＿＿"
            Text(rich(it.replace(Regex("_{2,}"), "<b>$gap</b>")), style = bodyStyle(17f, bold = t != "rw").copy(lineHeight = bodyStyle(17f).fontSize * 1.5f))
        }
    }
    q.s("ins")?.let { Text(it, style = bodyStyle(13f, C.Sub), modifier = Modifier.padding(top = up(2))) }
    Spacer(Modifier.height(up(5)))

    when (t) {
        "c" -> {
            val opts = q["o"].strList()
            val ans = q.int("a") ?: 0
            // short answers sit two by two like the words page; long ones are full-width slabs, one under another
            val short = opts.size == 4 && opts.all { stripHtml(it).length <= 9 }
            val pick = { i: Int, box: androidx.compose.ui.geometry.Rect -> if (!st.submitted) { st.at = box; st.choice = i; st.correct = i == ans; st.submitted = true; sfx?.play(if (i == ans) Sound.Correct else Sound.Wrong) } }
            val stateOf = { i: Int -> when { !st.submitted -> 0; i == ans -> 1; i == st.choice -> 2; else -> 3 } }
            if (short) opts.indices.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = up(3)), horizontalArrangement = Arrangement.spacedBy(up(3))) {
                    row.forEach { i -> OptionTile(opts[i], null, stateOf(i), Modifier.weight(1f).arrive(i, wait = 90), center = true, late = i != st.choice) { pick(i, it) } }
                }
            } else opts.forEachIndexed { i, o ->
                OptionTile(o, "ABCDEF".getOrElse(i) { ' ' }.toString(), stateOf(i), Modifier.fillMaxWidth().padding(bottom = up(3)).arrive(i, wait = 90), center = false, late = i != st.choice) { pick(i, it) }
            }
        }
        "o" -> {
            val pieces = q["p"].strList()
            Column(Modifier.fillMaxWidth().onGloballyPositioned { st.at = it.boundsInRoot() }.heightIn(min = up(20)).pixelNote(Color.White, C.Out).padding(up(4))) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                    st.order.toList().forEach { idx ->
                        Chip(pieces.getOrElse(idx) { "" }, Pal.Orange) { if (!st.submitted) st.order.remove(idx) }
                    }
                }
            }
            Spacer(Modifier.height(up(4)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                pieces.forEachIndexed { i, p ->
                    if (i !in st.order) Chip(p, Pal.Cream) { if (!st.submitted) st.order.add(i) }
                }
            }
        }
        else -> Box(Modifier.onGloballyPositioned { st.at = it.boundsInRoot() }) {
            InputBox(
                st.text, { st.text = it }, enabled = !st.submitted,
                minLines = if (t == "free" || t == "write") 4 else 2,
                placeholder = if (t == "f") "填空" else "在这里输入",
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

@Composable
internal fun Feedback(q: JsonObject, st: StepUi, lang: String, page: Int, onRetry: (() -> Unit)?, bare: Boolean = false) {
    val t = q.s("t")
    val ok = st.correct == true
    Column(Modifier.fillMaxWidth()) {
        val line = if (t == "free" || t == "write") (if (ok) mentorLine(lang, true, page).first to "要点都写到了！" else mentorLine(lang, false, page).first to "对照下面的要点再看看。")
        else mentorLine(lang, ok, page)
        Column(if (bare) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().pixelNote(if (ok) Color(0xFFE2F4D8) else Color(0xFFFBE0D8), if (ok) Color(0xFF8CC47E) else Color(0xFFE59A8A)).padding(horizontal = up(5), vertical = up(4))) {
            val label = if (t == "free" || t == "write") line.second else if (ok) "答对了" else if (t == "c") "选错了" else "还不对"
            if (!bare) Text(if (ok) "✓ $label" else "✗ $label", style = pixelStyle(13f, if (ok) C.Good else C.Bad))
            if (t == "c") {
                val why = q["why"].strList()
                val ans = q.int("a") ?: 0
                why.getOrNull(st.choice)?.let { if (!bare) Spacer(Modifier.height(up(2))); Text(rich(it), style = bodyStyle(15f)) }
                if (!ok) why.getOrNull(ans)?.let { Spacer(Modifier.height(up(2))); Text(rich("正确：$it"), style = bodyStyle(14f, C.Good)) }
            }
            st.hint?.let { Spacer(Modifier.height(up(2))); Text(it, style = bodyStyle(14f, C.Bad)) }
        }
        val needs = regexes(q, "need", "label")
        if (needs.isNotEmpty() && t != "c" && t != "f") {
            Spacer(Modifier.height(up(4)))
            needs.forEachIndexed { i, (_, label) ->
                val pass = st.checks.getOrElse(i) { false }
                Text((if (pass) "✓ " else "✗ ") + label, style = bodyStyle(13f, if (pass) C.Good else C.Bad))
            }
        }
        val model = q.s("model") ?: if (t != "c" && !ok) (q.s("a") ?: q["a"].strList().firstOrNull()) else null
        if (model != null) {
            Spacer(Modifier.height(up(4)))
            Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) {
                Text(if (q.s("model") != null) "参考写法" else "参考答案", style = pixelStyle(11f, C.Sub))
                Text(rich(model), style = bodyStyle(15f))
            }
        }
        q.s("e")?.let {
            Spacer(Modifier.height(up(3)))
            Text(rich(it), style = bodyStyle(13f, C.Sub))
        }
        if (onRetry != null) {
            Spacer(Modifier.height(up(4)))
            PixelButton(onRetry, Modifier.fillMaxWidth().heightIn(min = up(24)), pal = Pal.Cream) { Text("改一改再交", style = pixelStyle(12f)) }
        }
    }
}

@Composable
private fun Overlay(onDismiss: () -> Unit, content: @Composable ColumnScope.(close: (() -> Unit) -> Unit) -> Unit) {
    HydraulicSheet(onDismiss) { close -> content(close) }
}

/** The verdict on an answered page: a green or red plank from the bottom with why, and the button onward. */
@Composable
private fun FeedbackSheet(q: JsonObject, st: StepUi, lang: String, page: Int, label: String, last: Boolean, onNext: () -> Unit, onRetry: (() -> Unit)?) {
    val ok = st.correct == true
    val t = q.s("t")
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
        val head = when {
            t == "free" || t == "write" -> if (ok) "要点都写到了" else "对照要点再看看"
            ok -> "答对了"
            t == "c" -> "选错了"
            else -> "还不对"
        }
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
            Feedback(q, st, lang, page, null, bare = true)
        }
        Spacer(Modifier.height(up(5)))
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(up(4))) {
            if (onRetry != null) PixelButton(onRetry, Modifier.fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream) {
                Text("改一改", style = pixelStyle(13f), modifier = Modifier.padding(horizontal = up(3)))
            }
            BrickButton(onNext, Modifier.weight(1f).heightIn(min = up(32)), frame = if (last || ok) "green" else "orange") {
                Text(label, style = pixelStyle(16f, Color.White, shadow = true))
            }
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

/** A small grey heading inside the page, with a rule after it. */
@Composable
internal fun Heading(text: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = up(2)), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = pixelStyle(11f, C.Sub))
        Spacer(Modifier.width(up(3)))
        Box(Modifier.weight(1f).height(up(1)).background(C.PaperEdge))
    }
}

/** What the mentor says over a question before it is answered. */
private fun promptFor(q: JsonObject?): String = when (q?.s("t")) {
    "c" -> "选一个。"
    "f" -> "把空填上。"
    "tr" -> "翻译一下。"
    "dict" -> "听写，写下来。"
    "o" -> "排一排顺序。"
    "write", "free" -> "写几句看看。"
    "rw" -> "改写一下。"
    else -> "读一读。"
}
