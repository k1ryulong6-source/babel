package com.babel.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {
    private val f = Fsrs()

    /** 40 random histories run through py-fsrs 6.3.4 (no learning steps, no fuzz): day, rating, stability, difficulty, interval. */
    @Test fun matchesReference() {
        val rows = javaClass.getResource("/fsrs_vectors.txt")!!.readText().trim().lines()
        for (row in rows) {
            var m: Memory? = null
            for (c in row.split(' ')) {
                val (day, r, s, d, iv) = c.split(',')
                m = f.review(m, Rating.entries[r.toInt() - 1], day.toLong())
                assertEquals(row, s.toDouble(), m.stability, 1e-4 * maxOf(1.0, s.toDouble()))
                assertEquals(row, d.toDouble(), m.difficulty, 1e-4)
                assertEquals(row, iv.toLong(), m.due - m.last)
            }
        }
        assertEquals(40, rows.size)
    }

    @Test fun recallFallsTo90PercentAtStability() = assertEquals(.9, f.recall(Memory(12.0, 5.0, 100, 112), 112), 1e-9)

    @Test fun oldLadderKeepsItsDueDay() {
        val m = Fsrs.fromLadder(3, 500)
        assertEquals(500, m.due); assertEquals(485, m.last)
        assertTrue(f.review(m, Rating.Good, 500).due > 515)
        assertTrue(f.review(m, Rating.Again, 500).due <= 505)
    }

    @Test fun reviewsAvoidFullDays() {
        val m = Memory(40.0, 5.0, 0, 40)
        val plain = f.review(m, Rating.Good, 40).due
        val spread = f.review(m, Rating.Good, 40) { if (it == plain) 50 else if (it == plain + 1) 0 else 10 }.due
        assertEquals(plain + 1, spread)
    }
}
