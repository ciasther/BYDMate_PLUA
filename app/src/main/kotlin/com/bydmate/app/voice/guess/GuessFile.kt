package com.bydmate.app.voice.guess

import com.bydmate.app.voice.VoiceLanguage
import java.nio.ByteBuffer
import java.util.zip.CRC32

/** The learned weights and the phrases they stand for (`voice/guess.bin`). Throws when damaged. */
internal class GuessFile(private val bytes: ByteArray) {
    /** One thing to guess: how to ask for it, plainly and with a number ("#"); empty when it is never offered. */
    private class Thing(val plain: Map<VoiceLanguage, String>, val counted: Map<VoiceLanguage, String>, val range: IntRange)

    private val body = ByteBuffer.wrap(bytes)

    init {
        require(body.int == MAGIC) { "not a guess file" }
        val crc = body.int
        require(CRC32().apply { update(bytes, body.position(), body.remaining()) }.value.toInt() == crc) { "damaged" }
    }

    /** Buckets a piece of a word can fall into. */
    val buckets = 1 shl body.int
    private val things = body.int
    private val rows = body.int

    /** What the guesses of a list have to add up to, and what each of them needs. */
    val together = body.float
    val least = body.float
    private val phrases = List(things) { thing() }
    private val numberWords = List(body.int) { string() to body.int }.toMap()
    private val bias = FloatArray(things) { body.float }
    private val rowOf = IntArray(buckets) { -1 }.also { of -> repeat(rows) { of[body.short.toInt() and 0xFFFF] = it } }
    private val steps = FloatArray(rows) { body.float }
    private val weights = body.position()

    init {
        require(body.remaining() == rows * things) { "damaged" }
    }

    /** How strongly the buckets of a sentence speak for each thing; [value]: the part of one bucket. */
    fun scores(found: Set<Int>, value: Float): FloatArray {
        val out = bias.copyOf()
        for (bucket in found) {
            val row = rowOf[bucket]
            if (row < 0) continue
            val step = steps[row] * value
            var at = weights + row * things
            for (i in out.indices) out[i] += step * bytes[at++]
        }
        return out
    }

    /** The phrase of thing [i] with a number of [numbers] it takes, else without; null when there is none. */
    fun phrase(i: Int, language: VoiceLanguage, numbers: List<Int>): String? {
        val counted = phrases[i].counted[language].orEmpty()
        val number = numbers.lastOrNull { it in phrases[i].range }
        if (counted.isNotEmpty() && number != null) return counted.replace("#", number.toString())
        return phrases[i].plain[language]?.takeIf(String::isNotEmpty)
    }

    /** The numbers said, in words or digits: "dwadzieścia dwa" is one. */
    fun numbers(words: List<String>): List<Int> {
        val out = ArrayList<Int>()
        var tens = 0
        for (word in words) {
            val said = numberWords[word]
            if (tens > 0 && said in 1..9) {
                out[out.lastIndex] = tens + (said ?: 0)
                tens = 0
                continue
            }
            tens = said?.takeIf { it in 20..90 && it % 10 == 0 } ?: 0
            (said ?: word.takeIf { it.length <= MAX_DIGITS && it.all { c -> c in '0'..'9' } }?.toInt())?.let(out::add)
        }
        return out
    }

    private fun thing(): Thing {
        val texts = List(4) { string() }
        return Thing(
            plain = mapOf(VoiceLanguage.PL to texts[0], VoiceLanguage.UK to texts[2]),
            counted = mapOf(VoiceLanguage.PL to texts[1], VoiceLanguage.UK to texts[3]),
            range = body.int..body.int,
        )
    }

    private fun string(): String {
        val length = body.short.toInt() and 0xFFFF
        val text = String(bytes, body.position(), length, Charsets.UTF_8)
        body.position(body.position() + length)
        return text
    }

    private companion object {
        const val MAGIC = 0x47534531
        const val MAX_DIGITS = 3
    }
}
