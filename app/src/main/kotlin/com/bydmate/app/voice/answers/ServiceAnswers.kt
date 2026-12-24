package com.bydmate.app.voice.answers

import com.bydmate.app.data.autoservice.Pm25
import com.bydmate.app.data.carstatus.CarServiceStatus

/** Faults, the service countdown and the cabin air. */
internal object ServiceAnswers {

    /** [scanCodes]: active codes of the last saved scan, used only when the car gives no count of its own. */
    fun faults(status: CarServiceStatus?, scanCodes: Int?, uk: Boolean): String? {
        val n = status?.faults
        return when {
            n == 0 -> if (uk) "Авто не повідомляє про несправності." else "Auto nie zgłasza usterek."
            n != null && uk -> "Авто повідомляє: ${AnswerWords.count(n, FAULTS_UK, true)}."
            n != null -> "Auto zgłasza ${AnswerWords.count(n, FAULTS_PL, false)}."
            scanCodes == null -> null
            scanCodes == 0 -> if (uk) "Остання перевірка не показала активних несправностей." else "Ostatnie sprawdzenie nie pokazało aktywnych usterek."
            uk -> "Остання перевірка: ${AnswerWords.count(scanCodes, FAULTS_UK, true)}."
            else -> "Ostatnie sprawdzenie pokazało ${AnswerWords.count(scanCodes, FAULTS_PL, false)}."
        }
    }

    fun service(status: CarServiceStatus?, uk: Boolean): String? {
        val km = status?.kmLeft
        val days = status?.daysLeft
        if (km == null && days == null) return null
        if (km == 0 || days == 0) return if (uk) "Уже час на технічне обслуговування." else "Przegląd jest już potrzebny."
        val parts = listOfNotNull(
            km?.let { AnswerWords.km(it, uk) },
            days?.let { AnswerWords.count(it, if (uk) DAYS_UK else DAYS_PL, uk) },
        )
        return (if (uk) "До технічного обслуговування: " else "Do przeglądu: ") + parts.joinToString(if (uk) " або " else " lub ") + "."
    }

    /** The service only once it is near, for the car report. */
    fun serviceSoon(status: CarServiceStatus?, uk: Boolean): String? = service(status, uk)
        ?.takeIf { (status?.kmLeft ?: Int.MAX_VALUE) <= SOON_KM || (status?.daysLeft ?: Int.MAX_VALUE) <= SOON_DAYS }

    /** The verdict is the sensor's own grade (1 excellent .. 6 serious); without a cabin grade only the figures are said. */
    fun air(pm: Pm25?, uk: Boolean): String? =
        listOfNotNull(airGrade(pm?.levelIn, uk), airFigures(pm, uk)).takeIf { it.isNotEmpty() }?.joinToString(" ")

    private fun airGrade(level: Int?, uk: Boolean): String? = when (level) {
        1, 2 -> if (uk) "Повітря в салоні чисте." else "Powietrze w kabinie jest czyste."
        3, 4 -> if (uk) "Повітря в салоні посереднє." else "Powietrze w kabinie jest przeciętne."
        5, 6 -> if (uk) "Повітря в салоні забруднене." else "Powietrze w kabinie jest zanieczyszczone."
        else -> null
    }

    /** One noun for both figures: it agrees with the last one said. */
    private fun airFigures(pm: Pm25?, uk: Boolean): String? {
        val last = pm?.let { it.outside ?: it.inside } ?: return null
        val unit = AnswerWords.noun(last, if (uk) MICROGRAMS_UK else MICROGRAMS_PL, uk)
        val said = listOfNotNull(
            pm?.inside?.let { if (uk) "у салоні $it" else "w kabinie $it" },
            pm?.outside?.let { if (uk) "надворі $it" else "na zewnątrz $it" },
        ).joinToString(", ")
        return if (uk) "Пил PM2,5: $said $unit на кубічний метр." else "Pył PM2,5: $said $unit na metr sześcienny."
    }

    private const val SOON_KM = 1000
    private const val SOON_DAYS = 30
    private val FAULTS_PL = Triple("usterkę", "usterki", "usterek")
    private val FAULTS_UK = Triple("несправність", "несправності", "несправностей")
    private val MICROGRAMS_PL = Triple("mikrogram", "mikrogramy", "mikrogramów")
    private val MICROGRAMS_UK = Triple("мікрограм", "мікрограми", "мікрограмів")
    private val DAYS_PL = Triple("dzień", "dni", "dni")
    private val DAYS_UK = Triple("день", "дні", "днів")
}
