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
suspend fun sampleArticle(model: AppModel, lang: String): Triple<String, String, List<Pair<String, String>>>? {
    val (u, i) = model.next(lang) ?: return null
    val l = model.repo.loadUnit(u)?.lessons?.getOrNull(i) ?: return null
    val lines = l.raw.arr("steps")?.mapNotNull { it as? JsonObject }?.filter { it.s("sec") == "input" }
        ?.flatMap { it["lines"].rows() }?.mapNotNull { r -> r.firstOrNull()?.let { stripHtml(it) to stripHtml(r.getOrElse(1) { "" }) } }.orEmpty()
    if (lines.isEmpty()) return null
    return Triple("示例：${l.title}", lines.joinToString(if (lang == "ja") "" else " ") { it.first }, lines.filter { it.second.isNotBlank() })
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
            model.sfx.play(Sound.Imported)
            onOpen(model.articles.add(lang, name, text).id)
        }
    }
    LaunchedEffect(lang, list.isEmpty()) {
        if (list.isEmpty()) sampleArticle(model, lang)?.let { (t, x, p) -> model.articles.add(lang, t, x, p) }
    }

    // the reading room in the morning; the articles lie on the library table below it as books
    val world = rememberWorld()
    remember(world, lang) { world.place = "studyroom"; world.site = true; world.set(stageFor(model, lang, model.progress.done)); 0 }
    LaunchedEffect(Unit) { world.look(-6.0) }
    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(4), top = up(5), bottom = up(4)), verticalAlignment = Alignment.CenterVertically) {
                PixelButton({ menu = true }, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("menu") }
                Spacer(Modifier.weight(1f))
                WoodTitle("${Langs.long(lang)}阅读", sub = "${list.size} 篇")
                Spacer(Modifier.weight(1f))
                PixelButton({ importing = true }, Modifier.heightIn(min = up(27)), pal = Pal.Orange) { Text("＋导入", style = pixelStyle(12f, Color.White, shadow = true)) }
            }
            Spacer(Modifier.height(up(196)))
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = up(6), vertical = up(3))) {
                items(list, key = { it.id }) { a ->
                    Column(
                        Modifier.fillMaxWidth().padding(bottom = up(4)).frame("book").clickable { onOpen(a.id) }
                            .padding(start = up(12), end = up(8), top = up(5), bottom = up(9))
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
        if (importing) ImportPanel(onCancel = { importing = false }, onSave = { t, x -> importing = false; model.sfx.play(Sound.Imported); onOpen(model.articles.add(lang, t, x).id) })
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

