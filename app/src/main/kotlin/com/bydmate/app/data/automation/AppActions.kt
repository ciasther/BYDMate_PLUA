package com.bydmate.app.data.automation

import com.bydmate.app.data.local.entity.ActionDef

/** The one builder of the app-level actions (no vehicle command) shared by the agent and the local voice. */
internal object AppActions {

    fun goHome() = ActionDef(command = "", displayName = "Домой", kind = "go_home")

    fun goBack() = ActionDef(command = "", displayName = "Назад", kind = "go_back")

    fun sentry(on: Boolean) = ActionDef(command = "sentry",
        displayName = if (on) "Включить охрану" else "Выключить охрану",
        kind = "sentry", payload = if (on) "1" else "0")

    fun hotspot(on: Boolean) = ActionDef(command = "hotspot",
        displayName = if (on) "Включить точку доступа" else "Выключить точку доступа",
        kind = "hotspot", payload = if (on) "1" else "0")

    fun screen(on: Boolean) = ActionDef(command = "screen",
        displayName = if (on) "Включить экран" else "Выключить экран",
        kind = "screen", payload = if (on) "1" else "0")

    fun clusterProjection(on: Boolean) = ActionDef(command = "cluster_projection",
        displayName = "Вывод на приборку", kind = "cluster_projection", payload = if (on) "1" else "0")

    fun splitScreenClose() = ActionDef(command = "", displayName = "Закрыть разделённый экран",
        kind = "split_screen_close", payload = null)

    fun splitScreenToggle() = ActionDef(command = "", displayName = "Переключить разделённый экран",
        kind = "split_screen_toggle", payload = null)

    /** The actions the local voice starts, by dictionary id; a split screen only closes or restores the last pair. */
    fun voice(id: String): ActionDef? = when (id) {
        "sentry_on" -> sentry(true)
        "sentry_off" -> sentry(false)
        "screen_on" -> screen(true)
        "screen_off" -> screen(false)
        "split_toggle" -> splitScreenToggle()
        "split_close" -> splitScreenClose()
        "hotspot_on" -> hotspot(true)
        "hotspot_off" -> hotspot(false)
        "cluster_on" -> clusterProjection(true)
        "cluster_off" -> clusterProjection(false)
        "go_home" -> goHome()
        "go_back" -> goBack()
        else -> null
    }
}
