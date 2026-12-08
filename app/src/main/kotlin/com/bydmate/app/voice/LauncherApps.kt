package com.bydmate.app.voice

import android.content.Context
import android.content.Intent

/** The one owner of "which launcher app does this name mean", shared by the agent's launch_app and the voice commands. */
internal object LauncherApps {

    /** Launchable apps as label to package pairs. */
    fun query(context: Context): List<Pair<String, String>> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0).map {
            it.loadLabel(pm).toString() to it.activityInfo.packageName
        }
    }

    sealed interface Match {
        data class Found(val app: Pair<String, String>) : Match
        data object None : Match
        data class Ambiguous(val apps: List<Pair<String, String>>) : Match
    }

    /** [candidates]: packages an alias names, in priority order; the first one installed wins. Otherwise a label
     *  equal to [name], else labels with a word starting with it; several of those are [Match.Ambiguous], never a guess. */
    fun match(apps: List<Pair<String, String>>, name: String, candidates: List<String>? = null): Match {
        candidates?.firstNotNullOfOrNull { pkg -> apps.firstOrNull { it.second == pkg } }?.let { return Match.Found(it) }
        val needle = VoiceText.searchKey(name)
        if (needle.isEmpty()) return Match.None
        val exact = apps.filter { VoiceText.searchKey(it.first) == needle }
        val hits = exact.ifEmpty { apps.filter { startsAWord(VoiceText.searchKey(it.first), needle) } }
        return when (hits.size) {
            0 -> Match.None
            1 -> Match.Found(hits.single())
            else -> Match.Ambiguous(hits)
        }
    }

    private fun startsAWord(label: String, needle: String): Boolean =
        label.startsWith(needle) || label.contains(" $needle")
}
