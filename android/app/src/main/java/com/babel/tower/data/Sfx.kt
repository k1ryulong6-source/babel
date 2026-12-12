package com.babel.tower.data

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Sound effects made by Gemini (see android/docs/AUDIO_BRIEF.md); each key has 1–5 variants in res/raw/s_<key>[_n].ogg. */
enum class Sound(val key: String) {
    Tap("ui_tap"), Tab("ui_tab"), ToggleOn("ui_toggle_on"), ToggleOff("ui_toggle_off"), Error("ui_error"),
    Brick("ui_brick"), Lay("brick_lay"), Page("page_turn"), Step("step_next"),
    Correct("answer_right"), Wrong("answer_wrong"), Combo3("combo_3"), Combo5("combo_5"),
    Laid("lesson_done"), FloorDone("floor_done"), StageDone("stage_done"),
    Repair("repair"), RepairAll("repair_all"), Crack("crack_show"),
    Whoosh("crane_move"), CraneLower("crane_lower"), Hammer("hammer"), Trowel("trowel"), Dust("dust"),
    Hiss("door_steam"), Clunk("door_slam"), DoorClose("door_close"), DoorOpen("door_open"), Unlock("door_unlock"),
    LiftUp("lift_up"), LiftDown("lift_down"),
    Hello("npc_hello"), Jump("npc_jump"), Cheer("npc_cheer"), Drop("npc_drop"), Bird("bird"),
    LangJa("lang_ja"), LangEs("lang_es"), LangEn("lang_en"),
    WordPick("word_pick"), WordSave("word_save"), PhraseMark("phrase_mark"), Imported("import_done");

    companion object {
        fun lang(code: String) = when (code) { "ja" -> LangJa; "es" -> LangEs; else -> LangEn }
    }
}

class Sfx(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("babel", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(prefs.getBoolean("sfx", true))
        private set
    private val pool = SoundPool.Builder().setMaxStreams(8)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()

    @SuppressLint("DiscouragedApi")
    private fun raw(name: String) = ctx.resources.getIdentifier(name, "raw", ctx.packageName)

    private val ids: Map<Sound, IntArray> = Sound.entries.associateWith { s ->
        val res = (listOf("s_${s.key}") + (1..5).map { "s_${s.key}_$it" }).map(::raw).filter { it != 0 }
        res.map { runCatching { pool.load(ctx, it, 1) }.getOrDefault(0) }.filter { it != 0 }.toIntArray()
    }
    private var last = HashMap<Sound, Int>()

    fun play(s: Sound, volume: Float = 1f) {
        if (!enabled) return
        val v = ids[s] ?: return
        if (v.isEmpty()) return
        // vary the take, never the same one twice in a row
        var k = (Math.random() * v.size).toInt()
        if (v.size > 1 && k == last[s]) k = (k + 1) % v.size
        last[s] = k
        pool.play(v[k], volume, volume, 1, 0, 1f)
    }

    fun toggle() {
        enabled = !enabled
        prefs.edit().putBoolean("sfx", enabled).apply()
    }

    fun release() = pool.release()
}

/**
 * Two looping channels, a tune and an ambience (res/raw/m_<id>.ogg, trimmed to their loop points);
 * each fades out when the wanted id changes and the new one fades in.
 */
class Music(context: Context) {
    private val ctx = context.applicationContext
    private val prefs = ctx.getSharedPreferences("babel", Context.MODE_PRIVATE)
    var enabled by mutableStateOf(prefs.getBoolean("music", true))
        private set
    private val main = Handler(Looper.getMainLooper())

    private inner class Channel(val vol: Float) {
        var id = ""
        var mp: MediaPlayer? = null

        @SuppressLint("DiscouragedApi")
        fun want(next: String, level: Float = vol) {
            if (next == id) return
            id = next
            mp?.let { fadeOut(it) }
            mp = null
            if (next.isEmpty() || !enabled || paused) return
            val res = ctx.resources.getIdentifier("m_$next", "raw", ctx.packageName)
            if (res == 0) return
            val p = runCatching { MediaPlayer.create(ctx, res) }.getOrNull() ?: return
            p.isLooping = true
            p.setVolume(0f, 0f)
            p.start()
            mp = p
            fadeIn(p, level)
        }

        fun stop() { mp?.let { fadeOut(it) }; mp = null }
        fun restart() { val i = id; id = ""; want(i) }
    }

    private fun fadeIn(p: MediaPlayer, to: Float) {
        var k = 0
        val r = object : Runnable {
            override fun run() {
                k++
                val v = to * k / 12f
                runCatching { p.setVolume(v, v) }
                if (k < 12) main.postDelayed(this, 60)
            }
        }
        main.post(r)
    }

    private fun fadeOut(p: MediaPlayer) {
        var k = 12
        val r = object : Runnable {
            override fun run() {
                k--
                val v = 0.5f * k / 12f
                runCatching { p.setVolume(v, v) }
                if (k > 0) main.postDelayed(this, 50) else runCatching { p.stop(); p.release() }
            }
        }
        main.post(r)
    }

    private val tune = Channel(0.45f)
    private val amb = Channel(0.7f)
    private var paused = false

    /** Music for a screen: the tune id and the ambience id ("" for none). */
    fun play(tuneId: String, ambId: String = "", quiet: Boolean = false) {
        tune.want(tuneId, if (quiet) 0.28f else 0.45f)
        amb.want(ambId)
    }

    fun toggle() {
        enabled = !enabled
        prefs.edit().putBoolean("music", enabled).apply()
        if (enabled) { tune.restart(); amb.restart() } else { tune.stop(); amb.stop() }
    }

    fun pause() { paused = true; tune.stop(); amb.stop() }
    fun resume() { paused = false; tune.restart(); amb.restart() }
}
