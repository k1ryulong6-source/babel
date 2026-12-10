package com.babel.tower.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.babel.tower.data.Lesson
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.UnitInfo
import com.babel.tower.data.strList
import kotlin.math.floor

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoneScreen(model: AppModel, unit: UnitInfo, lesson: Lesson, onBack: () -> Unit, animate: Boolean = true) {
    var words by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(lesson.id) {
        val cards = cardsFor(model, unit, lesson)
        words = cards.map { it.word }
        if (lesson.id !in model.progress.done) model.progress.completeLesson(lesson.id, cards)
    }
    val drop = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { if (animate) drop.animateTo(1f, tween(900, easing = LinearEasing)) }
    val floor = model.units(unit.lang).indexOf(unit) + 1
    val laid = (0 until unit.n).count { model.lessonId(unit, it) in model.progress.done }

    Box(Modifier.fillMaxSize()) {
        TowerScene(unit.lang, done = true)
        // the glowing brick drops from the crane into today's slot (art coords: slot at 98,139)
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 195f
            val t = drop.value
            val y = 92f + (139f - 92f) * t
            val x = 93f
            fun r(ax: Float, ay: Float, w: Float, h: Float, c: Color) = drawRect(c, Offset(floor(ax) * s, floor(ay) * s), Size(w * s, h * s))
            r(x - 1, y - 1, 22f, 9f, Color.White)
            r(x, y, 20f, 7f, C.Gold); r(x, y, 20f, 2f, Color.White); r(x, y + 6, 20f, 1f, Color(0xFFF2A93A))
            if (t < 1f) for (k in 0 until 3) r(x + 4 + k * 6, y - 12 + k * 2, 1f, 8f - k * 2, Color.White)
            else {
                val sp = listOf(-4f to -3f, 23f to -4f, 25f to 6f, -5f to 7f, 10f to -7f)
                sp.forEach { (dx, dy) -> r(x + dx, y + dy, 1f, 1f, Color.White) }
                val conf = listOf(Color(0xFFFF6F91), Color(0xFFFFD34E), Color(0xFF56B85C), Color(0xFF4F7BD8), Color.White)
                val rnd = java.util.Random(2)
                repeat(40) { r(20f + rnd.nextInt(155), 60f + rnd.nextInt(140), 2f, 1f, conf[rnd.nextInt(conf.size)]) }
            }
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(4))) {
            Spacer(Modifier.weight(1f))
            Column(Modifier.fillMaxWidth().padding(horizontal = up(4)).pixelPanel().padding(up(8))) {
                ForemanSays {
                    Text("砌好了！", style = pixelStyle(16f))
                    Spacer(Modifier.height(up(2)))
                    Text(
                        "「${lesson.title}」这块砖已经砌进第 $floor 层，本层 $laid/${unit.n} 块。" +
                            if (words.isNotEmpty()) "下面 ${words.size} 个核心词进了修补清单，明天会出现第一道裂缝。" else "",
                        style = bodyStyle(14f),
                    )
                }
                if (words.isNotEmpty()) {
                    Spacer(Modifier.height(up(5)))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(up(3)), verticalArrangement = Arrangement.spacedBy(up(3))) {
                        words.forEach { w ->
                            Box(Modifier.pixelNote(C.Brick[1], C.Out).padding(horizontal = up(4), vertical = up(2))) {
                                Text(w, style = bodyStyle(14f, Color.White, bold = true).copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(up(5)))
            PixelButton(onBack, Modifier.fillMaxWidth().padding(horizontal = up(8)).height(up(30))) {
                Text("回到塔下", style = pixelStyle(15f, Color.White, shadow = true))
            }
        }
    }
}
