package com.babel.tower

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.data.Progress
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.Incoming
import com.babel.tower.ui.Route
import com.babel.tower.ui.Tab
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real activity: it starts over an old app's data, keeps its place through a rotation, and shuts down cleanly. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w400dp-h866dp-xxhdpi")
class LaunchTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    private fun until(cond: () -> Boolean) {
        val end = System.currentTimeMillis() + 20_000
        while (!cond()) { check(System.currentTimeMillis() < end) { "timed out" }; rule.mainClock.advanceTimeBy(100); Thread.sleep(20) }
    }
    private fun ActivityScenario<MainActivity>.model(): AppModel { var m: AppModel? = null; onActivity { m = ViewModelProvider(it)[AppModel::class.java] }; return m!! }

    @Test fun startsRotatesAndStops() {
        ctx.getSharedPreferences("babel", Context.MODE_PRIVATE).edit().putStringSet("done", setOf("ja.0.1.1")).putString("last_ja", "ja.0.1.1").commit()
        rule.mainClock.autoAdvance = false
        val s = ActivityScenario.launch(MainActivity::class.java)
        val m = s.model()
        until { m.index != null }
        assertTrue("ja.0.1.1" in m.progress.done)
        assertEquals("ja.0.1" to 1, m.next()!!.let { it.first.id to it.second })
        until { runCatching { rule.onNodeWithText("课程").performClick() }.isSuccess }
        until { m.stack.last() == Route.Main(Tab.Course) }
        s.recreate()
        assertSame(m, s.model())
        assertEquals(Route.Main(Tab.Course), m.stack.last())
        m.progress.changeNewPerDay(20)
        s.close()
        assertEquals(20, Progress(ctx).newPerDay)
    }

    @Test fun sharedLinkGoesToReading() {
        rule.mainClock.autoAdvance = false
        val i = Intent(ctx, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "看 https://example.com/a")
        ActivityScenario.launch<MainActivity>(i).use { s ->
            val m = s.model()
            assertNotNull(m)
            until { m.stack.lastOrNull() == Route.Main(Tab.Read) || m.incoming is Incoming.Link }
        }
    }
}
