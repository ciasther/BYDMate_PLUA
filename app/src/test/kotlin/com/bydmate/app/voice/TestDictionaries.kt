package com.bydmate.app.voice

/** The one PL and one UK dictionary of the test JVM, shared with the parser; tests must not build their own full copies. */
internal object TestDictionaries {
    val pl: VoiceDictionary by lazy { requireNotNull(NluParser.dictionary(VoiceLangPack.PL)) }
    val uk: VoiceDictionary by lazy { requireNotNull(NluParser.dictionary(VoiceLangPack.UK)) }

    fun of(pack: VoiceLangPack): VoiceDictionary = when (pack) {
        VoiceLangPack.PL -> pl
        VoiceLangPack.UK -> uk
        else -> error("no shared test dictionary for $pack")
    }
}

/** Up to [n] items spread evenly over the sequence, deterministic; never materializes the whole sequence. */
internal fun <T> Sequence<T>.evenly(n: Int): List<T> {
    val size = count()
    if (size <= n) return toList()
    val wanted = List(n) { it * size / n }.toSet()
    return withIndex().filter { it.index in wanted }.map { it.value }.toList()
}
