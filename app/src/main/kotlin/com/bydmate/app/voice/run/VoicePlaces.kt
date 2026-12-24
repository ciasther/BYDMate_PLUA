package com.bydmate.app.voice.run

import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.local.entity.PlaceEntity
import com.bydmate.app.data.repository.PlaceRepository
import javax.inject.Inject
import javax.inject.Singleton

/** The driver's saved places as the PL/UK conversation uses them. Coordinates never leave this class but to the navigator. */
@Singleton
class VoicePlaces @Inject constructor(private val places: PlaceRepository, private val tools: AgentTools) {
    enum class Saved { DONE, NO_FIX, TOO_MANY, NAME_TOO_LONG, FAILED }

    sealed interface Route {
        data object Started : Route
        data object UnknownPlace : Route
        class Failed(val reason: String) : Route
    }

    suspend fun exists(name: String): Boolean = find(all().orEmpty(), name) != null

    /** [go]: the guidance starts; otherwise the route is only shown. */
    suspend fun route(name: String, go: Boolean): Route {
        val place = find(all().orEmpty(), name) ?: return Route.UnknownPlace
        return tools.routeToPlace(place, go)?.let { Route.Failed(it) } ?: Route.Started
    }

    /** Saves where the car is now; a place called [name] is moved here and keeps its automations. */
    suspend fun save(name: String): Saved {
        if (name.length > MAX_NAME_CHARS) return Saved.NAME_TOO_LONG
        val fix = tools.gpsFixProvider()?.takeIf { it.ageMs <= MAX_FIX_AGE_MS } ?: return Saved.NO_FIX
        val saved = all() ?: return Saved.FAILED
        val old = find(saved, name)
        if (old == null && saved.size >= AgentTools.MAX_PLACES) return Saved.TOO_MANY
        val stored = readOrNull {
            if (old != null) places.update(old.copy(lat = fix.lat, lon = fix.lon))
            else places.insert(PlaceEntity(name = name, lat = fix.lat, lon = fix.lon, radiusM = RADIUS_M))
        }
        return if (stored == null) Saved.FAILED else Saved.DONE
    }

    private suspend fun all(): List<PlaceEntity>? = readOrNull { places.getAllSnapshot() }

    private fun find(places: List<PlaceEntity>, name: String): PlaceEntity? =
        places.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }

    private companion object {
        // Like a place created by the agent.
        const val MAX_NAME_CHARS = 40
        const val RADIUS_M = 100

        /** An older position may be far from where the car is now. */
        const val MAX_FIX_AGE_MS = 120_000L
    }
}
