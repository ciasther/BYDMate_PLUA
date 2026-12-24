package com.bydmate.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The Polish and Ukrainian resources must name exactly what the default `values/` names (every
 * `strings*.xml`, new files included), keep its format placeholders, and give plurals every
 * quantity the language uses. Reads the XML from disk, so a missing translation fails here and
 * not as a silent Russian fallback on the car screen.
 */
class LocaleResourceParityTest {

    private class Res(val file: String, val text: String?, val items: Map<String, String>, val translatable: Boolean)

    private val resDir = File("src/main/res").takeIf { it.isDirectory } ?: File("app/src/main/res")
    private val pluaFiles = listOf(
        "strings_plua_voice.xml", "strings_plua_setup.xml", "strings_plua_projection.xml", "strings_plua_alerts2.xml",
        "strings_plua_asr.xml", "strings_plua_card.xml", "strings_plua_start.xml", "strings_plua_talk.xml",
        "strings_plua_trunkgate.xml",
    )
    private val specPattern = Regex("""%(?:(\d+)\$)?[-#+0,(]*\d*(?:\.\d+)?([bBhHsScCdoxXeEfFgGaAtT])""")
    private val russianOnly = Regex("[ыэъёЫЭЪЁ]")
    private val quoted = Regex("«[^»]*»")

    private fun stringFiles(dir: String): List<File> {
        val files = File(resDir, dir).listFiles { f -> f.name.startsWith("strings") && f.name.endsWith(".xml") }
        return checkNotNull(files) { "no $dir in ${resDir.absolutePath}" }.sortedBy { it.name }
    }

    private fun children(el: Element): List<Element> =
        (0 until el.childNodes.length).mapNotNull { el.childNodes.item(it) as? Element }

    private fun itemsOf(el: Element): Map<String, String> {
        val items = linkedMapOf<String, String>()
        if (el.tagName == "string") return items
        for (item in children(el)) items[item.getAttribute("quantity").ifEmpty { items.size.toString() }] = item.textContent
        return items
    }

    /** Resources of one folder keyed by `tag:name`; a name defined twice fails. */
    private fun load(dir: String): Map<String, Res> {
        val out = linkedMapOf<String, Res>()
        for (file in stringFiles(dir)) {
            val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
            for (el in children(root)) {
                val key = "${el.tagName}:${el.getAttribute("name")}"
                assertFalse("$dir/${file.name} defines $key twice", key in out)
                val text = el.textContent.takeIf { el.tagName == "string" }
                out[key] = Res(file.name, text, itemsOf(el), el.getAttribute("translatable") != "false")
            }
        }
        return out
    }

    private val base: Map<String, Res> by lazy { load("values") }
    private val translatable: Map<String, Res> get() = base.filterValues { it.translatable }
    private val locales = listOf("values-uk", "values-pl")

    /** Format specs by argument position; unindexed specs count in order. */
    private fun specs(text: String): Map<Int, Char> {
        var next = 0
        return specPattern.findAll(text.replace("%%", "")).associate { m ->
            val index = m.groupValues[1].toIntOrNull() ?: ++next
            index to m.groupValues[2].single()
        }
    }

    @Test fun `the default folder holds the new setup, voice and projection files`() {
        val names = stringFiles("values").map { it.name }
        for (f in pluaFiles) {
            assertTrue("values/ lacks $f", f in names)
            assertTrue("values/$f is empty", base.values.any { it.file == f })
        }
    }

    @Test fun `uk and pl have exactly the strings files of the default folder`() {
        val expected = stringFiles("values").map { it.name }
        for (dir in locales) assertEquals(dir, expected, stringFiles(dir).map { it.name })
    }

    @Test fun `uk, pl and the default folder share one set of translatable names`() {
        val expected = translatable.keys
        for (dir in locales) {
            val names = load(dir).keys
            assertEquals("$dir lacks: ${(expected - names).sorted()}", emptySet<String>(), expected - names)
            assertEquals("$dir has names the default does not: ${(names - expected).sorted()}", emptySet<String>(), names - expected)
        }
    }

    @Test fun `every new file is translated, not just present`() {
        for (dir in locales) {
            val loaded = load(dir)
            for (f in pluaFiles) assertTrue("$dir/$f holds nothing", loaded.values.any { it.file == f })
        }
    }

    /** Problems of one translated resource against its default; empty when it keeps every placeholder. */
    private fun placeholderProblems(dir: String, key: String, ref: Res, tr: Res): List<String> {
        if (ref.text != null) {
            return if (specs(ref.text) == specs(tr.text.orEmpty())) emptyList() else listOf("$dir $key: '${ref.text}' vs '${tr.text}'")
        }
        val expected = specs(ref.items["other"] ?: ref.items.values.firstOrNull().orEmpty())
        return tr.items.filter { (quantity, text) ->
            // "one", "few" and "many" may spell the number out; any other form keeps every argument.
            val mayOmit = quantity in setOf("one", "few", "many") && specs(text).isEmpty()
            specs(text) != expected && !mayOmit
        }.map { (quantity, text) -> "$dir $key[$quantity]: '$text'" }
    }

    @Test fun `translations keep the placeholders of the default text`() {
        val bad = locales.flatMap { dir ->
            val loaded = load(dir)
            translatable.flatMap { (key, ref) -> loaded[key]?.let { placeholderProblems(dir, key, ref, it) }.orEmpty() }
        }
        assertTrue("placeholder mismatches:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun `plurals carry one, few, many and other in uk and pl`() {
        val expected = setOf("one", "few", "many", "other")
        for (dir in locales) {
            val plurals = load(dir).filterKeys { it.startsWith("plurals:") }
            assertTrue("$dir has no plurals to check", plurals.isNotEmpty())
            for ((key, res) in plurals) {
                assertEquals("$dir $key", expected, res.items.keys)
                res.items.forEach { (q, text) -> assertTrue("$dir $key[$q] is blank", text.isNotBlank()) }
            }
        }
    }

    @Test fun `no translation is blank`() {
        for (dir in locales) {
            val blank = load(dir).filterValues { it.text != null && it.text.isBlank() }.keys
            assertTrue("$dir blank: $blank", blank.isEmpty())
        }
    }

    @Test fun `Ukrainian text has no letters only Russian uses, quoted UI labels aside`() {
        val leaked = load("values-uk").filterValues { res ->
            val own = (res.text.orEmpty() + res.items.values.joinToString(" ")).replace(quoted, "")
            russianOnly.containsMatchIn(own)
        }.keys
        assertTrue("Russian text in values-uk: $leaked", leaked.isEmpty())
    }

    @Test fun `Ukrainian writes kilowatt hours as its own unit, not the Belarusian one`() {
        val folders = checkNotNull(resDir.listFiles { f -> f.name.startsWith("values-uk") }).map { it.name }
        assertTrue("$folders", "values-uk" in folders)
        for (folder in folders) {
            val wrong = load(folder).filterValues { "кВтг" in it.text.orEmpty() + it.items.values.joinToString(" ") }.keys
            assertTrue("$folder: $wrong", wrong.isEmpty())
        }
    }

    @Test fun `a long Ukrainian string is not the Russian one pasted over`() {
        val allowed = setOf("string:welcome_autostart_dilink_section_title", "string:welcome_autostart_dilink_instruction")
        val loaded = load("values-uk")
        val pasted = translatable.filter { (key, ref) ->
            val text = ref.text
            text != null && text.length > 25 && key !in allowed && loaded[key]?.text == text
        }.keys
        assertTrue("identical to Russian: $pasted", pasted.isEmpty())
    }
}
