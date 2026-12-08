package com.bydmate.app.voice

import com.bydmate.app.data.repository.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceAliasStoreTest {

    private val pl = VoiceLanguage.PL
    private val uk = VoiceLanguage.UK
    private val target = "zamknij wszystkie okna"

    private class Env {
        val data = HashMap<String, String>()
        val flow = MutableStateFlow<String?>(null)
        val settings = mockk<SettingsRepository> {
            coEvery { getString(any(), any()) } answers { data[firstArg()] ?: secondArg() }
            coEvery { setString(any(), any()) } answers { data[firstArg()] = secondArg(); flow.value = secondArg() }
            every { observeString(any()) } returns flow
        }
        var automationHit = false
        val automations = mockk<VoiceAutomationResolver>().also { resolver ->
            coEvery { resolver.match(any()) } answers {
                if (automationHit) mockk<VoiceAutomationMatch>(relaxed = true) else null
            }
        }
        val store = VoiceAliasStore(settings, automations)
    }

    private fun env(block: suspend Env.() -> Unit) = runBlocking { Env().block() }

    @Test fun `a plain alias is saved, trimmed, and listed`() = env {
        assertNull(store.add("  abrakadabra ", " $target ", pl))
        assertEquals(listOf(VoiceAliasStore.Alias("abrakadabra", target, pl)), store.list())
        assertNull(store.validate("inne słowo", target, pl))
    }

    @Test fun `unsupported languages are refused`() = env {
        for (l in listOf(VoiceLanguage.RU, VoiceLanguage.DE)) {
            assertEquals(AliasError.LANGUAGE_UNSUPPORTED, store.add("abrakadabra", target, l))
        }
        assertTrue(store.list().isEmpty())
    }

    @Test fun `empty heard is refused`() = env {
        assertEquals(AliasError.HEARD_EMPTY, store.add("", target, pl))
        assertEquals(AliasError.HEARD_EMPTY, store.add("  ,. ", target, pl))
    }

    @Test fun `twenty words pass and twenty one are too long`() = env {
        val twenty = (1..20).joinToString(" ") { "xyz$it" }
        assertNull(store.validate(twenty, target, pl))
        assertEquals(AliasError.HEARD_TOO_LONG, store.validate("$twenty xyz21", target, pl))
    }

    @Test fun `a heard phrase that is already a command is refused`() = env {
        assertEquals(AliasError.HEARD_IS_COMMAND, store.add("zamknij wszystkie okna", "otwórz wszystkie okna", pl))
        assertEquals(AliasError.HEARD_IS_COMMAND, store.add("ustaw temperaturę", target, pl))
    }

    @Test fun `a heard phrase that triggers an automation is refused`() = env {
        automationHit = true
        assertEquals(AliasError.HEARD_IS_AUTOMATION, store.add("abrakadabra", target, pl))
        assertTrue(store.list().isEmpty())
    }

    @Test fun `negated, yes-no and repeat phrases are refused as heard`() = env {
        assertEquals(AliasError.HEARD_NEGATED, store.add("nie rób nic", target, pl))
        assertEquals(AliasError.HEARD_NEGATED, store.add("не роби нічого", target, uk))
        assertEquals(AliasError.HEARD_IS_ANSWER, store.add("tak", target, pl))
        assertEquals(AliasError.HEARD_IS_ANSWER, store.add("так", "закрий всі вікна", uk))
        assertEquals(AliasError.HEARD_IS_ANSWER, store.add("jeszcze raz", target, pl))
        assertTrue(store.list().isEmpty())
    }

    @Test fun `target can be any recognised command and an unknown target is refused`() = env {
        assertNull(store.add("abrakadabra", "zamknij wszystkie okna", pl))
        assertNull(store.add("bumbum", "otwórz bagażnik", pl))
        assertEquals(AliasError.TARGET_UNKNOWN, store.add("trzecie słowo", "blablabla xyz", pl))
        assertEquals(AliasError.TARGET_UNKNOWN, store.add("czwarte słowo", "", pl))
    }

    @Test fun `heard error is reported before target error`() = env {
        assertEquals(AliasError.HEARD_EMPTY, store.add("", "blablabla xyz", pl))
    }

    @Test fun `the same heard phrase twice is a duplicate, in one language only, ignoring case`() = env {
        assertNull(store.add("abrakadabra", target, pl))
        assertEquals(AliasError.DUPLICATE, store.add("Abrakadabra", "otwórz bagażnik", pl))
        assertEquals(AliasError.DUPLICATE, store.validate("abrakadabra", target, pl))
        assertEquals(1, store.list().size)
    }

    @Test fun `the hundred and first alias is refused but the hundredth is accepted`() = env {
        fun seed(n: Int) {
            data[VoiceAliasStore.KEY] = JSONArray().apply {
                for (i in 1..n) put(org.json.JSONObject().put("heard", "slowo$i").put("target", target).put("lang", "pl"))
            }.toString()
        }
        seed(99)
        assertNull(store.add("nowe jedno", target, pl))
        assertEquals(100, store.list().size)
        assertEquals(AliasError.LIMIT, store.add("nowe drugie", target, pl))
        assertEquals(100, store.list().size)
    }

    @Test fun `remove deletes exactly that alias and survives a second remove`() = env {
        store.add("aaa", target, pl); store.add("bbb", target, pl)
        val a = store.list().first { it.heard == "aaa" }
        store.remove(a)
        store.remove(a)
        assertEquals(listOf("bbb"), store.list().map { it.heard })
    }

    @Test fun `a corrupt or partial stored value reads as no aliases or only the good ones`() = env {
        data[VoiceAliasStore.KEY] = "{not json"
        assertTrue(store.list().isEmpty())
        data[VoiceAliasStore.KEY] = """[{"heard":"ok","target":"$target","lang":"pl"},{"heard":"","target":"x","lang":"pl"},
            {"heard":"a","target":"b","lang":"ru"},{"heard":"a","target":"","lang":"pl"},"str",null]"""
        assertEquals(listOf("ok"), store.list().map { it.heard })
        assertNull(store.add("nowe", target, pl))
        assertEquals(listOf("ok", "nowe"), store.list().map { it.heard })
    }

    @Test fun `observe follows saved changes`() = env {
        store.add("abrakadabra", target, pl)
        assertEquals(listOf("abrakadabra"), store.observe().first().map { it.heard })
    }

    @Test fun `substitute replaces only a whole utterance, in the same language`() = env {
        store.add("abrakadabra", target, pl)
        assertEquals(target, store.substitute("Abrakadabra!", pl))
        assertNull(store.substitute("abrakadabra bagażnik", pl))
        assertNull(store.substitute("abrakadabra", uk))
        assertNull(store.substitute("", pl))
        assertNull(store.substitute("inne", pl))
    }

    @Test fun `substitute never overrides a phrase that is a command today`() = env {
        data[VoiceAliasStore.KEY] = """[{"heard":"otwórz bagażnik","target":"$target","lang":"pl"}]"""
        assertNull(store.substitute("otwórz bagażnik", pl))
    }

    @Test fun `substitute skips an alias whose target no longer parses`() = env {
        data[VoiceAliasStore.KEY] = """[{"heard":"abrakadabra","target":"blablabla xyz","lang":"pl"}]"""
        assertNull(store.substitute("abrakadabra", pl))
    }

    @Test fun `substitute works for Ukrainian`() = env {
        store.add("абракадабра", "закрий всі вікна", uk)
        assertEquals("закрий всі вікна", store.substitute("Абракадабра", uk))
    }

    private fun entry(heard: String, lang: String = "pl", tgt: String = target) =
        org.json.JSONObject().put("heard", heard).put("target", tgt).put("lang", lang)

    @Test fun `substitute skips a foreign alias whose heard phrase is negated or a yes-no answer`() = env {
        data[VoiceAliasStore.KEY] = JSONArray()
            .put(entry("nie wyłączaj ekranu", tgt = "wyłącz ekran"))
            .put(entry("tak"))
            .put(entry("jeszcze raz"))
            .put(entry("abrakadabra"))
            .toString()
        assertNull(store.substitute("nie wyłączaj ekranu", pl))
        assertNull(store.substitute("tak", pl))
        assertNull(store.substitute("jeszcze raz", pl))
        assertEquals(target, store.substitute("abrakadabra", pl))
    }

    @Test fun `substitute skips a foreign alias whose heard phrase is too long`() = env {
        val long = (1..21).joinToString(" ") { "xyz$it" }
        data[VoiceAliasStore.KEY] = JSONArray().put(entry(long)).toString()
        assertNull(store.substitute(long, pl))
    }

    @Test fun `loading keeps at most the alias limit`() = env {
        data[VoiceAliasStore.KEY] = JSONArray().apply {
            for (i in 1..VoiceAliasStore.MAX_ALIASES + 50) put(entry("slowo$i"))
        }.toString()
        val loaded = store.list()
        assertEquals(VoiceAliasStore.MAX_ALIASES, loaded.size)
        assertEquals("slowo1", loaded.first().heard)
    }

    @Test fun `loading drops entries with an unknown language, an over-long phrase or a bad shape`() = env {
        val twentyOne = (1..VoiceAliasStore.MAX_HEARD_WORDS + 1).joinToString(" ") { "xyz$it" }
        val twenty = (1..VoiceAliasStore.MAX_HEARD_WORDS).joinToString(" ") { "xyz$it" }
        data[VoiceAliasStore.KEY] = JSONArray()
            .put(entry("dobry"))
            .put(entry("obcy", lang = "xx"))
            .put(entry("rosyjski", lang = "ru"))
            .put(entry(twentyOne))
            .put(entry(twenty))
            .put(org.json.JSONObject().put("heard", "bez jezyka").put("target", target))
            .put(42)
            .toString()
        assertEquals(listOf("dobry", twenty), store.list().map { it.heard })
    }

    @Test fun `a non-array or truncated JSON never throws`() = env {
        for (bad in listOf("{}", "42", "[{\"heard\":", "null", "[[[")) {
            data[VoiceAliasStore.KEY] = bad
            assertTrue(bad, store.list().isEmpty())
            assertNull(bad, store.substitute("abrakadabra", pl))
        }
    }
}
