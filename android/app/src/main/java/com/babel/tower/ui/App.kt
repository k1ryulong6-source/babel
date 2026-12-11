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
            wipe.animateTo(1f, tween(380, easing = LinearEasing))
            change()
            wipe.animateTo(2f, tween(420, easing = LinearEasing))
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

@Composable
private fun BrickWipe(p: Float, bricks: List<Color>) {
    if (p <= 0f || p >= 2f) return
    val u = LocalU.current
    Canvas(Modifier.fillMaxSize()) {
        val bw = 16 * u; val bh = 8 * u
        val cols = (size.width / bw).toInt() + 2
        val rows = (size.height / bh).toInt() + 1
        for (r in 0 until rows) {
            val fromBottom = rows - 1 - r
            for (c in 0 until cols) {
                val jit = ((c * 37 + r * 91) % 7) / 7f
                val x = c * bw - (if (r % 2 == 1) bw / 2 else 0f)
                val y0 = r * bh
                val y = if (p <= 1f) {
                    val t0 = fromBottom.toFloat() / rows * 0.62f + jit * 0.12f
                    val l = ((p - t0) / 0.26f).coerceIn(0f, 1f)
                    if (l <= 0f) continue
                    y0 - (1 - l) * (1 - l) * 40 * u
                } else {
                    val t1 = fromBottom.toFloat() / rows * 0.5f + jit * 0.15f
                    val l = ((p - 1f - t1) / 0.35f).coerceIn(0f, 1f)
                    y0 + l * l * size.height
                }
                val yy = (y / u).toInt() * u
                drawRect(C.Out, Offset(x, yy), Size(bw, bh))
                drawRect(bricks[1], Offset(x + u, yy + u), Size(bw - 2 * u, bh - 2 * u))
                drawRect(bricks[0], Offset(x + u, yy + u), Size(bw - 2 * u, u))
                drawRect(bricks[2], Offset(x + u, yy + bh - 2 * u), Size(bw - 2 * u, u))
            }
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
