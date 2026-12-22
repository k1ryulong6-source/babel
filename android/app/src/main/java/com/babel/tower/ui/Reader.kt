package com.babel.tower.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Article
import com.babel.tower.data.DictEntry
import com.babel.tower.data.Phrase
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.Sound
import com.babel.tower.data.TextMap
import com.babel.tower.data.Translate
import kotlinx.coroutines.launch

private sealed interface Pick {
    val range: IntRange
    /** One word: its entry (null = not found), loading while [done] is false. */
    data class Word(override val range: IntRange, val surface: String, val entry: DictEntry?, val done: Boolean) : Pick
    /** A phrase, clause or sentence picked by long-press and drag. */
    data class Span(override val range: IntRange) : Pick
}

private val PhrTint = Color(0x553FA9F5)
private val ColTint = Color(0x5556B85C)

/** Reader: tap a word to look it up; long-press and drag to pick a phrase or sentence and translate it. */
@Composable
fun ReaderScreen(model: AppModel, articleId: String, onBack: () -> Unit) {
    val a: Article = model.articles.get(articleId) ?: run { onBack(); return }
    ReaderView(model, a, onBack)
}

/** One section of a book: read like an article, remembering how far down the learner got, with the next section at the end. */
@Composable
fun ChapterScreen(model: AppModel, bookId: String, i: Int, onBack: () -> Unit, onGo: (Int) -> Unit) {
    val b = model.books.get(bookId) ?: run { onBack(); return }
    val text = remember(bookId, i) { model.books.text(bookId, i) } ?: run { onBack(); return }
    val ch = b.chapters.getOrNull(i) ?: run { onBack(); return }
    val a = remember(bookId, i) { Article("$bookId#$i", b.lang, if (b.chapters.size > 1) ch.title else b.title, text, b.created) }
    val scroll = rememberScrollState(if (b.at == i) b.scroll else 0)
    LaunchedEffect(bookId, i) { model.books.mark(bookId, i, scroll.value) }
    androidx.compose.runtime.DisposableEffect(bookId, i) { onDispose { model.books.mark(bookId, i, scroll.value) } }
    ReaderView(model, a, onBack, scroll, sub = if (b.chapters.size > 1) "${b.title} · ${i + 1}/${b.chapters.size}" else null) {
        if (b.chapters.size > 1) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(up(4))) {
            if (i > 0) PixelButton({ onGo(i - 1) }, Modifier.weight(0.4f).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream) { Text("上一章", style = pixelStyle(13f)) }
            if (i < b.chapters.size - 1) BrickButton({ onGo(i + 1) }, Modifier.weight(0.6f).heightIn(min = up(30)), frame = "orange") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("下一章", style = pixelStyle(14f, Color.White, shadow = true))
                    Text(b.chapters[i + 1].title, style = pixelStyle(10f, Color(0xFFFFE8C8)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            } else Box(Modifier.weight(0.6f).frame("cream").padding(up(6)), contentAlignment = Alignment.Center) { Text("读完了这本书", style = pixelStyle(13f, C.Good)) }
        }
    }
}

@Composable
private fun ReaderView(
    model: AppModel, a: Article, onBack: () -> Unit, scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    sub: String? = null, footer: (@Composable () -> Unit)? = null,
) {
    val lang = a.lang
    var map by remember { mutableStateOf<TextMap?>(null) }
    LaunchedEffect(lang, a.text) { model.dict.prepare(lang); map = model.dict.textMap(lang, a.text) }
    var pick by remember { mutableStateOf<Pick?>(null) }
    var dragSel by remember { mutableStateOf<IntRange?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sfx = LocalSfx.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val accent = Color(0xFFB6503F)

    fun openWord(start: Int, end: Int, base: String, why: String) {
        val surface = a.text.substring(start, end)
        pick = Pick.Word(start until end, surface, null, false)
        sfx?.play(Sound.WordPick)
        scope.launch {
            val e = model.dict.find(lang, surface, base, why)
            val cur = pick
            if (cur is Pick.Word && cur.range == start until end) pick = cur.copy(entry = e, done = true)
        }
    }

    fun openSpan(r: IntRange) {
        val m = map ?: return
        val t = m.toksIn(r.first, r.last + 1)
        if (t.size == 1 && t[0].start == r.first && t[0].end == r.last + 1 && m.phrasesIn(r.first, r.last + 1).isEmpty()) openWord(t[0].start, t[0].end, t[0].base, t[0].why)
        else { pick = Pick.Span(r); sfx?.play(Sound.Page) }
    }

    val prefs = androidx.compose.ui.platform.LocalContext.current.getSharedPreferences("ui", 0)
    var size by remember { mutableStateOf(prefs.getFloat("reader_size", 17f).let { v -> SIZES.minBy { kotlin.math.abs(it - v) } }) }
    // reading at the window of the reading room
    val world = rememberWorld()
    remember(world) { world.place = "studyroom"; world.site = true; world.set(stageFor(model, model.progress.lang, model.progress.done)); 0 }
    LaunchedEffect(Unit) { world.look(-8.0) }
    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
                PixelButton(onBack, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("back") }
                Spacer(Modifier.width(up(4)))
                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.frame("wood").padding(start = up(7), end = up(7), top = up(4), bottom = up(6)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(a.title, style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (map == null) "开词库…" else sub ?: "点词查意思 · 长按选句子", style = pixelStyle(10f, Color(0xFFFFE3B0)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(up(4)))
                PixelButton({ size = SIZES[(SIZES.indexOf(size) + 1) % SIZES.size]; prefs.edit().putFloat("reader_size", size).apply() },
                    Modifier.size(up(26), up(27)).semantics { contentDescription = "字号" }, pal = Pal.Cream) { Text("字", style = pixelStyle(size)) }
            }
            Spacer(Modifier.height(up(20)))
            // one open page: the text scrolls inside it, how far you are runs along its foot
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = up(4)).frame("cream").padding(start = up(5), end = up(5), top = up(5), bottom = up(7))) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = up(6), vertical = up(3))) {
                    val m = map
                    val sel = dragSel ?: pick?.range
                    val text = buildAnnotatedString {
                        append(a.text)
                        m?.phrases?.forEach { p -> addStyle(SpanStyle(background = if (p.col) ColTint else PhrTint), p.start, p.end) }
                        sel?.let { r -> addStyle(SpanStyle(background = C.Gold, color = accent, textDecoration = TextDecoration.Underline), r.first, r.last + 1) }
                    }
                    Text(
                        text, style = bodyStyle(size).copy(lineHeight = bodyStyle(size).fontSize * 1.75f),
                        onTextLayout = { layout = it },
                        modifier = Modifier.pointerInput(m) {
                            if (m == null) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                var cancelled = false
                                val inTime = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                    if (waitForUpOrCancellation() == null) cancelled = true
                                } != null
                                if (cancelled) return@awaitEachGesture
                                val l = layout ?: return@awaitEachGesture
                                val off = l.getOffsetForPosition(down.position)
                                if (inTime) {
                                    val t = m.nearTok(off)
                                    if (t != null) openWord(t.start, t.end, t.base, t.why) else pick = null
                                    return@awaitEachGesture
                                }
                                // Long press: start from the phrase (or word) under the finger, drag to stretch it.
                                val anchor = m.phraseAt(off)?.let { it.start until it.end } ?: m.nearTok(off)?.let { it.start until it.end } ?: return@awaitEachGesture
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                sfx?.play(Sound.PhraseMark)
                                pick = null
                                dragSel = anchor
                                while (true) {
                                    val ev = awaitPointerEvent()
                                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) { c.consume(); break }
                                    if (c.positionChange() != Offset.Zero) c.consume()
                                    val t = m.nearTok(l.getOffsetForPosition(c.position)) ?: continue
                                    dragSel = minOf(anchor.first, t.start) until maxOf(anchor.last + 1, t.end)
                                }
                                val r = dragSel ?: anchor
                                dragSel = null
                                openSpan(r)
                            }
                        },
                    )
                    Spacer(Modifier.height(up(10)))
                    if (footer != null) footer()
                    Spacer(Modifier.height(up(if (pick != null) 130 else 6)))
                }
                Spacer(Modifier.height(up(4)))
                Row(Modifier.padding(horizontal = up(6)), verticalAlignment = Alignment.CenterVertically) {
                    val f = if (scroll.maxValue == 0) 1f else scroll.value / scroll.maxValue.toFloat()
                    BrickBar(f, Modifier.weight(1f), n = 16, colors = model.sceneBrick(lang))
                    Spacer(Modifier.width(up(4)))
                    Text("${(f * 100).toInt()}%", style = pixelStyle(11f, C.Sub), modifier = Modifier.width(up(18)))
                }
            }
        }
        when (val p = pick) {
            is Pick.Word -> WordCard(model, lang, p.surface, p.entry, p.done, onClose = { pick = null })
            is Pick.Span -> map?.let { m ->
                SpanCard(model, a, m, p.range,
                    onWord = { t -> openWord(t.start, t.end, t.base, t.why) },
                    onExpand = { r -> pick = Pick.Span(r) },
                    onClose = { pick = null })
            }
            null -> {}
        }
    }
}

/** The sentence around [r]: out to the nearest sentence marks or line breaks. */
private fun sentenceOf(text: String, r: IntRange): IntRange {
    val ends = "。！？!?\n.;；"
    var s = r.first
    while (s > 0 && text[s - 1] !in ends) s--
    var e = r.last + 1
    while (e < text.length && text[e - 1] !in ends) e++
    while (s < e && text[s].isWhitespace()) s++
    while (e > s && text[e - 1].isWhitespace()) e--
    return s until e
}

/** Text sizes of the reader, cycled with the 字 button. */
private val SIZES = listOf(15f, 17f, 20f, 23f)

private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

@Composable
private fun SpanCard(model: AppModel, a: Article, m: TextMap, r: IntRange, onWord: (com.babel.tower.data.Tok) -> Unit, onExpand: (IntRange) -> Unit, onClose: () -> Unit) {
    val lang = a.lang
    val sfx = LocalSfx.current
    val text = a.text.substring(r.first, r.last + 1).replace(Regex("\\s+"), " ").trim()
    val exact: Phrase? = m.phrases.firstOrNull { it.start == r.first && it.end == r.last + 1 }
    val inside = m.phrasesIn(r.first, r.last + 1).filter { it !== exact }.distinctBy { it.base }
    val words = m.toksIn(r.first, r.last + 1).distinctBy { it.base }.take(14)
    val course = remember(r) {
        val n = norm(text)
        a.pairs.firstOrNull { (src, _) -> val s = norm(src); n.length >= 4 && s.contains(n) && n.length * 10 >= s.length * 6 }?.second
    }
    var mt by remember(r) { mutableStateOf<String?>(null) }
    var mtFail by remember(r) { mutableStateOf(false) }
    LaunchedEffect(r) {
        if (course == null && exact == null) Translate.zh(lang, text).onSuccess { mt = it }.onFailure { mtFail = true }
    }
    val gloss = remember(r) { mutableStateMapOf<String, String>() }
    LaunchedEffect(r) {
        for (w in words) model.dict.find(lang, a.text.substring(w.start, w.end), w.base, w.why)?.let { e -> gloss[w.base] = e.senses.firstOrNull()?.second.orEmpty().substringBefore('；').take(16) }
    }
    val sentence = sentenceOf(a.text, r)
    val zh = exact?.zh ?: course ?: mt
    val short = if (lang == "ja") text.length <= 24 else text.split(' ').size <= 8
    val has = model.progress.hasCard(lang, exact?.base ?: text)

    DockSheet(onClose) { close ->
        Row(verticalAlignment = Alignment.Top) {
            Text(text, style = bodyStyle(16f), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(up(3)))
            SpeakButton { model.speaker.say(text, lang) }
            Spacer(Modifier.width(up(3)))
            CloseKey { close {} }
        }
        Spacer(Modifier.height(up(3)))
        Column(Modifier.fillMaxWidth().heightIn(max = up(190)).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                when {
                    exact != null -> Tag(if (exact.col) "固定搭配" else if (lang == "ja") "惯用句" else "短语", if (exact.col) Color(0xFF56B85C) else Color(0xFF3F8FD8))
                    course != null -> Tag("课文译文", Color(0xFFB6503F))
                    else -> Tag("机器翻译", Color(0xFF8A7F99))
                }
            }
            Spacer(Modifier.height(up(2)))
            when {
                zh != null -> Text(zh, style = bodyStyle(15f))
                mtFail -> Text("第一次翻译要联网下载${if (lang == "ja") "日" else if (lang == "es") "西" else "英"}中语言包（约 30MB），下载后离线也能用。", style = bodyStyle(13f, C.Sub))
                else -> Text("翻译中…", style = bodyStyle(13f, C.Sub))
            }
            if (inside.isNotEmpty()) {
                Spacer(Modifier.height(up(4)))
                Text("里面的短语和搭配", style = pixelStyle(11f, C.Sub))
                inside.forEach { p ->
                    Row(Modifier.padding(top = up(1)), verticalAlignment = Alignment.CenterVertically) {
                        Tag(if (p.col) "搭配" else "短语", if (p.col) Color(0xFF56B85C) else Color(0xFF3F8FD8))
                        Spacer(Modifier.width(up(3)))
                        Text("${p.base}  ${p.zh}", style = bodyStyle(13f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (words.size > 1) {
                Spacer(Modifier.height(up(4)))
                Text("逐词", style = pixelStyle(11f, C.Sub))
                words.forEach { w ->
                    Row(Modifier.fillMaxWidth().clickable { onWord(w) }.padding(vertical = up(1))) {
                        Text(w.base, style = bodyStyle(13f, Color(0xFF3B2340)), modifier = Modifier.width(up(64)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(gloss[w.base] ?: "…", style = bodyStyle(13f, C.Sub), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Spacer(Modifier.height(up(4)))
        Row {
            if (sentence != r) {
                PixelButton({ onExpand(sentence) }, Modifier.weight(1f).heightIn(min = up(28)), pal = Pal.Cream) { Text("选整句", style = pixelStyle(13f)) }
                Spacer(Modifier.width(up(3)))
            }
            if (short) BrickButton(
                {
                    val e = exact?.let { model.dict.phraseEntry(lang, it) }
                    model.progress.addCards(listOf(ReviewCard(e?.word ?: text, lang, "阅读", e?.reading.orEmpty(), e?.meaning ?: zh.orEmpty(),
                        a.text.substring(sentence.first, sentence.last + 1), "", 0, model.progress.today() + 1)))
                    sfx?.play(Sound.WordSave)
                },
                Modifier.weight(1f).heightIn(min = up(28)), frame = "orange", enabled = !has && zh != null,
            ) { Text(if (has) "已在修补清单" else "加入修补清单", style = pixelStyle(13f, if (has || zh == null) C.Sub else Color.White, shadow = !has && zh != null)) }
        }
    }
}

@Composable
private fun WordCard(model: AppModel, lang: String, surface: String, e: DictEntry?, done: Boolean, onClose: () -> Unit) {
    val sfx = LocalSfx.current
    val word = e?.word ?: surface
    val has = model.progress.hasCard(lang, word)
    DockSheet(onClose) { close ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(word, style = pixelStyle(18f))
            Spacer(Modifier.width(up(4)))
            Text(e?.reading.orEmpty(), style = bodyStyle(13f, C.Sub), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            SpeakButton { model.speaker.say(word, lang) }
            Spacer(Modifier.width(up(3)))
            CloseKey { close {} }
        }
        Spacer(Modifier.height(up(3)))
        when {
            !done -> Text("查词中…", style = bodyStyle(14f, C.Sub))
            e == null -> Text("词典里没有找到「$surface」。长按拖动可以连同前后的词一起翻译。", style = bodyStyle(14f, C.Sub))
            else -> {
                if (e.note.isNotBlank()) Text(e.note, style = bodyStyle(12f, Color(0xFF8A5A2B)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                e.senses.take(4).forEach { (pos, zh) ->
                    Row(Modifier.padding(top = up(1))) {
                        if (pos.isNotBlank()) { Tag(pos, Color(0xFF4F7BD8)); Spacer(Modifier.width(up(3))) }
                        Text(zh, style = bodyStyle(14f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
                e.examples.firstOrNull()?.let { (x, zh) ->
                    Spacer(Modifier.height(up(3)))
                    Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) {
                        Text(x, style = bodyStyle(13f)); if (zh.isNotBlank()) Text(zh, style = bodyStyle(12f, C.Sub))
                    }
                }
                Spacer(Modifier.height(up(5)))
                BrickButton(
                    {
                        model.progress.addCards(listOf(ReviewCard(e.word, lang, "阅读", e.reading, e.meaning, e.examples.firstOrNull()?.first.orEmpty(), e.examples.firstOrNull()?.second.orEmpty(), 0, model.progress.today() + 1)))
                        sfx?.play(Sound.WordSave)
                    },
                    Modifier.fillMaxWidth().height(up(28)), frame = "orange", enabled = !has,
                ) { Text(if (has) "已在修补清单里" else "加入修补清单", style = pixelStyle(13f, if (has) C.Sub else Color.White, shadow = !has)) }
            }
        }
    }
}
