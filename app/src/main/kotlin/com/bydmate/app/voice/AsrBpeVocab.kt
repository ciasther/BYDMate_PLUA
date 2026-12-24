package com.bydmate.app.voice

import java.io.File
import java.io.FileOutputStream

private const val BPE_VOCAB_RESOURCE = "voice/parakeet_bpe.vocab"
private const val BPE_VOCAB_FILE = "bpe.vocab"

/**
 * Puts the Parakeet word-piece vocabulary into [dir] (sherpa-onnx only takes a path) and returns its
 * path. Null when that failed: the library ends the whole process when given a bad path.
 */
internal fun installBpeVocab(dir: File): String? = runCatching {
    val bytes = AsrHotwords::class.java.classLoader?.getResourceAsStream(BPE_VOCAB_RESOURCE)
        ?.use { it.readBytes() }
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    val target = File(dir, BPE_VOCAB_FILE)
    // Compared, not only looked for: a file damaged by a power cut is written again.
    if (!target.isFile || !target.readBytes().contentEquals(bytes)) {
        val tmp = File(dir, "$BPE_VOCAB_FILE.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.fd.sync()
        }
        check(tmp.renameTo(target)) { "failed to publish ${target.name}" }
    }
    target.absolutePath
}.getOrNull()
