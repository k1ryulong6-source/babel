package com.babel.tower.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.babel.tower.R

enum class Sound(val res: Int) {
    Tap(R.raw.sfx_tap), Page(R.raw.sfx_page), Correct(R.raw.sfx_correct), Wrong(R.raw.sfx_wrong),
    Brick(R.raw.sfx_brick), Laid(R.raw.sfx_laid), Repair(R.raw.sfx_repair), Whoosh(R.raw.sfx_whoosh), Hiss(R.raw.sfx_hiss), Clunk(R.raw.sfx_clunk),
}

/** Short 8-bit effects (synthesised by android/art/make_sfx.py). */
class Sfx(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("babel", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(prefs.getBoolean("sfx", true))
        private set
    private val pool = SoundPool.Builder().setMaxStreams(6)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = Sound.entries.associateWith { runCatching { pool.load(context, it.res, 1) }.getOrDefault(0) }

    fun play(s: Sound, volume: Float = 1f) {
        if (!enabled) return
        val id = ids[s] ?: return
        if (id != 0) pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun toggle() {
        enabled = !enabled
        prefs.edit().putBoolean("sfx", enabled).apply()
    }

    fun release() = pool.release()
}
