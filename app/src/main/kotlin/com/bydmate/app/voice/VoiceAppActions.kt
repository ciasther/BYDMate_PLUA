package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.MusicApps
import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.data.automation.StoreSearchAction
import com.bydmate.app.data.local.entity.ActionDef
import org.json.JSONObject

/**
 * "uruchom <app>", "zamknij <app>" and "zainstaluj <app>": the app named in the phrase is matched against the launcher
 * ([LauncherApps]) and started or closed through the dispatcher's `app_launch` and `app_close`; an install request only opens the
 * store's search. A name that matches nothing or several apps is refused, never guessed.
 */
internal class VoiceAppActions(private val context: Context) {

    fun launch(name: String): VoiceOnlineActions.Plan = onApp(name, "app_launch")

    fun close(name: String): VoiceOnlineActions.Plan = onApp(name, CLOSE)

    private fun onApp(name: String, kind: String): VoiceOnlineActions.Plan {
        val apps = runCatching { LauncherApps.query(context) }.getOrNull()
            ?: return VoiceOnlineActions.Plan.NotFound(name, kind)
        val key = VoiceText.searchKey(name)
        if (key.length < MIN_NAME_LENGTH) return VoiceOnlineActions.Plan.NotFound(name, kind)
        val match = LauncherApps.match(apps, name, SPOKEN_ALIASES[key])
        if (match !is LauncherApps.Match.Found) return VoiceOnlineActions.Plan.NotFound(name, kind)
        val (appLabel, pkg) = match.app
        if (kind == CLOSE && isCarPart(pkg)) return VoiceOnlineActions.Plan.CarPart("$kind=$pkg")
        val action = ActionDef(command = "", displayName = appLabel, kind = kind,
            payload = JSONObject().put("packageName", pkg).toString())
        return VoiceOnlineActions.Plan.Run(action, "$kind=$pkg")
    }

    fun install(query: String, language: VoiceLanguage): VoiceOnlineActions.Plan {
        val action = ActionDef(command = "", displayName = "Store", kind = StoreSearchAction.KIND,
            payload = JSONObject().put("query", query).toString())
        return VoiceOnlineActions.Plan.Run(action, "store_search", failureText = VoiceRefusalText.noStore(language))
    }

    private companion object {
        const val MIN_NAME_LENGTH = 3
        const val CLOSE = "app_close"

        /** The car's own apps and the system's: the phone, the settings, the system screen. */
        val CAR_PACKAGES = listOf("com.byd.", "com.android.")
        val CLOSABLE = setOf("com.android.chrome", "com.android.vending")

        fun isCarPart(pkg: String): Boolean = pkg !in CLOSABLE && CAR_PACKAGES.any(pkg::startsWith)

        fun aliases(packages: List<String>, vararg spoken: String): Map<String, List<String>> =
            spoken.associate { VoiceText.searchKey(it) to packages }

        /** The car's own apps, their packages under [known] in the agent's list. */
        fun stock(known: String, vararg spoken: String) = aliases(AgentTools.APP_ALIASES.getValue(known), *spoken)

        val STOCK_ALIASES: Map<String, List<String>> =
            stock("камера", "kamera", "kamera cofania", "kamera 360", "kamery", "камера", "камера заднього виду", "камера 360", "камери") +
                stock("видеорегистратор", "rejestrator", "wideorejestrator", "реєстратор", "відеореєстратор") +
                stock("настройки машины", "ustawienia auta", "ustawienia samochodu",
                    "налаштування авто", "налаштування машини", "налаштування автомобіля") +
                stock("файлы", "pliki", "menedżer plików", "файли", "файловий менеджер") +
                stock("браузер", "przeglądarka", "браузер") +
                stock("телефон", "telefon", "połączenia", "телефон", "дзвінки") +
                stock("плеер", "odtwarzacz", "плеєр") +
                stock("режимы вождения", "tryby jazdy", "режими їзди")

        val SPOKEN_ALIASES: Map<String, List<String>> =
            aliases(listOf(RouteNavigatorUris.GMAPS_PACKAGE), "google mapy", "mapy google", "гугл карти") +
                aliases(ActionDispatcher.YOUTUBE_PACKAGES, "jutub", "ютуб") +
                aliases(listOfNotNull(MusicApps.packageOf(MusicApps.SPOTIFY)), "spotifaj", "спотіфай", "спотифай") +
                aliases(listOf(RouteNavigatorUris.WAZE_PACKAGE), "łejz", "lejz", "вейз") +
                aliases(listOf(StoreSearchAction.AURORA_PACKAGE), "sklep", "магазин") +
                STOCK_ALIASES
    }
}
