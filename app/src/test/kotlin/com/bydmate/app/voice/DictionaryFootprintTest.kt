package com.bydmate.app.voice

import com.bydmate.app.voice.free.Lexicon
import com.bydmate.app.voice.speech.SpeechTable
import org.junit.Assert.assertTrue
import org.junit.Test

/** Heap held by the PL and UK dictionaries (with lazy fuzzy indexes built), lexicons and wordings: guards the test JVM heap. */
class DictionaryFootprintTest {

    private fun usedBytes(): Long {
        repeat(GC_ROUNDS) {
            System.gc()
            Thread.sleep(GC_PAUSE_MS)
        }
        val rt = Runtime.getRuntime()
        return rt.totalMemory() - rt.freeMemory()
    }

    private fun warmUp(dictionary: VoiceDictionary, pack: VoiceLangPack) {
        val words = pack.words(pack.selfTestPhrase + " x")
        dictionary.near(words, pack)
    }

    private fun mb(bytes: Long) = bytes / BYTES_PER_MB

    @Test fun `everything PL and UK keep in memory stays within the heap budget`() {
        val base = usedBytes()
        val pl = VoiceDictionary.load(VoiceLangPack.PL)
        warmUp(pl, VoiceLangPack.PL)
        val afterPl = usedBytes()
        val uk = VoiceDictionary.load(VoiceLangPack.UK)
        warmUp(uk, VoiceLangPack.UK)
        val afterUk = usedBytes()
        val words = listOf(VoiceLangPack.PL, VoiceLangPack.UK).map { Lexicon.load(it) to SpeechTable.load(it.language) }
        val afterWords = usedBytes()

        val plMb = mb(afterPl - base)
        val ukMb = mb(afterUk - afterPl)
        val line = "DICT_FOOTPRINT pl=$plMb uk=$ukMb lexicons_and_speech=${mb(afterWords - afterUk)} total=${mb(afterWords - base)} keys_pl=${pl.keyCount} keys_uk=${uk.keyCount}"
        println(line)
        assertTrue("$line budget=$BUDGET_MB MB", mb(afterWords - base) < BUDGET_MB)
        assertTrue(line, pl.keyCount > 0 && uk.keyCount > 0 && words.size == 2)
    }

    private companion object {
        const val GC_ROUNDS = 3
        const val GC_PAUSE_MS = 50L
        const val BYTES_PER_MB = 1024L * 1024L
        const val BUDGET_MB = 100L
    }
}
