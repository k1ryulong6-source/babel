package com.babel.tower.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.babel.tower.data.Article
import com.babel.tower.data.DictEntry
import com.babel.tower.data.Langs
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.Sound
import com.babel.tower.data.arr
import com.babel.tower.data.obj
import com.babel.tower.data.rows
import com.babel.tower.data.s
import com.babel.tower.data.stripHtml
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject

/** Sample text so the shelf is never empty: the reading passages of the next lesson. */
suspend fun sampleArticle(model: AppModel, lang: String): Pair<String, String>? {
    val (u, i) = model.next(lang) ?: return null
    val l = model.repo.loadUnit(u)?.lessons?.getOrNull(i) ?: return null
    val lines = l.raw.arr("steps")?.mapNotNull { it as? JsonObject }?.filter { it.s("sec") == "input" }
        ?.flatMap { it["lines"].rows() }?.mapNotNull { it.firstOrNull()?.let(::stripHtml) }.orEmpty()
    if (lines.isEmpty()) return null
    return "示例：${l.title}" to lines.joinToString(if (lang == "ja") "" else " ")
}

/** 阅读: shelf of imported articles; the dictionary lives in this page's menu. */
@Composable
fun ReadScreen(model: AppModel, onTab: (Tab) -> Unit, onOpen: (String) -> Unit, onDict: () -> Unit) {
    val lang = model.progress.lang
    val list = model.articles.of(lang)
    var importing by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) runCatching {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: ""
            onOpen(model.articles.add(lang, name, text).id)
        }
    }
    LaunchedEffect(lang, list.isEmpty()) {
        if (list.isEmpty()) sampleArticle(model, lang)?.let { (t, x) -> model.articles.add(lang, t, x) }
    }

    Box(Modifier.fillMaxSize()) {
        RoomBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(up(4)).pixelPanel().padding(start = up(8), end = up(6), top = up(5), bottom = up(7)), verticalAlignment = Alignment.CenterVertically) {
                Sprite(Icons.BOOK, Icons.pal)
                Spacer(Modifier.width(up(3)))
                Text("${Langs.long(lang)}阅读", style = pixelStyle(16f))
                Spacer(Modifier.weight(1f))
                PixelButton({ importing = true }, Modifier.height(up(22)), pal = Pal.Orange) { Text("＋导入", style = pixelStyle(12f, Color.White, shadow = true)) }
                Spacer(Modifier.width(up(3)))
                PixelButton({ menu = true }, Modifier.size(up(22), up(22)), pal = Pal.Cream) { Sprite(Icons.MENU, Icons.pal) }
            }
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = up(4), vertical = up(3))) {
                items(list, key = { it.id }) { a ->
                    Column(
                        Modifier.fillMaxWidth().padding(bottom = up(5)).pixelPanel(shadow = false).clickable { onOpen(a.id) }
                            .padding(start = up(8), end = up(8), top = up(6), bottom = up(8))
                    ) {
                        Text(a.title, style = pixelStyle(14f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(up(2)))
                        Text(a.text.replace('\n', ' '), style = bodyStyle(12f, C.Sub), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Hotbar(Tab.Read, onTab, badge = model.progress.dueCards(lang).size)
        }
        if (menu) DropMenu(onClose = { menu = false }, items = listOf(
            "查词典" to onDict,
            "从文件导入（.txt）" to { picker.launch(arrayOf("text/*")) },
            "粘贴导入" to { importing = true },
        ))
        if (importing) ImportPanel(onCancel = { importing = false }, onSave = { t, x -> importing = false; onOpen(model.articles.add(lang, t, x).id) })
    }
}

@Composable
fun DropMenu(onClose: () -> Unit, items: List<Pair<String, () -> Unit>>) {
    Box(
        Modifier.fillMaxSize().background(Color(0x55000000)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(Modifier.align(Alignment.TopEnd).padding(top = up(30), end = up(4)).width(up(120)).pixelPanel().padding(up(6))) {
            items.forEach { (label, act) ->
                PixelButton({ onClose(); act() }, Modifier.fillMaxWidth().height(up(22)).padding(bottom = up(1)), pal = Pal.Cream) {
                    Text(label, style = pixelStyle(12f))
                }
            }
        }
    }
}

@Composable
private fun ImportPanel(onCancel: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    Box(Modifier.fillMaxSize().background(Color(0x99000000)).windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Column(Modifier.align(Alignment.Center).padding(up(6)).fillMaxWidth().pixelPanel().padding(up(9))) {
            Text("导入文章", style = pixelStyle(15f))
            Spacer(Modifier.height(up(4)))
            BasicTextField(title, { title = it }, singleLine = true, textStyle = bodyStyle(14f),
                modifier = Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(up(4)),
                decorationBox = { inner -> Box { if (title.isEmpty()) Text("标题（可不填）", style = bodyStyle(14f, C.Dash)); inner() } })
            Spacer(Modifier.height(up(3)))
            BasicTextField(text, { text = it }, textStyle = bodyStyle(14f),
                modifier = Modifier.fillMaxWidth().heightIn(min = up(120), max = up(220)).pixelNote(Color.White, C.Out).padding(up(4)),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text("把文章粘贴到这里", style = bodyStyle(14f, C.Dash)); inner() } })
            Spacer(Modifier.height(up(5)))
            Row(horizontalArrangement = Arrangement.spacedBy(up(4))) {
                PixelButton(onCancel, Modifier.weight(1f).height(up(24)), pal = Pal.Cream) { Text("取消", style = pixelStyle(13f)) }
                PixelButton({ onSave(title, text) }, Modifier.weight(1f).height(up(24)), enabled = text.isNotBlank()) { Text("开始读", style = pixelStyle(13f, Color.White, shadow = true)) }
            }
        }
    }
}

/** Reader: tap any word to look it up; picked words go to the repair list. */
@Composable
fun ReaderScreen(model: AppModel, articleId: String, onBack: () -> Unit) {
    val a: Article = model.articles.get(articleId) ?: run { onBack(); return }
    val lang = a.lang
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(lang) { model.dict.entries(lang); ready = true }
    var pick by remember { mutableStateOf<Pair<IntRange, DictEntry?>?>(null) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val sfx = LocalSfx.current
    val accent = Color(0xFFB6503F)

    Box(Modifier.fillMaxSize()) {
        RoomBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(6), top = up(4), bottom = up(3)), verticalAlignment = Alignment.CenterVertically) {
                PixelButton(onBack, Modifier.size(up(22), up(22)), pal = Pal.Cream) { Text("←", style = pixelStyle(13f)) }
                Spacer(Modifier.width(up(4)))
                Text(a.title, style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (!ready) Text("开词库…", style = pixelStyle(11f, Color(0xFFFFE3B0), shadow = true))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = up(6))) {
                Column(Modifier.fillMaxWidth().pixelPanel().padding(start = up(9), end = up(9), top = up(8), bottom = up(10))) {
                    val text = buildAnnotatedString {
                        append(a.text)
                        pick?.let { (r, _) -> addStyle(SpanStyle(background = C.Gold, color = accent), r.first, r.last + 1) }
                    }
                    Text(
                        text, style = bodyStyle(16f).copy(lineHeight = bodyStyle(16f).fontSize * 1.7f),
                        onTextLayout = { layout = it },
                        modifier = Modifier.pointerInput(ready) {
                            detectTapGestures { pos ->
                                val l = layout ?: return@detectTapGestures
                                if (!ready) return@detectTapGestures
                                val off = l.getOffsetForPosition(pos)
                                val hit = model.dict.wordAt(lang, a.text, off) ?: model.dict.wordAt(lang, a.text, off - 1)
                                pick = hit
                                if (hit != null) sfx?.play(Sound.Tap)
                            }
                        },
                    )
                }
                Spacer(Modifier.height(up(6)))
                Text("点任意一个词查意思", style = pixelStyle(11f, Color(0xFFFFE3B0), shadow = true), modifier = Modifier.align(Alignment.CenterHorizontally))
                Spacer(Modifier.height(up(60)))
            }
        }
        pick?.let { (r, e) ->
            val word = e?.word ?: a.text.substring(r.first, r.last + 1)
            WordCard(model, lang, word, e, onClose = { pick = null })
        }
    }
}

@Composable
private fun WordCard(model: AppModel, lang: String, word: String, e: DictEntry?, onClose: () -> Unit) {
    val sfx = LocalSfx.current
    val has = model.progress.hasCard(lang, word)
    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(up(4)).pixelPanel().padding(start = up(9), end = up(9), top = up(8), bottom = up(10))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(word, style = pixelStyle(18f))
                Spacer(Modifier.width(up(4)))
                Text(e?.reading.orEmpty(), style = bodyStyle(13f, C.Sub), modifier = Modifier.weight(1f))
                SpeakButton { model.speaker.say(word, lang) }
                Spacer(Modifier.width(up(3)))
                PixelButton(onClose, Modifier.size(up(20), up(18)), pal = Pal.Cream) { Text("×", style = pixelStyle(12f)) }
            }
            Spacer(Modifier.height(up(3)))
            if (e == null) Text("词库里没有这个词。", style = bodyStyle(14f, C.Sub))
            else {
                e.senses.take(3).forEach { (pos, zh) ->
                    Row(Modifier.padding(top = up(1))) {
                        if (pos.isNotBlank()) { Tag(pos, Color(0xFF4F7BD8)); Spacer(Modifier.width(up(3))) }
                        Text(zh, style = bodyStyle(14f))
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
                        sfx?.play(Sound.Repair)
                    },
                    Modifier.fillMaxWidth().height(up(28)), colors = model.sceneBrick(lang), enabled = !has,
                ) { Text(if (has) "已在修补清单里" else "加入修补清单", style = pixelStyle(13f, if (has) C.Sub else Color.White, shadow = !has)) }
            }
        }
    }
}
