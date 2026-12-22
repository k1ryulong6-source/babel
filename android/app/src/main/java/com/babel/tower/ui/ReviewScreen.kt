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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.babel.tower.data.ReviewCard
import com.babel.tower.data.Sound
import kotlin.random.Random

/** Word books per language, easiest first (words.json "books"). */
val BOOK_ORDER = mapOf("ja" to listOf("n5", "n4", "n3", "n2", "n1", "n0"), "es" to listOf("a1", "a2", "b1", "b2", "c1"), "en" to listOf("b1", "b2", "b3"))

fun bookName(lang: String, b: String): String = when (lang) {
    "ja" -> mapOf("n5" to "N5 入门", "n4" to "N4 基础", "n3" to "N3 中级", "n2" to "N2 中高级", "n1" to "N1 高级", "n0" to "N0 母语级")[b]
    "es" -> mapOf("a1" to "A1 入门", "a2" to "A2 基础", "b1" to "B1 进阶", "b2" to "B2 中高级", "c1" to "C1 高级")[b]
    else -> mapOf("b1" to "第 1 册 常用", "b2" to "第 2 册 核心", "b3" to "第 3 册 托业商务")[b]
} ?: b

/** One word in a session: from a word book (new) or a review card (repair). */
class WItem(val word: String, val reading: String, val meaning: String, val ex: String, val exZh: String, val card: ReviewCard?)

private class Quiz(val item: WItem, val byWord: Boolean, val opts: List<String>, val right: Int)

private const val P_REPAIR = 0
private const val P_STUDY = 1
private const val P_QUIZ = 2
private const val P_OVER = 3

/** Repairs at most this many cracked words in one go. */
private const val REPAIR_CAP = 20

/**
 * Today's work at the kiln, one run: first the cracked bricks (words due again) are patched, then the new words
 * are shaped (studied one by one) and fired (a quiz round until each is right).
 */
private class WordSession(val book: String, val repairs: List<WItem>, val news: List<WItem>) {
    val items = repairs + news
    var phase by mutableIntStateOf(if (repairs.isNotEmpty()) P_REPAIR else if (news.isNotEmpty()) P_STUDY else P_OVER)
    var pos by mutableIntStateOf(0)
    val queue = mutableStateListOf<WItem>().apply { addAll(repairs) }
    var quiz by mutableStateOf<Quiz?>(null)
    var choice by mutableIntStateOf(-1)
    val graded = HashSet<String>()
    val missedWords = mutableStateListOf<String>()
    val doneWords = mutableStateListOf<String>()
    /** Words whose brick has reached the rail. */
    val laid = mutableStateListOf<String>()
    var right by mutableIntStateOf(0)
    var missed by mutableIntStateOf(0)
    val known = HashSet<String>()
}

private fun short(m: String) = m.split('；', ';').first().trim().let { if (it.length > 26) it.take(25) + "…" else it }

/** Where the kiln's fire mouth is in r_kiln_* (art px): centre x, y and half width. */
private val MOUTH = Triple(195f, 405f, 30f)

/**
 * 单词: the brick kiln. New words from the word book wait on the drying rack as clay bricks, words due again sit
 * cracked in the barrow; "开工" runs both as one job — patch the cracks, then shape and fire the new bricks.
 */
@Composable
fun WordsScreen(model: AppModel, onTab: (Tab) -> Unit, day: Today = todayOf(model)) {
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
    var pool by remember(lang) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    // wrong answers come from the same level: the current book's words and the learner's own cards
    LaunchedEffect(lang, book, books) {
        val fromBook = books[book].orEmpty().shuffled(Random(7)).take(300).mapNotNull { w -> model.dict.lookup(lang, w)?.takeIf { it.meaning.isNotBlank() }?.let { w to short(it.meaning) } }
        val fromCards = p.cards.filter { it.lang == lang && it.meaning.isNotBlank() }.map { it.word to short(it.meaning) }
        pool = (fromBook + fromCards).distinctBy { it.second }
    }
    var starting by remember { mutableIntStateOf(0) }
    LaunchedEffect(starting) {
        if (starting == 0) return@LaunchedEffect
        val extra = starting == 2
        starting = 0
        val repairs = if (extra) emptyList() else due.shuffled().take(REPAIR_CAP).map { c ->
            WItem(c.word, c.reading, short(c.meaning.ifBlank { model.dict.lookup(lang, c.word)?.meaning.orEmpty() }), c.example, c.exampleZh, c)
        }
        val words = books[book].orEmpty().filter { it !in known }.take(if (extra) 5 else minOf(10, newLeft))
        val news = words.mapNotNull { w ->
            val e = model.dict.lookup(lang, w) ?: return@mapNotNull null
            WItem(w, e.reading, short(e.meaning), e.examples.firstOrNull()?.first.orEmpty(), e.examples.firstOrNull()?.second.orEmpty(), null)
        }
        if (repairs.isNotEmpty() || news.isNotEmpty()) session = WordSession(book, repairs, news)
    }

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
                    onStart = { starting = 1 }, onExtra = { starting = 2 })
                Hotbar(Tab.Review, onTab, badge = due.size)
            } else {
                Session(model, lang, s, pool, world, onEnd = { session = null })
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
    onBook: () -> Unit, onStart: () -> Unit, onExtra: () -> Unit,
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
        if (day.quizzes.total > 0) JobLine("验", Color(0xFF4F7BD8), "复查学过的课", day.quizzes, bc)
        JobLine("烧", Color(0xFFE8922E), "背新词", day.news, bc)
        if (due > REPAIR_CAP) Text("还有 ${due - REPAIR_CAP} 块裂砖，下一轮再补", style = pixelStyle(11f, C.Sub))
    }
    Spacer(Modifier.height(up(6)))
    val idle = repairs == 0 && newLeft == 0
    BrickButton(
        if (idle) onExtra else onStart,
        Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(17)).fillMaxWidth().heightIn(min = up(34)),
        frame = "orange", enabled = !idle || words.any { it !in known },
    ) { Text(if (idle) "再烧 5 块" else "开工", style = pixelStyle(17f, Color.White, shadow = true)) }
    Spacer(Modifier.height(up(6)))
}

@Composable
private fun ColumnScope.Session(model: AppModel, lang: String, s: WordSession, pool: List<Pair<String, String>>, world: TowerWorld, onEnd: () -> Unit) {
    val p = model.progress
    val sfx = LocalSfx.current
    fun makeQuiz(it: WItem): Quiz {
        val byWord = it.card != null && it.card.level >= 2
        val others = pool.filter { o -> o.first != it.word && o.second != it.meaning }.shuffled().take(3)
        val opts = ((if (byWord) others.map { o -> o.first } else others.map { o -> o.second }) + (if (byWord) it.word else it.meaning)).shuffled()
        return Quiz(it, byWord, opts, opts.indexOf(if (byWord) it.word else it.meaning))
    }
    fun finish() {
        val today = p.today()
        p.addCards(s.news.filter { it.word !in s.known }.map { ReviewCard(it.word, lang, "book:${s.book}", it.reading, it.meaning, it.ex, it.exZh, 0, today + 1, today) })
        if (s.news.isNotEmpty()) sfx?.play(Sound.Laid) else if (p.dueCards(lang).isEmpty()) sfx?.play(Sound.RepairAll)
        s.phase = P_OVER; s.quiz = null
    }
    fun nextQuiz() {
        s.choice = -1
        if (s.queue.isNotEmpty()) { s.quiz = makeQuiz(s.queue.removeAt(0)); return }
        s.quiz = null
        if (s.phase == P_REPAIR && s.news.isNotEmpty()) { s.phase = P_STUDY; s.pos = 0 } else finish()
    }
    fun studyNext() {
        if (s.pos < s.news.size - 1) s.pos++ else {
            s.queue.addAll(s.news.filter { it.word !in s.known }.shuffled())
            s.phase = P_QUIZ
            nextQuiz()
        }
    }
    LaunchedEffect(s) { if (s.phase == P_REPAIR && s.quiz == null) nextQuiz() }
    val fx = LocalFx.current
    val rail = remember { Rail() }
    val bricks = (TowerWorld.BR[lang] ?: TowerWorld.BR.getValue("ja")).map { Color(it) }
    var tablet by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    /** The word's brick goes up to the rail: a patched one straight from the bench, a new one through the fire. */
    fun lay(w: WItem, from: androidx.compose.ui.geometry.Offset) {
        val i = s.items.indexOf(w); val u = rail.width / 195f
        val land = { s.laid.add(w.word); sfx?.play(Sound.Lay, 0.6f); fx.dust(rail.place(i), rail.brickWidth() * u, 6) }
        if (u <= 0f) { s.laid.add(w.word); return }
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
    val cur = when (s.phase) {
        P_STUDY -> s.repairs.size + s.pos
        P_REPAIR, P_QUIZ -> s.quiz?.let { q -> s.items.indexOf(q.item) } ?: -1
        else -> -1
    }
    // header: close, what is being done, progress over the whole job
    Row(Modifier.fillMaxWidth().padding(start = up(5), end = up(5), top = up(5)), verticalAlignment = Alignment.Top) {
        PixelButton(onEnd, Modifier.size(up(26), up(27)), pal = Pal.Cream) { PxIcon("x") }
        Spacer(Modifier.weight(1f))
        val label = when (s.phase) { P_REPAIR -> "补裂砖"; P_STUDY -> "认新砖"; P_QUIZ -> "烧新砖"; else -> "收工" }
        WoodTitle(label, sub = "${s.doneWords.size} / $total")
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.width(up(26)))
    }
    Spacer(Modifier.height(up(4)))
    StepRail(total, cur, lang, { i -> val w = s.items[i].word; when { w in s.laid -> 1; w in s.missedWords -> 2; else -> 0 } }, rail = rail)
    // the fire shows here; the work lies on the bench below it
    Spacer(Modifier.height(up(98)))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = up(7))) {
        Spacer(Modifier.height(up(18)))   // room for the tablet to fall through
        when (s.phase) {
            P_OVER -> {
                Column(Modifier.fillMaxWidth().dropIn(16f).frame("clay").padding(start = up(10), end = up(10), top = up(8), bottom = up(12))) {
                    Text("收工！", style = pixelStyle(18f, C.Good))
                    Spacer(Modifier.height(up(2)))
                    val newN = s.news.size - s.known.size
                    Text(
                        listOfNotNull(
                            if (s.repairs.isNotEmpty()) "补好 ${s.right} 块裂砖" + if (s.missed > 0) "，${s.missed} 个词明天再来" else "" else null,
                            if (newN > 0) "烧好 $newN 块新砖，明天来回顾" else null,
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
            P_STUDY -> androidx.compose.runtime.key(s.pos) { Box(Modifier.dropIn(16f) { sfx?.play(Sound.Lay, 0.4f) }) { WordTablet(model, lang, s.news[s.pos], repair = false, cracked = false, reveal = true) } }
            else -> s.quiz?.let { q -> androidx.compose.runtime.key(q) {
                val answered = s.choice >= 0
                val repair = q.item.card != null
                Box(Modifier.dropIn(16f) { sfx?.play(Sound.Lay, 0.4f) }.onGloballyPositioned { tablet = it.boundsInRoot() }) {
                    WordTablet(model, lang, q.item, repair = repair, cracked = repair, reveal = answered, showWord = !q.byWord, healed = answered && s.choice == q.right)
                }
                Spacer(Modifier.height(up(5)))
                Text(if (q.byWord) "哪个词是这个意思？" else "它是什么意思？", style = pixelStyle(12f, Color.White, shadow = true), modifier = Modifier.padding(start = up(2)))
                Spacer(Modifier.height(up(3)))
                fun pick(i: Int, box: androidx.compose.ui.geometry.Rect) {
                    if (answered) return
                    s.choice = i
                    val ok = i == q.right
                    sfx?.play(if (ok) Sound.Correct else Sound.Wrong)
                    val c = q.item.card
                    if (c != null && s.graded.add(c.word)) {
                        p.grade(c, if (ok) 2 else 0)
                        if (ok) { s.right++; sfx?.play(Sound.Repair) } else s.missed++
                    }
                    if (ok) { if (q.item.word !in s.doneWords) { s.doneWords.add(q.item.word); lay(q.item, box.center) } } else { if (q.item.word !in s.missedWords) s.missedWords.add(q.item.word); s.queue.add(q.item) }
                }
                q.opts.chunked(2).forEachIndexed { row, pair ->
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
            P_OVER -> BrickButton(onEnd, Modifier.weight(1f).heightIn(min = up(32)), frame = "orange") { Text("收工", style = pixelStyle(17f, Color.White, shadow = true)) }
            P_STUDY -> {
                PixelButton({
                    // already known: no quiz, first look again in a week
                    val w = s.news[s.pos]; s.known.add(w.word); s.doneWords.add(w.word); s.laid.add(w.word)
                    val today = p.today()
                    p.addCards(listOf(ReviewCard(w.word, lang, "book:${s.book}", w.reading, w.meaning, w.ex, w.exZh, 2, today + 7, today)))
                    studyNext()
                }, Modifier.weight(0.38f).fillMaxHeight().heightIn(min = up(32)), pal = Pal.Cream) { Text("早就认识", style = pixelStyle(12f)) }
                BrickButton({ sfx?.play(Sound.Step); studyNext() }, Modifier.weight(0.62f).heightIn(min = up(32)), frame = "orange") {
                    Text(if (s.pos < s.news.size - 1) "记住了" else "送进窑里烧", style = pixelStyle(15f, Color.White, shadow = true))
                }
            }
            else -> {
                val answered = s.choice >= 0
                val ok = answered && s.quiz?.let { s.choice == it.right } == true
                BrickButton({ nextQuiz() }, Modifier.weight(1f).heightIn(min = up(32)), enabled = answered, frame = "orange") {
                    Text(
                        when { !answered -> "选一个"; ok && s.phase == P_REPAIR -> "补好了 · 继续"; ok -> "烧好了 · 继续"; else -> "等会儿再考 · 继续" },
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
private fun WordTablet(model: AppModel, lang: String, w: WItem, repair: Boolean, cracked: Boolean, reveal: Boolean, showWord: Boolean = true, healed: Boolean = false) {
    Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().frame("clay").heightIn(min = up(if (reveal) 0 else 112)).padding(start = up(10), end = up(9), top = up(8), bottom = up(12))) {
            Box(Modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.Top) {
                Box(Modifier.pixelNote(if (repair) Color(0xFFD9504A) else Color(0xFFE8922E), C.Out).padding(horizontal = up(3), vertical = up(1))) {
                    Text(if (repair) "补" else "新", style = pixelStyle(11f, Color.White, shadow = true))
                }
                Spacer(Modifier.weight(1f))
                SpeakButton { model.speaker.say(w.word, lang) }
            }
            Column(Modifier.fillMaxWidth().padding(top = up(if (reveal) 0 else 10), bottom = up(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showWord || reveal) Text(w.word, style = pixelStyle(if (w.word.length > 10) 22f else 36f), textAlign = TextAlign.Center)
                else Text(w.meaning, style = pixelStyle(17f), textAlign = TextAlign.Center)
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
                if (w.ex.isNotBlank()) {
                    Spacer(Modifier.height(up(4)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        SpeakButton { model.speaker.say(w.ex, lang) }
                        Spacer(Modifier.width(up(4)))
                        Column(Modifier.weight(1f)) {
                            Text(w.ex, style = bodyStyle(14f))
                            if (w.exZh.isNotBlank()) Text(w.exZh, style = bodyStyle(12f, C.Sub))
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
