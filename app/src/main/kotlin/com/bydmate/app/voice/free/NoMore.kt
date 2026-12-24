package com.bydmate.app.voice.free

/** "nie włączaj już klimy", "не грій більше": what goes on should end, or never start again, so it is asked about. Pure. */
internal class NoMore(private val forms: VerbForms, private val read: (List<String>) -> Understanding) {

    /** The question for [words]; null when they are no such refusal. [said]: what they came to before. */
    fun of(said: Understanding, words: List<Word>, lexemes: List<Lexeme>): Understanding? {
        val raw = words.map { it.raw }
        val kind = kind(raw) ?: return null
        if (said != Understanding.None) return Exit.offered(said)
        val things = lexemes.filter { !it.any("act.") && (it.any("obj.") || it.any("mode.") || (it.any("at.") && "at.me" !in it)) }
        val named = things.any { it.any("obj.") || it.any("mode.") }
        val other = lexemes.any { it.number != null || it.any(OTHER) } || lexemes.count { it.any("act.") } > 1
        return if (other || (kind == Kind.START && !named)) null else Exit.offered(read(listOf(forms.off) + name(kind, named) + things.filter { kind != Kind.BLOW }.flatMap { raw.subList(it.from, it.to) }))
    }

    private enum class Kind(val verb: Regex) {
        START(Regex("^(włącza|uruchamia|odpala|zapala|puszcza|вмика|включа|запуска|пуска)")),
        HEAT(Regex("^((pod|o|na|do)?grz(ej|ać|ewa)|(піді|обі|на)?грі(й|ти|ва))")),
        COOL(Regex("^((s|o)?chł[oó]d|(s|o)chładza|охолодж|холод)")),
        BLOW(Regex("^((na)?dmucha|(na)?wiej|nawiewa|dmij|дму|дми|дуй|обдува)")),
        PLAY(Regex("^(graj|grać|грай|грати)")),
    }

    private class Names(val heat: String, val air: String, val blow: String, val music: String)

    /** The verb right behind "nie", when "już" or "więcej" stands somewhere. */
    private fun kind(raw: List<String>): Kind? {
        val verb = raw.drop(raw.indexOfFirst { it in NOT } + 1).firstOrNull { it !in MORE && it !in SMALL }
        return if (raw.none { it in NOT } || raw.none { it in MORE } || verb == null) null else Kind.entries.firstOrNull { it.verb.containsMatchIn(verb) }
    }

    /** What ends when the driver does not name it. */
    private fun name(kind: Kind, named: Boolean): List<String> = NAMES.getValue(forms.off).let { names ->
        when {
            kind == Kind.HEAT -> listOf(names.heat)
            kind == Kind.BLOW -> listOf(names.blow)
            named || kind == Kind.START -> emptyList()
            else -> listOf(if (kind == Kind.COOL) names.air else names.music)
        }
    }

    private companion object {
        val NOT = setOf("nie", "не")
        val MORE = setOf("już", "więcej", "dłużej", "більше", "вже", "уже")
        val SMALL = setOf("mi", "mnie", "nam", "nas", "tu", "мені", "мене", "нам", "нас", "тут")
        val OTHER = setOf("later", "is.cond", "is.third", "is.tell", "is.q", "is.except", "is.instead")
        val NAMES = mapOf(
            "wyłącz" to Names("ogrzewanie", "klimatyzację", "nawiew", "muzykę"),
            "вимкни" to Names("обігрів", "кондиціонер", "обдув", "музику"),
        )
    }
}
