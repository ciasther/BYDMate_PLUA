package com.bydmate.app.voice.answers

import com.bydmate.app.voice.VehicleQuestion
import com.bydmate.app.voice.VehicleQuestionStatus
import kotlin.math.roundToInt

/** Inflected numbers of the Polish and Ukrainian answers. */
internal object AnswerWords {

    /** [n] with the noun; the Polish "2, 3, 4" and Ukrainian "21" follow their own rules. */
    fun count(n: Int, forms: Triple<String, String, String>, uk: Boolean): String = "$n " + noun(n, forms, uk)

    /** The noun alone, in the form [n] takes. */
    fun noun(n: Int, forms: Triple<String, String, String>, uk: Boolean): String {
        val (one, few, many) = forms
        return if (uk) VehicleQuestion.plural(n, one, few, many) else VehicleQuestion.plPlural(n, one, few, many)
    }

    fun km(n: Int, uk: Boolean): String = count(n, if (uk) KM_UK else KM_PL, uk)

    fun meters(n: Int, uk: Boolean): String = count(n, if (uk) M_UK else M_PL, uk)

    /** Whole kilometres from 10 up, tenths below. */
    fun distance(km: Double, uk: Boolean): String {
        val whole = km.roundToInt()
        val tenths = VehicleQuestionStatus.decimal(km)
        return if (km >= 10 || tenths == "$whole,0") km(whole, uk) else tenths + if (uk) " кілометра" else " kilometra"
    }

    fun degrees(t: Int, uk: Boolean): String = if (uk) VehicleQuestion.ukDegrees(t) else VehicleQuestion.plDegrees(t)

    fun percent(n: Int, uk: Boolean): String =
        if (uk) "$n ${VehicleQuestion.plural(n, "відсоток", "відсотки", "відсотків")}" else "$n procent"

    fun perHundred(kwhPer100: Double, uk: Boolean): String = VehicleQuestionStatus.decimal(kwhPer100) +
        if (uk) " кіловат-години на 100 кілометрів" else " kilowatogodziny na 100 kilometrów"

    private val KM_PL = Triple("kilometr", "kilometry", "kilometrów")
    private val KM_UK = Triple("кілометр", "кілометри", "кілометрів")
    private val M_PL = Triple("metr", "metry", "metrów")
    private val M_UK = Triple("метр", "метри", "метрів")
}
