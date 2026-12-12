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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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

/**
 * Home: the living tower at dusk (v9), the menu and repair buttons, one big brick button and the hotbar.
 * Switching language runs the tower trip in the scene (the tower sinks, the land slides, the new one rises).
 */
@Composable
fun HomeScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit, menuOpen: Boolean = false, onLanguage: ((String) -> Unit)? = null) {
    val p = model.progress
    val lang = p.lang
    val next = model.next(lang)
    var lesson by remember { mutableStateOf<Lesson?>(null) }
    LaunchedEffect(next) { lesson = next?.let { (u, i) -> model.repo.loadUnit(u)?.lessons?.getOrNull(i) } }
    val due = p.dueCards(lang).size
    val unit = next?.first
    var menu by remember { mutableStateOf(menuOpen) }
    val world = rememberWorld()
    val stage = remember(lang, p.done, p.cards, p.last, model.index) { stageFor(model, lang, p.done) }
    remember(world) { world.set(stage); world.onSwap = { p.setLanguage(it) }; 0 }
    LaunchedEffect(stage) { world.update(stage) }
    val floor = unit?.let { u -> stage.titles.indexOf(u.title).takeIf { it >= 0 }?.plus(1) } ?: stage.cur
    fun travel(code: String) {
        if (code == p.lang || world.busy) return
        world.travel(stageFor(model, code, p.done))
    }

    Box(Modifier.fillMaxSize()) {
        TowerScene(world)
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
                PixelButton({ menu = true }, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("menu") }
                Spacer(Modifier.weight(1f))
                Box {
                    PixelButton({ onTab(Tab.Review) }, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("crack") }
                    if (due > 0) Box(Modifier.align(Alignment.TopEnd).offset(x = up(4), y = up(-4)).pixelNote(Color(0xFFF07A2E), C.Out).padding(horizontal = up(3), vertical = up(1))) {
                        Text("$due", style = pixelStyle(11f, Color.White, shadow = true))
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (next != null) {
                BrickButton(
                    { if (!world.busy) onLesson(next.first, next.second) },
                    Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(17)).fillMaxWidth().heightIn(min = up(36)),
                    frame = "orange",
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("砌砖", style = pixelStyle(17f, Color.White, shadow = true))
                        Text("第 $floor 层 · ${lesson?.title ?: ""}", style = pixelStyle(11f, Color(0xFFFFEBD0), shadow = true), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.height(up(6)))
            Hotbar(Tab.Home, onTab, badge = due)
        }
        if (menu) MenuPanel(model, onClose = { menu = false }, onLanguage = { travel(it) })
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
                    { close { onLanguage(code) } }, Modifier.weight(1f).heightIn(min = up(if (act) 28 else 26)),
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
                Modifier.weight(1f).heightIn(min = up(26)), pal = if (on) Pal.Green else Pal.Cream) {
                Text("音效", style = pixelStyle(13f, if (on) Color.White else C.Ink, shadow = on))
            }
            val mu = model.music.enabled
            PixelButton({ model.music.toggle(); model.sfx.play(if (model.music.enabled) com.babel.tower.data.Sound.ToggleOn else com.babel.tower.data.Sound.ToggleOff) },
                Modifier.weight(1f).heightIn(min = up(26)), pal = if (mu) Pal.Green else Pal.Cream) {
                Text("音乐", style = pixelStyle(13f, if (mu) Color.White else C.Ink, shadow = mu))
            }
        }
    }
}
