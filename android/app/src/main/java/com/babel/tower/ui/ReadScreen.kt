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
import com.babel.tower.data.BookImport
import com.babel.tower.data.ImportError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.style.TextAlign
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
suspend fun sampleArticle(model: AppModel, lang: String): Triple<String, String, List<Pair<String, String>>>? {
    val (u, i) = model.next(lang) ?: return null
    val l = model.repo.loadUnit(u)?.lessons?.getOrNull(i) ?: return null
    val lines = l.raw.arr("steps")?.mapNotNull { it as? JsonObject }?.filter { it.s("sec") == "input" }
        ?.flatMap { it["lines"].rows() }?.mapNotNull { r -> r.firstOrNull()?.let { stripHtml(it) to stripHtml(r.getOrElse(1) { "" }) } }.orEmpty()
    if (lines.isEmpty()) return null
    return Triple("示例：${l.title}", lines.joinToString(if (lang == "ja") "" else " ") { it.first }, lines.filter { it.second.isNotBlank() })
}

/** One thing on the reading-room table: an imported book / web page, or a pasted article. */
private data class Shelved(val key: String, val title: String, val line: String, val frame: String, val tag: String, val progress: Float?, val t: Long, val open: () -> Unit, val delete: () -> Unit)

/** 阅读: the reading room. Books, web pages and pasted articles lie on the table as books; the dictionary lives in the menu. */
@Composable
fun ReadScreen(model: AppModel, onTab: (Tab) -> Unit, onOpen: (String) -> Unit, onBook: (String) -> Unit, onChapter: (String, Int) -> Unit, onDict: () -> Unit) {
    val lang = model.progress.lang
    val articles = model.articles.of(lang)
    val books = model.books.of(lang)
    var adding by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Shelved?>(null) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    fun openBook(id: String) {
        val b = model.books.get(id) ?: return
        if (b.chapters.size == 1) onChapter(id, 0) else onBook(id)
    }
    fun importFile(uri: Uri, name: String) {
        busy = "正在读取 $name…"; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                    BookImport.file(ctx, name, bytes, lang)
                }
            }
            busy = null
            r.onSuccess { p -> model.sfx.play(Sound.Imported); openBook(model.books.add(lang, p, "book").id) }
                .onFailure { error = (it as? ImportError)?.message ?: "读不出这个文件：${it.message ?: it.javaClass.simpleName}" }
        }
    }
    fun importLink(url: String) {
        busy = "正在抓取网页…"; error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { BookImport.web(url, lang) } }
            busy = null
            r.onSuccess { p -> model.sfx.play(Sound.Imported); linking = null; openBook(model.books.add(lang, p, "web").id) }
                .onFailure { error = (it as? ImportError)?.message ?: "网页打不开，检查一下网络和链接。" }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            val name = runCatching {
                ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "book.txt"
            importFile(uri, name)
        }
    }
    LaunchedEffect(lang, articles.isEmpty() && books.isEmpty()) {
        if (articles.isEmpty() && books.isEmpty()) sampleArticle(model, lang)?.let { (t, x, p) -> model.articles.add(lang, t, x, p) }
    }
    // a link or file shared to the app
    LaunchedEffect(model.incoming) {
        when (val inc = model.incoming) {
            is Incoming.Link -> { model.incoming = null; linking = inc.url; importLink(inc.url) }
            is Incoming.File -> { model.incoming = null; importFile(inc.uri, inc.name) }
            null -> {}
        }
    }
    val shelf = remember(books, articles) {
        books.map { b ->
            val web = b.kind == "web"
            val host = runCatching { java.net.URI(b.src).host?.removePrefix("www.") }.getOrNull().orEmpty()
            val line = when {
                b.chapters.size > 1 && b.read.isNotEmpty() -> "读到第 ${b.at + 1} / ${b.chapters.size} 章 · ${b.chapters.getOrNull(b.at)?.title.orEmpty()}"
                b.chapters.size > 1 -> "${b.chapters.size} 章 · 还没开始读"
                web -> host
                else -> "${b.chapters.sumOf { it.n } / 1000.0}k 字".replace(".0k", "k")
            }
            Shelved(b.id, b.title, line, if (web) "book_g" else "book", if (web) "网页" else "书",
                if (b.chapters.size > 1) b.read.size / b.chapters.size.toFloat() else null, maxOf(b.opened, b.created),
                { openBook(b.id) }, { model.books.delete(b.id) })
        } + articles.map { a ->
            Shelved(a.id, a.title, a.text.replace('\n', ' ').take(80), "book_r", "文章", null, a.created, { onOpen(a.id) }, { model.articles.delete(a.id) })
        }
    }.sortedByDescending { it.t }

    // the reading room in the morning; what there is to read lies on the library table below it
    val world = rememberWorld()
    remember(world, lang) { world.place = "studyroom"; world.site = true; world.set(stageFor(model, lang, model.progress.done)); 0 }
    LaunchedEffect(Unit) { world.look(-6.0) }
    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(4), top = up(5), bottom = up(4)), verticalAlignment = Alignment.CenterVertically) {
                PixelButton({ menu = true }, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("menu") }
                Spacer(Modifier.weight(1f))
                WoodTitle("${Langs.long(lang)}书房", sub = "${shelf.size} 本")
                Spacer(Modifier.weight(1f))
                PixelButton({ adding = true }, Modifier.heightIn(min = up(27)), pal = Pal.Orange) { Text("＋添书", style = pixelStyle(12f, Color.White, shadow = true)) }
            }
            Spacer(Modifier.height(up(196)))
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = up(6), vertical = up(3))) {
                items(shelf, key = { it.key }) { e ->
                    Box(Modifier.fillMaxWidth().padding(bottom = up(4)).frame(e.frame).pointerInput(e.key) {
                        detectTapGestures(onTap = { e.open() }, onLongPress = { deleting = e })
                    }.padding(start = up(12), end = up(8), top = up(5), bottom = up(9))) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(e.title, style = pixelStyle(14f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(up(3)))
                                Box(Modifier.pixelNote(if (e.tag == "网页") Color(0xFF3E9A6A) else if (e.tag == "书") Color(0xFF3E6BBE) else Color(0xFFD2504A), C.Out).padding(horizontal = up(3), vertical = up(1))) {
                                    Text(e.tag, style = pixelStyle(10f, Color.White, shadow = true))
                                }
                            }
                            Spacer(Modifier.height(up(2)))
                            Text(e.line, style = bodyStyle(12f, C.Sub), maxLines = if (e.tag == "文章") 2 else 1, overflow = TextOverflow.Ellipsis)
                            e.progress?.let { pr ->
                                Spacer(Modifier.height(up(3)))
                                Box(Modifier.fillMaxWidth().height(up(3)).pixelNote(Color(0xFFE8DCC8), C.Out)) {
                                    Box(Modifier.fillMaxWidth(pr.coerceIn(0.02f, 1f)).height(up(3)).background(Color(0xFFF2A93A)))
                                }
                            }
                        }
                    }
                }
                item { Text("长按一本书可以把它拿走", style = pixelStyle(10f, Color(0xFFCFE8D8)), modifier = Modifier.fillMaxWidth().padding(top = up(2)), textAlign = TextAlign.Center) }
            }
            Hotbar(Tab.Read, onTab, badge = model.progress.dueCards(lang).size)
        }
        if (menu) DropMenu(onClose = { menu = false }, items = listOf(
            "查词典" to onDict,
            "添书：电子书 / 网页 / 粘贴" to { adding = true },
        ))
        if (adding) AddSheet(
            onClose = { adding = false },
            onFile = { picker.launch(arrayOf("application/epub+zip", "application/pdf", "text/plain", "text/html", "application/octet-stream")) },
            onLink = { linking = "" },
            onPaste = { pasting = true },
        )
        linking?.let { start -> LinkSheet(start, busy != null, error, onCancel = { linking = null; error = null }, onGo = { importLink(it) }) }
        if (pasting) ImportPanel(onCancel = { pasting = false }, onSave = { t, x -> pasting = false; model.sfx.play(Sound.Imported); onOpen(model.articles.add(lang, t, x).id) })
        deleting?.let { e ->
            HydraulicSheet({ deleting = null }) { close ->
                Text("把《${e.title}》从书房拿走？", style = pixelStyle(14f))
                Spacer(Modifier.height(up(2)))
                Text("读到哪里、读过的章节都会一起删掉。", style = bodyStyle(12f, C.Sub))
                Spacer(Modifier.height(up(5)))
                Row(horizontalArrangement = Arrangement.spacedBy(up(4))) {
                    PixelButton({ close {} }, Modifier.weight(1f).heightIn(min = up(26)), pal = Pal.Cream) { Text("留着", style = pixelStyle(13f)) }
                    PixelButton({ close { e.delete() } }, Modifier.weight(1f).heightIn(min = up(26)), pal = Pal.Orange) { Text("拿走", style = pixelStyle(13f, Color.White, shadow = true)) }
                }
            }
        }
        if (linking == null && (busy != null || error != null)) Box(Modifier.fillMaxSize().background(Color(0x88201028)).clickable(remember { MutableInteractionSource() }, null) { if (busy == null) error = null }, contentAlignment = Alignment.Center) {
            Column(Modifier.padding(up(16)).frame("cream").padding(up(10)), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(busy ?: error.orEmpty(), style = bodyStyle(14f, if (busy != null) C.Ink else C.Bad), textAlign = TextAlign.Center)
                if (busy == null) { Spacer(Modifier.height(up(5))); PixelButton({ error = null }, Modifier.heightIn(min = up(24)), pal = Pal.Cream) { Text("知道了", style = pixelStyle(12f)) } }
            }
        }
    }
}

/** 添书: three ways to bring something to read. */
@Composable
private fun AddSheet(onClose: () -> Unit, onFile: () -> Unit, onLink: () -> Unit, onPaste: () -> Unit) {
    HydraulicSheet(onClose) { close ->
        Text("往书房里添点什么", style = pixelStyle(15f))
        Spacer(Modifier.height(up(4)))
        for ((frame, title, line, act) in listOf(
            Quad("book", "电子书", "epub、txt、pdf（文字版）文件，按章节读，记得读到哪", onFile),
            Quad("book_g", "网页链接", "贴上文章的网址，自动抓下正文；也可以在浏览器里点「分享」→ Babel", onLink),
            Quad("book_r", "粘贴文字", "把复制的文章直接贴进来", onPaste),
        )) {
            Column(Modifier.fillMaxWidth().padding(bottom = up(3)).frame(frame).clickable { close { act() } }.padding(start = up(12), end = up(8), top = up(5), bottom = up(9))) {
                Text(title, style = pixelStyle(14f))
                Text(line, style = bodyStyle(12f, C.Sub))
            }
        }
    }
}

private data class Quad(val a: String, val b: String, val c: String, val d: () -> Unit)

@Composable
private fun LinkSheet(start: String, busy: Boolean, error: String?, onCancel: () -> Unit, onGo: (String) -> Unit) {
    var url by remember(start) { mutableStateOf(start) }
    HydraulicSheet(onCancel) { close ->
        Text("导入网页", style = pixelStyle(15f))
        Spacer(Modifier.height(up(4)))
        BasicTextField(url, { url = it }, singleLine = true, textStyle = bodyStyle(14f),
            modifier = Modifier.fillMaxWidth().pixelNote(Color.White, C.Out).padding(up(4)),
            decorationBox = { inner -> Box { if (url.isEmpty()) Text("https://… 文章的网址", style = bodyStyle(14f, C.Dash)); inner() } })
        Spacer(Modifier.height(up(3)))
        Text(
            when { busy -> "正在抓取网页…"; error != null -> error; else -> "只留下正文：菜单、广告会去掉。要登录才能看的网页抓不到，可以复制正文后用“粘贴文字”。" },
            style = bodyStyle(12f, if (error != null && !busy) C.Bad else C.Sub),
        )
        Spacer(Modifier.height(up(5)))
        Row(horizontalArrangement = Arrangement.spacedBy(up(4))) {
            PixelButton({ close {} }, Modifier.weight(1f).heightIn(min = up(26)), pal = Pal.Cream) { Text("取消", style = pixelStyle(13f)) }
            PixelButton({ onGo(url) }, Modifier.weight(1f).heightIn(min = up(26)), enabled = url.isNotBlank() && !busy, pal = Pal.Orange) { Text(if (busy) "抓取中…" else "抓取正文", style = pixelStyle(13f, Color.White, shadow = true)) }
        }
    }
}

/** A book's table of contents in the reading room: carry on where you were, or pick a chapter. */
@Composable
fun BookScreen(model: AppModel, id: String, onBack: () -> Unit, onChapter: (Int) -> Unit) {
    val b = model.books.get(id) ?: run { onBack(); return }
    val world = rememberWorld()
    remember(world, b.lang) { world.place = "studyroom"; world.site = true; world.set(stageFor(model, b.lang, model.progress.done)); 0 }
    LaunchedEffect(Unit) { world.look(-64.0) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (b.at - 2).coerceAtLeast(0))
    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
                PixelButton(onBack, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("back") }
                Spacer(Modifier.width(up(4)))
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { WoodTitle(b.title.take(14), sub = "${b.chapters.size} 章 · 读过 ${b.read.size}") }
                Spacer(Modifier.width(up(30)))
            }
            Spacer(Modifier.height(up(110)))
            Column(Modifier.weight(1f).padding(horizontal = up(4)).frame("cream").padding(start = up(6), end = up(6), top = up(6), bottom = up(4))) {
                val started = b.read.isNotEmpty()
                BrickButton({ onChapter(b.at) }, Modifier.fillMaxWidth().heightIn(min = up(30)), frame = "orange") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (started) "接着读" else "开始读", style = pixelStyle(15f, Color.White, shadow = true))
                        Text("第 ${b.at + 1} 章 · ${b.chapters.getOrNull(b.at)?.title.orEmpty()}", style = pixelStyle(10f, Color(0xFFFFE8C8)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.height(up(4)))
                LazyColumn(Modifier.weight(1f), state = list) {
                    items(b.chapters.size) { i ->
                        val c = b.chapters[i]
                        val here = i == b.at && started
                        Row(
                            Modifier.fillMaxWidth().padding(bottom = up(2)).frame(if (here) "book" else "white").clickable { onChapter(i) }
                                .padding(start = up(if (here) 12 else 6), end = up(6), top = up(4), bottom = up(6)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("${i + 1}", style = pixelStyle(11f, C.Sub), modifier = Modifier.width(up(14)))
                            Text(c.title, style = bodyStyle(14f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(up(3)))
                            Text(if (c.n >= 1000) "${c.n / 100 / 10.0}k" else "${c.n}", style = pixelStyle(10f, C.Sub))
                            Spacer(Modifier.width(up(3)))
                            Text(if (i in b.read) "✓" else " ", style = pixelStyle(12f, C.Good), modifier = Modifier.width(up(7)))
                        }
                    }
                }
                if (b.src.isNotBlank()) Text(b.src, style = bodyStyle(10f, C.Sub), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = up(2)))
            }
        }
    }
}

@Composable
fun DropMenu(onClose: () -> Unit, items: List<Pair<String, () -> Unit>>) {
    HydraulicSheet(onClose) { close ->
        items.forEach { (label, act) ->
            PixelButton({ close { act() } }, Modifier.fillMaxWidth().heightIn(min = up(28)).padding(bottom = up(2)), pal = Pal.Cream) {
                Text(label, style = pixelStyle(13f))
            }
        }
    }
}

@Composable
private fun ImportPanel(onCancel: () -> Unit, onSave: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    HydraulicSheet(onCancel) { close ->
        run {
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
                PixelButton({ close {} }, Modifier.weight(1f).heightIn(min = up(26)), pal = Pal.Cream) { Text("取消", style = pixelStyle(13f)) }
                PixelButton({ close { onSave(title, text) } }, Modifier.weight(1f).heightIn(min = up(26)), enabled = text.isNotBlank()) { Text("开始读", style = pixelStyle(13f, Color.White, shadow = true)) }
            }
        }
    }
}

