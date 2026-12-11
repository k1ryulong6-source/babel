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
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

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


private val YEL_L = Color(0xFFFFE27A)
private val CAB = Color(0xFF1A1428)

/** Pixel-grid helpers: everything snaps to the art-pixel grid so rotated parts still read as pixel art. */
private class Px(val d: DrawScope, val u: Float) {
    fun q(v: Float) = floor(v / u) * u
    fun box(c: Color, x: Float, y: Float, w: Float, h: Float) = d.drawRect(c, Offset(q(x), q(y)), Size(w, h))
    /** Stamp a square of side s (device px) along a segment. */
    fun line(x0: Float, y0: Float, x1: Float, y1: Float, s: Float, c: Color) {
        val n = maxOf(1, (hypot(x1 - x0, y1 - y0) / u).toInt())
        for (k in 0..n) {
            val t = k / n.toFloat()
            box(c, x0 + (x1 - x0) * t - s / 2, y0 + (y1 - y0) * t - s / 2, s, s)
        }
    }
    /** Filled pixel disc of radius r art px. */
    fun disc(cx: Float, cy: Float, r: Int, c: Color) {
        for (dy in -r..r) {
            val h = sqrt((r * r - dy * dy).toFloat()).toInt()
            box(c, cx - h * u, cy + dy * u, (2 * h + 1) * u, u)
        }
    }
    /** A chunky yellow arm link with outline, highlight and shade. */
    fun link(ax: Float, ay: Float, bx: Float, by: Float, t: Int) {
        val len = hypot(bx - ax, by - ay).coerceAtLeast(1f)
        val nx = -(by - ay) / len; val ny = (bx - ax) / len
        line(ax, ay, bx, by, (t + 2) * u, HAZ)
        line(ax, ay, bx, by, t * u, YEL)
        val o = (t / 2f - 2f) * u
        line(ax + nx * o, ay + ny * o, bx + nx * o, by + ny * o, 2 * u, YEL_D)
        line(ax - nx * o, ay - ny * o, bx - nx * o, by - ny * o, 2 * u, YEL_L)
        // hazard chevrons near the far end
        for (k in 0 until 3) {
            val f = 1f - (0.12f + k * 0.07f)
            val cx = ax + (bx - ax) * f; val cy = ay + (by - ay) * f
            line(cx + nx * (t / 2f - 1) * u, cy + ny * (t / 2f - 1) * u, cx - nx * (t / 2f - 1) * u, cy - ny * (t / 2f - 1) * u, 2 * u, HAZ)
        }
    }
    fun joint(cx: Float, cy: Float, r: Int) {
        disc(cx, cy, r + 1, HAZ); disc(cx, cy, r, STEEL); disc(cx, cy, r - 3, STEEL_D)
        box(Color.White.copy(alpha = 0.6f), cx - (r - 2) * u, cy - (r - 1) * u, 2 * u, u)
    }
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
private fun seg(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)
private fun smooth(t: Float) = t * t * (3 - 2 * t)
private fun backOut(t: Float): Float { val s = 1.9f; val x = t - 1; return x * x * ((s + 1) * x + s) + 1 }

/** Drawer timeline (p 0..1). Keyframes shared by the page offsets and the arm. */
object Drawer {
    const val GRIP1 = 0.15f; const val PULL1 = 0.20f; const val LET1 = 0.45f
    const val GRIP2 = 0.62f; const val PULL2 = 0.66f; const val SEAT = 0.88f
    const val HA = 0.12f; const val HB = 0.88f      // handle x (fraction of width) at both ends of a pull

    /** Old page offset (fraction of width, left = negative) for dir = 1. */
    fun oldX(p: Float): Float = when {
        p < PULL1 -> 0f
        p < LET1 -> -(HB - HA) * smooth(seg(p, PULL1, LET1))
        else -> { val t = seg(p, LET1, 0.56f); lerp(-(HB - HA), -1.15f, 1 - (1 - t) * (1 - t)) }
    }
    /** New page offset for dir = 1: springs out of the cabinet, then the arm drags it home. */
    fun newX(p: Float): Float = when {
        p < LET1 -> 1.2f
        p < PULL2 -> lerp(1.05f, HB - HA, backOut(seg(p, LET1, 0.58f)))
        p < SEAT -> (HB - HA) * (1 - smooth(seg(p, PULL2, SEAT)))
        else -> 0f
    }
}

/**
 * Drawer transition: pages are drawers in a steel cabinet. A big industrial arm rises from a pedestal in the
 * middle of the screen, grips the handle on the current page and shoves that drawer shut; the next drawer
 * springs out, the arm grabs its handle and pulls it home, then folds away. dir = 1 pages travel right→left.
 */
@Composable
fun ArmDrawer(p: Float, dir: Int, bricks: List<Color>, old: @Composable () -> Unit, new: @Composable () -> Unit) {
    val u = LocalU.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat()
        val step = 2 * u
        fun snap(v: Float) = floor(v / step) * step
        val ox = snap(Drawer.oldX(p) * W) * dir
        val nx = snap(Drawer.newX(p) * W) * dir
        // cabinet interior behind the drawers
        Canvas(Modifier.fillMaxSize()) {
            val H = size.height
            brickWall(0f, 0f, W, H, u, bricks)
            drawRect(CAB.copy(alpha = 0.78f), Offset.Zero, size)
            val g = Px(this, u)
            for (fy in listOf(0.06f, 0.5f, 0.94f)) {
                val y = g.q(H * fy)
                g.box(HAZ, 0f, y - 3 * u, W, 7 * u); g.box(STEEL_D, 0f, y - 2 * u, W, 5 * u); g.box(STEEL, 0f, y - 2 * u, W, u)
                var x = 6 * u
                while (x < W) { g.box(STEEL, x, y, u, u); x += 18 * u }
            }
        }
        if (Drawer.newX(p) < 1.1f) Box(Modifier.fillMaxSize().offset { IntOffset(nx.toInt(), 0) }) { new() }
        if (Drawer.oldX(p) > -1.1f) Box(Modifier.fillMaxSize().offset { IntOffset(ox.toInt(), 0) }) { old() }
        Canvas(Modifier.fillMaxSize()) {
            val H = size.height
            val g = Px(this, u)
            val draw: DrawScope.() -> Unit = {
                val hy = g.q(H * 0.46f)
                /** Drawer front strip + handle on a page whose left edge is at px (left→right coordinates). */
                fun face(px: Float, edgeRight: Boolean, handleFrac: Float) {
                    val ex = if (edgeRight) px + W - 9 * u else px
                    g.box(Color.Black.copy(alpha = 0.35f), if (edgeRight) ex + 9 * u else ex - 4 * u, 0f, 4 * u, H)
                    g.box(HAZ, ex, 0f, 9 * u, H); g.box(STEEL, ex + u, 0f, 7 * u, H); g.box(Color.White.copy(alpha = 0.45f), ex + u, 0f, u, H)
                    var ry = 10 * u
                    while (ry < H) { g.box(STEEL_D, ex + 4 * u, ry, u, u); ry += 22 * u }
                    val hx = px + W * handleFrac
                    // handle: two brackets and a fat bar
                    g.box(HAZ, hx - 18 * u, hy - 9 * u, 36 * u, 18 * u)
                    g.box(STEEL_D, hx - 17 * u, hy - 8 * u, 34 * u, 16 * u)
                    g.box(STEEL, hx - 16 * u, hy - 7 * u, 32 * u, 4 * u)
                    for (bx in listOf(hx - 14 * u, hx + 10 * u)) { g.box(HAZ, bx, hy - 3 * u, 5 * u, 9 * u); g.box(STEEL, bx + u, hy - 2 * u, 3 * u, 7 * u) }
                    g.box(HAZ, hx - 13 * u, hy + 3 * u, 26 * u, 5 * u); g.box(YEL, hx - 12 * u, hy + 4 * u, 24 * u, 3 * u)
                }
                val oX = snap(Drawer.oldX(p) * W); val nX = snap(Drawer.newX(p) * W)
                if (Drawer.oldX(p) > -1.1f) face(oX, true, Drawer.HB)
                if (Drawer.newX(p) < 1.1f) face(nX, false, Drawer.HA)

                // ---- the arm ----
                val sx = g.q(W / 2)
                val rise = when { p < 0.12f -> 1 - smooth(seg(p, 0f, 0.12f)); p > 0.9f -> smooth(seg(p, 0.9f, 1f)); else -> 0f }
                val baseY = H + rise * 150 * u
                val shY = baseY - 40 * u
                val restX = sx; val restY = shY - 110 * u
                val hYgrip = hy + 4 * u
                // claw target (left→right coords)
                val (tx, ty) = when {
                    p < Drawer.GRIP1 -> { val t = smooth(seg(p, 0.04f, Drawer.GRIP1)); lerp(restX, W * Drawer.HB, t) to lerp(restY, hYgrip, t) }
                    p < Drawer.PULL1 -> W * Drawer.HB to hYgrip
                    p < Drawer.LET1 -> (W * Drawer.HB + snap(Drawer.oldX(p) * W)) to hYgrip
                    p < Drawer.GRIP2 -> { val t = smooth(seg(p, Drawer.LET1, Drawer.GRIP2)); lerp(W * Drawer.HA, W * Drawer.HB, t) to (hYgrip - 26 * u * sin(t * PI.toFloat())) }
                    p < Drawer.PULL2 -> W * Drawer.HB to hYgrip
                    p < Drawer.SEAT -> (W * Drawer.HA + snap(Drawer.newX(p) * W)) to hYgrip
                    else -> { val t = smooth(seg(p, Drawer.SEAT, 1f)); lerp(W * Drawer.HA, restX, t) to lerp(hYgrip, restY, t) }
                }
                val gripping = (p in Drawer.PULL1 - 0.02f..Drawer.LET1) || (p in Drawer.PULL2 - 0.02f..Drawer.SEAT)
                // IK: shoulder -> elbow -> wrist (wrist sits below the claw tips)
                val L1 = 120 * u; val L2 = 104 * u
                val wx = tx; val wy = ty + 20 * u
                var dx = wx - sx; var dy = wy - shY
                val d = hypot(dx, dy).coerceIn(L1 - L2 + 2 * u, L1 + L2 - 2 * u)
                val a = atan2(dy, dx)
                val b = acos(((L1 * L1 + d * d - L2 * L2) / (2 * L1 * d)).coerceIn(-1f, 1f))
                val ea = a - b
                val ex = sx + L1 * cos(ea); val ey = shY + L1 * sin(ea)
                val fa = atan2(wy - ey, wx - ex)
                val wxx = ex + L2 * cos(fa); val wyy = ey + L2 * sin(fa)
                // pedestal
                g.box(HAZ, sx - 34 * u, baseY - 16 * u, 68 * u, 40 * u)
                g.box(STEEL_D, sx - 33 * u, baseY - 15 * u, 66 * u, 40 * u)
                var hx = sx - 33 * u; var k = 0
                while (hx < sx + 33 * u) { g.box(if (k % 2 == 0) YEL else HAZ, hx, baseY - 15 * u, 6 * u, 5 * u); hx += 6 * u; k++ }
                g.box(HAZ, sx - 20 * u, baseY - 34 * u, 40 * u, 20 * u)
                g.box(YEL_D, sx - 19 * u, baseY - 33 * u, 38 * u, 18 * u)
                g.box(YEL, sx - 19 * u, baseY - 33 * u, 38 * u, 4 * u)
                for (rx in listOf(-15, -6, 3, 12)) g.box(HAZ, sx + rx * u, baseY - 24 * u, 2 * u, 2 * u)
                // hydraulic cylinder alongside the upper arm
                val pm = 0.45f
                val cx0 = sx + 14 * u * cos(ea + 1.4f); val cy0 = shY + 14 * u * sin(ea + 1.4f)
                val cx1 = sx + L1 * pm * cos(ea) + 9 * u * cos(ea + 1.57f); val cy1 = shY + L1 * pm * sin(ea) + 9 * u * sin(ea + 1.57f)
                g.line(cx0, cy0, cx1, cy1, 7 * u, HAZ); g.line(cx0, cy0, lerp(cx0, cx1, 0.6f), lerp(cy0, cy1, 0.6f), 5 * u, STEEL_D)
                g.line(lerp(cx0, cx1, 0.6f), lerp(cy0, cy1, 0.6f), cx1, cy1, 3 * u, Color(0xFFDDE2EA))
                g.link(sx, shY, ex, ey, 18)
                g.joint(sx, shY, 11)
                g.link(ex, ey, wxx, wyy, 13)
                g.joint(ex, ey, 9)
                // cable loop between joints
                val mx = (sx + ex) / 2 - 16 * u; val my = (shY + ey) / 2
                g.line(sx - 6 * u, shY, mx, my, 2 * u, Color(0xFF2A2A3A)); g.line(mx, my, ex - 4 * u, ey, 2 * u, Color(0xFF2A2A3A))
                // wrist + claw
                val f = atan2(ty - wyy, tx - wxx)
                val fx = cos(f); val fy = sin(f); val qx = -fy; val qy = fx
                g.joint(wxx, wyy, 7)
                val bx0 = wxx + fx * 6 * u; val by0 = wyy + fy * 6 * u
                g.line(wxx, wyy, bx0, by0, 12 * u, HAZ); g.line(wxx, wyy, bx0, by0, 10 * u, STEEL)
                val open = if (gripping) 3f else 8f
                for (s in listOf(-1f, 1f)) {
                    val r0x = bx0 + qx * s * 4 * u; val r0y = by0 + qy * s * 4 * u
                    val mx2 = r0x + fx * 8 * u + qx * s * open * u; val my2 = r0y + fy * 8 * u + qy * s * open * u
                    val tx2 = r0x + fx * 18 * u + qx * s * (open - 4) * u; val ty2 = r0y + fy * 18 * u + qy * s * (open - 4) * u
                    g.line(r0x, r0y, mx2, my2, 6 * u, HAZ); g.line(mx2, my2, tx2, ty2, 6 * u, HAZ)
                    g.line(r0x, r0y, mx2, my2, 4 * u, STEEL); g.line(mx2, my2, tx2, ty2, 4 * u, STEEL)
                    g.box(YEL, tx2 - u, ty2 - u, 2 * u, 2 * u)
                }
                // warning lamp on the turret blinks while the arm moves
                val lampOn = ((p * 24).toInt() % 2 == 0)
                g.box(HAZ, sx - 4 * u, baseY - 40 * u, 8 * u, 7 * u)
                g.box(if (lampOn) Color(0xFFFF8A3C) else Color(0xFF8A3A20), sx - 3 * u, baseY - 39 * u, 6 * u, 5 * u)
                if (lampOn) g.box(Color(0x55FFB060), sx - 8 * u, baseY - 44 * u, 16 * u, 4 * u)
            }
            if (dir > 0) draw() else scale(-1f, 1f, pivot = Offset(size.width / 2, 0f)) { draw() }
        }
    }
}
