package com.babel.tower

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.ui.Stage
import com.babel.tower.ui.TowerWorld
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

/** Records the tower scene's animations as raw RGBA frames (390 x 844, 30 fps) in build/shots/reel, for review clips. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ReelTest {
    private val dir = File("build/shots/reel").apply { mkdirs() }
    private val all = (0..5).toSet()

    private fun world(place: String = "tower") = ApplicationProvider.getApplicationContext<Context>().let { TowerWorld(it.resources, it.packageName) }.apply { this.place = place }

    private fun reel(name: String, w: TowerWorld, seconds: Double, act: Map<Int, () -> Unit> = emptyMap(), warm: Int = 2000) {
        val bm = Bitmap.createBitmap(390, 844, Bitmap.Config.ARGB_8888)
        var t = 0.0
        while (t < warm) { w.render(bm, t); t += 50 }
        BufferedOutputStream(FileOutputStream(File(dir, "$name.raw")), 1 shl 20).use { out ->
            val buf = ByteBuffer.allocate(390 * 844 * 4)
            for (i in 0 until (seconds * 30).toInt()) {
                act[i]?.invoke()
                w.render(bm, t); t += 1000.0 / 30
                buf.rewind(); bm.copyPixelsToBuffer(buf); out.write(buf.array())
            }
        }
    }

    private fun stage(lang: String, full: Int, more: Set<Int>, cracked: List<Set<Int>> = emptyList(), tiers: Int = 1) =
        Stage(lang, 8, List(full) { all } + listOf(more), full + 1, tiers, List(8) { "" }, cracked)

    @Test fun idleJa() { val w = world(); w.set(stage("ja", 3, setOf(0, 1))); reel("idle_ja", w, 4.0) }
    @Test fun idleEs() { val w = world(); w.set(stage("es", 3, setOf(0, 1))); reel("idle_es", w, 2.0) }
    @Test fun idleEn() { val w = world(); w.set(stage("en", 4, setOf(0, 1))); reel("idle_en", w, 2.0) }
    @Test fun lay() { val w = world(); w.set(stage("ja", 2, setOf(0, 1))); reel("lay", w, 5.0, mapOf(6 to { w.startLay(3, 2); Unit })) }
    @Test fun cap() { val w = world(); w.set(stage("ja", 2, setOf(0, 1, 2, 3, 4))); reel("cap", w, 9.0, mapOf(6 to { w.startLay(3, 5); Unit })) }
    @Test fun repair() { val w = world(); w.set(stage("ja", 2, setOf(0, 1), listOf(setOf(1, 4), setOf(2)))); reel("repair", w, 5.0, mapOf(6 to { w.startRepair(2, 2); Unit })) }
    @Test fun trip() { val w = world(); w.set(stage("ja", 3, setOf(0, 1))); reel("trip", w, 4.0, mapOf(6 to { w.travel(stage("es", 2, setOf(0))) })) }
    @Test fun kiln() { val w = world("kilnroom"); w.set(stage("ja", 3, setOf(0, 1))); reel("kiln", w, 3.0) }
}
