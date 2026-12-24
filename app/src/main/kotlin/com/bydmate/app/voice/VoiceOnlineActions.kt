package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorChoice
import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.voice.session.SessionLabels
import org.json.JSONObject

/**
 * Turns the transport, music, navigation-search and YouTube results into the dispatcher action
 * that runs them, or says which app is missing. Reads the app choices from prefs `voice`; for
 * PL/UK an unset choice takes the language default and a chosen app that is not installed is
 * reported, never swapped for another one. Needs the internet for everything but [ParseResult.Media].
 */
internal class VoiceOnlineActions(private val context: Context) {

    sealed interface Plan {
        /** [failureText]: said instead of the dispatcher's reason when the action fails. */
        class Run(
            val action: ActionDef,
            val label: String,
            val closeSession: Boolean = false,
            val failureText: String? = null,
        ) : Plan

        /** No launcher app, or several, match the spoken [name]. */
        class NotFound(val name: String, val label: String) : Plan

        /** The app to close is a part of the car's own system. */
        class CarPart(val label: String) : Plan

        /** [app] is not installed ([VoiceLangPack.appNotInstalled]). */
        class Missing(val app: String, val label: String) : Plan

        /** A query needs a music app that can search; the active session cannot. */
        class ChooseMusicApp(val label: String) : Plan
    }

    private val prefs get() = context.getSharedPreferences(RouteNavigatorUris.PREFS_NAME, Context.MODE_PRIVATE)

    private val apps by lazy { VoiceAppActions(context) }

    private fun installed(pkg: String): Boolean = context.packageManager.getLaunchIntentForPackage(pkg) != null

    fun plan(result: ParseResult, language: VoiceLanguage): Plan? = when (result) {
        is ParseResult.Media -> media(result.key)
        ParseResult.Music -> music(null, null, language)
        is ParseResult.PlayMusic -> music(result.query, result.app, language)
        is ParseResult.NavigateSearch -> navigate(result.query, result.go, language)
        is ParseResult.YouTube -> youtube(result.query)
        is ParseResult.AppLaunch -> apps.launch(result.name)
        is ParseResult.CloseApp -> apps.close(result.name)
        is ParseResult.AppInstall -> apps.install(result.query, language)
        is ParseResult.AppAction -> Plan.Run(result.action, "app_action=${result.action.kind}")
        else -> null
    }

    private fun media(key: String): Plan {
        val payload = when (key) {
            "toggle" -> "play_pause"
            "prev" -> "previous"
            else -> key
        }
        return Plan.Run(ActionDef(command = "", displayName = key, kind = "media_key", payload = payload), "media_key=$key")
    }

    private fun music(query: String?, named: String?, language: VoiceLanguage): Plan {
        if (!language.localOnly) {
            val action = ActionDef(command = "", displayName = SessionLabels.music(language), kind = "yandex_music",
                payload = JSONObject().put("mode", "mybeat").toString())
            return Plan.Run(action, "yandex_music=mybeat", closeSession = true)
        }
        val app = named ?: MusicApps.chosen(prefs.getString(MusicApps.KEY_MUSIC_APP, null))
            ?: MusicApps.localDefault(::installed)
        val label = "music_app=$app"
        return when (app) {
            MusicApps.ACTIVE -> if (query == null) {
                Plan.Run(ActionDef(command = "", displayName = SessionLabels.music(language), kind = "media_key", payload = "play"), label)
            } else {
                Plan.ChooseMusicApp(label)
            }
            MusicApps.YANDEX -> yandexMusic(query, label, language)
            else -> {
                val pkg = requireNotNull(MusicApps.packageOf(app))
                if (!installed(pkg)) return Plan.Missing(app, label)
                val payload = JSONObject().put("app", app).apply { query?.let { put("query", it) } }
                Plan.Run(ActionDef(command = "", displayName = SessionLabels.music(language), kind = "music_app", payload = payload.toString()),
                    label, closeSession = true)
            }
        }
    }

    private fun yandexMusic(query: String?, label: String, language: VoiceLanguage): Plan {
        val payload = JSONObject().put("mode", if (query == null) "mybeat" else "search")
            .apply { query?.let { put("query", it) } }
        return Plan.Run(ActionDef(command = "", displayName = SessionLabels.music(language), kind = "yandex_music", payload = payload.toString()),
            label, closeSession = true)
    }

    /** The navigator for [language]: the chosen one, or for PL/UK the default; null when it is not installed. */
    private fun navigatorOrNull(language: VoiceLanguage): String? {
        val navigator = effectiveNavigator(language)
        return navigator.takeIf { !language.localOnly || RouteNavigatorChoice.isInstalled(it, ::installed) }
    }

    private fun effectiveNavigator(language: VoiceLanguage): String = RouteNavigatorChoice.effective(
        prefs.getString(RouteNavigatorUris.KEY_ROUTE_NAVIGATOR, null), language.localOnly, ::installed,
    )

    private fun navigate(query: String, go: Boolean, language: VoiceLanguage): Plan {
        val navigator = navigatorOrNull(language)
            ?: return Plan.Missing(effectiveNavigator(language), "navigate_search")
        val payload = JSONObject().put("query", query).put("navigator", navigator).apply { if (go) put("go", true) }
        return Plan.Run(ActionDef(command = "", displayName = SessionLabels.navigation(language), kind = "navigate", payload = payload.toString()),
            "navigate_search=$navigator")
    }

    private fun youtube(query: String): Plan {
        if (ActionDispatcher.YOUTUBE_PACKAGES.none(::installed)) return Plan.Missing("youtube", "youtube")
        return Plan.Run(ActionDef(command = "", displayName = "YouTube", kind = "youtube",
            payload = JSONObject().put("query", query).toString()), "youtube")
    }
}
