package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.math.roundToInt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color

/** One of the day's jobs: how many are done of how many. */
data class Job(val done: Int, val total: Int) {
    val over get() = done >= total
}

/** What the home plaque and the words page show about today. [quizzes] = the course's own review questions that are due. */
data class Today(val minutes: Int, val goal: Int, val streak: Int, val lesson: Job, val repairs: Job, val quizzes: Job, val news: Job)

/** Minutes a day the course is planned for. */
private const val DAY_GOAL = 40

/** Today in the language being learned; the minutes and the days in a row count every language. */
fun todayOf(model: AppModel): Today {
    val p = model.progress
    val d = p.day(p.lang)
    return Today(
        p.minutesToday, DAY_GOAL, p.streak, Job(d.lessons, maxOf(1, d.lessons)), Job(d.reviews, d.reviews + p.dueCards(p.lang).size),
        Job(d.recalls, d.recalls + p.dueRecalls(p.lang).size), Job(p.learnedToday(p.lang), p.newPerDay),
    )
}

/** A row of [n] small bricks on a dark slot, [f] of them laid: the app's progress bar. */
@Composable
fun BrickBar(f: Float, modifier: Modifier = Modifier, n: Int = 10, colors: List<Color> = C.Brick, wait: Int = 250) {
    // laid one after another when the bar comes up, each dropping into its place
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(f) { kotlinx.coroutines.delay(wait.toLong()); a.animateTo(f, androidx.compose.animation.core.tween(300 + (500 * f.coerceIn(0f, 1f)).toInt(), easing = androidx.compose.animation.core.LinearEasing)) }
    Canvas(modifier.height(up(6))) {
        val u = size.height / 6
        drawRect(C.Out, Offset(0f, 0f), size)
        drawRect(Color(0xFF5A4060), Offset(u / 2, u / 2), Size(size.width - u, size.height - u))
        val w = (size.width - 2 * u - (n - 1) * u / 2) / n
        val on = a.value.coerceIn(0f, 1f) * n
        val moving = a.value < f - .001f
        for (i in 0 until n) {
            val x = u + i * (w + u / 2)
            val k = (on - i).coerceIn(0f, 1f)
            if (k <= 0f) break
            val drop = moving && k < 1f
            val y = u - if (drop) ((1 - k) * 8).roundToInt() * u / 2 else 0f
            val ww = if (drop) w else w * k
            drawRect(colors[1], Offset(x, y), Size(ww, size.height - 2 * u))
            drawRect(if (moving && on - i < 2f) Color.White else colors[0], Offset(x, y), Size(ww, u / 2))
            drawRect(colors[2], Offset(x, y + size.height - 2.5f * u), Size(ww, u / 2))
        }
    }
}

/** The pilot flame of the streak, a few hard pixels. */
@Composable
fun Flame(modifier: Modifier = Modifier, lit: Boolean = true) {
    val rows = listOf("...k....", "..kok...", "..kook..", ".koook..", ".kooyok.", "kooyyook", "koyywyok", "koywwyok", ".kyyyyk.", "..kkkk..")
    val pal = if (lit) mapOf('k' to Color(0xFF7A2A2E), 'o' to Color(0xFFF07A2E), 'y' to Color(0xFFFFC84A), 'w' to Color(0xFFFFF6D0))
    else mapOf('k' to Color(0xFF6A5A6A), 'o' to Color(0xFFA89AA8), 'y' to Color(0xFFC8BCC8), 'w' to Color(0xFFE0D8E0))
    Canvas(modifier.size(up(8), up(10))) {
        val u = size.width / 8
        rows.forEachIndexed { y, r -> r.forEachIndexed { x, c -> pal[c]?.let { drawRect(it, Offset(x * u, y * u), Size(u, u)) } } }
    }
}

/** The wooden plaque over the tower: days in a row, and today's minutes as a course of bricks. */
@Composable
fun TodayPlaque(t: Today, bricks: List<Color>, onClick: () -> Unit) {
    Clickable(onClick) {
        Row(Modifier.frame("wood").padding(start = up(6), end = up(7), top = up(4), bottom = up(7)), verticalAlignment = Alignment.CenterVertically) {
            Flame(lit = t.streak > 0)
            Spacer(Modifier.width(up(3)))
            Text("${t.streak}", style = pixelStyle(16f, Color.White, shadow = true))
            Spacer(Modifier.width(up(6)))
            Column {
                Text("今日 ${t.minutes}/${t.goal} 分", style = pixelStyle(11f, Color(0xFFFFEBD0), shadow = true))
                Spacer(Modifier.height(up(1)))
                BrickBar(t.minutes / t.goal.coerceAtLeast(1).toFloat(), Modifier.width(up(56)), n = 8, colors = bricks)
            }
        }
    }
}

/** A line of the day's work order: a stamp, what it is, how far it is, and its bar. */
@Composable
fun JobLine(stamp: String, color: Color, label: String, j: Job, bar: List<Color>, order: Int = 0, onClick: (() -> Unit)? = null) {
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(vertical = up(3)), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(up(17)).pixelNote(if (j.over) Color(0xFF4FA85A) else color, C.Out), contentAlignment = Alignment.Center) {
                Text(if (j.over) "✓" else stamp, style = pixelStyle(13f, Color.White, shadow = true))
            }
            Spacer(Modifier.width(up(5)))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(label, style = pixelStyle(13f), modifier = Modifier.weight(1f))
                    Text("${j.done}/${j.total}" + if (onClick != null) " ›" else "", style = pixelStyle(12f, C.Sub))
                }
                Spacer(Modifier.height(up(2)))
                BrickBar(if (j.total == 0) 1f else j.done / j.total.toFloat(), Modifier.fillMaxWidth(), n = 12, colors = bar, wait = 380 + order * 130)
            }
        }
    }
    if (onClick != null) Clickable(onClick) { body() } else body()
}

/** Today's jobs, raised on the lift from the home plaque. */
@Composable
fun TodaySheet(t: Today, bricks: List<Color>, onClose: () -> Unit, onLesson: () -> Unit, onWords: () -> Unit) {
    HydraulicSheet(onClose) { close ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日工单", style = pixelStyle(17f), modifier = Modifier.weight(1f))
            Flame(lit = t.streak > 0)
            Spacer(Modifier.width(up(3)))
            Text("连续 ${t.streak} 天", style = pixelStyle(12f, C.Sub))
        }
        Spacer(Modifier.height(up(5)))
        JobLine("砌", Color(0xFFDB7148), "学一课", t.lesson, bricks, 0) { close(onLesson) }
        if (t.repairs.total > 0) JobLine("补", Color(0xFFD9504A), "修补到期的词", t.repairs, bricks, 1) { close(onWords) }
        if (t.quizzes.total > 0) JobLine("验", Color(0xFF4F7BD8), "复查学过的课", t.quizzes, bricks, 2) { close(onWords) }
        JobLine("烧", Color(0xFFE8922E), "背新词", t.news, bricks, 3) { close(onWords) }
        Spacer(Modifier.height(up(5)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            BrickBar(t.minutes / t.goal.coerceAtLeast(1).toFloat(), Modifier.weight(1f), n = 14, colors = bricks, wait = 900)
            Spacer(Modifier.width(up(5)))
            Text("${t.minutes}/${t.goal} 分钟", style = pixelStyle(12f, C.Sub))
        }
        Spacer(Modifier.height(up(2)))
    }
}
