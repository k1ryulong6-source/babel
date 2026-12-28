package com.babel.tower.data

import android.content.Context
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.zip.ZipInputStream

/** What an import produced: a title, the sections to read, and where it came from (a URL for web pages). */
data class Parsed(val title: String, val chapters: List<Section>, val src: String = "")
data class Section(val title: String, val text: String)

class ImportError(msg: String) : Exception(msg)

/**
 * Turning files and links into readable sections (port of the web app's book import, index.html 「导入书籍」):
 * epub by its spine, txt by chapter headings, pdf by its text layer, html and web pages by their main text.
 * Sections longer than [MAX] are cut at paragraph breaks so the reader stays quick.
 */
object BookImport {
    const val MAX = 12000

    fun file(ctx: Context, name: String, bytes: ByteArray, lang: String): Parsed {
        val base = name.substringAfterLast('/').substringBeforeLast('.')
        val p = when (name.substringAfterLast('.', "").lowercase()) {
            "epub" -> epub(bytes)
            "pdf" -> pdf(ctx, bytes, base)
            "html", "htm", "xhtml" -> html(decode(bytes, lang), "").let { Parsed(it.title.ifBlank { base }, split(it.chapters.first().text, it.title.ifBlank { base })) }
            else -> Parsed(base, split(decode(bytes, lang), base))
        }
        val out = p.copy(title = p.title.ifBlank { base })
        if (out.chapters.isEmpty() || out.chapters.sumOf { it.text.length } < 20) throw ImportError("读不出文字：可能是扫描版 PDF、加密的电子书，或者文件损坏。")
        return out
    }

    // ---------------------------------------------------------------------------------------------------------- text

    /** UTF-8 (or a BOM) if it decodes cleanly; otherwise the usual legacy encoding for the language. */
    fun decode(b: ByteArray, lang: String): String {
        if (b.size >= 2 && b[0] == 0xFF.toByte() && b[1] == 0xFE.toByte()) return String(b, Charsets.UTF_16LE).drop(1)
        if (b.size >= 2 && b[0] == 0xFE.toByte() && b[1] == 0xFF.toByte()) return String(b, Charsets.UTF_16BE).drop(1)
        val utf = runCatching {
            Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
        }.getOrNull()
        if (utf != null) return utf.removePrefix("﻿")
        val guesses = if (lang == "ja") listOf("windows-31j", "EUC-JP", "GB18030") else listOf("GB18030", "windows-1252")
        for (g in guesses) {
            val s = runCatching {
                Charset.forName(g).newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
            }.getOrNull()
            if (s != null) return s
        }
        return try { String(b, Charset.forName(guesses.first())) } catch (_: CharacterCodingException) { String(b) }
    }

    private val HEAD = Regex(
        """^(第[〇一二三四五六七八九十百千零0-9０-９]+[章回节節話话部篇卷幕]|chapter\s+\w+|cap[ií]tulo\s+\w+|[IVXLC]+\.?\s*$)[^\n]{0,40}$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE),
    )

    /** Cut a long text into sections: at chapter headings when there are any, then at paragraph breaks past [MAX]. */
    fun split(raw: String, fallback: String): List<Section> {
        val text = raw.replace("\r\n", "\n").replace('\r', '\n').replace(Regex("[ \t　]+\n"), "\n").replace(Regex("\n{3,}"), "\n\n").trim()
        val marks = HEAD.findAll(text).toList()
        val parts = ArrayList<Section>()
        if (marks.size >= 2) {
            if (marks[0].range.first > 200) parts.add(Section("前言", text.substring(0, marks[0].range.first)))
            marks.forEachIndexed { j, m ->
                val end = if (j + 1 < marks.size) marks[j + 1].range.first else text.length
                parts.add(Section(m.value.trim(), text.substring(m.range.last + 1, end)))
            }
        } else parts.add(Section(fallback, text))
        val out = ArrayList<Section>()
        for (p in parts) {
            val t = p.text.trim()
            if (t.isEmpty()) continue
            if (t.length <= MAX) { out.add(Section(p.title, t)); continue }
            val paras = t.split(Regex("\n\\s*\n")).flatMap { if (it.length > MAX) it.chunked(MAX) else listOf(it) }
            val cur = StringBuilder(); var k = 1
            val pieces = ArrayList<String>()
            for (para in paras) {
                if (cur.length + para.length > MAX && cur.isNotEmpty()) { pieces.add(cur.toString().trim()); cur.clear() }
                cur.append(para).append("\n\n")
            }
            if (cur.isNotBlank()) pieces.add(cur.toString().trim())
            for (piece in pieces) out.add(Section(if (pieces.size > 1) "${p.title}（${k++}）" else p.title, piece))
        }
        return out
    }

    // ---------------------------------------------------------------------------------------------------------- html

    /** The readable text of a page: headings and paragraphs from its main block, without menus, ads and furigana. */
    fun html(src: String, url: String): Parsed {
        val doc = if (url.isNotBlank()) Jsoup.parse(src, url) else Jsoup.parse(src)
        val title = (doc.selectFirst("meta[property=og:title]")?.attr("content")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("h1")?.text()?.takeIf { it.isNotBlank() } ?: doc.title()).trim()
        return Parsed(title, listOf(Section(title, mainText(doc))), url)
    }

    private fun mainText(doc: Document): String {
        doc.select("script,style,noscript,nav,header,footer,aside,form,button,iframe,svg,rt,rp,figure figcaption,[role=navigation],[role=tablist],[aria-hidden=true],.mw-editsection,.mw-jump-link,.vector-page-toolbar,.vector-menu,#toc,.toc,.navbox,.infobox,.hatnote,sup.reference,.reflist,.ad,.ads,.advert,.share,.related,.comments,#comments,.breadcrumb,.menu").remove()
        val body = doc.body() ?: return ""
        val main = body.selectFirst("article, main, [itemprop=articleBody], .article-body, .post-content, .entry-content, .article__body, #article, #content") ?: best(body)
        val blocks = main.select("h1,h2,h3,h4,p,li,blockquote,pre,dd").filter { el -> el.parents().none { it.tagName() in BLOCK } }
        val lines = blocks.map { it.text().replace(Regex("\\s+"), " ").trim() }.filter { it.length > 1 }
        return (if (lines.isNotEmpty()) lines else listOf(main.text())).joinToString("\n\n").replace(Regex("\n{3,}"), "\n\n").trim()
    }

    private val BLOCK = setOf("p", "li", "blockquote", "pre", "dd", "h1", "h2", "h3", "h4")

    /** No marked-up article: take the element holding the most paragraph text directly. */
    private fun best(body: Element): Element {
        var top: Element = body; var score = 0
        for (e in body.select("div, section, td")) {
            val s = e.children().filter { it.tagName() == "p" || it.tagName() == "br" }.sumOf { it.text().length } + e.ownText().length
            if (s > score) { score = s; top = e }
        }
        return if (score > 200) top else body
    }

    /** Fetch a web page (following redirects), decode it by its declared charset and keep its main text. */
    fun web(url: String, lang: String): Parsed {
        val u = url.trim().let { if (Regex("^https?://", RegexOption.IGNORE_CASE).containsMatchIn(it)) it else "https://$it" }
        var target = URL(u)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {
            conn = (target.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000; readTimeout = 20000; instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
                setRequestProperty("Accept-Language", when (lang) { "ja" -> "ja,en;q=0.5"; "es" -> "es,en;q=0.5"; else -> "en" })
            }
            val code = conn.responseCode
            if (code in 300..399 && hops++ < 6) { target = URI(target.toString()).resolve(conn.getHeaderField("Location") ?: break).toURL(); conn.disconnect(); continue }
            if (code >= 400) throw ImportError("网页打不开（$code）。")
            break
        }
        val bytes = conn.inputStream.use { it.readBytes() }
        val ct = conn.contentType.orEmpty()
        conn.disconnect()
        if (ct.contains("epub", true) || target.path.endsWith(".epub", true)) return epub(bytes).copy(src = target.toString())
        if (ct.startsWith("text/plain")) return Parsed(target.path.substringAfterLast('/'), split(decode(bytes, lang), target.host), target.toString())
        val cs = Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(ct)?.groupValues?.get(1)
            ?: Regex("<meta[^>]+charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE).find(String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1)
        val src = cs?.let { runCatching { String(bytes, Charset.forName(it)) }.getOrNull() } ?: decode(bytes, lang)
        val p = html(src, target.toString())
        val text = p.chapters.first().text
        if (text.length < 40) throw ImportError("这个网页抓不到正文（可能要登录，或者正文是用脚本加载的）。可以复制正文后用“粘贴文字”导入。")
        return Parsed(p.title.ifBlank { target.host }, split(text, p.title.ifBlank { target.host }), target.toString())
    }

    // ---------------------------------------------------------------------------------------------------------- epub

    fun epub(bytes: ByteArray): Parsed {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory) files[e.name] = z.readBytes() }
        }
        fun txt(p: String) = files[p]?.let { String(it, Charsets.UTF_8) }
        val cont = txt("META-INF/container.xml") ?: throw ImportError("这不是有效的 epub 文件。")
        val opfPath = Regex("full-path=\"([^\"]+)\"").find(cont)?.groupValues?.get(1) ?: throw ImportError("这不是有效的 epub 文件。")
        val base = if ('/' in opfPath) opfPath.substringBeforeLast('/') + "/" else ""
        val opf = Jsoup.parse(txt(opfPath) ?: throw ImportError("这不是有效的 epub 文件。"), "", org.jsoup.parser.Parser.xmlParser())
        if (files.keys.any { it.endsWith("encryption.xml") } && opf.select("manifest > item").isNotEmpty() && files["META-INF/encryption.xml"]?.let { String(it).contains("EncryptedData") } == true)
            throw ImportError("这本 epub 有版权加密（DRM），读不出来。")
        val title = opf.select("metadata > *").firstOrNull { it.tagName().endsWith("title") }?.text().orEmpty()
        val man = opf.select("manifest > item").associate { it.attr("id") to it.attr("href") }
        // section titles from the table of contents (epub 2 toc.ncx), keyed by file
        val tocTitles = HashMap<String, String>()
        opf.select("manifest > item").firstOrNull { it.attr("media-type") == "application/x-dtbncx+xml" }?.let { item ->
            val ncxPath = norm(base + item.attr("href"))
            txt(ncxPath)?.let { Jsoup.parse(it, "", org.jsoup.parser.Parser.xmlParser()) }?.select("navPoint")?.forEach { np ->
                val label = np.selectFirst("navLabel > text")?.text().orEmpty()
                val src = java.net.URLDecoder.decode(np.selectFirst("content")?.attr("src")?.substringBefore('#').orEmpty(), "UTF-8")
                val key = norm(ncxPath.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" } + src)
                if (label.isNotBlank() && key !in tocTitles) tocTitles[key] = label
            }
        }
        val out = ArrayList<Section>()
        for (ref in opf.select("spine > itemref")) {
            val href = man[ref.attr("idref")] ?: continue
            val path = norm(base + java.net.URLDecoder.decode(href, "UTF-8"))
            val doc = Jsoup.parse(txt(path) ?: continue)
            doc.select("rt,rp,script,style").remove()
            val t = tocTitles[path] ?: doc.selectFirst("h1,h2,h3")?.text()?.takeIf { it.isNotBlank() } ?: doc.title().takeIf { it.isNotBlank() } ?: "第 ${out.size + 1} 部分"
            val body = doc.select("h1,h2,h3,h4,p,li,blockquote,pre").filter { el -> el.parents().none { it.tagName() in BLOCK } }
                .map { it.text().replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }
                .ifEmpty { listOf(doc.body()?.text().orEmpty()) }.joinToString("\n\n")
            if (body.length > 40) for (c in split(body, t)) out.add(Section(if (c.title.startsWith(t)) c.title else t, c.text))
        }
        return Parsed(title, out)
    }

    private fun norm(p: String): String {
        val st = ArrayList<String>()
        for (s in p.split('/')) when (s) { "", "." -> {}; ".." -> if (st.isNotEmpty()) st.removeAt(st.lastIndex); else -> st.add(s) }
        return st.joinToString("/")
    }

    // ----------------------------------------------------------------------------------------------------------- pdf

    fun pdf(ctx: Context, bytes: ByteArray, name: String): Parsed {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(ctx.applicationContext)
        val text = com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes).use { d ->
            if (d.isEncrypted) throw ImportError("这个 PDF 加密了，读不出来。")
            com.tom_roush.pdfbox.text.PDFTextStripper().apply { paragraphStart = "\n" }.getText(d)
        }
        // join lines a page broke mid-sentence
        val joined = text.replace(Regex("([^\\n。．.!?！？」』”])\\n(?!\\n)")) { m -> m.groupValues[1] + if (Regex("[A-Za-zÀ-ÿ,;]$").containsMatchIn(m.groupValues[1])) " " else "" }
        if (joined.trim().length < 20) throw ImportError("这个 PDF 没有文字层（可能是扫描版），读不出来。")
        return Parsed(name, split(joined, name))
    }
}
