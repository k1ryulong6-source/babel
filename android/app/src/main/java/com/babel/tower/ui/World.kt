package com.babel.tower.ui

import android.annotation.SuppressLint
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.LightingColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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
import kotlin.math.sqrt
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
        /** the lawn far below the scene, in the evening shade (last row of w_ground) */
        val FILL = mapOf("ja" to 0xFF8A8A6A.toInt(), "es" to 0xFFC28E77.toInt(), "en" to 0xFF828766.toInt())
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
        /** A course goes down in pieces: two rows of [COLS], from the middle outwards, the lower row first. */
        private const val COLS = 13
        private const val PIECES = COLS * 2
        private val ORDER = (0 until COLS).sortedBy { abs(it - COLS / 2) * 2 + (if (it > COLS / 2) 1 else 0) }.let { o -> o.map { it + COLS } + o }
        private const val T_LAND = 1180.0; private const val T_BRICK = 1380.0; private const val GAP = 31.0; private const val HOP = 270.0
        private val T_GLEAM = T_BRICK + GAP * PIECES + HOP - 60
        private val GOLD = 0xFFFFD65A.toInt()
        private val FIRE = mapOf(
            "ja" to listOf(0xFFFF7FA8, 0xFFFFD36A, 0xFF9FE8FF, 0xFFFFB0D0), "es" to listOf(0xFFFFC23E, 0xFFFF5A4A, 0xFFFFE98A, 0xFFFF8A3C),
            "en" to listOf(0xFF8FB4FF, 0xFFFFFFFF, 0xFFFF6A6A, 0xFFFFD36A)).mapValues { (_, v) -> v.map { it.toInt() } }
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
    /** Speech bubbles stay below this height (world units from the top): the page's own bars are above it. */
    var ceiling = 32.0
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
    private class Repair(val t: Double, val f: Int, val les: Int, val ci: Int) { var fixed = false; var tick = 0.0; var y: Double? = null; var xs = listOf(0.0, 0.0) }
    private val R_START = 720.0; private val R_EACH = 620.0; private val R_DONE = R_START + 2 * R_EACH + 60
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
    ) {
        /** World units walked so far: the feet move by it, so they stay planted instead of sliding. */
        var way = 0.0
        fun walk(dt: Double) { x += dir * sp * dt; way += sp * dt }
        fun leg() = 1 + floor(way / 1.0).toInt() % 8
        var y = 0.0; var r: React? = null; var lf = -1; var ln = -1L; var lo = 118.0; var hi = 172.0; var fy: Double? = null }
    private val actors = ArrayList<Actor>()
    private class Bird(var x: Double, var y: Double, var v: Double, var vy: Double = 0.0)
    private val birds = ArrayList<Bird>()
    private class Anim(val t: Double, val f: Int, val les: Int, val k: Int, val lx: Double) { var s1 = false; var s2 = false; var landed = 0; var gleam = false; var sealed = false }
    /** A finished storey getting its facade: bricks, then the facade from the foot up, the eaves, the lights. */
    private class Reveal(val t: Double, val f: Int) { var step = 0 }
    private var reveal: Reveal? = null
    private class Spark(var x: Double, var y: Double, var vx: Double, var vy: Double, var l: Double, val l0: Double, val c: Int)
    private class Shell(val x: Double, val top: Double, val t: Double, val c: Int) { var burst = false }
    private val sparks = ArrayList<Spark>()
    private val shells = ArrayList<Shell>()
    /** when each piece of the lesson's course dropped into place */
    private val dropped = DoubleArray(PIECES) { -1.0 }
    private var anim: Anim? = null
    private class Trip(val t: Double, val from: Stage, val to: Stage) { var p = 0 }
    private var trip: Trip? = null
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

    val busy get() = anim != null || trip != null || repair != null || reveal != null

    fun set(s: Stage) {
        st = s; done = s.copyDone(); cracks = s.copyCracks(); cur = s.cur.coerceIn(1, max(1, s.n))
        cam = if (place == "tower") camFor(cur) else 0.0; camT = cam; cast()
        val b = build?.second ?: 0.0
        for (i in 0 until PIECES) dropped[i] = if (ORDER.indexOf(i) < (b * PIECES + .001).toInt()) -1e9 else -1.0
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
    private val shinePaint = Paint().apply { isFilterBitmap = false; isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN) }
    /** Adds light: the picture's brightness is screened over what is there. */
    private fun shine(b: Bitmap, sx: Int, sy: Int, sw: Int, sh: Int, dx: Double, dy: Double, dw: Double, dh: Double, a: Double) {
        if (a <= 0 || sw <= 0 || sh <= 0) return
        srcR.set(sx, sy, sx + sw, sy + sh); dstR.set(dx.toFloat(), dy.toFloat(), (dx + dw).toFloat(), (dy + dh).toFloat())
        shinePaint.alpha = (a.coerceIn(0.0, 1.0) * 255).toInt(); g.drawBitmap(b, srcR, dstR, shinePaint)
    }
    private fun ball(x: Double, y: Double, r: Double, a: Double) = img("w_ball").let { shine(it, 0, 0, it.width, it.height, h5(x - r), h5(y - r), 2 * r, 2 * r, a) }
    /** A flame's unrest: 0.8 .. 1 in a few steps, different for every [k]. */
    private fun flicker(k: Int): Double = .8 + .2 * floor((sin(now / 610 + k * 2.1) * .5 + sin(now / 173 + k * 5.3) * .3 + .8) / 1.6 * 5) / 5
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
            if (a.fy != null) R_(a.x - 6, a.y + .5, 13.0, 1.0, SHADOW) else for (j in 0 until 7) rect(h5(a.x - 6 + j * 1.5), h5(a.y - .5 + j * .5), 11.0, .5, SHADOW)
            blit(People.animal(pet, f, h), a.x - 12, a.y - 17 + dy, a.dir < 0, 12.0)
            return
        }
        val r = a.r
        if (r != null) {
            val t = now - r.t
            happy = true; front = true
            if (t < 420) { dy = -sin(t / 420 * PI) * 8; aa = 6f to -13f; bb = -5f to -13f; leg = 9; tool = null }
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
                a.walk(dt); leg = a.leg(); bob = 0; tw = fr % (if (tool == "parasol") 5 else 4)
                if (a.role == "guard") aa = if (leg in 3..6) 4f to -7f else 3f to -4f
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
            a.walk(dt); leg = a.leg(); tw = fr % 4
            if (a.x > 214 || a.x < -18) { a.dir *= -1; a.x = a.x.coerceIn(-18.0, 214.0) }
            a.lf = fr
        } else if (a.k == "mason") {
            if (cheer > 0) { front = true; happy = true; aa = 6f to -13f; bb = -5f to -13f; dy = -(fr % 2) * 2.0 }
            else if (worry > 0) { front = true; aa = 2f to -14f; nod = 1; tool = null; if (fr % 5 == 0 && fr != a.lf) emit(a.x + 5, a.y - 26, "sweat", hc("#7FD4F0"), .01, -.01, 400.0); a.lf = fr }
            else if (anim != null && now - anim!!.t > T_LAND) { dir = 1; tool = "trowel"; tw = 1; val w = floor(now / 90).toInt() % 4; aa = listOf(4f to -3f, 6f to -4f, 5f to -6f, 3f to -5f)[w]; nod = w % 2 }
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
            else if (anim != null && now - anim!!.t > T_LAND) { dir = -1; val w = floor(now / 110).toInt() % 4; tool = if (w < 2) "brick" else null; aa = listOf(4f to -9f, 5f to -6f, 5f to -3f, 4f to -5f)[w]; bb = -2f to -5f; bob = if (w == 0) 1 else 0 }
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
        if (a.k == "ground" || a.k == "visit") {
            // indoors a pool under the feet; outside the evening sun draws the shadow out to the right
            if (a.fy != null) { val sx = h5(a.x - 7); val sy = h5(a.y + .5); rect(sx, sy, 14.0, 1.0, SHADOW); rect(sx + 1.5, sy + 1, 11.0, .5, SHADOW) }
            else for (j in 0 until 14) rect(h5(a.x - 5 + j * 1.5), h5(a.y - .5 + j * .5), (if (j < 7) 9.0 else if (j < 12) 11.0 else 6.0), .5, SHADOW)
        }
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
            draw(b, h5(X + ox), h5(yy + cam * .2 + (if (l == "en") 10 else 0)), b.width / 2.0, b.height / 2.0)
        }
        // a few stars twinkle
        for (i in 0 until 9) {
            val tw = sin(now / (520.0 + i * 70) + i * 1.7)
            if (tw < .35) continue
            val x = (i * 47 + 13) % 190 + ox; val yy = (i * 31 + 9) % 74 + y + 34
            if (yy < 4) continue
            fpx(x, yy, 1.0, 1.0, STAR)
            if (tw > .8) { fpx(x - .5, yy, 1.0, 1.0, STAR2); fpx(x + .5, yy, 1.0, 1.0, STAR2); fpx(x, yy - .5, 1.0, 1.0, STAR2); fpx(x, yy + .5, 1.0, 1.0, STAR2) }
        }
        if (l == "en") for ((i, x, yy, v) in listOf(Quad(1, 10.0, 24.0, .0026))) {
            val b = img("w_cloud_$i")
            draw(b, h5(((x + now * v + 64) % 262) - 64 + ox), h5(yy + cam * .2), b.width / 2.0, b.height / 2.0)
        }
    }
    private val STAR = 0xFFF4F0FF.toInt(); private val STAR2 = 0x88F4F0FF.toInt()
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
            val rv = reveal
            if (rv != null && rv.f == f) drawReveal(rv, y)
            else if (k >= 6 && !(an != null && an.f == f && !an.sealed)) {
                cell(l, 0, f, y)
                clock(l, f, y)
                shine(img("w_glow_$l"), 0, 120 * (f - 1), 390, 120, 0.0, y - CTOP, 195.0, CELL, flicker(f))
            } else {
                cell(l, 2, f, y)
                val laying = an != null && an.f == f
                val qq = if (laying) an!!.k else k
                if (qq > 0) draw(img("w_floors_$l"), 390, ((CELL * (f - 1) + CTOP + FH - 6 * qq) * 2).toInt(), 390, 12 * qq, 0.0, y + FH - 6 * qq, 195.0, 6.0 * qq)
                if (laying) drawLaying(an!!, y)
                val bd = build
                if (bd != null && f == cur && an == null && k < 6 && bd.first !in (done.getOrNull(f - 1) ?: emptySet<Int>())) {
                    // this lesson's course: a piece drops in each time the lesson moves on
                    val on = (bd.second.coerceIn(0.0, 1.0) * PIECES + .001).toInt()
                    for ((i, q) in ORDER.withIndex()) {
                        if (i >= on) { dropped[q] = -1.0; continue }
                        if (dropped[q] == -1.0) dropped[q] = now + (0 until i).count { dropped[ORDER[it]] > now - 400 } * 60
                        val e = now - dropped[q]
                        if (e < 0) continue
                        val fall = if (e < 260) 26 * (1 - (e / 260).pow(2)) else if (e < 400) 2.5 * sin((e - 260) / 140 * PI) else 0.0
                        piece(f, k, q, 0.0, -fall, e < 260)
                        if (e >= 260 && e - dt0 < 260) { val (px, pw) = slot(f, q); puff(px + pw / 2, y + FH - 6 * k - 1, 3, hc("#FFF3D6"), .5); onSound("trowel") }
                    }
                }
                val c = if (laying) an!!.k + 1 else k
                if (f == cur && c < 6 && an == null && trip == null) marker(f, y + FH - 6 * (c + 1))
            }
            drawCracks(f, y)
            val rp = repair
            if (rp != null && rp.f == f && rp.ci >= 0) {
                // whole again: light runs along the course
                gleam(f, y + FH - 6 * (rp.ci + 1), 6.0, (now - rp.t - R_DONE) / 420)
            }
        }
        // stone tiers of the finished stages and the foundation with the door
        val tiers = st.tiers
        for (i in tiers - 1 downTo 0) {
            val ty = stackTop(i + 1) + cam
            if (ty < 480 && ty > -30) draw(img("w_tier_$l"), 0.0, h5(ty), 195.0, 12.0)
        }
        draw(img("w_base_$l"), 0.0, h5(G - 16 + cam), 195.0, 24.0)
        for ((i, x) in doubleArrayOf(82.0, 113.0).withIndex()) ball(x, G - 16 + cam + 10, 13.0, .85 * flicker(20 + i))
        return TowerGeo(M, by, xl, xr)
    }

    /** The clock on the English storeys tells the real time. */
    private fun clock(l: String, f: Int, y: Double) {
        if (l != "en" || f % 4 != 3) return
        val cal = java.util.Calendar.getInstance()
        val hh = ((cal.get(java.util.Calendar.HOUR_OF_DAY) % 12) + cal.get(java.util.Calendar.MINUTE) / 60.0) / 12 * 6.283
        val mm = cal.get(java.util.Calendar.MINUTE) / 60.0 * 6.283
        for (i in 0 until 16) fpx(CX + sin(mm) * i / 2, y + 19 - cos(mm) * i / 2, 2.0, 2.0, hc("#4A2C48"))
        for (i in 0 until 10) fpx(CX - .5 + sin(hh) * i / 2, y + 18.5 - cos(hh) * i / 2, 3.0, 3.0, hc("#E8483F"))
        fpx(CX - 1, y + 18, 5.0, 5.0, hc("#FFCF45"))
    }

    /** Where the next course goes: a chalk line that runs round the empty place. */
    private fun marker(f: Int, yy: Double) {
        val r = rad(f); val gold = hc("#FFE98A"); val dim = (0x66 shl 24) or (gold and 0xFFFFFF)
        val n = ((2 * r - 6) / 4).toInt(); val run = floor(now / 70).toInt()
        for (i in 0 until n) {
            val x = CX - r + 3 + i * 4
            val lit = Math.floorMod(i - run, 14) < 6
            fpx(x, yy, 4.0, 1.0, if (lit) gold else dim); fpx(x, yy + 5.5, 4.0, 1.0, if (lit) gold else dim)
        }
        fpx(CX - r + 2, yy, 1.0, 12.0, gold); fpx(CX + r - 2.5, yy, 1.0, 12.0, gold)
    }

    // ---------- a course of bricks, piece by piece ----------
    /** Piece [q] of the course on storey [f]: left edge and width. */
    private fun slot(f: Int, q: Int): Pair<Double, Double> {
        val x0 = CX - rad(f) + 2; val x1 = CX + rad(f) - 1.5
        val shift = if (q >= COLS) 0.0 else .5                              // the upper row breaks joint with the lower
        fun at(i: Double) = h5(x0 + (x1 - x0) * (i / COLS).coerceIn(0.0, 1.0))
        val c = q % COLS
        val a = if (c == 0) x0 else at(c + shift); val b = if (c == COLS - 1) x1 else at(c + 1 + shift)
        return a to (b - a)
    }
    /** Draws a piece of course [k] at its place, moved by ([dx], [dy]); in the air it has an outline. */
    private fun piece(f: Int, k: Int, q: Int, dx: Double, dy: Double, air: Boolean) {
        val (x, w) = slot(f, q); val low = q >= COLS
        val yy = topOf(f) + FH - 6 * (k + 1) + (if (low) 3 else 0)
        val sy = ((CELL * (f - 1) + CTOP + FH - 6 * (k + 1)) * 2).toInt() + (if (low) 6 else 0)
        val X = h5(x + dx); val Y = h5(yy + dy)
        if (air) rect(X - .5, Y - .5, w + 1, 4.0, INK)
        draw(img("w_floors_${st.lang}"), (390 + x * 2).toInt(), sy, (w * 2).toInt(), 6, X, Y, w, 3.0)
    }
    private val INK = hc("#4A2C40")
    /** A band of light sliding over a course (or a whole storey), k = 0..1. */
    private fun gleam(f: Int, y: Double, h: Double, k: Double) {
        if (k < 0 || k > 1) return
        val R = rad(f); val x = CX - R - 12 + (2 * R + 24) * k
        var j = 0.0
        while (j < h) {
            val X = x - j * .8
            for ((o, w, a) in GLEAM) { val a0 = max(CX - R, h5(X + o)); val b0 = min(CX + R, h5(X + o + w)); if (b0 > a0) rect(a0, h5(y + j), b0 - a0, .5, ((if (h > 10) a / 3 else a) shl 24) or 0xFFF8DC) }
            j += .5
        }
    }
    private val GLEAM = listOf(Triple(-7.0, 3.0, 0x50), Triple(-4.0, 6.0, 0xD0), Triple(2.0, 2.0, 0x70), Triple(6.0, 1.5, 0x60))

    /** The bricks of the course being laid: mortar first, then every piece hops from the pallet to its place. */
    private fun drawLaying(a: Anim, y: Double) {
        val e = now - a.t; val f = a.f; val R = rad(f); val top = y + FH - 6 * a.k
        val inner = f < topFloor()
        val px = if (inner) CX - R - 14 else a.lx
        val m = ((e - T_LAND) / 300).coerceIn(0.0, 1.0)
        if (m > 0 && !a.sealed) {
            val x0 = max(CX - R, h5(px - 2 * R * m)); val x1 = min(CX + R, h5(px + 2 * R * m))
            if (x1 > x0) { R_(x0, top - 1, x1 - x0, 1.0, MORTAR); var x = x0; while (x < x1 - 2) { fpx(x + (x * 7 % 3), top - 1.5, 3.0, 1.0, MORTAR); x += 5 } }
        }
        if (e < T_BRICK) return
        for ((i, q) in ORDER.withIndex()) {
            val k = (e - T_BRICK - i * GAP) / HOP
            if (k < 0) continue
            val (sx, sw) = slot(f, q)
            if (k < 1) {
                val from = px - sw / 2 - sx
                piece(f, a.k, q, from * (1 - k), (-4.0) * (1 - k) - sin(k * PI) * (9 + abs(from) * .12), true)
            } else {
                val z = (k - 1) * HOP
                piece(f, a.k, q, 0.0, if (z < 50) .5 else 0.0, false)
                if (z < 70) { val low = q >= COLS; rect(sx, h5(top - 6 + (if (low) 3 else 0)), sw, .5, 0xD0FFFFFF.toInt()) }
                if (a.landed <= i) {
                    a.landed = i + 1
                    puff(sx + sw / 2, top - (if (q >= COLS) 0 else 3), 2, hc("#FFF3D6"), .6)
                    if (i % 5 == 0) onSound("trowel")
                }
            }
        }
        gleam(f, top - 6, 6.0, (e - T_GLEAM) / 380)
    }
    private val MORTAR = hc("#FFF3DE")

    /** What is still on the pallet while the course goes down (0..1). */
    private fun left(a: Anim) = 1 - ((now - a.t - T_BRICK) / (GAP * PIECES)).coerceIn(0.0, 1.0)

    /** The facade goes on: from the foot up behind a bright edge, then the eaves slide in, then the lights. */
    private fun drawReveal(r: Reveal, y: Double) {
        val l = st.lang; val f = r.f; val e = now - r.t; val R = rad(f)
        val eaves = 25.0                                                   // height of roof + wall top in the cell
        cell(l, 1, f, y)
        val k = ((e - 200) / 620).coerceIn(0.0, 1.0)
        val h = h5((CELL - eaves) * (1 - (1 - k) * (1 - k)))
        val sheet = img("w_floors_$l")
        if (h > 0) {
            draw(sheet, 0, (120 * (f - 1) + (CELL - h) * 2 - 4).toInt().coerceAtLeast(120 * (f - 1)), 390, (h * 2).toInt(), 0.0, y - CTOP + CELL - h - 2, 195.0, h)
            if (k < 1) {
                val ly = y - CTOP + CELL - h - 2
                rect(CX - R - 2, ly - .5, 2 * R + 4, 1.5, 0xFFFFF6D0.toInt()); rect(CX - R - 2, ly + 1, 2 * R + 4, 2.0, 0x70FFE9A0)
                if (rnd.nextDouble() < .7) emit(CX + (rnd.nextDouble() - .5) * 2 * R, ly, "star", hc("#FFE98A"), 0.0, -.02, 380.0)
            }
        }
        val z = ((e - 820) / 300).coerceIn(0.0, 1.0)
        if (z > 0) {
            val off = h5(46 * (1 - z * z)); val yy = y - CTOP - (if (z < 1) 2 else if (e < 1200) -.5.toInt() else 0)
            draw(sheet, 0, 120 * (f - 1), 195, (eaves * 2 + 6).toInt(), -off, yy, 97.5, eaves + 3)
            draw(sheet, 195, 120 * (f - 1), 195, (eaves * 2 + 6).toInt(), 97.5 + off, yy, 97.5, eaves + 3)
        }
        if (e > 1120) { cell(l, 0, f, y); clock(l, f, y) }
        val on = ((e - 1250) / 700).coerceIn(0.0, 1.0)
        if (on > 0) {
            val w = (floor(on * 6) / 6 * 390).toInt()
            shine(img("w_glow_$l"), 0, 120 * (f - 1), w, 120, 0.0, y - CTOP, w / 2.0, CELL, 1.0)
        }
        gleam(f, y - 4, FH + 4, (e - 1150) / 420)
        if (r.step == 0 && e > 200) { r.step = 1; onSound("crane_lower") }
        if (r.step == 1 && e > 1120) {
            r.step = 2; shake = 240.0; cheer = 3200.0; onSound("floor_done")
            puff(CX, y + 6, 12); puff(CX - R, y + 6, 6); puff(CX + R, y + 6, 6)
            sign("第 $f 层封顶", st.titles.getOrElse(f - 1) { "" })
            val cs = FIRE[l] ?: FIRE.getValue("ja")
            for ((i, p) in listOf(40.0 to 88.0, 152.0 to 70.0, 96.0 to 52.0, 58.0 to 60.0, 142.0 to 96.0).withIndex())
                shells.add(Shell(p.first, p.second, now + 120 + i * 330, cs[i % cs.size]))
        }
        if (e > 3000) {
            reveal = null; cast(); cur = nextFloor(); camT = camFor(cur); cheer = 1200.0
            onLaid()
        }
    }

    /** Fireworks, far behind the tower: shells climb on a wavering trail and burst into rings that fall and fade. */
    private var dim = 0.0
    private val SUNSET = listOf(15.5 to 0xFFF08A5A.toInt(), 14.0 to 0xFFFFB46A.toInt(), 11.0 to 0xFFFFD890.toInt())
    private val dimPaint = Paint().apply { isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
    /** Draws land and trees in the darkness that has come over the sky, [k] of it. */
    private inline fun inDusk(k: Double, body: () -> Unit) {
        if (dim <= 0) return body()
        val f = LightingColorFilter(mixc(0xFFFFFFFF.toInt(), 0xFF7A68B4.toInt(), k * floor(dim * 6) / 6), 0)
        paint.colorFilter = f; bpaint.colorFilter = f; body(); paint.colorFilter = null; bpaint.colorFilter = null
    }
    private fun drawFireworks(dt: Double) {
        // the sky darkens for them
        dim = (dim + dt / 500 * (if (shells.isNotEmpty()) 1 else -1)).coerceIn(0.0, 1.0)
        if (dim > 0) {
            dimPaint.color = mixc(0xFFFFFFFF.toInt(), 0xFF6A58A8.toInt(), floor(dim * 6) / 6)
            g.drawRect(0f, 0f, 195f, 400f, dimPaint)
            // the sun keeps its light, deeper and redder
            val sy = 165.0 - h5(68 - cam * .35); val lv = floor(dim * 6) / 6
            for ((r, c) in SUNSET) { var j = -r; while (j < r) { val w = h5(sqrt(max(0.0, r * r - (j + .25) * (j + .25)))); rect(32 - w, h5(sy + j), 2 * w, .5, mixc(0xFFFFEFB4.toInt(), c, lv)); j += .5 } }
            ball(32.0, sy, 44.0, .5 * lv)
        }
        val it = shells.iterator()
        while (it.hasNext()) {
            val s = it.next(); val e = now - s.t
            if (e < 0) continue
            val k = e / 620
            if (k < 1) {
                val y = 300 - (300 - s.top) * (1 - (1 - k) * (1 - k))
                for (j in 0 until 7) fpx(s.x + sin((y + j * 4) / 9) * .8, y + j * 2.5, if (j < 2) 2.0 else 1.0, 2.0, ((0xFF - j * 32) shl 24) or 0xFFE9B0)
                continue
            }
            if (!s.burst) {
                s.burst = true; onSound("repair")
                for (ring in 0..3) { val n = 8 + ring * 7; for (i in 0 until n) { val a = i * 2 * PI / n + ring; val v = (.018 + ring * .024) * (.95 + rnd.nextDouble() * .10); val ll = 1050 + ring * 190 + rnd.nextDouble() * 300
                    sparks.add(Spark(s.x, s.top, cos(a) * v, sin(a) * v, ll, ll, if (ring == 1) 0xFFFFFFFF.toInt() else if (ring == 3) mixc(s.c, 0xFFFFFFFF.toInt(), .35) else s.c)) } }
            }
            val fl = (e - 620) / 260
            if (fl < 1) { ball(s.x, s.top, 80.0, 1 - fl); ball(s.x, s.top, 26.0, 1 - fl) } else it.remove()
        }
        var i = sparks.size - 1
        while (i >= 0) {
            val p = sparks[i]; p.l -= dt
            if (p.l <= 0) { sparks.removeAt(i); i--; continue }
            val drag = .9985.pow(dt); p.vx *= drag; p.vy = p.vy * drag + .000022 * dt
            p.x += p.vx * dt; p.y += p.vy * dt
            val k = p.l / p.l0
            if (k < .35 && rnd.nextDouble() < .45) { i--; continue }           // crackles out
            val a = if (k > .5) 0xFF else 0xB0
            val z = if (k > .62) 3.0 else if (k > .4) 2.0 else 1.0
            fpx(p.x - p.vx * 60, p.y - p.vy * 60, 1.0, 1.0, (0x60 shl 24) or (p.c and 0xFFFFFF)); fpx(p.x - p.vx * 30, p.y - p.vy * 30, z, z, (0x90 shl 24) or (p.c and 0xFFFFFF))
            fpx(p.x, p.y, z, z, (a shl 24) or (p.c and 0xFFFFFF))
            i--
        }
    }

    private fun crackY(f: Int, s: Int): Double? {
        val ci = (done.getOrNull(f - 1) ?: return null).sorted().indexOf(s)
        return if (ci < 0) null else topOf(f) + FH - 6 * (ci + 1)
    }
    private fun crackXs(f: Int, s: Int): List<Double> {
        val R = rad(f); val h = Math.floorMod(f * 7919 + s * 131 + st.tiers * 17, 997)
        return listOf(h5(CX - R * .62 + h % 19), h5(CX + R * .12 + (h / 19) % 17))
    }
    /** One crack: a jagged line down the course with two side branches; (x, y) in art px from its top. */
    private fun crackLine(h: Int): List<Pair<Int, Int>> {
        val r = Random(h * 31 + 7); val out = ArrayList<Pair<Int, Int>>(); var x = 0
        for (y in -1..13) { out.add(x to y); if (r.nextInt(100) < 62) { x += if (r.nextInt(100) < 55) 1 else -1; out.add(x to y) } }
        for ((y0, d) in listOf(3 to -1, 8 to 1)) { var bx = out.first { it.second == y0 }.first; var by = y0; for (i in 0 until 5) { bx += d; if (r.nextInt(3) == 0) by += 1; out.add(bx to by) } }
        return out
    }

    /**
     * Cracked lessons: a crack runs through their course, the brick beside it chipped. Under repair, gold fills it from
     * the foot up (kintsugi), a spark at the tip.
     */
    private fun drawCracks(f: Int, y: Double) {
        val cr = cracks.getOrNull(f - 1) ?: return
        if (cr.isEmpty()) return
        val dark = hc("#3A1A3E"); val lite = hc("#FFDCC0"); val deep = (0x70 shl 24) or 0x3A1A3E
        val rp = repair
        for (s in cr) {
            val cy = crackY(f, s) ?: continue
            for ((n, x) in crackXs(f, s).withIndex()) {
                val mine = rp != null && rp.f == f && rp.les == s
                val k = if (mine) ((now - rp!!.t - R_START - n * R_EACH) / R_EACH).coerceIn(0.0, 1.0) else 0.0
                val line = crackLine(f * 53 + s * 17 + n * 5)
                for ((cx, j) in line) { fpx(x + cx / 2.0 - .5, cy + j / 2.0, 3.0, 1.0, deep) }
                for ((cx, j) in line) {
                    val gold = k > 0 && j >= 14 - 16 * k
                    fpx(x + cx / 2.0, cy + j / 2.0, if (cx % 3 == 0 && !gold) 2.0 else 1.0, 1.0, if (gold) GOLD else dark)
                    if (!gold) fpx(x + cx / 2.0 + .5 + (if (cx % 3 == 0) .5 else 0.0), cy + j / 2.0, 1.0, 1.0, lite)
                }
                if (k > 0 && k < 1) {
                    val ty = cy + (14 - 16 * k) / 2; val tx = x + (line.minByOrNull { abs(it.second - (14 - 16 * k)) }?.first ?: 0) / 2.0
                    ball(tx, ty, 8.0, .8); fpx(tx - .5, ty - .5, 3.0, 3.0, 0xFFFFFFFF.toInt())
                    if (rnd.nextDouble() < .35) parts.add(Part(tx, ty, (rnd.nextDouble() - .5) * .04, -.03, .00012, 420.0, GOLD, s = .5))
                } else if (k >= 1) ball(x + .5, cy + 3, 7.0, .35)
            }
        }
    }

    /** The mason comes down on a board hung from ropes, fills one crack, turns, fills the other, and rides up again. */
    private fun drawBoard(T: TowerGeo) {
        val r = repair ?: return
        val e = now - r.t; val cy = r.y ?: return
        val stop = cy + 16
        val away = T.by + 6
        fun ez(k: Double) = k.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }
        val y = h5(if (e < R_DONE + 500) away + (stop - away) * ez(e / (R_START - 60)) else stop + (away - stop) * ez((e - R_DONE - 500) / 500))
        val xs = r.xs
        val x = h5((xs[0] + xs[1]) / 2)
        val sway = h5(sin(now / 260) * (if (e < R_START || e > R_DONE + 500) .8 else 0.0))
        for (sx in doubleArrayOf(x - 14, x + 14)) { var q = T.by + 4; while (q < y) { fpx(sx + sway * (q - T.by) / (y - T.by + 1), q, 1.0, 2.0, if ((q * 2).toInt() % 4 < 2) hc("#F6E2B0") else hc("#8A6A4A")); q += 1.0 } }
        val second = e > R_START + R_EACH; val busyNow = e in R_START..R_DONE
        val fr = floor(now / 120).toInt()
        val happy = e > R_DONE
        val pose = if (happy) Pose(front = true, happy = true, a = 6f to -13f, b = -5f to -13f, bc = BR[st.lang]!![1], bl = BR[st.lang]!![0])
            else Pose(tool = "trowel", tw = fr % 2, a = if (busyNow) (if (fr % 2 == 0) 4f to -7f else 5f to -5f) else 3f to -4f, nod = if (busyNow) fr % 2 else 0, bc = BR[st.lang]!![1], bl = BR[st.lang]!![0])
        blit(People.person((CAST[st.lang] ?: CAST.getValue("ja")).mason, pose), x + sway - 19, y - 33 - (if (happy) fr % 2 * 1.5 else 0.0), !second, 19.0)
        plank(x + sway - 17, y, 35.0)
    }

    private fun drawCrane(T: TowerGeo) {
        val l = st.lang; val pal = BR[l]!!
        val by = T.by; val xl = T.xl; val xr = T.xr
        plank(xl - 6, by - 1, xr - xl + 16)
        val home = CX + rad(T.M) - 16
        var tx = home; var hy = by + 24 + sin(now / 600); var load = 1.0; var swing = sin(now / 620 + 1) * .8
        val a = anim
        var turn = 0.0                                                    // how far the winch has turned
        if (a != null) {
            val e = now - a.t; val inner = a.f < T.M
            val tgt = if (inner) CX - rad(a.f) - 14 else a.lx
            val ty = topOf(a.f) + FH - 6 * a.k - 12.5
            fun ez(k: Double) = if (k < 0) 0.0 else if (k > 1) 1.0 else k * k * (3 - 2 * k)
            val up = by + 26
            if (e < 620) {
                // over to the place: the load lags behind, then swings past
                tx = home + (tgt - home) * ez(e / 620); swing = (home - tgt) * .11 * sin(e / 620 * 2 * PI)
                turn = tx / 6
                if (!a.s1) { a.s1 = true; onSound("crane_lower") }
            } else if (e < T_LAND) {
                tx = tgt; val k = (e - 620) / (T_LAND - 620); hy = up + (ty - up) * ez(k); swing = -(home - tgt) * .10 * (1 - k) * cos(k * 9); turn = hy / 4
            } else {
                if (!a.s2) { a.s2 = true; shake = 130.0; puff(tgt - 8, ty + 12, 6); puff(tgt + 8, ty + 12, 6); onSound("brick_lay") }
                load = 0.0
                val rest = left(a)
                if (rest > 0) {                                           // the pallet stands there and empties
                    val sq = if (e < T_LAND + 70) .5 else 0.0
                    val w = h5(6 + 12 * rest); stack(tgt - w / 2, ty + 3.5 + sq + (if (rest < .5) 3 else 0), w, if (rest < .5) 1 else 2, pal)
                }
                tx = tgt; swing = 0.0
                val k = ((e - T_LAND - 120) / 480).coerceIn(0.0, 1.0); hy = ty + (up - ty) * ez(k); turn = hy / 4
                if (e > T_LAND + 640) { val z = ez((e - T_LAND - 640) / 520); tx = tgt + (home - tgt) * z; turn = tx / 6 }
                if (!a.gleam && e > T_GLEAM) { a.gleam = true; landed(a) }
                if (e > T_GLEAM + 300 && !a.sealed) { a.sealed = true; commit(a) }
                if (e > T_GLEAM + 520) { anim = null; if (reveal == null) onLaid() }
            }
        }
        winch(xl, by, turn)
        tx = h5(tx); hy = h5(hy)
        val ink = hc("#4A3E60"); val steel = hc("#DCE6F6")
        R_(tx - 4, by + 2.5, 9.0, 5.0, ink); R_(tx - 3.5, by + 3, 8.0, 4.0, hc("#F0584E")); R_(tx - 3.5, by + 3, 8.0, .5, hc("#FFB0A0")); R_(tx - 3.5, by + 6, 8.0, 1.0, hc("#B83A46"))
        for (q in intArrayOf(-2, 2)) { R_(tx + q - .5, by + 1.5, 2.0, 2.0, ink); fpx(tx + q, by + 2, 2.0, 2.0, steel) }
        val L = max(0.0, hy - by - 8)
        var q = 0.0
        while (q < L) { val rx = tx + swing * (q / max(1.0, L)).pow(1.4); fpx(rx, by + 7.5 + q, 2.0, 1.0, if ((q * 2).toInt() % 3 != 2) hc("#F6E2B0") else hc("#8A6A4A")); q += .5 }
        tx = h5(tx + swing)
        R_(tx - 1.5, hy - 2, 4.0, 2.5, ink); R_(tx - 1, hy - 1.5, 3.0, 1.5, steel); R_(tx - 1, hy - .5, 3.0, .5, hc("#93AACE"))
        if (load > 0) {
            var z = 0.0
            while (z < 8) { fpx(tx - z, hy + z * .45, 1.0, 1.0, hc("#8A6A4A")); fpx(tx + .5 + z, hy + z * .45, 1.0, 1.0, hc("#8A6A4A")); z += .5 }
            brick(tx - 9, hy + 3.5, pal)
        }
    }

    /** The winch on the left post: a spoked wheel that turns with the rope. */
    private fun winch(xl: Double, by: Double, turn: Double) {
        val cx = h5(xl + .5); val cy = h5(by + 17)
        val r = 6.5
        val rimC = w("#A8703E"); val lit = w("#FFE0AC"); val ink = hc("#4A3E60")
        for (i in 0 until 60) { val a = i * PI / 30; fpx(cx + cos(a) * r, cy + sin(a) * r, 2.0, 2.0, ink) }
        for (k in 0 until 3) { val a = turn + k * PI / 3; var q = -5.5; while (q <= 5.5) { fpx(cx + cos(a) * q, cy + sin(a) * q, 1.0, 1.0, rimC); q += .5 } }
        for (i in 0 until 48) { val a = i * PI / 24; fpx(cx + .25 + cos(a) * (r - 1), cy + .25 + sin(a) * (r - 1), 1.0, 1.0, if (a > PI * .8 && a < PI * 1.6) lit else w("#D89A5E")) }
        val h = turn + .4; fpx(cx + cos(h) * (r - 1) - .5, cy + sin(h) * (r - 1) - .5, 3.0, 3.0, hc("#F0584E"))
        fpx(cx - .5, cy - .5, 3.0, 3.0, hc("#FFCF45"))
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
        val gr = img("w_ground_$l")
        R_(ox, G - 34 + gr.height / 2.0 - 1 + h5(cam), 195.0, max(200.0, wh), FILL[l]!!)
        draw(gr, ox, G - 34 + h5(cam), 195.0, gr.height / 2.0)
        // on a trip the things on the ground travel with the land (at rest they are sorted among the people)
        if (trip != null) { g.save(); g.translate(ox.toFloat(), 0f); for (p in PROPS[l]!!) prop(img("w_props_$l"), p, G - 34 + h5(cam)); g.restore() }
    }

    private fun isGround(a: Actor) = a.k == "ground" || a.k == "pet" || a.k == "visit"

    /** Renders one frame at time [t] (ms) into [bm] (390 x 2*worldHeight). */
    private var target: Bitmap? = null
    private var dt0 = 0.0
    fun render(bm: Bitmap, t: Double) {
        if (target !== bm) { target = bm; g = Canvas(bm) }
        val wh = bm.height / 2.0
        val dt = if (lastNow < 0) 0.0 else min(50.0, t - lastNow)
        // the view of a place eases by real time (it may be drawn rarely); it starts where it should be
        val camDt = if (place == "tower") dt else if (lastNow < 0) 1e9 else t - lastNow
        lastNow = t; now = t; dt0 = dt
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
        if (place == "kilnroom" || place == "studyroom") { drawRoom(dt, wh); stepParts(dt); return }
        drawSky(st.lang, 0.0)
        for (b in birds) {
            b.x += b.v * dt; b.y += b.vy * dt
            if (b.x > 206 || b.y < -12) { b.x = -10 - rnd.nextDouble() * 40; b.y = 60 + rnd.nextDouble() * 50; b.vy = 0.0; b.v = .011 }
            val r = BIRD[(floor(now / (if (b.vy != 0.0) 90.0 else 200.0) + b.y).toInt()) % 2]
            r.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> BC[ch]?.let { fpx(b.x + i / 2.0, b.y + j / 2.0 + sin(now / 400 + b.y) * 2, 1.0, 1.0, it) } } }
        }
        if (shells.isNotEmpty() || sparks.isNotEmpty() || dim > 0) drawFireworks(dt)
        inDusk(1.0) { ground(st.lang, 0.0, wh) }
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
            if (k == 1) inDusk(.7) { prop(props, o as IntArray, gy) } else drawActor(o as Actor, dt, wh)
        }
        // lamps on the ground, the fountain
        when (st.lang) {
            "ja" -> ball(164.5, gy + 34, 12.0, .8 * flicker(31))
            "en" -> ball(164.0, gy + 10, 20.0, .95 * flicker(32))
            else -> { petT -= dt; if (petT < 0) { petT = 70.0; for (d in intArrayOf(-1, 1)) parts.add(Part(20.5, gy + 25, d * (.006 + rnd.nextDouble() * .008), -.018, .00011, 420.0, if (rnd.nextDouble() < .5) 0xFFE8FAFF.toInt() else 0xFF9AD4E8.toInt(), s = .5)) } }
        }
        if (T != null) { drawCrane(T); if (repair != null) drawBoard(T) }
        if (st.lang == "ja") { petT -= dt; if (petT < 0) { petT = 420.0; parts.add(Part(rnd.nextDouble() * 210, -4.0, -.008, .016, 0.0, 9000.0, if (rnd.nextDouble() < .5) hc("#FFB2CC") else hc("#FFE0EA"), spr = "petal", sway = true)) } }
        if (st.lang == "en") { petT -= dt; if (petT < 0) { petT = 900.0; parts.add(Part(rnd.nextDouble() * 210, -4.0, -.014, .02, 0.0, 8000.0, if (rnd.nextDouble() < .5) hc("#E8A23A") else hc("#B8C45A"), spr = "petal", sway = true)) } }
        stepParts(dt)
    }

    /** A thing on the ground; a tree's crown sways, more the higher up, in bands that follow each other. */
    private fun prop(sheet: Bitmap, p: IntArray, gy: Double) {
        val tree = p[1] < 12 && p[2] > 50
        if (!tree) { draw(sheet, p[0], p[1], p[2], p[3], p[0] / 2.0, gy + p[1] / 2.0, p[2] / 2.0, p[3] / 2.0); return }
        val crown = 72 - p[1]
        var j = 0
        while (j < p[3]) {
            val h = if (j < crown) min(3, crown - j) else p[3] - j
            val k = if (j < crown) 1 - j / crown.toDouble() else 0.0
            val dx = floor((sin(now / 1150 - j * .045) * 1.5 + sin(now / 470 - j * .08) * .5) * k + .5) / 2
            draw(sheet, p[0], p[1] + j, p[2], h, p[0] / 2.0 + dx, gy + (p[1] + j) / 2.0, p[2] / 2.0, h / 2.0)
            j += h
        }
    }

    /** Fire: tongues that lean and climb, three colours deep. [x0]..[x1], foot at [y], up to [h] high (world units). */
    private fun flames(x0: Double, x1: Double, y: Double, h: Double) {
        val t = floor(now / 70) * 70
        val n = ((x1 - x0) * 2).toInt()
        for (i in 0 until n) {
            val u = (i + .5) / n * 2 - 1
            val env = (1 - u * u).pow(.55)
            val v = .50 + .26 * sin(i * .42 + t / 210) + .18 * sin(i * .93 - t / 130) + .12 * sin(i * 1.9 + t / 90)
            val top = h * env * v.coerceIn(.12, 1.0)
            val x = x0 + i / 2.0
            for ((k, c) in FLAME) { val q = h5(top * k); if (q > 0) rect(x, h5(y - q), .5, q, c) }
        }
    }
    private val FLAME = listOf(1.0 to 0xFFE8622E.toInt(), .82 to 0xFFF78A36.toInt(), .60 to 0xFFFFC24E.toInt(), .34 to 0xFFFFF0B8.toInt())

    /** The place's building, standing on the ground where the tower would, with smoke / firelight for the kiln. */
    private var smokeT = 0.0
    private fun drawPlace(dt: Double) {
        val top = h5(G + 8 - 150 + cam)
        draw(img("p_${place}_${st.lang}"), 0.0, top, 195.0, 150.0)
        if (place == "kiln") {
            // flicker in the fire mouth, sparks and chimney smoke
            flames(85.0, 111.0, top + 136, 11.0)
            smokeT -= dt
            if (smokeT < 0) {
                smokeT = 380.0
                parts.add(Part(122.0 + rnd.nextDouble() * 6, top + 2, .004 + rnd.nextDouble() * .004, -.012, 0.0, 2600.0, hc("#E8DCEA"), s = 3.0, s2 = 2.5))
                if (rnd.nextDouble() < .5) parts.add(Part(96.0 + rnd.nextDouble() * 6, top + 110, (rnd.nextDouble() - .5) * .01, -.02, .00001, 900.0, hc("#FFD45A"), s = 1.0))
            }
        }
    }

    /** Something has gone into the kiln: the fire roars up for a moment and throws sparks. */
    fun flare() {
        flareAt = now
        repeat(16) { parts.add(Part(80.0 + rnd.nextDouble() * 32, h5(cam) + 136 + rnd.nextDouble() * 14, (rnd.nextDouble() - .5) * .05, -.05 - rnd.nextDouble() * .05, .00006, 700.0 + rnd.nextDouble() * 500, hc(if (it % 2 == 0) "#FFE27A" else "#FFB347"), s = 1.0)) }
    }
    private var flareAt = -9999.0

    /** Inside the kiln shed: the room, the workbench below it, the fire, and the people on the floor. */
    private fun drawRoom(dt: Double, wh: Double) {
        val l = st.lang
        val top = h5(cam)
        val study = place == "studyroom"
        val rh = if (study) 240.0 else 210.0
        draw(img(if (study) "s_room_$l" else "k_room_$l"), 0.0, top, 195.0, rh)
        var y = top + rh
        val bench = img(if (study) "s_desk" else "k_bench")
        while (y < wh) { draw(bench, 0.0, y, 195.0, bench.height / 2.0); y += bench.height / 2.0 }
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
        val roar = (1 - (now - flareAt) / 900).coerceIn(0.0, 1.0)
        flames(74.0, 118.0, top + 158, 40.0 + 16 * roar)
        ball(96.0, top + 140, 74.0 + 30 * roar, .42 * flicker(3) + .4 * roar); ball(96.0, top + 176, 60.0 + 20 * roar, .34 * flicker(4) + .3 * roar)
        smokeT -= dt
        if (smokeT < 0) {
            smokeT = 260.0
            parts.add(Part(82.0 + rnd.nextDouble() * 28, top + 120, (rnd.nextDouble() - .5) * .008, -.03, .00002, 1300.0, hc(if (rnd.nextDouble() < .5) "#FFE27A" else "#FFB347"), s = 1.0))
        }
        val items = actors.sortedBy { actorPos(it); it.y }
        for (a in items) drawActor(a, dt, wh)
    }

    /** The foreman (the mason on the storey) says something; it stays until replaced. */
    /** Eases the camera to the current storey (after [anchor] changed while the page is open). */
    fun refocus() { if (place == "tower") camT = camFor(cur) }
    /** Takes the foreman's bubble down. */
    fun hush() { overlays.removeAll { it.kind == Overlay.HOLD || it.kind == Overlay.SAY } }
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
        repair = Repair(now, f, les, (done.getOrNull(f - 1) ?: return false).sorted().indexOf(les)).apply { xs = crackXs(f, les) }
        onSound("crane_lower")
        return true
    }

    private fun stepRepair() {
        val r = repair ?: return
        val e = now - r.t
        crackY(r.f, r.les)?.let { r.y = it }
        if (e > R_START && e < R_DONE && now - r.tick > 210) { r.tick = now; onSound("trowel") }
        if (e > R_DONE && !r.fixed) {
            r.fixed = true
            cracks.getOrNull(r.f - 1)?.remove(r.les)
            onSound("repair"); cheer = 1600.0
            r.y?.let { cy -> for (i in 0 until 10) emit(CX + (rnd.nextDouble() - .5) * 2 * rad(r.f), cy - 2 + rnd.nextDouble() * 4, "star", hc("#FFE98A"), (rnd.nextDouble() - .5) * .03, -.02 - rnd.nextDouble() * .02, 700 + rnd.nextDouble() * 400) }
            sign("修好了", "第 ${r.f} 层 · " + st.titles.getOrElse(r.f - 1) { "" })
        }
        if (e > R_DONE + 1050) { repair = null; onLaid() }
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
        cheer = 1700.0
        val y = topOf(a.f) + FH - 6 * a.k
        for (i in 0 until 7) emit(CX + (rnd.nextDouble() - .5) * 2 * rad(a.f), y - 5 + rnd.nextDouble() * 4, "star", hc("#FFE98A"), (rnd.nextDouble() - .5) * .03, -.02 - rnd.nextDouble() * .015, 600 + rnd.nextDouble() * 300)
        overlays.add(Overlay(Overlay.PLUS, "+1", "", (a.lx - 7).toFloat(), (y - 32).toFloat(), now))
    }

    private fun commit(a: Anim) {
        val d = done[a.f - 1]
        d.add(a.les)
        if (d.size >= 6) {
            onSound("lesson_done")
            reveal = Reveal(now, a.f)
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
