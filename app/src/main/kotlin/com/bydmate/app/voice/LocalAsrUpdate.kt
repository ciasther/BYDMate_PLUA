package com.bydmate.app.voice

import android.util.Log
import kotlinx.coroutines.Job

/**
 * Replaces an installed older recognition model with its successor in the background. The old one
 * keeps working meanwhile, a failure is not shown, and the next session start tries again.
 */
internal class LocalAsrUpdate(
    private val manager: (AsrModelSpec) -> GigaAmModelManager,
    private val downloads: Downloads,
    private val unmetered: () -> Boolean,
) {
    interface Downloads {
        /** Starts the download of [spec] or returns the running one; it stops once [mayGoOn] is false. */
        fun start(spec: AsrModelSpec, mayGoOn: () -> Boolean = { true }): Job
        fun delete(spec: AsrModelSpec)
    }

    suspend fun run() {
        updateParakeet()
        updateRussian()
    }

    /** 640 MB, so only on a network without a data limit; elsewhere the button in the settings remains. */
    private fun updateParakeet() {
        val old = manager(AsrModelSpec.PARAKEET_V3_PL_UK)
        val new = manager(AsrModelSpec.PARAKEET_V3_FP_PL_UK)
        if (new.isReady() || !old.isReady() || !unmetered()) return
        Log.i(TAG, "update pl/uk asr: start")
        downloads.start(AsrModelSpec.PARAKEET_V3_FP_PL_UK, unmetered)
    }

    /**
     * GigaAM v3 to v4:
     * - v4 already ready: deletes leftover v3 files (keeping shared VAD) only once v4 has loaded
     *   successfully in native code, so a corrupt v4 unpack can still fall back to v3.
     * - v3 ready and v4 missing: downloads v4 silently and leaves v3 on disk until the next
     *   session start sees v4 loaded ok.
     */
    private suspend fun updateRussian() {
        val v3 = manager(AsrModelSpec.GIGAAM_V3_RU)
        val v4 = manager(AsrModelSpec.GIGAAM_V4_RU_EN)
        when {
            v4.isReady() -> when {
                v4.hasLoadedOk() && v3.hasFilesOnDisk() -> {
                    Log.i(TAG, "migrate ru asr: v4 loaded ok, deleting leftover v3")
                    downloads.delete(AsrModelSpec.GIGAAM_V3_RU)
                }
                v3.hasFilesOnDisk() ->
                    Log.i(TAG, "migrate ru asr: v4 ready but not loaded ok yet, keeping v3")
                else ->
                    Log.d(TAG, "migrate ru asr: v4 ready, no v3 on disk")
            }
            v3.isReady() -> {
                Log.i(TAG, "migrate ru asr: start v3 -> v4")
                downloads.start(AsrModelSpec.GIGAAM_V4_RU_EN).join()
                if (v4.isReady()) {
                    Log.i(TAG, "migrate ru asr: v4 downloaded, keeping v3 until first load")
                } else {
                    Log.w(TAG, "migrate ru asr: failed, keeping v3")
                }
            }
            else -> Log.d(TAG, "migrate ru asr: skip (neither v3 nor v4 ready)")
        }
    }

    private companion object {
        const val TAG = "VoiceModelDownloads"
    }
}
