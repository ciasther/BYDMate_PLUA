package com.bydmate.app.voice.session

import android.util.Log
import com.bydmate.app.voice.TtsEngine
import com.bydmate.app.voice.VoiceGate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What follows a reply once it is heard or read: the dialog block is cleared, the session may close. */
internal class AfterReply(
    private val scope: CoroutineScope,
    private val tts: TtsEngine,
    private val gate: VoiceGate,
    /** The job of the running session. */
    private val session: () -> Job?,
    private val stop: (SessionStop) -> Unit,
    private val onClear: () -> Unit,
) {
    // A test need not wait the full dwell.
    @Volatile var clearDelayMs: Long = DIALOG_CLEAR_MS

    // Pending orb-dialog clear after a terminal answer; cancelled by a new utterance so the block
    // never collapses mid-conversation.
    @Volatile private var clearJob: Job? = null

    // Session auto-close waiting for the reply to end (play_music, the close-after-command toggle,
    // the driver's own request); a new phrase cancels all but play_music.
    // One pending close at a time: reason and job live in one holder.
    private class PendingClose(val reason: SessionStop, val job: Job)
    @Volatile private var pendingClose: PendingClose? = null

    fun cancelClose() {
        pendingClose?.job?.cancel()
    }

    /** The driver goes on talking: a pending close stays off. After the echo check, or our own
     *  voice heard back would cancel it; the play_music close is left as it always was. */
    fun keepSessionOpen() {
        pendingClose?.takeIf { it.job.isActive && it.reason != SessionStop.PLAY_MUSIC }?.let {
            it.job.cancel()
            Log.i(TAG, "${it.reason.code} auto-close cancelled by a new phrase")
        }
    }

    /** Arms the orb-dialog clear after a terminal answer: waits out the spoken answer (immediate if
     *  TTS is off/idle, since speaking is already false), then hides the dialog block after a dwell.
     *  Cancels any previously armed clear so only the latest answer's timer runs.
     *
     *  A driver who only hears the answer needs the fixed dwell after it is spoken; a driver who
     *  has to READ it needs time proportional to its length, so an unspoken long answer stays up
     *  until it can be read (bounded by [DIALOG_READ_MAX_MS] — the orb must not sit there forever). */
    fun clearDialog(text: String, spoken: Boolean) {
        clearJob?.cancel()
        clearJob = scope.launch {
            tts.speaking.first { !it }   // wait out the spoken answer (immediate if TTS off)
            delay(readingMs(text, spoken))
            onClear()
        }
    }

    /** How long the dialog block stays after the answer is on screen. */
    fun readingMs(text: String, spoken: Boolean): Long =
        if (spoken) clearDelayMs
        else (text.length * DIALOG_READ_MS_PER_CHAR).coerceIn(clearDelayMs, DIALOG_READ_MAX_MS)

    /** Cancels a pending orb-dialog clear so a new utterance keeps the block on screen. */
    fun keepDialog() {
        clearJob?.cancel()
    }

    /** Close-after-command toggle: a done command or a final agent answer closes the session once
     *  the reply is heard, or, when nothing was said aloud, once the text had time to be read.
     *  The gate read is guarded: a failed settings read keeps the session open, as before. */
    fun closeIfWanted(text: String, spoken: Boolean, reply: TtsEngine.SpeechQueue? = null) {
        if (session() == null || !runCatching { gate.closeAfterCommand() }.getOrDefault(false)) return
        close(SessionStop.AFTER_COMMAND, waitForSpeech = spoken, dwellMs = readingMs(text, spoken = false), reply = reply)
    }

    /** Closes the running session after the reply: with [waitForSpeech] once playback began and
     *  ended (the whole [reply] queue when the reply was queued), else after [dwellMs]. [reason]
     *  goes to the session-stop trace. A newer close replaces a pending one. */
    fun close(
        reason: SessionStop,
        waitForSpeech: Boolean,
        dwellMs: Long = 0L,
        reply: TtsEngine.SpeechQueue? = null,
    ) {
        val closingJob = session() ?: return
        Log.i(TAG, "${reason.code} auto-close armed: waitForSpeech=$waitForSpeech queued=${reply != null} dwellMs=$dwellMs")
        pendingClose?.job?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            if (waitForSpeech) {
                if (reply != null) {
                    // speaking dips false between two queued sentences (online voices report it
                    // per sentence), so the queue itself tells when the last one was handed out.
                    reply.awaitPlayed()
                } else {
                    // speak()/enqueue() returns before the TTS worker flips speaking=true, so
                    // waiting for !speaking alone completes immediately and would cut the reply
                    // before it starts. Wait (bounded) for playback to begin, then for it to
                    // end; if it never begins (TTS off, synth failed), the grace elapses and
                    // the session still closes.
                    withTimeoutOrNull(SPEAK_START_GRACE_MS) { tts.speaking.first { it } }
                }
                tts.speaking.first { !it }   // let the agent finish its own reply first
            } else {
                delay(dwellMs)
            }
            ensureActive()   // a cancel that landed right as the wait ended still wins
            // PTT restarting a session stops TTS -- the very signal this coroutine
            // waits for -- so only close the session this reply belongs to, never a
            // newer one the user has already started.
            if (session() === closingJob) stop(reason)
        }
        pendingClose = PendingClose(reason, job)
        job.start()
    }

    private companion object {
        const val TAG = "VoiceController"

        // Wave D2: dwell before the orb dialog block ("Ты: …"/"Агент: …") is cleared, measured from
        // when the spoken answer finishes (or from when it is shown, if TTS is off).
        const val DIALOG_CLEAR_MS = 6_000L

        // Reading dwell for an answer nobody spoke aloud: rough Russian reading speed, ~1000
        // characters per minute, with a hard cap so the block never squats on the screen.
        const val DIALOG_READ_MS_PER_CHAR = 60L
        const val DIALOG_READ_MAX_MS = 30_000L

        // Wave P play_music auto-close: how long to wait for the reply's playback to actually
        // begin (speaking=false -> true) before giving up and closing anyway. Covers offline
        // synth latency and the online 2 s per-sentence timeout with margin.
        const val SPEAK_START_GRACE_MS = 5_000L
    }
}
