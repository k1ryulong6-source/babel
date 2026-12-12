package com.babel.tower.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import com.babel.tower.R
import com.babel.tower.data.ReviewCard

/** 修补: each due word is a cracked brick on the workbench. Recall it, then grade yourself. */
@Composable
fun ReviewScreen(model: AppModel, onTab: (Tab) -> Unit) {
    val p = model.progress
    val lang = p.lang
    // the session queue is fixed when the screen opens; graded cards leave it
    val queue = remember(lang) { p.dueCards(lang).sortedBy { it.due }.toMutableList() }
    val total = remember(lang) { queue.size }
    var pos by remember(lang) { mutableIntStateOf(0) }
    var revealed by remember(lang) { mutableStateOf(false) }
    val card: ReviewCard? = queue.getOrNull(pos)

    Box(Modifier.fillMaxSize()) {
        RoomBackground()
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            // shelf of today's repairs
            Row(
                Modifier.fillMaxWidth().padding(horizontal = up(8), vertical = up(6)),
                horizontalArrangement = Arrangement.spacedBy(up(1)), verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("修补", style = pixelStyle(14f, Color.White, shadow = true))
                Spacer(Modifier.width(up(4)))
                for (i in 0 until minOf(total, 18)) Brick(if (i < pos) BrickState.Done else if (i == pos) BrickState.Next else BrickState.Cracked, 6, 6, seed = i)
                Spacer(Modifier.weight(1f))
                if (total > 0) Text("${minOf(pos, total)}/$total", style = pixelStyle(12f, Color.White, shadow = true))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                if (card == null) {
                    Spacer(Modifier.height(up(40)))
                    Column(Modifier.fillMaxWidth().padding(horizontal = up(8)).pixelPanel().padding(up(9))) {
                        ForemanSays {
                            Text(
                                if (total == 0) "塔身完好，今天没有裂缝。\n学完一课，课里的核心词会在第 1、3、7、15、30 天变成裂缝，回来修补就好。"
                                else "今天的 $total 道裂缝都补好了。明天再来看看。",
                                style = bodyStyle(14f),
                            )
                        }
                        Spacer(Modifier.height(up(6)))
                        PixelButton({ onTab(Tab.Home) }, Modifier.fillMaxWidth().height(up(26))) {
                            Text("回到塔下", style = pixelStyle(14f, Color.White, shadow = true))
                        }
                    }
                } else {
                    // big cracked brick on the bench, the word carved into it
                    Box(Modifier.fillMaxWidth().aspectRatio(195f / 158f)) {
                        Image(
                            ImageBitmap.imageResource(R.drawable.workbench_brick), null, Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillWidth, filterQuality = FilterQuality.None,
                        )
                        Column(
                            Modifier.fillMaxWidth().padding(top = up(14), start = up(24), end = up(34)),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Spacer(Modifier.height(up(18)))
                            Text(
                                card.word, style = pixelStyle(if (card.word.length > 8) 22f else 34f, Color.White, shadow = true),
                                textAlign = TextAlign.Center,
                            )
                            if (revealed && card.reading.isNotBlank()) {
                                Spacer(Modifier.height(up(3)))
                                Text(card.reading, style = pixelStyle(14f, Color(0xFFFFE3B0), shadow = true))
                            }
                        }
                        Box(Modifier.align(Alignment.TopEnd).padding(top = up(10), end = up(14))) {
                            SpeakButton { model.speaker.say(card.word, lang) }
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal = up(8)).pixelPanel().padding(up(9))) {
                        if (!revealed) {
                            Text("想一想：它是什么意思？怎么读？", style = pixelStyle(13f))
                            Spacer(Modifier.height(up(3)))
                            Text("来自 ${card.lessonId} · 第 ${card.level + 1} 次修补", style = bodyStyle(12f, C.Sub))
                        } else {
                            Text(card.meaning.ifBlank { "（词库里没有这个词的释义）" }, style = bodyStyle(15f, bold = true))
                            if (card.example.isNotBlank()) {
                                Spacer(Modifier.height(up(4)))
                                Column(Modifier.fillMaxWidth().pixelNote().padding(up(4))) {
                                    Text(card.example, style = bodyStyle(14f))
                                    if (card.exampleZh.isNotBlank()) Text(card.exampleZh, style = bodyStyle(12f, C.Sub))
                                }
                            }
                        }
                    }
                }
            }
            if (card != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = up(8), vertical = up(4)), horizontalArrangement = Arrangement.spacedBy(up(5))) {
                    if (!revealed) {
                        PixelButton({ revealed = true }, Modifier.fillMaxWidth().height(up(32))) {
                            Text("看答案", style = pixelStyle(15f, Color.White, shadow = true))
                        }
                    } else {
                        listOf(Triple("忘了", Pal.Red, 0), Triple("模糊", Pal.Yellow, 1), Triple("记得", Pal.Green, 2)).forEach { (label, pal, g) ->
                            PixelButton({
                                p.grade(card, g); pos++; revealed = false
                                model.sfx.play(if (g == 0) com.babel.tower.data.Sound.Crack else com.babel.tower.data.Sound.Repair)
                                if (p.dueCards(model.progress.lang).isEmpty()) model.sfx.play(com.babel.tower.data.Sound.RepairAll)
                            }, Modifier.weight(1f).height(up(40)), pal = pal) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(label, style = pixelStyle(14f, pal.text, shadow = pal.text == Color.White))
                                    val days = when (g) { 0 -> 1; 1 -> com.babel.tower.data.Progress.INTERVALS[card.level]; else -> com.babel.tower.data.Progress.INTERVALS[(card.level + 1).coerceAtMost(4)] }
                                    Text("${days}天后", style = pixelStyle(10f, pal.text))
                                }
                            }
                        }
                    }
                }
            }
            Hotbar(Tab.Review, onTab, badge = p.dueCards(lang).size)
        }
    }
}
