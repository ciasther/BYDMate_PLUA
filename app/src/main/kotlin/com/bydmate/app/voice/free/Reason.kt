package com.bydmate.app.voice.free

/**
 * Takes the reason out of a sentence: "otwórz okna, bo duszno, oprócz tylnych" is "otwórz okna oprócz tylnych". The
 * reason goes on to the end and changes nothing, unless a change, an order or a condition ends it. Pure.
 */
internal class Reason(private val lexicon: Lexicon, private val reader: WordReader) {

    /** [tokens] without the reason, or null when there is none or it says of what the wish is; [paused]: the words behind a comma. */
    fun out(tokens: List<String>, paused: Set<String>): List<String>? {
        val words = reader.words(tokens)
        val s = NamedWords(words, reader.read(words), lexicon.named, lexicon.pack)
        val at = tokens.indices.firstOrNull { it > 0 && (because(s, it) || felt(s, it)) } ?: return null
        if ((0 until at).none { s.commands(it, lexicon.pack) }) return null
        val told = Told(s, at, paused)
        val rest = (at + 2..tokens.lastIndex).firstOrNull { told.ends(it) || Condition.at(tokens, it) }
            ?: return if (because(s, at) && told.idle()) tokens.take(at) else null
        val from = (rest downTo at + 2).firstOrNull { tokens[it] in paused || (tokens[it - 1] !in JOINS && !s.lexeme(it - 1).any("at.")) } ?: (at + 2)
        return tokens.take(at) + tokens.drop(from)
    }

    private fun because(s: NamedWords, i: Int): Boolean = s.words[i].raw in WHY || s.has(i, "because")

    private fun felt(s: NamedWords, i: Int): Boolean = s.has(i, "grievance") && s.words.getOrNull(i + 1)?.raw in ME

    /** The reason that begins at the word [at] of [s]. */
    private inner class Told(private val s: NamedWords, private val at: Int, private val paused: Set<String>) {
        private val last = s.words.lastIndex
        private val hurt = (at..last).firstOrNull { s.has(it, "grievance") }?.let { s.lexeme(it).to }

        /** The word [i] is no reason any more: it changes what is wanted, or orders. */
        fun ends(i: Int): Boolean {
            val l = s.lexeme(i)
            if (l.from != i) return false
            val said = s.words[i].raw
            return l.any(TAKEN) || changes(i, l) || (said in ONLY && (apart(i) || sized(i + 1))) || (sized(i) && added(i)) || (said in NOT && denies(i)) || orders(i, said)
        }

        /** Nothing in it says what the wish is about, or takes some of it back. */
        fun idle(): Boolean {
            val wish = 0 until at
            val vague = wish.none { i -> s.lexeme(i).let { it.any("obj.") || it.any("mode.") || it.number != null } }
            val aim = s.words[at].raw in AIM && (at..last).none { s.words[it].raw in NOT || s.words[it].raw in NOBODY }
            val tells = (at..last).any { sized(it) || s.lexeme(it).any(PARTS) }
            return s.whole(wish, lexicon.pack) && "obj.track" !in s.lexeme(at - 1) && (at + 1..last).none { s.words[it].raw in TURNS } &&
                !(tells && (aim || (vague && hurt != null)))
        }

        private fun changes(i: Int, l: Lexeme): Boolean =
            (l.any(CHANGES) && (apart(i) || sized(l.to))) || ("later" in l && (l.to > last || apart(i)))

        private fun sized(i: Int): Boolean = i <= last && s.lexeme(i).let { l -> l.number != null || l.any(SIZES) || (l.any("at.") && "at.me" !in l) }

        /** Behind a pause, a "but" or the complaint itself. */
        private fun apart(i: Int): Boolean = s.words[i].raw in paused || s.words[i - 1].raw in TURNS || i == hurt || (i - 1 == hurt && s.words[hurt].raw in ME)

        /** "bo mi zimno, na trzy", "bo gorąco na 21", unlike "bo jest 30 stopni". */
        private fun added(i: Int): Boolean {
            val from = if (s.words[i - 1].raw in PREP) i - 1 else i
            return last - i <= MAX && (s.words[from].raw in paused || s.words[from - 1].raw in TURNS || (apart(from) && s.words[from].raw in PREP))
        }

        /** "ale nie tylne", "a tylnych nie", unlike "bo nie ma czym oddychać". */
        private fun denies(i: Int): Boolean {
            if (i == last || s.words[i + 1].raw in NOT) return true
            return (apart(i) || s.words[i - 1].raw in NOT) && s.lexeme(i + 1).let { l -> l.any(LESS) || DENIED.any { l.any(it) } }
        }

        /** "włącz klimę", unlike "jedziemy do domu" and "chcę posłuchać muzyki". */
        private fun orders(i: Int, said: String): Boolean =
            said !in BEG && s.commands(i, lexicon.pack) && (said in paused || !(s.words[i - 1].raw in NOT || "is.want" in s.lexeme(i) || WE.matches(said)))
    }

    private companion object {
        const val MAX = 3
        val TAKEN = setOf("is.retract", "is.revoke")
        val CHANGES = setOf("is.except", "is.instead", "is.without", "is.cond")
        val SIZES = setOf("amt.half", "amt.little", "unit.percent")
        val DENIED = listOf("at.", "amt.", "act.")
        val LESS = setOf("is.rather", "is.over")
        val ONLY = setOf("tylko", "wyłącznie", "jedynie", "тільки", "лише", "лиш", "виключно")
        val NOT = setOf("nie", "не", "ні")
        val BEG = setOf("prosi", "proszą", "просить", "просять")
        val WHY = setOf("żeby", "żebym", "żebyśmy", "aby", "bo", "bowiem", "щоб", "щоби", "аби", "бо")
        val AIM = WHY - setOf("bo", "bowiem", "бо")
        val NOBODY = setOf("nikt", "nic", "ніхто", "нічого")
        val PARTS = setOf("obj.feet", "obj.face", "obj.seat", "obj.seats", "obj.wheel", "obj.body")
        val TURNS = setOf("ale", "lecz", "albo", "jednak", "chociaż", "lepiej", "a", "але", "або", "однак", "хоча", "краще", "а")
        val PREP = setOf("na", "do", "o", "z", "za", "за", "на", "до", "о", "з", "із")
        val WE = Regex(".*(my|мо|мось|мося)")
        val ME = setOf("mi", "nam", "tu", "мені", "нам", "тут")

        /** Belongs to what follows it. */
        val JOINS = setOf(
            "i", "a", "ale", "lecz", "jednak", "chociaż", "raczej", "albo", "no", "nie", "to", "na", "o", "do", "za", "może", "lepiej", "tak", "tylko",
            "і", "й", "та", "а", "але", "хоча", "все", "ж", "таки", "або", "ну", "не", "ні", "на", "до", "за", "через", "може", "краще", "так", "тільки", "лише",
        )
    }
}
