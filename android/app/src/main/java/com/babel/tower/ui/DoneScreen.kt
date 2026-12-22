package com.babel.tower.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.delay
import com.babel.tower.data.Lesson
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.UnitInfo
import com.babel.tower.data.strList

/** Builds the review cards for a finished lesson from its core words (meaning snapshot from the word list). */
suspend fun cardsFor(model: AppModel, unit: UnitInfo, lesson: Lesson): List<ReviewCard> {
    val today = model.progress.today()
    return lesson.raw["core"].strList().map { w ->
        val e = model.dict.lookup(unit.lang, w)
        ReviewCard(
            word = w, lang = unit.lang, lessonId = lesson.id, reading = e?.reading.orEmpty(), meaning = e?.meaning.orEmpty(),
            example = e?.examples?.firstOrNull()?.first.orEmpty(), exampleZh = e?.examples?.firstOrNull()?.second.orEmpty(),
            level = 0, due = today + 1,
        )
    }
}

/** How the lesson went: minutes spent, questions right of all asked. */
data class DoneStats(val minutes: Int, val right: Int, val total: Int)

/** The lesson's brick is hoisted by the crane and laid into the floor under construction; it stays there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoneScreen(model: AppModel, unit: UnitInfo, lesson: Lesson, onBack: () -> Unit, animate: Boolean = true, stats: DoneStats? = null) {
    // a lesson learned again (e.g. a cracked brick from the course page) is a repair, not a new brick
    val wasDone = remember { lesson.id in model.progress.done }
    val wasCracked = remember { lesson.id in model.progress.crackedLessons(unit.lang) }
    val before = remember { if (wasDone) model.progress.done else model.progress.done - lesson.id }
    val floorIdx = model.units(unit.lang).indexOf(unit)
    val slot = lesson.id.substringAfterLast('.').toIntOrNull()?.minus(1)?.coerceIn(0, 5) ?: 0
    val laidBefore = (0 until unit.n).count { model.lessonId(unit, it) in before }
    var words by remember { mutableStateOf<List<String>>(emptyList()) }
    var finished by remember { mutableStateOf(!animate) }
    val world = rememberWorld()
    val stage = remember { stageFor(model, unit.lang, if (animate || wasDone) before else before + lesson.id, focus = unit) }
    remember(world) { world.site = true; world.anchor = 172.0; world.set(stage); world.onLaid = { finished = true }; 0 }
    LaunchedEffect(lesson.id) {
        val cards = cardsFor(model, unit, lesson)
        words = cards.map { it.word }
        if (!wasDone) model.progress.completeLesson(lesson.id, cards) else model.progress.repairLesson(lesson.id)
    }
    // the foreman on the scaffold has the last word
    val fx = LocalFx.current
    LaunchedEffect(finished) { if (finished) mentorLine(unit.lang, true, slot).let { world.foremanSays(it.first, it.second) } }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        delay(600)
        val ok = if (wasDone) world.startRepair(stage.cur, slot) else world.startLay(stage.cur, slot)
        if (!ok) { world.react(true); delay(900); finished = true }
    }
    val laid = if (wasDone) laidBefore else laidBefore + 1
    val floor = stage.cur

    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(6))) {
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(finished, enter = slideInVertically(androidx.compose.animation.core.spring(dampingRatio = .8f, stiffness = 380f)) { it }) {
                Column {
                    val bc = model.sceneBrick(unit.lang)
                    // the panel lands: the sign over it throws sparks
                    var sign by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
                    LaunchedEffect(Unit) { if (animate) { delay(300); repeat(2) { fx.sparks(sign.center, sign.size, listOf(Color(0xFFFFE27A), Color.White, Color(0xFFFFB45A)), 22); delay(420) } } }
                    Box(Modifier.fillMaxWidth().padding(horizontal = up(6)), contentAlignment = Alignment.TopCenter) {
                        Column(Modifier.padding(top = up(13)).fillMaxWidth().frame("cream").padding(start = up(9), end = up(9), top = up(19), bottom = up(11)), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(lesson.title, style = bodyStyle(17f), textAlign = TextAlign.Center, modifier = Modifier.arrive(0, wait = 160))
                            Spacer(Modifier.height(up(5)))
                            // the storey's course of bricks, this lesson's among them
                            Row(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalAlignment = Alignment.CenterVertically) {
                                for (i in 0 until unit.n) {
                                    val isDone = model.lessonId(unit, i) in before || i == slot
                                    Brick(if (i == slot) BrickState.Next else if (isDone) BrickState.Done else BrickState.Todo, 17, 9, colors = bc, modifier = Modifier.arrive(i, wait = 240 + if (i == slot) 380 else 0, from = -16f))
                                }
                            }
                            stats?.let {
                                Spacer(Modifier.height(up(7)))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(up(4))) {
                                    Stat("${countUp(it.minutes, 620)}", "分钟", Color(0xFF4F7BD8), Modifier.weight(1f).popIn(0, wait = 560))
                                    Stat("${countUp(it.right, 760)}/${it.total}", "答对", Color(0xFF3E9A4E), Modifier.weight(1f).popIn(2, wait = 560))
                                    Stat("${countUp(words.size, 900)}", if (wasDone) "词记牢" else "新词", Color(0xFFD9702E), Modifier.weight(1f).popIn(4, wait = 560))
                                }
                            }
                            if (words.isNotEmpty()) {
                                Spacer(Modifier.height(up(7)))
                                Heading(if (wasDone) "又记牢了" else "明天回来修补")
                                Spacer(Modifier.height(up(2)))
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(up(3)), verticalArrangement = Arrangement.spacedBy(up(3))) {
                                    words.forEachIndexed { i, w ->
                                        Box(Modifier.popIn(i, wait = 1000).pixelNote(bc[1], C.Out).padding(horizontal = up(4), vertical = up(2))) { Text(w, style = bodyStyle(14f, Color.White)) }
                                    }
                                }
                            }
                        }
                        Box(Modifier.onGloballyPositioned { sign = it.boundsInRoot() }) { WoodTitle(
                            when {
                                wasCracked -> "裂缝补好了"
                                wasDone -> "又练了一遍"
                                laid >= unit.n -> "第 $floor 层封顶！"
                                else -> "砌好了！"
                            }, sub = if (laid >= unit.n && !wasDone) null else "第 $floor 层 · $laid/${unit.n}", size = 18f,
                        ) }
                    }
                    Spacer(Modifier.height(up(6)))
                    BrickButton(onBack, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(17)).fillMaxWidth().heightIn(min = up(34)), frame = "orange") {
                        Text("回到塔下", style = pixelStyle(15f, Color.White, shadow = true))
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, color: Color, modifier: Modifier) {
    Column(modifier.pixelNote(Color.White, C.Out).padding(vertical = up(4)), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = pixelStyle(19f, color))
        Text(label, style = pixelStyle(11f, C.Sub))
    }
}
