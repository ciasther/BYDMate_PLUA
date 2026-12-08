package com.bydmate.app.ui.charges

import com.bydmate.app.data.automation.PlaceGeometry
import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.local.entity.PlaceEntity

/** Charges inside [place]'s radius; null place keeps all. Charges without coordinates match no place. */
fun chargesInPlace(charges: List<ChargeEntity>, place: PlaceEntity?): List<ChargeEntity> {
    if (place == null) return charges
    return charges.filter {
        val lat = it.lat
        val lon = it.lon
        lat != null && lon != null && PlaceGeometry.isInside(lat, lon, place.lat, place.lon, place.radiusM)
    }
}
