package com.babel.tower.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import com.babel.tower.data.Langs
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

private const val LEARN = 0
private const val REPAIR = 1

/** A run of 背新词 (study each word, then a quiz round until all are right) or 修补 (quiz each due word). */
private class WordSession(val kind: Int, val book: String, val items: List<WItem>) {
    var studying by mutableStateOf(kind == LEARN)
    var pos by mutableIntStateOf(0)
    val queue = mutableStateListOf<WItem>().apply { if (kind == REPAIR) addAll(items) }
    var quiz by mutableStateOf<Quiz?>(null)
    var choice by mutableIntStateOf(-1)
    val graded = HashSet<String>()
    var right by mutableIntStateOf(0)
    var missed by mutableIntStateOf(0)
    var over by mutableStateOf(false)
    val known = HashSet<String>()
}

private fun short(m: String) = m.split('；', ';').first().trim().let { if (it.length > 26) it.take(25) + "…" else it }

/**
 * 单词: learn new words from the word books (the main job) and repair the cracks — the words that are due again,
 * from lessons and from earlier word sessions. Both are one page.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WordsScreen(model: AppModel, onTab: (Tab) -> Unit) {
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
    var session by remember(lang) { mutableStateOf<WordSession?>(null) }
    var bookMenu by remember { mutableStateOf(false) }
    var pool by remember(lang) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    // wrong answers come from the same level: the current book's words and the learner's own cards
    LaunchedEffect(lang, book, books) {
        val fromBook = books[book].orEmpty().shuffled(Random(7)).take(300).mapNotNull { w -> model.dict.lookup(lang, w)?.takeIf { it.meaning.isNotBlank() }?.let { w to short(it.meaning) } }
        val fromCards = p.cards.filter { it.lang == lang && it.meaning.isNotBlank() }.map { it.word to short(it.meaning) }
        pool = (fromBook + fromCards).distinctBy { it.second }
    }
    var starting by remember { mutableStateOf(0) }
    LaunchedEffect(starting) {
        if (starting == 0) return@LaunchedEffect
        val kind = if (starting > 0) LEARN else REPAIR
        starting = 0
        if (kind == LEARN) {
            val words = books[book].orEmpty().filter { it !in known }.take(if (today >= target) 5 else minOf(10, target - today))
            val items = words.mapNotNull { w ->
                val e = model.dict.lookup(lang, w) ?: return@mapNotNull null
                WItem(w, e.reading, short(e.meaning), e.examples.firstOrNull()?.first.orEmpty(), e.examples.firstOrNull()?.second.orEmpty(), null)
            }
            if (items.isNotEmpty()) session = WordSession(LEARN, book, items)
        } else {
            val items = due.shuffled().take(30).map { c -> WItem(c.word, c.reading, short(c.meaning.ifBlank { model.dict.lookup(lang, c.word)?.meaning.orEmpty() }), c.example, c.exampleZh, c) }
            if (items.isNotEmpty()) session = WordSession(REPAIR, "", items)
        }
    }

    Box(Modifier.fillMaxSize()) {
        DuskBackdrop(lang)
        val s = session
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = up(3))) {
            if (s == null) {
                Overview(model, lang, book, books[book].orEmpty(), known, today, target, due.size, onBook = { bookMenu = true },
                    onLearn = { starting = 1 }, onRepair = { starting = -1 })
                Hotbar(Tab.Review, onTab, badge = due.size)
            } else {
                Session(model, lang, s, pool, onEnd = { session = null })
            }
        }
        if (bookMenu) HydraulicSheet({ bookMenu = false }) { close ->
            Text("换词书", style = pixelStyle(16f))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Overview(
    model: AppModel, lang: String, book: String, words: List<String>, known: Set<String>, today: Int, target: Int, due: Int,
    onBook: () -> Unit, onLearn: () -> Unit, onRepair: () -> Unit,
) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = up(5))) {
        Spacer(Modifier.height(up(5)))
        WoodTitle("背单词", Modifier.align(Alignment.CenterHorizontally), sub = "${Langs.long(lang)} · ${bookName(lang, book)}")
        Spacer(Modifier.height(up(8)))
        Column(Modifier.fillMaxWidth().frame("cream").padding(start = up(9), end = up(9), top = up(8), bottom = up(10))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(bookName(lang, book), style = pixelStyle(15f))
                    Text("已学 ${words.count { it in known }} / ${words.size}", style = pixelStyle(11f, C.Sub))
                }
                PixelButton(onBook, Modifier.heightIn(min = up(24)), pal = Pal.Cream) { Text("换词书", style = pixelStyle(12f)) }
            }
            Spacer(Modifier.height(up(6)))
            Text(if (today >= target) "今天的 $target 块新砖都砌好了" else "今天砌 $target 块新砖，已砌 $today 块", style = pixelStyle(12f, C.Sub))
            Spacer(Modifier.height(up(3)))
            // today's new words as a row of bricks
            FlowRow(horizontalArrangement = Arrangement.spacedBy(up(2)), verticalArrangement = Arrangement.spacedBy(up(2))) {
                for (i in 0 until maxOf(target, today)) Brick(if (i < today) BrickState.Done else BrickState.Todo, 12, 7, seed = i, colors = model.sceneBrick(lang))
            }
            Spacer(Modifier.height(up(6)))
            Row(horizontalArrangement = Arrangement.spacedBy(up(4))) {
                Stat("$today", "今日新词", Modifier.weight(1f))
                Stat("$due", if (due > 0) "道裂缝待修补" else "没有裂缝", Modifier.weight(1f), warn = due > 0)
            }
        }
        Spacer(Modifier.height(up(6)))
        MentorSays(lang, if (due > 0) "idle" else "happy",
            when {
                due > 0 && today < target -> (if (lang == "ja") "まず修理だ。" else if (lang == "es") "Primero, a reparar." else "Repairs first.") to "先补裂缝，再背新词。"
                today < target -> (if (lang == "ja") "さあ、積もう！" else if (lang == "es") "¡A construir!" else "Let's build!") to "今天的新词还没背完。"
                else -> (if (lang == "ja") "よく頑張った！" else if (lang == "es") "¡Buen trabajo!" else "Good work today!") to "今天的砖都砌好了，想多学可以再来一组。"
            })
    }
    Spacer(Modifier.height(up(4)))
    BrickButton(onLearn, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(10)).fillMaxWidth().heightIn(min = up(36)), frame = "orange", enabled = words.any { it !in known }) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (today >= target) "再背一组" else "背新词", style = pixelStyle(17f, Color.White, shadow = true))
            Text(if (today >= target) "5 个新词" else "${minOf(10, target - today)} 个新词", style = pixelStyle(11f, Color(0xFFFFEBD0), shadow = true))
        }
    }
    Spacer(Modifier.height(up(4)))
    BrickButton(onRepair, Modifier.align(Alignment.CenterHorizontally).padding(horizontal = up(10)).fillMaxWidth().heightIn(min = up(30)), colors = model.sceneBrick(lang), enabled = due > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PxIcon("crack")
            Spacer(Modifier.width(up(3)))
            Text(if (due > 0) "修补裂缝（$due）" else "今天没有裂缝", style = pixelStyle(14f, if (due > 0) Color.White else C.Sub, shadow = due > 0))
        }
    }
    Spacer(Modifier.height(up(5)))
}

@Composable
private fun Stat(n: String, label: String, modifier: Modifier, warn: Boolean = false) {
    Column(modifier.pixelNote().padding(horizontal = up(5), vertical = up(3))) {
        Text(n, style = pixelStyle(17f, if (warn) C.Bad else C.Ink))
        Text(label, style = pixelStyle(11f, C.Sub))
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Session(model: AppModel, lang: String, s: WordSession, pool: List<Pair<String, String>>, onEnd: () -> Unit) {
    val p = model.progress
    val sfx = LocalSfx.current
    fun makeQuiz(it: WItem): Quiz {
        val byWord = it.card != null && it.card.level >= 2
        val others = pool.filter { o -> o.first != it.word && o.second != it.meaning }.shuffled().take(3)
        val opts = ((if (byWord) others.map { o -> o.first } else others.map { o -> o.second }) + (if (byWord) it.word else it.meaning)).shuffled()
        return Quiz(it, byWord, opts, opts.indexOf(if (byWord) it.word else it.meaning))
    }
    fun nextQuiz() {
        s.choice = -1
        if (s.queue.isEmpty()) {
            // all right: new words become cards (their first repair is tomorrow)
            if (s.kind == LEARN) {
                val today = p.today()
                p.addCards(s.items.filter { it.word !in s.known }.map { ReviewCard(it.word, lang, "book:${s.book}", it.reading, it.meaning, it.ex, it.exZh, 0, today + 1, today) })
                sfx?.play(Sound.Laid)
            } else if (p.dueCards(lang).isEmpty()) sfx?.play(Sound.RepairAll)
            s.over = true; s.quiz = null
        } else s.quiz = makeQuiz(s.queue.removeAt(0))
    }
    LaunchedEffect(s, s.studying) { if (!s.studying && s.quiz == null && !s.over) nextQuiz() }
    val total = s.items.size
    // header: close, kind, progress
    Row(Modifier.fillMaxWidth().padding(start = up(4), end = up(4), top = up(3)), verticalAlignment = Alignment.CenterVertically) {
        PixelButton(onEnd, Modifier.size(up(24), up(25)), pal = Pal.Cream) { PxIcon("x") }
        Spacer(Modifier.weight(1f))
        WoodTitle(if (s.kind == LEARN) (if (s.studying) "背新词 · 认识" else "背新词 · 小测") else "修补裂缝", size = 13f)
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(up(24), up(25)))
    }
    Spacer(Modifier.height(up(4)))
    val doneN = if (s.studying) s.pos else total - s.queue.size - (if (s.quiz != null) 1 else 0)
    StepRail(total, doneN, lang, { i -> if (i < doneN) 1 else 0 })
    Spacer(Modifier.height(up(4)))
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = up(5))) {
        when {
            s.over -> {
                Column(Modifier.fillMaxWidth().frame("cream").padding(start = up(9), end = up(9), top = up(8), bottom = up(10))) {
                    MentorSays(lang, "happy", if (s.kind == LEARN) mentorLine(lang, true, total).first to "这 ${total - s.known.size} 个新词砌上了，明天来修补。" else mentorLine(lang, true, total).first to "补好 ${s.right} 道裂缝" + if (s.missed > 0) "，${s.missed} 个词明天再来。" else "。")
                    Spacer(Modifier.height(up(5)))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(up(3)), verticalArrangement = Arrangement.spacedBy(up(3))) {
                        val bc = model.sceneBrick(lang)
                        s.items.forEach { w -> Box(Modifier.pixelNote(bc[1], C.Out).padding(horizontal = up(4), vertical = up(2))) { Text(w.word, style = bodyStyle(14f, Color.White)) } }
                    }
                }
            }
            s.studying -> {
                val w = s.items[s.pos]
                WordCard(model, lang, w, cracked = false, reveal = true)
            }
            else -> s.quiz?.let { q ->
                val answered = s.choice >= 0
                WordCard(model, lang, q.item, cracked = s.kind == REPAIR && !(answered && s.choice == q.right), reveal = answered, hideMeaning = true, showWord = !q.byWord)
                Spacer(Modifier.height(up(5)))
                Text(if (q.byWord) "选出这个意思的词" else "选出它的意思", style = pixelStyle(12f, Color.White, shadow = true))
                Spacer(Modifier.height(up(3)))
                q.opts.forEachIndexed { i, o ->
                    val pal = when { !answered -> Pal.Cream; i == q.right -> Pal.Green; i == s.choice -> Pal.Red; else -> Pal.Cream }
                    PixelButton({
                        if (answered) return@PixelButton
                        s.choice = i
                        val ok = i == q.right
                        sfx?.play(if (ok) Sound.Correct else Sound.Wrong)
                        val c = q.item.card
                        if (c != null && s.graded.add(c.word)) {
                            p.grade(c, if (ok) 2 else 0)
                            if (ok) { s.right++; sfx?.play(Sound.Repair) } else s.missed++
                        }
                        if (!ok) s.queue.add(q.item)
                    }, Modifier.fillMaxWidth().heightIn(min = up(26)).padding(bottom = up(3)), pal = pal, raised = !(answered && (i == q.right || i == s.choice))) {
                        Text(o, style = bodyStyle(15f, if (pal == Pal.Cream) C.Ink else Color.White), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    }
                }
                if (answered) {
                    Spacer(Modifier.height(up(3)))
                    val ok = s.choice == q.right
                    MentorSays(lang, if (ok) "happy" else "worry", mentorLine(lang, ok, s.queue.size + s.right).first to (if (ok) (if (s.kind == REPAIR) "裂缝补上了。" else "记住了。") else "等会儿再考你一次。"))
                }
            }
        }
        Spacer(Modifier.height(up(5)))
    }
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = up(5), vertical = up(3)), horizontalArrangement = Arrangement.spacedBy(up(4))) {
        when {
            s.over -> BrickButton(onEnd, Modifier.weight(1f).heightIn(min = up(30)), colors = model.sceneBrick(lang)) { Text("好", style = pixelStyle(15f, Color.White, shadow = true)) }
            s.studying -> {
                PixelButton({
                    // already known: skip the quiz, first repair in a week
                    val w = s.items[s.pos]; s.known.add(w.word)
                    val today = p.today()
                    p.addCards(listOf(ReviewCard(w.word, lang, "book:${s.book}", w.reading, w.meaning, w.ex, w.exZh, 2, today + 7, today)))
                    if (s.pos < s.items.size - 1) s.pos++ else { s.queue.addAll(s.items.filter { it.word !in s.known }.shuffled()); s.studying = false }
                }, Modifier.weight(0.4f).fillMaxHeight().heightIn(min = up(30)), pal = Pal.Cream) { Text("早就认识", style = pixelStyle(12f)) }
                PixelButton({
                    sfx?.play(Sound.Step)
                    if (s.pos < s.items.size - 1) s.pos++ else { s.queue.addAll(s.items.filter { it.word !in s.known }.shuffled()); s.studying = false }
                }, Modifier.weight(0.6f).heightIn(min = up(30))) { Text(if (s.pos < s.items.size - 1) "记住了" else "开始小测", style = pixelStyle(14f, Color.White, shadow = true)) }
            }
            else -> PixelButton({ nextQuiz() }, Modifier.weight(1f).heightIn(min = up(30)), enabled = s.choice >= 0) {
                Text(if (s.choice >= 0) "继续" else "先选一个", style = pixelStyle(14f, Color.White, shadow = true))
            }
        }
    }
}

/** The word carved into a brick slab, with its reading, meaning and example below. */
@Composable
private fun WordCard(model: AppModel, lang: String, w: WItem, cracked: Boolean, reveal: Boolean, hideMeaning: Boolean = false, showWord: Boolean = true) {
    Column(Modifier.fillMaxWidth()) {
        BrickSlab(lang, Modifier.fillMaxWidth().heightIn(min = up(64)), cracked = cracked) {
            Column(Modifier.fillMaxWidth().padding(horizontal = up(10), vertical = up(10)), horizontalAlignment = Alignment.CenterHorizontally) {
                if (showWord || reveal) Text(w.word, style = pixelStyle(if (w.word.length > 10) 20f else 30f, Color.White, shadow = true), textAlign = TextAlign.Center)
                else Text(w.meaning, style = pixelStyle(17f, Color.White, shadow = true), textAlign = TextAlign.Center)
                if (reveal && w.reading.isNotBlank() && w.reading != w.word) Text(w.reading, style = pixelStyle(13f, Color(0xFFFFE3B0), shadow = true))
            }
            Box(Modifier.align(Alignment.TopEnd).padding(up(4))) { SpeakButton { model.speaker.say(w.word, lang) } }
        }
        if (reveal) {
            Spacer(Modifier.height(up(4)))
            Column(Modifier.fillMaxWidth().frame("cream").padding(start = up(9), end = up(9), top = up(7), bottom = up(9))) {
                if (!hideMeaning || reveal) Text(w.meaning.ifBlank { "（词库里没有这个词的释义）" }, style = bodyStyle(15f, bold = true))
                if (w.ex.isNotBlank()) {
                    Spacer(Modifier.height(up(4)))
                    Row(Modifier.fillMaxWidth().pixelNote().padding(up(4)), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(w.ex, style = bodyStyle(14f))
                            if (w.exZh.isNotBlank()) Text(w.exZh, style = bodyStyle(12f, C.Sub))
                        }
                        SpeakButton { model.speaker.say(w.ex, lang) }
                    }
                }
                if (w.card != null && w.card.lessonId.isNotEmpty() && !w.card.lessonId.startsWith("book:")) {
                    Spacer(Modifier.height(up(3)))
                    Text("来自课文 ${w.card.lessonId}", style = pixelStyle(11f, C.Sub))
                }
            }
        }
    }
}
