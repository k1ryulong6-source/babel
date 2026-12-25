package com.babel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.sql.DriverManager
import java.util.zip.InflaterInputStream

/** Every lesson in the compiled content.db: the format is readable and the grader agrees with the writers' own answers. */
class CourseDataTest {
    private val db = File(System.getProperty("content.db") ?: "missing")
    private fun unpack(b: ByteArray) = InflaterInputStream(ByteArrayInputStream(b)).readBytes()

    @Test fun everyLessonPlaysThroughWithItsOwnAnswers() {
        assumeTrue("no content.db built", db.exists())
        val bad = ArrayList<String>(); var lessons = 0; var questions = 0
        DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().executeQuery("SELECT id, steps, questions, body, review FROM lesson").use { r ->
                while (r.next()) {
                    val id = r.getString(1)
                    val l = CourseJson.lesson(String(unpack(r.getBytes(4))))
                    val flow = LessonFlow(l)
                    lessons++
                    if (l.steps.size != r.getInt(2)) bad += "$id lost steps"
                    var s = LessonState(); var asked = 0; var guard = 0
                    while (true) {
                        if (guard++ > 400) { bad += "$id never ends"; break }
                        for ((k, q) in flow.open(s)) if (k !in s.given) {
                            asked++
                            s = flow.answer(s, k, answerTo(q))
                            val g = s.given[k]
                            if (g == null) bad += "$id/$k can't be answered"
                            else if (q.type.closed && g.verdict.ok != true) bad += "$id/$k rejects its own answer: ${answerTo(q).line(q)}"
                            else if (!q.type.closed && g.verdict.ok == false) bad += "$id/$k rejects its own model: ${q.model.take(80)} | ${q.needs.filter { !it.met(Grader.plain(q.model)) }.map { it.source }} ${g.verdict.hint.take(40)}"
                        }
                        s = flow.next(s) ?: break
                    }
                    if (asked != r.getInt(3)) bad += "$id asked $asked of ${r.getInt(3)}"
                    questions += asked
                    if (flow.restore(flow.save(s)) != s) bad += "$id doesn't survive saving"
                    for ((w, qs) in CourseJson.review(String(unpack(r.getBytes(5))))) for (q in qs) {
                        questions++
                        if (q.type.closed && Grader.grade(q, answerTo(q), l.lang).ok != true) bad += "$id/$w/${q.id} rejects its own answer"
                    }
                }
            }
        }
        println("$lessons lessons, $questions questions, ${bad.size} problems")
        assertTrue(bad.size.toString() + " problems\n" + bad.take(40).joinToString("\n"), bad.isEmpty())
        assertTrue(lessons > 1000)
    }

    private fun answerTo(q: Question): Answer = when (q.type) {
        QType.Choice -> Answer(choice = q.right)
        QType.Order -> Answer(order = arrange(q))
        QType.Fill -> if (q.blanks > 1) Answer(blanks = q.answers[0].split(Regex("\\s*[,，、/／;；|]\\s*")).filter { it.isNotEmpty() }) else Answer(text = q.answers[0])
        else -> Answer(text = q.model.ifEmpty { q.answers.firstOrNull() ?: "…" })
    }

    private fun arrange(q: Question): List<Int> {
        val left = q.pieces.indices.toMutableList(); val out = ArrayList<Int>()
        var rest = Grader.key(q.answers[0], QType.Order, "")
        while (left.isNotEmpty()) {
            val i = left.filter { rest.startsWith(Grader.key(q.pieces[it], QType.Order, "")) }.maxByOrNull { q.pieces[it].length } ?: left[0]
            rest = rest.removePrefix(Grader.key(q.pieces[i], QType.Order, "")); out += i; left -= i
        }
        return out
    }

    @Test fun japaneseTextIsFast() {
        assumeTrue(db.exists())
        val data = DriverManager.getConnection("jdbc:sqlite:$db").use { c ->
            c.createStatement().executeQuery("SELECT data FROM blob WHERE name='ja.index' ORDER BY part").use { r -> generateSequence { if (r.next()) r.getBytes(1) else null }.toList() }
        }.reduce { a, b -> a + b }
        val t0 = System.nanoTime(); val index = WordIndex(unpack(data)); val t1 = System.nanoTime()
        val text = "昨日は友だちと図書館へ行って、難しい本を読まされました。".repeat(430)
        val words = JapaneseText(index).words(text); val t2 = System.nanoTime()
        println("index ${index.size} words in ${(t1 - t0) / 1_000_000} ms; ${text.length} characters cut in ${(t2 - t1) / 1_000_000} ms")
        assertTrue(index.size > 100_000)
        assertEquals(listOf("昨日", "は", "友だち", "と", "図書館", "へ", "行く", "難しい", "本", "を", "読む"), words.take(11).map { it.base })
    }
}
