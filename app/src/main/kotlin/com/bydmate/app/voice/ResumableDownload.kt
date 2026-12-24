package com.bydmate.app.voice

import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Fetches model files one by one into a directory and goes on from what an earlier run left there:
 * the car loses its network and power in the middle of a download that takes many minutes.
 */
internal class ResumableDownload(http: OkHttpClient, private val retryDelayMs: Long) {
    private val http = http.newBuilder().readTimeout(60, TimeUnit.SECONDS).build()

    /** Returns once [dir] holds every one of [files] with the right hash; [onPercent] covers all of them together. */
    suspend fun fetchAll(baseUrl: String, files: List<AsrModelFile>, dir: File, onPercent: (Int) -> Unit) {
        val total = files.sumOf { it.bytes }
        // What an earlier run left counts from the start.
        val have = files.associateTo(mutableMapOf()) { it.name to File(dir, it.name).length().coerceAtMost(it.bytes) }
        var lastPercent = -1
        fun report() {
            val percent = (have.values.sum() * 100 / total).toInt()
            if (percent != lastPercent) {
                lastPercent = percent
                onPercent(percent)
            }
        }
        report()
        for (file in files) {
            fetch(baseUrl + file.name, file, File(dir, file.name)) { length ->
                have[file.name] = length.coerceAtMost(file.bytes)
                report()
            }
        }
    }

    /** A file that ends up with the wrong hash is fetched once more from its first byte. */
    private suspend fun fetch(url: String, file: AsrModelFile, dest: File, onLength: (Long) -> Unit) {
        repeat(2) {
            fetchBytes(url, file.bytes, dest, onLength)
            // Before the caller publishes it: a rename can outlive data that never reached the flash.
            FileOutputStream(dest, true).use { it.fd.sync() }
            if (GigaAmModelManager.sha256(dest).equals(file.sha256, ignoreCase = true)) return
            dest.delete()
            onLength(0)
        }
        throw IOException("SHA-256 mismatch for ${file.name}")
    }

    /** Reconnects until [dest] has [bytes], unless [MAX_IDLE_ATTEMPTS] in a row bring nothing new. */
    private suspend fun fetchBytes(url: String, bytes: Long, dest: File, onLength: (Long) -> Unit) {
        if (dest.length() > bytes) dest.delete()
        var longest = dest.length()
        var idleAttempts = 0
        while (dest.length() < bytes) {
            val error = try {
                request(url, bytes, dest, onLength)
                null
            } catch (e: IOException) {
                e
            }
            coroutineContext.ensureActive()
            if (dest.length() >= bytes) return
            if (dest.length() > longest) {
                longest = dest.length()
                idleAttempts = 0
            } else if (++idleAttempts >= MAX_IDLE_ATTEMPTS) {
                throw error ?: IOException("no data from the server")
            }
            delay(retryDelayMs)
        }
    }

    private suspend fun request(url: String, bytes: Long, dest: File, onLength: (Long) -> Unit) {
        val have = dest.length()
        val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
        if (have > 0) request.header("Range", "bytes=$have-")
        http.newCall(request.build()).execute().use { response ->
            when (response.code) {
                HTTP_PARTIAL -> append(response, have, bytes, dest, onLength)
                HTTP_OK -> append(response, 0, bytes, dest, onLength)
                HTTP_RANGE_NOT_SATISFIABLE -> dest.delete()
                HTTP_TIMEOUT, HTTP_TOO_MANY, in SERVER_ERRORS -> throw IOException("HTTP ${response.code}")
                else -> error("HTTP ${response.code}")
            }
        }
    }

    /** Writes the body after the first [from] bytes of [dest]; stops as soon as there is more than [bytes]. */
    private suspend fun append(response: Response, from: Long, bytes: Long, dest: File, onLength: (Long) -> Unit) {
        val input = response.body?.byteStream() ?: throw IOException("empty response body")
        var length = from
        FileOutputStream(dest, from > 0).use { out ->
            val buf = ByteArray(64 * 1024)
            while (length <= bytes) {
                coroutineContext.ensureActive()
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
                length += n
                onLength(length)
            }
        }
    }

    private companion object {
        const val MAX_IDLE_ATTEMPTS = 5
        const val HTTP_OK = 200
        const val HTTP_PARTIAL = 206
        const val HTTP_TIMEOUT = 408
        const val HTTP_RANGE_NOT_SATISFIABLE = 416
        const val HTTP_TOO_MANY = 429
        val SERVER_ERRORS = 500..599
    }
}
