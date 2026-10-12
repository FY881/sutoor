package app.sutoor.reader.i18n

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Guards every generated translation (tools/i18n/i18n.py) in CI: a translated string must carry exactly the
 * placeholders of the default (Arabic) string, contain no stray '%', define no key the default lacks, and give every
 * plural the CLDR quantities its language needs. Runs over every values-* / strings*.xml so other tracks'
 * strings_<x>.xml files are covered after the integrator reruns the generator.
 */
class I18nResourcesTest {
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private val ph = Regex("%(\\d+\\$)?[-#+ 0,(]*\\d*(\\.\\d+)?[sdfxXc]|%%|%n")

    private data class Res(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>)

    private fun parse(dir: File): Res {
        val s = linkedMapOf<String, String>(); val p = linkedMapOf<String, Map<String, String>>()
        dir.listFiles { f -> f.name.matches(Regex("strings(_[a-z0-9]+)?\\.xml")) }?.forEach { f ->
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f)
            val nodes = doc.documentElement.childNodes
            for (i in 0 until nodes.length) {
                val e = nodes.item(i) as? Element ?: continue
                if (e.getAttribute("translatable") == "false") continue
                when (e.tagName) {
                    "string" -> s[e.getAttribute("name")] = e.textContent
                    "plurals" -> {
                        val items = e.getElementsByTagName("item")
                        p[e.getAttribute("name")] = (0 until items.length).associate { j -> (items.item(j) as Element).let { it.getAttribute("quantity") to it.textContent } }
                    }
                }
            }
        }
        return Res(s, p)
    }

    private fun phs(t: String) = ph.findAll(t).map { it.value }.filter { it != "%%" && it != "%n" }.sorted().toList()
    private fun stray(t: String) = t.replace(ph, "").contains('%')

    @Test fun placeholdersAndKeysMatchDefault() {
        val def = parse(File(res, "values"))
        val errors = mutableListOf<String>()
        val dirs = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }!!.filter { File(it, "strings.xml").exists() }
        assertTrue("expected ≥16 translated locales, got ${dirs.size}", dirs.size >= 16)
        for (d in dirs) {
            val r = parse(d)
            val lang = d.name.removePrefix("values-").removePrefix("b+").substringBefore('-')
            for ((k, v) in r.strings) {
                val base = def.strings[k]
                if (base == null) { errors += "${d.name}:$k not in default"; continue }
                if (phs(v) != phs(base)) errors += "${d.name}:$k ${phs(v)} != ${phs(base)}"
                if (stray(v)) errors += "${d.name}:$k stray %"
            }
            for ((k, v) in r.plurals) {
                val base = def.plurals[k]
                if (base == null) { errors += "${d.name}:$k plural not in default"; continue }
                val need = PluralRules.categories(lang)
                if (!v.keys.containsAll(need)) errors += "${d.name}:$k lacks ${need - v.keys}"
                if (phs(v["other"].orEmpty()) != phs(base["other"].orEmpty())) errors += "${d.name}:$k[other] placeholders"
                v.forEach { (q, t) -> if (stray(t)) errors += "${d.name}:$k[$q] stray %" }
            }
        }
        assertTrue(errors.joinToString("\n"), errors.isEmpty())
    }

    @Test fun everyLocaleTranslatesEveryDefaultKey() {
        val def = parse(File(res, "values"))
        val dirs = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") }!!.filter { File(it, "strings.xml").exists() }
        val errors = dirs.flatMap { d -> val r = parse(d); (def.strings.keys - r.strings.keys).map { "${d.name} missing $it" } + (def.plurals.keys - r.plurals.keys).map { "${d.name} missing plural $it" } }
        assertTrue(errors.take(20).joinToString("\n"), errors.isEmpty())
    }

    @Test fun localesConfigListsSeventeenLanguages() {
        val xml = File(res, "xml/locales_config.xml").readText()
        val tags = Regex("android:name=\"([^\"]+)\"").findAll(xml).map { it.groupValues[1] }.toList()
        assertTrue(tags.toString(), tags.size == 17 && tags.containsAll(UiLanguages.all.map { it.tag }))
    }
}
