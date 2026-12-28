package com.babel.core

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Rating(val n: Int) { Again(1), Hard(2), Good(3), Easy(4) }

/**
 * What is known about one word (or course question) in the learner's memory. Days are epoch days.
 * [stability]: days until recall falls to 90 %. [difficulty]: 1 (easy) … 10.
 */
data class Memory(
    val stability: Double, val difficulty: Double, val last: Long, val due: Long, val reps: Int = 1, val lapses: Int = 0,
)

/**
 * FSRS-6 (https://github.com/open-spaced-repetition), day-grained: each word gets its own forgetting curve from its
 * answers, instead of everything moving along one fixed ladder of 1/3/7/15/30 days.
 * Checked against py-fsrs 6.3.4 in FsrsTest.
 */
class Fsrs(private val retention: Double = 0.9, private val maxDays: Int = 365, private val w: DoubleArray = DEFAULT) {
    private val decay = -w[20]
    private val factor = 0.9.pow(1 / decay) - 1

    /** Chance (0–1) that it is still remembered on [day]. */
    fun recall(m: Memory, day: Long): Double = recall(max(0L, day - m.last).toDouble(), m.stability)

    private fun recall(days: Double, s: Double) = (1 + factor * days / s).pow(decay)

    /**
     * The memory after an answer on [day]; null [m] = first time. [load] tells how many reviews are already due on a
     * day: within the few days that are equally good, the quietest one is taken, so reviews don't pile up.
     */
    fun review(m: Memory?, r: Rating, day: Long, load: ((Long) -> Int)? = null): Memory {
        val s: Double; val d: Double
        if (m == null) {
            s = max(MIN_S, w[r.n - 1]); d = clampD(initialD(r))
        } else {
            val days = max(0L, day - m.last)
            s = if (days < 1) shortTerm(m.stability, r) else {
                val p = recall(days.toDouble(), m.stability)
                if (r == Rating.Again) forget(m, p) else recalled(m, p, r)
            }
            d = nextD(m.difficulty, r)
        }
        val days = interval(s)
        return Memory(s, d, day, day + (load?.let { spread(days, day, it) } ?: days), (m?.reps ?: 0) + 1, (m?.lapses ?: 0) + if (m != null && r == Rating.Again) 1 else 0)
    }

    fun interval(s: Double): Int = (s / factor * (retention.pow(1 / decay) - 1)).roundToEven().coerceIn(1, maxDays)

    private fun initialD(r: Rating) = w[4] - exp(w[5] * (r.n - 1)) + 1

    private fun nextD(d: Double, r: Rating): Double {
        val delta = -w[6] * (r.n - 3)
        return clampD(w[7] * initialD(Rating.Easy) + (1 - w[7]) * (d + (10 - d) * delta / 9))
    }

    private fun shortTerm(s: Double, r: Rating): Double {
        var inc = exp(w[17] * (r.n - 3 + w[18])) * s.pow(-w[19])
        if (r != Rating.Again) inc = max(inc, 1.0)
        return max(MIN_S, s * inc)
    }

    private fun forget(m: Memory, p: Double): Double {
        val long = w[11] * m.difficulty.pow(-w[12]) * ((m.stability + 1).pow(w[13]) - 1) * exp((1 - p) * w[14])
        return max(MIN_S, min(long, m.stability / exp(w[17] * w[18])))
    }

    private fun recalled(m: Memory, p: Double, r: Rating): Double {
        val k = when (r) { Rating.Hard -> w[15]; Rating.Easy -> w[16]; else -> 1.0 }
        return max(MIN_S, m.stability * (1 + exp(w[8]) * (11 - m.difficulty) * m.stability.pow(-w[9]) * (exp((1 - p) * w[10]) - 1) * k))
    }

    private fun spread(days: Int, from: Long, load: (Long) -> Int): Int {
        if (days < 3) return days
        val slack = max(1, (days * 0.08).roundToInt())
        return (days - slack..min(maxDays, days + slack)).minWith(compareBy<Int> { load(from + it) }.thenBy { kotlin.math.abs(it - days) })
    }

    private fun clampD(d: Double) = d.coerceIn(1.0, 10.0)

    companion object {
        private const val MIN_S = 0.001
        val DEFAULT = doubleArrayOf(
            0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796, 1.4835, 0.0614, 0.2629, 1.6483,
            0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
        )

        /** Cards of app ≤ 0.6 sat on a ladder of 1/3/7/15/30 days; their rung is taken as the stability they reached. */
        fun fromLadder(level: Int, due: Long): Memory {
            val days = intArrayOf(1, 3, 7, 15, 30)[level.coerceIn(0, 4)]
            return Memory(days.toDouble(), 5.0, due - days, due, level + 1)
        }

        /** How sure a right answer was: a slow one counts as hard. [chars]: what there was to read. */
        fun rate(ok: Boolean, millis: Long, chars: Int = 0): Rating = when {
            !ok -> Rating.Again
            millis > 10_000 + 150L * chars -> Rating.Hard
            else -> Rating.Good
        }
    }
}

private fun Double.roundToEven(): Int = Math.rint(this).coerceAtMost(Int.MAX_VALUE.toDouble()).toInt()
