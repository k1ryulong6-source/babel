package com.babel.tower

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.babel.tower.data.BookImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BookImportTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    /** A tiny epub: two chapters (one with furigana), titles from toc.ncx. */
    private fun epub(): ByteArray {
        val bo = ByteArrayOutputStream()
        ZipOutputStream(bo).use { z ->
            fun put(n: String, s: String) { z.putNextEntry(ZipEntry(n)); z.write(s.toByteArray()); z.closeEntry() }
            put("mimetype", "application/epub+zip")
            put("META-INF/container.xml", """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            put("OEBPS/content.opf", """<?xml version="1.0"?><package><metadata><dc:title>吾輩は猫である</dc:title></metadata>
                <manifest><item id="c1" href="text/ch1.xhtml" media-type="application/xhtml+xml"/><item id="c2" href="text/ch%202.xhtml" media-type="application/xhtml+xml"/>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/></manifest><spine toc="ncx"><itemref idref="c1"/><itemref idref="c2"/></spine></package>""")
            put("OEBPS/toc.ncx", """<?xml version="1.0"?><ncx><navMap><navPoint><navLabel><text>一</text></navLabel><content src="text/ch1.xhtml"/></navPoint>
                <navPoint><navLabel><text>二</text></navLabel><content src="text/ch%202.xhtml#p1"/></navPoint></navMap></ncx>""")
            put("OEBPS/text/ch1.xhtml", """<html><body><h1>一</h1><p>吾輩は<ruby>猫<rt>ねこ</rt></ruby>である。名前はまだ無い。</p><p>どこで生れたかとんと見当がつかぬ。何でも薄暗いじめじめした所でニャーニャー泣いていた事だけは記憶している。吾輩はここで始めて人間というものを見た。</p></body></html>""")
            put("OEBPS/text/ch 2.xhtml", """<html><body><p>吾輩はここで始めて人間というものを見た。しかもあとで聞くとそれは書生という人間中で一番獰悪な種族であったそうだ。この書生というのは時々我々を捕えて煮て食うという話である。</p></body></html>""")
        }
        return bo.toByteArray()
    }

    @Test fun epubChapters() {
        val p = BookImport.file(ctx, "neko.epub", epub(), "ja")
        assertEquals("吾輩は猫である", p.title)
        assertEquals(listOf("一", "二"), p.chapters.map { it.title })
        assertTrue(p.chapters[0].text.startsWith("一\n\n吾輩は猫である。"))
        assertFalse("furigana is dropped", p.chapters[0].text.contains("ねこ"))
    }

    @Test fun txtShiftJisAndChapters() {
        val text = "前書き\n\n" + "あ".repeat(300) + "\n\n第一章 はじまり\n\n本文その一。\n\n第二章 つづき\n\n本文その二。"
        val p = BookImport.file(ctx, "本.txt", text.toByteArray(charset("windows-31j")), "ja")
        assertEquals(listOf("前言", "第一章 はじまり", "第二章 つづき"), p.chapters.map { it.title })
        assertEquals("本文その二。", p.chapters[2].text)
    }

    @Test fun longTextIsCut() {
        val para = "Lorem ipsum dolor sit amet. ".repeat(40)
        val p = BookImport.file(ctx, "long.txt", List(60) { para }.joinToString("\n\n").toByteArray(), "en")
        assertTrue(p.chapters.size > 3)
        assertTrue(p.chapters.all { it.text.length <= BookImport.MAX + 2 })
        assertEquals("long（1）", p.chapters[0].title)
    }

    @Test fun webPageMainText() {
        val html = """<html><head><title>Site | News</title><meta property="og:title" content="El tren llega a tiempo"></head><body>
            <nav><a>Inicio</a><a>Deportes</a></nav><header>Periódico</header>
            <div class="layout"><aside><p>Anuncio: compre ahora</p></aside>
            <article><h1>El tren llega a tiempo</h1><p>Por primera vez en diez años, el tren de la mañana llegó a la estación a su hora.</p>
            <p>Los viajeros aplaudieron en el andén, y el conductor saludó desde la cabina.</p><div class="share">Compartir</div></article></div>
            <footer>© 2026</footer><script>var x = 1;</script></body></html>"""
        val p = BookImport.html(html, "https://example.com/a")
        assertEquals("El tren llega a tiempo", p.title)
        val t = p.chapters.single().text
        assertTrue(t, t.startsWith("El tren llega a tiempo\n\nPor primera vez"))
        assertFalse(t.contains("Anuncio")); assertFalse(t.contains("Compartir")); assertFalse(t.contains("Inicio"))
    }

    /** Real pages, only when asked: -Dweb.check=true */
    @Test fun webLive() {
        if (System.getProperty("web.check") != "true") return
        for ((u, l) in listOf("https://www3.nhk.or.jp/news/easy/" to "ja", "https://es.wikipedia.org/wiki/Tren" to "es", "https://en.wikipedia.org/wiki/Brick" to "en")) {
            val p = runCatching { BookImport.web(u, l) }
            println("== $u -> " + p.fold({ "${it.title} | ${it.chapters.size} sections | " + it.chapters.first().text.take(300).replace('\n', '/') }, { "ERR $it" }))
        }
    }
}
