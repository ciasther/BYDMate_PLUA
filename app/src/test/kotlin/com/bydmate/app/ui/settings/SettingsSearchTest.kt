package com.bydmate.app.ui.settings

import com.bydmate.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    private fun entry(
        section: SettingsSection = SettingsSection.APP,
        page: AssistantPage? = null,
        res: Int = 1,
    ) = SettingsSearchEntry(res, section, page)

    private fun titles(r: List<Pair<String, SettingsSearchEntry>>) = r.map { it.first }

    @Test
    fun `diacritics and case are ignored in both directions`() {
        val entries = listOf("Głośność" to entry(), "ЯЗЫК" to entry(res = 2))
        assertEquals(listOf("Głośność"), titles(search("glosnosc", entries)))
        assertEquals(listOf("Głośność"), titles(search("GŁOŚ", entries)))
        assertEquals(listOf("ЯЗЫК"), titles(search("язык", entries)))
    }

    @Test
    fun `query shorter than minimum returns nothing`() {
        val entries = listOf("Alpha" to entry())
        assertTrue(search("", entries).isEmpty())
        assertTrue(search("a", entries).isEmpty())
        assertTrue(search("  a  ", entries).isEmpty())
        assertTrue(search("   ", entries).isEmpty())
    }

    @Test
    fun `query of exactly minimum length matches`() {
        assertEquals(SEARCH_MIN_CHARS, 2)
        assertEquals(1, search("al", listOf("Alpha" to entry())).size)
    }

    @Test
    fun `no match and empty index return empty without error`() {
        assertTrue(search("zzz", listOf("Alpha" to entry())).isEmpty())
        assertTrue(search("alpha", emptyList()).isEmpty())
    }

    @Test
    fun `same title in same section and page is merged`() {
        val entries = listOf("Volume" to entry(res = 1), "volume" to entry(res = 2))
        assertEquals(1, search("volu", entries).size)
    }

    @Test
    fun `same title in different section or page is kept`() {
        val entries = listOf(
            "Volume" to entry(SettingsSection.APP),
            "Volume" to entry(SettingsSection.DISPLAY),
            "Volume" to entry(SettingsSection.VOICE, AssistantPage.MAIN),
            "Volume" to entry(SettingsSection.VOICE, AssistantPage.MORE),
        )
        assertEquals(4, search("volume", entries).size)
    }

    @Test
    fun `query is matched as substring not prefix and keeps original order`() {
        val entries = listOf("Second volume" to entry(), "Volume first" to entry(res = 2))
        assertEquals(listOf("Second volume", "Volume first"), titles(search("volume", entries)))
    }

    @Test
    fun `every index entry follows the page and section rule`() {
        assertTrue(SETTINGS_SEARCH_INDEX.isNotEmpty())
        SETTINGS_SEARCH_INDEX.forEach {
            if (it.section == SettingsSection.VOICE) assertNotNull(it.page)
            else assertNull("page set outside VOICE: ${it.titleRes}", it.page)
        }
    }

    @Test
    fun `index has no duplicate title section page triples`() {
        val keys = SETTINGS_SEARCH_INDEX.map { Triple(it.titleRes, it.section, it.page) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `index has a non empty title resource for every entry`() {
        assertTrue(SETTINGS_SEARCH_INDEX.all { it.titleRes != 0 })
    }

    @Test
    fun `plain Latin letters find Polish titles`() {
        val entries = listOf("Ładowanie" to entry(), "Żółty" to entry(res = 2), "Inne" to entry(res = 3))
        assertEquals(listOf("Ładowanie"), titles(search("ladowanie", entries)))
        assertEquals(listOf("Żółty"), titles(search("zolty", entries)))
        assertEquals(listOf("Żółty"), titles(search("ŻÓŁ", entries)))
    }

    @Test
    fun `Cyrillic look-alike letters are not merged`() {
        val entries = listOf("Йод" to entry(), "Їжак" to entry(res = 2), "Ёлка" to entry(res = 3))
        assertTrue(search("иод", entries).isEmpty())
        assertTrue(search("іжак", entries).isEmpty())
        assertTrue(search("елка", entries).isEmpty())
        assertEquals(listOf("Йод"), titles(search("йод", entries)))
        assertEquals(listOf("Їжак"), titles(search("їж", entries)))
    }

    @Test
    fun `punctuation-only query matches nothing`() {
        assertTrue(search("?!?!", listOf("Alpha" to entry())).isEmpty())
    }

    @Test
    fun `the voice help entry is searchable on the assistant main page`() {
        val e = SETTINGS_SEARCH_INDEX.filter { it.titleRes == R.string.voice_help_entry_title }
        assertEquals(1, e.size)
        assertEquals(SettingsSection.VOICE, e.single().section)
        assertEquals(AssistantPage.MAIN, e.single().page)
    }

    @Test
    fun `the Wi-Fi keep-alive card is searchable once, in the service section`() {
        val e = SETTINGS_SEARCH_INDEX.filter { it.titleRes == R.string.settings_off_wifi_title }
        assertEquals(1, e.size)
        assertEquals(SettingsSection.SERVICE, e.single().section)
        assertNull(e.single().page)
    }

    @Test
    fun `the USB keep-alive switch is searchable once, in the service section`() {
        val e = SETTINGS_SEARCH_INDEX.filter { it.titleRes == R.string.settings_off_usb_title }
        assertEquals(1, e.size)
        assertEquals(SettingsSection.SERVICE, e.single().section)
        assertNull(e.single().page)
    }

    @Test
    fun `the local assistant offers its help and hides every cloud row`() {
        val local = visibleSearchIndex(localOnly = true)
        assertTrue(local.any { it.titleRes == R.string.voice_help_entry_title })
        assertTrue(local.none { it.page == AssistantPage.CONNECTION })
        val cloudRows = setOf(
            R.string.settings_assistant_persona_header, R.string.settings_agent_persona_label,
            R.string.settings_agent_memory_title, R.string.settings_minimax_provider_label,
            R.string.settings_agent_debug_row_title,
        )
        assertTrue(local.none { it.titleRes in cloudRows })
        val hidden = SETTINGS_SEARCH_INDEX - local.toSet()
        assertTrue("only assistant rows are hidden", hidden.all { it.section == SettingsSection.VOICE })
    }

    @Test
    fun `other languages keep every row but the help of the local assistant`() {
        assertEquals(
            SETTINGS_SEARCH_INDEX.filter { it.titleRes != R.string.voice_help_entry_title },
            visibleSearchIndex(localOnly = false),
        )
    }
}
