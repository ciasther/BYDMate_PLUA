package com.bydmate.app.voice

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.random.Random

/** The network breaks, the car powers off, the server answers oddly: a model file is either exact or not there. */
class ResumableDownloadTest {

    @get:Rule val tmp = TemporaryFolder()

    private val server = MockWebServer()
    private val content = Random(1).nextBytes(300_000)

    /** Path and Range header of every request, in order. */
    private val requests = CopyOnWriteArrayList<Pair<String, String?>>()

    /** Answers used up before the server starts behaving; each gets the request's first wanted byte. */
    private val script = ArrayDeque<(Int) -> MockResponse>()
    private lateinit var dir: File

    @Before fun setUp() {
        dir = tmp.newFolder("staging")
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.getHeader("Range")
                requests += request.path!!.substringAfterLast('/') to range
                val from = range?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
                return script.removeFirstOrNull()?.invoke(from) ?: slice(from)
            }
        }
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    private fun code(code: Int) = MockResponse().setResponseCode(code)

    private fun body(bytes: ByteArray) = MockResponse().setBody(Buffer().write(bytes))

    /** What a good server sends for a request from byte [from]. */
    private fun slice(from: Int, data: ByteArray = content): MockResponse =
        body(data.copyOfRange(from, data.size)).setResponseCode(if (from > 0) 206 else 200)

    /** Promises everything from [from], sends [count] bytes and hangs up. */
    private fun cut(from: Int, count: Int): MockResponse =
        body(content.copyOfRange(from, from + count)).setResponseCode(if (from > 0) 206 else 200)
            .setHeader("Content-Length", content.size - from)
            .setSocketPolicy(SocketPolicy.DISCONNECT_AT_END)

    private fun hash(bytes: ByteArray): String =
        GigaAmModelManager.sha256(File(tmp.root, "hash.tmp").apply { writeBytes(bytes) })

    private fun file(name: String = "model.onnx", bytes: ByteArray = content) =
        AsrModelFile(name, bytes.size.toLong(), hash(bytes))

    private val target get() = File(dir, "model.onnx")

    private suspend fun fetch(files: List<AsrModelFile> = listOf(file()), onPercent: (Int) -> Unit = {}) =
        ResumableDownload(OkHttpClient(), retryDelayMs = 1).fetchAll(server.url("/rev/").toString(), files, dir, onPercent)

    private fun fetchError(): Throwable? = runBlocking { runCatching { fetch() }.exceptionOrNull() }

    @Test fun `an earlier part is continued from its last byte and the percent starts there`() = runBlocking {
        target.writeBytes(content.copyOf(150_000))
        val percents = mutableListOf<Int>()

        fetch { percents += it }

        assertEquals(listOf("model.onnx" to "bytes=150000-"), requests)
        assertArrayEquals(content, target.readBytes())
        assertEquals(50, percents.first())
        assertEquals(100, percents.last())
        assertEquals("each percent once, never backwards", percents.distinct().sorted(), percents)
    }

    @Test fun `files that are already good are not asked for again and the percent covers all of them`() = runBlocking {
        val small = Random(2).nextBytes(100_000)
        File(dir, "tokens.txt").writeBytes(small)
        val percents = mutableListOf<Int>()

        fetch(listOf(file("tokens.txt", small), file())) { percents += it }

        assertEquals(listOf<Pair<String, String?>>("model.onnx" to null), requests)
        assertEquals("100 kB of 400 kB", 25, percents.first())
        assertEquals(100, percents.last())
        assertArrayEquals(small, File(dir, "tokens.txt").readBytes())
    }

    @Test fun `a connection cut in the middle goes on from the byte it reached`() = runBlocking {
        script += { from -> cut(from, 100_000) }
        script += { from -> cut(from, 60_000) }

        fetch()

        assertEquals(listOf(null, "bytes=100000-", "bytes=160000-"), requests.map { it.second })
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a server that ignores the range sends the file from the start`() = runBlocking {
        target.writeBytes(ByteArray(150_000) { 7 })
        script += { _ -> slice(0) }

        fetch()

        assertEquals(1, requests.size)
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a refused range drops the part and starts over`() = runBlocking {
        target.writeBytes(content.copyOf(150_000))
        script += { _ -> code(416) }

        fetch()

        assertEquals(listOf("bytes=150000-", null), requests.map { it.second })
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a file longer than it should be is thrown away and fetched whole`() = runBlocking {
        target.writeBytes(content + 1)

        fetch()

        assertEquals(listOf<String?>(null), requests.map { it.second })
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a damaged part is found by its hash and the file is fetched once more from zero`() = runBlocking {
        target.writeBytes(ByteArray(150_000) { 7 })

        fetch()

        assertEquals(listOf("bytes=150000-", null), requests.map { it.second })
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a file of the right size that never matches its hash fails after two rounds and is not kept`() {
        val wrong = Random(3).nextBytes(content.size)
        repeat(5) { script += { from -> slice(from, wrong) } }

        val error = fetchError()

        assertTrue("$error", error is IOException && "SHA-256" in error.message.orEmpty())
        assertEquals(2, requests.size)
        assertFalse(target.exists())
    }

    @Test fun `a server that sends more than expected fails and leaves nothing`() {
        repeat(5) { script += { _ -> slice(0, content + ByteArray(200_000)) } }

        assertTrue(fetchError() is IOException)

        assertEquals(2, requests.size)
        assertFalse(target.exists())
    }

    @Test fun `five attempts in a row without a new byte give up and keep the part`() {
        target.writeBytes(content.copyOf(150_000))
        repeat(20) { script += { _ -> code(503) } }

        assertTrue(fetchError() is IOException)

        assertEquals(5, requests.size)
        assertArrayEquals(content.copyOf(150_000), target.readBytes())
    }

    @Test fun `any new byte starts the count of failed attempts again`() = runBlocking {
        repeat(4) { script += { _ -> code(503) } }
        script += { from -> cut(from, 1_000) }
        repeat(4) { script += { _ -> code(429) } }

        fetch()

        assertEquals(10, requests.size)
        assertArrayEquals(content, target.readBytes())
    }

    @Test fun `a missing file fails at once`() {
        repeat(5) { script += { _ -> code(404) } }

        assertTrue(fetchError()?.message.orEmpty().contains("404"))

        assertEquals(1, requests.size)
        assertFalse(target.exists())
    }

    @Test fun `cancelling keeps the part and the next run goes on from it`() = runBlocking {
        lateinit var job: Job
        job = launch(Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            fetch { if (it >= 30) job.cancel() }
        }
        job.start()
        job.join()

        assertTrue(job.isCancelled)
        val kept = target.length()
        assertTrue("kept $kept", kept in 90_000 until content.size)
        assertEquals(1, requests.size)

        fetch()

        assertEquals("bytes=$kept-", requests.last().second)
        assertArrayEquals(content, target.readBytes())
    }
}
