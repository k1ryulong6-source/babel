package com.babel.tower.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Langs
import com.babel.tower.data.Lesson
import com.babel.tower.data.UnitInfo

/** Home: just the living tower, one brick button and the hotbar. Everything else is one tap away. */
@Composable
fun HomeScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit, menuOpen: Boolean = false, onLanguage: (String) -> Unit = { model.progress.setLanguage(it) }) {
    val p = model.progress
    val lang = p.lang
    val next = model.next(lang)
    var lesson by remember { mutableStateOf<Lesson?>(null) }
    LaunchedEffect(next) { lesson = next?.let { (u, i) -> model.repo.loadUnit(u)?.lessons?.getOrNull(i) } }
    val due = p.dueCards(lang).size
    val unit = next?.first
    val laid = unit?.let { u -> (0 until u.n).count { model.lessonId(u, it) in p.done } } ?: 6
    val floor = unit?.let { model.units(lang).indexOf(it) + 1 } ?: model.units(lang).size
    var menu by remember { mutableStateOf(menuOpen) }

    Box(Modifier.fillMaxSize()) {
        val today = next?.let { (u, i) -> model.units(lang).indexOf(u) to i }
        TowerView(model, lang, p.done, today = today, cracks = due, onCracks = { onTab(Tab.Review) })
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(4), top = up(4)), verticalAlignment = Alignment.Top) {
                // small plaque: language + floor; tap = course tower
                Row(
                    Modifier.pixelPanel().clickable { onTab(Tab.Course) }.padding(start = up(5), end = up(7), top = up(4), bottom = up(6)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(up(13)).pixelNote(Pal.lang(lang).base, C.Out), contentAlignment = Alignment.Center) {
                        Text(Langs.short(lang), style = pixelStyle(11f, Color.White))
                    }
                    Spacer(Modifier.width(up(4)))
                    Text("第 $floor 层  $laid/6", style = pixelStyle(13f))
                }
                Spacer(Modifier.weight(1f))
                PixelButton({ menu = true }, Modifier.size(up(24), up(24)), pal = Pal.Cream) { Sprite(Icons.MENU, Icons.pal) }
            }
            Spacer(Modifier.weight(1f))
            if (next != null) {
                BrickButton(
                    { onLesson(next.first, next.second) },
                    Modifier.align(Alignment.CenterHorizontally).width(up(150)).height(up(40)),
                    colors = model.sceneBrick(lang),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("砌砖", style = pixelStyle(17f, Color.White, shadow = true))
                        Text(lesson?.title ?: "", style = pixelStyle(11f, Color(0xFFFFEBD0), shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(up(8)))
            Hotbar(Tab.Home, onTab, badge = due)
        }
        if (menu) MenuPanel(model, onClose = { menu = false }, onLanguage = onLanguage)
    }
}

/** Second-level menu: language and sound. */
@Composable
fun MenuPanel(model: AppModel, onClose: () -> Unit, onLanguage: (String) -> Unit) {
    val p = model.progress
    HydraulicSheet(onClose) { close ->
        Text("语言", style = pixelStyle(12f, C.Sub))
        Spacer(Modifier.height(up(3)))
        Row(horizontalArrangement = Arrangement.spacedBy(up(3))) {
            Langs.order.forEach { code ->
                val act = code == p.lang
                BrickButton(
                    { close { onLanguage(code) } }, Modifier.weight(1f).height(up(if (act) 28 else 24)),
                    colors = model.sceneBrick(code),
                ) { Text(Langs.short(code), style = pixelStyle(13f, Color.White, shadow = true)) }
            }
        }
        Spacer(Modifier.height(up(6)))
        Text("声音", style = pixelStyle(12f, C.Sub))
        Spacer(Modifier.height(up(3)))
        Row(horizontalArrangement = Arrangement.spacedBy(up(3))) {
            val on = model.sfx.enabled
            PixelButton({ model.sfx.toggle(); model.sfx.play(if (model.sfx.enabled) com.babel.tower.data.Sound.ToggleOn else com.babel.tower.data.Sound.ToggleOff) },
                Modifier.weight(1f).height(up(24)), pal = if (on) Pal.Green else Pal.Cream) {
                Text("音效", style = pixelStyle(13f, if (on) Color.White else C.Ink, shadow = on))
            }
            val mu = model.music.enabled
            PixelButton({ model.music.toggle(); model.sfx.play(if (model.music.enabled) com.babel.tower.data.Sound.ToggleOn else com.babel.tower.data.Sound.ToggleOff) },
                Modifier.weight(1f).height(up(24)), pal = if (mu) Pal.Green else Pal.Cream) {
                Text("音乐", style = pixelStyle(13f, if (mu) Color.White else C.Ink, shadow = mu))
            }
        }
    }
}
