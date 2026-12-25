package com.bydmate.app.voice.guess

import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AppActions
import com.bydmate.app.voice.LocalVoiceRig
import com.bydmate.app.voice.NEVER_SUGGESTED_COMMANDS
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.TestUnderstanding
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.awaitTrue
import com.bydmate.app.voice.free.Understanding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** The weights that ship with the app. */
class ShippedGuesserTest {

    private val cold = "kierownica zimna jak lód"
    private val bytes by lazy { resource("guess.bin").use { it.readBytes() } }

    private fun resource(name: String): InputStream = requireNotNull(javaClass.classLoader?.getResourceAsStream("voice/$name")) { name }

    /** Every phrase of the file: plain, and with the least and the greatest number it takes. */
    private fun phrases(language: VoiceLanguage): List<String> {
        val file = GuessFile(bytes)
        return file.scores(emptySet(), 1f).indices.flatMap { i ->
            val plain = file.phrase(i, language, emptyList())
            val counted = (0..MOST_SAID).mapNotNull { n -> file.phrase(i, language, listOf(n)).takeIf { it != plain } }
            listOfNotNull(plain, counted.firstOrNull(), counted.lastOrNull())
        }.distinct()
    }

    private fun isRisky(result: ParseResult?): Boolean =
        result == ParseResult.AppAction(requireNotNull(AppActions.voice("sentry_off"))) || TestUnderstanding.commands(result).any {
            it in NEVER_SUGGESTED_COMMANDS || it == "尾翼自动模式" ||
                ActionDispatcher.speedOnlyBlockReason(it, speed = 0) == ActionDispatcher.BlockReason.Forbidden
        }

    @Test fun `the app guesses the same as the program that learned the weights`() {
        val file = GuessFile(bytes)
        val guesser = LearnedGuesser(file)
        val rows = resource("guess_check.tsv").bufferedReader().readLines().filterNot { it.startsWith("#") || it.isEmpty() }
        assertTrue("${rows.size}", rows.isNotEmpty())
        for (row in rows) {
            val cells = row.split('\t')
            val (text, numbers, buckets) = cells.drop(1)
            val language = if (cells[0] == "pl") VoiceLanguage.PL else VoiceLanguage.UK
            assertEquals(row, buckets.toInt(), GuessLetters.buckets(text, file.buckets).size)
            assertEquals(row, numbers.split(',').filter(String::isNotEmpty).map(String::toInt), file.numbers(GuessLetters.ownWords(text)))
            val expected = cells.drop(4).filter(String::isNotEmpty).chunked(2)
            val guesses = guesser.guess(text, language)
            assertEquals(row, expected.map { it[0] }, guesses.map { it.phrase })
            expected.zip(guesses).forEach { (pair, guess) -> assertEquals(row, pair[1].toFloat(), guess.share, 0.002f) }
        }
    }

    @Test fun `the rules can make an offer of every phrase of the file`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val all = phrases(language)
            assertTrue("$language ${all.size}", all.isNotEmpty())
            val unclear = all.map { it to TestUnderstanding.of(it, language) }
                .filter { (_, meaning) -> meaning !is Understanding.Run && meaning !is Understanding.Confirm }
            assertEquals("$language", emptyList<Any>(), unclear)
        }
    }

    /**
     * The file has no phrases for what is never offered. Such things are still learned and keep their share,
     * so nothing else looks certain in their place. Should a phrase slip in, it must not be offered.
     */
    @Test fun `whatever the file holds, only what may be offered is offered`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            val offered = phrases(language).flatMap { phrase ->
                OfferMaker { FakeGuesser(listOf(Guess(phrase, 1f))) }.offers("abrakadabra", language)
            }
            assertTrue(offered.isNotEmpty())
            assertEquals("$language", emptyList<String>(), offered.filter { isRisky(it.result) }.map { it.phrase })
        }
    }

    @Test fun `a missing, damaged or unreadable file guesses nothing`() {
        val damaged = bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
        val unreadable = object : InputStream() {
            override fun read(): Int = throw IOException("gone")
        }
        val broken = mapOf(
            "missing" to null, "empty" to ByteArray(0).inputStream(), "short" to byteArrayOf(1, 2, 3).inputStream(),
            "cut" to bytes.copyOf(bytes.size / 2).inputStream(), "damaged" to damaged.inputStream(), "unreadable" to unreadable,
        )
        for ((name, file) in broken) {
            val guesser = ShippedGuesser { file }
            guesser.prepare()
            assertTrue(name, guesser.guess(cold, VoiceLanguage.PL).isEmpty())
        }
        assertNotNull("the whole file does guess", ShippedGuesser().guess(cold, VoiceLanguage.PL).firstOrNull())
        assertNull(ShippedGuesser().guess("", VoiceLanguage.PL).firstOrNull())
    }

    @Test fun `without the file the conversation is the one without guessing`() {
        for (w in Wording.entries) {
            val talks = listOf(NoGuesses, ShippedGuesser { null }, ShippedGuesser { byteArrayOf(1).inputStream() }).map { guesser ->
                val r = LocalVoiceRig(w.language)
                r.controller.phraseGuesser = guesser
                r.start()
                r.say(w.unknown)
                assertNull(r.controller.question.value)
                r.say(w.wheel)
                assertEquals(listOf("方向盘加热"), r.dispatched)
                assertTrue(r.controller.sessionActive())
                r.stop()
                r.spoken.toList()
            }
            assertEquals("$w", talks[0], talks[1])
            assertEquals("$w", talks[0], talks[2])
        }
    }

    @Test fun `the file is read once, also when two ask at the same time`() {
        val opened = AtomicInteger()
        val reading = CountDownLatch(1)
        val guesser = ShippedGuesser {
            opened.incrementAndGet()
            reading.await()
            bytes.inputStream()
        }
        val found = arrayOfNulls<List<Guess>>(2)
        val both = found.indices.map { i -> thread { found[i] = guesser.guess(cold, VoiceLanguage.PL) } }
        awaitTrue { opened.get() > 0 && both.all { it.state == Thread.State.BLOCKED || it.state == Thread.State.WAITING } }
        reading.countDown()
        both.forEach { it.join(JOIN_MS) }
        guesser.prepare()
        assertEquals(1, opened.get())
        assertTrue("${found[0]}", !found[0].isNullOrEmpty())
        assertEquals(found[0], found[1])
    }

    @Test fun `the file is read as a Polish or Ukrainian conversation opens, never in another language`() {
        for (language in VoiceLanguage.entries) {
            val prepared = AtomicInteger()
            val r = LocalVoiceRig(language)
            r.controller.phraseGuesser = object : PhraseGuesser {
                override fun prepare() { prepared.incrementAndGet() }
                override fun guess(text: String, language: VoiceLanguage): List<Guess> = emptyList()
            }
            assertEquals("not before", 0, prepared.get())
            r.start()
            if (language.localOnly) awaitTrue { prepared.get() == 1 } else r.say("abrakadabra")
            r.stop()
            assertEquals("$language", if (language.localOnly) 1 else 0, prepared.get())
        }
    }

    @Test fun `yes, no and thanks to nothing bring no list of things to do`() {
        val offered = mutableListOf<String>()
        for ((language, words) in listOf(
            VoiceLanguage.PL to listOf("tak", "nie", "no dobra", "dziękuję", "no tak", "okej", "mhm"),
            VoiceLanguage.UK to listOf("так", "ні", "ну добре", "дякую", "ага", "угу"),
        )) for (word in words) {
            val r = LocalVoiceRig(language)
            r.controller.phraseGuesser = ShippedGuesser()
            r.start()
            r.say(word)
            r.controller.question.value?.let { offered += "$word -> ${it.options}" }
            assertTrue(r.actions.isEmpty())
            r.stop()
        }
        assertEquals(emptyList<String>(), offered)
    }

    private companion object {
        const val MOST_SAID = 999
        const val JOIN_MS = 10_000L
    }
}
