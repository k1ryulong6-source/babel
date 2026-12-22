package com.babel.tower.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.babel.core.Ask
import com.babel.tower.data.Sound
import com.babel.tower.data.WordItem
import com.babel.tower.data.WordSession
import com.babel.tower.data.WordSession.Phase
import kotlinx.coroutines.launch

/** Word books per language, easiest first (words.json "books"). */
val BOOK_ORDER = mapOf("ja" to listOf("n5", "n4", "n3", "n2", "n1", "n0"), "es" to listOf("a1", "a2", "b1", "b2", "c1"), "en" to listOf("b1", "b2", "b3"))

fun bookName(lang: String, b: String): String = when (lang) {
    "ja" -> mapOf("n5" to "N5 入门", "n4" to "N4 基础", "n3" to "N3 中级", "n2" to "N2 中高级", "n1" to "N1 高级", "n0" to "N0 母语级")[b]
    "es" -> mapOf("a1" to "A1 入门", "a2" to "A2 基础", "b1" to "B1 进阶", "b2" to "B2 中高级", "c1" to "C1 高级")[b]
    else -> mapOf("b1" to "第 1 册 常用", "b2" to "第 2 册 核心", "b3" to "第 3 册 托业商务")[b]
} ?: b

/** Repairs at most this many cracked words in one go. */
private const val REPAIR_CAP = WordSession.CAP

/**
 * 单词: the brick kiln. New words from the word book wait on the drying rack as clay bricks, words due again sit
 * cracked in the barrow; "开工" runs both as one job — patch the cracks, then shape and fire the new bricks.
 */
@Composable
fun WordsScreen(model: AppModel, onTab: (Tab) -> Unit, onRecall: () -> Unit = {}, day: Today = todayOf(model)) {
    val p = model.progress
    val lang = p.lang
    var books by remember(lang) { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    LaunchedEffect(lang) { books = model.dict.books(lang) }
    val order = (BOOK_ORDER[lang] ?: emptyList()).filter { books.containsKey(it) }
    val known = remember(p.cards, lang) { p.cards.filter { it.lang == lang }.map { it.word }.toHashSet() }
    val book = remember(books, p.bookTick, known) {
        p.book(lang)?.takeIf { it in order } ?: order.firstOrNull { b -> books[b].orEmpty().any { it !in known } } ?: order.firstOrNull() ?: ""
    }
    val due = p.dueCards(lang)
    val today = p.learnedToday(lang)
    val target = p.newPerDay
    val newLeft = if (today >= target) 0 else target - today
    var session by remember(lang) { mutableStateOf<WordSession?>(null) }
    var bookMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun start(extra: Boolean) { scope.launch {
        session = WordSession.plan(p, model.dict, lang, book, if (extra) 5 else minOf(10, newLeft), repair = !extra, allowed = setOf(Ask.Meaning, Ask.Word, Ask.Listen))
    } }

    val s = session
    // inside the kiln shed at night; the workbench below the room is where the words are worked.
    // While working, the view rises so the fire stays in sight above the bench.
    val world = rememberWorld()
    remember(world, lang) { world.place = "kilnroom"; world.site = true; world.set(stageFor(model, lang, p.done)); 0 }
    LaunchedEffect(s == null) { world.look(if (s == null) 0.0 else -36.0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val k = maxWidth.value / 195f       // dp per world unit
        TowerScene(world)
        if (s == null) {
            // signs in the scene: what waits on the drying shelves and on the stack
            if (newLeft > 0) SceneSign("新砖 $newLeft", Modifier.offset((10 * k).dp, (76 * k).dp))
            if (due.isNotEmpty()) SceneSign("裂砖 ${due.size}", Modifier.offset((146 * k).dp, (124 * k).dp))
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            if (s == null) {
                Overview(model, lang, book, books[book].orEmpty(), known, today, target, due.size, day, onBook = { bookMenu = true },
                    onStart = { start(false) }, onExtra = { start(true) }, onRecall = onRecall)
                Hotbar(Tab.Review, onTab, badge = due.size)
            } else {
                Session(model, lang, s, world, onEnd = { session = null })
            }
        }
        if (bookMenu) HydraulicSheet({ bookMenu = false }) { close ->
            Text("词书", style = pixelStyle(16f))
            Spacer(Modifier.height(up(5)))
            order.forEach { b ->
                val ws = books[b].orEmpty()
                val n = ws.count { it in known }
                PixelButton({ close { p.setBook(lang, b) } }, Modifier.fillMaxWidth().heightIn(min = up(28)).padding(bottom = up(3)), pal = if (b == book) Pal.Orange else Pal.Cream) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(bookName(lang, b), style = pixelStyle(14f, if (b == book) Color.White else C.Ink, shadow = b == book), modifier = Modifier.weight(1f))
                        Text("$n / ${ws.size}", style = pixelStyle(11f, if (b == book) Color.White else C.Sub))
                    }
                }
            }
            Spacer(Modifier.height(up(4)))
            Text("每天新词", style = pixelStyle(12f, C.Sub))
            Spacer(Modifier.height(up(3)))
            Row(horizontalArrangement = Arrangement.spacedBy(up(3))) {
                listOf(5, 10, 15, 20).forEach { n ->
                    PixelButton({ p.changeNewPerDay(n) }, Modifier.weight(1f).heightIn(min = up(26)), pal = if (n == target) Pal.Green else Pal.Cream) {
                        Text("$n", style = pixelStyle(13f, if (n == target) Color.White else C.Ink, shadow = n == target))
                    }
                }
            }
        }
    }
}

/** A little wooden sign in the scene (like the stage signs on the course page). */
@Composable
private fun SceneSign(text: String, modifier: Modifier) {
    Box(modifier.frame("wood").padding(start = up(5), end = up(5), top = up(2), bottom = up(4))) {
        Text(text, style = pixelStyle(11f, Color.White, shadow = true))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Overview(
    model: AppModel, lang: String, book: String, words: List<String>, known: Set<String>, today: Int, target: Int, due: Int, day: Today,
    onBook: () -> Unit, onStart: () -> Unit, onExtra: () -> Unit, onRecall: () -> Unit,
) {
    val newLeft = if (today >= target) 0 else minOf(10, target - today)
    val repairs = minOf(due, REPAIR_CAP)
    Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
        PixelButton(onBook, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("book") }
        Spacer(Modifier.weight(1f))
        WoodTitle("砖窑", sub = "${bookName(lang, book)} · ${words.count { it in known }}/${words.size}")
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(up(26)))
    }
    Spacer(Modifier.weight(1f))
    // today's job on the workbench: a clay tablet with the cracked bricks to patch and the new ones to fire
    Column(Modifier.fillMaxWidth().padding(horizontal = up(8)).frame("clay").padding(start = up(10), end = up(10), top = up(8), bottom = up(12))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("今日工单", style = pixelStyle(17f), modifier = Modifier.weight(1f))
            Text("每天新词 $target ▾", style = pixelStyle(11f, C.Sub), modifier = Modifier.clickable(onClick = onBook).padding(up(2)))
        }
        Spacer(Modifier.height(up(4)))
        val bc = model.sceneBrick(lang)
        if (day.repairs.total > 0) JobLine("补", Color(0xFFD9504A), "修补到期的词", day.repairs, bc)
        if (day.quizzes.total > 0) JobLine("验", Color(0xFF4F7BD8), "复查学过的课", day.quizzes, bc, 1, onClick = onRecall.takeIf { !day.quizzes.over })
        JobLine("烧", Color(0xFFE8922E), "背新词", day.news, bc, 2)
        if (due > REPAIR_CAP) Text("还有 ${due - REPAIR_CAP} 块裂砖，下一轮再补", style = pixelStyle(11f, C.Sub))
    }
    Spacer(Modifier.height(up(6)))
    // the words first, then the old lessons to go over; with everything done, a few more bricks for those who like
    val idle = repairs == 0 && newLeft == 0
    val check = idle && !day.quizzes.over
    BrickButton(
        if (check) onRecall else if (idle) onExtra else onStart,
        Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(17)).fillMaxWidth().heightIn(min = up(34)),
        frame = "orange", enabled = !idle || check || words.any { it !in known },
    ) { Text(if (check) "验旧课" else if (idle) "再烧 5 块" else "开工", style = pixelStyle(17f, Color.White, shadow = true)) }
    Spacer(Modifier.height(up(6)))
}

@Composable
private fun ColumnScope.Session(model: AppModel, lang: String, s: WordSession, world: TowerWorld, onEnd: () -> Unit) {
    val sfx = LocalSfx.current
    LaunchedEffect(s.phase) { if (s.phase == Phase.Over) sfx?.play(if (s.news.isNotEmpty()) Sound.Laid else Sound.RepairAll) }
    /** Words whose brick has reached the rail. */
    val laid = remember(s) { mutableStateListOf<String>().apply { addAll(s.doneWords) } }
    val fx = LocalFx.current
    val rail = remember { Rail() }
    val bricks = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    var tablet by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    /** The word's brick goes up to the rail: a patched one straight from the bench, a new one through the fire. */
    fun lay(w: WordItem, from: androidx.compose.ui.geometry.Offset) {
        val i = s.items.indexOfFirst { it.word == w.word }; val u = rail.width / 195f
        val land = { laid.add(w.word); sfx?.play(Sound.Lay, 0.6f); fx.dust(rail.place(i), rail.brickWidth() * u, 6) }
        if (u <= 0f) { laid.add(w.word); return }
        if (w.card != null) fx.fly(tablet.center, rail.place(i), bricks, wait = 560, w0 = 26f, w1 = rail.brickWidth(), lift = 10f) { land() }
        else {
            val mouth = androidx.compose.ui.geometry.Offset(96 * u, 112 * u)
            fx.fly(from, mouth, listOf(Color(0xFFF2D2A0), Color(0xFFD9A46E), Color(0xFFA8703E)), ms = 380, wait = 240, w0 = 26f, w1 = 14f, h1 = 7f, lift = 14f) {
                world.flare(); sfx?.play(Sound.Dust, 0.5f)
                fx.fly(mouth, rail.place(i), bricks, ms = 340, wait = 200, w0 = 14f, w1 = rail.brickWidth(), lift = 6f) { land() }
            }
        }
    }
    val total = s.items.size
    val cur = s.item?.let { w -> s.items.indexOfFirst { it.word == w.word } } ?: -1
    // header: close, what is being done, progress over the whole job
    Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
        PixelButton(onEnd, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("x") }
        Spacer(Modifier.weight(1f))
        val label = when (s.phase) { Phase.Repair -> "补裂砖"; Phase.Learn -> "认新砖"; Phase.Test -> "烧新砖"; Phase.Over -> "收工" }
        WoodTitle(label, sub = "${s.doneWords.size} / $total")
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(up(26)))
    }
    Spacer(Modifier.height(up(4)))
    StepRail(total, cur, lang, { i -> val w = s.items[i].word; when { w in laid -> 1; w in s.missedWords -> 2; else -> 0 } }, rail = rail)
    // the fire shows here; the work lies on the bench below it
    Spacer(Modifier.height(up(98)))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = up(7))) {
        Spacer(Modifier.height(up(18)))   // room for the tablet to fall through
        when (s.phase) {
            Phase.Over -> {
                Column(Modifier.fillMaxWidth().dropIn(16f).frame("clay").padding(start = up(10), end = up(10), top = up(8), bottom = up(12))) {
                    Text("收工！", style = pixelStyle(18f, C.Good))
                    Spacer(Modifier.height(up(2)))
                    val newN = s.news.size
                    val missed = s.repairs.size - s.repaired
                    Text(
                        listOfNotNull(
                            if (s.repairs.isNotEmpty()) "补好 ${s.repaired} 块裂砖" + if (missed > 0) "，$missed 个词明天再来" else "" else null,
                            if (newN > 0) "烧好 $newN 块新砖，这几天会来回顾" else null,
                        ).joinToString("；") + "。",
                        style = bodyStyle(14f),
                    )
                    Spacer(Modifier.height(up(5)))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(up(3)), verticalArrangement = Arrangement.spacedBy(up(3))) {
                        val bc = model.sceneBrick(lang)
                        s.items.forEachIndexed { i, w -> Box(Modifier.popIn(i, wait = 260).pixelNote(bc[1], C.Out).padding(horizontal = up(4), vertical = up(2))) { Text(w.word, style = bodyStyle(14f, Color.White)) } }
                    }
                }
            }
            Phase.Learn -> s.item?.let { w -> androidx.compose.runtime.key(w) { Box(Modifier.dropIn(16f) { sfx?.play(Sound.Lay, 0.4f) }) { WordTablet(model, lang, w, repair = false, cracked = false, reveal = true) } } }
            else -> s.quiz?.let { q -> val w = s.item ?: s.items[0]; androidx.compose.runtime.key(q) {
                val answered = s.verdict != null
                val repair = w.card != null
                LaunchedEffect(q) { if (q.ask == Ask.Listen) { kotlinx.coroutines.delay(350); model.speaker.say(w.word, lang) } }
                Box(Modifier.dropIn(16f) { sfx?.play(Sound.Lay, 0.4f) }.onGloballyPositioned { tablet = it.boundsInRoot() }) {
                    WordTablet(model, lang, w, repair = repair, cracked = repair, reveal = answered, ask = q.ask, healed = s.verdict?.ok == true)
                }
                Spacer(Modifier.height(up(5)))
                Text(when (q.ask) { Ask.Word -> "哪个词是这个意思？"; Ask.Listen -> "听到的词是什么意思？"; else -> "它是什么意思？" }, style = pixelStyle(12f, Color.White, shadow = true), modifier = Modifier.padding(start = up(2)))
                Spacer(Modifier.height(up(3)))
                fun pick(i: Int, box: androidx.compose.ui.geometry.Rect) {
                    if (answered) return
                    val before = w.word in s.doneWords
                    val ok = s.choose(i)
                    sfx?.play(if (ok) Sound.Correct else Sound.Wrong)
                    if (ok && repair) sfx?.play(Sound.Repair)
                    if (ok && !before) lay(w, box.center)
                }
                q.options.chunked(2).forEachIndexed { row, pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(bottom = up(3)), horizontalArrangement = Arrangement.spacedBy(up(3))) {
                        pair.forEachIndexed { j, o ->
                            val i = row * 2 + j
                            val state = when { !answered -> 0; i == q.right -> 1; i == s.choice -> 2; else -> 3 }
                            AnswerTile(o, state, Modifier.weight(1f).fillMaxHeight().arrive(i, wait = 170), late = i != s.choice) { pick(i, it) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            } }
        }
        Spacer(Modifier.height(up(3)))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(start = up(5), end = up(5), top = up(4), bottom = up(2)), horizontalArrangement = Arrangement.spacedBy(up(4))) {
        when (s.phase) {
            Phase.Over -> BrickButton(onEnd, Modifier.weight(1f).heightIn(min = up(32)), frame = "orange") { Text("收工", style = pixelStyle(17f, Color.White, shadow = true)) }
            Phase.Learn -> {
                PixelButton({ s.item?.let { laid.add(it.word) }; s.known() }, Modifier.weight(0.38f).fillMaxHeight().heightIn(min = up(32)), pal = Pal.Cream) { Text("早就认识", style = pixelStyle(12f)) }
                BrickButton({ sfx?.play(Sound.Step); s.next() }, Modifier.weight(0.62f).heightIn(min = up(32)), frame = "orange") {
                    Text(if (s.left > 0) "记住了" else "送进窑里烧", style = pixelStyle(15f, Color.White, shadow = true))
                }
            }
            else -> {
                val answered = s.verdict != null
                val ok = s.verdict?.ok == true
                BrickButton({ s.next() }, Modifier.weight(1f).heightIn(min = up(32)), enabled = answered, frame = "orange") {
                    Text(
                        when { !answered -> "选一个"; ok && s.phase == Phase.Repair -> "补好了 · 继续"; ok -> "烧好了 · 继续"; else -> "等会儿再考 · 继续" },
                        style = pixelStyle(15f, Color.White, shadow = true),
                    )
                }
            }
        }
    }
}

/**
 * The word stamped on a clay tablet lying on the bench: a red seal says what kind of brick it is (新 a new word,
 * 补 one being repaired, cracked across until it is answered right); once revealed, the meaning and an example.
 */
@Composable
private fun WordTablet(model: AppModel, lang: String, w: WordItem, repair: Boolean, cracked: Boolean, reveal: Boolean, ask: Ask = Ask.Meaning, healed: Boolean = false) {
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().frame("clay").heightIn(min = up(if (reveal) 0 else 112)).padding(start = up(10), end = up(9), top = up(8), bottom = up(12))) {
            Box(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.pixelNote(if (repair) Color(0xFFD9504A) else Color(0xFFE8922E), C.Out).padding(horizontal = up(3), vertical = up(1))) {
                    Text(if (repair) "补" else "新", style = pixelStyle(11f, Color.White, shadow = true))
                }
                Spacer(Modifier.weight(1f))
                if (reveal || ask != Ask.Word) SpeakButton { model.speaker.say(w.word, lang) }
            }
            Column(Modifier.fillMaxWidth().padding(top = up(if (reveal) 0 else 10), bottom = up(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                if (ask == Ask.Meaning || reveal) Text(w.word, style = pixelStyle(if (w.word.length > 10) 22f else 36f), textAlign = TextAlign.Center)
                else Text(if (ask == Ask.Listen) "听一听" else w.meaning, style = pixelStyle(17f), textAlign = TextAlign.Center)
                if (reveal && w.reading.isNotBlank() && w.reading != w.word) Text(w.reading, style = pixelStyle(13f, C.Sub))
            }
            }
            // the crack runs through the stamped word only, never across the meaning written under it
            // answered right, gold runs down it and fills it
            if (cracked) {
                val gold = remember { androidx.compose.animation.core.Animatable(if (healed) 1f else 0f) }
                LaunchedEffect(healed) { if (healed) { kotlinx.coroutines.delay(120); gold.animateTo(1f, androidx.compose.animation.core.tween(480)) } }
                val u = LocalU.current
                androidx.compose.foundation.Canvas(Modifier.matchParentSize().padding(top = up(1))) {
                    crack(u, 3, .74f, 1f, bottom = 0f, wide = true)
                    if (gold.value > 0f) crack(u, 3, .74f, gold.value, dark = Color(0xFFF2B53A), lip = Color(0xFFFFF0A8), bottom = 0f, wide = true)
                }
            }
            }
            if (reveal) {
                Box(Modifier.fillMaxWidth().padding(vertical = up(3)).height(up(1)).background(Color(0xFFD9A86E)))
                Text(w.meaning.ifBlank { "（词库里没有这个词的释义）" }, style = bodyStyle(16f, bold = true))
                if (w.example.isNotBlank()) {
                    Spacer(Modifier.height(up(4)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        SpeakButton { model.speaker.say(w.example, lang) }
                        Spacer(Modifier.width(up(4)))
                        Column(Modifier.weight(1f)) {
                            Text(w.example, style = bodyStyle(14f))
                            if (w.exampleZh.isNotBlank()) Text(w.exampleZh, style = bodyStyle(12f, C.Sub))
                        }
                    }
                }
            }
        }
    }
}

/** An answer as a glazed tile on the bench: 0 = open, 1 = right (green glaze), 2 = picked wrong (cracks), 3 = other. */
@Composable
private fun AnswerTile(text: String, state: Int, modifier: Modifier, late: Boolean, onClick: (androidx.compose.ui.geometry.Rect) -> Unit) =
    OptionTile(text, null, state, modifier.heightIn(min = up(38)), center = true, late = late, onClick = onClick)
