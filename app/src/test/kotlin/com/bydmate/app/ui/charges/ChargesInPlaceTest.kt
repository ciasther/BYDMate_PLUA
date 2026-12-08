package com.bydmate.app.ui.charges

import com.bydmate.app.data.local.entity.ChargeEntity
import com.bydmate.app.data.local.entity.PlaceEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChargesInPlaceTest {

    private val metresPerDegreeLat = 111_194.93
    private val place = PlaceEntity(id = 1, name = "Dom", lat = 53.9, lon = 27.5, radiusM = 50)

    private fun at(id: Long, metresNorth: Double?, lon: Double? = place.lon) = ChargeEntity(
        id = id,
        startTs = id,
        lat = metresNorth?.let { place.lat + it / metresPerDegreeLat },
        lon = if (metresNorth == null) null else lon,
    )

    @Test
    fun `no selected place keeps every charge including those without coordinates`() {
        val all = listOf(at(1, 0.0), at(2, null))
        assertSame(all, chargesInPlace(all, null))
    }

    @Test
    fun `just inside the radius belongs to the place and just outside does not`() {
        val result = chargesInPlace(listOf(at(1, 49.0), at(2, 51.0), at(3, 0.0), at(4, -49.0), at(5, -51.0)), place)
        assertEquals(listOf(1L, 3L, 4L), result.map { it.id })
    }

    @Test
    fun `a charge without coordinates belongs to no place`() {
        assertTrue(chargesInPlace(listOf(at(1, null)), place).isEmpty())
    }

    @Test
    fun `a charge with only one coordinate belongs to no place`() {
        val half = listOf(
            ChargeEntity(id = 1, startTs = 1, lat = place.lat, lon = null),
            ChargeEntity(id = 2, startTs = 2, lat = null, lon = place.lon),
        )
        assertTrue(chargesInPlace(half, place).isEmpty())
    }

    @Test
    fun `a zero coordinate is a real position not a missing one`() {
        val zero = PlaceEntity(id = 2, name = "Null island", lat = 0.0, lon = 0.0, radiusM = 50)
        val charges = listOf(ChargeEntity(id = 1, startTs = 1, lat = 0.0, lon = 0.0))
        assertEquals(1, chargesInPlace(charges, zero).size)
        assertTrue(chargesInPlace(charges, place).isEmpty())
    }

    @Test
    fun `east west distance uses longitude scaling`() {
        val metresPerDegreeLon = metresPerDegreeLat * Math.cos(Math.toRadians(place.lat))
        val inside = ChargeEntity(id = 1, startTs = 1, lat = place.lat, lon = place.lon + 49.0 / metresPerDegreeLon)
        val outside = ChargeEntity(id = 2, startTs = 2, lat = place.lat, lon = place.lon + 51.0 / metresPerDegreeLon)
        assertEquals(listOf(1L), chargesInPlace(listOf(inside, outside), place).map { it.id })
    }

    @Test
    fun `an empty list stays empty`() {
        assertTrue(chargesInPlace(emptyList(), place).isEmpty())
    }
}
