package com.babel.tower

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.data.Lesson
import com.babel.tower.data.UnitInfo
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.BabelApp
import com.babel.tower.ui.CourseScreen
import com.babel.tower.ui.DictScreen
import com.babel.tower.ui.DoneScreen
import com.babel.tower.ui.HomeScreen
import com.babel.tower.ui.LessonScreen
import com.babel.tower.ui.LocalSfx
import com.babel.tower.ui.PixelRoot
import com.babel.tower.ui.ReadScreen
import com.babel.tower.ui.ReaderScreen
import com.babel.tower.ui.WordsScreen
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The same screens at a common phone size (1080×2400, 440 dpi), to catch clipped text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w393dp-h873dp-440dpi")
class PhoneShotTest {
    @get:Rule val rule = createComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val out = (System.getProperty("shots.dir") ?: "build/shots") + "/phone"

    private fun settle(ms: Long = 1500) { repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(15); rule.waitForIdle() } }
    private fun model(): AppModel { val m = AppModel(ctx); m.progress.setLanguage("ja"); runBlocking { m.load() }; return m }
    private fun set(m: AppModel, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalSfx provides m.sfx) { PixelRoot { content() } } }
    }

    @Test fun phone() {
        val m = model()
        val u = m.units("ja").first()
        runBlocking { m.repo.loadUnit(u)!!.lessons.take(2).forEach { l -> m.progress.completeLesson(l.id, com.babel.tower.ui.cardsFor(m, u, l).map { it.copy(due = m.progress.today()) }) } }
        val screenS = androidx.compose.runtime.mutableStateOf(0)
        set(m) {
            when (screenS.value) {
                0 -> HomeScreen(m, {}, { _, _ -> })
                1 -> CourseScreen(m, {}, { _, _ -> })
                2 -> WordsScreen(m, {})
                else -> LessonScreen(m, u, 2, {}, {}, startPage = 3)
            }
        }
        for (i in 0..3) { screenS.value = i; settle(3000); rule.onRoot().captureRoboImage("$out/p$i.png") }
    }
}
