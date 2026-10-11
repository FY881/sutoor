package app.sutoor.reader.convert

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Entities

/** Tolerant HTML → well-formed XHTML body fragment (jsoup, MIT). */
object HtmlToXhtml {
    fun convert(html: String): String {
        val doc = Jsoup.parseBodyFragment(html)
        doc.select("script,style,iframe,object,embed,form,input,button").remove()
        doc.select("img").forEach { if (!it.attr("src").startsWith("data:")) it.remove() }
        doc.outputSettings().syntax(Document.OutputSettings.Syntax.xml).escapeMode(Entities.EscapeMode.xhtml).prettyPrint(false).charset("UTF-8")
        return doc.body().html()
    }
}
