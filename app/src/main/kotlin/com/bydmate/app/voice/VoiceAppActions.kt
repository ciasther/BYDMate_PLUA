package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.data.automation.StoreSearchAction
import com.bydmate.app.data.local.entity.ActionDef
import org.json.JSONObject

/**
 * "uruchom <app>" and "zainstaluj <app>": the app named in the phrase is matched against the launcher
 * ([LauncherApps]) and started through the dispatcher's `app_launch`; an install request only opens the
 * store's search. A name that matches nothing or several apps is refused, never guessed.
 */
internal class VoiceAppActions(private val context: Context) {

    fun launch(name: String): VoiceOnlineActions.Plan {
        val label = "app_launch"
        val apps = runCatching { LauncherApps.query(context) }.getOrNull()
            ?: return VoiceOnlineActions.Plan.NotFound(name, label)
        val key = VoiceText.searchKey(name)
        if (key.length < MIN_NAME_LENGTH) return VoiceOnlineActions.Plan.NotFound(name, label)
        val match = LauncherApps.match(apps, name, SPOKEN_ALIASES[key])
        if (match !is LauncherApps.Match.Found) return VoiceOnlineActions.Plan.NotFound(name, label)
        val (appLabel, pkg) = match.app
        val action = ActionDef(command = "", displayName = appLabel, kind = "app_launch",
            payload = JSONObject().put("packageName", pkg).toString())
        return VoiceOnlineActions.Plan.Run(action, "app_launch=$pkg")
    }

    fun install(query: String, language: VoiceLanguage): VoiceOnlineActions.Plan {
        val action = ActionDef(command = "", displayName = "Store", kind = StoreSearchAction.KIND,
            payload = JSONObject().put("query", query).toString())
        return VoiceOnlineActions.Plan.Run(action, "store_search", failureText = VoiceRefusalText.noStore(language))
    }

    private companion object {
        const val MIN_NAME_LENGTH = 3

        fun aliases(packages: List<String>, vararg spoken: String): Map<String, List<String>> =
            spoken.associate { VoiceText.searchKey(it) to packages }

        val SPOKEN_ALIASES: Map<String, List<String>> =
            aliases(listOf(RouteNavigatorUris.GMAPS_PACKAGE), "google mapy", "mapy google", "гугл карти") +
                aliases(ActionDispatcher.YOUTUBE_PACKAGES, "jutub", "ютуб") +
                aliases(listOfNotNull(MusicApps.packageOf(MusicApps.SPOTIFY)), "spotifaj", "спотіфай", "спотифай") +
                aliases(listOf(RouteNavigatorUris.WAZE_PACKAGE), "łejz", "lejz", "вейз") +
                aliases(listOf(StoreSearchAction.AURORA_PACKAGE), "sklep", "магазин")
    }
}
