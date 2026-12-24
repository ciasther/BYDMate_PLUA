package com.bydmate.app.ui.overlay

import android.content.Context
import com.bydmate.app.voice.CloseReason
import com.bydmate.app.voice.VoiceQuestion
import com.bydmate.app.voice.VoiceUiState
import io.mockk.mockk
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * JVM-only pins for ListeningOverlay's window lifecycle (Fix wave 1): the hide()/show() race
 * (Finding 1) and the addView-failure rollback (Finding 2). Exercises the real object through its
 * attachWindow/poster/permissionCheck test seams -- no real ComposeView/WindowManager/Looper
 * involved, so these tests need no Robolectric.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListeningOverlayTest {

    private class FakeHandle : ListeningOverlay.OverlayHandle {
        @Volatile var destroyed = false
        override fun destroy() { destroyed = true }
    }

    private val context: Context = mockk(relaxed = true)

    @Before
    fun setUp() {
        // withContext(Dispatchers.Main) inside show() needs a Main dispatcher in a plain JVM test;
        // Unconfined runs it eagerly on the calling thread, so no manual scheduler pumping needed.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        ListeningOverlay.permissionCheck = { true }
    }

    @After
    fun tearDown() {
        // ListeningOverlay is a process-wide singleton object -- leave it in a clean state so this
        // test's fakes never leak into another test in the same JVM fork.
        ListeningOverlay.poster = { r, _ -> r.run() } // make sure a pending hide() below runs synchronously
        ListeningOverlay.hide()
        ListeningOverlay.setStatus(VoiceUiState.Preparing, null)
        ListeningOverlay.clearDialog() // dialog state is a process-wide singleton too -- reset it
        ListeningOverlay.attachWindow = { error("attachWindow not stubbed") }
        ListeningOverlay.permissionCheck = { context -> ListeningOverlay.canShow(context) }
        Dispatchers.resetMain()
    }

    // Finding 1 pin (a): a fast stop -> start must attach a genuinely new window, not no-op
    // against the not-yet-destroyed old one.
    @Test fun `hide then immediate show attaches a second window, not a no-op`() = runBlocking {
        var attachCount = 0
        ListeningOverlay.attachWindow = { attachCount++; FakeHandle() }
        ListeningOverlay.poster = { r, _ -> r.run() }

        ListeningOverlay.show(context)
        assertEquals(1, attachCount)

        ListeningOverlay.hide()
        ListeningOverlay.show(context)

        assertEquals(2, attachCount) // second show() actually attached a new window
    }

    // Finding 1 pin (b): the deferred cleanup must destroy only the OLD captured handle, even when
    // a new window is already active by the time it runs.
    @Test fun `deferred cleanup destroys only the OLD handle even when a new one is already active`() = runBlocking {
        val handles = mutableListOf<FakeHandle>()
        ListeningOverlay.attachWindow = { FakeHandle().also { handles.add(it) } }
        // Deferred poster: capture the runnable instead of running it immediately, so hide()'s
        // teardown can be fired AFTER a new show() has already attached.
        var deferred: Runnable? = null
        ListeningOverlay.poster = { r, _ -> deferred = r }

        ListeningOverlay.show(context)
        val oldHandle = handles[0]

        ListeningOverlay.hide() // captures oldHandle locally, clears `active`, defers destroy()
        ListeningOverlay.show(context) // must NOT no-op -- attaches a new handle
        val newHandle = handles[1]

        deferred?.run() // now actually run the deferred cleanup

        assertTrue(oldHandle.destroyed)
        assertFalse(newHandle.destroyed)
    }

    // Finding 2 pin (c): an addView failure (attachWindow throwing) must not leave the object
    // permanently in shown-state -- a later show() has to try again.
    @Test fun `attach failure leaves state cleared so a later show works`() = runBlocking {
        var attempt = 0
        ListeningOverlay.attachWindow = {
            attempt++
            if (attempt == 1) throw RuntimeException("addView failed") else FakeHandle()
        }
        ListeningOverlay.poster = { r, _ -> r.run() }

        ListeningOverlay.show(context) // attachWindow throws; must not commit `active`
        ListeningOverlay.show(context) // must attempt again, not silently no-op forever

        assertEquals(2, attempt)
    }

    // Finding (Fix wave 2): the pre-dispatch `active != null` check runs on the caller's thread,
    // before withContext(Dispatchers.Main) -- two concurrent show() calls can both pass it while
    // active is still null. Uses a real single-thread Main dispatcher (not the class's Unconfined
    // one) so the two calls' Main blocks genuinely queue behind each other, and a latch inside
    // attachWindow holds the first call inside its Main block until the second call has passed its
    // own pre-dispatch check (the permission check right after it) and its Main block sits in the
    // executor's queue behind the first -- reproducing the exact race window every time.
    @Test fun `two concurrent show calls attach exactly once`() = runBlocking {
        val mainQueue = LinkedBlockingQueue<Runnable>()
        val mainExecutor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, mainQueue)
        Dispatchers.setMain(mainExecutor.asCoroutineDispatcher())
        try {
            var attachCount = 0
            val firstAttachStarted = CountDownLatch(1)
            val releaseFirstAttach = CountDownLatch(1)
            ListeningOverlay.attachWindow = {
                attachCount++
                if (attachCount == 1) {
                    firstAttachStarted.countDown()
                    releaseFirstAttach.await(2, TimeUnit.SECONDS)
                }
                FakeHandle()
            }
            ListeningOverlay.poster = { r, _ -> r.run() }
            val permissionChecks = AtomicInteger()
            val secondPassedCheck = CountDownLatch(1)
            ListeningOverlay.permissionCheck = {
                if (permissionChecks.incrementAndGet() == 2) secondPassedCheck.countDown()
                true
            }

            val job1 = launch(Dispatchers.IO) { ListeningOverlay.show(context) }
            assertTrue(firstAttachStarted.await(2, TimeUnit.SECONDS)) // job1 is inside attachWindow; active still null
            val job2 = launch(Dispatchers.IO) { ListeningOverlay.show(context) }
            // job2 passed its pre-dispatch check while active is still null...
            assertTrue(secondPassedCheck.await(10, TimeUnit.SECONDS))
            // ...and its Main block is queued behind job1's.
            val deadline = System.currentTimeMillis() + 10_000
            while (mainQueue.size < 1 && System.currentTimeMillis() < deadline) Thread.sleep(5)
            assertEquals("job2's Main block queued behind job1", 1, mainQueue.size)
            releaseFirstAttach.countDown() // let job1's attachWindow return and commit `active`
            job1.join()
            job2.join()

            assertEquals(1, attachCount)
        } finally {
            Dispatchers.resetMain()
            mainExecutor.shutdown()
        }
    }

    // --- Wave D2 Task 5: dialog block state ---

    // (a) The three dialog mutators are pure state changes -- calling them before show() must not
    // throw and must still update the observable state (the window just is not there to render it).
    @Test fun `dialog mutators are safe before show`() {
        ListeningOverlay.showHeard("x")
        assertEquals("x", ListeningOverlay.heardText)
        assertEquals(null, ListeningOverlay.answerText)
        ListeningOverlay.showAnswer("y")
        assertEquals("y", ListeningOverlay.answerText)
        ListeningOverlay.clearDialog()
        assertEquals(null, ListeningOverlay.heardText)
        assertEquals(null, ListeningOverlay.answerText)
    }

    // (b) State transitions once shown: showHeard sets the "Ты:" row and clears any prior answer;
    // showAnswer adds the "Агент:" row; clearDialog collapses the block but leaves the pill (text) up.
    @Test fun `showHeard resets answer and showAnswer adds it`() {
        ListeningOverlay.showAnswer("stale") // a leftover answer from a previous turn
        ListeningOverlay.showHeard("привет")
        assertEquals("привет", ListeningOverlay.heardText)
        assertEquals(null, ListeningOverlay.answerText) // showHeard cleared the stale answer

        ListeningOverlay.showAnswer("здравствуй")
        assertEquals("привет", ListeningOverlay.heardText) // heard untouched by showAnswer
        assertEquals("здравствуй", ListeningOverlay.answerText)

        ListeningOverlay.clearDialog()
        assertEquals(null, ListeningOverlay.heardText)
        assertEquals(null, ListeningOverlay.answerText)
    }

    // --- the farewell: why the conversation is over stays readable, and never blocks the next one ---

    @Test fun `a closed conversation stays on the card for 2 s, any other card goes at once`() = runBlocking {
        val delays = mutableListOf<Long>()
        val handles = mutableListOf<FakeHandle>()
        ListeningOverlay.attachWindow = { FakeHandle().also { handles.add(it) } }
        ListeningOverlay.poster = { r, delayMs -> delays += delayMs; r.run() }

        ListeningOverlay.show(context)
        ListeningOverlay.setStatus(VoiceUiState.Closing(CloseReason.SILENCE), null)
        ListeningOverlay.setStatus(VoiceUiState.Idle, null)
        assertEquals("Idle must not wipe the reason", VoiceUiState.Closing(CloseReason.SILENCE), ListeningOverlay.state)
        ListeningOverlay.hide()
        ListeningOverlay.show(context)
        assertEquals("a new conversation starts clean", VoiceUiState.Preparing, ListeningOverlay.state)
        ListeningOverlay.hide()

        assertEquals(listOf(2_000L, 0L), delays)
        assertTrue(handles.all { it.destroyed })
    }

    @Test fun `the card with the setup button stays 8 s, a message goes at once`() = runBlocking {
        val delays = mutableListOf<Long>()
        ListeningOverlay.attachWindow = { FakeHandle() }
        ListeningOverlay.poster = { r, delayMs -> delays += delayMs; r.run() }

        for (state in listOf(VoiceUiState.Closing(CloseReason.NO_MIC), VoiceUiState.Blocked("x", needsSetup = true), VoiceUiState.Blocked("x"))) {
            ListeningOverlay.show(context)
            ListeningOverlay.setStatus(state, null)
            ListeningOverlay.hide()
        }
        ListeningOverlay.setStatus(VoiceUiState.Closing(CloseReason.NO_MIC), null)
        assertTrue(ListeningOverlay.announce(context, "Zostaw kluczyki"))
        ListeningOverlay.endAnnouncement()
        assertEquals(listOf(8_000L, 8_000L, 0L, 0L), delays)
    }

    @Test fun `the setup button takes the card down and opens the setup exactly once`() = runBlocking {
        val before = ListeningOverlay.actions
        var now = 10_000L
        ListeningOverlay.nowMs = { now }
        ListeningOverlay.actions = mockk(relaxed = true)
        try {
            for (hidden in listOf(false, true)) {
                val handle = FakeHandle()
                val pending = mutableListOf<Runnable>()
                ListeningOverlay.attachWindow = { handle }
                ListeningOverlay.poster = { r, _ -> pending += r }
                ListeningOverlay.show(context)
                ListeningOverlay.setStatus(VoiceUiState.Closing(CloseReason.NO_MIC), null)
                if (hidden) ListeningOverlay.hide()
                ListeningOverlay.taps.shown(emptyList())
                ListeningOverlay.taps.shown(listOf(CardAction.Setup))
                now += 1_000
                var opened = 0
                repeat(2) {
                    ListeningOverlay.onAction(CardAction.Setup) {
                        assertTrue("the card is gone before the setup opens", handle.destroyed)
                        opened++
                    }
                }
                pending.forEach { it.run() }
                assertEquals("hidden=$hidden", 1, opened)
                assertFalse(ListeningOverlay.isShowing())
            }
        } finally {
            ListeningOverlay.actions = before
            ListeningOverlay.nowMs = { System.nanoTime() / 1_000_000L }
        }
    }

    @Test fun `a new conversation takes the farewell card down at once`() = runBlocking {
        val handles = mutableListOf<FakeHandle>()
        val pending = mutableListOf<Runnable>()
        ListeningOverlay.attachWindow = { FakeHandle().also { handles.add(it) } }
        ListeningOverlay.poster = { r, _ -> pending += r }

        ListeningOverlay.show(context)
        ListeningOverlay.setStatus(VoiceUiState.Closing(CloseReason.USER), null)
        ListeningOverlay.hide()
        ListeningOverlay.show(context)
        assertTrue(handles[0].destroyed)

        pending.forEach { it.run() }
        assertFalse(handles[1].destroyed)
    }

    @Test fun `a message never takes the card from a conversation, a conversation takes it from a message`() = runBlocking {
        var attached = 0
        ListeningOverlay.attachWindow = { attached++; FakeHandle() }
        ListeningOverlay.poster = { r, _ -> r.run() }

        assertTrue(ListeningOverlay.announce(context, "Zostaw kluczyki"))
        ListeningOverlay.show(context)
        assertEquals(null, ListeningOverlay.announcementText)
        ListeningOverlay.endAnnouncement()
        assertTrue("the conversation stays", ListeningOverlay.isShowing())
        assertFalse(ListeningOverlay.announce(context, "Druga wiadomość"))
        assertEquals(1, attached)
    }

    @Test fun `a touch answers only the question on the card`() {
        val given = mutableListOf<Pair<Long, Int>>()
        val before = ListeningOverlay.actions
        var now = 10_000L
        ListeningOverlay.nowMs = { now }
        ListeningOverlay.actions = object : OverlayActions {
            override fun end() = Unit
            override fun interrupt() = Unit
            override fun answer(questionId: Long, index: Int) { given += questionId to index }
            override fun undo() = Unit
        }
        try {
            ListeningOverlay.setStatus(VoiceUiState.Asking(VoiceQuestion(2, "?", VoiceQuestion.Kind.CONFIRM, listOf("Tak", "Nie"))), null)
            ListeningOverlay.taps.shown(listOf(CardAction.Answer(1, 0), CardAction.Answer(2, 0)))
            now += 1_000
            ListeningOverlay.onAction(CardAction.Answer(1, 0))
            ListeningOverlay.onAction(CardAction.Answer(2, 0))
            ListeningOverlay.onAction(CardAction.Answer(2, 0))
            assertEquals(listOf(2L to 0), given)
        } finally {
            ListeningOverlay.actions = before
            ListeningOverlay.nowMs = { System.nanoTime() / 1_000_000L }
        }
    }

    // --- Task 4 regression: teardown order (removeView-before-onDestroy discipline) ---

    // Verifies that a rapid show()→hide() before any real traversal properly destroys the handle
    // (i.e., RealOverlayHandle.destroy() is reached). The coordinator must not silently discard
    // the handle. The actual removeView→onDestroy ordering within RealOverlayHandle is enforced
    // by code review and verified on-device; it cannot be split via this JVM seam.
    @Test fun `rapid show then hide before traversal destroys the handle`() = runBlocking {
        var destroyed = false
        ListeningOverlay.attachWindow = {
            object : ListeningOverlay.OverlayHandle {
                override fun destroy() { destroyed = true }
            }
        }
        // Run cleanup inline (simulates traversal arriving before poster fires, i.e., the race).
        ListeningOverlay.poster = { r, _ -> r.run() }

        ListeningOverlay.show(context)
        // hide() immediately — before any real WindowManager traversal would have run.
        ListeningOverlay.hide()

        assertTrue("handle must be destroyed after rapid show+hide", destroyed)
    }
}
