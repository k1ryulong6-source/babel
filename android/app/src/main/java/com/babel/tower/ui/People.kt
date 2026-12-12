package com.babel.tower.ui

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The little people of the tower scene, drawn pixel by pixel in code (port of the v8 mockup's people.js):
 * round heads in three-quarter view, a 1 px outline tinted by what it surrounds, and the dusk grade of the v9 sky.
 * person(role, pose) -> 76x76 bitmap, feet at (38,66), facing right. animal(kind, frame) -> 56x42, feet at (24,34).
 * Bitmaps are cached by pose, so the walk cycles cost nothing after the first few frames.
 */
data class Pose(
    val leg: Int = 0,
    val sit: Int = -1,              // -1 standing, 0/1 = the two sitting frames
    val bob: Int = 0,
    val tw: Int = 0,                // tool / cloth wiggle frame
    val tool: String? = null,
    val load: Int = 0,              // bricks carried on the back (hod)
    val bc: Int = 0, val bl: Int = 0, // brick colour + its light edge
    val a: Pair<Float, Float>? = null, // front hand (half units, as in the mockup)
    val b: Pair<Float, Float>? = null, // back hand
    val nod: Int = 0,
    val front: Boolean = false,
    val happy: Boolean = false,
    val blink: Boolean = false,
    val mouth: Boolean = false,
    val spin: Boolean = false,
)

private fun jr(v: Double): Int = floor(v + 0.5).toInt()   // JS Math.round

private fun hx(s: String): Int = (0xFF shl 24) or s.substring(1).toInt(16)

private fun mixI(a: Int, b: Int, t: Double): Int {
    fun ch(sh: Int): Int {
        val x = (a shr sh) and 255; val y = (b shr sh) and 255
        return jr(x + (y - x) * t).coerceIn(0, 255)
    }
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

private val DK_TO = hx("#5A2A66")
private val LT_TO = hx("#FFF6DC")
private val OUT_TO = hx("#3A1A3E")
private fun dk(c: Int, t: Double = .28) = mixI(c, DK_TO, t)
private fun lt(c: Int, t: Double = .38) = mixI(c, LT_TO, t)
private fun mix(a: Int, b: Int, t: Double) = mixI(a, b, t)

/** The v9 dusk grade (same as art/v9/dusk.py). */
fun duskGrade(c: Int): Int {
    val a = (c ushr 24) and 255
    if (a == 0) return c
    val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
    val l = (r * .299 + g * .587 + b * .114) / 255.0
    val k = .26
    val t0 = 94 * (1 - l) + 255 * l; val t1 = 58 * (1 - l) + 200 * l; val t2 = 106 * (1 - l) + 150 * l
    val rr = min(255.0, r * (1 - k) + t0 * k)
    val gg = min(255.0, (g * (1 - k) + t1 * k) * .95)
    val bb = min(255.0, (b * (1 - k) + t2 * k) * .93)
    return (a shl 24) or (rr.roundToInt() shl 16) or (gg.roundToInt() shl 8) or bb.roundToInt()
}

/** Sparse pixel grid with origin (ox, oy); out() adds the tinted outline and returns a graded bitmap. */
private class Grid(val w: Int, val h: Int, val ox: Int, val oy: Int) {
    val m = LinkedHashMap<Int, Int>()

    fun p(x: Double, y: Double, c: Int?) {
        val X = jr(x) + ox; val Y = jr(y) + oy
        if (X >= 1 && Y >= 1 && X < w - 1 && Y < h - 1) { val k = Y * w + X; if (c != null) m[k] = c else m.remove(k) }
    }
    fun p(x: Number, y: Number, c: Int?) = p(x.toDouble(), y.toDouble(), c)

    fun r(x: Number, y: Number, a: Number, b: Number, c: Int?) {
        val xd = x.toDouble(); val yd = y.toDouble(); val ad = a.toDouble(); val bd = b.toDouble()
        var j = 0
        while (j < bd) { var i = 0; while (i < ad) { p(xd + i, yd + j, c); i++ }; j++ }
    }

    fun l(x0: Number, y0: Number, x1: Number, y1: Number, c: Int, t: Int = 1) {
        val a0 = x0.toDouble(); val b0 = y0.toDouble(); val a1 = x1.toDouble(); val b1 = y1.toDouble()
        val n = max(1, ceil(max(abs(a1 - a0), abs(b1 - b0))).toInt())
        for (i in 0..n) {
            val X = a0 + (a1 - a0) * i / n; val Y = b0 + (b1 - b0) * i / n
            if (t == 1) p(X, Y, c) else r(jr(X - (t - 1) / 2.0), jr(Y - (t - 1) / 2.0), t, t, c)
        }
    }

    fun e(cx: Number, cy: Number, rx: Number, ry: Number, c: (Double, Double) -> Int) {
        val cxd = cx.toDouble(); val cyd = cy.toDouble(); val rxd = rx.toDouble(); val ryd = ry.toDouble()
        var y = floor(cyd - ryd)
        while (y <= cyd + ryd) {
            var x = floor(cxd - rxd)
            while (x <= cxd + rxd) {
                val u = (x - cxd) / rxd; val v = (y - cyd) / ryd
                if (u * u + v * v <= 1.02) p(x, y, c(u, v))
                x += 1.0
            }
            y += 1.0
        }
    }
    fun e(cx: Number, cy: Number, rx: Number, ry: Number, c: Int) = e(cx, cy, rx, ry) { _, _ -> c }

    fun out(grade: Boolean = true): Bitmap {
        val o = LinkedHashMap<Int, Pair<Int, Double>>()
        val nb = arrayOf(intArrayOf(0, -1), intArrayOf(-1, 0), intArrayOf(1, 0), intArrayOf(0, 1))
        val nt = doubleArrayOf(.62, .66, .74, .8)
        for ((k, v) in m) {
            val x = k % w; val y = k / w
            for (i in 0 until 4) {
                val q = (y + nb[i][1]) * w + x + nb[i][0]
                if (!m.containsKey(q)) { val cur = o[q]; if (cur == null || cur.second < nt[i]) o[q] = v to nt[i] }
            }
        }
        val px = IntArray(w * h)
        for ((k, vt) in o) if (k in px.indices) px[k] = mix(vt.first, OUT_TO, vt.second).let { if (grade) duskGrade(it) else it }
        for ((k, v) in m) px[k] = if (grade) duskGrade(v) else v
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }
}

private class Role(
    val hair: Int?, val top: Int, val leg: Int, val hat: String, val cut: String,
    val mark: Boolean = false, val sash: Int = 0, val pat: Int? = null, val old: Boolean = false,
    val scarf: Int? = null, val vest: Int = 0, val tie: Int = 0,
)

private val SKIN = hx("#FFDDB8"); private val SKIN2 = hx("#F5B58E"); private val SKIN3 = hx("#E0936F")
private val EYE = hx("#3A1E38"); private val BLUSH = hx("#FF9C8C"); private val WHITE = hx("#FFFFFF"); private val GOLD = hx("#FFCF45")

private val ROLES: Map<String, Role> = mapOf(
    "carp" to Role(hx("#3A2C4C"), hx("#3E6BBE"), hx("#F0E4C8"), "hachi", "happi", mark = true),
    "kasa" to Role(hx("#3A2C4C"), hx("#84AC5E"), hx("#56705A"), "kasa", "wrap", sash = hx("#E9D49A")),
    "kimono" to Role(hx("#34264A"), hx("#F58FB4"), hx("#F58FB4"), "bun", "kimono", sash = hx("#FFD65C"), pat = hx("#FFE3EE")),
    "sweeper" to Role(null, hx("#F7A83E"), hx("#F7A83E"), "bald", "kimono", sash = hx("#9A5638")),
    "tea" to Role(hx("#C9C4D6"), hx("#6483AC"), hx("#4C5876"), "topknot", "wrap", sash = hx("#3A4468"), old = true),
    "alb" to Role(hx("#5C3626"), hx("#FFFFFF"), hx("#5A80C4"), "straw", "shirt", scarf = hx("#E8483F")),
    "mozo" to Role(hx("#3E2620"), hx("#4CB0B0"), hx("#A8744A"), "bandana", "apron"),
    "flam" to Role(hx("#33202C"), hx("#EE4148"), hx("#EE4148"), "rose", "dress"),
    "guit" to Role(hx("#33202C"), hx("#4C4068"), hx("#3A3052"), "cordobes", "jacket", scarf = hx("#E8483F")),
    "abuela" to Role(hx("#E4E0EE"), hx("#8E68C0"), hx("#8E68C0"), "bunW", "kimono", sash = hx("#FFFFFF"), old = true, pat = hx("#C8A8E8")),
    "flat" to Role(hx("#B86C3E"), hx("#FFF8EA"), hx("#6A564A"), "flat", "vest", vest = hx("#94683E")),
    "hod" to Role(hx("#E6AA54"), hx("#56A27C"), hx("#54506A"), "flatG", "shirt", scarf = hx("#F6DA94")),
    "guard" to Role(hx("#4A2C22"), hx("#E43A42"), hx("#2E2E4C"), "bear", "guard"),
    "gent" to Role(hx("#6A503C"), hx("#484E74"), hx("#7C8098"), "bowler", "suit", tie = hx("#E8483F")),
    "lady" to Role(hx("#DA8A44"), hx("#48A4A4"), hx("#48A4A4"), "bonnet", "dress"),
    "kid" to Role(hx("#5C3626"), hx("#FFC84A"), hx("#5A80C4"), "cap", "shirt"),
)

object People {
    private val pc = HashMap<Pair<String, Pose>, Bitmap>()
    private val ac = HashMap<String, Bitmap>()

    fun person(role: String, o: Pose): Bitmap {
        val key = role to o
        pc[key]?.let { return it }
        if (pc.size > 900) pc.clear()
        return draw(role, o).also { pc[key] = it }
    }

    fun animal(kind: String, fr: String, happy: Boolean = false): Bitmap {
        val key = kind + fr + happy
        ac[key]?.let { return it }
        return drawAnimal(kind, fr, happy).also { ac[key] = it }
    }

    private fun draw(role: String, o: Pose): Bitmap {
        val R = ROLES[role] ?: ROLES.getValue("kid")
        val g = Grid(76, 76, 38, 66)
        val leg = o.leg
        val by = -o.bob
        val sit = o.sit >= 0
        val T = R.top
        val T1 = lt(T, if (T == WHITE) 0.0 else .34); val T2 = dk(T, if (T == WHITE) .16 else .24); val T3 = dk(T, .42)
        val L = R.leg; val L2 = dk(L, .26)
        val tw = o.tw
        // behind the body
        if (o.tool == "parasol") {
            val cx = -7; val cy = -37 + by
            g.l(3, -20 + by, cx, cy + 2, hx("#A06A44"))
            for (x in -17..17) {
                val h = jr(9 * sqrt(1 - (x / 17.6) * (x / 17.6)))
                val seg = ((x + 17 + tw * 3) % 14 + 14) % 14
                for (j in 0..h) {
                    val c = if (seg < 7) hx("#FFF6E8") else hx("#F0584E")
                    g.p(cx + x, cy - j + jr((x / 17.0) * (x / 17.0) * 2), if (j == h || j == h - 1) lt(c, .5) else if (j == 0) dk(c, .25) else c)
                }
            }
            g.r(cx - 1, cy - 11, 2, 2, GOLD)
        }
        if (o.load > 0) {
            val s = intArrayOf(0, 1, 0, -1)[tw % 4]
            g.r(-16, -8 + by, 12, 2, hx("#B07844")); g.l(-7, -24 + by, -7, -8 + by, hx("#8A5A3A"), 2); g.l(-15, -9 + by, -7, -20 + by, hx("#8A5A3A"))
            val b = if (o.bc != 0) o.bc else hx("#DB7148")
            for (i in 0 until o.load) {
                val y = -12 - i * 4 + by; val x = -16 + (if (i > 1) s else 0)
                for (q in intArrayOf(0, 5)) {
                    g.r(x + q, y, 5, 4, b); g.r(x + q, y, 5, 1, if (o.bl != 0) o.bl else lt(b)); g.r(x + q, y + 3, 5, 1, dk(b, .35))
                    g.p(x + q + 4, y + 1, dk(b, .2)); g.p(x + q + 4, y + 2, dk(b, .2))
                }
            }
        }
        fun shoe(x: Int, y: Int) { g.r(x, y - 1, 4, 1, hx("#6A4450")); g.r(x, y, 5, 1, hx("#4A2C3E")) }
        // legs and lower clothes
        when {
            R.cut == "dress" -> {
                val w = if (o.spin) 11.0 else 9.0
                for (j in 0 until 13) {
                    val hw = 3.5 + j * (w - 3.5) / 12
                    val sway = if (j > 7) intArrayOf(0, 1, 0, -1)[tw % 4] else 0
                    val fl = j == 6 || j == 7 || j >= 11
                    var i = -floor(hw).toInt()
                    while (i <= hw) {
                        val e = i / hw
                        val wave = fl && ((i + 40 + tw) % 4 < 2)
                        var c: Int? = if (fl) (if (wave) lt(T, .55) else T1) else if (e < -.45) T1 else if (e > .5) T2 else T
                        if (!fl && (i + j * 2 + 60) % 7 == 0 && j % 3 == 1) c = WHITE
                        if (j == 12 && !wave) c = null
                        if (c != null) g.p(i + sway, -13 + j, c)
                        i++
                    }
                }
                g.r(-3, 0, 3, 1, EYE); g.r(2, 0, 3, 1, EYE)
            }
            R.cut == "kimono" -> {
                for (j in 0 until 9) { val a = -5; val b = 5 + (if (j > 5) 1 else 0); for (i in a..b) g.p(i, -9 + j, if (i < -3) T1 else if (i > 3) T2 else T) }
                g.l(1, -9, -1, -1, T2)
                R.pat?.let { pt -> for ((x, y) in listOf(-3 to -3, 3 to -5, 2 to -2, -2 to -7)) { g.p(x, y, pt); g.p(x + 1, y, pt); g.p(x, y - 1, pt) } }
                val f = listOf(intArrayOf(-4, 2), intArrayOf(-3, 1), intArrayOf(-2, 0), intArrayOf(-3, 3)).getOrElse(leg) { intArrayOf(-4, 2) }
                for (x in f) { g.r(x, 0, 3, 1, WHITE); g.p(x + 3, 0, hx("#C0504A")) }
            }
            sit -> {
                val s = if (o.sit == 1) 1 else 0
                g.r(-4, -8, 9, 4, L); g.r(-4, -5, 9, 1, L2); g.r(5, -8, 4, 6 + s, L); g.r(8, -8, 1, 6 + s, L2); g.r(1, -5, 3, 5 - s, L2)
                shoe(5, -1 + s); shoe(1, 1 - s)
            }
            else -> {
                val F = arrayOf(intArrayOf(-4, 0, 1, 0), intArrayOf(-6, -1, 3, 0), intArrayOf(-3, 0, -1, -1), intArrayOf(-2, 0, 4, -1))[leg.coerceIn(0, 3)]
                val (ax, ay, bx, bye) = F.toList()
                g.r(ax, -8, 4, 7 + ay, L2); g.r(bx, -8, 4, 7 + bye, L); g.r(bx, -8, 1, 7 + bye, lt(L, .2)); shoe(ax, ay); shoe(bx, bye)
            }
        }
        // back arm
        fun limb(x0: Double, y0: Double, x1: Double, y1: Double, c: Int, c2: Int, hand: Int) {
            val mx = (x0 + x1) / 2 + (if (y1 < y0) 1 else 0); val my = (y0 + y1) / 2 + (if (y1 > y0) 1 else 0)
            g.l(x0, y0, mx, my, c, 3); g.l(mx, my, x1, y1, c, 3); g.l(x0 + 1, y0 + 1, x1 + 1, y1 + 1, c2)
            g.r(x1 - 1, y1 - 1, 3, 3, SKIN); g.p(x1 + 1, y1 + 1, hand)
        }
        fun h2(h: Pair<Float, Float>) = (h.first * 2.0) to (h.second * 2.0 + by)
        val B = h2(o.b ?: (-3.2f to -4.6f))
        limb(-4.0, -14.0 + by, B.first, B.second, T2, T3, SKIN3)
        // torso
        val ty = -16 + by
        for (j in 0 until 9) for (i in -5..5) { if (j == 0 && abs(i) > 4) continue; g.p(i, ty + j, if (i < -2) T1 else if (i > 3) T2 else T) }
        g.r(-4, ty, 9, 1, T3)
        when (R.cut) {
            "happi" -> { g.r(-1, ty + 1, 3, 3, SKIN2); g.l(-2, ty + 1, 1, ty + 7, WHITE, 1); g.l(-1, ty + 1, 2, ty + 7, WHITE); g.l(4, ty + 1, 2, ty + 7, WHITE); g.r(-5, ty + 6, 11, 2, hx("#2A3F78")); g.r(-5, ty + 6, 11, 1, hx("#5A7AC0")); g.r(-4, ty + 2, 2, 2, WHITE) }
            "wrap" -> { g.l(-2, ty + 1, 2, ty + 5, lt(T, .6)); g.l(4, ty + 1, 1, ty + 5, lt(T, .6)); g.r(-5, ty + 6, 11, 2, R.sash); g.r(-5, ty + 7, 11, 1, dk(R.sash, .2)) }
            "kimono" -> { g.l(-2, ty + 1, 2, ty + 4, WHITE); g.l(4, ty + 1, 1, ty + 4, WHITE); g.r(-5, ty + 5, 11, 4, R.sash); g.r(-5, ty + 8, 11, 1, dk(R.sash, .25)); g.r(-5, ty + 5, 11, 1, lt(R.sash, .4)); g.r(-7, ty + 5, 2, 3, R.sash); R.pat?.let { g.p(-3, ty + 3, it) } }
            "shirt" -> { g.l(1, ty + 3, 1, ty + 7, T2); g.p(1, ty + 4, dk(T, .4)); g.p(1, ty + 6, dk(T, .4)); g.r(-5, ty + 8, 11, 1, hx("#7A4A36")); g.p(1, ty + 8, GOLD) }
            "apron" -> { g.r(-2, ty + 3, 7, 6, WHITE); g.r(-2, ty + 8, 7, 1, hx("#D8D4E4")); g.r(-3, -8, 8, 4, WHITE); g.r(-3, -5, 8, 1, hx("#D8D4E4")); g.l(-3, ty + 1, -2, ty + 3, WHITE) }
            "dress" -> { g.r(-1, ty + 1, 4, 2, SKIN); g.r(-5, ty + 1, 3, 2, lt(T, .5)) }
            "jacket" -> { g.l(0, ty + 1, 2, ty + 6, hx("#F6EEDC"), 2); g.l(-1, ty + 2, 0, ty + 7, GOLD); g.r(-5, ty + 7, 11, 1, hx("#E8483F")) }
            "vest" -> { g.r(-5, ty + 1, 4, 8, R.vest); g.r(-5, ty + 1, 2, 8, lt(R.vest, .25)); g.r(3, ty + 1, 3, 8, dk(R.vest, .2)); g.p(-1, ty + 4, GOLD); g.p(-1, ty + 6, GOLD) }
            "guard" -> { g.r(-5, ty + 6, 11, 2, WHITE); g.r(1, ty + 6, 2, 2, GOLD); var j = 1; while (j < 6) { g.p(2, ty + j, GOLD); j += 2 }; g.r(-5, ty + 1, 2, 1, GOLD); g.r(4, ty + 1, 2, 1, GOLD) }
            "suit" -> { g.r(0, ty + 1, 3, 5, WHITE); g.r(1, ty + 1, 1, 4, R.tie); g.p(1, ty + 5, R.tie); g.l(-1, ty + 1, 1, ty + 7, T1); g.p(2, ty + 7, GOLD) }
        }
        R.scarf?.let { sc -> g.r(-4, ty, 9, 2, sc); g.r(-4, ty, 9, 1, lt(sc, .3)); g.r(2, ty + 2, 2, 2, dk(sc, .2)) }
        // head: round, three-quarter view (face turned toward the facing side)
        val hy = -28 + by + o.nod * 2
        val F = o.front
        val H = R.hair
        val H1 = H?.let { lt(it, .26) }; val H2c = H?.let { dk(it, .3) }
        val HW = if (F) arrayOf(intArrayOf(-4, 8), intArrayOf(-6, 12), intArrayOf(-7, 14), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-7, 14), intArrayOf(-6, 12), intArrayOf(-4, 8))
        else arrayOf(intArrayOf(-4, 8), intArrayOf(-6, 12), intArrayOf(-7, 14), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-8, 16), intArrayOf(-7, 15), intArrayOf(-7, 14), intArrayOf(-5, 12), intArrayOf(-3, 8))
        HW.forEachIndexed { j, (x, n) ->
            for (i in 0 until n) {
                val X = x + i
                var c = SKIN
                if (j >= 10 && (if (F) abs(X + .5) > 3 else X < 1)) c = SKIN2
                if (!F && X < -5 && j > 5) c = SKIN2
                g.p(X, hy + j, c)
            }
        }
        fun ear(x: Int, s: Int) { g.r(x, hy + 6, 2, 3, SKIN); g.p(x + (if (s < 0) 0 else 1), hy + 7, SKIN3); g.p(x + (if (s < 0) 1 else 0), hy + 9, SKIN2) }
        if (F) { ear(-10, -1); ear(8, 1) } else ear(-6, -1)
        if (H != null) {
            for (j in 0 until 4) { val (x, n) = HW[j]; g.r(x, hy + j, n, 1, H) }
            if (F) {
                val fr = intArrayOf(2, 2, 1, 2, 1, 1, 2, 1, 0, 1, 2, 1, 2, 2, 2, 2)
                for (i in 0 until 16) for (k in 0 until fr[i]) g.p(-8 + i, hy + 4 + k, H)
                g.r(-8, hy + 4, 2, 6, H); g.r(6, hy + 4, 2, 6, H); g.r(-8, hy + 9, 1, 2, H2c); g.r(7, hy + 9, 1, 2, H2c)
            } else {
                val fr = intArrayOf(0, 0, 0, 0, 0, 0, 2, 2, 1, 2, 1, 1, 2, 1, 0, 0)
                for (i in 0 until 16) for (k in 0 until fr[i]) g.p(-8 + i, hy + 4 + k, H)
                for (j in 4 until 11) { val w = if (j < 9) 4 else if (j < 10) 3 else 2; g.r(-8, hy + j, w, 1, if (j > 8) H2c else H) }
                g.r(-4, hy + 4, 2, 2, H); g.p(-4, hy + 6, H)
            }
            g.r(-4, hy + 1, 5, 1, H1); g.r(-6, hy + 2, 2, 1, H1); g.p(2, hy + 1, H1); g.r(-5, hy + 2, 1, 1, lt(H, .5))
            g.r(-8, hy + 3, 1, 7, H2c)
        }
        val e1 = if (F) -4 else -1; val e2 = if (F) 2 else 4; val ey = hy + 6
        if (o.happy) { for (x in intArrayOf(e1, e2)) { g.p(x - 1, ey + 2, EYE); g.r(x, ey + 1, 2, 1, EYE); g.p(x + 2, ey + 2, EYE) } }
        else if (o.blink) for (x in intArrayOf(e1, e2)) g.r(x, ey + 2, 2, 1, SKIN3)
        else for (x in intArrayOf(e1, e2)) { g.r(x, ey, 2, 3, EYE); g.p(x + 1, ey, WHITE); g.p(x, ey + 2, hx("#6E3E66")) }
        val bl = if (F) listOf(-6 to ey + 3, 4 to ey + 3) else listOf(-3 to ey + 3, 6 to ey + 3)
        for ((x, y) in bl) g.r(x, y, 2, 1, BLUSH)
        val mx = if (F) -1 else 2; val my = hy + 10
        if (o.mouth || o.happy) { g.r(mx, my, 2, 2, hx("#B83A48")); g.p(mx, my + 1, hx("#FF8A8A")) } else g.r(mx, my, 2, 1, SKIN3)
        if (R.old && H != null) { g.r(e1 - 1, ey - 2, 3, 1, H); g.r(e2 - 1, ey - 2, 3, 1, H); g.p(e1, ey + 3, SKIN2); g.p(e2 + 1, ey + 3, SKIN2) }
        if (R.hat == "topknot" && H != null) { g.r(mx - 2, hy + 9, 6, 1, H); g.r(mx - 1, hy + 12, 4, 3, H); g.p(mx, hy + 15, H) }
        // headgear
        fun sph(cx: Number, cy: Number, rx: Number, ry: Number, c: Int) = g.e(cx, cy, rx, ry) { x, y -> if (x + y < -.75) lt(c, .4) else if (x + y > .7) dk(c, .28) else c }
        val Hh = H ?: SKIN
        when (R.hat) {
            "hachi" -> { g.r(-8, hy + 3, 16, 2, WHITE); g.r(-8, hy + 4, 16, 1, hx("#DCE2F0")); g.r(0, hy + 3, 3, 2, hx("#EE4148")); g.r(-11, hy + 3 + (tw % 2), 3, 2, WHITE); g.r(-11, hy + 5 + (tw % 2), 2, 2, hx("#DCE2F0")); g.r(-3, hy - 2, 5, 2, Hh); g.r(-2, hy - 2, 2, 1, H1 ?: Hh) }
            "kasa" -> {
                for (j in 0 until 9) {
                    val hw = jr(1 + j * 1.6)
                    for (i in -hw..hw) g.p(i - .5, hy - 5 + j, if (j == 8) hx("#B98644") else if ((i - j * 2 + 60) % 5 == 0) hx("#D2A35A") else if (i < -hw * .3) hx("#FFF0C0") else if (i > hw * .5) hx("#DDB468") else hx("#F4D68E"))
                }
                g.r(-11, hy + 4, 22, 1, hx("#B98644"))
            }
            "bun" -> { sph(-7, hy - 2, 4, 4, Hh); sph(0, hy - 1, 6, 3, Hh); g.r(-3, hy + 2, 6, 1, H1 ?: Hh); g.l(-11, hy - 5, -3, hy, GOLD); sph(-1, hy - 2, 2, 2, hx("#FF6F91")); g.p(-1, hy - 2, hx("#FFE27A")); g.r(2, hy, 2, 3, hx("#FFC0D4")) }
            "bunW" -> { sph(-6, hy - 3, 4, 3.4, Hh); g.p(-7, hy - 5, WHITE); g.r(e1 - 1, ey - 1, 4, 1, hx("#8A7AA8")); g.r(e2 - 1, ey - 1, 4, 1, hx("#8A7AA8")) }
            "bald" -> { g.r(-4, hy - 1, 8, 1, SKIN); g.r(-4, hy + 1, 4, 1, hx("#FFF4E4")); g.r(-5, hy + 2, 2, 1, hx("#FFF4E4")); g.p(1, hy + 3, SKIN3); g.p(3, hy + 3, SKIN3) }
            "topknot" -> { g.r(-3, hy - 4, 4, 4, Hh); g.r(-3, hy - 4, 1, 4, WHITE); g.r(-3, hy - 1, 4, 1, hx("#EE4148")) }
            "straw" -> {
                g.r(-12, hy + 3, 24, 2, hx("#E2B254")); g.r(-12, hy + 3, 22, 1, hx("#FFE9AC"))
                for (j in 0 until 6) { val d = if (j < 1) 1 else 0; for (i in -7 + d until 7 - d) g.p(i, hy - 3 + j, if (j > 3) hx("#EE4148") else if ((i + j) % 3 != 0) hx("#F8DC92") else hx("#E2B862")) }
                g.r(-5, hy - 2, 4, 1, hx("#FFF2C8"))
            }
            "bandana" -> {
                for (j in 0 until 5) g.r(-7 + (if (j < 1) 2 else 0), hy - 1 + j, 14 - (if (j < 1) 4 else 0), 1, if (j == 0) hx("#FF8A78") else hx("#EE4A44"))
                for ((x, y) in listOf(-4 to 0, 0 to 1, 4 to 0, -2 to 2, 3 to 2)) g.p(x, hy + y, WHITE)
                g.r(-11, hy + 3, 3, 2, hx("#EE4A44")); g.r(-12, hy + 5, 3, 2, hx("#B8323E"))
            }
            "rose" -> { sph(-7, hy + 2, 4, 4, Hh); g.r(-8, hy + 9, 3, 3, Hh); sph(-4, hy - 1, 3.4, 3, hx("#FF4F62")); g.p(-4, hy - 1, hx("#B8283E")); g.p(-5, hy - 2, hx("#FFB4B4")); g.r(-1, hy - 1, 2, 2, hx("#5DB054")); g.r(-7, hy + 11, 2, 2, GOLD) }
            "cordobes" -> { g.r(-12, hy + 3, 24, 2, hx("#33264A")); g.r(-12, hy + 3, 22, 1, hx("#6A5A88")); g.r(-7, hy - 3, 14, 6, hx("#453760")); g.r(-6, hy - 3, 6, 1, hx("#7A6A9C")); g.r(-7, hy + 1, 14, 2, hx("#EE4148")) }
            "flat", "flatG" -> {
                val c = if (R.hat == "flat") hx("#9C846A") else hx("#6C88AC")
                for (j in 0 until 5) g.r(-8 + (if (j < 1) 2 else 0), hy - 2 + j, 15 - (if (j < 1) 5 else 0), 1, if (j < 2) lt(c, .3) else if (j > 3) dk(c, .25) else c)
                g.r(4, hy + 3, 8, 2, dk(c, .35)); g.r(4, hy + 3, 7, 1, c)
                var i = -6; while (i < 6) { g.p(i, hy + 1, dk(c, .2)); i += 4 }
            }
            "bear" -> {
                for (j in 0 until 15) { val w = if (j < 1) 5 else if (j < 3) 7 else 8; for (i in -w until w) g.p(i, hy - 10 + j, if ((i * 7 + j * 5 + 90) % 9 == 0) hx("#6C6488") else if (i < -3) hx("#4A4464") else if (i > 4) hx("#26223A") else hx("#36304E")) }
                g.r(6, hy + 5, 1, 6, GOLD); g.r(4, hy + 11, 3, 1, GOLD)
            }
            "bowler" -> { g.r(-10, hy + 3, 21, 2, hx("#2E3250")); g.r(-10, hy + 3, 18, 1, hx("#6E76A0")); sph(-.5, hy, 7, 4.6, hx("#484E74")); g.r(-7, hy + 2, 14, 1, hx("#EE4148")); g.r(mx - 2, hy + 9, 3, 1, Hh); g.r(mx + 1, hy + 9, 3, 1, Hh) }
            "bonnet" -> { sph(-7, hy + 5, 4, 6, Hh); for (j in 0 until 4) g.r(-7 + (if (j < 1) 2 else 0), hy - 2 + j, 14 - (if (j < 1) 4 else 0), 1, if (j < 2) WHITE else hx("#F4E8D8")); g.r(-8, hy + 2, 16, 1, hx("#EE8A9C")); sph(3, hy, 2, 2, hx("#FF8FA8")) }
            "cap" -> { for (j in 0 until 5) g.r(-7 + (if (j < 1) 2 else 0), hy - 1 + j, 14 - (if (j < 1) 4 else 0), 1, if (j < 1) hx("#FF9A88") else hx("#EE4A44")); g.r(5, hy + 3, 6, 2, hx("#B8323E")); g.r(-2, hy - 1, 2, 5, WHITE) }
        }
        // front arm + tool
        val A = h2(o.a ?: (3.2f to -4.4f))
        val ax = A.first; val ay = A.second
        val wood = hx("#B07844"); val wl = hx("#E0AC70")
        when (o.tool) {
            "broom" -> { val x = ax + 4 + tw; g.l(ax - 3, ay - 12, x, -5, wood, 2); g.l(ax - 3, ay - 12, x, -5, wl); g.r(x - 3, -6, 7, 2, hx("#E8483F")); for (i in -4 until 6) g.l(x + i * .6, -4, x + i, 0, if (i % 2 != 0) hx("#F4D68E") else hx("#D2A35A")) }
            "umbrella" -> { g.l(ax + 1, ay, ax + 1, 0, hx("#33335A"), 2); g.r(ax, ay + 2, 4, 9, hx("#484E74")); g.r(ax, ay + 2, 1, 9, hx("#7A82AC")); g.r(ax + 1, 1, 1, 1, GOLD) }
            "guitar" -> { sph(0, -9 + by, 6.4, 5, hx("#E4924A")); sph(5, -11 + by, 4.4, 3.8, hx("#E4924A")); g.e(3, -10 + by, 1.6, 1.6, hx("#5A2E22")); g.l(8, -13 + by, 19, -19 + by, hx("#8A5638"), 2); g.r(18, -22 + by, 4, 4, hx("#5A2E22")); g.p(19, -23 + by, GOLD); g.p(21, -20 + by, GOLD); g.l(1, -9 + by, 18, -18 + by, hx("#FFF0CC")) }
        }
        limb(4.0, -14.0 + by, ax, ay, T, T2, SKIN2)
        when (o.tool) {
            "trowel" -> { g.l(ax + 1, ay, ax + 4, ay, wood, 2); g.r(ax + 5, ay, 8, 2, hx("#D4DCEA")); g.r(ax + 5, ay, 7, 1, WHITE); g.p(ax + 13, ay + 1, hx("#9AA6BE")); if (tw != 0) { g.r(ax + 6, ay - 2, 5, 2, hx("#F4EEE2")); g.r(ax + 7, ay - 3, 3, 1, WHITE) } }
            "hammer" -> { val d = if (tw != 0) (6 to -6) else (8 to 2); g.l(ax, ay, ax + d.first, ay + d.second, wood, 2); g.l(ax, ay, ax + d.first, ay + d.second, wl); g.r(ax + d.first - 2, ay + d.second - 3, 6, 5, hx("#9AA4BC")); g.r(ax + d.first - 2, ay + d.second - 3, 6, 1, WHITE); g.r(ax + d.first - 2, ay + d.second + 1, 6, 1, hx("#66708C")) }
            "brick" -> { val b = if (o.bc != 0) o.bc else hx("#DB7148"); g.r(ax - 3, ay - 5, 11, 6, b); g.r(ax - 3, ay - 5, 11, 1, if (o.bl != 0) o.bl else lt(b)); g.r(ax - 3, ay, 11, 1, dk(b, .35)); g.p(ax, ay - 3, dk(b, .2)); g.p(ax + 4, ay - 2, dk(b, .2)) }
            "tea" -> { g.r(ax, ay - 4, 6, 4, WHITE); g.r(ax + 1, ay, 4, 1, hx("#D8D4E4")); g.r(ax + 1, ay - 4, 4, 1, hx("#8CC05E")); g.p(ax + 5, ay - 2, hx("#B8C4E0")); for (k in 0 until 3) g.p(ax + 2 + ((k + tw) % 2) * 2, ay - 7 - k * 2, WHITE) }
            "fan" -> { for (a in -5..5) g.l(ax, ay, ax + cos(a * .24 - .6) * 9, ay + sin(a * .24 - .6) * 9, if (a % 2 != 0) hx("#FFD65C") else hx("#EE4148")) }
            "watering" -> { g.r(ax, ay - 3, 8, 6, hx("#5FB4D4")); g.r(ax, ay - 3, 2, 6, hx("#A4E0F0")); g.r(ax + 7, ay - 3, 1, 6, hx("#3A86AC")); g.l(ax + 8, ay, ax + 13, ay - 4, hx("#5FB4D4"), 2); g.r(ax + 1, ay - 6, 5, 1, hx("#3A86AC")); if (tw != 0) for (k in 0 until 4) g.p(ax + 14 + k % 2, ay - 2 + k * 3, hx("#BFEFFA")) }
        }
        g.r(ax - 1, ay - 1, 3, 3, SKIN); g.p(ax + 1, ay + 1, SKIN2)
        return g.out()
    }

    private val ic = HashMap<String, Bitmap>()

    /** 24x24 UI icons (menu, tower, book, hammer, scroll, crack, x, back), same outline style, not dusk-graded. */
    fun icon(n: String): Bitmap = ic.getOrPut(n) {
        val g = Grid(24, 24, 12, 12)
        val W = WHITE; val I = hx("#5A4A72"); val R = hx("#EE6A4A")
        when (n) {
            "menu" -> for (y in intArrayOf(-7, -1, 5)) { g.r(-8, y, 16, 4, I); g.r(-8, y, 16, 1, hx("#9484B0")) }
            "x" -> for (s in intArrayOf(1, -1)) { g.l(-6 * s, -6, 6 * s, 6, hx("#F0584E"), 4); g.l(-6 * s - 1, -7, -2 * s - 1, -3, hx("#FF9A90"), 1) }
            "back" -> { g.l(-7, 0, 0, -7, hx("#3E8AE0"), 4); g.l(-7, 0, 0, 7, hx("#2E6FC0"), 4); g.r(-6, -2, 14, 4, hx("#3E8AE0")); g.r(-5, -2, 13, 1, hx("#A4D0FA")) }
            "tower" -> {
                for ((y, w, c) in listOf(Triple(3, 9, R), Triple(-3, 7, hx("#F6A24E")), Triple(-8, 5, R))) {
                    g.r(-w, y, w * 2, 6, c); g.r(-w, y, w * 2, 1, lt(c, .5)); g.r(w - 3, y + 1, 3, 5, dk(c, .22)); g.r(-w - 1, y - 1, w * 2 + 2, 2, hx("#FFF0C8")); g.r(-w - 1, y, w * 2 + 2, 1, hx("#E0B070"))
                }
                g.r(-2, 5, 4, 4, hx("#6A3A4A")); g.r(-6, 5, 2, 2, hx("#FFE27A")); g.r(4, 5, 2, 2, hx("#FFE27A")); g.r(-4, -1, 2, 2, hx("#6A3A4A")); g.r(2, -1, 2, 2, hx("#FFE27A")); g.r(0, -11, 1, 3, hx("#7A5040")); g.r(1, -11, 4, 2, hx("#3E8AE0"))
            }
            "book" -> {
                g.r(-10, -6, 20, 14, hx("#3E7AD0")); g.r(-9, -8, 9, 14, W); g.r(0, -8, 9, 14, hx("#F4EEDC")); g.r(-1, -7, 2, 14, hx("#C8B8C8"))
                for (i in 0 until 4) { g.r(-7, -5 + i * 3, 5, 1, hx("#A8B4D4")); g.r(2, -5 + i * 3, 5, 1, hx("#C8B8A8")) }
                g.r(4, -9, 3, 7, hx("#F0584E")); g.r(4, -9, 1, 7, hx("#FF9A90"))
            }
            "hammer" -> {
                g.l(6, 9, -2, -1, hx("#C98A4E"), 3); g.l(5, 8, -3, -2, hx("#F2C688"), 1)
                for (i in 0 until 14) g.r(-9 + i, -5 + jr((i - 7) * -.5), 2, 6, if (i < 4) hx("#C4D0E4") else hx("#8E9EBE"))
                for (i in 0 until 14) g.p(-9 + i, -5 + jr((i - 7) * -.5), W)
                g.r(5, -8, 3, 5, hx("#66789E"))
            }
            "scroll" -> {
                g.r(-9, -8, 15, 17, W); g.r(6, -3, 4, 12, hx("#DCE2F2")); g.r(-7, -6, 11, 3, hx("#EE6A4A")); g.r(-7, -1, 5, 5, hx("#8CC8F0")); g.r(-7, 2, 5, 2, hx("#6CC06A"))
                for (i in 0 until 3) g.r(0, -1 + i * 2, 4, 1, hx("#8A94B4")); for (i in 0 until 2) g.r(-7, 5 + i * 2, 11, 1, hx("#8A94B4"))
            }
            "crack" -> {
                for ((x, y, w) in listOf(Triple(-10, -7, 9), Triple(0, -7, 10), Triple(-10, -1, 5), Triple(-4, -1, 9), Triple(6, -1, 4), Triple(-10, 5, 9), Triple(0, 5, 10))) {
                    g.r(x, y, w, 5, R); g.r(x, y, w, 1, hx("#FFB080")); g.r(x, y + 4, w, 1, hx("#B84A36"))
                }
                g.r(-10, -2, 20, 1, hx("#FFDDB8")); g.r(-10, 4, 20, 1, hx("#FFDDB8"))
                for ((a, b, c, d) in listOf(listOf(2, -9, -1, -4), listOf(-1, -4, 3, 0), listOf(3, 0, 0, 5), listOf(0, 5, 2, 9))) g.l(a, b, c, d, hx("#4A2C40"), 2)
            }
        }
        g.out(grade = false)
    }

    private fun drawAnimal(kind: String, fr: String, happy: Boolean): Bitmap {
        val g = Grid(56, 42, 24, 34)
        val S = fr[0] == 's'
        val n = fr == "sit1" || fr == "w1"
        fun eye(x: Int, y: Int) { if (happy) { g.p(x - 1, y + 1, EYE); g.p(x, y, EYE); g.p(x + 1, y + 1, EYE) } else { g.r(x, y, 2, 2, EYE); g.p(x, y, WHITE) } }
        fun ball(cx: Number, cy: Number, rx: Number, ry: Number, c: Int) = g.e(cx, cy, rx, ry) { x, y -> if (x + y * 1.3 < -.8) lt(c, .5) else if (y > .55) dk(c, .18) else c }
        when (kind) {
            "cat" -> {
                val w = hx("#FFFDF8"); val c = hx("#F8A844"); val d = hx("#5A4658")
                if (S) {
                    g.l(-7, -2, -11, if (n) -9 else -5, c, 3); ball(-1, -6, 6, 6.5, w); g.e(-4, -8, 2.6, 3.4, c); g.r(0, -2, 3, 2, w); g.r(4, -2, 3, 2, w)
                    val hy = -17
                    g.e(3, hy, 7.6, 6, w); g.e(-1, hy - 3, 3.6, 3, c); g.e(8, hy - 3, 3, 3, d); g.l(-3, hy - 5, -2, hy - 9, c, 2); g.l(8, hy - 5, 9, hy - 9, d, 2)
                    g.p(-2, hy - 7, hx("#FFB8B0")); g.p(9, hy - 7, hx("#FFB8B0")); eye(1, hy - 1); eye(6, hy - 1); g.r(4, hy + 2, 1, 1, hx("#FF8A9A"))
                    g.r(-1, hy + 2, 2, 1, BLUSH); g.r(8, hy + 2, 2, 1, BLUSH); g.r(-1, -11, 7, 1, hx("#EE4148")); g.r(2, -11, 2, 2, GOLD)
                } else {
                    g.l(-10, -11, -15, if (n) -18 else -16, c, 3); g.e(-2, -9, 9.6, 5) { _, y -> if (y > .5) hx("#E4DCE4") else w }; g.e(-4, -12, 4, 2.4, c)
                    for (x in if (n) intArrayOf(-10, -5, 2, 6) else intArrayOf(-8, -6, 3, 5)) g.r(x, -4, 3, 4, w)
                    val hy = -16
                    g.e(9, hy, 7, 5.6, w); g.e(5, hy - 3, 3.4, 2.6, c); g.e(13, hy - 3, 3, 2.6, d); g.l(4, hy - 4, 4, hy - 8, c, 2); g.l(13, hy - 4, 14, hy - 8, d, 2)
                    eye(8, hy - 1); eye(13, hy - 1); g.p(11, hy + 2, hx("#FF8A9A")); g.r(6, hy + 2, 2, 1, BLUSH); g.r(4, -11, 7, 1, hx("#EE4148"))
                }
            }
            "hen" -> {
                val w = hx("#FFFDF8"); val hy = if (n) -9 else -20; val hxx = 9
                g.e(-9, -13, 4, 5) { x, _ -> if (x < 0) hx("#E0DAEA") else w }; ball(0, -9, 9, 7, w); g.e(-2, -9, 5, 3.4, hx("#E6E0F0")); g.l(-5, -8, 1, -8, hx("#C8C0DC"))
                if (!n) g.l(6, -12, 8, -18, w, 5)
                g.e(hxx, hy, 4, 4, w); g.r(hxx - 3, hy - 6, 2, 3, hx("#EE4148")); g.r(hxx - 1, hy - 7, 2, 3, hx("#EE4148")); g.r(hxx + 1, hy - 6, 2, 3, hx("#EE4148"))
                g.r(hxx + 4, hy, 4, 2, hx("#FFB43A")); g.p(hxx + 7, hy + 1, hx("#E08A2A")); g.r(hxx + 3, hy + 3, 2, 3, hx("#EE4148")); eye(hxx + 1, hy - 1)
                g.r(-3, -2, 2, 2, hx("#FFB43A")); g.r(3, -2, 2, 2, hx("#FFB43A")); g.r(-4, 0, 4, 1, hx("#E08A2A")); g.r(2, 0, 4, 1, hx("#E08A2A"))
            }
            else -> { // corgi
                val c = hx("#F2A654"); val w = hx("#FFFDF8")
                g.e(-13, -12 + (if (n) -1 else 0), 2.6, 2.6, w)
                g.e(-2, -9, 11, 5.4) { _, y -> if (y > .35) w else if (y < -.5) lt(c, .35) else c }
                for (x in if (n) intArrayOf(-11, -6, 3, 7) else intArrayOf(-9, -7, 4, 6)) g.r(x, -4, 3, 4, w)
                val hy = -17
                g.e(9, hy, 7.4, 6.4) { x, y -> if (x > .2 && y > -.2) w else if (y < -.5) lt(c, .35) else c }
                g.r(9, hy - 5, 2, 6, w); g.l(3, hy - 3, 2, hy - 8, c, 4); g.l(12, hy - 3, 13, hy - 8, c, 4)
                g.l(3, hy - 4, 3, hy - 7, hx("#FFC8B0"), 1); g.l(13, hy - 4, 13, hy - 7, hx("#FFC8B0"), 1)
                g.r(14, hy + 1, 4, 3, w); g.r(16, hy, 2, 2, EYE); eye(8, hy - 2); eye(13, hy - 2)
                if (happy || n) g.r(13, hy + 5, 3, if (happy) 4 else 2, hx("#FF7A90"))
                g.r(3, -11, 8, 2, hx("#EE4148")); g.r(7, -10, 2, 2, GOLD)
            }
        }
        return g.out()
    }
}
