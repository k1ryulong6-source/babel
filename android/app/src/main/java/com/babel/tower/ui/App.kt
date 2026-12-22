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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.movableContentOf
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
    val music = com.babel.tower.data.Music(context)
    val articles = com.babel.tower.data.Articles(context)
    val books = com.babel.tower.data.Books(context)
    /** A link or file shared to the app from elsewhere, waiting to be imported on the reading page. */
    var incoming by mutableStateOf<Incoming?>(null)
    /** Colours of a language's brick buttons: Japanese vermilion, Spanish terracotta, English navy. */
    fun sceneBrick(lang: String) = when (lang) {
        "ja" -> listOf(Color(0xFFF2584A), Color(0xFFD23C36), Color(0xFFA82A2C), Color(0xFF7A1E26))
        "es" -> listOf(Color(0xFFF7B27A), Color(0xFFE0874E), Color(0xFFB8633A), Color(0xFF86402E))
        else -> listOf(Color(0xFF7FA0DC), Color(0xFF4F70B8), Color(0xFF3A5494), Color(0xFF283A68))
    }
    var index by mutableStateOf<CourseIndex?>(null)

    suspend fun load() {
        if (index == null) index = repo.index()
    }

    fun units(lang: String = progress.lang): List<UnitInfo> = index?.langs?.get(lang)?.units.orEmpty()

    fun lessonId(u: UnitInfo, i: Int) = "${u.id}.${i + 1}"

    /**
     * The lesson 「砌砖」 builds next: the first one not laid after the last lesson laid (so a learner who jumps
     * ahead keeps building up there), then any earlier gap; put-off lessons come last.
     */
    fun next(lang: String = progress.lang, done: Set<String> = progress.done): Pair<UnitInfo, Int>? {
        val all = units(lang).flatMap { u -> (0 until u.n).map { u to it } }
        val lastId = progress.last[lang]
        val start = all.indexOfFirst { lessonId(it.first, it.second) == lastId }.coerceAtLeast(0)
        fun open(i: Int) = lessonId(all[i].first, all[i].second).let { it !in done && it !in progress.skipped }
        (start until all.size).firstOrNull(::open)?.let { return all[it] }
        (0 until start).firstOrNull(::open)?.let { return all[it] }
        return all.firstOrNull { lessonId(it.first, it.second) !in done }
    }

    fun laidCount(lang: String = progress.lang) = units(lang).sumOf { u -> (0 until u.n).count { lessonId(u, it) in progress.done } }
    fun totalCount(lang: String = progress.lang) = units(lang).sumOf { it.n }
}

sealed interface Route {
    data class Main(val tab: Tab) : Route
    data class LessonR(val unit: UnitInfo, val index: Int) : Route
    data class DoneR(val unit: UnitInfo, val lesson: Lesson) : Route
    data class ReaderR(val id: String) : Route
    data class BookR(val id: String) : Route
    data class ChapterR(val id: String, val i: Int) : Route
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
            val total = if (fast) 600 else 860
            suspend fun to(v: Float) = drawer.animateTo(v, tween(((v - drawer.value) * total).toInt(), easing = LinearEasing))
            model.sfx.play(Sound.DoorClose, 0.8f)
            to(Gate.SHUT); model.sfx.play(Sound.Clunk)
            to(Gate.LOCK); model.sfx.play(Sound.Unlock, 0.8f)
            to(Gate.SWAP); if (deferred) change()
            to(Gate.OPEN); model.sfx.play(Sound.DoorOpen, 0.8f)
            if (deferred) model.sfx.play(Sound.lang(model.progress.lang), 0.9f)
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
    // something shared to the app (a link, an epub) goes to the reading page, which imports it
    LaunchedEffect(model.incoming) { if (model.incoming != null && stack.last() != Route.Main(Tab.Read)) tab(Tab.Read) }
    // music follows the screen: the language's own tune and street sounds at the tower, quieter in lessons
    val here = stack.last()
    val lang = model.progress.lang
    LaunchedEffect(here, lang) {
        when {
            here is Route.Main && (here.tab == Tab.Home || here.tab == Tab.Course) -> model.music.play("home_$lang", if (here.tab == Tab.Home) "day_$lang" else "")
            here is Route.LessonR -> model.music.play("lesson", quiet = true)
            here is Route.DoneR -> model.music.play("celebrate")
            here is Route.Main && here.tab == Tab.Review -> model.music.play("review")
            else -> model.music.play("reading", quiet = true)
        }
    }

    CompositionLocalProvider(LocalSfx provides model.sfx, LocalLang provides model.progress.lang) {
        PixelRoot {
            val body: @Composable (Route) -> Unit = { r ->
                    when (r) {
                        is Route.Main -> when (r.tab) {
                            Tab.Home -> HomeScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                            Tab.Course -> CourseScreen(model, onTab = ::tab, onLesson = { un, i -> go(Route.LessonR(un, i)) })
                            Tab.Review -> WordsScreen(model, onTab = ::tab)
                            Tab.Read -> ReadScreen(model, onTab = ::tab, onOpen = { go(Route.ReaderR(it)) }, onBook = { go(Route.BookR(it)) }, onChapter = { id, i -> go(Route.ChapterR(id, i)) }, onDict = { go(Route.DictR) })
                        }
                        is Route.LessonR -> LessonScreen(
                            model, r.unit, r.index,
                            onClose = { back() },
                            onFinish = { lesson -> replace(Route.DoneR(r.unit, lesson)) },
                        )
                        is Route.DoneR -> DoneScreen(model, r.unit, r.lesson, onBack = { home() })
                        is Route.ReaderR -> ReaderScreen(model, r.id, onBack = { back() })
                        is Route.BookR -> BookScreen(model, r.id, onBack = { back() }, onChapter = { i -> go(Route.ChapterR(r.id, i)) })
                        is Route.ChapterR -> ChapterScreen(model, r.id, r.i, onBack = { back() }, onGo = { i -> replace(Route.ChapterR(r.id, i)) })
                        Route.DictR -> DictScreen(model, onBack = { back() })
                    }
            }
            // one movable content per route, so a screen keeps its state while it moves between the transition's
            // slots and the plain slot (otherwise e.g. the brick screen restarts its crane on 「回到塔下」)
            val contents = remember { HashMap<Route, @Composable () -> Unit>() }
            fun content(r: Route) = contents.getOrPut(r) { movableContentOf { body(r) } }
            val l = leaving
            val top = stack.last()
            if (l != null) GateSwap(drawer.value, lang = model.progress.lang, label = routeLabel(top), old = content(l), new = content(top))
            else content(top)()
            SideEffect { if (l == null) contents.keys.retainAll(stack.toSet()) }
        }
    }
}

/** Sets the art-pixel scale (device px per art px) from the screen width. */
@Composable
fun PixelRoot(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val u = max(1, constraints.maxWidth / 195).toFloat()
        val fx = remember { Fx() }
        CompositionLocalProvider(LocalU provides u, LocalFx provides fx) { content(); FxLayer(fx) }
    }
}

/** What the gate's hanging plaque says: where the page change goes. */
fun routeLabel(r: Route): String = when (r) {
    is Route.Main -> when (r.tab) { Tab.Home -> "回到塔下"; Tab.Course -> "课程"; Tab.Review -> "单词"; Tab.Read -> "阅读" }
    is Route.LessonR -> r.unit.title
    is Route.DoneR -> "砌砖"
    is Route.ReaderR, is Route.ChapterR -> "阅读"
    is Route.BookR -> "书房"
    Route.DictR -> "词典"
}

sealed interface Incoming {
    data class Link(val url: String) : Incoming
    data class File(val uri: android.net.Uri, val name: String) : Incoming
}
