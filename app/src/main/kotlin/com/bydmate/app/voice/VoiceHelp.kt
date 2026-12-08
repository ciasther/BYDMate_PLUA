package com.bydmate.app.voice

/** One group of example phrases on the "what can I say" screen. */
data class HelpCategory(val title: String, val phrases: List<String>)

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

    /** Lines starting with "#" open a category; every other non-blank line is a phrase of the open one. */
    fun parse(text: String): List<HelpCategory> {
        val out = ArrayList<HelpCategory>()
        var title: String? = null
        var phrases = ArrayList<String>()
        fun close() {
            title?.takeIf { phrases.isNotEmpty() }?.let { out.add(HelpCategory(it, phrases)) }
            phrases = ArrayList()
        }
        for (raw in text.lines()) {
            val line = raw.trim()
            when {
                line.isEmpty() -> Unit
                line.startsWith("#") -> { close(); title = line.removePrefix("#").trim() }
                title != null -> phrases.add(line)
            }
        }
        close()
        return out
    }
}
