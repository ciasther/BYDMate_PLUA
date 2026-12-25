package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "kto otworzy auto", "zaraz ktoś zamknie okna", "żona podgrzeje fotel": what another does or did is no command. Pure. */
internal object Asker {
    private const val LEAD = "\\s*(?:(?:a|no|ej|hej|powiedz|mi|ciekawe|nie wiem|wiesz|ale|to|więc|ну|а|скажи|мені|цікаво|не знаю|знаєш|але|то|так),? )*"
    private const val MIDDLE = "|.* (?:nie wiem|ciekawe|powiedz|zapytaj|pytanie|не знаю|цікаво|скажи|спитай),? (?:mi |мені )?"
    private const val WHOSE = "kto|komu|kogo|kim|czyj|czyja|czyje|po co|na co|ile razy|(?:który|która|kto|które) z (?:was|nas|nich)|" +
        "хто|кому|кого|ким|чий|чия|чиє|навіщо|нащо|скільки разів|(?:котрий|котра|хто|який|яка) (?:з|із) (?:вас|нас|них)"
    /** "kto wreszcie włączy klimę" begs for it, "po co mi nawiew" wants it off. */
    private const val PLEADS = "(?:kto|хто) (?:wreszcie|nareszcie|w końcu|нарешті|врешті|буде)|(?:po co|na co|навіщо|нащо) (?:mi|nam|мені|нам|czekasz)(?=[ ,.!?])|(?:po co|na co|навіщо|нащо) .*[ ,](?:wyłącz|zgaś|вимкни|погаси) |" +
        "ile razy (?:(?:jeszcze|ci|wam|to|ja) )*(?:mam|mamy|trzeba|można|muszę|musimy|prosić|mówić|powtarzać)(?=[ ,.!?])|" +
        "скільки разів (?:(?:ще|мені|нам|тобі|вам|це|я|ми) )*(?:маю|маємо|треба|можна|мушу|повторювати|казати|просити|говорити)(?=[ ,.!?])"
    private val BEGS = Regex("(?:$LEAD)(?:kto|хто) .*", RegexOption.IGNORE_CASE)
    private val PLEAD = Regex("(?:kto|хто) (?:wreszcie|nareszcie|w końcu|нарешті|врешті|буде) ", RegexOption.IGNORE_CASE)
    private val WHO = Regex("(?:$LEAD$MIDDLE)(?!$PLEADS)(?:$WHOSE) .*", RegexOption.IGNORE_CASE)
    private val WHERE = Regex("(?:$LEAD$MIDDLE)(?:gdzie|skąd|dokąd|де|звідки|куди) .*", RegexOption.IGNORE_CASE)

    private val FIRST = Regex("(?:$LEAD)(?:$WHOSE|gdzie|skąd|dokąd|де|звідки|куди) .*", RegexOption.IGNORE_CASE)

    private val TELL = Regex("(?!(?:.* )?(?:czy|nie|może|чи|не|може) )\\S+ .+,? (?:i|oraz|a|і|й|та|а),? (?:powiedz|скажи) .*", RegexOption.IGNORE_CASE)

    private const val PEOPLE = "ktoś|ktokolwiek|nikt|żona|mąż|mama|tata|syn|córka|dziecko|kolega|koleżanka|pasażer|pasażerka|on|ona|brat|siostra|babcia|dziadek|teściowa|" +
        "хтось|хто небудь|ніхто|дружина|жінка|чоловік|мама|тато|син|донька|дочка|дитина|друг|подруга|пасажир|пасажирка|він|вона|брат|сестра|бабуся|дідусь"
    private const val BETWEEN = "mi|nam|ci|tu|tam|zaraz|potem|sam|sama|teraz|jutro|w końcu|мені|нам|тобі|тут|там|зараз|потім|сам|сама|завтра|нарешті"
    private const val DOES = "otworzy|zamknie|włączy|wyłączy|uchyli|ściszy|pogłośni|puści|zgasi|zapali|podgrzeje|nagrzeje|ogrzeje|schłodzi|ustawi|odsłoni|zasłoni|zrobi|" +
        "uruchomi|zablokuje|odblokuje|zarygluje|odrygluje|opuści|podniesie|przełączy|zwiększy|zmniejszy|rozmrozi|przewietrzy|" +
        "відкриє|закриє|увімкне|ввімкне|вімкне|включить|вимкне|виключить|відчинить|зачинить|прочинить|підігріє|нагріє|обігріє|охолодить|зробить|поставить|зменшить|збільшить|" +
        "запустить|опустить|підніме|заблокує|розблокує|перемкне|приглушить|погасить|засвітить|провітрить"
    private val OTHERS = Regex("(?:.*[ ,])?(?:$PEOPLE) (?:(?:$BETWEEN) )*(?:$DOES)(?:[ ,.!?].*)?", RegexOption.IGNORE_CASE)
    private val PHONE = Regex("(?:мого |mojego )?(?:телефон|telefon).*", RegexOption.IGNORE_CASE)

    /** [said] as far as [text] lets it be a wish of the driver. */
    fun answered(text: String, said: Understanding): Understanding {
        val meant = result(said)
        return when {
            meant is ParseResult.Sequence && !does(meant.parts.last()) && !FIRST.matches(text) -> told(text, meant) ?: said
            astray(text, meant) -> Understanding.None
            meant is ParseResult.PlayMusic && PHONE.matches(meant.query) -> Understanding.Confirm(ParseResult.Music, Via.FREE)
            said is Understanding.Run && !answers(meant) -> byOthers(text, said)
            else -> said
        }
    }

    /** "kto wreszcie zamknie bagażnik" is asked about, what another will do only when it opens nothing. */
    private fun byOthers(text: String, said: Understanding): Understanding = when {
        BEGS.matches(text) && PLEAD.containsMatchIn(text) -> Exit.asked(said)
        BEGS.matches(text) || OTHERS.matches(text) -> Exit.offered(said)
        else -> said
    }

    /** A question about somebody or some place taken for an order. */
    private fun astray(text: String, meant: ParseResult?): Boolean =
        WHO.matches(text) && !answers(meant) || WHERE.matches(text) && does(meant)

    /** "zamknij okna i powiedz, kto śpiewa": a plain order, and a question it asks to answer. */
    private fun told(text: String, both: ParseResult.Sequence): Understanding? =
        Understanding.Run(both, Via.FREE).takeIf { both.parts.last() is ParseResult.Ask && TELL.matches(text) && !OTHERS.matches(text) && !Caution.risky(both) }

    private fun answers(r: ParseResult?): Boolean = when (r) {
        is ParseResult.Ask, is ParseResult.NavigateSearch, is ParseResult.Unsupported, is ParseResult.Courtesy, ParseResult.Help -> true
        else -> false
    }

    private fun does(r: ParseResult?): Boolean = when (r) {
        null, is ParseResult.Command, is ParseResult.Sequence, is ParseResult.Step, is ParseResult.RelativeTemp -> true
        is ParseResult.Volume, is ParseResult.PlayMusic, ParseResult.Music -> true
        else -> false
    }

    private fun result(u: Understanding): ParseResult? = (u as? Understanding.Run)?.result ?: (u as? Understanding.Confirm)?.result
}
