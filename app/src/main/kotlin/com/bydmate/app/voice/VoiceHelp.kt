package com.bydmate.app.voice

/**
 * One group of phrases on the "what can I say" screen. [examples]: those of [phrases] that only show
 * the pattern - they need an earlier command or a name the user may not have, so they cannot be run.
 */
data class HelpCategory(val title: String, val phrases: List<String>, val examples: Set<String> = emptySet())

/** The example phrases of the PL/UK assistant, read from `voice/help_<code>.txt`: the one source of the help screen. */
object VoiceHelp {

    private val cache = java.util.concurrent.ConcurrentHashMap<VoiceLanguage, List<HelpCategory>>()

    /** The categories of [language], read once; empty for a language with no local commands or a missing resource. */
    fun categories(language: VoiceLanguage): List<HelpCategory> =
        if (!language.localOnly) emptyList() else cache.getOrPut(language) { load(language) }

    private fun load(language: VoiceLanguage): List<HelpCategory> {
        val stream = VoiceHelp::class.java.classLoader?.getResourceAsStream("voice/help_${language.code}.txt") ?: return emptyList()
        return parse(stream.bufferedReader(Charsets.UTF_8).use { it.readText() })
    }

    /** Lines starting with "#" open a category; every other non-blank line is a phrase of the open one, "~" marks an example only. */
    fun parse(text: String): List<HelpCategory> {
        val out = ArrayList<HelpCategory>()
        var title: String? = null
        var phrases = ArrayList<String>()
        var examples = HashSet<String>()
        fun close() {
            title?.takeIf { phrases.isNotEmpty() }?.let { out.add(HelpCategory(it, phrases, examples)) }
            phrases = ArrayList()
            examples = HashSet()
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#") -> { close(); title = line.removePrefix("#").trim() }
                title != null -> {
                    val phrase = line.removePrefix("~").trim()
                    phrases.add(phrase)
                    if (line.startsWith("~")) examples.add(phrase)
                }
            }
        }
        close()
        return out
    }
}
