package com.babel.tower

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.babel.tower.ui.People
import com.babel.tower.ui.Pose
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Dumps every character role and animal in a few poses, scaled up, to build/shots/sprites.png for art review. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SpriteTest {
    @Test fun sprites() {
        val roles = listOf("carp", "kasa", "kimono", "sweeper", "tea", "alb", "mozo", "flam", "guit", "abuela", "flat", "hod", "guard", "gent", "lady", "kid")
        val poses = listOf(Pose(), Pose(front = true), Pose(happy = true, mouth = true), Pose(blink = true), Pose(tool = "brick", a = 3f to -7f)) + (1..8).map { Pose(leg = it) } + Pose(leg = 9, front = true, happy = true, a = 6f to -13f, b = -5f to -13f)
        val s = 1
        val cw = 76 * s; val ch = 76 * s
        val animals = listOf("cat", "hen", "corgi")
        val afr = listOf("w0", "w1", "sit0", "sit1")
        val W = cw * poses.size; val H = ch * roles.size + 42 * s * animals.size
        val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
        val c = Canvas(out); c.drawColor(Color.rgb(96, 70, 92))
        val p = Paint().apply { isFilterBitmap = false }
        roles.forEachIndexed { r, role ->
            poses.forEachIndexed { i, po ->
                val b = People.person(role, po)
                c.drawBitmap(Bitmap.createScaledBitmap(b, b.width * s, b.height * s, false), (i * cw).toFloat(), (r * ch).toFloat(), p)
            }
        }
        animals.forEachIndexed { a, k ->
            afr.forEachIndexed { i, f ->
                val b = People.animal(k, f, happy = i == 3)
                c.drawBitmap(Bitmap.createScaledBitmap(b, b.width * s, b.height * s, false), (i * cw).toFloat(), (roles.size * ch + a * 42 * s).toFloat(), p)
            }
        }
        File("build/shots").mkdirs()
        FileOutputStream("build/shots/sprites.png").use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
