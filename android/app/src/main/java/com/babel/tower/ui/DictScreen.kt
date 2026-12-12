package com.babel.tower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
    // the archive room: shelves and the card-catalogue chest above, the cards spread on the reading desk below
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val k = maxWidth.value / 390f      // dp per art px
        RoomBackdrop("r_archive_$lang", tile = "r_desk")
        Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing).padding(start = up(4), end = up(4), top = up(5)), verticalAlignment = Alignment.CenterVertically) {
            PixelButton(onBack, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("back") }
            Spacer(Modifier.weight(1f))
            WoodTitle("${Langs.long(lang)}词典", sub = results?.let { if (q.isBlank()) "藏书阁" else "${it.size} 条" })
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(up(26)))
        }
        // the search drawer label, sitting on the desk's edge
        Row(
            Modifier.offset(y = (262 * k).dp).fillMaxWidth().padding(horizontal = up(8)).frame("wood").padding(start = up(5), end = up(5), top = up(4), bottom = up(6)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(Modifier.fillMaxWidth().pixelNote(Color(0xFFFFFBF0), C.Out).padding(horizontal = up(3), vertical = up(2)), verticalAlignment = Alignment.CenterVertically) {
                PxIcon("search")
                Spacer(Modifier.width(up(3)))
                BasicTextField(
                    q, { q = it }, singleLine = true, textStyle = bodyStyle(16f), modifier = Modifier.weight(1f),
                    decorationBox = { inner -> Box { if (q.isEmpty()) Text("原文、读音或中文意思", style = bodyStyle(16f, C.Dash)); inner() } },
                )
            }
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(top = (306 * k).dp).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)).imePadding(),
            contentPadding = PaddingValues(start = up(6), end = up(6), top = up(4), bottom = up(6)),
        ) {
            items(results.orEmpty(), key = { it.word }) { e -> Entry(e) { model.speaker.say(e.word, lang) } }
            if (results == null) item { Text("正在打开词库…", style = pixelStyle(13f, Color.White, shadow = true), modifier = Modifier.padding(up(8))) }
        }
    }
}

/** One entry as an index card from the catalogue: headword over a red rule, senses, an example. */
@Composable
private fun Entry(e: DictEntry, onSpeak: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = up(5)).frame("paper").padding(start = up(9), end = up(8), top = up(6), bottom = up(8))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(e.word, style = if (e.word.length <= 10) pixelStyle(18f) else bodyStyle(18f, bold = true))
            Spacer(Modifier.width(up(4)))
            Text(e.reading, style = bodyStyle(13f, C.Sub), modifier = Modifier.weight(1f))
            SpeakButton(onSpeak)
        }
        Spacer(Modifier.height(up(2)))
        Box(Modifier.fillMaxWidth().height(up(1)).background(Color(0xFFE59A92)))
        Spacer(Modifier.height(up(2)))
        e.senses.take(4).forEachIndexed { i, (pos, zh) ->
            Row(Modifier.padding(top = up(2)), verticalAlignment = Alignment.Top) {
                Text("${i + 1}", style = pixelStyle(12f, C.Sub), modifier = Modifier.width(up(7)))
                if (pos.isNotBlank()) { Tag(pos, Color(0xFF4F7BD8)); Spacer(Modifier.width(up(3))) }
                Text(zh, style = bodyStyle(15f), modifier = Modifier.weight(1f))
            }
        }
        e.examples.firstOrNull()?.let { (s, zh) ->
            Spacer(Modifier.height(up(4)))
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Box(Modifier.width(up(1)).fillMaxHeight().background(C.PaperEdge))
                Spacer(Modifier.width(up(4)))
                Column(Modifier.weight(1f)) {
                    Text(s, style = bodyStyle(14f))
                    if (zh.isNotBlank()) Text(zh, style = bodyStyle(12f, C.Sub))
                }
            }
        }
        if (e.note.isNotBlank()) Text(e.note, style = bodyStyle(12f, C.Sub), modifier = Modifier.padding(top = up(3)))
    }
}
