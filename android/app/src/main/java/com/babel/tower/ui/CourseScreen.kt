package com.babel.tower.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.babel.tower.data.Langs
import com.babel.tower.data.UnitInfo

private sealed interface Row_ {
    data class Stage(val title: String, val laid: Int, val total: Int) : Row_
    data class Unit_(val u: UnitInfo, val k: Int) : Row_
}

/** Course outline: every unit is a floor, every lesson a brick (laid / cracked / today's / empty). */
@Composable
fun CourseScreen(model: AppModel, onTab: (Tab) -> Unit, onLesson: (UnitInfo, Int) -> Unit) {
    val p = model.progress
    val lang = p.lang
    val units = model.units(lang)
    val next = model.next(lang)
    val cracked = p.crackedLessons()
    val rows = buildList<Row_> {
        var last = ""
        var k = 0
        for (u in units) {
            if (u.stageTitle != last) {
                last = u.stageTitle
                val su = units.filter { it.stageTitle == last }
                add(Row_.Stage(last, su.sumOf { s -> (0 until s.n).count { model.lessonId(s, it) in p.done } }, su.sumOf { it.n }))
            }
            add(Row_.Unit_(u, k++))
        }
    }
    val state = rememberLazyListState()
    LaunchedEffect(units.size) {
        val i = rows.indexOfFirst { it is Row_.Unit_ && it.u == next?.first }
        if (i > 1) state.scrollToItem(i - 1)
    }

    Box(Modifier.fillMaxSize()) {
        RoomBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            Column(Modifier.fillMaxWidth().padding(up(4)).pixelPanel().padding(horizontal = up(8), vertical = up(6))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${Langs.long(lang)}之塔", style = pixelStyle(16f))
                    Spacer(Modifier.weight(1f))
                    Text("已砌 ${model.laidCount(lang)} / ${model.totalCount(lang)} 块", style = pixelStyle(12f, C.Sub))
                }
                Spacer(Modifier.height(up(3)))
                Row(horizontalArrangement = Arrangement.spacedBy(up(6))) {
                    Legend(BrickState.Done, "已砌"); Legend(BrickState.Cracked, "有裂缝"); Legend(BrickState.Next, "下一块"); Legend(BrickState.Todo, "未砌")
                }
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(horizontal = up(4), vertical = up(2))) {
                items(rows) { r ->
                    when (r) {
                        is Row_.Stage -> Box(Modifier.fillMaxWidth().padding(top = up(6), bottom = up(3)).pixelNote(Color(0xFF9A6038), C.Out).padding(horizontal = up(5), vertical = up(2))) {
                            Text("${r.title}  ${r.laid}/${r.total}", style = pixelStyle(12f, Color(0xFFFFE3B0)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        is Row_.Unit_ -> UnitRow(r.u, r.k, model, cracked, next, onLesson)
                    }
                }
            }
            Spacer(Modifier.height(up(3)))
            Hotbar(Tab.Course, onTab, badge = p.dueCards(lang).size)
        }
    }
}

@Composable
private fun Legend(s: BrickState, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Brick(s, 8, 6, dash = C.Sub)
        Spacer(Modifier.width(up(2)))
        Text(label, style = pixelStyle(10f, C.Sub))
    }
}

@Composable
private fun UnitRow(u: UnitInfo, k: Int, model: AppModel, cracked: Set<String>, next: Pair<UnitInfo, Int>?, onLesson: (UnitInfo, Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = up(2)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(up(66)).pixelNote(C.Paper, C.Out).padding(horizontal = up(3), vertical = up(2))) {
            Text(u.id.substringAfter('.'), style = pixelStyle(10f, C.Sub))
            Text(u.title, style = bodyStyle(12f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(up(if (k % 2 == 0) 4 else 10)))
        Row(horizontalArrangement = Arrangement.spacedBy(up(1))) {
            for (i in 0 until u.n) {
                val id = model.lessonId(u, i)
                val st = when {
                    id in cracked -> BrickState.Cracked
                    id in model.progress.done -> BrickState.Done
                    next?.first == u && next.second == i -> BrickState.Next
                    else -> BrickState.Todo
                }
                Clickable({ onLesson(u, i) }) { Brick(st, 16, 16, dash = Color(0xFFFFF3D6), seed = k * 7 + i) }
            }
        }
    }
}
