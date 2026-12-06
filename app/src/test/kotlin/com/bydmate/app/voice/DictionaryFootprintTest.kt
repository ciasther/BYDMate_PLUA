package com.bydmate.app.voice

import org.junit.Assert.assertTrue
import org.junit.Test

/** Heap held by the PL and UK dictionaries (with lazy fuzzy indexes built): guards the test JVM heap. */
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
        dictionary.matchNear(words, pack.protectedWords)
        dictionary.suggest(words)
    }

    private fun mb(bytes: Long) = bytes / BYTES_PER_MB

    @Test fun `PL and UK dictionaries together stay within the heap budget`() {
        val base = usedBytes()
        val pl = VoiceDictionary.load(VoiceLangPack.PL)
        warmUp(pl, VoiceLangPack.PL)
        val afterPl = usedBytes()
        val uk = VoiceDictionary.load(VoiceLangPack.UK)
        warmUp(uk, VoiceLangPack.UK)
        val afterUk = usedBytes()

        val plMb = mb(afterPl - base)
        val ukMb = mb(afterUk - afterPl)
        val line = "DICT_FOOTPRINT pl=$plMb uk=$ukMb keys_pl=${pl.keyCount} keys_uk=${uk.keyCount}"
        println(line)
        assertTrue("$line total=${mb(afterUk - base)} MB budget=$BUDGET_MB MB", mb(afterUk - base) < BUDGET_MB)
        assertTrue(line, pl.keyCount > 0 && uk.keyCount > 0)
    }

    private companion object {
        const val GC_ROUNDS = 3
        const val GC_PAUSE_MS = 50L
        const val BYTES_PER_MB = 1024L * 1024L
        const val BUDGET_MB = 100L
    }
}
