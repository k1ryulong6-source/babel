package com.babel.tower

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import com.babel.core.CourseJson
import com.babel.core.LessonDoc
import com.babel.core.Step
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

/** Renders each screen on the JVM and writes PNGs (and animation frames) to build/shots. No emulator needed. */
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

    /** Lays the first [n] lessons of the first ja unit; their words are due today. */
    private fun seed(m: AppModel, n: Int = 3) {
        val today = m.progress.today()
        val u = m.units("ja").first()
        runBlocking {
            m.repo.loadUnit(u).lessons.take(n).forEach { l ->
                m.progress.completeLesson(l.id, m.cardsFor(m.repo.lesson(l.id)!!).map { it.copy(memory = it.memory.copy(due = today)) })
            }
        }
    }

    /** mark lessons done without cards: floors = map of unit index -> lesson indices */
    private fun lay(m: AppModel, lang: String, floors: Map<Int, List<Int>>) {
        val us = m.units(lang)
        floors.forEach { (u, ks) -> ks.forEach { k -> m.progress.completeLesson(m.lessonId(us[u], k), emptyList()) } }
    }
    private val all6 = listOf(0, 1, 2, 3, 4, 5)

    private fun set(m: AppModel, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { CompositionLocalProvider(LocalSfx provides m.sfx) { PixelRoot { content() } } }
    }

    private fun until(timeoutMs: Long, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (!cond()) {
            check(System.currentTimeMillis() < end) { "timed out" }
            rule.mainClock.advanceTimeBy(100); Thread.sleep(20); rule.waitForIdle()
        }
    }

    private fun settle(ms: Long = 600) {
        repeat((ms / 100).toInt()) { rule.mainClock.advanceTimeBy(100); Thread.sleep(15); rule.waitForIdle() }
    }

    private fun shot(name: String) {
        settle()
        rule.onRoot().captureRoboImage("$out/$name.png")
    }

    private fun frames(name: String, n: Int, stepMs: Long) {
        for (i in 0 until n) {
            rule.mainClock.advanceTimeBy(stepMs)
            rule.waitForIdle()
            rule.onRoot().captureRoboImage("$out/frames/$name/%03d.png".format(i))
        }
    }

    private fun unitAndLesson(m: AppModel, unitIdx: Int, lessonIdx: Int): Pair<UnitInfo, LessonDoc> = runBlocking {
        val u = m.units("ja")[unitIdx]
        u to m.repo.lesson(m.lessonId(u, lessonIdx))!!
    }

    @Test fun home() {
        val m = model(); seed(m)
        set(m) { HomeScreen(m, {}, { _, _ -> }) }
        shot("01_home")
        frames("home", 30, 100)
    }

    @Test fun homeMenu() {
        val m = model(); seed(m)
        set(m) { HomeScreen(m, {}, { _, _ -> }, menuOpen = true) }
        shot("02_home_menu")
    }

    @Test fun homeOtherLangs() {
        val m = model("es")
        lay(m, "es", (0 until 3).associateWith { all6 } + (3 to listOf(0, 1)))
        lay(m, "en", (0 until 5).associateWith { all6 } + (5 to listOf(0, 1, 2, 3)))
        set(m) { HomeScreen(m, {}, { _, _ -> }) }
        shot("03_home_es")
        frames("home_es", 20, 100)
        m.progress.setLanguage("en")
        settle(1500)
        shot("04_home_en")
        frames("home_en", 20, 100)
    }

    @Test fun towerTall() {
        val m = model()
        lay(m, "ja", (0 until 9).associateWith { all6 } + (9 to listOf(0, 1)))
        set(m) { HomeScreen(m, {}, { _, _ -> }) }
        settle(1500)
        shot("20_tower_tall")
        // tap the foreman on the plank: he jumps and says something
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(172f * width / 195f, 146f * width / 195f)) }
        frames("tap", 16, 100)
    }

    @Test fun towerGap() {
        val m = model()
        lay(m, "ja", mapOf(0 to listOf(0, 1), 1 to listOf(2), 2 to listOf(0, 5)))
        set(m) { HomeScreen(m, {}, { _, _ -> }) }
        settle(1500)
        shot("21_tower_gap")
    }

    @Test fun doneCap() {
        val m = model()
        lay(m, "ja", mapOf(0 to listOf(0, 1, 2, 3, 4)))
        val (u, l) = unitAndLesson(m, 0, 5)
        set(m) { DoneScreen(m, u, l, {}) }
        frames("build_cap", 60, 100)
        settle(1500)
        shot("22_done_cap")
    }

    @Test fun course() {
        val m = model(); seed(m)
        set(m) { CourseScreen(m, {}, { _, _ -> }) }
        shot("05_course")
        rule.onNodeWithText(m.units("ja")[0].title, substring = true).performClick()
        settle(1200)
        shot("05b_course_floor")
    }

    @Test fun lessonReading() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        set(m) { LessonScreen(m, u, 2, {}, { _, _ -> }, startPage = 3) }
        until(10_000) { rule.onAllNodesWithText("看译文").fetchSemanticsNodes().isNotEmpty() }
        shot("06_lesson_reading")
        rule.onNodeWithText("看译文").performClick()
        rule.onNodeWithText("A").performClick()
        frames("lesson_cheer", 24, 100)
        shot("07_lesson_answered")
    }

    @Test fun lessonTeach() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        set(m) { LessonScreen(m, u, 2, {}, { _, _ -> }, startPage = 4) }
        until(10_000) { rule.onAllNodesWithText("5 / ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        settle(1500)
        shot("08_lesson_teach")
    }

    /** A v3 lecture laid out the way docs/LESSON_V3.md §2.1 describes it (a placeholder written for the mock-up). */
    private val SAMPLE = """{"t":"lecture","sec":"teach","title":"〜は〜です","board":"A は B です\nA 是 B",
      "beats":[
        {"say":"先想一个问题：中文说「我是学生」，日语为什么要在「私」后面加一个小小的「は」？这个「は」就是今天的主角。它告诉对方：<b>我接下来要说的是关于谁的事</b>。","ex":[["私は　学生です。","我是学生。","は 把「我」拎出来当话题"]]},
        {"say":"形式很简单：<b>话题 ＋ は ＋ 名词 ＋ です</b>。です放在句尾，让整句话变得礼貌。否定和过去也只换です这一块：","table":[["","肯定","否定"],["现在","学生です","学生ではありません"],["过去","学生でした","学生ではありませんでした"]],"note":"口语里「ではありません」常说成「じゃないです」，意思一样，更随意。"},
        {"say":"注意这个は虽然写作「は」，读音却是 wa。这是历史留下来的写法，只有当助词用的时候才这么读。","ex":[["こちらは　田中さんです。","这位是田中先生。","说别人要加さん"],["わたしは　リンです。","我是林。","说自己不加さん"]],"pause":{"t":"c","q":"“这位是山田老师”应该怎么说？","o":["こちらは山田先生です。","こちらわ山田先生です。","こちらは山田先生さんです。"],"a":0,"why":["对！は读 wa 但写は；先生本身就是尊称。","读音是 wa，但写的时候还是は。","「先生」已经是尊称，不用再加さん。"]}},
        {"say":"最后看几个中国同学最常犯的错误：","bad":[["私わ学生です","私は学生です","助词は读 wa，但写法永远是は。"],["私はリンさんです","私はリンです","さん是对别人的尊称，用在自己身上就像自己叫自己“林先生”。"]]}
      ],
      "check":[{"t":"c","q":"自我介绍时，哪句最自然？","o":["私はリンです。","私はリンさんです。","リンは私です。"],"a":0,"why":["对，话题是“我”，说自己不加さん。","说自己不加さん。","这样说意思变成“林就是我”，像在回答“谁是林？”"]}]}"""

    /** A real lesson of the course, as it ships. */
    private fun v3(m: AppModel, id: String): LessonDoc = runBlocking { m.repo.lesson(id)!! }

    private fun v3Page(id: String, page: Int, name: String, lang: String = "ja", then: () -> Unit = {}) {
        val m = model(); m.progress.setLanguage(lang)
        val u = m.units(lang).first()
        set(m) { LessonScreen(m, u, 0, {}, { _, _ -> }, preset = v3(m, id), startPage = page) }
        settle(2500); then(); shot(name)
    }

    @Test fun v3Input() = v3Page("ja.7.1.1", 2, "40_v3_input")
    @Test fun v3Lecture() = v3Page("ja.7.1.1", 4, "41_v3_lecture_2") {
        shot("41_v3_lecture_0")
        repeat(3) {
            val ask = rule.onAllNodesWithText("去答题", substring = true).fetchSemanticsNodes().isNotEmpty()
            if (!ask) { rule.onNodeWithText("接着讲", substring = true).performClick(); settle(1500) }
        }
        shot("41_v3_lecture_1")
        // the button brings the question into view, and answering it lets the lecture go on
        rule.onNodeWithText("去答题", substring = true).performClick(); settle(1500)
        rule.onNodeWithText("泣かれ").assertIsDisplayed().performClick(); settle(1500)
        rule.onNodeWithText("接着讲", substring = true).assertIsDisplayed()
    }
    @Test fun v3Right() = v3Page("ja.7.1.1", 8, "42_v3_right") { shot("42_v3_choice"); rule.onAllNodesWithText("午前中に雨が降ったため", substring = true)[0].performScrollTo().performClick(); settle(1500) }
    @Test fun v3Wrong() = v3Page("ja.7.1.1", 8, "43_v3_wrong") { rule.onAllNodesWithText("午前中に雨に降られて", substring = true)[0].performScrollTo().performClick(); settle(1500) }
    @Test fun v3Fill() = v3Page("ja.7.1.1", 7, "44_v3_fill")
    @Test fun v3Write() = v3Page("ja.7.1.1", 12, "45_v3_write")
    @Test fun v3Es() = v3Page("es.6.1.1", 4, "46_v3_es_lecture", "es")
    @Test fun v3En() = v3Page("en.0.2.1", 4, "47_v3_en", "en")
    @Test fun v3Menu() = v3Page("ja.7.1.1", 4, "48_v3_menu") { rule.onNodeWithContentDescription("菜单").performClick(); settle(2500) }

    // ---------- the 2026-12-22 redesign (r_*): a learner some way up the tower ----------
    private val day = com.babel.tower.ui.Today(18, 40, 12, com.babel.tower.ui.Job(0, 1), com.babel.tower.ui.Job(6, 18), com.babel.tower.ui.Job(2, 5), com.babel.tower.ui.Job(4, 10))
    private fun climbed(lang: String = "ja"): AppModel {
        val m = model(lang)
        lay(m, lang, mapOf(0 to all6, 1 to all6, 2 to all6, 3 to listOf(0, 1, 2)))
        seed(m)
        lay(m, lang, mapOf(3 to listOf(2)))
        return m
    }

    @Test fun rHome() { val m = climbed(); set(m) { HomeScreen(m, {}, { _, _ -> }, today = day) }; settle(1500); shot("r_home") }
    @Test fun rHomeEs() { val m = climbed("es"); set(m) { HomeScreen(m, {}, { _, _ -> }, today = day) }; settle(1500); shot("r_home_es") }
    @Test fun rToday() { val m = climbed(); set(m) { HomeScreen(m, {}, { _, _ -> }, today = day, todayOpen = true) }; settle(2500); shot("r_today") }
    @Test fun rCourse() {
        val m = climbed()
        // the last storeys of the first semester are not written yet
        val ix = m.index!!; val ja = ix.langs.getValue("ja")
        val st = ja.stages.mapIndexed { i, sg -> if (i == 0) sg.copy(units = sg.units.mapIndexed { k, u -> if (k >= 6) u.copy(ready = false) else u }) else sg }
        m.index = ix.copy(langs = ix.langs + ("ja" to ja.copy(stages = st)))
        set(m) { CourseScreen(m, {}, { _, _ -> }) }; settle(1500); shot("r_course")
        rule.onNodeWithText("日语之塔", substring = true).performClick(); settle(2500); shot("r_course_plan")
    }
    @Test fun rWords() {
        val m = climbed(); set(m) { WordsScreen(m, {}, day = day) }
        until(20_000) { rule.onAllNodesWithText("N5 入门", substring = true).fetchSemanticsNodes().isNotEmpty() }
        settle(1500); shot("r_words")
        rule.onNodeWithText("开工").performClick(); settle(1500); shot("r_words_quiz")
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction())[2].performClick(); settle(800); shot("r_words_answered")
    }
    @Test fun rDone() {
        val m = climbed(); val (u, l) = unitAndLesson(m, 3, 3)
        set(m) { DoneScreen(m, u, l, {}, result = com.babel.core.LessonResult(15, 17, 34 * 60, emptyMap(), emptyList())) }
        frames("r_done", 70, 100); settle(1500); shot("r_done")
    }

    /** A lesson whose first page is the sample lecture, followed by an ordinary question. */
    private fun lectureLesson(): LessonDoc {
        val raw = """{"id":"ja.1.1.1","title":"はじめまして","steps":[$SAMPLE,{"t":"c","sec":"practice","q":"「我是学生」","o":["私は学生です。","私が学生です。"],"a":0}]}"""
        return CourseJson.lesson(raw)
    }

    @Test fun lecture() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 0)
        set(m) { LessonScreen(m, u, 0, {}, { _, _ -> }, preset = lectureLesson()) }
        settle(2000)
        shot("30_lecture_1")
        rule.onNodeWithText("接着讲", substring = true).performClick(); settle(1500)
        shot("31_lecture_table")
        rule.onNodeWithText("接着讲", substring = true).performClick(); settle(1500)
        rule.onNodeWithText("こちらは山田先生です。").performScrollTo().performClick(); settle(1500)
        shot("32_lecture_pause")
        rule.onNodeWithText("接着讲", substring = true).performClick(); settle(800)
        rule.onNodeWithText("讲完了 · 考考我").performClick(); settle(1200)
        rule.onNodeWithText("私はリンです。").performScrollTo().performClick(); settle(1500)
        shot("33_lecture_check")
    }

    @Test fun lectureNotes() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 0)
        set(m) { LessonScreen(m, u, 0, {}, { _, _ -> }, preset = lectureLesson(), startPage = 1) }
        settle(1500)
        rule.onNodeWithContentDescription("菜单").performClick(); settle(2000)
        rule.onNodeWithText("翻讲义").performClick(); settle(2000)
        shot("34_lecture_notes")
    }

    /** A listening (dict) question with a Latin American voice, and a Japanese one: both render and play on open. */
    @Test fun dictListening() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 0)
        val raw = """{"id":"ja.1.1.1","title":"听写","steps":[{"t":"dict","sec":"practice","say":"¿Dónde está la estación?","a":"¿Dónde está la estación?","voice":"es-MX","zh":"车站在哪里？"},
            {"t":"dict","sec":"practice","a":"わたしは学生です。","zh":"我是学生。"}]}"""
        val l = CourseJson.lesson(raw)
        set(m) { LessonScreen(m, u, 0, {}, { _, _ -> }, preset = l) }
        settle(1500)
        rule.onNodeWithText("听写：听句子，把它写下来").assertExists()
        rule.onNodeWithText("提示：车站在哪里？").assertExists()
        shot("35_dict_es_mx")
    }

    /** Leaving a lesson and coming back goes on at the same beat of the lecture. */
    @Test fun lessonResumes() {
        val m = model(); val (u, l) = unitAndLesson(m, 0, 2)
        m.begin(l).apply { jump(4); next() }
        set(m) { LessonScreen(m, u, 2, {}, { _, _ -> }) }
        until(10_000) { rule.onAllNodesWithText("5 / ", substring = true).fetchSemanticsNodes().isNotEmpty() }
        org.junit.Assert.assertEquals(2, m.session!!.shown(l.steps[4] as Step.Lecture))
        shot("08b_lesson_resumed")
    }

    /** Next-day questions of a finished lesson. */
    @Test fun recall() {
        val m = model(); val (_, l) = unitAndLesson(m, 0, 0)
        m.progress.completeLesson(l.id, emptyList(), m.begin(l).result())
        m.progress.flush()
        com.babel.tower.data.UserDb(ctx).writableDatabase.execSQL("UPDATE recall SET due = due - 7")
        val m2 = model()
        set(m2) { com.babel.tower.ui.RecallScreen(m2) {} }
        until(10_000) { rule.onAllNodesWithText("旧课回顾", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("36_recall")
    }

    @Test fun lessonTranslate() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        set(m) { LessonScreen(m, u, 2, {}, { _, _ -> }, startPage = 10) }
        until(10_000) { rule.onAllNodesWithText("在这里输入").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("在这里输入").performTextInput("なにですか")
        rule.onNodeWithText("检查").performClick()
        shot("09_lesson_feedback")
        rule.onNodeWithContentDescription("菜单").performClick(); settle(2000)
        rule.onNodeWithText("跳过这一课").performClick()
        shot("10_skip")
    }

    @Test fun review() {
        val m = model(); seed(m)
        set(m) { WordsScreen(m, {}) }
        until(20_000) { rule.onAllNodesWithText("N5 入门", substring = true).fetchSemanticsNodes().isNotEmpty() }
        settle(1500)
        shot("11_words")
        rule.onNodeWithText("开工").performClick()
        settle(1500)
        shot("12_repair_quiz")
        rule.onNodeWithText("它是什么意思？").assertExists()
        rule.onAllNodes(androidx.compose.ui.test.hasClickAction())[2].performClick()
        settle(600)
        shot("12a_repair_answered")
    }

    @Test fun wordsLearn() {
        val m = model()
        set(m) { WordsScreen(m, {}) }
        until(20_000) { rule.onAllNodesWithText("N5 入门", substring = true).fetchSemanticsNodes().isNotEmpty() }
        settle(1500)
        rule.onNodeWithText("开工").performClick()
        settle(1500)
        shot("12b_words_study")
        repeat(9) { rule.onNodeWithText("记住了").performClick(); settle(200) }
        rule.onNodeWithText("送进窑里烧").performClick()
        settle(800)
        shot("12c_words_quiz")
    }

    @Test fun doneRepair() {
        val m = model(); seed(m, 3); val (u, l) = unitAndLesson(m, 0, 1)
        set(m) { DoneScreen(m, u, l, {}) }
        frames("repair", 40, 100)
        settle(1500)
        shot("24_done_repair")
    }

    @Test fun jumpAhead() {
        val m = model()
        lay(m, "ja", mapOf(20 to listOf(0, 1, 2)))
        set(m) { HomeScreen(m, {}, { _, _ -> }) }
        settle(1500)
        shot("25_jump_ahead")
    }

    @Test fun reading() {
        val m = model()
        set(m) { ReadScreen(m, {}, {}, {}, { _, _ -> }, {}) }
        until(10_000) { m.articles.of("ja").isNotEmpty() }
        shot("13_read")
    }

    private fun shelve(m: AppModel): com.babel.tower.data.Book {
        val ch = (1..12).map { com.babel.tower.data.Section("第${it}章 " + listOf("吾輩は猫である", "書生", "教師の家", "迷亭", "寒月君", "鼻子").let { t -> t[it % t.size] }, "吾輩は猫である。名前はまだ無い。\n\nどこで生れたかとんと見当がつかぬ。何でも薄暗いじめじめした所でニャーニャー泣いていた事だけは記憶している。吾輩はここで始めて人間というものを見た。しかもあとで聞くとそれは書生という人間中で一番獰悪な種族であったそうだ。\n\nこの書生というのは時々我々を捕えて煮て食うという話である。しかしその当時は何という考もなかったから別段恐しいとも思わなかった。ただ彼の掌に載せられてスーと持ち上げられた時何だかフワフワした感じがあったばかりである。") }
        val b = m.books.add("ja", com.babel.tower.data.Parsed("吾輩は猫である", ch), "book")
        m.books.mark(b.id, 0); m.books.mark(b.id, 1); m.books.mark(b.id, 2)
        m.books.add("ja", com.babel.tower.data.Parsed("駅前に新しい図書館がオープン", listOf(com.babel.tower.data.Section("駅前に新しい図書館がオープン", "市は駅前に新しい図書館を開きました。")), "https://www3.nhk.or.jp/news/easy/k10014.html"), "web")
        return m.books.get(b.id)!!
    }

    @Test fun shelf() {
        val m = model()
        m.articles.add("ja", "社内通知", "本社は、事業拡大に伴い、五月七日をもって新宿の新オフィスへ移転いたします。")
        shelve(m)
        set(m) { ReadScreen(m, {}, {}, {}, { _, _ -> }, {}) }
        settle()
        shot("13b_shelf")
        rule.onNodeWithText("＋添书").performClick(); settle(1200)
        shot("13c_add")
        rule.onNodeWithText("网页链接").performClick(); settle(1200)
        shot("13d_link")
    }

    @Test fun bookToc() {
        val m = model()
        val b = shelve(m)
        set(m) { com.babel.tower.ui.BookScreen(m, b.id, {}, {}) }
        settle(1200)
        shot("13e_toc")
    }

    @Test fun chapter() {
        val m = model()
        val b = shelve(m)
        set(m) { com.babel.tower.ui.ChapterScreen(m, b.id, 2, {}, {}) }
        until(30_000) { rule.onAllNodesWithText("开词库…").fetchSemanticsNodes().isEmpty() }
        settle()
        rule.onNodeWithText("下一章").performScrollTo(); settle()
        shot("13f_chapter")
    }

    /** Centre of character [i] of the text node containing [text], in node coordinates. */
    private fun charPos(text: String, i: Int): androidx.compose.ui.geometry.Offset {
        val node = rule.onNodeWithText(text, substring = true).fetchSemanticsNode()
        val out = ArrayList<androidx.compose.ui.text.TextLayoutResult>()
        node.config[androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult].action!!.invoke(out)
        return out[0].getBoundingBox(i).center
    }

    private fun openReader(m: AppModel, lang: String, title: String, text: String, pairs: List<Pair<String, String>> = emptyList()): String {
        m.progress.setLanguage(lang)
        val a = m.articles.add(lang, title, text, pairs)
        set(m) { ReaderScreen(m, a.id, {}) }
        until(30_000) { rule.onAllNodesWithText("开词库…").fetchSemanticsNodes().isEmpty() }
        settle()
        return a.text
    }

    private fun tapAt(text: String, i: Int) {
        val p = charPos(text, i)
        rule.onNodeWithText(text, substring = true).performTouchInput { click(p) }
        settle(1500)
    }

    private fun longDrag(text: String, from: Int, to: Int) {
        val a = charPos(text, from); val b = charPos(text, to)
        val n = rule.onNodeWithText(text, substring = true)
        n.performTouchInput { down(a) }
        rule.mainClock.advanceTimeBy(700); rule.waitForIdle()
        n.performTouchInput { moveTo(b) }
        rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
        n.performTouchInput { up() }
        settle(1500)
    }

    @Test fun reader() {
        val m = model()
        val t = openReader(m, "ja", "社内通知", "本社は、事業拡大に伴い、五月七日をもって新宿の新オフィスへ移転いたします。移転にあたり、旧オフィスは使用できなくなります。期間中はご不便をおかけしますが、ご了承ください。")
        tapAt(t, t.indexOf("できなく") + 1)
        shot("14_reader_word")
    }

    @Test fun readerJaLong() {
        val m = model()
        val (title, x, pairs) = runBlocking { com.babel.tower.ui.sampleArticle(m, "ja")!! }
        val t = openReader(m, "ja", title, x, pairs)
        val s = pairs[1].first
        val i = t.indexOf(s)
        longDrag(t, i + 1, i + s.length - 2)
        shot("14b_reader_ja_sentence")
    }

    @Test fun readerEn() {
        val m = model("en")
        val t = openReader(m, "en", "Office notice", "We are looking forward to meeting you. According to the manager, the team carried out the survey last week, and the results were better than we expected. Please take a seat and fill in the form.")
        tapAt(t, t.indexOf("carried") + 2)
        shot("14c_reader_en_word")
        rule.onNodeWithContentDescription("关闭").performClick(); settle(800)
        longDrag(t, t.indexOf("looking") + 2, t.indexOf("looking") + 2)
        shot("14d_reader_en_phrase")
        rule.onNodeWithContentDescription("关闭").performClick(); settle(800)
        longDrag(t, t.indexOf("the results"), t.indexOf("expected") + 3)
        shot("14e_reader_en_clause")
    }

    @Test fun readerEs() {
        val m = model("es")
        val t = openReader(m, "es", "Carta", "Ayer fuimos al mercado y compramos unas naranjas muy dulces. Mi hermana se levantó temprano porque tenía que trabajar. Por favor, dímelo cuanto antes.")
        tapAt(t, t.indexOf("levantó") + 2)
        shot("14f_reader_es_word")
    }

    @Test fun dict() {
        val m = model()
        set(m) { DictScreen(m, {}, initial = "警") }
        until(20_000) { rule.onAllNodesWithText("正在打开词库…").fetchSemanticsNodes().isEmpty() }
        shot("15_dict")
    }

    @Test fun done() {
        val m = model(); seed(m, 2); val (u, l) = unitAndLesson(m, 0, 2)
        set(m) { DoneScreen(m, u, l, {}) }
        frames("build", 45, 100)
        settle(1500)
        shot("16_done")
    }

    @Test fun sheetMenu() {
        val m = model(); seed(m)
        set(m) { HomeScreen(m, {}, { _, _ -> }, menuOpen = true) }
        frames("sheet_menu", 28, 40)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, 60f)) }
        frames("sheet_menu_close", 12, 40)
    }

    @Test fun gateTab() {
        val m = model(); seed(m)
        rule.mainClock.autoAdvance = false
        rule.setContent { BabelApp(m) }
        settle()
        rule.onNodeWithText("课程").performClick()
        frames("gate_tab", 25, 40)
    }

    @Test fun gateLesson() {
        val m = model(); seed(m)
        rule.mainClock.autoAdvance = false
        rule.setContent { BabelApp(m) }
        settle()
        rule.onNodeWithText("砌砖").performClick()
        frames("gate_lesson", 25, 40)
    }

    @Test fun sheetSkip() {
        val m = model(); val (u, _) = unitAndLesson(m, 0, 2)
        set(m) { LessonScreen(m, u, 2, {}, { _, _ -> }, startPage = 3) }
        until(10_000) { rule.onAllNodesWithContentDescription("菜单").fetchSemanticsNodes().isNotEmpty() }
        settle()
        rule.onNodeWithContentDescription("菜单").performClick(); settle(2000)
        rule.onNodeWithText("跳过这一课").performClick()
        frames("sheet_skip", 28, 40)
    }

    @Test fun gateLang() {
        val m = model(); seed(m)
        lay(m, "es", mapOf(0 to all6, 1 to listOf(0, 1)))
        rule.mainClock.autoAdvance = false
        rule.setContent { BabelApp(m) }
        settle()
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(18f * width / 195f, 20f * width / 195f)) }
        settle(800)
        rule.onNodeWithText(com.babel.tower.data.Langs.short("es")).performClick()
        frames("trip_lang", 70, 50)
        settle(1500)
        shot("23_after_trip")
    }
}
