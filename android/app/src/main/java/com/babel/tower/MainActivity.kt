package com.babel.tower

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.provider.OpenableColumns
import com.babel.tower.ui.Incoming
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.babel.tower.ui.AppModel
import com.babel.tower.ui.BabelApp

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels { viewModelFactory { initializer { AppModel(applicationContext) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // a recreated activity gets its old intent again: what it shared was imported the first time
        if (savedInstanceState == null) take(intent)
        setContent { BabelApp(model) }
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); take(intent) }

    /** A link shared from the browser, or a book opened with the app, is imported on the reading page. */
    private fun take(i: Intent?) {
        i ?: return
        when (i.action) {
            Intent.ACTION_SEND -> {
                val t = i.getStringExtra(Intent.EXTRA_TEXT)
                val url = t?.let { Regex("https?://\\S+").find(it)?.value }
                if (url != null) model.incoming = Incoming.Link(url)
                else (i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)?.let { model.incoming = Incoming.File(it, nameOf(it)) }
            }
            Intent.ACTION_VIEW -> i.data?.let { u ->
                if (u.scheme == "http" || u.scheme == "https") model.incoming = Incoming.Link(u.toString()) else model.incoming = Incoming.File(u, nameOf(u))
            }
        }
    }

    private fun nameOf(u: Uri): String = runCatching {
        contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: u.lastPathSegment?.substringAfterLast('/') ?: "book"

    override fun onUserInteraction() { super.onUserInteraction(); model.touched = SystemClock.elapsedRealtime() }

    override fun onStart() { super.onStart(); model.inFront = true; model.touched = SystemClock.elapsedRealtime(); model.music.resume() }
    override fun onStop() { super.onStop(); model.inFront = false; model.music.pause() }
}
