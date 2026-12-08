package com.bydmate.app.voice

import com.bydmate.app.data.local.dao.ChargeDao
import com.bydmate.app.data.local.dao.TripDao
import com.bydmate.app.data.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Reads the trip and charge history for the history questions and says the answer; never throws except on cancellation. */
@Singleton
class VoiceHistory @Inject constructor(
    private val trips: TripDao,
    private val charges: ChargeDao,
    private val settings: SettingsRepository,
) {
    internal var clock: () -> Long = System::currentTimeMillis
    internal var zone: () -> ZoneId = { ZoneId.systemDefault() }

    suspend fun answer(question: VehicleQuestion, language: VoiceLanguage): String = try {
        val now = clock()
        val zoneId = zone()
        val from = VehicleQuestionHistory.periodStart(question, now, zoneId)
        val currency = settings.getCurrency().symbol
        if (question in TRIP_QUESTIONS) {
            val s = trips.getPeriodSummary(from, now)
            VehicleQuestionHistory.tripAnswer(question, TripTotals(s.totalKm, s.totalKwh, s.totalCost, s.tripCount), currency, language)
        } else {
            val last = if (question == VehicleQuestion.CHARGE_COST_MONTH) {
                null
            } else {
                charges.getByDateRange(0L, now).first().firstOrNull { it.status == "COMPLETED" }
                    ?.let { ChargeFacts(it.startTs, it.kwhCharged, it.cost) }
            }
            val month = if (question == VehicleQuestion.CHARGE_COST_MONTH) charges.getPeriodSummary(from, now).totalCost else 0.0
            VehicleQuestionHistory.chargeAnswer(
                question, last, month, currency,
                last?.let { VehicleQuestionHistory.daysBetween(it.startTs, now, zoneId) }, language,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        VehicleQuestionHistory.noData(language)
    }

    private companion object {
        val TRIP_QUESTIONS = setOf(
            VehicleQuestion.DISTANCE_TODAY, VehicleQuestion.DISTANCE_WEEK, VehicleQuestion.DISTANCE_MONTH,
            VehicleQuestion.TRIP_COST_MONTH,
        )
    }
}
