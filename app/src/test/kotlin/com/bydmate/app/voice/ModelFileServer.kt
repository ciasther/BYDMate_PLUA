package com.bydmate.app.voice

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import kotlin.random.Random

/** Stands in for the hosts of the PL/UA model files and the VAD: understands Range, and can cut or spoil a file. */
internal class ModelFileServer {
    val files: Map<String, ByteArray> = mapOf(
        "encoder.int8.onnx" to Random(1).nextBytes(400_000),
        "decoder.int8.onnx" to Random(2).nextBytes(50_000),
        "joiner.int8.onnx" to Random(3).nextBytes(40_000),
        "tokens.txt" to Random(4).nextBytes(10_000),
    )

    /** File name and Range header of every request, in order. */
    val requests = CopyOnWriteArrayList<Pair<String, String?>>()

    /** The network is gone once this many bytes of a file were sent; null = it works. */
    @Volatile var breakAt: Pair<String, Int>? = null

    /** Name of a file served with wrong bytes. */
    @Volatile var spoiled: String? = null

    /** Answers wait until this is opened: a test can see a download that has started. Open unless a test closes it. */
    @Volatile var gate = CountDownLatch(0)

    /** [AsrModelSpec.PARAKEET_V3_FP_PL_UK] with the small files of this server. */
    val spec: AsrModelSpec = AsrModelSpec.PARAKEET_V3_FP_PL_UK.let { real ->
        val small = files.map { (name, bytes) -> AsrModelFile(name, bytes.size.toLong(), sha256(bytes)) }
        val total = small.sumOf { it.bytes }
        real.copy(
            url = "https://example.test/rev/", files = small, archiveBytes = total, requiredFreeBytes = total * 11 / 10,
        )
    }

    val http: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain ->
        val request = chain.request()
        val name = request.url.pathSegments.last()
        val range = request.header("Range")
        requests += name to range
        gate.await()
        val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        val all = if (request.url.toString() == GigaAmModelManager.VAD_URL) VAD else files.getValue(name)
        val sent = if (name == spoiled) ByteArray(all.size) { 9 } else all
        val end = breakAt?.takeIf { it.first == name }?.second ?: sent.size
        if (end <= from && end < sent.size) throw IOException("no network")
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
            .code(if (from > 0) 206 else 200).message("OK")
            .body(sent.copyOfRange(from, end).toResponseBody("application/octet-stream".toMediaType()))
            .build()
    }.build()

    companion object {
        val VAD = "vad-bytes".toByteArray()

        private fun sha256(bytes: ByteArray): String =
            java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
