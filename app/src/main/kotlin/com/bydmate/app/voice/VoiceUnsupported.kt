package com.bydmate.app.voice

/** The features the dictionary recognizes only to say the app does not drive them; the one list of their ids.
 *  Removing an id here makes every dictionary line that uses it fail to load, so both go together. */
internal object VoiceUnsupported {
    private class Refusal(val pl: String, val uk: String)

    /** What is said: that it will not be done and, where there is one, what the assistant can do instead. An offer
     *  that is a command goes first: repeated at once from the end, it would pass for an echo ([SelfEchoFilter.isTail]). */
    private val REFUSALS: Map<String, Refusal> = mapOf(
        "high_beam" to Refusal(
            "Świateł drogowych nie przełączę, użyj dźwigni przy kierownicy",
            "Дальнє світло не перемкну, скористайтеся важелем біля керма",
        ),
        "low_beam" to Refusal(
            "Mogę włączyć światła dzienne, ale świateł mijania nie przełączę",
            "Можу ввімкнути денні ходові вогні, але ближнє світло не перемкну",
        ),
        "fog_light" to Refusal("Świateł przeciwmgielnych nie przełączę, tego nie umiem", "Протитуманні фари не перемкну, цього не вмію"),
        "ambient_color" to Refusal(
            "Koloru oświetlenia nie zmienię, ale mogę zmienić jego jasność",
            "Колір підсвітки не зміню, але можу змінити її яскравість",
        ),
        "dual_zone" to Refusal(
            "Mogę ustawić temperaturę pasażera, ale stref klimatyzacji nie przełączę",
            "Можу встановити температуру для пасажира, але зони клімату не перемкну",
        ),
        "drl_auto" to Refusal(
            "Automatycznych świateł dziennych nie ustawię, ale mogę je włączyć albo wyłączyć",
            "Автоматичні денні вогні не налаштую, але можу їх увімкнути або вимкнути",
        ),
        "phone_call" to Refusal("Nie zadzwonię, tego nie umiem", "Не зателефоную, цього не вмію"),
        "sms" to Refusal("Wiadomości nie wyślę, tego nie umiem", "Повідомлення не надішлю, цього не вмію"),
        "weather" to Refusal(
            "Powiem temperaturę na zewnątrz, ale pogody nie sprawdzę",
            "Скажу температуру надворі, але погоду не перевірю",
        ),
        "wifi" to Refusal(
            "Mogę włączyć hotspot, ale Wi-Fi nie przełączę",
            "Можу ввімкнути точку доступу, але Wi-Fi не перемкну",
        ),
        "bluetooth" to Refusal(
            "Bluetootha nie przełączę, zrobisz to w ustawieniach auta",
            "Bluetooth не перемкну, це можна зробити в налаштуваннях авто",
        ),
        "screen_brightness" to Refusal(
            "Mogę wyłączyć ekran, ale jasności ekranu nie zmienię",
            "Можу вимкнути екран, але яскравість екрана не зміню",
        ),
        "mirror_fold" to Refusal(
            "Mogę ogrzać lusterka, ale ich nie złożę",
            "Можу обігріти дзеркала, але скласти їх не зможу",
        ),
        "rule_off" to Refusal(
            "Automatyzacji głosem nie wyłączę, zrobisz to w aplikacji",
            "Автоматизацію голосом не вимкну, це можна зробити в застосунку",
        ),
        "rule_add" to Refusal(
            "Stałej reguły głosem nie ustawię, zrobisz to w Automatyzacjach",
            "Постійного правила голосом не створю, це можна зробити в Автоматизаціях",
        ),
        "massage" to Refusal(
            "Mogę włączyć masaż kierowcy albo pasażera, ale takiego masażu nie włączę",
            "Можу ввімкнути масаж водія або пасажира, але такого масажу не ввімкну",
        ),
        "horn" to Refusal(
            "Mogę włączyć światła awaryjne, ale klaksonem nie zatrąbię",
            "Можу ввімкнути аварійну сигналізацію, але посигналити не зможу",
        ),
        "wipers" to Refusal(
            "Mogę włączyć odmrażanie przedniej szyby, ale wycieraczek nie przełączę",
            "Можу ввімкнути обігрів лобового скла, але двірники не перемкну",
        ),
        "later" to Refusal(
            "Mogę zrobić to teraz, ale na później nie zaplanuję",
            "Можу зробити це зараз, але на потім не запланую",
        ),
        "reminder" to Refusal(
            "Przypomnień ani budzika nie ustawię, tego nie umiem",
            "Нагадувань і будильника не поставлю, цього не вмію",
        ),
    )

    fun isKnown(id: String): Boolean = id in REFUSALS

    fun refusalCode(id: String): String = "unsupported:$id"

    fun message(id: String, language: VoiceLanguage): String =
        REFUSALS.getValue(id).let { if (language == VoiceLanguage.UK) it.uk else it.pl }
}
