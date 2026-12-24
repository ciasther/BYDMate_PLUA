package com.bydmate.app.voice.answers

import com.bydmate.app.data.remote.DiParsData
import com.bydmate.app.voice.VehicleQuestion

/** Every question answered from the live snapshot alone, one topic after another. Pure. */
internal object SnapshotAnswers {
    fun answer(q: VehicleQuestion, d: DiParsData, uk: Boolean): String? =
        OpeningAnswers.answer(q, d, uk)
            ?: TireAnswers.answer(q, d, uk)
            ?: ComfortAnswers.answer(q, d, uk)
            ?: SeatAnswers.answer(q, d, uk)
            ?: DrivingAnswers.answer(q, d, uk)
}
