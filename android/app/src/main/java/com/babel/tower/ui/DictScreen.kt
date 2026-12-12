package com.babel.tower.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.babel.tower.data.DictEntry
import com.babel.tower.data.Langs
import kotlinx.coroutines.delay

@Composable
fun DictScreen(model: AppModel, onBack: () -> Unit, initial: String = "") {
    val lang = model.progress.lang
    var q by remember { mutableStateOf(initial) }
    var results by remember { mutableStateOf<List<DictEntry>?>(null) }
    LaunchedEffect(q, lang) {
        delay(150)
        val hits = model.dict.search(lang, q)
        val w = q.trim()
        results = if (w.isEmpty() || hits.any { it.word.equals(w, true) }) hits else {
            model.dict.prepare(lang)
            val more = model.dict.find(lang, w)
            if (more != null && hits.none { it.word == more.word }) listOf(more) + hits else hits
        }
    }
    Box(Modifier.fillMaxSize()) {
        RoomBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Column(Modifier.fillMaxWidth().padding(up(4)).pixelPanel().padding(horizontal = up(8), vertical = up(6))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelButton(onBack, Modifier.size(up(22), up(22)), pal = Pal.Cream) { Text("←", style = pixelStyle(13f)) }
                    Spacer(Modifier.width(up(4)))
                    Sprite(Icons.GLASS, Icons.pal)
                    Spacer(Modifier.width(up(3)))
                    Text("${Langs.long(lang)}词典", style = pixelStyle(15f))
                    Spacer(Modifier.weight(1f))
                    results?.let { Text(if (q.isBlank()) "输入单词或中文" else "${it.size} 条", style = pixelStyle(11f, C.Sub)) }
                }
                Spacer(Modifier.height(up(4)))
                BasicTextField(
                    q, { q = it }, singleLine = true, textStyle = bodyStyle(16f),
                    modifier = Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(horizontal = up(4), vertical = up(4)),
                    decorationBox = { inner ->
                        Box { if (q.isEmpty()) Text("查词：原文、读音或中文意思", style = bodyStyle(16f, C.Dash)); inner() }
                    },
                )
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = up(4), vertical = up(3))) {
                items(results.orEmpty(), key = { it.word }) { e -> Entry(e) { model.speaker.say(e.word, lang) } }
                if (results == null) item { Text("正在打开词库…", style = pixelStyle(13f, Color.White, shadow = true), modifier = Modifier.padding(up(8))) }
            }
        }
    }
}

@Composable
private fun Entry(e: DictEntry, onSpeak: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = up(5)).pixelPanel(shadow = false).padding(horizontal = up(8), vertical = up(6))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.word, style = if (e.word.length <= 10) pixelStyle(17f) else bodyStyle(17f, bold = true))
            Spacer(Modifier.width(up(4)))
            Text(e.reading, style = bodyStyle(13f, C.Sub), modifier = Modifier.weight(1f))
            SpeakButton(onSpeak)
        }
        e.senses.take(4).forEach { (pos, zh) ->
            Row(Modifier.padding(top = up(2)), verticalAlignment = Alignment.Top) {
                if (pos.isNotBlank()) { Tag(pos, Color(0xFF4F7BD8)); Spacer(Modifier.width(up(3))) }
                Text(zh, style = bodyStyle(14f))
            }
        }
        e.examples.firstOrNull()?.let { (s, zh) ->
            Spacer(Modifier.height(up(3)))
            Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) {
                Text(s, style = bodyStyle(13f))
                if (zh.isNotBlank()) Text(zh, style = bodyStyle(12f, C.Sub))
            }
        }
        if (e.note.isNotBlank()) Text(e.note, style = bodyStyle(12f, C.Sub), modifier = Modifier.padding(top = up(2)))
    }
}
