package com.babel.tower.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.R
import com.babel.tower.data.Langs
import com.babel.tower.data.Lesson
import com.babel.tower.data.UnitInfo
import com.babel.tower.data.s
import com.babel.tower.data.stripHtml

fun sceneRes(lang: String, done: Boolean = false) = when (lang) {
    "es" -> if (done) R.drawable.scene_done_es else R.drawable.scene_home_es
    "en" -> if (done) R.drawable.scene_done_en else R.drawable.scene_home_en
    else -> if (done) R.drawable.scene_done_ja else R.drawable.scene_home_ja
}

/** Outdoor tower scene, width-filled and top-aligned so art coordinates stay put. */
@Composable
fun TowerScene(lang: String, done: Boolean = false) {
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(C.Sky, C.Grass)))) {
        Image(
            ImageBitmap.imageResource(sceneRes(lang, done)), null, Modifier.fillMaxWidth(),
            contentScale = ContentScale.FillWidth, alignment = Alignment.TopCenter, filterQuality = FilterQuality.None,
        )
    }
}

/** "第六学期 · N2" → "第六学期 N2" (short form for the HUD). */
fun shortStage(t: String) = t.replace(" · ", " ").replace("·", " ")

@Composable
fun HomeScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit) {
    val p = model.progress
    val lang = p.lang
    val next = model.next(lang)
    var lesson by remember { mutableStateOf<Lesson?>(null) }
    LaunchedEffect(next) {
        lesson = next?.let { (u, i) -> model.repo.loadUnit(u)?.lessons?.getOrNull(i) }
    }
    val due = p.dueCards(lang).size

    Box(Modifier.fillMaxSize()) {
        TowerScene(lang)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            // HUD + language switch
            Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(4), top = up(4)), verticalAlignment = Alignment.Top) {
                Column(Modifier.widthIn(max = up(118)).pixelPanel().padding(horizontal = up(6), vertical = up(4))) {
                    val u = next?.first
                    Text(u?.let { shortStage(it.stageTitle) } ?: Langs.long(lang), style = pixelStyle(11f, C.Sub), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(u?.title ?: "全部砌完了", style = pixelStyle(14f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (u != null) {
                        val laid = (0 until u.n).count { model.lessonId(u, it) in p.done }
                        Text("本层 $laid/${u.n} 块 · 全塔 ${model.laidCount(lang)}/${model.totalCount(lang)}", style = pixelStyle(11f, C.Sub), maxLines = 1)
                    }
                }
                Spacer(Modifier.weight(1f))
                Langs.order.forEach { code ->
                    val act = code == lang
                    PixelButton(
                        { p.setLanguage(code) },
                        Modifier.padding(start = up(2)).size(up(20), up(if (act) 28 else 24)),
                        pal = Pal.lang(code), raised = true,
                    ) { Text(Langs.short(code), style = pixelStyle(12f, Color.White, shadow = true)) }
                }
            }
            Spacer(Modifier.weight(1f))

            // dialogue with the foreman
            Column(
                Modifier.fillMaxWidth().padding(horizontal = up(4)).pixelPanel()
                    .padding(start = up(7), end = up(7), top = up(7), bottom = up(8))
            ) {
                ForemanSays {
                    val msg = when {
                        next == null -> "这门语言的塔已经封顶了。去修补裂缝，或者换一门语言。"
                        due > 0 -> "塔身上有 $due 道裂缝。先修补，再砌今天的新砖。"
                        lesson != null -> lesson!!.raw.s("goal")?.let { stripHtml(it) } ?: "今天砌一块新砖。"
                        else -> "今天砌一块新砖。"
                    }
                    Text(msg, style = bodyStyle(14f), maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    Spacer(Modifier.height(up(5)))
                    Row(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalAlignment = Alignment.CenterVertically) {
                        val (u, idx) = next
                        val cracked = p.crackedLessons()
                        for (i in 0 until u.n) {
                            val id = model.lessonId(u, i)
                            val st = when {
                                id in cracked -> BrickState.Cracked
                                id in p.done -> BrickState.Done
                                i == idx -> BrickState.Next
                                else -> BrickState.Todo
                            }
                            Brick(st, 18, 7, seed = i)
                        }
                    }
                    Spacer(Modifier.height(up(5)))
                    PixelButton({ onLesson(next.first, next.second) }, Modifier.fillMaxWidth().height(up(30))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("砌砖", style = pixelStyle(15f, Color.White, shadow = true))
                            Spacer(Modifier.width(up(4)))
                            Text(lesson?.title ?: "…", style = pixelStyle(13f, Color.White, shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Spacer(Modifier.width(up(4)))
                            Text("约40分", style = pixelStyle(11f, Color(0xFFFFE3B0)))
                        }
                    }
                }
                Spacer(Modifier.height(up(3)))
                PixelButton({ onTab(Tab.Review) }, Modifier.fillMaxWidth().height(up(24)), pal = if (due > 0) Pal.Yellow else Pal.Cream) {
                    Text(if (due > 0) "修补裂缝 $due 张" else "今天没有裂缝 · 塔身完好", style = pixelStyle(12f))
                }
            }
            Spacer(Modifier.height(up(4)))
            Hotbar(Tab.Home, onTab, badge = due)
        }
    }
}
