package com.bydmate.app.voice

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageRoutedAsrTest {

    private class RecordingAsr(
        private val ready: Boolean = true,
        private val warm: Boolean = true,
        private val event: ContinuousAsrEvent? = null,
    ) : ContinuousAsr {
        var isReadyCalls = 0
        var isWarmCalls = 0
        var warmUpCalls = 0
        var transcribeCalls = 0
        var releaseCalls = 0

        override fun isReady(): Boolean {
            isReadyCalls++
            return ready
        }

        override fun isWarm(): Boolean {
            isWarmCalls++
            return warm
        }

        override fun warmUp() {
            warmUpCalls++
        }

        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> {
            transcribeCalls++
            return if (event != null) flowOf(event) else flowOf()
        }

        override fun release() {
            releaseCalls++
        }
    }

    /** Listens until its sound ends. */
    private class SessionAsr : ContinuousAsr {
        var warmUpCalls = 0
        var releaseCalls = 0
        override fun isReady() = true
        override fun warmUp() { warmUpCalls++ }
        override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow { pcm.collect { } }
        override fun release() { releaseCalls++ }
    }

    @Test
    fun `routes isReady, isWarm, warmUp and transcribe to engine for current language spec`() = runTest {
        var currentLanguage = VoiceLanguage.RU
        val engines = mutableMapOf<AsrModelSpec?, RecordingAsr>()
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            engines.getOrPut(spec) {
                RecordingAsr(event = ContinuousAsrEvent.Utterance("from-${spec?.id ?: "cloud"}"))
            }
        }

        suspend fun exercise(): List<ContinuousAsrEvent> {
            assertTrue(router.isReady())
            assertTrue(router.isWarm())
            router.warmUp()
            return router.transcribe(flowOf(ShortArray(160))).toList()
        }

        assertEquals(listOf(ContinuousAsrEvent.Utterance("from-gigaam-v4-ru-en")), exercise())
        val ruEn = engines.getValue(AsrModelSpec.GIGAAM_V4_RU_EN)
        assertEquals(1, ruEn.isReadyCalls)
        assertEquals(1, ruEn.isWarmCalls)
        assertEquals(1, ruEn.warmUpCalls)
        assertEquals(1, ruEn.transcribeCalls)

        currentLanguage = VoiceLanguage.EN
        assertEquals(listOf(ContinuousAsrEvent.Utterance("from-gigaam-v4-ru-en")), exercise())
        assertEquals(2, ruEn.isReadyCalls)
        assertEquals(2, ruEn.isWarmCalls)
        assertEquals(2, ruEn.warmUpCalls)
        assertEquals(2, ruEn.transcribeCalls)

        listOf(VoiceLanguage.DE, VoiceLanguage.KK, VoiceLanguage.AR).forEachIndexed { idx, lang ->
            currentLanguage = lang
            assertEquals(listOf(ContinuousAsrEvent.Utterance("from-cloud")), exercise())
            val cloud = engines.getValue(null)
            assertEquals(idx + 1, cloud.isReadyCalls)
            assertEquals(idx + 1, cloud.isWarmCalls)
            assertEquals(idx + 1, cloud.warmUpCalls)
            assertEquals(idx + 1, cloud.transcribeCalls)
        }
    }

    @Test
    fun `caches engines per spec and releases previous engine exactly once on language switch`() = runTest {
        var currentLanguage = VoiceLanguage.RU
        val factoryCounts = mutableMapOf<AsrModelSpec?, Int>()
        val engines = mutableMapOf<AsrModelSpec?, RecordingAsr>()
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            factoryCounts[spec] = (factoryCounts[spec] ?: 0) + 1
            engines.getOrPut(spec) { RecordingAsr() }
        }

        // RU, EN share GIGAAM_V4_RU_EN
        router.warmUp()
        router.transcribe(flowOf(ShortArray(160))).toList()
        val v4 = engines.getValue(AsrModelSpec.GIGAAM_V4_RU_EN)
        assertEquals(1, factoryCounts[AsrModelSpec.GIGAAM_V4_RU_EN])
        assertEquals(0, v4.releaseCalls)

        currentLanguage = VoiceLanguage.EN
        router.warmUp()
        assertEquals(1, factoryCounts[AsrModelSpec.GIGAAM_V4_RU_EN])
        assertEquals(0, v4.releaseCalls)

        // Switch to online-only RO (null): releases v4 once and creates cloud once
        currentLanguage = VoiceLanguage.RO
        router.warmUp()
        assertEquals(1, v4.releaseCalls)

        router.transcribe(flowOf(ShortArray(160))).toList()
        router.isReady()
        val cloud = engines.getValue(null)
        assertEquals(1, factoryCounts[null])
        assertEquals(1, v4.releaseCalls)
        assertEquals(0, cloud.releaseCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `does not release active engine while transcribe flow is still collecting`() = runTest {
        var currentLanguage = VoiceLanguage.RU
        val aStarted = CompletableDeferred<Unit>()
        val engineA = object : ContinuousAsr {
            var releaseCalls = 0
            override fun isReady(): Boolean = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                aStarted.complete(Unit)
                pcm.collect { }
            }
            override fun release() {
                releaseCalls++
            }
        }
        val engineB = RecordingAsr()
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            when (spec) {
                AsrModelSpec.GIGAAM_V4_RU_EN -> engineA
                null -> engineB
                else -> error("unexpected spec $spec")
            }
        }

        val pcm = Channel<ShortArray>(Channel.UNLIMITED)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            router.transcribe(pcm.receiveAsFlow()).toList()
        }
        aStarted.await()

        currentLanguage = VoiceLanguage.RO
        router.warmUp()

        assertEquals(0, engineA.releaseCalls)
        assertEquals(0, engineB.releaseCalls)

        pcm.close()
        collectJob.join()

        assertEquals(1, engineA.releaseCalls)
        assertEquals(0, engineB.releaseCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `language switch stops forwarding frames to open cloud session and completes returned flow`() = runTest {
        var currentLanguage = VoiceLanguage.RO
        val cloudSubscribed = CompletableDeferred<Unit>()
        val receivedFrames = mutableListOf<ShortArray>()
        val cloudEngine = object : ContinuousAsr {
            override fun isReady(): Boolean = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                cloudSubscribed.complete(Unit)
                pcm.collect { receivedFrames += it }
            }
        }
        val ruEngine = RecordingAsr()
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            if (spec == null) cloudEngine else ruEngine
        }

        val pcm = MutableSharedFlow<ShortArray>(extraBufferCapacity = 8)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            router.transcribe(pcm).toList()
        }
        cloudSubscribed.await()

        pcm.emit(shortArrayOf(1))
        pcm.emit(shortArrayOf(2))
        assertEquals(2, receivedFrames.size)

        currentLanguage = VoiceLanguage.RU
        pcm.emit(shortArrayOf(3))
        pcm.emit(shortArrayOf(4))

        withTimeout(2_000L) { collectJob.join() }
        assertEquals(2, receivedFrames.size)
    }

    @Test
    fun `transcribe for RU uses v3 engine when runnable returns v3`() = runTest {
        val v3Engine = RecordingAsr(event = ContinuousAsrEvent.Utterance("from-v3"))
        val v4Engine = RecordingAsr(event = ContinuousAsrEvent.Utterance("from-v4"))
        val router = LanguageRoutedAsr(
            language = { VoiceLanguage.RU },
            runnable = { AsrModelSpec.GIGAAM_V3_RU },
            engineFor = { spec ->
                when (spec) {
                    AsrModelSpec.GIGAAM_V3_RU -> v3Engine
                    AsrModelSpec.GIGAAM_V4_RU_EN -> v4Engine
                    else -> error("unexpected spec $spec")
                }
            },
        )

        val events = router.transcribe(flowOf(ShortArray(160))).toList()

        assertEquals(listOf(ContinuousAsrEvent.Utterance("from-v3")), events)
        assertEquals(1, v3Engine.transcribeCalls)
        assertEquals(0, v4Engine.transcribeCalls)
    }

    @Test
    fun `mid-session runnable switch from v3 to v4 keeps open RU session alive, uses v4 next, and releases v3`() =
        modelReplacedMidSession(VoiceLanguage.RU, AsrModelSpec.GIGAAM_V3_RU, AsrModelSpec.GIGAAM_V4_RU_EN)

    @Test
    fun `new PL and UK model published mid-session keeps the open session alive and serves the next one`() {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            modelReplacedMidSession(language, AsrModelSpec.PARAKEET_V3_PL_UK, AsrModelSpec.PARAKEET_V3_FP_PL_UK)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `warm-up during a session loads no second model, and loads the new one after the session`() = runTest {
        var onDisk = AsrModelSpec.PARAKEET_V3_PL_UK
        val old = SessionAsr()
        val new = RecordingAsr()
        val router = LanguageRoutedAsr(
            language = { VoiceLanguage.PL },
            runnable = { onDisk },
            engineFor = { if (it == AsrModelSpec.PARAKEET_V3_PL_UK) old else new },
        )
        val pcm = Channel<ShortArray>(Channel.UNLIMITED)
        val session = launch(UnconfinedTestDispatcher(testScheduler)) { router.transcribe(pcm.receiveAsFlow()).toList() }

        router.warmUp()
        assertEquals("the engine in use may warm up", 1, old.warmUpCalls)

        onDisk = AsrModelSpec.PARAKEET_V3_FP_PL_UK
        repeat(2) { router.warmUp() }
        assertEquals(0, new.warmUpCalls)
        assertEquals(1, old.warmUpCalls)
        assertEquals(0, old.releaseCalls)

        pcm.close()
        session.join()
        assertEquals(1, old.releaseCalls)
        assertEquals(0, new.warmUpCalls)

        router.warmUp()
        assertEquals(1, new.warmUpCalls)
        assertEquals(1, old.releaseCalls)
        assertEquals(0, new.releaseCalls)
    }

    @Test
    fun `PL and UK never reach the cloud engine, with or without a model on disk`() = runTest {
        for (language in listOf(VoiceLanguage.PL, VoiceLanguage.UK)) {
            for (onDisk in listOf(emptySet(), setOf(AsrModelSpec.PARAKEET_V3_PL_UK), setOf(AsrModelSpec.PARAKEET_V3_FP_PL_UK))) {
                val built = mutableListOf<AsrModelSpec?>()
                val router = LanguageRoutedAsr(
                    language = { language },
                    runnable = { lang -> AsrModelSpec.runnableForLanguage(lang) { it in onDisk } },
                    engineFor = { spec -> built += spec; RecordingAsr(ready = spec in onDisk) },
                )
                assertEquals("$language $onDisk", onDisk.isNotEmpty(), router.isReady())
                router.warmUp()
                router.transcribe(flowOf(ShortArray(160))).toList()
                assertEquals("$language $onDisk", listOf(onDisk.firstOrNull() ?: AsrModelSpec.PARAKEET_V3_FP_PL_UK), built)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun modelReplacedMidSession(language: VoiceLanguage, old: AsrModelSpec, new: AsrModelSpec) = runTest {
        var currentRunnable: AsrModelSpec? = old
        val oldSubscribed = CompletableDeferred<Unit>()
        val receivedFrames = mutableListOf<ShortArray>()
        val oldEngine = object : ContinuousAsr {
            var releaseCalls = 0
            override fun isReady(): Boolean = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                oldSubscribed.complete(Unit)
                pcm.collect { receivedFrames += it }
            }
            override fun release() {
                releaseCalls++
            }
        }
        val newEngine = RecordingAsr(event = ContinuousAsrEvent.Utterance("from-new"))
        val router = LanguageRoutedAsr(
            language = { language },
            runnable = { currentRunnable },
            engineFor = { spec ->
                when (spec) {
                    old -> oldEngine
                    new -> newEngine
                    else -> error("unexpected spec $spec")
                }
            },
        )

        val pcm = Channel<ShortArray>(Channel.UNLIMITED)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            router.transcribe(pcm.receiveAsFlow()).toList()
        }
        oldSubscribed.await()

        pcm.send(shortArrayOf(1))
        pcm.send(shortArrayOf(2))
        assertEquals(2, receivedFrames.size)

        // The new model finishes downloading mid-session: the open session must continue receiving frames until pcm ends.
        currentRunnable = new
        pcm.send(shortArrayOf(3))
        pcm.send(shortArrayOf(4))
        assertEquals(4, receivedFrames.size)
        assertTrue(collectJob.isActive)
        assertEquals(0, oldEngine.releaseCalls)

        pcm.close()
        withTimeout(2_000L) { collectJob.join() }

        val nextEvents = router.transcribe(flowOf(shortArrayOf(5))).toList()
        assertEquals(listOf(ContinuousAsrEvent.Utterance("from-new")), nextEvents)
        assertEquals(1, newEngine.transcribeCalls)
        assertEquals(1, oldEngine.releaseCalls)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `language switch from RU on v3 to RO still stops forwarding frames to open session`() = runTest {
        var currentLanguage = VoiceLanguage.RU
        val v3Subscribed = CompletableDeferred<Unit>()
        val receivedFrames = mutableListOf<ShortArray>()
        val v3Engine = object : ContinuousAsr {
            override fun isReady(): Boolean = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                v3Subscribed.complete(Unit)
                pcm.collect { receivedFrames += it }
            }
        }
        val cloudEngine = RecordingAsr()
        val router = LanguageRoutedAsr(
            language = { currentLanguage },
            runnable = { lang: VoiceLanguage -> if (lang == VoiceLanguage.RU) AsrModelSpec.GIGAAM_V3_RU else null },
            engineFor = { spec -> if (spec == null) cloudEngine else v3Engine },
        )

        val pcm = MutableSharedFlow<ShortArray>(extraBufferCapacity = 8)
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            router.transcribe(pcm).toList()
        }
        v3Subscribed.await()

        pcm.emit(shortArrayOf(1))
        pcm.emit(shortArrayOf(2))
        assertEquals(2, receivedFrames.size)

        currentLanguage = VoiceLanguage.RO
        pcm.emit(shortArrayOf(3))
        pcm.emit(shortArrayOf(4))

        withTimeout(2_000L) { collectJob.join() }
        assertEquals(2, receivedFrames.size)
    }

    @Test
    fun `PL and UK share one engine so a PL to UK switch keeps the transcript and builds one engine`() = runTest {
        var currentLanguage = VoiceLanguage.PL
        val built = mutableListOf<AsrModelSpec?>()
        val shared = object : ContinuousAsr {
            override fun isReady() = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                currentLanguage = VoiceLanguage.UK
                emit(ContinuousAsrEvent.Utterance("same model"))
            }
        }
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            built += spec
            shared
        }
        assertEquals(
            listOf(ContinuousAsrEvent.Utterance("same model")),
            router.transcribe(flowOf(ShortArray(160))).toList(),
        )
        currentLanguage = VoiceLanguage.UK
        router.transcribe(flowOf(ShortArray(160))).toList()
        assertEquals(listOf<AsrModelSpec?>(AsrModelSpec.PARAKEET_V3_FP_PL_UK), built)
    }

    @Test
    fun `late PL transcript is discarded after switching to RU`() = runTest {
        var currentLanguage = VoiceLanguage.PL
        val plEngine = object : ContinuousAsr {
            override fun isReady() = true
            override fun transcribe(pcm: Flow<ShortArray>): Flow<ContinuousAsrEvent> = flow {
                currentLanguage = VoiceLanguage.RU
                emit(ContinuousAsrEvent.Utterance("old transcript"))
            }
        }
        val ruEngine = RecordingAsr(event = ContinuousAsrEvent.Utterance("new transcript"))
        val router = LanguageRoutedAsr({ currentLanguage }) { spec ->
            when (spec) {
                AsrModelSpec.PARAKEET_V3_FP_PL_UK -> plEngine
                AsrModelSpec.GIGAAM_V4_RU_EN -> ruEngine
                else -> error("Unexpected cloud fallback: $spec")
            }
        }
        assertTrue(router.transcribe(flowOf(ShortArray(160))).toList().isEmpty())
        assertEquals(
            listOf(ContinuousAsrEvent.Utterance("new transcript")),
            router.transcribe(flowOf(ShortArray(160))).toList(),
        )
    }
}
