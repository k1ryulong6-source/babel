package com.babel.tower.ui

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

/** The lesson's brick is hoisted by the crane and laid into the floor under construction; it stays there. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoneScreen(model: AppModel, unit: UnitInfo, lesson: Lesson, onBack: () -> Unit, animate: Boolean = true) {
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
    remember(world) { world.set(stage); world.onLaid = { finished = true }; 0 }
    LaunchedEffect(lesson.id) {
        val cards = cardsFor(model, unit, lesson)
        words = cards.map { it.word }
        if (!wasDone) model.progress.completeLesson(lesson.id, cards) else model.progress.repairLesson(lesson.id)
    }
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
            AnimatedVisibility(finished, enter = slideInVertically(tween(260)) { it }) {
                Column {
                    Column(Modifier.fillMaxWidth().padding(horizontal = up(6)).pixelPanel().padding(start = up(9), end = up(9), top = up(8), bottom = up(10))) {
                        val l = unit.lang
                        MentorSays(l, "happy", if (wasDone) (if (l == "ja") "直ったね。" else if (l == "es") "¡Arreglado!" else "Good as new!") to "修好了。"
                            else (if (l == "ja") "お疲れさま！" else if (l == "es") "¡Buen trabajo!" else "Good job!") to "辛苦啦！")
                        Spacer(Modifier.height(up(5)))
                        Text(
                            when {
                                wasCracked -> "裂缝补好了  第 $floor 层"
                                wasDone -> "又练了一遍  第 $floor 层"
                                laid >= unit.n -> "第 $floor 层封顶！"
                                else -> "砌好了  第 $floor 层 $laid/${unit.n}"
                            }, style = pixelStyle(17f),
                        )
                        Spacer(Modifier.height(up(2)))
                        Text("「${lesson.title}」", style = bodyStyle(13f, C.Sub))
                        if (words.isNotEmpty()) {
                            Spacer(Modifier.height(up(5)))
                            Text(if (wasDone) "这 ${words.size} 个词又记牢了" else "明天来修补这 ${words.size} 个词", style = pixelStyle(12f, C.Sub))
                            Spacer(Modifier.height(up(3)))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(up(3)), verticalArrangement = Arrangement.spacedBy(up(3))) {
                                val bc = model.sceneBrick(unit.lang)
                                words.forEach { w ->
                                    Box(Modifier.pixelNote(bc[1], C.Out).padding(horizontal = up(4), vertical = up(2))) {
                                        Text(w, style = bodyStyle(14f, Color.White))
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(up(6)))
                    BrickButton(onBack, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(30)).fillMaxWidth().heightIn(min = up(32)), colors = model.sceneBrick(unit.lang)) {
                        Text("回到塔下", style = pixelStyle(15f, Color.White, shadow = true))
                    }
                }
            }
        }
    }
}
