package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/**
 * "przestań, włącz klimę", "dalej, zamknij okna", "włącz klimę i koniec": beside a whole command the word that ends or
 * goes on means nothing, unlike "dość klimy" and "przestań grzać fotel". Pure.
 */
internal class Interjection(private val frills: Frills, private val judged: (List<String>) -> Understanding) {

    /** The command alone; [tokens] themselves when nothing is thrown in. */
    fun without(tokens: List<String>, paused: Set<String>): List<String> {
        val said = tokens.joinToString(" ")
        return ahead(tokens, said, paused) ?: behind(said) ?: tokens
    }

    private fun ahead(tokens: List<String>, said: String, paused: Set<String>): List<String>? {
        val end = AHEAD.find(said)
        val lead = end ?: NEXT_AHEAD.find(said) ?: return null
        val rest = tokens.drop(lead.value.trim().count { it == ' ' } + 1)
        val whole = (rest[0] in paused || frills.orders(rest)) && frills.whole(rest)
        return rest.takeIf { whole && (end != null || !sounds(it)) }
    }

    private fun behind(said: String): List<String>? {
        val end = BEHIND.find(said)
        val tail = end ?: NEXT_BEHIND.find(said) ?: return null
        val wish = said.take(tail.range.first).split(' ')
        // "nawiew już wystarczy" wants it off.
        val whole = frills.whole(wish) && !TITLED.matches(wish.last()) && (end == null || frills.orders(wish, wish.indices))
        // "zamknij okna, graj dalej"
        return wish.takeIf { whole && (end != null || !(sounds(it) || frills.orders(it, it.lastIndex..it.lastIndex))) }
    }

    /** "opuść szybę, ale w połowie stop": how far, not taken back. */
    fun halfway(tokens: List<String>, half: String): List<String> {
        val said = tokens.joinToString(" ")
        val wish = HALFWAY.find(said)?.let { said.take(it.range.first).split(' ') }
        return if (wish != null && frills.whole(wish)) wish + half.split(' ') else tokens
    }

    /** "włącz klimę, stop", "stop, zamknij okna, stop": the command taken back; null when none is. */
    fun revoked(tokens: List<String>): List<String>? {
        if (tokens.lastOrNull() !in STOP) return null
        val wish = tokens.dropWhile { it in STOP }.dropLastWhile { it in STOP }
        return wish.takeIf { it.isNotEmpty() && it.last() !in AUTO && !TITLED.matches(it.last()) && frills.whole(it) }
    }

    /** "stój, niech szyberdach tak zostanie": to stop it; null when nothing is to stay. */
    fun stays(tokens: List<String>): Understanding? {
        val thing = STAYS.matchEntire(tokens.joinToString(" "))?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() } ?: return null
        return judged(listOf(if (thing[0] < CYRILLIC) "zatrzymaj" else "зупини", thing)).takeIf { it is Understanding.Run }?.let(Exit::asked)
    }

    /** "zatrzymaj szyberdach, stop": both say the same. */
    fun halts(wish: List<String>): Boolean = frills.halts(wish)

    /** "następna i głośniej": another song is meant beside a command about the sound. */
    private fun sounds(wish: List<String>): Boolean = when (val said = judged(wish)) {
        is Understanding.Run -> sound(said.result)
        is Understanding.Confirm -> sound(said.result)
        else -> said == Understanding.None
    }

    private fun sound(r: ParseResult): Boolean = when (r) {
        is ParseResult.Sequence -> r.parts.any(::sound)
        is ParseResult.Media, is ParseResult.Volume, is ParseResult.PlayMusic, ParseResult.Music, is ParseResult.YouTube -> true
        else -> false
    }

    private companion object {
        private const val MORE = "już|tego|tym|z|dobrego|gadania|gadaniny|rozmowy|mówienia|i|вже|уже|цього|балачок|балаканини|розмов|базікання|і|та"
        private const val ENOUGH = "koniec|dość|dosyć|wystarczy|starczy|bez gadania|кінець|досить|хватить|годі|вистачить|без балачок"
        private const val QUIT = "stop|stój|przestań|przestańcie|skończ|skończcie|стоп|стій|перестань|перестаньте|закінчуй|закінчуйте|припини"
        private const val OTHER = "dalej|inn\\S{1,3}|następn\\S{1,3}|kolejn\\S{1,3}|ostatni\\S{0,3}|(?:на)?далі|дали|вперед|інш\\S{1,3}|наступн\\S{1,3}|другу|(?:bez|без)(?! \\S*(?:[nc]i|нн|тт)[aeая])|tamt\\S{1,3}"
        val AHEAD = Regex("^(?:(?:no|a|oj|to|już|ну|а|ой|то|вже|уже) )*(?:$ENOUGH|$QUIT)(?: (?:$MORE|$ENOUGH|$QUIT))* (?=.)")
        val BEHIND = Regex(" (?:(?:i|no|to|już|і|й|та|ну|вже|уже) )*(?:$ENOUGH)(?: (?:już|tego|gadania|вже|уже|цього|балачок))*$")
        val HALFWAY = Regex(" (?:(?:ale|tylko|i|a|але|тільки|і|й|та|а) )?(?:w|do|na|в|у|до|на) (?:połow|половин)\\S+ (?:(?:i|a|і|й|та|а) )?(?:stop|stój|стоп|стій)$")
        val NEXT_AHEAD = Regex("^(?:$OTHER) (?=.)")
        val NEXT_BEHIND = Regex(" (?:$OTHER)$")
        val STOP = setOf("stop", "stój", "przestań", "стоп", "стій", "перестань")

        const val CYRILLIC = '\u0400'
        private const val ROOF = "((?:szyber|dach|rolet|zasłon|żaluzj|osłon|люк|дах|шибер|штор|ролет|завіс|фіранк|жалюз)\\S*)"
        private const val LET = "(?:niech|niechaj|хай|нехай)"
        private const val SO = "(?:(?:już|sobie|tak|i|tam|вже|уже|собі|так|і|й|там) )*(?:zostanie|zostaje|będzie|stoi|залишиться|залишається|лишиться|лишається|буде|стоїть)(?: (?:tak|jak jest|так|як є))?"
        val STAYS = Regex("(?:(?:no|to|już|ну|то|вже|уже) )*(?:$ENOUGH|$QUIT) (?:$LET $ROOF|$ROOF $LET) $SO")

        /** "wyłącz auto stop" */
        val AUTO = setOf("start", "auto", "старт", "авто", "nie", "не")
        val TITLED = Regex("piosenk.*|utw[oó]r.*|kawałek|пісн.*|трек|композиці.*")
    }
}
