package com.bydmate.app.voice

import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Words the PL/UA recognizer is helped to hear: the car vocabulary from `voice/hot_<code>.txt` and
 * the driver's own names (automations, places, apps). Empty for every other language.
 */
@Singleton
class AsrHotwords @Inject constructor() {
    private val cache = mutableMapOf<VoiceLanguage, String>()
    private var names: List<String> = emptyList()

    /** The words of [language] in the form sherpa-onnx takes them: separated by "/". */
    @Synchronized
    fun words(language: VoiceLanguage): String =
        if (!language.localOnly) "" else cache.getOrPut(language) { build(language) }

    /** The driver's own names, used in both languages; replaces the previous ones. */
    @Synchronized
    fun setNames(names: List<String>) {
        val clean = names.asSequence()
            .map { it.replace(APOSTROPHES, "'").replace(SEPARATORS, " ").trim().replace(SPACES, " ") }
            .filter(NAME::matches)
            .distinctBy { it.lowercase(Locale.ROOT) }
            .take(MAX_NAMES)
            .toList()
        if (clean == this.names) return
        this.names = clean
        cache.clear()
    }

    // The model writes a word with either case, and the match is exact: both forms are given.
    private fun build(language: VoiceLanguage): String {
        // The model may leave the apostrophe of a name out.
        val spoken = names.flatMap { listOf(it, it.replace("'", "")) }
        val lowercase = load(language) + spoken.map { it.lowercase(Locale.ROOT) }
        return (lowercase + lowercase.map { it.replaceFirstChar(Char::uppercaseChar) } + spoken)
            .distinct()
            .joinToString("/")
    }

    private fun load(language: VoiceLanguage): List<String> {
        val stream = AsrHotwords::class.java.classLoader?.getResourceAsStream("voice/hot_${language.code}.txt")
            ?: return emptyList()
        return stream.bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.toList()
        }
    }

    private companion object {
        const val MAX_NAMES = 60

        /** The model knows only the plain "'". */
        val APOSTROPHES = Regex("[’ʼ]")

        /** Everything but letters, digits and an apostrophe inside a word; "/", ":", "#" and "@" mean something to sherpa-onnx. */
        val SEPARATORS = Regex("[^\\p{L}0-9']|(?<!\\p{L})'|'(?!\\p{L})")
        val SPACES = Regex(" +")

        /** A name with a letter the model does not know would be written, with all the others, to the system log. */
        val NAME = Regex("[a-ząćęłńóśźżа-яіїєґ0-9' ]{2,40}", RegexOption.IGNORE_CASE)
    }
}
