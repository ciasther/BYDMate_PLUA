package com.bydmate.app.voice.run

import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.VoiceRefusalText
import com.bydmate.app.voice.session.CommandTools
import com.bydmate.app.voice.session.SessionLabels
import org.json.JSONObject

/** Routes and saved places. The navigator is the one chosen for routes. */
internal class LocalGoals(
    private val actions: LocalActions,
    private val tools: CommandTools,
    val places: () -> VoicePlaces?,
) {
    /** The agent's own Home/Work route: the saved place first, then the navigator's own point. */
    suspend fun homeOrWork(to: ParseResult.Navigate, language: VoiceLanguage): Outcome {
        val label = "navigate=${to.shortcut}"
        val route = tools.agentTools().routeHomeWork(to.shortcut, to.go, language)
        val error = route.error ?: return Outcome.Done(label, to)
        return when {
            tools.navigator.forLocalRoutes() == null -> refused(label, VoiceOverlayText.noNavigator(language), error)
            route.viaPlace -> refused(label, VoiceOverlayText.routeFailed(language), error)
            route.addressMissing -> refused(label, VoiceOverlayText.addressNotFound(
                language, VoiceOverlayText.homeWorkPlaceName(language, to.shortcut) ?: route.placeName), error)
            // The action named its own reason (no accessibility, split restore).
            else -> refused(label, actions.refusals.failed(error, language).text, error)
        }
    }

    suspend fun openNavigator(language: VoiceLanguage): Outcome =
        navigator("app_launch", tools.navigator.forLocalRoutes(), ParseResult.OpenNavigator, language)

    /** Closes the map app that is open, which need not be the one for routes. */
    suspend fun closeNavigator(language: VoiceLanguage): Outcome {
        val installed = tools.navigator.allInstalled()
        // The first that is open or cannot be told about; in the latter case the one for routes is meant.
        val found = installed.firstNotNullOfOrNull { pkg ->
            when (actions.isRunning(pkg)) {
                true -> pkg
                false -> null
                null -> installed.first()
            }
        }
        if (found == null && installed.isNotEmpty()) return Outcome.Told("app_close=navigator", VoiceRefusalText.navigatorNotOpen(language))
        return navigator("app_close", found, ParseResult.CloseNavigator, language)
    }

    private suspend fun navigator(kind: String, app: String?, did: ParseResult, language: VoiceLanguage): Outcome {
        val pkg = app
            ?: return refused("$kind=navigator", VoiceOverlayText.noNavigator(language), "no navigator package installed")
        val action = ActionDef(command = "", displayName = SessionLabels.navigator(language), kind = kind,
            payload = JSONObject().put("packageName", pkg).toString())
        return actions.app(action, Outcome.Done("$kind=$pkg", did), language)
    }

    suspend fun place(to: ParseResult.Place, language: VoiceLanguage): Outcome =
        when (val route = places()?.route(to.name, to.go) ?: VoicePlaces.Route.UnknownPlace) {
            VoicePlaces.Route.Started -> Outcome.Done(PLACE, to)
            VoicePlaces.Route.UnknownPlace -> refused(PLACE, LocalNameTexts.unknownPlace(language, to.name), "no such place")
            is VoicePlaces.Route.Failed -> {
                val noApp = tools.navigator.forLocalRoutes() == null
                refused(PLACE, if (noApp) VoiceOverlayText.noNavigator(language) else VoiceOverlayText.routeFailed(language), route.reason)
            }
        }

    /** [replace]: the driver has agreed to move a place of this name here. */
    suspend fun save(place: ParseResult.SavePlace, replace: Boolean, language: VoiceLanguage): Outcome {
        val saved = places() ?: return refused(SAVE_PLACE, LocalNameTexts.notSaved(language, VoicePlaces.Saved.FAILED), "no places")
        if (!replace && saved.exists(place.name)) {
            return refused(SAVE_PLACE, LocalNameTexts.placeExists(language, place.name), "place exists")
        }
        val outcome = saved.save(place.name)
        if (outcome == VoicePlaces.Saved.DONE) return Outcome.Done(SAVE_PLACE, place)
        return refused(SAVE_PLACE, LocalNameTexts.notSaved(language, outcome), outcome.name.lowercase())
    }

    private fun refused(label: String, text: String, reason: String) =
        Outcome.Refused(label, text, VoiceRefusal.DISPATCH_FAILED, reason)

    private companion object {
        const val PLACE = "place"
        const val SAVE_PLACE = "save_place"
    }
}
