package com.babel.tower

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.data.Lesson
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.BabelApp
import com.babel.tower.ui.DoneScreen
import com.babel.tower.ui.DoneStats
import com.babel.tower.ui.HomeScreen
import com.babel.tower.ui.Job
import com.babel.tower.ui.LessonScreen
import com.babel.tower.ui.LocalSfx
import com.babel.tower.ui.PixelRoot
import com.babel.tower.ui.Today
import com.babel.tower.ui.WordsScreen
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer

/** Records the pages' own animations (gate, answers, words, finished lesson) at 30 fps as build/shots/reel/ui_<name>.mp4; needs ffmpeg. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w390dp-h844dp-xhdpi")
class UiReelTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val dir = File("build/shots/reel").apply { mkdirs() }
    private val all = listOf(0, 1, 2, 3, 4, 5)
    private val day = Today(18, 40, 12, Job(0, 1), Job(6, 18), Job(2, 5), Job(4, 10))

    private fun model(lang: String = "ja"): AppModel = AppModel(ctx).also { m -> m.progress.setLanguage(lang); runBlocking { m.load() } }
    private fun lay(m: AppModel, lang: String, floors: Map<Int, List<Int>>) {
        val us = m.units(lang); floors.forEach { (u, ks) -> ks.forEach { k -> m.progress.completeLesson(m.lessonId(us[u], k), emptyList()) } }
    }
    private fun climbed(lang: String = "ja"): AppModel = model(lang).also { m ->
        lay(m, lang, mapOf(0 to all, 1 to all, 2 to all, 3 to listOf(0, 1, 2)))
        val today = m.progress.today(); val u = m.units("ja").first()
        runBlocking { m.repo.loadUnit(u)!!.lessons.take(3).forEach { l -> m.progress.completeLesson(l.id, com.babel.tower.ui.cardsFor(m, u, l).map { it.copy(due = today) }) } }
        lay(m, lang, mapOf(3 to listOf(2)))
    }
    private fun v3(file: String): Lesson {
        val l = ((Json.parseToJsonElement(javaClass.getResourceAsStream("/v3/$file.json")!!.bufferedReader().readText()) as JsonObject)["lessons"] as JsonArray)[0] as JsonObject
        fun str(k: String) = (l[k] as JsonPrimitive).content
        return Lesson(str("id"), str("title"), l)
    }
    private fun set(m: AppModel, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalSfx provides m.sfx) { PixelRoot { content() } } }
    }
    private fun settle(ms: Long) = repeat((ms / 50).toInt()) { rule.mainClock.advanceTimeBy(50); Thread.sleep(8); rule.waitForIdle() }

    private var at = 0L
    private fun record(name: String, seconds: Double, act: Map<Int, () -> Unit> = emptyMap()) {
        val view = (rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val bm = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val p = ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "bgra", "-s", "${view.width}x${view.height}", "-r", "30", "-i", "-",
            "-c:v", "libx264", "-preset", "veryfast", "-crf", "10", "-pix_fmt", "yuv444p", File(dir, "ui_$name.mp4").path).redirectErrorStream(true).start()
        val buf = ByteBuffer.allocate(bm.byteCount)
        p.outputStream.use { out ->
            for (i in 0 until (seconds * 30).toInt()) {
                act[i]?.invoke()
                at += 100; val step = at / 3 - (at - 100) / 3
                rule.mainClock.advanceTimeBy(step, ignoreFrameDuration = true); rule.waitForIdle()
                rule.runOnIdle { view.draw(Canvas(bm)) }
                buf.rewind(); bm.copyPixelsToBuffer(buf); out.write(buf.array())
            }
        }
        check(p.waitFor() == 0) { p.inputStream.bufferedReader().readText() }
    }

    private fun app(lang: String): AppModel { val m = climbed(lang); rule.mainClock.autoAdvance = false; rule.setContent { BabelApp(m) }; settle(1200); return m }
    @Test fun gateJa() { app("ja"); record("gate_ja", 2.0, mapOf(8 to { rule.onNodeWithText("课程").performClick(); Unit })) }
    @Test fun gateEs() { app("es"); record("gate_es", 2.0, mapOf(8 to { rule.onNodeWithText("单词").performClick(); Unit })) }
    @Test fun gateEn() { app("en"); record("gate_en", 2.0, mapOf(8 to { rule.onNodeWithText("阅读").performClick(); Unit })) }

    private fun lesson(name: String, pick: String, wrong: String? = null) {
        val m = model(); val u = m.units("ja").first()
        set(m) { LessonScreen(m, u, 0, {}, {}, preset = v3("ja-7-1"), startPage = 8) }
        settle(2500)
        val node = rule.onAllNodesWithText(pick, substring = true)[0]; node.performScrollTo(); settle(300)
        record(name, 3.4, mapOf(8 to { node.performClick(); Unit }, 82 to { rule.onNodeWithText("继续").performClick(); Unit }))
    }
    /** Three right in a row: the streak sign. */
    @Test fun combo() {
        val m = model(); val u = m.units("ja").first(); val l0 = v3("ja-7-1")
        val l = (l0.raw["steps"] as JsonArray).let { s -> Lesson(l0.id, l0.title, JsonObject(l0.raw + ("steps" to JsonArray(listOf(s[8], s[9], s[14], s[7]))))) }
        set(m) { LessonScreen(m, u, 0, {}, {}, preset = l, startPage = 0) }
        settle(2500)
        val steps = l.raw["steps"] as JsonArray
        fun pick(i: Int) { val o = steps[i] as JsonObject; val t = ((o["o"] as JsonArray)[(o["a"] as JsonPrimitive).content.toInt()] as JsonPrimitive).content.replace(Regex("<[^>]+>"), ""); rule.onNodeWithText(t).performClick() }
        for (i in 0..1) { pick(i); settle(1800); rule.onNodeWithText("继续").performClick(); settle(900) }
        record("combo", 2.4, mapOf(8 to { pick(2) }))
    }
    @Test fun right() = lesson("right", "午前中に雨が降ったため")
    @Test fun wrong() = lesson("wrong", "午前中に雨に降られて")

    @Test fun words() {
        val m = climbed(); set(m) { WordsScreen(m, {}, day) }
        val end = System.currentTimeMillis() + 20_000
        while (rule.onAllNodesWithText("N5 入门", substring = true).fetchSemanticsNodes().isEmpty()) { check(System.currentTimeMillis() < end); settle(100) }
        settle(1500); rule.onNodeWithText("开工").performClick()
        // the word on the tablet, and the meaning it wants
        fun answer(right: Boolean) {
            val c = m.progress.cards.first { c -> rule.onAllNodesWithText(c.word).fetchSemanticsNodes().isNotEmpty() && rule.onAllNodesWithText(c.meaning.split('；', ';').first().trim()).fetchSemanticsNodes().isNotEmpty() }
            val want = c.meaning.split('；', ';').first().trim()
            if (right) rule.onNodeWithText(want).performClick()
            else rule.onAllNodes(hasClickAction()).let { all -> (2..5).first { k -> all.fetchSemanticsNodes()[k].config.toString().contains(want).not() }.let { k -> all[k].performClick() } }
        }
        record("words", 7.0, mapOf(
            40 to { answer(true) }, 105 to { rule.onNodeWithText("继续", substring = true).performClick(); Unit },
            140 to { answer(false) },
        ))
    }
    @Test fun done() {
        val m = climbed(); val u = m.units("ja")[3]; val l = runBlocking { m.repo.loadUnit(u)!!.lessons[3] }
        set(m) { DoneScreen(m, u, l, {}, stats = DoneStats(34, 15, 17)) }; settle(400); record("done", 7.0)
    }
    @Test fun today() { val m = climbed(); set(m) { HomeScreen(m, {}, { _, _ -> }, today = day) }; settle(1500); record("today", 2.6, mapOf(8 to { rule.onNodeWithText("今日", substring = true).performClick(); Unit })) }
}
