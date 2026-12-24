package com.bydmate.app.voice.run

import com.bydmate.app.data.automation.ActionDispatcher.BlockReason
import com.bydmate.app.voice.StepTarget
import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VoiceLanguage

/** What the PL/UK assistant says about what it did or could not do, beyond the names of the commands themselves. */
internal object LocalTexts {
    private fun of(language: VoiceLanguage, pl: String, uk: String): String = if (language == VoiceLanguage.UK) uk else pl

    fun noData(l: VoiceLanguage) = of(l, "Nie mam aktualnych danych z samochodu", "Немає актуальних даних автомобіля")
    fun done(l: VoiceLanguage) = of(l, "Zrobione", "Готово")
    fun failed(l: VoiceLanguage, reason: String?) = if (reason == null) l.failed else "${l.failed}: $reason"
    fun confirmOnScreen(l: VoiceLanguage) = of(l, "Potwierdź na ekranie", "Підтвердьте на екрані")
    fun sayAgain(l: VoiceLanguage) = of(l, "Nie rozumiem. Powiedz to inaczej", "Не розумію. Скажіть це інакше")

    /** The word named here must open the help (HELP in the command dictionaries) and stay out of the last four words,
     *  or repeated at once it would pass for an echo. */
    fun stillNotUnderstood(l: VoiceLanguage) =
        of(l, "Nadal nie rozumiem. Powiedz: pomoc, a pokażę ci przykłady", "Досі не розумію. Скажіть: допомога, і я покажу приклади")

    /** Not "Повертаю": next to a route it would sound like taking a turn. */
    fun undone(l: VoiceLanguage, doing: String) = of(l, "Cofam: ", "Скасовую: ") + doing.replaceFirstChar { it.lowercase() }
    fun cannotUndo(l: VoiceLanguage) = of(l, "Tego nie umiem cofnąć", "Цього я не вмію скасувати")
    fun undoLabel(l: VoiceLanguage) = of(l, "Cofnij", "Скасувати")
}

/** Answers to what is said to the assistant itself. */
internal object LocalCourtesyTexts {
    private fun of(language: VoiceLanguage, pl: String, uk: String): String = if (language == VoiceLanguage.UK) uk else pl

    fun welcome(l: VoiceLanguage) = of(l, "Proszę", "Будь ласка")
    fun listening(l: VoiceLanguage) = of(l, "Tak, słucham", "Так, слухаю")
    /** The word to say stays out of the last four, as in [LocalTexts.stillNotUnderstood]. */
    fun whoAmI(l: VoiceLanguage) =
        of(l, "Jestem asystentem tego auta. Powiedz: pomoc, a pokażę ci przykłady", "Я асистент цього авто. Скажіть: допомога, і я покажу приклади")
    fun sayOtherwise(l: VoiceLanguage) = of(l, "Dobrze, powiedz inaczej", "Добре, скажіть інакше")
}

/** Why a conversation cannot start, for a driver who does not look at the card. */
internal object LocalStartTexts {
    private fun of(language: VoiceLanguage, pl: String, uk: String): String = if (language == VoiceLanguage.UK) uk else pl

    fun noMic(l: VoiceLanguage) =
        of(l, "Nie mam zgody na mikrofon. Włącz ją w aplikacji", "Немає дозволу на мікрофон. Увімкніть його в застосунку")
    fun noSpeechFiles(l: VoiceLanguage) =
        of(l, "Brakuje plików mowy. Przygotuj asystenta w aplikacji", "Бракує файлів мовлення. Підготуйте асистента в застосунку")
}

/** Texts about places and automations. */
internal object LocalNameTexts {
    private fun of(language: VoiceLanguage, pl: String, uk: String): String = if (language == VoiceLanguage.UK) uk else pl

    fun unknownPlace(l: VoiceLanguage, name: String) = of(l, "Nie znam miejsca $name", "Не знаю місця $name")
    fun replacePlace(l: VoiceLanguage, name: String) = of(l, "Zastąpić miejsce $name?", "Замінити місце $name?")
    fun placeExists(l: VoiceLanguage, name: String) =
        of(l, "Miejsce $name już istnieje, powiedz o nim osobno", "Місце $name вже існує, скажіть про нього окремо")

    fun notSaved(l: VoiceLanguage, why: VoicePlaces.Saved): String = when (why) {
        VoicePlaces.Saved.NO_FIX -> of(l, "Nie znam teraz położenia auta, miejsce nie zostało zapisane", "Не знаю, де зараз авто, місце не збережено")
        VoicePlaces.Saved.TOO_MANY -> of(l, "Jest już za dużo miejsc, usuń któreś w aplikacji", "Місць уже забагато, видаліть якесь у застосунку")
        VoicePlaces.Saved.NAME_TOO_LONG -> of(l, "Ta nazwa miejsca jest za długa", "Ця назва місця задовга")
        else -> of(l, "Nie udało się zapisać miejsca", "Не вдалося зберегти місце")
    }

    fun unknownRule(l: VoiceLanguage, name: String) = of(l, "Nie widzę automatyzacji $name", "Не бачу автоматизації $name")
    fun severalRules(l: VoiceLanguage, name: String) =
        of(l, "Jest kilka automatyzacji $name, powiedz o niej osobno", "Є кілька автоматизацій $name, скажіть про неї окремо")
    fun ruleNeedsPark(l: VoiceLanguage) =
        of(l, "Ta automatyzacja działa tylko na postoju, na biegu P", "Ця автоматизація працює лише на стоянці, на передачі P")
}

/** Texts about levels: what is already so and what the car does not say. */
internal object LocalLevelTexts {
    private fun of(language: VoiceLanguage, pl: String, uk: String): String = if (language == VoiceLanguage.UK) uk else pl

    fun tempLimit(l: VoiceLanguage, temp: Int, warmest: Boolean): String {
        val degrees = if (l == VoiceLanguage.UK) VehicleQuestion.ukDegrees(temp) else VehicleQuestion.plDegrees(temp)
        return if (warmest) of(l, "Już jest maksimum, $degrees", "Уже максимум, $degrees") else of(l, "Już jest minimum, $degrees", "Уже мінімум, $degrees")
    }

    fun highest(l: VoiceLanguage) = of(l, "Już jest maksimum", "Уже максимум")
    fun lowest(l: VoiceLanguage) = of(l, "Już jest minimum", "Уже мінімум")

    fun earlierVolume(l: VoiceLanguage) = of(l, "Ustawiam poprzednią głośność", "Встановлюю попередню гучність")

    fun alreadyOff(l: VoiceLanguage, target: StepTarget): String = when (target) {
        StepTarget.FAN -> of(l, "Nawiew jest już wyłączony", "Обдув уже вимкнено")
        StepTarget.WHEEL_HEAT -> of(l, "Grzanie kierownicy jest już wyłączone", "Підігрів керма вже вимкнено")
        StepTarget.SEAT_VENT_DRIVER, StepTarget.SEAT_VENT_PASSENGER -> of(l, "Wentylacja fotela jest już wyłączona", "Вентиляцію сидіння вже вимкнено")
        else -> of(l, "Grzanie fotela jest już wyłączone", "Підігрів сидіння вже вимкнено")
    }

    fun levelUnknown(l: VoiceLanguage, target: StepTarget): String = when (target) {
        StepTarget.FAN -> of(l, "Nie znam teraz siły nawiewu", "Не знаю зараз сили обдуву")
        StepTarget.WHEEL_HEAT -> of(l, "Nie znam teraz poziomu grzania kierownicy", "Не знаю зараз рівня підігріву керма")
        StepTarget.SEAT_VENT_DRIVER, StepTarget.SEAT_VENT_PASSENGER ->
            of(l, "Nie znam teraz poziomu wentylacji fotela", "Не знаю зараз рівня вентиляції сидіння")
        else -> of(l, "Nie znam teraz poziomu grzania fotela", "Не знаю зараз рівня підігріву сидіння")
    }
}

/** Why a safety gate of the dispatcher held a command back, in a driver's words. */
internal object LocalGateTexts {
    private const val ROOF_LIMIT = 80
    private const val WINDOW_LIMIT = 120
    private const val UNLOCK_LIMIT = 30
    private const val TERRAIN_LIMIT = 15

    fun of(l: VoiceLanguage, reason: BlockReason): String = if (l == VoiceLanguage.UK) uk(reason) else pl(reason)

    private fun pl(reason: BlockReason): String = when (reason) {
        BlockReason.SpeedUnknown -> "Nie otworzę, bo nie znam prędkości"
        is BlockReason.SunroofSpeed -> "Szyberdachu nie otworzę powyżej $ROOF_LIMIT kilometrów na godzinę"
        is BlockReason.WindowsSpeed -> "Okien nie otworzę powyżej $WINDOW_LIMIT kilometrów na godzinę"
        BlockReason.UnlockSpeedUnknown -> "Drzwi nie odblokuję, bo nie znam prędkości"
        is BlockReason.UnlockSpeed -> "Drzwi nie odblokuję powyżej $UNLOCK_LIMIT kilometrów na godzinę"
        BlockReason.Forbidden -> "Tego polecenia nie wolno mi wykonać"
        BlockReason.FrunkSpeedUnknown -> "Przedniego bagażnika nie otworzę, bo nie znam prędkości"
        is BlockReason.FrunkMoving -> "Przedniego bagażnika nie otworzę: auto jedzie"
        BlockReason.TrunkSpeedUnknown -> "Bagażnika nie otworzę, bo nie znam prędkości"
        is BlockReason.TrunkMoving -> "Bagażnika nie otworzę: auto jedzie"
        BlockReason.DriveModeSpeedUnknown -> "Tego trybu jazdy nie włączę, bo nie znam prędkości"
        is BlockReason.DriveModeSpeed -> "Ten tryb jazdy włączę tylko do $TERRAIN_LIMIT kilometrów na godzinę"
    }

    private fun uk(reason: BlockReason): String = when (reason) {
        BlockReason.SpeedUnknown -> "Не відчиню, бо не знаю швидкості"
        is BlockReason.SunroofSpeed -> "Люк не відчиню на швидкості понад $ROOF_LIMIT кілометрів на годину"
        is BlockReason.WindowsSpeed -> "Вікна не відчиню на швидкості понад $WINDOW_LIMIT кілометрів на годину"
        BlockReason.UnlockSpeedUnknown -> "Двері не розблокую, бо не знаю швидкості"
        is BlockReason.UnlockSpeed -> "Двері не розблокую на швидкості понад $UNLOCK_LIMIT кілометрів на годину"
        BlockReason.Forbidden -> "Цю команду мені не можна виконувати"
        BlockReason.FrunkSpeedUnknown -> "Передній багажник не відчиню, бо не знаю швидкості"
        is BlockReason.FrunkMoving -> "Передній багажник не відчиню: авто їде"
        BlockReason.TrunkSpeedUnknown -> "Багажник не відчиню, бо не знаю швидкості"
        is BlockReason.TrunkMoving -> "Багажник не відчиню: авто їде"
        BlockReason.DriveModeSpeedUnknown -> "Цей режим руху не увімкну, бо не знаю швидкості"
        is BlockReason.DriveModeSpeed -> "Цей режим руху увімкну лише до $TERRAIN_LIMIT кілометрів на годину"
    }
}
