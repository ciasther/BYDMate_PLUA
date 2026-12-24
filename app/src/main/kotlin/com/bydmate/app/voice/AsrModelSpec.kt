package com.bydmate.app.voice

enum class AsrModelKind { CTC, CANARY, TRANSDUCER }

/** One file of a model that is downloaded file by file. */
data class AsrModelFile(val name: String, val bytes: Long, val sha256: String)

/**
 * On-device speech-recognition model descriptor (sherpa-onnx nemo-ctc, Canary or transducer).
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
    /** When not empty the model is no archive: each file comes from [url] + its name, and a broken download goes on. */
    val files: List<AsrModelFile> = emptyList(),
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

        /** Only runs where it is already installed: its archive is gone from the address it came from. */
        val PARAKEET_V3_PL_UK = AsrModelSpec(
            id = "parakeet-tdt-v3",
            dirName = "parakeet-tdt-v3",
            url = "",
            archiveBytes = 0L,
            archiveSha256 = null,
            sizeMb = 640,
            requiredFreeBytes = 0L,
            kind = AsrModelKind.TRANSDUCER,
        )

        /** Same tokens as [PARAKEET_V3_PL_UK], a newer export that loses fewer words. The address names a revision, so it never changes. */
        val PARAKEET_V3_FP_PL_UK = fromFiles(
            id = "parakeet-tdt-v3-fp",
            url = "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/" +
                "47ae16ffe8296c615b38407145d645adf5f9e8c0/",
            files = listOf(
                AsrModelFile("encoder.int8.onnx", 653_312_901L, "269c3819b33395c9a85b68afa6378d76cb52ccb2f38cb9e657285c23e0a1ebe8"),
                AsrModelFile("decoder.int8.onnx", 11_845_274L, "0222a86147299d4dee90edf95b6d13827edb42ad8b7c9cf0b2582f030937c0b5"),
                AsrModelFile("joiner.int8.onnx", 6_355_277L, "cbd02f3696e9944970111fb439d9c3fd365a80374565f13f2b9c7007d253fc98"),
                AsrModelFile("tokens.txt", 93_939L, "d58544679ea4bc6ac563d1f545eb7d474bd6cfa467f0a6e2c1dc1c7d37e3c35d"),
            ),
            kind = AsrModelKind.TRANSDUCER,
        )

        val ALL: List<AsrModelSpec> =
            listOf(GIGAAM_V3_RU, GIGAAM_V4_RU_EN, CANARY_ES, PARAKEET_V3_PL_UK, PARAKEET_V3_FP_PL_UK)

        private fun fromFiles(id: String, url: String, files: List<AsrModelFile>, kind: AsrModelKind): AsrModelSpec {
            val bytes = files.sumOf { it.bytes }
            return AsrModelSpec(
                id = id,
                dirName = id,
                url = url,
                archiveBytes = bytes,
                archiveSha256 = null,
                sizeMb = (bytes / (1024 * 1024)).toInt(),
                requiredFreeBytes = bytes * 11 / 10,
                kind = kind,
                files = files,
            )
        }

        fun byId(id: String?): AsrModelSpec? = ALL.firstOrNull { it.id == id }

        /** Target recognition model for [language], or null when [language] uses cloud transcription. */
        fun forLanguage(language: VoiceLanguage): AsrModelSpec? = when (language) {
            VoiceLanguage.RU, VoiceLanguage.EN -> GIGAAM_V4_RU_EN
            VoiceLanguage.ES -> CANARY_ES
            VoiceLanguage.PL, VoiceLanguage.UK -> PARAKEET_V3_FP_PL_UK
            else -> null
        }

        /** The model [forLanguage] took over from; an existing install of it keeps working. */
        private fun previousForLanguage(language: VoiceLanguage): AsrModelSpec? = when (language) {
            VoiceLanguage.RU -> GIGAAM_V3_RU
            VoiceLanguage.PL, VoiceLanguage.UK -> PARAKEET_V3_PL_UK
            else -> null
        }

        /**
         * Recognition model to run for [language] given what is ready on disk:
         * [forLanguage] once ready, until then an existing install of the model it replaced,
         * and with neither on disk [forLanguage] again.
         */
        fun runnableForLanguage(
            language: VoiceLanguage,
            isReady: (AsrModelSpec) -> Boolean,
        ): AsrModelSpec? {
            val target = forLanguage(language) ?: return null
            if (isReady(target)) return target
            return previousForLanguage(language)?.takeIf(isReady) ?: target
        }
    }
}
