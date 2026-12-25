package com.babel.tower

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.babel.core.Answer
import com.babel.core.Ask
import com.babel.core.Cta
import com.babel.core.QType
import com.babel.core.Rating
import com.babel.tower.data.ContentDb
import com.babel.tower.data.CourseRepository
import com.babel.tower.data.Dictionary
import com.babel.tower.data.LessonSession
import com.babel.tower.data.Progress
import com.babel.tower.data.UserDb
import com.babel.tower.data.WordSession
import com.babel.tower.ui.AppModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/** The data layer against the real content.db: nothing learned is lost, neither in use nor coming from an older app. */
@RunWith(RobolectricTestRunner::class)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
@Config(sdk = [34])
class DataTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val prefs = ctx.getSharedPreferences("babel", Context.MODE_PRIVATE)
    private fun card(w: String, l: String, from: String, lv: Int, due: Long) =
        """{"w":"$w","l":"$l","s":"$from","r":"r","m":"意思","x":"ex","xz":"例","lv":$lv,"due":$due,"ad":0}"""

    private fun oldApp(today: Long) = prefs.edit()
        .putString("lang", "es").putInt("new_per_day", 15).putString("book_ja", "n4").putString("last_ja", "ja.5.1.2").putString("last_es", "es.1.4.3")
        .putStringSet("done", setOf("ja.5.1.1", "ja.5.1.2", "es.1.4.1", "es.1.4.3", "en.2.1.1")).putStringSet("skipped", setOf("ja.5.2.1"))
        .putString("cards", "[" + listOf(card("水", "ja", "ja.5.1.1", 3, today + 4), card("casa", "es", "es.1.4.1", 0, today), card("run", "en", "book:b1", 4, today - 1)).joinToString(",") + "]")
        .commit()

    @Test fun oldProgressIsTakenOver() = runBlocking {
        val today = Progress.dayOf(java.time.LocalDateTime.now())
        oldApp(today)
        val m = AppModel(ctx); m.load()
        val p = m.progress
        fun check(p: Progress) {
            assertEquals("es", p.lang); assertEquals(15, p.newPerDay); assertEquals("n4", p.book("ja"))
            assertTrue(p.done.containsAll(listOf("ja.5.1.1", "ja.5.1.2")))
            // es.1.4 is now es.0.5 + es.0.8 + es.1.2: lesson 1 of 6 → the first three of eighteen, lesson 3 → the seventh to ninth
            assertEquals(setOf("es.0.5.1", "es.0.5.2", "es.0.5.3", "es.0.8.1", "es.0.8.2", "es.0.8.3"), p.done.filter { it.startsWith("es") }.toSet())
            assertTrue(p.done.none { it.startsWith("en") })       // the TOEIC part has no counterpart
            assertEquals(setOf("ja.5.2.1"), p.skipped)
            assertEquals(mapOf("ja" to "ja.5.1.2", "es" to "es.0.8.3"), p.last)
            assertEquals(3, p.cards.size)
            val water = p.cards.first { it.word == "水" }
            assertEquals(today + 4, water.due); assertEquals(15.0, water.memory.stability, 0.0)
            assertEquals("es.0.5.1", p.cards.first { it.word == "casa" }.lessonId)
            assertEquals(setOf("es.0.5.1"), p.crackedLessons("es")); assertEquals(listOf("run"), p.dueCards("en").map { it.word })
        }
        check(p)
        p.flush()
        val again = AppModel(ctx); again.load()       // nothing is imported twice
        check(again.progress)
        assertTrue(prefs.contains("cards"))           // and the old file is still there
    }

    @Test fun everythingSurvivesARestart() = runBlocking {
        val m = AppModel(ctx); m.load()
        val p = m.progress
        val doc = m.repo.lesson("ja.0.2.1")!!
        val s = m.begin(doc)
        assertEquals(Cta.AnswerFirst, s.cta)
        val q = s.open.values.first(); val key = s.open.keys.first()
        if (q.type == QType.Choice) s.choose(key, (q.right + 1) % q.options.size) else { s.type(key, Answer(text = "？")); s.hand(key) }
        assertEquals(false, s.given(key)!!.verdict.ok)
        s.next(); s.addTime(65)
        p.addTime("ja", 65)
        p.flush()

        val p2 = Progress(ctx)
        val s2 = LessonSession(doc, p2)
        assertEquals(s.state, s2.state)
        assertTrue(p2.started.getValue("ja.0.2.1") > 0f)
        assertEquals(1, p2.minutesToday); assertEquals(1, p2.streak)

        p2.completeLesson(doc.id, m.cardsFor(doc), s2.result())
        assertEquals(doc.words.size, p2.cards.size)
        val w = p2.cards.first()
        assertEquals(p2.today() + 1, w.due)
        p2.grade(w, Rating.Good, Ask.Meaning, 1200)
        p2.flush()
        val p3 = Progress(ctx)
        assertEquals(p2.cards.toSet(), p3.cards.toSet()); assertEquals(p2.done, p3.done); assertEquals(p2.days, p3.days); assertEquals(p2.recalls.toSet(), p3.recalls.toSet())
        assertNull(p3.savedLesson(doc.id)); assertTrue(p3.started.isEmpty())
        assertEquals(setOf("d1", "w1"), p3.recalls.map { it.round }.toSet())
        assertEquals(1, p3.day("ja").reviews); assertEquals(1, p3.day("ja").lessons)
    }

    @Test fun lessonQuestionsComeBack() = runBlocking {
        val m = AppModel(ctx); m.load(); val p = m.progress
        assertNull(m.recall("ja"))
        val doc = m.repo.lesson("ja.0.2.1")!!
        p.completeLesson(doc.id, emptyList(), m.begin(doc).result())
        assertNull(m.recall("ja"))                    // not before tomorrow
        p.flush(); UserDb(ctx).writableDatabase.execSQL("UPDATE recall SET due=due-1")
        val m2 = AppModel(ctx); m2.load()
        val r = m2.recall("ja")!!
        assertEquals(m2.repo.review(doc.id, "d1").size, r.session.pages.size)
        // everything wrong: they come once more in three days, and then not again
        while (true) {
            val (k, q) = r.session.open.entries.first()
            if (r.session.given(k) == null) when (q.type) {
                QType.Choice -> r.session.choose(k, (q.right + 1) % q.options.size)
                QType.Order -> { r.session.type(k, Answer(order = q.pieces.indices.reversed().toList())); r.session.hand(k) }
                else -> { r.session.type(k, Answer(text = "×", blanks = List(q.blanks) { "×" })); r.session.hand(k); r.session.judge(k, false) }
            }
            if (!r.session.next()) break
        }
        r.finish()
        val back = m2.progress.recalls.first { it.round == "d1" }
        assertEquals(p.today() + 3, back.due); assertEquals(1, back.tries); assertEquals(1, m2.progress.day("ja").recalls)
        m2.progress.recalled(back, 0.0)
        assertEquals(listOf("w1"), m2.progress.recalls.map { it.round })
    }

    @Test fun wordRun() = runBlocking {
        val c = ContentDb(ctx); val dict = Dictionary(c); val p = Progress(ctx)
        p.addCards(listOf(p.newCard("en", "say", "book:b1", "", "说").let { it.copy(memory = it.memory.copy(due = p.today())) }))
        val s = WordSession.plan(p, dict, "en", "b1", 3)!!
        assertEquals(1 to 3, s.repairs.size to s.news.size)
        assertEquals(4, s.quiz!!.options.size)
        s.choose((s.quiz!!.right + 1) % 4)            // forgotten
        assertEquals(1, p.cards.first().memory.lapses)
        s.next(); assertEquals("say", s.item!!.word); s.choose(s.quiz!!.right)
        assertEquals(1, p.cards.first().memory.lapses); assertEquals(0, s.repaired)
        s.next(); assertEquals(WordSession.Phase.Learn, s.phase)
        s.known(); assertEquals(2, p.cards.size)       // saved at once
        s.next(); s.next(); assertEquals(WordSession.Phase.Test, s.phase)
        repeat(2) { s.choose(s.quiz!!.right); s.next() }
        assertEquals(WordSession.Phase.Over, s.phase); assertEquals(4, p.cards.size)
        assertEquals(3, p.learnedToday("en") - 1)
        assertEquals(null, WordSession.plan(p, dict, "en", "b1", 0))
    }

    @Test fun writtenWords() = runBlocking {
        val p = Progress(ctx); val today = p.today()
        fun firm(w: String, r: String, zh: String) = p.newCard("ja", w, "", r, zh).let { it.copy(memory = it.memory.copy(stability = 80.0, last = today - 80, due = today)) }
        p.addCards(listOf(firm("食べる", "たべる", "吃"), firm("飲む", "のむ", "喝"), firm("見る", "みる", "看")))
        val s = WordSession.plan(p, Dictionary(ContentDb(ctx)), "ja", "n5", 0, allowed = Ask.entries.toSet())!!
        repeat(3) { i ->
            assertEquals(Ask.Spell, s.quiz!!.ask)
            val w = s.item!!
            assertEquals(w.reading.take(1) + "○".repeat(w.reading.length - 1), s.clue)
            if (i == 0) { assertFalse(s.spell("  ")); assertNull(s.verdict); s.giveUp() } else assertTrue(s.spell(if (i == 1) w.word else w.reading))
            assertEquals(if (i == 0) 1 else 0, p.cards.first { it.word == w.word }.memory.lapses)
            s.next()
        }
        assertTrue(s.spell(s.item!!.word)); s.next()          // the one given up is asked once more
        assertEquals(WordSession.Phase.Over, s.phase); assertEquals(2, s.repaired)
    }

    @Test fun kanaIsAsGoodAsKanji() = runBlocking {
        val m = AppModel(ctx); m.load()
        val doc = com.babel.core.LessonDoc("ja.0.0.0", "", "", emptyList(), listOf(com.babel.core.Step.Ask("a", "", "", com.babel.core.Question("a", QType.Rewrite, "", answers = listOf("私は十一時に子供と水を飲む。")))))
        val s = m.begin(doc)
        s.type("a", Answer(text = "わたしは11時にこどもと水をのむ"))
        assertEquals(true, s.hand("a"))
        assertEquals("つらい", m.dict.spoken("ja", "辛い", "つらい")); assertEquals("水", m.dict.spoken("ja", "水", "みず"))
    }

    @Test fun cardsFollowTheCourse() = runBlocking {
        val m = AppModel(ctx); m.load(); val p = m.progress
        val doc = m.repo.lesson("ja.0.2.1")!!
        p.completeLesson(doc.id, m.cardsFor(doc).map { it.copy(meaning = "错的") } + p.newCard("en", "say", "book:b1", "", "错的") + p.newCard("en", "xyzzy", "阅读", "", "我自己加的"), null)
        m.load(); assertEquals("错的", p.cards.first().meaning)          // same course: nothing to do
        UserDb(ctx).writableDatabase.execSQL("UPDATE kv SET value='old' WHERE key='content'")
        p.flush()
        val m2 = AppModel(ctx); m2.load()
        assertEquals(doc.words.map { it.zh }, m2.progress.cards.filter { it.lessonId == doc.id }.map { it.meaning })
        assertTrue(m2.progress.cards.first { it.word == "say" }.meaning.contains("说")); assertEquals("我自己加的", m2.progress.cards.first { it.word == "xyzzy" }.meaning)
        m2.progress.flush(); assertEquals(m2.progress.cards.toSet(), Progress(ctx).cards.toSet())
    }

    @Test fun backupBringsEverythingBack() = runBlocking {
        val m = AppModel(ctx); m.load(); val p = m.progress
        val doc = m.repo.lesson("ja.0.2.1")!!
        val s = m.begin(doc); s.choose(s.open.keys.first(), 0); s.addTime(70); p.addTime("ja", 70)
        p.completeLesson("ja.0.1.1", m.cardsFor(doc), s.result()); p.grade(p.cards.first(), Rating.Good, Ask.Word, 900); p.changeNewPerDay(20)
        val a = m.articles.add("ja", "题", "本文")
        p.flush()
        val zip = java.io.ByteArrayOutputStream().also { com.babel.tower.data.Backup(ctx).write(it) }.toByteArray()

        // life goes on, then the backup is put back
        p.completeLesson("ja.0.1.2", emptyList(), null); p.changeNewPerDay(5); m.articles.delete(a.id); p.flush()
        val file = com.babel.tower.data.Backup(ctx).open(zip.inputStream())
        assertEquals(1 to doc.words.size, file.info.lessons to file.info.words)
        file.restore()
        val m2 = AppModel(ctx); m2.load(); val q = m2.progress
        assertEquals(setOf("ja.0.1.1"), q.done); assertEquals(20, q.newPerDay); assertEquals(p.cards.toSet(), q.cards.toSet()); assertEquals(1, q.minutesToday)
        assertEquals(s.state, m2.begin(doc).state); assertEquals("本文", m2.articles.all.single().text)
        // and what it took the place of was kept
        val before = com.babel.tower.data.Backup(ctx).open(java.io.File(ctx.filesDir, "before-restore.zip").inputStream())
        assertEquals(2, before.info.lessons); before.close()
        for (bad in listOf("no zip".toByteArray(), ByteArray(0))) assertTrue(runCatching { com.babel.tower.data.Backup(ctx).open(bad.inputStream()) }.isFailure)
    }

    @Test fun aDayEndsAtFour() {
        val d = java.time.LocalDate.of(2026, 12, 25)
        assertEquals(d.toEpochDay() - 1, Progress.dayOf(d.atTime(3, 59))); assertEquals(d.toEpochDay(), Progress.dayOf(d.atTime(4, 0)))
    }

    @Test fun dictionary() = runBlocking {
        val d = Dictionary(ContentDb(ctx))
        suspend fun word(l: String, w: String) = d.find(l, w)?.word
        assertEquals("行く", word("ja", "行きませんでした")); assertEquals("食べる", word("ja", "食べなかった"))
        assertEquals("tener", word("es", "tuvieron")); assertEquals("dormir", word("es", "durmiendo"))
        assertEquals("take", word("en", "taken")); assertNotNull(d.find("en", "serendipity"))
        assertEquals("助词", d.find("ja", "ので")!!.senses[0].first)
        assertNull(d.find("en", "qwzx"))
        assertEquals("警察", d.search("ja", "警察")[0].word); assertTrue(d.search("en", "serendip").isNotEmpty()); assertTrue(d.search("ja", "%").size < 30)
        for ((l, t, want) in listOf(Triple("en", "The team carried out the survey.", "carry out"), Triple("es", "Tenía miedo de la noche.", "tener miedo")))
            assertTrue("$l ${d.textMap(l, t).phrases}", d.textMap(l, t).phrases.any { it.base == want })
        assertEquals(14, listOf("ja", "es", "en").sumOf { d.books(it).size })
        assertFalse(d.find("en", "a")!!.meaning.contains("\\r"))
    }

    @Test fun plannedUnitsAreListedButNeverNext() = runBlocking {
        val m = AppModel(ctx); m.load()
        val r = CourseRepository(ContentDb(ctx))
        assertEquals(listOf(72, 88, 80), listOf("ja", "es", "en").map { m.units(it).size })
        val open = m.units("es").first { !it.ready }
        assertTrue(r.loadUnit(open).lessons.isEmpty()); assertTrue(open.n > 0)
        var done = emptySet<String>()
        repeat(m.units("es").sumOf { it.n }) { m.next("es", done)?.let { (u, i) -> assertTrue(u.ready); done = done + m.lessonId(u, i) } }
        assertNull(m.next("es", done))
    }
}
