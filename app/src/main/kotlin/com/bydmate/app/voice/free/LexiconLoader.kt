package com.bydmate.app.voice.free

import com.bydmate.app.voice.VoiceLangPack

/** Every concept a lexicon must name; a typo in the file is an error, not a word that is never understood. */
internal val CONCEPTS: Set<String> = (
    "act.open act.close act.ajar act.on act.off act.set act.up act.down act.more act.less act.heat act.cool act.air " +
        "act.defog act.aim act.lock act.unlock act.stop act.play act.next act.prev act.mute act.unmute act.go act.show " +
        "act.hide act.save act.run act.quit act.cover act.uncover act.route act.find " +
        "obj.window obj.windows obj.roof obj.shade obj.trunk obj.frunk obj.ac obj.temp obj.fan obj.seat obj.seats obj.body " +
        "obj.wheel obj.mirrors obj.heat obj.blow obj.glass obj.feet obj.face obj.ambient obj.cabin obj.lamp obj.drl obj.lights " +
        "obj.hazard obj.logo obj.hud obj.door obj.lock obj.car obj.volume obj.music obj.track obj.nav obj.cluster obj.screen " +
        "obj.hotspot obj.sentry obj.split obj.fridge obj.massage obj.battery obj.spoiler obj.all obj.inner obj.outer obj.app " +
        "obj.rule obj.here obj.auto obj.manual obj.mode obj.beam obj.lowbeam obj.fog obj.tire obj.home obj.work obj.charge " +
        "mode.eco mode.normal mode.sport mode.snow mode.sand mode.mud mode.mountain mode.smart mode.rock " +
        "at.driver at.passenger at.rl at.rr at.front at.rear at.left at.right at.all at.me " +
        "amt.max amt.min amt.half amt.little amt.much amt.third amt.quarter amt.most " +
        "cmp.warmer cmp.colder cmp.louder cmp.quieter cmp.stronger cmp.weaker cmp.more cmp.less " +
        "unit.percent unit.degree unit.level unit.by unit.step unit.to unit.minus num.half " +
        "st.open st.closed st.on st.off " +
        "is.q is.if is.may is.not is.only is.except is.also is.back is.pron is.again is.want is.leave is.as is.rather unit.diff is.keep is.wish is.third is.put is.shut is.retract is.without is.tell is.cond is.over is.so is.that st.cold st.hot is.instead " +
        "sym.fog sym.ice sym.blind sym.smoke sym.smell sym.dark sym.glare sym.noise sym.draft sym.wet sym.sweat sym.numb " +
        "sym.burn sym.blown sym.sleepy sym.bored sym.slippery sym.sunk sym.ache sym.stuffy sym.asleep sym.unheard sym.loud part.road part.outside " +
        "is.many zone.waist zone.shoulders zone.stretch zone.wave zone.pulse is.revoke sym.low sym.unsafe is.near act.shut at.beside at.both is.like " +
        "ord.1 ord.2 ord.3 ord.last yes no chat later aside why soft join prep"
    ).split(' ').toSet()

private val NUMBER = Regex("num\\.(\\d+)")

/** Reads the lexicon text: "concept = form, form", "say RESULT = phrase, phrase", "about RESULT = phrase, phrase", "name SYMBOL = name, name", "around ROLE = words", "same WORD = word, word". */
internal class LexiconLoader(private val pack: VoiceLangPack) {
    private val forms = ArrayList<Form>()
    private val phrases = ArrayList<SetPhrase>()
    private val names = HashMap<String, List<String>>()
    private val common = HashMap<String, String>()
    private val around = ArrayList<Form>()

    /** The same words come back in hundreds of phrases. */
    private val patterns = HashMap<String, WordPattern>()

    fun read(text: String): Lexicon {
        logicalLines(text).forEach { (line, body) ->
            runCatching { readLine(body) }.onFailure { throw IllegalArgumentException("line $line: ${it.message}", it) }
        }
        val missing = CONCEPTS - forms.mapTo(HashSet()) { it.id }
        require(missing.isEmpty()) { "concepts without words: $missing" }
        return Lexicon(pack, forms, phrases, names, common, around)
    }

    private fun readLine(body: String) {
        require(" = " in body) { "no \" = \" in \"$body\"" }
        val head = body.substringBefore(" = ").trim()
        val items = body.substringAfter(" = ").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val argument = head.substringAfter(' ', "").trim()
        when (head.substringBefore(' ')) {
            "first" -> addPhrases(argument, items, PhraseMode.FIRST)
            "say" -> addPhrases(argument, items, PhraseMode.SAY)
            "maybe" -> addPhrases(argument, items, PhraseMode.MAYBE)
            "about" -> addPhrases(argument, items, PhraseMode.ABOUT)
            "same" -> items.forEach { common[pack.tokens(it).single()] = argument }
            "around" -> items.forEach { around.add(Form(argument, words(it).map(::word), strict = false)) }
            "name" -> require(names.put(argument, items) == null) { "\"$argument\" named twice" }
            else -> addForms(head, items)
        }
    }

    private fun addForms(id: String, items: List<String>) {
        require(id in CONCEPTS || NUMBER.matches(id)) { "unknown concept \"$id\"" }
        val strict = pack == VoiceLangPack.UK && (id.startsWith("act.") || id in DISTINCT)
        items.forEach { item -> forms.add(Form(id, words(item).map(::word), strict || item.trim() in OWN)) }
    }

    private fun addPhrases(code: String, items: List<String>, mode: PhraseMode) {
        val result = ResultCode.parse(code)
        items.forEach { item -> phrases.add(SetPhrase(words(item).flatMap(::places).map(::slot), result, mode)) }
    }

    private fun words(item: String): List<String> = item.split(' ').filter { it.isNotEmpty() }

    /** "a/b" is one place, "a/b?" one that may be missing; in "a/b/c?/d?" the marked words may each be missing. */
    private fun places(text: String): List<String> {
        val words = text.split('/')
        val (extra, needed) = words.partition { it.endsWith('?') }
        if (extra.isEmpty() || (extra.size == 1 && words.last() in extra)) return listOf(text)
        return listOfNotNull(needed.joinToString("/").ifEmpty { null }) + extra
    }

    /** "word", "stem*", "a/b" (either), "<act.open>" (a concept); a closing "?" makes the place optional. */
    private fun slot(text: String): Slot {
        val (concepts, words) = text.removeSuffix("?").split('/').partition { it.startsWith("<") }
        val ids = concepts.map { it.removeSurrounding("<", ">") }.toSet()
        require(ids.all { it in CONCEPTS || NUMBER.matches(it) }) { "unknown concept in \"$text\"" }
        return Slot(words.map(::word), ids, optional = text.endsWith("?"))
    }

    private fun word(text: String): WordPattern = patterns.getOrPut(text) {
        val raw = requireNotNull(pack.tokens(text.removeSuffix("*")).singleOrNull()) { "not one word: \"$text\"" }
        WordPattern(raw, Spelling.folded(raw, pack), stem = text.endsWith("*"))
    }

    private companion object {
        /** "дім" and "дим", home and smoke, are one word once "і" is taken for "и". */
        val DISTINCT = setOf("sym.smoke", "obj.home")

        /** "stań" stops, "stan" is a state: these need their own spelling in Polish too. */
        val OWN = setOf("stań")

        /** Lines without comments; an indented line continues the previous one. */
        fun logicalLines(text: String): List<Pair<Int, String>> {
            val out = ArrayList<Pair<Int, String>>()
            text.lines().forEachIndexed { i, whole ->
                val line = whole.substringBefore('#')
                when {
                    line.isBlank() -> Unit
                    line.first().isWhitespace() && out.isNotEmpty() ->
                        out[out.lastIndex] = out.last().let { it.first to "${it.second} ${line.trim()}" }
                    else -> out.add(i + 1 to line.trimEnd())
                }
            }
            return out
        }
    }
}
