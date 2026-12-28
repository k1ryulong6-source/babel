package com.babel.tower.ui

import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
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
import com.babel.core.Ask
import com.babel.core.Kana
import com.babel.core.LessonDoc
import com.babel.core.LessonResult
import com.babel.core.Question
import com.babel.core.byEar
import com.babel.core.unheard
import com.babel.tower.data.ContentDb
import com.babel.tower.data.LessonSession
import com.babel.tower.data.Recall
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.Progress
import com.babel.tower.data.Speaker
import com.babel.tower.data.UnitInfo
import com.babel.tower.data.WordItem
import kotlin.math.max

/** Everything the screens work with; lives as long as the app is on screen, also through rotations. */
class AppModel(context: Context) : ViewModel() {
    val content = ContentDb(context)
    val repo = CourseRepository(content)
    val progress = Progress(context)
    val dict = Dictionary(content)
    val speaker: Speaker = Speaker(context)
    val sfx = com.babel.tower.data.Sfx(context)
    val music = com.babel.tower.data.Music(context)
    val articles = com.babel.tower.data.Articles(context)
    val books = com.babel.tower.data.Books(context)
    /** The pages open, the last one on top. */
    val stack = mutableStateListOf<Route>()
    /** The lesson being taken, for its clock. */
    var session: LessonSession? = null
    /** When the screen was last touched (elapsed ms), and whether the app is in front: study time only runs then. */
    var touched = SystemClock.elapsedRealtime()
    var inFront = true

    /** Adds [seconds] of study, unless the phone just lies there. [LessonSession]s keep their own time too. */
    fun studied(seconds: Int) {
        if (!inFront || SystemClock.elapsedRealtime() - touched > IDLE) return
        progress.addTime(progress.lang, seconds)
        session?.addTime(seconds)
    }

    override fun onCleared() { speaker.shutdown(); sfx.release(); progress.flush() }

    /** A link or file shared to the app from elsewhere, waiting to be imported on the reading page. */
    var incoming by mutableStateOf<Incoming?>(null)
    /** Colours of a language's brick buttons: Japanese vermilion, Spanish terracotta, English navy. */
    fun sceneBrick(lang: String) = when (lang) {
        "ja" -> listOf(Color(0xFFF2584A), Color(0xFFD23C36), Color(0xFFA82A2C), Color(0xFF7A1E26))
        "es" -> listOf(Color(0xFFF7B27A), Color(0xFFE0874E), Color(0xFFB8633A), Color(0xFF86402E))
        else -> listOf(Color(0xFF7FA0DC), Color(0xFF4F70B8), Color(0xFF3A5494), Color(0xFF283A68))
    }
    var index by mutableStateOf<CourseIndex?>(null)

    /** Opens the course (the first start after an update unpacks it, which takes a moment). */
    suspend fun load() {
        if (index != null) return
        try {
            val i = repo.index()
            val size = i.langs.values.flatMap { it.units }.associate { it.id to it.n }
            progress.carryOver(repo.moved()) { size[it] ?: 0 }
            index = i
            problem = null
            dict.loadHomographs()
            progress.refreshCards(content.version) { from, cards -> currentCards(from, cards) }
        } catch (e: java.io.IOException) {
            android.util.Log.e("babel", "course not unpacked", e)
            problem = "课程没能解包，多半是手机空间不够。腾出 100 MB 后重新打开就好，学习记录不受影响。"
        }
    }

    /** Why the course can't be opened, to be told to the learner. */
    var problem by mutableStateOf<String?>(null)
        private set

    fun units(lang: String = progress.lang): List<UnitInfo> = index?.langs?.get(lang)?.units.orEmpty()

    fun lessonId(u: UnitInfo, i: Int) = "${u.id}.${i + 1}"

    /**
     * The lesson 「砌砖」 builds next: the first one not laid after the last lesson laid (so a learner who jumps
     * ahead keeps building up there), then any earlier gap; put-off lessons come last.
     */
    fun next(lang: String = progress.lang, done: Set<String> = progress.done): Pair<UnitInfo, Int>? {
        val all = units(lang).filter { it.ready }.flatMap { u -> (0 until u.n).map { u to it } }
        val lastId = progress.last[lang]
        val start = all.indexOfFirst { lessonId(it.first, it.second) == lastId }.coerceAtLeast(0)
        fun open(i: Int) = lessonId(all[i].first, all[i].second).let { it !in done && it !in progress.skipped }
        (start until all.size).firstOrNull(::open)?.let { return all[it] }
        (0 until start).firstOrNull(::open)?.let { return all[it] }
        return all.firstOrNull { lessonId(it.first, it.second) !in done }
    }

    fun laidCount(lang: String = progress.lang) = units(lang).sumOf { u -> (0 until u.n).count { lessonId(u, it) in progress.done } }
    fun totalCount(lang: String = progress.lang) = units(lang).sumOf { it.n }

    /** The review cards for a finished lesson: its core words, which bring their meaning along. */
    fun cardsFor(l: LessonDoc): List<ReviewCard> = l.words.map { progress.newCard(l.lang, it.word, l.id, it.reading, it.zh, it.example, it.exampleZh) }

    /** What cards made [from] a lesson or a word book would say if they were made now. */
    private suspend fun currentCards(from: String, cards: List<ReviewCard>): List<ReviewCard> {
        val lang = cards.first().lang
        if (from.startsWith("book:")) return dict.lookup(lang, cards.map { it.word }).map { WordItem.of(it) }.map { progress.newCard(lang, it.word, from, it.reading, it.meaning, it.example, it.exampleZh) }
        val words = cards.mapTo(HashSet()) { it.word }
        return if (from.startsWith("$lang.")) repo.lesson(from)?.let(::cardsFor).orEmpty().filter { it.word in words } else emptyList()
    }

    /** No voice on the phone for [lang]: what has to be heard isn't asked. */
    private fun mute(lang: String) = speaker.speaks(lang) == false

    /** The ways a word can be asked on this phone. */
    fun asks(lang: String): Set<Ask> = setOfNotNull(Ask.Meaning, Ask.Word, Ask.Listen.takeIf { !mute(lang) })

    /** Reads a single word aloud. */
    fun sayWord(word: String, reading: String, lang: String) = speaker.say(dict.spoken(lang, word, reading), lang)

    /** Starts [l], or goes on where it was left. */
    fun begin(l: LessonDoc, exitOnly: Boolean = false) =
        LessonSession(if (mute(l.lang)) l.unheard() else l, progress, exitOnly, kana = dict.kana).also { session = it }

    /** Questions of earlier lessons that are due again, about a dozen at a time; null when there are none. */
    suspend fun recall(lang: String = progress.lang): RecallSession? {
        val parts = ArrayList<Pair<Recall, List<Question>>>()
        for (r in progress.dueRecalls(lang)) {
            if (parts.sumOf { it.second.size } >= 10) break
            val q = repo.review(r.lesson, r.round).filterNot { it.byEar && mute(lang) }
            if (q.isEmpty()) progress.drop(r) else parts += r to q
        }
        return if (parts.isEmpty()) null else RecallSession(progress, lang, parts, dict.kana).also { session = it.session }
    }

    private companion object { const val IDLE = 180_000L }
}

/** A round of old lesson questions; [finish] books the result with each lesson they came from. */
class RecallSession(private val progress: Progress, lang: String, private val parts: List<Pair<Recall, List<Question>>>, kana: Kana = Kana.NONE) {
    val session = LessonSession.recall(lang, parts.flatMap { it.second }, progress, kana)
    fun finish() {
        var i = 0
        for ((r, qs) in parts) {
            val first = qs.map { session.given("q${i++}")?.first }.filterNotNull()
            progress.recalled(r, if (first.isEmpty()) 1.0 else first.count { it }.toDouble() / first.size)
        }
    }
}

sealed interface Route {
    data class Main(val tab: Tab) : Route
    data class LessonR(val unit: UnitInfo, val index: Int) : Route
    data class DoneR(val unit: UnitInfo, val lesson: LessonDoc, val result: LessonResult?) : Route
    data object RecallR : Route
    data class ReaderR(val id: String) : Route
    data class BookR(val id: String) : Route
    data class ChapterR(val id: String, val i: Int) : Route
    data object DictR : Route
}

private const val TICK = 5

@Composable
fun BabelApp(model: AppModel, start: Route = Route.Main(Tab.Home)) {
    LaunchedEffect(Unit) { model.load() }
    val stack = remember { model.stack.apply { if (isEmpty()) add(start) } }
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
    // the study clock runs in lessons, word work and reading
    val studying = stack.last().let { it is Route.LessonR || it is Route.RecallR || it is Route.ReaderR || it is Route.ChapterR || it == Route.Main(Tab.Review) }
    LaunchedEffect(studying) { while (studying) { delay(TICK * 1000L); model.studied(TICK) } }
    LaunchedEffect(stack.last()) { if (stack.last().let { it !is Route.LessonR && it !is Route.RecallR }) model.session = null }
    // music follows the screen: the language's own tune and street sounds at the tower, quieter in lessons
    val here = stack.last()
    val lang = model.progress.lang
    LaunchedEffect(here, lang) {
        when {
            here is Route.Main && (here.tab == Tab.Home || here.tab == Tab.Course) -> model.music.play("home_$lang", if (here.tab == Tab.Home) "day_$lang" else "")
            here is Route.LessonR || here is Route.RecallR -> model.music.play("lesson", quiet = true)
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
                            Tab.Review -> WordsScreen(model, onTab = ::tab, onRecall = { go(Route.RecallR) })
                            Tab.Read -> ReadScreen(model, onTab = ::tab, onOpen = { go(Route.ReaderR(it)) }, onBook = { go(Route.BookR(it)) }, onChapter = { id, i -> go(Route.ChapterR(id, i)) }, onDict = { go(Route.DictR) })
                        }
                        is Route.LessonR -> LessonScreen(
                            model, r.unit, r.index,
                            onClose = { back() },
                            onFinish = { lesson, result -> replace(Route.DoneR(r.unit, lesson, result)) },
                        )
                        is Route.DoneR -> DoneScreen(model, r.unit, r.lesson, onBack = { home() }, result = r.result)
                        Route.RecallR -> RecallScreen(model, onClose = { back() })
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
            model.problem?.let { Box(Modifier.align(Alignment.Center).padding(up(12)).pixelPanel().padding(up(9))) { Text(it, style = bodyStyle(15f)) } }
        }
    }
}

/** Sets the art-pixel scale (device px per art px) from the screen width. */
@Composable
fun PixelRoot(content: @Composable BoxScope.() -> Unit) {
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
    Route.RecallR -> "旧课回顾"
    is Route.ReaderR, is Route.ChapterR -> "阅读"
    is Route.BookR -> "书房"
    Route.DictR -> "词典"
}

sealed interface Incoming {
    data class Link(val url: String) : Incoming
    data class File(val uri: android.net.Uri, val name: String) : Incoming
}
