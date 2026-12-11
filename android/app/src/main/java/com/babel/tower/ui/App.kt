package com.babel.tower.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import com.babel.tower.data.Sound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.babel.tower.data.CourseIndex
import com.babel.tower.data.CourseRepository
import com.babel.tower.data.Dictionary
import com.babel.tower.data.Lesson
import com.babel.tower.data.Progress
import com.babel.tower.data.Speaker
import com.babel.tower.data.UnitInfo
import kotlin.math.max

class AppModel(context: Context) {
    val repo = CourseRepository(context)
    val progress = Progress(context)
    val dict = Dictionary(context)
    val speaker: Speaker = Speaker(context)
    val sfx = com.babel.tower.data.Sfx(context)
    val articles = com.babel.tower.data.Articles(context)
    private val scene by lazy { SceneData.get(context) }

    /** Brick colours of a language's tower (ja red brick, es sandstone, en blue-grey stone). */
    fun sceneBrick(lang: String) = scene.brick[lang] ?: C.Brick
    var index by mutableStateOf<CourseIndex?>(null)

    suspend fun load() {
        if (index == null) index = repo.index()
    }

    fun units(lang: String = progress.lang): List<UnitInfo> = index?.langs?.get(lang)?.units.orEmpty()

    fun lessonId(u: UnitInfo, i: Int) = "${u.id}.${i + 1}"

    /** First lesson of the language (in course order) not laid yet; put-off lessons come last. */
    fun next(lang: String = progress.lang): Pair<UnitInfo, Int>? {
        var later: Pair<UnitInfo, Int>? = null
        for (u in units(lang)) {
            for (i in 0 until u.n) {
                val id = lessonId(u, i)
                if (id in progress.done) continue
                if (id in progress.skipped) { if (later == null) later = u to i; continue }
                return u to i
            }
        }
        return later
    }

    fun laidCount(lang: String = progress.lang) = units(lang).sumOf { u -> (0 until u.n).count { lessonId(u, it) in progress.done } }
    fun totalCount(lang: String = progress.lang) = units(lang).sumOf { it.n }
}

sealed interface Route {
    data class Main(val tab: Tab) : Route
    data class LessonR(val unit: UnitInfo, val index: Int) : Route
    data class DoneR(val unit: UnitInfo, val lesson: Lesson) : Route
    data class ReaderR(val id: String) : Route
    data object DictR : Route
}

@Composable
fun BabelApp(model: AppModel, start: Route = Route.Main(Tab.Home)) {
    LaunchedEffect(Unit) { model.load() }
    val stack = remember { mutableStateListOf(start) }
    val scope = rememberCoroutineScope()
    val wipe = remember { Animatable(0f) }
    var busy by remember { mutableStateOf(false) }

    /** Scene change with the brick-wall wipe: a wall builds up over the screen, then crumbles away. */
    fun nav(change: () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            model.sfx.play(Sound.Whoosh)
            wipe.snapTo(0f)
            wipe.animateTo(1f, tween(320, easing = LinearEasing))
            change()
            delay(90)
            wipe.animateTo(2f, tween(320, easing = LinearEasing))
            wipe.snapTo(0f)
            busy = false
        }
    }
    fun go(r: Route) = nav { stack.add(r) }
    fun back() = nav { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(r: Route) = nav { stack.removeAt(stack.lastIndex); stack.add(r) }
    fun home() = nav { stack.clear(); stack.add(Route.Main(Tab.Home)) }
    fun tab(t: Tab) { if (busy) return; model.sfx.play(Sound.Page, 0.6f); stack.clear(); stack.add(Route.Main(t)) }
    BackHandler(stack.size > 1) { back() }

    CompositionLocalProvider(LocalSfx provides model.sfx) {
        PixelRoot {
            AnimatedContent(
                targetState = stack.last(),
                transitionSpec = {
                    val a = initialState; val b = targetState
                    if (a is Route.Main && b is Route.Main) {
                        val dir = if (b.tab.ordinal > a.tab.ordinal) 1 else -1
                        (slideInHorizontally(tween(220)) { it * dir / 3 } + fadeIn(tween(220))) togetherWith
                            (slideOutHorizontally(tween(220)) { -it * dir / 3 } + fadeOut(tween(180)))
                    } else EnterTransition.None togetherWith ExitTransition.None
                },
                label = "route",
            ) { r ->
                when (r) {
                    is Route.Main -> when (r.tab) {
                        Tab.Home -> HomeScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                        Tab.Course -> CourseScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                        Tab.Review -> ReviewScreen(model, onTab = ::tab)
                        Tab.Read -> ReadScreen(model, onTab = ::tab, onOpen = { go(Route.ReaderR(it)) }, onDict = { go(Route.DictR) })
                    }
                    is Route.LessonR -> LessonScreen(
                        model, r.unit, r.index,
                        onClose = { back() },
                        onFinish = { lesson -> replace(Route.DoneR(r.unit, lesson)) },
                    )
                    is Route.DoneR -> DoneScreen(model, r.unit, r.lesson, onBack = { home() })
                    is Route.ReaderR -> ReaderScreen(model, r.id, onBack = { back() })
                    Route.DictR -> DictScreen(model, onBack = { back() })
                }
            }
            BrickWipe(wipe.value, model.sceneBrick(model.progress.lang))
        }
    }
}

/**
 * Scene change: dark pixel tiles close in from the edges as a stepped diamond, then open from the centre.
 * Tiles grow in four hard steps, so it reads as pixel art rather than a smooth fade.
 */
@Composable
private fun BrickWipe(p: Float, bricks: List<Color>) {
    if (p <= 0f || p >= 2f) return
    val u = LocalU.current
    Canvas(Modifier.fillMaxSize()) {
        val tile = 10 * u
        val cols = (size.width / tile).toInt() + 1
        val rows = (size.height / tile).toInt() + 1
        val cx = (cols - 1) / 2f
        val cy = (rows - 1) / 2f
        val maxD = cx + cy
        val dark = Color(0xFF2A1830)
        for (r in 0 until rows) for (c in 0 until cols) {
            val d = (kotlin.math.abs(c - cx) + kotlin.math.abs(r - cy)) / maxD   // 0 centre .. 1 corners
            val t = if (p <= 1f) ((p - (1f - d) * 0.7f) / 0.3f) else (1f - ((p - 1f) - d * 0.7f) / 0.3f)
            val step = (t.coerceIn(0f, 1f) * 4).toInt()      // 0..4 hard steps
            if (step == 0) continue
            val w = ((tile / u) * step / 4f).toInt().coerceAtLeast(1) * u
            val x = c * tile + (tile - w) / 2
            val y = r * tile + (tile - w) / 2
            drawRect(dark, Offset(x, y), Size(w, w))
        }
        // when fully closed, a single glowing brick in the middle
        if (p in 0.92f..1.12f) {
            val bw = 32 * u; val bh = 14 * u
            val x = ((size.width - bw) / 2 / u).toInt() * u
            val y = ((size.height - bh) / 2 / u).toInt() * u
            drawRect(Color.White, Offset(x - u, y - u), Size(bw + 2 * u, bh + 2 * u))
            drawRect(C.Gold, Offset(x, y), Size(bw, bh))
            drawRect(Color.White, Offset(x, y), Size(bw, 2 * u))
            drawRect(Color(0xFFF2A93A), Offset(x, y + bh - 2 * u), Size(bw, 2 * u))
        }
    }
}

/** Sets the art-pixel scale (device px per art px) from the screen width. */
@Composable
fun PixelRoot(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = max(1, constraints.maxWidth / 195).toFloat()
        CompositionLocalProvider(LocalU provides u) { content() }
    }
}
