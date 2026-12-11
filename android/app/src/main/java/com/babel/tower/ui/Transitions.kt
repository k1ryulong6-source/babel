package com.babel.tower.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import kotlin.math.floor

private val STEEL = Color(0xFF8E96A8)
private val STEEL_D = Color(0xFF4A4E6E)
private val YEL = Color(0xFFF2C230)
private val YEL_D = Color(0xFFC8901E)
private val HAZ = Color(0xFF2A1830)
private val MORTAR = Color(0xFFE6C9A0)

/** Running-bond brick wall filling [x0,x1)×[y0,y1) (device px, u = px per art px). */
private fun DrawScope.brickWall(x0: Float, y0: Float, x1: Float, y1: Float, u: Float, bricks: List<Color>, bw: Int = 16, bh: Int = 8) {
    drawRect(MORTAR, Offset(x0, y0), Size(x1 - x0, y1 - y0))
    var row = 0
    var y = y0
    while (y < y1) {
        var x = x0 - (if (row % 2 == 1) bw / 2 * u else 0f)
        var k = 0
        while (x < x1) {
            val shade = ((row * 7 + k * 3) % 11)
            val base = if (shade == 0) bricks[2] else bricks[1]
            drawRect(base, Offset(x + u, y + u), Size((bw - 1) * u, (bh - 1) * u))
            drawRect(bricks[0], Offset(x + u, y + u), Size((bw - 1) * u, u))
            drawRect(bricks[2], Offset(x + u, y + (bh - 1) * u), Size((bw - 1) * u, u * 0f + u * 0))
            if (shade == 4) drawRect(bricks[2], Offset(x + 4 * u, y + 3 * u), Size(u, u))
            x += bw * u; k++
        }
        y += bh * u; row++
    }
}

/** Yellow steel girder with hazard stripes along the top of the screen. */
private fun DrawScope.girder(x0: Float, y: Float, w: Float, u: Float) {
    val h = 10 * u
    drawRect(HAZ, Offset(x0, 0f), Size(w, y + h))
    drawRect(YEL, Offset(x0, y + u), Size(w, h - 2 * u))
    drawRect(YEL_D, Offset(x0, y + h - 3 * u), Size(w, 2 * u))
    // hazard stripes above the lattice
    var hx = x0
    while (hx < x0 + w) {
        for (k in 0 until 4) { drawRect(YEL, Offset(hx + k * u, k * u + u), Size(4 * u, u)) }
        hx += 10 * u
    }
    // lattice diagonals
    var x = x0
    while (x < x0 + w) {
        for (k in 0 until 6) drawRect(HAZ, Offset(x + k * u, y + (2 + k) * u * 0.9f), Size(u, u))
        drawRect(HAZ, Offset(x, y + 2 * u), Size(u, 6 * u))
        x += 8 * u
    }
}

/**
 * Enter/leave a lesson: a crane girder swings in, the hook lowers a whole brick-wall panel over the screen
 * (it lands with a small bounce and dust), then hoists it away to reveal the next page. p: 0..1 cover, 1..2 reveal.
 */
@Composable
fun CraneWipe(p: Float, bricks: List<Color>) {
    if (p <= 0f || p >= 2f) return
    val u = LocalU.current
    Canvas(Modifier.fillMaxSize()) {
        val W = size.width; val H = size.height
        fun q(v: Float) = floor(v / u) * u
        // girder slides in from the right (0..0.18) and out to the left (1.8..2)
        val gx = when {
            p < 0.18f -> W * (1 - p / 0.18f)
            p > 1.8f -> -W * ((p - 1.8f) / 0.2f)
            else -> 0f
        }
        // panel: top edge from -H to 0 (0.18..0.82, accelerating), bounce, hold, hoist (1.05..1.75)
        val rest = 46 * u     // panel top when landed (girder band above it)
        val top = when {
            p < 0.18f -> -H
            p < 0.82f -> { val t = (p - 0.18f) / 0.64f; -H + (H + rest) * t * t }
            p < 0.88f -> rest - 4 * u
            p < 1.05f -> rest
            p < 1.75f -> { val t = (p - 1.05f) / 0.7f; rest - (H + rest) * t * t }
            else -> -H
        }.let(::q)
        val beamY = 26 * u
        // a sky band behind the girder while covered, so the machinery reads
        val bandA = when { p < 0.2f -> 0f; p < 0.82f -> (p - 0.2f) / 0.62f; p < 1.05f -> 1f; p < 1.75f -> 1f - (p - 1.05f) / 0.7f; else -> 0f }
        if (bandA > 0f) drawRect(C.Sky.copy(alpha = bandA), Offset(0f, 0f), Size(W, rest))
        if (top > -H) {
            brickWall(0f, top, W, top + H, u, bricks)
            drawRect(HAZ, Offset(0f, top - 6 * u), Size(W, 7 * u))
            drawRect(STEEL, Offset(0f, top - 5 * u), Size(W, 4 * u))
            drawRect(Color.White.copy(alpha = 0.5f), Offset(0f, top - 5 * u), Size(W, u))
            val hookX = q(W / 2)
            val hookY = q(top - 20 * u)
            for (lx in listOf(W * 0.2f, W * 0.8f)) {
                val x0 = q(lx); val y0 = top - 6 * u
                val steps = 18
                for (k in 0..steps) {
                    val t = k / steps.toFloat()
                    drawRect(if (k % 2 == 0) STEEL_D else STEEL, Offset(q(x0 + (hookX - x0) * t), q(y0 + (hookY + 8 * u - y0) * t)), Size(2 * u, 2 * u))
                }
                drawRect(HAZ, Offset(x0 - u, y0 - 2 * u), Size(4 * u, 3 * u))
            }
            if (hookY > beamY) {
                drawRect(HAZ, Offset(hookX - u, beamY), Size(u, hookY - beamY))
                drawRect(HAZ, Offset(hookX + u, beamY), Size(u, hookY - beamY))
            }
            drawRect(HAZ, Offset(hookX - 6 * u, hookY - 2 * u), Size(13 * u, 10 * u))
            drawRect(YEL, Offset(hookX - 5 * u, hookY - u), Size(11 * u, 8 * u))
            for (k in 0 until 4) drawRect(HAZ, Offset(hookX - 5 * u + k * 3 * u, hookY - u), Size(u, 8 * u))
            drawRect(STEEL_D, Offset(hookX - u, hookY + 7 * u), Size(3 * u, 3 * u))
        }
        // dust when the panel lands
        if (p in 0.8f..1.02f) {
            val t = (p - 0.8f) / 0.22f
            for (i in 0 until 14) {
                val dx = (i - 7) * 14 * u * (0.4f + t)
                val y = H - (3 + (i % 3) * 3) * u - t * 10 * u
                drawRect(Color(0xCCF4E2B8), Offset(q(W / 2 + dx * 3.2f), q(y)), Size(3 * u, 3 * u))
            }
        }
        // girder + trolley on top
        girder(gx, 6 * u, W, u)
        // trolley riding under the girder
        drawRect(HAZ, Offset(gx + q(W / 2) - 9 * u, 16 * u), Size(19 * u, 10 * u))
        drawRect(STEEL, Offset(gx + q(W / 2) - 8 * u, 17 * u), Size(17 * u, 8 * u))
        drawRect(HAZ, Offset(gx + q(W / 2) - 6 * u, 24 * u), Size(3 * u, 3 * u)); drawRect(HAZ, Offset(gx + q(W / 2) + 4 * u, 24 * u), Size(3 * u, 3 * u))
    }
}

private val FORK = listOf(
    "....kkkkkkkkkk..........kk......",
    "....kgggggggggk.........kgk.....",
    "....kgk.....kgk.........kgk.....",
    "....kgk.....kgk.........kgk.....",
    "....kgk..kk.kgk.........kgk.....",
    "....kgk.kSSk.kgk........kgk.....",
    "....kgk.kSSk.kgk........kgk.....",
    "....kgk.kBBk.kgk........kgk.....",
    ".kkkkkkkkBBkkkkkkkkkk...kgk.....",
    "kyYYYYYYYYYYYYYYYYYYYk..kgk.....",
    "kYYYYYYYYYYYYYYYYYYYYYkkkgk.....",
    "kYkkkYYYYYYYYYYYYYYYYYYkkgkkkkkk",
    "kYkrkYYYYYYYYYYYYYYYYYYkkgkddddd",
    "kYkkkYYYYYYYYYYYYYYYYYYkkgkkkkkk",
    "kyyyyyyyyyyyyyyyyyyyyyyk.kk.....",
    "kkkkkkkkkkkkkkkkkkkkkkkk........",
)
private val WHEEL = listOf(
    listOf("..kkkkk..", ".kDDDDDk.", "kDDhhhDDk", "kDDhDhDDk", ".kDDDDDk.", "..kkkkk.."),
    listOf("..kkkkk..", ".kDDDDDk.", "kDDhDhDDk", "kDDhhhDDk", ".kDDDDDk.", "..kkkkk.."),
)
private val FORK_PAL = mapOf(
    'k' to HAZ, 'Y' to YEL, 'y' to YEL_D, 'g' to STEEL, 'd' to STEEL_D, 'D' to Color(0xFF3A3448), 'h' to Color(0xFFC9D0DC),
    'r' to Color(0xFFE2584E), 'S' to Color(0xFFFFD2A6), 'B' to Color(0xFF3E6FC8),
)

/**
 * Tab change: a forklift drives across pushing a tall stack of bricks; the old page is shoved off ahead of the
 * stack and the new page follows behind the forklift. dir = 1 drives left→right, -1 right→left.
 */
@Composable
fun ForkliftPush(p: Float, dir: Int, bricks: List<Color>, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val u = LocalU.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat()
        val S = 3 * u                       // forklift sprite scale (device px per sprite px)
        val slabW = 44 * u
        val forkW = 32 * S
        val G = slabW + forkW
        val pos = floor(p * (W + G) / (2 * u)) * (2 * u)
        val oldX = if (dir > 0) pos else -pos
        val newX = if (dir > 0) pos - G - W else W - pos + G
        Box(Modifier.fillMaxSize().offset { IntOffset(newX.toInt(), 0) }) { new() }
        Box(Modifier.fillMaxSize().offset { IntOffset(oldX.toInt(), 0) }) { old() }
        Canvas(Modifier.fillMaxSize()) {
            val H = size.height
            val draw: DrawScope.() -> Unit = {
                // in left→right coordinates: slab right edge at pos, forklift behind it
                val sx = pos - slabW
                drawRect(HAZ, Offset(sx - u, 0f), Size(slabW + 2 * u, H))
                // a stack of strapped brick cubes on pallets, floor to ceiling
                val cube = 40 * u
                var cy = H - 12 * u
                var n = 0
                while (cy > -cube) {
                    val top = cy - cube
                    brickWall(sx, top, sx + slabW, cy - 5 * u, u, bricks, bw = 11, bh = 6)
                    drawRect(Color(0xFF6A3E26), Offset(sx - u, cy - 5 * u), Size(slabW + 2 * u, 5 * u))
                    drawRect(Color(0xFFC98A4E), Offset(sx, cy - 4 * u), Size(slabW, 2 * u))
                    for (k in 0 until 3) drawRect(Color(0xFF6A3E26), Offset(sx + (4 + k * 17) * u, cy - 2 * u), Size(4 * u, 2 * u))
                    for (bx in listOf(sx + 9 * u, sx + slabW - 11 * u)) {
                        drawRect(STEEL, Offset(bx, top), Size(2 * u, cube - 5 * u))
                        drawRect(Color.White.copy(alpha = 0.4f), Offset(bx, top), Size(u, cube - 5 * u))
                    }
                    cy = top; n++
                }
                val fx = sx - forkW + 6 * S
                val fy = H - 7 * u - 21 * S
                FORK.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> FORK_PAL[ch]?.let { drawRect(it, Offset(fx + i * S, fy + j * S), Size(S, S)) } } }
                val wf = WHEEL[((pos / (4 * u)).toInt()) % 2]
                for (wx in listOf(1, 16)) wf.forEachIndexed { j, row -> row.forEachIndexed { i, ch -> FORK_PAL[ch]?.let { drawRect(it, Offset(fx + (wx + i) * S, fy + (15 + j) * S), Size(S, S)) } } }
                // exhaust puffs
                val puff = ((pos / (6 * u)).toInt()) % 3
                drawRect(Color(0xAAD8D0C8), Offset(fx - (3 + puff * 3) * S, fy + (8 - puff) * S), Size(2 * S, 2 * S))
            }
            if (dir > 0) draw() else scale(-1f, 1f, pivot = Offset(size.width / 2, 0f)) { draw() }
        }
    }
}
