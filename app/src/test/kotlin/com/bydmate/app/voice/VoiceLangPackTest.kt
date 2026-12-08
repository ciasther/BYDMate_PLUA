package com.bydmate.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLangPackTest {

    @Test fun of_resolves_all_offline_languages_and_exposes_resources() {
        assertEquals(VoiceLangPack.RU, VoiceLangPack.of(VoiceLanguage.RU))
        assertEquals(VoiceLangPack.EN, VoiceLangPack.of(VoiceLanguage.EN))
        assertEquals(VoiceLangPack.ES, VoiceLangPack.of(VoiceLanguage.ES))
        assertEquals(VoiceLanguage.RU, VoiceLangPack.RU.language)
        assertEquals(VoiceLanguage.EN, VoiceLangPack.EN.language)
        assertEquals(VoiceLanguage.ES, VoiceLangPack.ES.language)
        assertEquals("voice/ru_commands.txt", VoiceLangPack.RU.resource)
        assertEquals("voice/en_commands.txt", VoiceLangPack.EN.resource)
        assertEquals("voice/es_commands.txt", VoiceLangPack.ES.resource)

        assertEquals(VoiceLangPack.PL, VoiceLangPack.of(VoiceLanguage.PL))
        assertEquals(VoiceLangPack.UK, VoiceLangPack.of(VoiceLanguage.UK))
        assertEquals("voice/pl_commands.txt", VoiceLangPack.PL.resource)
        assertEquals("voice/uk_commands.txt", VoiceLangPack.UK.resource)
        for (lang in VoiceLanguage.entries) {
            if (!lang.offline) {
                assertNull("expected null pack for $lang", VoiceLangPack.of(lang))
            }
        }
    }

    @Test fun ru_matches_legacy_russian_words_and_split() {
        val sample = "Пожалуйста, открой окно на двадцать пять процентов"
        val expected = listOf("открой", "окно", "на", "25", "процентов")
        assertEquals(expected, VoiceLangPack.RU.words(sample))
        assertEquals(VoiceDictionary.words(sample), VoiceLangPack.RU.words(sample))

        assertEquals(
            listOf(listOf("открой", "окно"), listOf("закрой", "люк")),
            VoiceLangPack.RU.split(VoiceLangPack.RU.words("открой окно и закрой люк")),
        )
        assertEquals(
            listOf(listOf("открой", "окно"), listOf("закрой", "люк")),
            VoiceLangPack.RU.split(VoiceLangPack.RU.words("открой окно а также закрой люк")),
        )
    }

    @Test fun en_tokens_normalize_v4_punctuation_units_signs_and_ac() {
        assertEquals(listOf("open", "the", "window", "please"), VoiceLangPack.EN.tokens("Open the window, please."))
        assertEquals(listOf("set", "22", "degrees"), VoiceLangPack.EN.tokens("Set 22°C"))
        assertEquals(listOf("22", "degrees"), VoiceLangPack.EN.tokens("22°"))
        assertEquals(listOf("22", "degrees"), VoiceLangPack.EN.tokens("22 °C"))
        assertEquals(listOf("22", "degrees"), VoiceLangPack.EN.tokens("22°c"))
        assertEquals(listOf("50", "percent"), VoiceLangPack.EN.tokens("50%"))
        assertEquals(listOf("plus", "1", "degree"), VoiceLangPack.EN.tokens("+1 degree"))
        assertEquals(listOf("minus", "1", "degree"), VoiceLangPack.EN.tokens("-1 degree"))
        assertEquals(listOf("minus", "2"), VoiceLangPack.EN.tokens("−2"))
        assertEquals(listOf("twenty", "two"), VoiceLangPack.EN.tokens("twenty-two"))
        assertEquals(listOf("whats", "the", "range"), VoiceLangPack.EN.tokens("What's the range?"))
        assertEquals(listOf("turn", "on", "the", "ac"), VoiceLangPack.EN.tokens("Turn on the A/C"))
        assertEquals(listOf("ac"), VoiceLangPack.EN.tokens("a / c"))
        assertEquals(listOf("ac"), VoiceLangPack.EN.tokens("AC"))
    }

    @Test fun en_digits_convert_english_number_words_and_keep_others() {
        fun d(text: String) = VoiceLangPack.EN.digits(VoiceLangPack.EN.tokens(text))

        assertEquals(listOf("0"), d("zero"))
        assertEquals(listOf("5"), d("five"))
        assertEquals(listOf("19"), d("nineteen"))
        assertEquals(listOf("20"), d("twenty"))
        assertEquals(listOf("22"), d("twenty two"))
        assertEquals(listOf("99"), d("ninety nine"))
        assertEquals(listOf("100"), d("one hundred"))
        assertEquals(listOf("100"), d("hundred"))
        assertEquals(listOf("35", "percent"), d("thirty five percent"))
        assertEquals(listOf("22"), d("22"))
        assertEquals(listOf("open", "window"), d("open window"))
    }

    @Test fun en_fillers_drop_single_words_and_sequences_only_as_a_whole() {
        assertEquals(
            listOf("open", "window"),
            VoiceLangPack.EN.words("Hey, could you please open the window?"),
        )
        assertEquals(
            listOf("close", "sunroof"),
            VoiceLangPack.EN.words("I want to close the sunroof, thanks"),
        )
        assertEquals(
            listOf("open", "window", "little"),
            VoiceLangPack.EN.words("I'd like to open the window a little"),
        )
        assertEquals(emptyList<String>(), VoiceLangPack.EN.words("thank you"))
        assertEquals(
            listOf("you", "can", "open", "window"),
            VoiceLangPack.EN.words("you can open the window"),
        )
        assertEquals(
            listOf("open", "window", "100", "percent"),
            VoiceLangPack.EN.words("open the window a hundred percent"),
        )
        assertEquals(
            listOf("open", "window"),
            VoiceLangPack.EN.dropFillers(listOf("okay", "ok", "can", "you", "open", "an", "window", "just", "me")),
        )
        assertEquals(
            listOf("open", "sunroof"),
            VoiceLangPack.EN.words("Would you, will you, I would like to open the sunroof"),
        )
        assertEquals(
            listOf("want", "to", "thank"),
            VoiceLangPack.EN.dropFillers(listOf("want", "to", "thank")),
        )
    }

    @Test fun en_split_breaks_on_and_and_also_and_then() {
        val expected = listOf(listOf("open", "window"), listOf("close", "sunroof"))
        assertEquals(expected, VoiceLangPack.EN.split(VoiceLangPack.EN.words("open window and close sunroof")))
        assertEquals(expected, VoiceLangPack.EN.split(VoiceLangPack.EN.words("open window and also close sunroof")))
        assertEquals(expected, VoiceLangPack.EN.split(VoiceLangPack.EN.words("open window and then close sunroof")))
    }

    @Test fun es_words_and_split_handle_accents_fillers_numbers_and_compounds() {
        assertEquals(
            listOf("abre", "la", "ventana", "a", "25", "por", "ciento"),
            VoiceLangPack.ES.words("Por favor, abre la ventana a veinticinco por ciento"),
        )
        assertEquals(
            listOf("pon", "la", "temperatura", "en", "32", "grados"),
            VoiceLangPack.ES.words("Oye, pon la temperatura en treinta y dos grados"),
        )
        assertEquals(
            listOf(listOf("abre", "la", "ventana"), listOf("cierra", "el", "techo")),
            VoiceLangPack.ES.split(VoiceLangPack.ES.words("abre la ventana y cierra el techo")),
        )
    }

    @Test fun pl_and_uk_verbs_added_for_the_wider_dictionary_are_protected_from_fuzzy_changes() {
        val pl = "odsuń spuść zjedź zasuń domknij podciągnij zasłoń odsłoń zaciągnij rozsuń wszystko " +
            "podgrzej podgrzać ogrzej ogrzać nagrzej grzej schłodź chłodź wentyluj przewietrz odmroź odparuj odszroń " +
            "pogłośnij podgłoś przycisz ucisz ścisz wycisz wyciszyć daj dawaj chcę " +
            "puść zagraj graj odtwórz odtwarzaj wrzuć zatrzymaj wstrzymaj cofnij pokaż zarygluj wracam wracajmy jadę wieź"
        val uk = "все усе спусти спускай опускай піднімай підтягни зашторь затули засунь затягни відсунь розсунь " +
            "підігрій підігріти нагрій погрій зігрій відігрій розморозь охолоди охолодити провітри провентилюй " +
            "вруби врубай запускай вирубай вируби дай давай хочу додай піддай підкрути притиши приглуши убав заглуши " +
            "пусти заграй відтвори закинь грай відтворюй покажи замкни їду повертаюсь повертаюся повертаємось повертаємося"
        for ((pack, words) in listOf(VoiceLangPack.PL to pl, VoiceLangPack.UK to uk)) {
            val missing = words.split(' ').filter { pack.tokens(it).single() !in pack.protectedWords }
            assertEquals("${pack.name} verbs missing from protectedWords", emptyList<String>(), missing)
        }
    }

    @Test fun pl_and_uk_new_fillers_and_sequences_drop_whole_and_leave_the_command() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        assertEquals(pl.words("otworzyć okno"), pl.words("czy możesz mi otworzyć okno"))
        assertEquals(pl.words("włącz klimę"), pl.words("ej włącz klimę już"))
        for (seq in listOf(
            "czy możesz mi", "czy mógłbyś mi", "czy mogłabyś mi", "czy mogłabyś", "możesz mi", "mógłbyś mi", "mogłabyś mi",
            "proszę cię", "bądź tak miły", "bądź tak dobry", "jeśli możesz", "jak możesz",
        )) assertEquals(seq, pl.words("zamknij okno"), pl.words("$seq zamknij okno"))
        for (word in listOf("ej", "halo", "już", "szybko", "natychmiast", "prosiłbym", "prosiłabym", "chciałbym", "chciałabym", "mogłabyś", "może", "kochana", "kochany")) {
            assertEquals(word, pl.words("zamknij okno"), pl.words("zamknij $word okno"))
        }
        for (seq in listOf(
            "чи не міг би ти", "чи міг би ти", "міг би ти", "чи можеш мені", "можеш мені", "чи можна", "прошу тебе",
            "якщо можеш", "будь ласкавий", "будь добрий",
        )) assertEquals(seq, uk.words("закрий вікно"), uk.words("$seq закрий вікно"))
        for (word in listOf("ей", "агов", "вже", "швидко", "негайно", "можна", "кохана", "коханий")) {
            assertEquals(word, uk.words("закрий вікно"), uk.words("закрий $word вікно"))
        }
    }

    @Test fun pl_and_uk_a_part_of_a_filler_sequence_and_the_words_commands_use_stay() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        assertEquals(4, pl.words("bądź tak zamknij okno").size)
        assertEquals(2, pl.words("zimno mi").size)
        assertEquals(3, pl.words("czy zamknąłem auto").size)
        assertEquals(3, pl.words("jak daleko dojadę").size)
        assertEquals(2, uk.words("мені холодно").size)
        assertEquals(3, uk.words("чи закрив авто").size)
        assertTrue(pl.words("ej halo już").isEmpty())
        assertTrue(uk.words("ей агов вже").isEmpty())
    }

    @Test fun pl_and_uk_third_round_verbs_and_modifiers_are_protected_from_fuzzy_changes() {
        val pl = "otworzysz opuścisz zamkniesz podniesiesz uchylisz pozamykaj pozamykać pootwieraj pootwierać " +
            "pouchylaj pouchylać włączysz uruchomisz wyłączysz odpalisz zablokujesz zaklucz zakluczyć " +
            "zatrzaśnij unieś wyświetl wyświetlaj ukryj dmuchaj wiej skieruj wpuść odetnij rozgrzej " +
            "przygotuj przygotować rozmroź rozmrozić odparowywać odmrażać zbij podbij przerzuć omiń " +
            "zmutuj zmutować odmutuj mute unmute leć wal wróćmy zmykamy uciekamy zawijamy zwijamy " +
            "maksymalnie maksymalny minimalny najmniejszy najsłabszy największy oścież " +
            "oszczędny oszczędzania dynamiczny zimowy zwyczajny domyślny codzienny standardowego " +
            "zwykłego normalnego grać ochłodź schowaj wysuń kontynuuj"
        val uk = "ввімкнеш включиш вимкнеш виключиш відкриєш відчиниш закриєш зачиниш замкнеш заблокуєш " +
            "піднімеш опустиш прочиниш привідкриєш позакривай позачиняй повідкривай повідчиняй " +
            "захлопни хлопни висунь впусти перекрий направ спрямуй дуй подуй виведи показуй сховай " +
            "прогрій розігрій підготуй підготувати розморожувати підсиль скрути перекинь перескоч " +
            "оминь жени валяй мют замють розмють анмют mute unmute мушу вернімося повернімося " +
            "вертаймося вертатися повертатися валимо звалюємо тікаємо поїхати навстіж " +
            "максимальний мінімальний найменший найсильніший найслабший динамічний економний ощадний " +
            "зимовий стандартний стандарт режиму економії заощадження звичайного нормального " +
            "щоденний замовчуванням зима громче погромче тихше потихше грати увімкнеш вернись повернись"
        for ((pack, words) in listOf(VoiceLangPack.PL to pl, VoiceLangPack.UK to uk)) {
            val missing = words.split(' ').filter { pack.tokens(it).single() !in pack.protectedWords }
            assertEquals("${pack.name} third round words missing from protectedWords", emptyList<String>(), missing)
        }
    }

    @Test fun pl_and_uk_third_round_fillers_and_joiners_drop_whole_and_nothing_else() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        val plBase = pl.words("zamknij okno")
        for (f in listOf("ta", "tej", "tych", "więc", "zatem", "właśnie", "posłuchaj", "błagam", "plis", "łaskawie", "asystencie", "kolego", "migiem", "prędko", "spróbuj", "umiesz")) {
            assertEquals(f, plBase, pl.words("zamknij $f okno"))
        }
        for (seq in listOf("w tej chwili", "jak najszybciej", "mam prośbę", "czy dasz radę", "przy okazji", "bo słońce razi", "bo jest zimno", "bo marznę", "bo upał")) {
            assertEquals(seq, plBase, pl.words("zamknij okno $seq"))
        }
        val ukBase = uk.words("закрий вікно")
        for (f in listOf("ця", "отже", "значить", "якраз", "послухай", "благаю", "асистенте", "хутко", "мерщій", "спробуй", "вмієш", "зможеш", "взагалі", "ж", "же")) {
            assertEquals(f, ukBase, uk.words("закрий $f вікно"))
        }
        for (seq in listOf("якщо твоя ласка", "буду вдячний", "маю прохання", "чи зможеш", "до речі", "якомога швидше", "бо сонце сліпить", "бо тут холодно", "бо мерзну")) {
            assertEquals(seq, ukBase, uk.words("закрий вікно $seq"))
        }
    }

    @Test fun pl_and_uk_third_round_fillers_never_swallow_the_words_commands_need() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        assertTrue(pl.words("bo mi zimno więc właśnie").isEmpty())
        assertTrue(uk.words("бо сонце отже якраз").isEmpty())
        assertEquals(2, pl.words("zimno mi").size)
        assertEquals(2, pl.words("jest zimno").size)
        assertEquals(2, uk.words("тут холодно").size)
        assertEquals(2, pl.words("słońce razi").size)
        assertEquals(3, pl.words("czy opony są").size)
    }

    @Test fun pl_and_uk_verbs_and_directions_of_natural_speech_are_protected_from_fuzzy_changes() {
        val pl = "przymknij przymknąć wywietrz zapodaj przestań skończ grzać podgrzewać zmień zmienić przełącz przełączyć " +
            "podkręć skręć przykręć obniż obniżyć mocniej słabiej bardziej dogrzej osusz usuń zdejmij zabezpiecz poświeć " +
            "dół górę góry przewiń skip skipnij pomiń wcześniejszą wcześniejszy wstecz odcisz odciszyć " +
            "spauzuj puszczaj odpauzuj wróć wracaj lecimy spadamy zbieramy ruszamy ruszajmy pojedźmy wracać wrócić " +
            "jedź jedziemy jedźmy przejdź być mieć"
        val uk = "причини причинити прикрий прикрити вивітри вниз вгору донизу догори наверх перестань припини досить годі " +
            "гріти зміни бути грій сильніше слабше охолоджуй просуши висуши прибери забери підвищ знизь прикрути " +
            "накрути прибав поверни верни перемотай скіп скіпни пропусти перемкни переключи перейди зніми пускай " +
            "рушаймо рушаємо вертаємось вертаємося вертаюсь вертаюся повертайся вертайся повернутися вернутися " +
            "їхати гайда погнали вези відвези їдь їдьмо їдемо посвіти засвіти запали кинь остуди"
        for ((pack, words) in listOf(VoiceLangPack.PL to pl, VoiceLangPack.UK to uk)) {
            val missing = words.split(' ').filter { pack.tokens(it).single() !in pack.protectedWords }
            assertEquals("${pack.name} words missing from protectedWords", emptyList<String>(), missing)
        }
    }

    @Test fun pl_and_uk_natural_speech_fillers_are_dropped_whole_and_nothing_else() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        val base = pl.words("zamknij okno")
        for (f in listOf("kurde", "ten", "tę", "tą", "te", "tego", "można", "zaraz", "dobrze", "ok", "siema", "cześć", "znowu", "ponownie")) {
            assertEquals(f, base, pl.words("zamknij $f okno"))
        }
        for (seq in listOf(
            "z powrotem", "na chwilę", "na moment", "od razu", "po prostu", "czy można", "czy da się", "da się", "bo zimno", "bo zimno mi",
            "bo mi zimno", "bo wieje", "bo pada", "bo ciemno", "poproszę o", "czy mogę prosić o",
        )) assertEquals(seq, base, pl.words("zamknij okno $seq"))
        val ukBase = uk.words("закрий вікно")
        for (f in listOf("це", "цей", "цю", "ці", "просто", "знову", "пліз", "привіт", "спасибі", "блін")) {
            assertEquals(f, ukBase, uk.words("закрий $f вікно"))
        }
        for (seq in listOf("на хвилинку", "на секунду", "бо холодно", "бо мені холодно", "бо дме", "бо дощ", "якщо можна", "можна попросити", "будь така ласкава")) {
            assertEquals(seq, ukBase, uk.words("закрий вікно $seq"))
        }
        assertEquals(listOf("bo"), pl.words("bo"))
        assertEquals(listOf("бо"), uk.words("бо"))
        assertEquals(pl.tokens("zimno mi"), pl.words("zimno mi"))
        assertEquals(pl.tokens("zimno"), pl.words("zimno"))
        assertEquals(pl.tokens("na dwójkę"), pl.words("na dwójkę"))
        assertEquals(uk.tokens("мені холодно"), uk.words("мені холодно"))
        assertTrue(pl.words("kurde ten").isEmpty() && pl.words("bo zimno").isEmpty() && pl.words("z powrotem").isEmpty())
        assertTrue(uk.words("це цей").isEmpty() && uk.words("бо холодно").isEmpty() && uk.words("пліз").isEmpty())
    }

    @Test fun pl_and_uk_potem_joiners_split_whole_and_in_the_right_order() {
        val pl = VoiceLangPack.PL
        val uk = VoiceLangPack.UK
        val a = pl.words("zamknij okna")
        val b = pl.words("włącz klimę")
        for (joiner in listOf("a potem", "i potem", "potem", "następnie", "a także", "i", "oraz")) {
            assertEquals(joiner, listOf(a, b), pl.split(pl.words("zamknij okna $joiner włącz klimę")))
        }
        val ua = uk.words("закрий вікна")
        val ub = uk.words("увімкни кондиціонер")
        for (joiner in listOf("а потім", "і потім", "потім", "а також", "і", "та")) {
            assertEquals(joiner, listOf(ua, ub), uk.split(uk.words("закрий вікна $joiner увімкни кондиціонер")))
        }
        assertEquals(listOf(a), pl.split(a))
    }
}
