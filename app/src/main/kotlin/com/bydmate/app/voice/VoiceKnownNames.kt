package com.bydmate.app.voice

import android.content.Context
import com.bydmate.app.data.local.dao.RuleDao
import com.bydmate.app.data.repository.PlaceRepository
import com.bydmate.app.voice.free.KnownNames
import com.bydmate.app.voice.run.readOrNull
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The names the driver gave or installed: saved places, enabled automations and launcher apps. Kept
 *  between conversations; [refresh] reads them again and lets the recognizer hear them. */
@Singleton
class VoiceKnownNames @Inject constructor(
    private val places: PlaceRepository,
    private val rules: RuleDao,
    @ApplicationContext private val context: Context,
    private val hotwords: AsrHotwords,
) {
    private val _names = MutableStateFlow(KnownNames.NONE)
    val names: StateFlow<KnownNames> = _names.asStateFlow()

    /** A list that cannot be read keeps its last names. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val last = _names.value
        val fresh = KnownNames(
            places = readOr(last.places) { places.getAllSnapshot().map { it.name } },
            rules = readOr(last.rules) { rules.getEnabled().map { it.name } },
            apps = readOr(last.apps) { LauncherApps.query(context).map { it.first } },
        )
        _names.value = fresh
        hotwords.setNames(fresh.rules + fresh.places + fresh.apps)
    }

    private suspend fun readOr(last: List<String>, read: suspend () -> List<String>): List<String> =
        readOrNull(read)?.map(String::trim)?.filter(String::isNotEmpty)?.distinct() ?: last
}
