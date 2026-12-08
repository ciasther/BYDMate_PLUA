package com.bydmate.app.voice

enum class AsrModelKind { CTC, CANARY, TRANSDUCER }

/**
 * On-device speech-recognition model descriptor (sherpa-onnx nemo-ctc, Canary or transducer archive).
 * Each spec unpacks into `filesDir/asr/<dirName>` and shares `filesDir/asr/silero_vad.onnx`.
 */
@Suppress("LongParameterList")
data class AsrModelSpec(
    val id: String,
    val dirName: String,
    val url: String,
    val archiveBytes: Long,
    val archiveSha256: String?,
    val sizeMb: Int,
    val requiredFreeBytes: Long,
    val kind: AsrModelKind = AsrModelKind.CTC,
) {
    companion object {
        val GIGAAM_V3_RU = AsrModelSpec(
            id = "gigaam-v3-ru",
            dirName = "gigaam-v3-ru",
            url = GigaAmModelManager.MODEL_URL,
            archiveBytes = GigaAmModelManager.MODEL_ARCHIVE_BYTES,
            archiveSha256 = null,
            sizeMb = 226,
            requiredFreeBytes = GigaAmModelManager.REQUIRED_FREE_BYTES,
        )

        val GIGAAM_V4_RU_EN = AsrModelSpec(
            id = "gigaam-v4-ru-en",
            dirName = "gigaam-v4-ru-en",
            url = "https://github.com/AndyShaman/BYDMate/releases/download/asr-gigaam-v4/" +
                "sherpa-onnx-nemo-ctc-gigaam-v4-ru-en-int8.tar.bz2",
            archiveBytes = 160_261_337L,
            archiveSha256 = "6191bd6a3f666b4cdeb449d7629b08875de0aaf40afd512426fc27a31b3d064e",
            sizeMb = 153,
            requiredFreeBytes = 450L * 1024 * 1024,
        )

        val CANARY_ES = AsrModelSpec(
            id = "canary-es",
            dirName = "canary-es",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-canary-180m-flash-en-es-de-fr-int8.tar.bz2",
            archiveBytes = 153_692_328L,
            archiveSha256 = "7a38ed8b13f014ad632b09ff8d22e0c6f1359dd046af9235d281dfae841b9ab9",
            sizeMb = 147,
            requiredFreeBytes = 380L * 1024 * 1024,
            kind = AsrModelKind.CANARY,
        )

        val PARAKEET_V3_PL_UK = AsrModelSpec(
            id = "parakeet-tdt-v3",
            dirName = "parakeet-tdt-v3",
            url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/" +
                "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2",
            archiveBytes = 487_211_443L,
            archiveSha256 = "1495e91b59d7fc53ddca91f3431758ec99f8fa253fdb0e1e851be0f72b14b0f9",
            sizeMb = 640,
            requiredFreeBytes = 1_400L * 1024 * 1024,
            kind = AsrModelKind.TRANSDUCER,
        )

        val ALL: List<AsrModelSpec> = listOf(GIGAAM_V3_RU, GIGAAM_V4_RU_EN, CANARY_ES, PARAKEET_V3_PL_UK)

        fun byId(id: String?): AsrModelSpec? = ALL.firstOrNull { it.id == id }

        /** Target recognition model for [language], or null when [language] uses cloud transcription. */
        fun forLanguage(language: VoiceLanguage): AsrModelSpec? = when (language) {
            VoiceLanguage.RU, VoiceLanguage.EN -> GIGAAM_V4_RU_EN
            VoiceLanguage.ES -> CANARY_ES
            VoiceLanguage.PL, VoiceLanguage.UK -> PARAKEET_V3_PL_UK
            else -> null
        }

        /**
         * Recognition model to run for [language] given what is ready on disk:
         * Russian runs v4 once ready, keeps running an existing v3 install until v4 arrives,
         * and otherwise targets v4. Every other language runs [forLanguage].
         */
        fun runnableForLanguage(
            language: VoiceLanguage,
            isReady: (AsrModelSpec) -> Boolean,
        ): AsrModelSpec? {
            val target = forLanguage(language) ?: return null
            if (language == VoiceLanguage.RU && !isReady(target) && isReady(GIGAAM_V3_RU)) {
                return GIGAAM_V3_RU
            }
            return target
        }
    }
}
