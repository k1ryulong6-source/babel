package com.babel.tower.ui

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * One stage (段) of a language's tower as the scene shows it: [n] storeys, one per unit, [done] = lesson slots laid
 * per storey, [cur] = 1-based storey the next lesson builds, [tiers] = stages finished before (stone tiers under the
 * storeys, so the tower keeps rising from stage to stage).
 */
class Stage(val lang: String, val n: Int, val done: List<Set<Int>>, val cur: Int, val tiers: Int, val titles: List<String>,
            val cracked: List<Set<Int>> = emptyList()) {
    fun copyDone(): Array<MutableSet<Int>> = Array(n) { done.getOrElse(it) { emptySet() }.toMutableSet() }
    fun copyCracks(): Array<MutableSet<Int>> = Array(n) { cracked.getOrElse(it) { emptySet() }.toMutableSet() }
}

/** Something the Compose layer shows on top of the scene, in world units (195 wide). */
class Overlay(val kind: Int, val a: String, val b: String, val x: Float, val y: Float, val t: Double) {
    companion object { const val SIGN = 0; const val SAY = 1; const val PLUS = 2; const val HOLD = 3 }
}

private fun h5(v: Double) = floor(v * 2 + 0.5) / 2
private fun hc(s: String): Int = duskGrade((0xFF shl 24) or s.substring(1).toInt(16))
private fun mixc(a: Int, b: Int, t: Double): Int {
    fun ch(sh: Int) = ((a shr sh and 255) + (((b shr sh and 255) - (a shr sh and 255)) * t)).toInt().coerceIn(0, 255)
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}
private val PURPLE = (0xFF shl 24) or 0x5A2A66
private fun dkc(c: Int, t: Double = .28) = mixc(c, PURPLE, t)

/**
 * The living tower of the home screen (port of the v8 mockup's world.js, with the v9 sunset): sky, ground and its
 * props, stone tiers and the door at the foot, the storeys of the current stage (finished facades, raw brick
 * courses, scaffold), the crane, builders and visitors with their routines, particles, taps, the brick-laying
 * animation and the language trip (the tower sinks, the land slides, the new tower rises).
 * Everything is drawn into a 390 px wide bitmap (2 art px per world unit) that the caller scales to the screen.
 */
class TowerWorld(private val res: Resources, private val pkg: String, private val seed: Int = 7) {
    companion object {
        const val G = 312.0; const val FH = 38.0; const val CX = 97.0; const val CELL = 60.0; const val CTOP = 18.0
        fun rad(f: Int) = 50.0 + 2 * (8 - f)
        val BR = mapOf(
            "ja" to listOf("#F09A6A", "#DB7148", "#B6503F", "#86394A"), "es" to listOf("#FFE3A6", "#F4C26C", "#D2934A", "#8E5A48"),
            "en" to listOf("#DDE3EA", "#B9C3D0", "#8792A8", "#565E7C"),
        ).mapValues { (_, v) -> v.map(::hc) }
        val FILL = mapOf("ja" to hc("#8ED47A"), "es" to hc("#F5D58E"), "en" to hc("#82D074"))
        private val PROPS = mapOf(
            "ja" to listOf(intArrayOf(5, 19, 65, 81, 99), intArrayOf(312, 48, 34, 53, 100), intArrayOf(70, 98, 34, 19, 117), intArrayOf(290, 101, 21, 16, 116), intArrayOf(314, 0, 76, 101, 101)),
            "en" to listOf(intArrayOf(17, 26, 40, 78, 103), intArrayOf(59, 73, 24, 33, 105), intArrayOf(308, 0, 39, 104, 102), intArrayOf(320, 8, 70, 92, 100)),
            "es" to listOf(intArrayOf(10, 45, 63, 59, 103), intArrayOf(72, 92, 32, 15, 106), intArrayOf(303, 45, 42, 59, 103), intArrayOf(323, 8, 67, 101, 107)),
        )
        val SAY = mapOf(
            "ja" to listOf("お疲れさま！" to "辛苦啦！", "いい天気ですね。" to "今天天气真好。", "一段ずつ、積もう。" to "一层一层来。", "ちょっと休憩しよう。" to "休息一下吧。", "その調子！" to "就是这个劲头！", "気をつけて！" to "小心点！", "またあとでね。" to "回头见。"),
            "es" to listOf("¡Hola! ¿Qué tal?" to "你好！怎么样？", "¡Ánimo!" to "加油！", "Poco a poco." to "一点一点来。", "¡Qué calor hace!" to "好热啊！", "¡Muy bien!" to "很好！", "¡Cuidado!" to "小心！", "Hasta luego." to "回头见。"),
            "en" to listOf("Evening!" to "晚上好！", "Lovely sunset, isn't it?" to "晚霞真美，是吧？", "One brick at a time." to "一块砖一块砖来。", "Fancy a cup of tea?" to "来杯茶吗？", "Keep it up!" to "继续保持！", "Mind your head!" to "小心头！", "See you later." to "回头见。"),
        )
        val HELLO = mapOf("ja" to ("ようこそ！" to "欢迎来到日语塔"), "es" to ("¡Bienvenido!" to "欢迎来到西语塔"), "en" to ("Welcome!" to "欢迎来到英语塔"))
        private val PETSAY = mapOf("cat" to ("にゃあ" to "喵"), "hen" to ("¡Coc, coc!" to "咯咯"), "corgi" to ("Woof!" to "汪！"))
        private val SPR = mapOf(
            "note" to listOf("...dddd", "...dkkd", "...dkdd", "...dkd.", ".dddkd.", "dkkkkd.", "dkkkd..", ".ddd..."),
            "heart" to listOf(".dd.dd.", "dkkdkkd", "dkwkkkd", "dkkkkkd", ".dkkkd.", "..dkd..", "...d..."),
            "bang" to listOf(".ddd.", "dkkkd", "dkwkd", "dkkkd", ".dkd.", ".dkd.", "..d..", ".dkd.", ".ddd."),
            "petal" to listOf(".kk", "kwk", "kk."), "sweat" to listOf(".d.", "dkd", "dwd", "dkd", ".d."),
            "star" to listOf("..k..", "..k..", "kkwkk", "..k..", "..k.."),
        )
        private val BIRD = listOf(
            listOf(".kk......kk.", ".kwwk..kwwk.", "..kwwkkwwk..", "...kwwwwwko.", "....kgggk...", ".....kkk...."),
            listOf("............", ".....kkkk...", ".kkkkwwwwko.", "kwwwwwwwwkoo", ".kkgggggk...", "...kkkkk...."),
        )
        private val BC = mapOf('k' to hc("#5A5080"), 'w' to hc("#FFFFFF"), 'g' to hc("#C4D0EC"), 'o' to hc("#FFB03A"))
        private class Key(val d: Int, val o: Pose, val s: Int)
        private val MASON: List<Key> = listOf(
            Key(500, Pose(a = 4f to -3f, nod = 1, tool = "trowel"), -1), Key(260, Pose(a = 4f to -2f, nod = 1, tool = "trowel", tw = 1), -1),
            Key(200, Pose(a = 4f to -6f, tool = "trowel", tw = 1), 1), Key(170, Pose(a = 5f to -4f, tool = "trowel", tw = 1), 1),
            Key(170, Pose(a = 3f to -3f, tool = "trowel", tw = 1), 1), Key(170, Pose(a = 5f to -4f, tool = "trowel"), 1),
            Key(170, Pose(a = 3f to -3f, tool = "trowel"), 1), Key(420, Pose(a = 4f to -5f, tool = "brick"), -1),
            Key(300, Pose(a = 4f to -5f, tool = "brick", bob = 1), 1), Key(360, Pose(a = 5f to -3f, tool = "brick", nod = 1), 1),
            Key(140, Pose(a = 4f to -7f, tool = "trowel"), 1), Key(110, Pose(a = 5f to -4f, tool = "trowel"), 1),
            Key(140, Pose(a = 4f to -7f, tool = "trowel"), 1), Key(110, Pose(a = 5f to -4f, tool = "trowel"), 1),
            Key(700, Pose(a = 2f to -13f, b = -3f to -5f), 1), Key(500, Pose(blink = true, a = 2f to -12f), 1),
        )
        private val MLEN = MASON.sumOf { it.d }
        private class Cast(val ramp: List<Pair<String, Pose>>, val mason: String, val sit: Pair<String, String>, val ground: Pair<String, String?>, val walk: List<String>, val pet: String)
        private val CAST = mapOf(
            "ja" to Cast(listOf("kasa" to Pose(load = 4), "kimono" to Pose(tool = "parasol"), "kasa" to Pose(load = 3), "carp" to Pose(tool = "brick")), "carp", "tea" to "tea", "sweeper" to "broom", listOf("kimono", "kid"), "cat"),
            "es" to Cast(listOf("mozo" to Pose(load = 4), "abuela" to Pose(tool = "watering"), "alb" to Pose(tool = "brick"), "mozo" to Pose(load = 3)), "alb", "guit" to "guitar", "flam" to "fan", listOf("abuela", "kid"), "hen"),
            "en" to Cast(listOf("hod" to Pose(load = 4), "gent" to Pose(tool = "umbrella"), "hod" to Pose(load = 3), "flat" to Pose(tool = "brick")), "flat", "lady" to "tea", "guard" to null, listOf("lady", "kid"), "corgi"),
        )
        private val WOOD_COLS = listOf("#7A4632", "#D89A5E", "#FFE0AC", "#A8703E", "#7A5A48", "#F6E2B0", "#D4B070", "#E0A666", "#FFE6B8", "#F4C88A", "#7A5040", "#CC9054")
            .associateWith(::hc)
        private fun w(s: String) = WOOD_COLS[s] ?: hc(s)
    }

    // ---------- art ----------
    private val bmCache = HashMap<String, Bitmap>()
    @SuppressLint("DiscouragedApi")
    private fun img(name: String): Bitmap = bmCache.getOrPut(name) {
        val id = res.getIdentifier(name, "drawable", pkg)
        BitmapFactory.decodeResource(res, id, BitmapFactory.Options().apply { inScaled = false })
    }

    // ---------- state ----------
    var st: Stage = Stage("ja", 8, emptyList(), 1, 0, emptyList()); private set
    private var done: Array<MutableSet<Int>> = arrayOf()
    /** lesson slots per storey whose words are due: drawn as cracks in their course */
    private var cracks: Array<MutableSet<Int>> = arrayOf()
    /**
     * Where the storey being built sits on screen (world units from the top). Home: 150, camera clamped at the
     * ground. [site] = the lesson screen's close-up: the camera follows the storey wherever it is, no dragging.
     */
    var anchor = 150.0
    var site = false
    /**
     * What stands in the middle of the scene: the tower (home, lessons) or another building in the same land —
     * "kiln" (words page) or "archive" (dictionary), drawn from p_<place>_<lang>. Set before [set].
     */
    var place = "tower"
    /** Place mode: moves the view down (negative) or up, eased (world units). */
    fun look(c: Double) { camT = c }
    /** the lesson in progress on the current storey: (slot, fraction of its course laid so far) */
    var build: Pair<Int, Double>? = null
    private var worry = 0.0
    private class Repair(val t: Double, val f: Int, val les: Int, val ci: Int) { var fixed = false; var lastPuff = 0.0 }
    private var repair: Repair? = null
    private var cur = 1
    var cam = 0.0; private set
    private var camT = 0.0
    private var lastNow = -1.0
    private var shake = 0.0; private var cheer = 0.0
    private val rnd = Random(seed)
    private class Part(var x: Double, var y: Double, var vx: Double, var vy: Double, val g: Double, var l: Double, val c: Int,
                       val s: Double = 1.0, val s2: Double = 0.0, val spr: String? = null, val sway: Boolean = false, val floor: Double? = null)
    private val parts = ArrayList<Part>()
    private class React(val t: Double, var len: Double)
    private class Actor(
        val k: String, val role: String = "", val o: Pose = Pose(), var x: Double = 0.0, var dir: Int = 1, val sp: Double = 0.0,
        var st: String = "", var t: Double = 0.0, val f: Int = 0, val pet: String? = null,
    ) { var y = 0.0; var r: React? = null; var lf = -1; var ln = -1L; var lo = 118.0; var hi = 172.0; var fy: Double? = null }
    private val actors = ArrayList<Actor>()
    private class Bird(var x: Double, var y: Double, var v: Double, var vy: Double = 0.0)
    private val birds = ArrayList<Bird>()
    private class Anim(val t: Double, val f: Int, val les: Int, val k: Int, val lx: Double) { var s1 = false; var land = 0.0; var sealed = false }
    private var anim: Anim? = null
    private class Trip(val t: Double, val from: Stage, val to: Stage) { var p = 0 }
    private var trip: Trip? = null
    private var flash: Pair<Int, Double>? = null
    private var petT = 0.0
    private val timers = ArrayList<Pair<Double, () -> Unit>>()
    var now = 0.0; private set
    val overlays = ArrayList<Overlay>()
    private var sayI = 0

    var onSound: (String) -> Unit = {}
    /** the lay animation ended (crane back home) */
    var onLaid: () -> Unit = {}
    /** the trip reached the point where the new language's land is on screen */
    var onSwap: (String) -> Unit = {}

    val busy get() = anim != null || trip != null || repair != null

    fun set(s: Stage) {
        st = s; done = s.copyDone(); cracks = s.copyCracks(); cur = s.cur.coerceIn(1, max(1, s.n))
        cam = if (place == "tower") camFor(cur) else 0.0; camT = cam; cast()
    }

    /** Updates progress without restarting the scene (same language). */
    fun update(s: Stage) {
        if (busy) return
        if (s.lang != st.lang || s.n != st.n || s.tiers != st.tiers) { set(s); return }
        val changed = (0 until s.n).any { done.getOrNull(it) != s.done.getOrElse(it) { emptySet() } } || s.cur != cur
        st = s
        cracks = s.copyCracks()
        if (changed) { done = s.copyDone(); cur = s.cur.coerceIn(1, max(1, s.n)); camT = camFor(cur); cast() }
    }

    /** Puts the camera straight on the current storey (after [anchor] changed). */
    fun focus() { if (place == "tower") { camT = camFor(cur); cam = camT } }

    private fun stackTop(tiers: Int) = G - 16 - 11.0 * tiers
    private fun gb() = stackTop(st.tiers) + 1
    private fun topOf(f: Int) = h5(gb() - FH * f + cam)
    private fun cnt(f: Int) = done.getOrNull(f - 1)?.size ?: 0
    private fun topFloor(): Int { var m = cur; done.forEachIndexed { i, d -> if (d.isNotEmpty()) m = max(m, i + 1) }; return min(max(1, m), max(1, st.n)) }
    private fun camFor(f: Int) = (anchor - (gb() - FH * f)).let { if (site) it else max(0.0, it) }
    private fun maxCam() = camFor(topFloor()) + 10

    private fun cast() {
        actors.clear()
        val C = CAST[st.lang] ?: CAST.getValue("ja")
        if (place == "kilnroom") {
            // inside the kiln shed: one carries bricks between the shelves and the furnace, one tends the stack,
            // the pet dozes by the fire
            val (r, o) = C.ramp[0]
            actors.add(Actor("ground", r, o, x = 40.0, dir = 1, sp = .006, st = "walk", t = 1500.0).apply { lo = 16.0; hi = 66.0; fy = 190.0 })
            actors.add(Actor("ground", C.mason, Pose(tool = "brick"), x = 160.0, dir = -1, sp = .005, st = "walk", t = 3200.0).apply { lo = 140.0; hi = 182.0; fy = 191.0 })
            actors.add(Actor("pet", pet = C.pet, x = 128.0, dir = -1, sp = .01, st = "sit", t = 4000.0).apply { lo = 120.0; hi = 136.0; fy = 193.0 })
            birds.clear()
            return
        }
        if (place == "classroom") {
            // the teacher by the board; the pet listens from the front row
            val role = when (st.lang) { "ja" -> "sensei"; "es" -> "profe"; else -> "teacher" }
            actors.add(Actor("teacher", role, Pose(tool = "pointer"), x = 28.0, dir = 1).apply { fy = 149.0 })
            actors.add(Actor("pet", pet = C.pet, x = 160.0, dir = -1, sp = .008, st = "sit", t = 6000.0).apply { lo = 150.0; hi = 176.0; fy = 151.0 })
            birds.clear()
            return
        }
        if (place == "studyroom") {
            // the reading room: someone wanders with a book, someone browses the shelves, the pet naps on its cushion
            val (r, _) = C.ramp[1]
            actors.add(Actor("ground", C.sit.first, Pose(tool = "book"), x = 30.0, dir = 1, sp = .004, st = "walk", t = 1200.0).apply { lo = 14.0; hi = 70.0; fy = 222.0 })
            actors.add(Actor("ground", r, Pose(tool = "book"), x = 150.0, dir = -1, sp = .005, st = "walk", t = 2600.0).apply { lo = 118.0; hi = 176.0; fy = 223.0 })
            actors.add(Actor("pet", pet = C.pet, x = 88.0, dir = 1, sp = .01, st = "sit", t = 5000.0).apply { lo = 84.0; hi = 92.0; fy = 217.0 })
            birds.clear()
            return
        }
        if (place != "tower") {
            // a few people about the place: one busy at it, one strolling, the pet, passers-by
            if (place == "kiln") {
                val (r, o) = C.ramp[0]
                actors.add(Actor("ground", r, o, x = 40.0, dir = 1, sp = .006, st = "walk", t = 1500.0).apply { lo = 14.0; hi = 70.0 })
                actors.add(Actor("ground", C.mason, Pose(tool = "brick"), x = 150.0, dir = -1, sp = .005, st = "walk", t = 3200.0).apply { lo = 138.0; hi = 180.0 })
            } else {
                val (r, o) = C.ramp[1]
                actors.add(Actor("ground", r, o, x = 150.0, dir = -1, sp = .005, st = "walk", t = 2500.0).apply { lo = 132.0; hi = 182.0 })
                actors.add(Actor("ground", C.sit.first, Pose(tool = C.sit.second), x = 40.0, dir = 1, sp = .004, st = "walk", t = 900.0).apply { lo = 14.0; hi = 60.0 })
            }
            actors.add(Actor("pet", pet = C.pet, x = 60.0, dir = 1, sp = .012, st = "sit", t = 1800.0))
            C.walk.forEachIndexed { i, r -> actors.add(Actor("visit", r, x = if (i > 0) 210.0 else -14.0, dir = if (i > 0) -1 else 1, sp = if (i > 0) .017 else .009, st = "walk", t = 9e9)) }
            birds.clear()
            for (i in 0..2) birds.add(Bird(30.0 + i * 13, 74.0 + (i % 2) * 8, .011 + i * .001))
            return
        }
        var n = 0
        for (f in 1..st.n) if (cnt(f) >= 6) {
            val R = rad(f)
            for (k in 0 until 2) {
                val (r, o) = C.ramp[n++ % 4]
                actors.add(Actor("ramp", r, o, x = CX - R + 12 + ((f * 41 + k * (R + 9)) % (2 * R - 26)), dir = if ((f + k) % 2 == 1) 1 else -1,
                    sp = if (r == "kimono" || r == "gent") .0055 else .0085, st = "walk", t = 500.0 + n * 700, f = f))
            }
        }
        actors.add(Actor("mason", C.mason, dir = 1, t = 0.0))
        actors.add(Actor("ham", C.mason, dir = -1, t = 900.0))
        actors.add(Actor("sit", C.sit.first, Pose(tool = C.sit.second), dir = 1))
        actors.add(Actor("ground", C.ground.first, if (C.ground.second != null) Pose(tool = C.ground.second) else Pose(), x = 140.0, dir = -1, sp = .006, st = "walk", t = 2500.0))
        actors.add(Actor("pet", pet = C.pet, x = 52.0, dir = 1, sp = .012, st = "sit", t = 1800.0))
        C.walk.forEachIndexed { i, r -> actors.add(Actor("visit", r, x = if (i > 0) 210.0 else -14.0, dir = if (i > 0) -1 else 1, sp = if (i > 0) .017 else .009, st = "walk", t = 9e9)) }
        birds.clear()
        for (i in 0..2) birds.add(Bird(30.0 + i * 13, 74.0 + (i % 2) * 8, .011 + i * .001))
    }

    private fun rampY(f: Int, x: Double): Double {
        val R = rad(f); val u = ((x + .5 - CX) / R).coerceIn(-.999, .999)
        return topOf(f) + 34 - floor((asin(u) + 1) * 12) - 4
    }

    // ---------- drawing primitives ----------
    private lateinit var g: Canvas
    private val paint = Paint().apply { isAntiAlias = false }
    private val bpaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false }
    private val srcR = Rect(); private val dstR = RectF()

    private fun rect(x: Double, y: Double, w: Double, h: Double, c: Int) { paint.color = c; g.drawRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), paint) }
    private fun R_(x: Double, y: Double, w: Double, h: Double, c: Int) = rect(h5(x), h5(y), w, h, c)
    private fun fpx(x: Double, y: Double, w: Double, h: Double, c: Int) = rect(floor(x * 2 + .5) / 2, floor(y * 2 + .5) / 2, w / 2, h / 2, c)
    private fun draw(b: Bitmap, sx: Int, sy: Int, sw: Int, sh: Int, dx: Double, dy: Double, dw: Double, dh: Double) {
        srcR.set(sx, sy, sx + sw, sy + sh); dstR.set(dx.toFloat(), dy.toFloat(), (dx + dw).toFloat(), (dy + dh).toFloat())
        g.drawBitmap(b, srcR, dstR, bpaint)
    }
    private fun draw(b: Bitmap, dx: Double, dy: Double, dw: Double, dh: Double) = draw(b, 0, 0, b.width, b.height, dx, dy, dw, dh)
    private fun blit(b: Bitmap, x0: Double, y0: Double, flip: Boolean, ox: Double) {
        val x = h5(x0); val y = h5(y0); val w = b.width / 2.0; val h = b.height / 2.0
        if (!flip) { draw(b, x, y, w, h); return }
        g.save(); g.scale(-1f, 1f, (x + ox + .25).toFloat(), 0f); draw(b, x, y, w, h); g.restore()
    }

    // ---------- particles ----------
    private fun puff(x: Double, y: Double, n: Int = 8, c: Int = hc("#FFFFFF"), sp: Double = 1.0) {
        repeat(n) {
            parts.add(Part(x + (rnd.nextDouble() - .5) * 6, y, (rnd.nextDouble() - .5) * .05 * sp, -.008 - rnd.nextDouble() * .025 * sp, .00004,
                350 + rnd.nextDouble() * 350, c, s = if (rnd.nextDouble() < .4) 1.5 else if (rnd.nextDouble() < .5) 1.0 else .5))
        }
    }
    private fun emit(x: Double, y: Double, spr: String, c: Int, vx: Double = 0.0, vy: Double = -.02, l: Double = 900.0) =
        parts.add(Part(x, y, vx, vy, 0.0, l, c, spr = spr))

    private fun stepParts(dt: Double) {
        var i = parts.size - 1
        val white = hc("#FFFFFF")
        while (i >= 0) {
            val p = parts[i]
            p.x += p.vx * dt; p.y += p.vy * dt; p.vy += p.g * dt; p.l -= dt
            val fl = p.floor
            if (fl != null && p.y > fl) { p.y = fl; p.vy *= -.45; p.vx *= .6; if (abs(p.vy) < .02) p.vy = 0.0 }
            if (p.l <= 0) { parts.removeAt(i); i--; continue }
            val spr = p.spr
            if (spr != null) {
                val sw = if (p.sway) floor(sin(p.l / 200) * 2 + .5) else 0.0
                val dkC = dkc(p.c, .4)
                SPR[spr]!!.forEachIndexed { j, r -> r.forEachIndexed { k, ch ->
                    when (ch) {
                        'k' -> fpx(p.x + k / 2.0 + sw, p.y + j / 2.0, 1.0, 1.0, p.c)
                        'w' -> fpx(p.x + k / 2.0 + sw, p.y + j / 2.0, 1.0, 1.0, white)
                        'd' -> fpx(p.x + k / 2.0 + sw, p.y + j / 2.0, 1.0, 1.0, dkC)
                    }
                } }
            } else {
                R_(p.x, p.y, p.s, if (p.s2 > 0) p.s2 else p.s, p.c)
                if (p.s > 1) fpx(p.x, p.y, p.s * 2, 1.0, white)
            }
            i--
        }
    }

    // ---------- actors ----------
    private fun actorPos(a: Actor) {
        a.fy?.let { a.y = it + cam; return }
        val f = cur; val M = topFloor(); val R = rad(f); val inner = f < M; val k = cnt(f)
        val y = if (inner) topOf(f) + FH - 3 else topOf(f) + FH - 6 * k
        when (a.k) {
            "mason" -> { a.x = if (inner) CX - R - 12 else CX - R + 20; a.y = y }
            "ham" -> { a.x = if (inner) CX + R + 12 else CX + R - 18; a.y = y }
            "sit" -> { a.x = CX + rad(M) + 17; a.y = topOf(M) + 4 }
            "ground" -> a.y = G + cam + 18
            "pet" -> a.y = G + cam + 25
            "visit" -> a.y = G + cam + (if (a.role == "kid") 21 else 14)
            "ramp" -> a.y = rampY(a.f, a.x)
        }
    }

    /** Another figure stands in the way, in the same lane, just ahead: turn round instead of walking through. */
    private fun blocked(a: Actor): Boolean {
        for (b in actors) {
            if (b === a) continue
            val same = when (a.k) {
                "ramp" -> b.k == "ramp" && b.f == a.f
                "ground", "visit", "pet" -> (b.k == "ground" || b.k == "visit" || b.k == "pet") && abs(b.y - a.y) < 8
                else -> false
            }
            if (!same) continue
            val dx = b.x - a.x
            if (abs(dx) < 12 && (dx * a.dir) > 0) return true
        }
        return false
    }

    private fun drawActor(a: Actor, dt: Double, wh: Double) {
        actorPos(a)
        if (a.y < -20 || a.y > wh + 40) return
        val pal = BR[st.lang]!!
        val now = now
        var leg = a.o.leg; var sit = a.o.sit; var bob = a.o.bob; var tw = a.o.tw; var tool = a.o.tool; var load = a.o.load
        var aa = a.o.a; var bb = a.o.b; var nod = a.o.nod; var front = a.o.front; var happy = a.o.happy; val blink: Boolean
        var mouth = a.o.mouth; var spin = a.o.spin
        var dir = a.dir; var dy = 0.0
        val fr = floor(now / 130).toInt()
        a.t -= dt
        val bl = ((now + a.x * 97) % 3100) < 130
        a.r?.let { r -> if (now - r.t > r.len) { a.r = null; a.t = 1200.0 } }
        val pet = a.pet
        if (pet != null) {
            var f = "sit" + (floor(now / 420).toInt() % 2)
            val h = a.r != null
            val r = a.r
            if (r != null) { val t = now - r.t; dy = -abs(sin(t / 170)) * 7 * (if (t < 1100) 1 else 0); f = "w" + (fr % 2) }
            else if (a.st == "walk") {
                if (blocked(a)) a.dir = -a.dir
                a.x += a.dir * a.sp * dt; f = "w" + (fr % 2)
                if (a.x > (if (a.fy != null) a.hi else 178.0)) a.dir = -1; if (a.x < (if (a.fy != null) a.lo else 16.0)) a.dir = 1
                if (a.t < 0) { a.st = "sit"; a.t = 1800 + rnd.nextDouble() * 2600 }
            } else if (a.t < 0) { a.st = "walk"; a.t = 1600 + rnd.nextDouble() * 2600; a.dir = if (rnd.nextDouble() < .5) -1 else 1 }
            R_(a.x - 6, a.y + .5, 13.0, 1.0, SHADOW)
            blit(People.animal(pet, f, h), a.x - 12, a.y - 17 + dy, a.dir < 0, 12.0)
            return
        }
        val r = a.r
        if (r != null) {
            val t = now - r.t
            happy = true; front = true
            if (t < 420) { dy = -sin(t / 420 * PI) * 8; aa = 6f to -13f; bb = -5f to -13f; leg = 1; tool = null }
            else when (a.role) {
                "flam" -> { spin = true; tw = fr % 4; dir = if (fr % 2 == 1) 1 else -1; aa = 5f to -14f; bb = -5f to -4f; tool = null; front = false
                    if (fr != a.lf && rnd.nextDouble() < .6) emit(a.x + rnd.nextDouble() * 16 - 8, a.y - 12, "petal", hc("#FF4F5E"), (rnd.nextDouble() - .5) * .03, -.01, 700.0) }
                "guard" -> { aa = 4f to -13f; happy = false; front = true }
                "guit" -> { sit = fr % 2; bob = fr % 2; happy = true; aa = 2f to (-5f + fr % 2)
                    if (fr % 3 == 0 && fr != a.lf) emit(a.x + 4, a.y - 18, "note", listOf(hc("#3B2340"), hc("#E2473F"), hc("#2F7FC4"))[(fr % 9) / 3], .012, -.022, 900.0) }
                "kimono" -> { nod = if (t < 1100) 2 else 0; front = false; tw = fr % 5
                    if (fr % 2 == 1 && fr != a.lf) emit(a.x + rnd.nextDouble() * 18 - 9, a.y - 20, "petal", hc("#FFB2CC"), (rnd.nextDouble() - .5) * .02, .008, 900.0) }
                "gent", "lady", "tea" -> { nod = if (t > 600 && t < 1000) 1 else 0; tw = fr % 2; mouth = fr % 2 == 1 }
                "sweeper" -> { tw = fr % 3; front = false; if (fr != a.lf) puff(a.x + dir * 7, a.y - 1, 1, hc("#FFB2CC")) }
                else -> if (a.o.load > 0) {
                    front = false; happy = false; load = a.o.load - 1; nod = if (t < 1100) 2 else 0; aa = 5f to (if (t < 1100) -1f else -6f)
                    if (t > 1100) tool = "brick"
                    if (t < 1100 && fr % 3 == 0 && fr != a.lf) emit(a.x + 2, a.y - 21, "sweat", hc("#7FD4F0"), .012, -.012, 400.0)
                } else { aa = if (fr % 2 == 1) 6f to -14f else 6f to -11f; mouth = fr % 4 < 2 }
            }
            if (a.k == "sit" && t < 420) dy *= .4
            a.lf = fr
        } else if (a.k == "ramp" || a.k == "ground") {
            val R = if (a.k == "ramp") rad(a.f) else 0.0
            val lo = if (a.k == "ramp") CX - R + 9 else a.lo; val hi = if (a.k == "ramp") CX + R - 9 else a.hi
            if (a.st == "walk") {
                if (blocked(a)) a.dir = -a.dir
                a.x += a.dir * a.sp * dt; leg = fr % 4; bob = fr % 2; tw = fr % (if (tool == "parasol") 5 else 4)
                if (a.role == "guard") { leg = floor(now / 190).toInt() % 4; aa = if (leg % 2 == 1) 4f to -7f else 3f to -4f }
                if (a.x > hi) a.dir = -1; if (a.x < lo) a.dir = 1
                if (a.role == "kimono" || a.role == "flam") bob = 0
                if (a.t < 0) { a.st = if (a.role == "flam") "dance" else listOf("wipe", "look", "wave", "rest")[rnd.nextInt(4)]; a.t = if (a.role == "flam") 2600.0 else 1300 + rnd.nextDouble() * 900 }
                if (load > 0 && fr % 8 == 0 && fr != a.lf) puff(a.x - a.dir * 3, a.y, 1, hc("#FFF3D6"), .4)
            } else {
                if (a.st == "wipe") { aa = 2f to (if (fr % 2 == 1) -13f else -12f); tool = null; if (fr % 6 == 0 && fr != a.lf) emit(a.x + 2, a.y - 20, "sweat", hc("#7FD4F0"), .01, -.01, 350.0) }
                if (a.st == "look") dir = if (floor(now / 420).toInt() % 2 == 1) 1 else -1
                if (a.st == "wave") { front = true; aa = if (fr % 2 == 1) 6f to -14f else 6f to -11f; if (tool != "parasol") tool = null else tw = 0 }
                if (a.st == "dance") { val b = floor(now / 240).toInt(); tw = b % 4; aa = if (b % 2 == 1) 5f to -14f else 5f to -6f; bb = if (b % 2 == 1) -5f to -6f else -5f to -14f; dir = if (b % 8 < 4) 1 else -1; tool = null }
                if (a.role == "sweeper") { tw = floor(now / 260).toInt() % 3; dir = a.dir; tool = "broom"; aa = null; if (fr % 5 == 0 && fr != a.lf) puff(a.x + dir * 8, a.y - 1, 1, hc("#FFB2CC"), .6) }
                if (a.t < 0) { a.st = "walk"; a.t = 2500 + rnd.nextDouble() * 4000; if (rnd.nextDouble() < .4) a.dir *= -1 }
            }
            a.lf = fr
        } else if (a.k == "visit") {
            if (blocked(a) && a.x > 0 && a.x < 195) a.dir = -a.dir
            a.x += a.dir * a.sp * dt; leg = floor(now / (if (a.role == "kid") 95.0 else 150.0)).toInt() % 4
            bob = if (a.role == "kid") leg % 2 else 0; tw = fr % 4
            if (a.role == "kid") aa = if (leg % 2 == 1) 4f to -7f else 2f to -5f
            if (a.x > 214 || a.x < -18) { a.dir *= -1; a.x = a.x.coerceIn(-18.0, 214.0) }
            a.lf = fr
        } else if (a.k == "teacher") {
            // talking: points at the board, mouth moving; otherwise rests the pointer and nods now and then
            dir = 1; tool = "pointer"
            if (now < talkUntil) {
                val b = floor(now / 520).toInt()
                aa = if (b % 3 == 0) 5f to -9f else 6f to -13f; mouth = fr % 3 != 0; nod = if (b % 5 == 4) 1 else 0
            } else {
                aa = 4f to -6f; nod = if (floor(now / 2600).toInt() % 4 == 3) 1 else 0
            }
            if (cheer > 0) { front = true; happy = true; aa = 6f to -13f; bb = -5f to -13f; tool = null; dy = -(fr % 2) * 2.0 }
        } else if (a.k == "mason") {
            if (cheer > 0) { front = true; happy = true; aa = 6f to -13f; bb = -5f to -13f; dy = -(fr % 2) * 2.0 }
            else if (worry > 0) { front = true; aa = 2f to -14f; nod = 1; tool = null; if (fr % 5 == 0 && fr != a.lf) emit(a.x + 5, a.y - 26, "sweat", hc("#7FD4F0"), .01, -.01, 400.0); a.lf = fr }
            else {
                var t = (now + a.t) % MLEN
                for (kf in MASON) {
                    if (t < kf.d) { val p = kf.o; aa = p.a; bb = p.b ?: bb; nod = p.nod; tool = p.tool; tw = p.tw; bob = p.bob; front = p.front; dir = kf.s; break }
                    t -= kf.d
                }
            }
        } else if (a.k == "ham") {
            val c = floor(now / 150).toInt() % 14
            if (cheer > 0) { front = true; happy = true; aa = 6f to -13f; bb = -5f to -13f; dy = -((fr + 1) % 2) * 2.0 }
            else if (worry > 0) { front = true; aa = 3f to -6f; bb = -3f to -5f; dir = -1 }
            else if (c < 10) { val up = c % 2; tool = "hammer"; tw = up; aa = if (up == 1) 4f to -9f else 4f to -3f; nod = if (up == 1) 0 else 1; if (up == 0 && c != a.lf) puff(a.x + dir * 8, a.y - 2, 2, hc("#FFE27A"), .7) }
            else { aa = 3f to -6f; bb = -3f to -5f; dir = if (c < 12) 1 else -1 }
            a.lf = c
        } else if (a.k == "sit") {
            sit = floor(now / 520).toInt() % 2; tw = floor(now / 300).toInt() % 4
            if (a.role == "guit") {
                aa = 2f to (if (floor(now / 170).toInt() % 2 == 1) -4f else -5f); nod = floor(now / 340).toInt() % 2
                val n = floor(now / 1400).toLong()
                if (n != a.ln) { a.ln = n; emit(a.x + 3, a.y - 18, "note", hc("#3B2340"), .006, -.014, 900.0) }
            } else { val s = floor(now / 600).toInt() % 6; aa = if (s > 3) 3f to -10f else 4f to -6f }
        }
        blink = !happy && bl
        val pose = Pose(leg = leg, sit = sit, bob = bob, tw = tw, tool = tool, load = load, bc = pal[1], bl = pal[0], a = aa, b = bb,
            nod = nod, front = front, happy = happy, blink = blink, mouth = mouth, spin = spin)
        if (a.k == "ground") { val sx = h5(a.x - 7); val sy = h5(a.y + .5); rect(sx, sy, 14.0, 1.0, SHADOW); rect(sx + 1.5, sy + 1, 11.0, .5, SHADOW) }
        blit(People.person(a.role, pose), a.x - 19, a.y - 33 + dy, dir < 0, 19.0)
    }

    private val SHADOW = (0x38 shl 24) or 0x3C285A

    private fun poke(a: Actor) {
        val r = a.r
        if (r != null && now - r.t < 500) return
        a.r = React(now, if (a.role == "flam" || a.role == "guit") 2300.0 else 1700.0)
        emit(a.x - 1, a.y - 24, "bang", hc("#E2473F"), 0.0, -.004, 420.0)
        if (a.pet != null) { a.r!!.len = 1300.0; for (i in 0 until 3) emit(a.x + i * 6 - 6, a.y - 16, "heart", hc("#FF6F91"), (i - 1) * .01, -.02 - .006 * i, 900.0) }
        if (a.o.load > 0) parts.add(Part(a.x - a.dir * 6, a.y - 14, -a.dir * .02, -.06, .0003, 1500.0, BR[st.lang]!![1], s = 4.0, s2 = 2.0, floor = a.y - 2))
    }

    // ---------- scene ----------
    private fun drawSky(l: String, ox: Double) {
        val y = -h5(68 - cam * .35)
        draw(img("w_sky_$l"), ox, y, 195.0, 490.0)
        if (l == "es") for ((x, yy, r) in listOf(Triple(24.0, 299.0, 12), Triple(54.0, 300.5, 10), Triple(168.0, 290.0, 13))) {
            val a = now / 900 + x
            for (k in 0 until 4) {
                val c = cos(a + k * PI / 2); val s = sin(a + k * PI / 2)
                for (q in 0..r * 2) {
                    val X = ox + x + c * q / 2; val Y = yy + y + s * q / 2
                    if (q > 6) for (z in 1 until 6) fpx(X - s * z / 2, Y + c * z / 2, 1.0, 1.0, if (z == 5 || q == 7 || q == r * 2) MILL[0] else if (q % 5 == 0 || z == 3) MILL[1] else MILL[2])
                    fpx(X, Y, 2.0, 2.0, MILL[3])
                }
            }
        }
        for ((i, x, yy, v) in listOf(Quad(0, 20.0, 34.0, .0016), Quad(1, 120.0, 70.0, .0024), Quad(2, 60.0, 16.0, .003))) {
            val b = img("w_cloud_$i")
            val X = ((x + now * v + 64) % 262) - 64
            draw(b, h5(X + ox), h5(yy + cam * .2 + (if (l == "en") 10 else 0)), b.width / 2.0, 28.0)
        }
        if (l == "en") for ((i, x, yy, v) in listOf(Quad(0, 90.0, 52.0, .002), Quad(1, 10.0, 24.0, .0026))) {
            val b = img("w_cloud_$i")
            draw(b, h5(((x + now * v + 64) % 262) - 64 + ox), h5(yy + cam * .2), b.width / 2.0, 28.0)
        }
    }
    private data class Quad(val i: Int, val x: Double, val y: Double, val v: Double)
    private val MILL = listOf(hc("#8A7A9A"), hc("#C8D4EC"), hc("#FFFFFF"), hc("#8A5638"))

    private fun cell(l: String, kind: Int, f: Int, y: Double) = draw(img("w_floors_$l"), 390 * kind, 120 * (f - 1), 390, 120, 0.0, y - CTOP, 195.0, CELL)

    private class TowerGeo(val M: Int, val by: Double, val xl: Double, val xr: Double)

    private fun drawTower(): TowerGeo {
        val l = st.lang
        val M = topFloor(); val my = topOf(M); val R = rad(M); val pal = BR[l]!!
        val by = my - 56; val xl = CX - R - 8; val xr = CX + R + 7
        // scaffold behind the tower
        for (x in doubleArrayOf(xl, xr)) {
            val h = my + FH - by + 30
            R_(x - 1, by, 3.5, h, w("#7A4632")); R_(x - .5, by, 2.5, h, w("#D89A5E")); R_(x - .5, by, .5, h, w("#FFE0AC")); R_(x + 1.5, by, .5, h, w("#A8703E"))
            var y = by + 4
            while (y < my + FH + 30) { R_(x - 1.5, y, 4.5, 3.0, w("#7A5A48")); R_(x - 1, y + .5, 3.5, 2.0, w("#F6E2B0")); R_(x - 1, y + 1.5, 3.5, .5, w("#D4B070")); y += 14 }
        }
        plank(xr - 2, my + 4, 26.0)
        var q = 0.0
        while (q < 9) { fpx(xr + 1 + q, my + 16 - q, 3.0, 2.0, w("#A8703E")); q += .5 }
        val an = anim
        for (f in M downTo 1) {
            val y = topOf(f)
            if (y > 470 || y < -70) continue
            val k = cnt(f)
            if (k >= 6 && !(an != null && an.f == f && !an.sealed)) {
                cell(l, 0, f, y)
                if (l == "en" && f % 4 == 3) {
                    val cal = java.util.Calendar.getInstance()
                    val hh = ((cal.get(java.util.Calendar.HOUR_OF_DAY) % 12) + cal.get(java.util.Calendar.MINUTE) / 60.0) / 12 * 6.283
                    val mm = cal.get(java.util.Calendar.MINUTE) / 60.0 * 6.283
                    for (i in 0 until 16) fpx(CX + sin(mm) * i / 2, y + 19 - cos(mm) * i / 2, 2.0, 2.0, hc("#4A2C48"))
                    for (i in 0 until 10) fpx(CX - .5 + sin(hh) * i / 2, y + 18.5 - cos(hh) * i / 2, 3.0, 3.0, hc("#E8483F"))
                    fpx(CX - 1, y + 18, 5.0, 5.0, hc("#FFCF45"))
                }
            } else {
                cell(l, 2, f, y)
                val qq = if (an != null && an.f == f && an.land > 0) an.k else k
                if (qq > 0) draw(img("w_floors_$l"), 390, ((CELL * (f - 1) + CTOP + FH - 6 * qq) * 2).toInt(), 390, 12 * qq, 0.0, y + FH - 6 * qq, 195.0, 6.0 * qq)
                if (an != null && an.f == f && an.land > 0) {
                    val wd = min(1.0, (now - an.land) / 620) * (2 * rad(f) + 8)
                    val x0 = max(0.0, h5(an.lx - wd)); val x1 = min(195.0, h5(an.lx + wd)); val yy = y + FH - 6 * (an.k + 1)
                    if (x1 > x0) {
                        draw(img("w_floors_$l"), (390 + x0 * 2).toInt(), ((CELL * (f - 1) + CTOP + FH - 6 * (an.k + 1)) * 2).toInt(), ((x1 - x0) * 2).toInt(), 12, x0, yy, x1 - x0, 6.0)
                        for ((e, s) in listOf(x0 to -1, x1 to 1)) if (abs(e - CX) < rad(f)) stack(if (s < 0) e - 2 else e - 12, yy - 5, 14.0, 1, pal)
                    }
                }
                val bd = build
                if (bd != null && f == cur && an == null && k < 6 && bd.first !in (done.getOrNull(f - 1) ?: emptySet<Int>()) && bd.second > 0) {
                    // this lesson's course, laid from the middle outwards as the lesson goes on
                    val wd = bd.second.coerceIn(0.0, 1.0) * (rad(f) + 4)
                    val x0 = max(0.0, h5(CX - wd)); val x1 = min(195.0, h5(CX + wd)); val yy = y + FH - 6 * (k + 1)
                    if (x1 > x0) draw(img("w_floors_$l"), (390 + x0 * 2).toInt(), ((CELL * (f - 1) + CTOP + FH - 6 * (k + 1)) * 2).toInt(), ((x1 - x0) * 2).toInt(), 12, x0, yy, x1 - x0, 6.0)
                }
                val c = if (an != null && an.f == f && an.land > 0) an.k + 1 else k
                if (f == cur && c < 6 && an == null && trip == null && floor(now / 420).toInt() % 2 == 1) {
                    val yy = y + FH - 6 * (c + 1); val r = rad(f)
                    var x = CX - r + 3
                    val gold = hc("#FFE98A")
                    while (x < CX + r - 3) { fpx(x, yy, 4.0, 1.0, gold); fpx(x, yy + 5.5, 4.0, 1.0, gold); x += 4 }
                    fpx(CX - r + 2, yy, 1.0, 12.0, gold); fpx(CX + r - 2.5, yy, 1.0, 12.0, gold)
                }
            }
            drawCracks(f, y)
            val rp = repair
            if (rp != null && rp.f == f && rp.ci >= 0) {
                // the course under repair: a blinking gold frame, then a white flash when it is whole again
                val e = now - rp.t; val cy = y + FH - 6 * (rp.ci + 1); val r = rad(f)
                if (e < 2000 && floor(now / 210).toInt() % 2 == 0) {
                    val gold = hc("#FFE98A")
                    var x = CX - r + 2
                    while (x < CX + r - 2) { fpx(x, cy - .5, 4.0, 1.0, gold); fpx(x, cy + 6, 4.0, 1.0, gold); x += 3 }
                    fpx(CX - r + 1.5, cy - .5, 1.0, 14.0, gold); fpx(CX + r - 2, cy - .5, 1.0, 14.0, gold)
                }
                if (e in 2000.0..2600.0) { val a = ((1 - (e - 2000) / 600) * .85 * 255).toInt(); R_(CX - r, cy, 2 * r, 6.0, (a shl 24) or 0xFFF6D0) }
            }
            val fl = flash
            if (fl != null && fl.first == f) {
                val t = now - fl.second
                if (t < 500) { val c = (((1 - t / 500) * .9 * 255).toInt() shl 24) or 0xFFFFFF; R_(CX - rad(f), y, 2 * rad(f), FH, c) } else flash = null
            }
        }
        // stone tiers of the finished stages and the foundation with the door
        val tiers = st.tiers
        for (i in tiers - 1 downTo 0) {
            val ty = stackTop(i + 1) + cam
            if (ty < 480 && ty > -30) draw(img("w_tier_$l"), 0.0, h5(ty), 195.0, 12.0)
        }
        draw(img("w_base_$l"), 0.0, h5(G - 16 + cam), 195.0, 24.0)
        return TowerGeo(M, by, xl, xr)
    }

    private fun crackY(f: Int, s: Int): Double? {
        val ci = (done.getOrNull(f - 1) ?: return null).sorted().indexOf(s)
        return if (ci < 0) null else topOf(f) + FH - 6 * (ci + 1)
    }
    private fun crackXs(f: Int, s: Int): List<Double> {
        val R = rad(f); val h = Math.floorMod(f * 7919 + s * 131 + st.tiers * 17, 997)
        return listOf(h5(CX - R * .62 + h % 19), h5(CX + R * .12 + (h / 19) % 17))
    }
    private val CRACK = listOf(0, 1, 1, 0, -1, 0, 1, 1, 0, 0, 1, 1)

    /** Cracked lessons: dark zigzag cracks through their course of bricks; a crack under repair closes from the top. */
    private fun drawCracks(f: Int, y: Double) {
        val cr = cracks.getOrNull(f - 1) ?: return
        if (cr.isEmpty()) return
        val dark = hc("#3A1A3E"); val lite = hc("#FFE6C8"); val mortar = hc("#F6E2B0")
        val rp = repair
        for (s in cr) {
            val cy = crackY(f, s) ?: continue
            val k = if (rp != null && rp.f == f && rp.les == s) ((now - rp.t - 700) / 1300).coerceIn(0.0, 1.0) else 0.0
            val from = (k * 12).toInt()
            for ((n, x) in crackXs(f, s).withIndex()) {
                for (j in 0 until 12) {
                    val xx = x + CRACK[(j + n * 5) % 12] / 2.0
                    if (j < from) { fpx(xx, cy + j / 2.0, 2.0, 1.0, mortar); continue }
                    fpx(xx - .5, cy + j / 2.0, 3.0, 1.0, dark); fpx(xx + 1, cy + j / 2.0, 1.0, 1.0, lite)
                    if (j == 4 && from <= 4) { fpx(xx - 2, cy + 2, 3.0, 1.0, dark); fpx(xx - 3, cy + 2.5, 2.0, 1.0, dark); fpx(xx - 3.5, cy + 3, 1.0, 1.0, dark) }
                    if (j == 8 && from <= 8) { fpx(xx + 1.5, cy + 4, 2.0, 1.0, dark); fpx(xx + 2.5, cy + 4.5, 1.0, 1.0, dark) }
                }
            }
        }
    }

    private fun drawCrane(T: TowerGeo) {
        val l = st.lang; val pal = BR[l]!!
        val by = T.by; val xl = T.xl; val xr = T.xr
        plank(xl - 6, by - 1, xr - xl + 16)
        val home = CX + rad(T.M) - 16
        var tx = home; var hy = by + 24 + sin(now / 600); var carry = true
        val a = anim
        if (a != null) {
            val e = now - a.t; val inner = a.f < T.M
            val tgt = if (inner) CX - rad(a.f) - 14 else a.lx
            val ty = topOf(a.f) + FH - 6 * (a.k + 1) - 2
            fun ez(k: Double) = if (k < 0) 0.0 else if (k > 1) 1.0 else k * k * (3 - 2 * k)
            if (e < 650) { tx = home + (tgt - home) * ez(e / 650); if (!a.s1) { a.s1 = true; onSound("crane_lower") } }
            else if (e < 1250) { tx = tgt; val k = (e - 650) / 600; hy = by + 26 + (ty - by - 26) * k * k }
            else {
                carry = false
                if (inner && e < 1500) { val k = (e - 1250) / 250; val bx = tgt + (CX - rad(a.f) + 8 - tgt) * k; brick(bx - 8, ty - sin(k * 3.14) * 10, pal) }
                if (e >= (if (inner) 1500 else 1250) && a.land == 0.0) { a.land = now; landed(a) }
                val b = if (inner) 1500 else 1250
                if (e < b + 500) { tx = tgt; hy = ty + (by + 26 - ty) * max(0.0, (e - b) / 500) }
                else if (e < b + 1000) { tx = tgt + (home - tgt) * ez((e - b - 500) / 500); hy = by + 26 }
                if (a.land > 0 && now - a.land > 700 && !a.sealed) { a.sealed = true; commit(a) }
                if (e > b + 1050) { anim = null; carry = true; onLaid() }
            }
        }
        tx = h5(tx); hy = h5(hy)
        val ink = hc("#4A3E60"); val steel = hc("#DCE6F6")
        R_(tx - 4, by + 2.5, 9.0, 5.0, ink); R_(tx - 3.5, by + 3, 8.0, 4.0, hc("#F0584E")); R_(tx - 3.5, by + 3, 8.0, .5, hc("#FFB0A0")); R_(tx - 3.5, by + 6, 8.0, 1.0, hc("#B83A46"))
        for (q in intArrayOf(-2, 2)) { R_(tx + q - .5, by + 1.5, 2.0, 2.0, ink); fpx(tx + q, by + 2, 2.0, 2.0, steel) }
        val L = max(0.0, hy - by - 8)
        R_(tx, by + 7.5, 1.0, L, hc("#8A6A4A"))
        var q = 0.0
        while (q < L) { fpx(tx, by + 7.5 + q, 1.0, 2.0, hc("#F6E2B0")); q += 1.5 }
        R_(tx - 1.5, hy - 2, 4.0, 2.5, ink); R_(tx - 1, hy - 1.5, 3.0, 1.5, steel); R_(tx - 1, hy - .5, 3.0, .5, hc("#93AACE"))
        if (carry) {
            var z = 0.0
            while (z < 8) { fpx(tx - z, hy + z * .45, 1.0, 1.0, hc("#8A6A4A")); fpx(tx + .5 + z, hy + z * .45, 1.0, 1.0, hc("#8A6A4A")); z += .5 }
            brick(tx - 9 + (if (a != null) 0.0 else h5(sin(now / 620 + 1) * .8)), hy + 3.5, pal)
        }
    }

    /** a pallet of small bricks: rows of 5 px bricks like the wall */
    private fun stack(x0: Double, y0: Double, ww: Double, rows: Int, p: List<Int>) {
        val x = h5(x0); val y = h5(y0); val h = rows * 3 + 1.0
        R_(x, y, ww, h + 2, hc("#4A2C40"))
        for (j in 0 until rows) {
            val o = if (j % 2 == 1) -3.5 else 0.0
            var i = o
            while (i < ww - 1) {
                val a = max(x + .5, x + .5 + i); val b = min(x + ww - .5, x + .5 + i + 7)
                if (b - a >= 1) {
                    val yy = y + .5 + j * 3
                    R_(a, yy, b - a, 2.5, if (((j + i).toInt()) % 2 != 0) p[1] else mixc(p[1], p[2], .3)); R_(a, yy, b - a, .5, p[0]); R_(a, yy + 2, b - a, .5, p[2])
                }
                i += 7.5
            }
        }
        R_(x + .5, y + h, ww - 1, 1.5, w("#D89A5E")); R_(x + .5, y + h, ww - 1, .5, w("#FFE0AC"))
    }
    private fun brick(x: Double, y: Double, p: List<Int>) = stack(x, y, 18.0, 2, p)
    private fun plank(x0: Double, y0: Double, wd: Double) {
        val x = h5(x0); val y = h5(y0)
        R_(x, y, wd, 5.0, w("#7A4632")); R_(x + .5, y + .5, wd - 1, 4.0, w("#E0A666")); R_(x + .5, y + .5, wd - 1, .5, w("#FFE6B8"))
        R_(x + .5, y + 1, wd - 1, .5, w("#F4C88A")); R_(x + .5, y + 4, wd - 1, .5, w("#A8703E"))
        var i = 6.0
        while (i < wd - 4) {
            R_(x + i, y + 1, .5, 3.0, w("#A8703E")); fpx(x + i + 2, y + 2.5, 1.0, 1.0, w("#7A5040"))
            if (i + 13 < wd) { fpx(x + i + 12, y + 2.5, 1.0, 1.0, w("#7A5040")); R_(x + i + 4, y + 2.5, 6.0, .5, w("#CC9054")) }
            i += 17
        }
    }

    private fun ground(l: String, ox: Double, wh: Double) {
        draw(img("w_ground_$l"), ox, G - 34 + h5(cam), 195.0, 130.0)
        R_(ox, G + 96 + h5(cam), 195.0, max(200.0, wh), FILL[l]!!)
    }

    private fun isGround(a: Actor) = a.k == "ground" || a.k == "pet" || a.k == "visit"

    /** Renders one frame at time [t] (ms) into [bm] (390 x 2*worldHeight). */
    private var target: Bitmap? = null
    fun render(bm: Bitmap, t: Double) {
        if (target !== bm) { target = bm; g = Canvas(bm) }
        val wh = bm.height / 2.0
        val dt = if (lastNow < 0) 0.0 else min(50.0, t - lastNow)
        // the view of a place eases by real time (it may be drawn rarely); it starts where it should be
        val camDt = if (place == "tower") dt else if (lastNow < 0) 1e9 else t - lastNow
        lastNow = t; now = t
        val due = timers.filter { it.first <= t }
        if (due.isNotEmpty()) { timers.removeAll(due.toSet()); due.forEach { it.second() } }
        if (dragY == null || !dragMoved) cam += (camT - cam) * min(1.0, camDt / 140)
        if (abs(camT - cam) < .3) cam = camT
        val m = Matrix(); m.setScale(2f, 2f)
        if (shake > 0) m.postTranslate(0f, if (floor(now / 40).toInt() % 2 == 1) 2f else -2f)
        g.setMatrix(m)
        if (shake > 0) shake -= dt
        if (cheer > 0) cheer -= dt
        if (worry > 0) worry -= dt
        stepRepair()
        overlays.removeAll { it.kind != Overlay.HOLD && now - it.t > (if (it.kind == Overlay.SAY) 2300 else if (it.kind == Overlay.PLUS) 1200 else 2400) }
        if (trip != null) { drawTrip(wh); stepParts(dt); return }
        if (place == "kilnroom" || place == "studyroom" || place == "classroom") { drawRoom(dt, wh); stepParts(dt); return }
        drawSky(st.lang, 0.0)
        for (b in birds) {
            b.x += b.v * dt; b.y += b.vy * dt
            if (b.x > 206 || b.y < -12) { b.x = -10 - rnd.nextDouble() * 40; b.y = 60 + rnd.nextDouble() * 50; b.vy = 0.0; b.v = .011 }
            val r = BIRD[(floor(now / (if (b.vy != 0.0) 90.0 else 200.0) + b.y).toInt()) % 2]
            r.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> BC[ch]?.let { fpx(b.x + i / 2.0, b.y + j / 2.0 + sin(now / 400 + b.y) * 2, 1.0, 1.0, it) } } }
        }
        ground(st.lang, 0.0, wh)
        val T = if (place == "tower") drawTower() else null
        if (T == null) drawPlace(dt)
        for (a in actors) if (!isGround(a)) drawActor(a, dt, wh)
        // ground level: people, pets and props sorted by where their feet touch the ground
        val gy = G - 34 + h5(cam)
        val items = ArrayList<Triple<Double, Int, Any>>()
        for (a in actors) if (isGround(a)) { actorPos(a); items.add(Triple(a.y, 0, a)) }
        for (p in PROPS[st.lang]!!) items.add(Triple(gy + p[4] / 2.0, 1, p))
        items.sortWith(compareBy({ it.first }, { it.second }))
        val props = img("w_props_${st.lang}")
        for ((_, k, o) in items) {
            if (k == 1) { val p = o as IntArray; draw(props, p[0], p[1], p[2], p[3], p[0] / 2.0, gy + p[1] / 2.0, p[2] / 2.0, p[3] / 2.0) }
            else drawActor(o as Actor, dt, wh)
        }
        if (T != null) drawCrane(T)
        if (st.lang == "ja") { petT -= dt; if (petT < 0) { petT = 420.0; parts.add(Part(rnd.nextDouble() * 210, -4.0, -.008, .016, 0.0, 9000.0, if (rnd.nextDouble() < .5) hc("#FFB2CC") else hc("#FFE0EA"), spr = "petal", sway = true)) } }
        if (st.lang == "en") { petT -= dt; if (petT < 0) { petT = 900.0; parts.add(Part(rnd.nextDouble() * 210, -4.0, -.014, .02, 0.0, 8000.0, if (rnd.nextDouble() < .5) hc("#E8A23A") else hc("#B8C45A"), spr = "petal", sway = true)) } }
        stepParts(dt)
    }

    /** The place's building, standing on the ground where the tower would, with smoke / firelight for the kiln. */
    private var smokeT = 0.0
    private fun drawPlace(dt: Double) {
        val top = h5(G + 8 - 150 + cam)
        draw(img("p_${place}_${st.lang}"), 0.0, top, 195.0, 150.0)
        if (place == "kiln") {
            // flicker in the fire mouth, sparks and chimney smoke
            val r = Random(floor(now / 110).toLong())
            for (i in 0 until 18) {
                val x = 98.0 - 13 + r.nextDouble() * 26; val h = 2 + r.nextInt(7)
                for (j in 0 until h) fpx(x, top + 136 - j - r.nextInt(2) * .5, 1.0, 1.0, if (j < h / 3) hc("#FFF0B0") else if (j < h * 2 / 3) hc("#FFC24E") else hc("#F78A36"))
            }
            smokeT -= dt
            if (smokeT < 0) {
                smokeT = 380.0
                parts.add(Part(122.0 + rnd.nextDouble() * 6, top + 2, .004 + rnd.nextDouble() * .004, -.012, 0.0, 2600.0, hc("#E8DCEA"), s = 3.0, s2 = 2.5))
                if (rnd.nextDouble() < .5) parts.add(Part(96.0 + rnd.nextDouble() * 6, top + 110, (rnd.nextDouble() - .5) * .01, -.02, .00001, 900.0, hc("#FFD45A"), s = 1.0))
            }
        }
    }

    /** Inside the kiln shed: the room, the workbench below it, the fire, and the people on the floor. */
    private fun drawRoom(dt: Double, wh: Double) {
        val l = st.lang
        val top = h5(cam)
        val study = place == "studyroom"
        if (place == "classroom") {
            draw(img("c_room_$l"), 0.0, top, 195.0, 180.0)
            var yy = top + 180
            val floor = img("k_bench")
            while (yy < wh) { draw(floor, 0.0, yy, 195.0, 48.0); yy += 48 }
            val items = actors.sortedBy { actorPos(it); it.y }
            for (a in items) drawActor(a, dt, wh)
            return
        }
        val rh = if (study) 240.0 else 210.0
        draw(img(if (study) "s_room_$l" else "k_room_$l"), 0.0, top, 195.0, rh)
        var y = top + rh
        val bench = img(if (study) "s_desk" else "k_bench")
        while (y < wh) { draw(bench, 0.0, y, 195.0, 48.0); y += 48 }
        if (study) {
            // dust drifting in the sunbeam, steam off the tea on the desk
            smokeT -= dt
            if (smokeT < 0) {
                smokeT = 300.0
                val yy = 40 + rnd.nextDouble() * 160
                parts.add(Part(20 + (yy - 20) * .6 + rnd.nextDouble() * 50, top + yy, .002 + rnd.nextDouble() * .003, -.002, 0.0, 4200.0, hc("#FFFBE0"), s = 1.0))
                if (rnd.nextDouble() < .6) parts.add(Part(50.5 + rnd.nextDouble() * 2, top + 178, (rnd.nextDouble() - .5) * .004, -.008, 0.0, 1600.0, hc("#FFFFFF"), s = 1.0))
            }
            val items = actors.sortedBy { actorPos(it); it.y }
            for (a in items) drawActor(a, dt, wh)
            return
        }
        // flames licking up inside the mouth, sparks rising into the hood
        val r = Random(floor(now / 110).toLong())
        for (i in 0 until 22) {
            val x = 74.0 + r.nextDouble() * 44; val h = 4 + r.nextInt(16)
            for (j in 0 until h) fpx(x, top + 158 - j - r.nextInt(2) * .5, 1.0, 1.0, if (j < h / 3) hc("#FFF6C8") else if (j < h * 2 / 3) hc("#FFC24E") else hc("#F78A36"))
        }
        smokeT -= dt
        if (smokeT < 0) {
            smokeT = 260.0
            parts.add(Part(82.0 + rnd.nextDouble() * 28, top + 120, (rnd.nextDouble() - .5) * .008, -.03, .00002, 1300.0, hc(if (rnd.nextDouble() < .5) "#FFE27A" else "#FFB347"), s = 1.0))
        }
        val items = actors.sortedBy { actorPos(it); it.y }
        for (a in items) drawActor(a, dt, wh)
    }

    /** The teacher in the classroom talks (points at the board, mouth moving) for [ms]. */
    private var talkUntil = 0.0
    fun talk(ms: Double) { talkUntil = now + ms }

    /** The foreman (the mason on the storey) says something; it stays until replaced. */
    fun foremanSays(a: String, b: String) {
        overlays.removeAll { it.kind == Overlay.HOLD || it.kind == Overlay.SAY }
        val m = actors.firstOrNull { it.k == "mason" } ?: return
        actorPos(m)
        overlays.add(Overlay(Overlay.HOLD, a, b, m.x.toFloat(), (m.y - 30).toFloat(), now))
    }

    // ---------- laying, travelling ----------
    /** Lay lesson [les] into storey [f] (1-based) of the current stage. Returns false if it was already laid. */
    fun startLay(f: Int, les: Int): Boolean {
        cur = f; camT = camFor(f)
        val k = cnt(f)
        if (done.getOrNull(f - 1)?.contains(les) == true) { cheer = 1500.0; onSound("npc_cheer"); return false }
        anim = Anim(now, f, les, k, CX + (if (k % 2 == 1) -14 else 14))
        return true
    }

    /** Repair the crack of lesson [les] in storey [f]: the mortar closes it from the top, sparkles. False if not cracked. */
    fun startRepair(f: Int, les: Int): Boolean {
        if (cracks.getOrNull(f - 1)?.contains(les) != true) return false
        camT = camFor(f)
        repair = Repair(now, f, les, (done.getOrNull(f - 1) ?: return false).sorted().indexOf(les))
        return true
    }

    private fun stepRepair() {
        val r = repair ?: return
        val e = now - r.t
        val cy = crackY(r.f, r.les)
        if (e in 700.0..2000.0 && cy != null && now - r.lastPuff > 170) {
            r.lastPuff = now
            val j = ((e - 700) / 1300 * 6)
            for (x in crackXs(r.f, r.les)) puff(x + 1, cy + j, 2, hc("#FFF3D6"), .5)
            onSound("trowel")
        }
        if (e > 2000 && !r.fixed) {
            r.fixed = true
            cracks.getOrNull(r.f - 1)?.remove(r.les)
            onSound("repair"); cheer = 1600.0
            if (cy != null) {
                flash = null
                for (i in 0 until 10) emit(CX + (rnd.nextDouble() - .5) * 2 * rad(r.f), cy - 2 + rnd.nextDouble() * 4, "star", hc("#FFE98A"), (rnd.nextDouble() - .5) * .03, -.02 - rnd.nextDouble() * .02, 700 + rnd.nextDouble() * 400)
            }
            sign("修好了", "第 ${r.f} 层 · " + st.titles.getOrElse(r.f - 1) { "" })
        }
        if (e > 3200) { repair = null; onLaid() }
    }

    /** A lesson step was answered: the builders cheer (right) or scratch their heads (wrong). */
    fun react(ok: Boolean) {
        if (ok) {
            cheer = 1200.0; worry = 0.0
            val y = topOf(cur) + FH - 6 * (cnt(cur) + 1)
            for (i in 0 until 6) emit(CX + (rnd.nextDouble() - .5) * 70, y - 3, "star", hc("#FFE98A"), (rnd.nextDouble() - .5) * .03, -.025, 650.0)
        } else { worry = 1700.0; cheer = 0.0 }
    }

    private fun landed(a: Anim) {
        shake = 260.0; cheer = 1600.0; onSound("brick_lay")
        val y = topOf(a.f) + FH - 6 * a.k
        puff(a.lx - 8, y, 9); puff(a.lx + 8, y, 9)
        for (i in 1 until 5) timers.add(now + i * 130 to { onSound("trowel") })
        overlays.add(Overlay(Overlay.PLUS, "+1", "", (a.lx - 7).toFloat(), (y - 32).toFloat(), now))
    }

    private fun commit(a: Anim) {
        val d = done[a.f - 1]
        d.add(a.les)
        if (d.size >= 6) {
            flash = a.f to now; onSound("floor_done"); cheer = 3000.0; shake = 200.0; cast()
            val y = topOf(a.f)
            val cols = listOf("#F0584E", "#FFCF45", "#3E8AE0", "#5CC466", "#FF8AB4", "#FFFFFF").map(::hc)
            for (i in 0 until 46) parts.add(Part(CX + (rnd.nextDouble() - .5) * 90, y + 10, (rnd.nextDouble() - .5) * .12, -.06 - rnd.nextDouble() * .09, .00013, 1600 + rnd.nextDouble() * 900, cols[i % 6], s = 1.5))
            sign("第 ${a.f} 层封顶", st.titles.getOrElse(a.f - 1) { "" })
            timers.add(now + 2300 to { cur = nextFloor(); camT = camFor(cur) })
        } else onSound("lesson_done")
    }

    private fun nextFloor(): Int {
        for (f in cur..st.n) if (cnt(f) < 6) return f
        for (f in 1..st.n) if (cnt(f) < 6) return f
        return st.n
    }

    fun sign(a: String, b: String) { overlays.removeAll { it.kind == Overlay.SIGN }; overlays.add(Overlay(Overlay.SIGN, a, b, 0f, 0f, now)) }

    /** Language trip: the tower sinks, the land slides sideways, the new tower rises. */
    fun travel(to: Stage) {
        if (to.lang == st.lang || trip != null) return
        overlays.removeAll { it.kind == Overlay.SAY }
        onSound("door_close")
        trip = Trip(now, st, to)
        parts.clear()
        timers.add(now + 4000 to { if (trip != null) finishTrip() })
    }

    private fun swapLang() {
        val t = trip ?: return
        st = t.to; done = t.to.copyDone(); cracks = t.to.copyCracks(); cur = t.to.cur.coerceIn(1, max(1, t.to.n))
        cam = camFor(cur); camT = cam; cast()
        onSwap(t.to.lang)
    }

    private fun finishTrip() { val t = trip ?: return; if (t.p < 2) swapLang(); trip = null; cheer = 1600.0; greet() }
    private fun greet() { val (a, b) = HELLO[st.lang] ?: return; sign(a, b) }

    private fun drawTrip(wh: Double) {
        val t = trip ?: return
        val e = now - t.t
        fun q(v: Double) = floor(v / 3 + .5) * 3
        fun tower(drop: Double) {
            val y0 = G + floor(cam + .5)
            g.save(); g.clipRect(0f, -60f, 195f, (y0 + 2).toFloat()); g.translate(0f, floor(drop + .5).toFloat())
            val T = drawTower(); drawCrane(T)
            g.restore()
            val r = 70.0
            for (i in 0 until 3) if (rnd.nextDouble() < .5) parts.add(Part(CX - r + rnd.nextDouble() * 2 * r, y0 + 2, (rnd.nextDouble() - .5) * .05, -.03 - rnd.nextDouble() * .03, .0001, 380.0, if (rnd.nextDouble() < .5) hc("#FFFFFF") else hc("#E8D8B8"), s = 2.0))
        }
        val H = G + cam + 20
        if (e < 600) {
            val k = e / 600
            drawSky(t.from.lang, 0.0); ground(t.from.lang, 0.0, wh); tower(H * k * k); shake = 60.0
        } else if (e < 1350) {
            val k = (e - 600) / 750; val z = k * k * (3 - 2 * k); val x = q(195 * z)
            if (t.p < 1) { t.p = 1; onSound("page_turn") }
            g.save(); g.translate((-x).toFloat(), 0f); drawSky(t.from.lang, 0.0); ground(t.from.lang, 0.0, wh); g.restore()
            val c = cam
            val toGb = stackTop(t.to.tiers) + 1
            cam = max(0.0, 150 - (toGb - FH * t.to.cur.coerceIn(1, max(1, t.to.n))))
            g.save(); g.clipRect((195 - x).toFloat(), 0f, (195 + 1).toFloat(), wh.toFloat()); drawSky(t.to.lang, 195 - x); ground(t.to.lang, 195 - x, wh); g.restore()
            cam = c
            R_(194 - x, 0.0, 1.0, wh, hc("#FFFFFF"))
        } else {
            if (t.p < 2) { swapLang(); t.p = 2; onSound("lang_" + st.lang) }
            val k = (e - 1350) / 700
            drawSky(st.lang, 0.0); ground(st.lang, 0.0, wh)
            if (k < 1) { val z = 1 - (1 - k).pow(3); tower((G + cam + 20) * (1 - z)); shake = 60.0 }
            else {
                drawTower(); trip = null; onSound("brick_lay"); shake = 240.0; cheer = 1600.0
                puff(CX - 50, G + cam, 14); puff(CX + 50, G + cam, 14); greet()
            }
        }
    }

    // ---------- touch ----------
    private var dragY: Double? = null
    private var dragCam = 0.0
    private var dragMoved = false

    fun down(y: Double) { dragY = y; dragCam = cam; dragMoved = false }
    fun move(y: Double) {
        val y0 = dragY ?: return
        val d = y - y0
        if (abs(d) > 4) dragMoved = true
        if (dragMoved && !site && !busy) { overlays.removeAll { it.kind == Overlay.SAY }; cam = (dragCam + d).coerceIn(0.0, maxCam()); camT = cam }
    }
    /** Returns true if this was a tap (not a drag). */
    fun up(x: Double, y: Double): Boolean {
        val was = dragY; dragY = null
        if (was == null || dragMoved || trip != null) return false
        tap(x, y); return true
    }

    private fun tap(x: Double, y: Double) {
        var best: Actor? = null; var bd = 13.0
        for (a in actors) { val d = hypot(a.x - x, (a.y - 9 - y) * .8); if (d < bd) { bd = d; best = a } }
        val b = best
        if (b != null) {
            poke(b)
            val pet = b.pet
            val (s, zh) = if (pet != null) PETSAY[pet]!! else SAY[st.lang]!![sayI++ % 7]
            overlays.removeAll { it.kind == Overlay.SAY }
            overlays.add(Overlay(Overlay.SAY, s, zh, b.x.toFloat(), (b.y - 30).toFloat(), now))
            onSound(if (pet != null) "npc_jump" else "npc_hello")
                if (b.o.load > 0) timers.add(now + 250 to { onSound("npc_drop") })
            return
        }
        for (bd2 in birds) if (hypot(bd2.x - x, bd2.y - y) < 14) { birds.forEach { it.vy = -.05; it.v = .05 }; onSound("bird"); return }
        if (place != "tower") {
            if (place == "classroom") return
            val top = if (place == "kilnroom" || place == "studyroom") cam - 20 else G + 8 - 150 + cam
            if (y > top + 40 && y < top + 150 && abs(x - CX) < 60) { onSound("ui_brick"); sign(if (place == "kiln" || place == "kilnroom") "砖窑" else "书房", if (place == "kiln" || place == "kilnroom") "新词在这里烧成砖" else "读文章、查词的地方") }
            return
        }
        val M = topFloor()
        for (f in 1..M) {
            val t = topOf(f)
            if (y >= t && y < t + FH && abs(x - CX) < rad(f) + 4) {
                onSound("ui_brick"); overlays.removeAll { it.kind == Overlay.SAY }
                sign("第 $f 层  ${cnt(f)}/6", st.titles.getOrElse(f - 1) { "" })
                return
            }
        }
        val baseTop = G - 16 + cam
        if (y >= baseTop && y < baseTop + 24 && abs(x - CX) < 70) { onSound("door_open"); sign("塔门", "第 ${st.tiers + 1} 段") ; return }
        for (i in 0 until st.tiers) {
            val ty = stackTop(i + 1) + cam
            if (y >= ty && y < ty + 12 && abs(x - CX) < 70) { onSound("ui_brick"); sign("第 ${i + 1} 段", "已完工"); return }
        }
    }
}
