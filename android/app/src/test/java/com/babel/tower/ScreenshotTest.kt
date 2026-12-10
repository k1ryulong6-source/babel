package com.babel.tower

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.data.Lesson
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.UnitInfo
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.CourseScreen
import com.babel.tower.ui.DictScreen
import com.babel.tower.ui.DoneScreen
import com.babel.tower.ui.HomeScreen
import com.babel.tower.ui.LessonScreen
import com.babel.tower.ui.PixelRoot
import com.babel.tower.ui.ReviewScreen
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders each screen on the JVM and writes PNGs to build/shots (no emulator needed). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = System.getProperty("shots.dir") ?: "build/shots"

    private fun model(lang: String = "ja"): AppModel {
        val m = AppModel(ctx)
        m.progress.setLanguage(lang)
        runBlocking { m.load() }
        return m
    }

    private fun seed(m: AppModel) {
        val today = m.progress.today()
        val u = m.units("ja").first()
        runBlocking {
            val lessons = m.repo.loadUnit(u)!!.lessons
            lessons.take(2).forEach { l ->
                val cards = com.babel.tower.ui.cardsFor(m, u, l).map { it.copy(due = today) }
                m.progress.completeLesson(l.id, cards)
            }
        }
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1500)
        rule.onRoot().captureRoboImage("$out/$name.png")
    }

    private fun unitAndLesson(m: AppModel, unitIdx: Int, lessonIdx: Int): Pair<UnitInfo, Lesson> = runBlocking {
        val u = m.units("ja")[unitIdx]
        u to m.repo.loadUnit(u)!!.lessons[lessonIdx]
    }

    @Test fun home() {
        val m = model(); seed(m)
        rule.setContent { PixelRoot { HomeScreen(m, {}, { _, _ -> }) } }
        shot("01_home_ja")
    }

    @Test fun homeOtherLangs() {
        val m = model("es")
        rule.setContent { PixelRoot { HomeScreen(m, {}, { _, _ -> }) } }
        shot("02_home_es")
        m.progress.setLanguage("en")
        shot("03_home_en")
    }

    @Test fun course() {
        val m = model(); seed(m)
        rule.setContent { PixelRoot { CourseScreen(m, {}, { _, _ -> }) } }
        shot("04_course")
    }

    @Test fun lessonReading() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        rule.setContent { PixelRoot { LessonScreen(m, u, 2, {}, {}, startPage = 3) } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
        shot("05_lesson_reading")
        rule.onNodeWithText("看译文").performClick()
        rule.onNodeWithText("A").performClick()
        shot("06_lesson_answered")
    }

    @Test fun lessonTeach() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        rule.setContent { PixelRoot { LessonScreen(m, u, 2, {}, {}, startPage = 9) } }
        shot("07_lesson_teach")
    }

    @Test fun lessonTranslate() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        rule.setContent { PixelRoot { LessonScreen(m, u, 2, {}, {}, startPage = 19) } }
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("在这里输入").performTextInput("資金が足りないので、会社は海外から撤退した。")
        rule.onNodeWithText("检查").performClick()
        shot("08_lesson_feedback")
    }

    @Test fun review() {
        val m = model(); seed(m)
        rule.setContent { PixelRoot { ReviewScreen(m, {}) } }
        shot("09_review")
        rule.onNodeWithText("看答案").performClick()
        shot("10_review_answer")
    }

    @Test fun dict() {
        val m = model()
        rule.setContent { PixelRoot { DictScreen(m, {}, initial = "警") } }
        rule.waitUntil(20_000) { rule.onAllNodesWithText("正在打开词库…").fetchSemanticsNodes().isEmpty() }
        shot("11_dict")
    }

    @Test fun done() {
        val m = model(); val (u, l) = unitAndLesson(m, 0, 2)
        rule.setContent { PixelRoot { DoneScreen(m, u, l, {}, animate = false) } }
        rule.waitUntil(20_000) { l.id in m.progress.done }
        shot("12_done")
    }
}
