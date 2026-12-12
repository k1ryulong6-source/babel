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
import androidx.compose.runtime.key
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
    var busy by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf<Route?>(null) }
    var dir by remember { mutableStateOf(1) }
    val drawer = remember { Animatable(1f) }

    /** Every page change goes through the hydraulic blast doors (see GateSwap). */
    fun swap(d: Int, deferred: Boolean = false, fast: Boolean = false, change: () -> Unit) {
        if (busy) return
        val old = stack.last()
        if (!deferred) {
            change()
            if (stack.last() == old) return
        }
        busy = true
        dir = d
        leaving = old
        scope.launch {
            drawer.snapTo(0f)
            val total = if (fast) 620 else 900
            suspend fun to(v: Float) = drawer.animateTo(v, tween(((v - drawer.value) * total).toInt(), easing = LinearEasing))
            model.sfx.play(Sound.Hiss, 0.5f)
            to(Gate.SHUT); model.sfx.play(Sound.Clunk); model.sfx.play(Sound.Brick, 0.6f)
            to(Gate.LOCK); model.sfx.play(Sound.Hiss, 0.8f)
            to(Gate.LOCK + 0.1f); model.sfx.play(Sound.Tap, 0.7f)
            to(Gate.SWAP); if (deferred) change()
            to(Gate.OPEN); model.sfx.play(Sound.Hiss, 0.5f)
            to(1f)
            leaving = null
            busy = false
        }
    }
    fun go(r: Route) = swap(1) { stack.add(r) }
    fun back() = swap(-1) { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(r: Route) = swap(1) { stack.removeAt(stack.lastIndex); stack.add(r) }
    fun home() = swap(-1) { stack.clear(); stack.add(Route.Main(Tab.Home)) }
    fun tab(t: Tab) {
        val old = stack.last()
        if (old == Route.Main(t)) return
        swap(if (old is Route.Main && t.ordinal < old.tab.ordinal) -1 else 1, fast = true) { stack.clear(); stack.add(Route.Main(t)) }
    }
    /** Switching language swaps the whole tower behind the doors too. */
    fun language(code: String) { if (code != model.progress.lang) swap(1, deferred = true) { model.progress.setLanguage(code) } }
    BackHandler(stack.size > 1) { back() }

    CompositionLocalProvider(LocalSfx provides model.sfx) {
        PixelRoot {
            val screen: @Composable (Route) -> Unit = { r ->
                key(r) {
                    when (r) {
                        is Route.Main -> when (r.tab) {
                            Tab.Home -> HomeScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) }, onLanguage = ::language)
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
            }
            val l = leaving
            if (l != null) GateSwap(drawer.value, old = { screen(l) }, new = { screen(stack.last()) })
            else screen(stack.last())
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
