package com.bydmate.app.ui.debug

import com.bydmate.app.R
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceJournalEntry.Outcome
import com.bydmate.app.voice.VoiceJournalEntry.Route
import com.bydmate.app.voice.VoiceRefusal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoiceJournalTextTest {

    private fun entry(
        outcome: Outcome = Outcome.BLOCKED,
        refusal: String? = null,
        reason: String? = null,
        answer: String? = null,
    ) = VoiceJournalEntry(
        transcript = "x", route = Route.NLU, detail = "", outcome = outcome,
        reason = reason, answer = answer, refusal = refusal,
    )

    @Test fun `each outcome has its verdict, a question asked back is not a failure`() {
        assertEquals(JournalVerdict.DONE, journalVerdict(entry(Outcome.OK)))
        assertEquals(JournalVerdict.NOT_UNDERSTOOD, journalVerdict(entry(Outcome.NOT_UNDERSTOOD)))
        assertEquals(JournalVerdict.FAILED, journalVerdict(entry(Outcome.BLOCKED)))
        assertEquals(JournalVerdict.FAILED, journalVerdict(entry(Outcome.ERROR)))
        val asked = entry(Outcome.NOT_UNDERSTOOD, refusal = VoiceRefusal.ASKED)
        assertEquals(JournalVerdict.ASKED, journalVerdict(asked))
        assertNull(journalNote(asked))
    }

    @Test fun `the assistant's own words come before any explanation`() {
        val e = entry(refusal = VoiceRefusal.DISPATCH_FAILED, reason = "Jedziesz", answer = "Bagażnik tylko na postoju")
        assertEquals(JournalNote.Said("Bagażnik tylko na postoju"), journalNote(e))
        assertEquals("a blank answer says nothing", JournalNote.Said("Jedziesz"), journalNote(e.copy(answer = " ")))
    }

    @Test fun `a success names only the automation it ran`() {
        assertEquals(JournalNote.Rule("Dobranoc"), journalNote(entry(Outcome.OK).copy(route = Route.AUTOMATION, command = "Dobranoc")))
        assertNull("no command id for the driver", journalNote(entry(Outcome.OK).copy(command = "windows_close")))
    }

    @Test fun `a refusal by the car is told in its words, internal details never`() {
        assertEquals(JournalNote.Said("Brak funkcji"), journalNote(entry(refusal = "unsupported:sunroof", reason = "Brak funkcji")))
        assertEquals(
            JournalNote.Reason(R.string.talk_reason_recognition),
            journalNote(entry(Outcome.ERROR, VoiceRefusal.ASR_FAILED, reason = "OnnxException: -1")),
        )
    }

    @Test fun `every refusal code gets a sentence`() {
        val expected = mapOf(
            VoiceRefusal.UNRECOGNIZED to R.string.talk_reason_unknown,
            VoiceRefusal.RULE_NOT_FOUND to R.string.talk_reason_unknown,
            VoiceRefusal.VALUE_UNKNOWN to R.string.talk_reason_no_value,
            VoiceRefusal.ASR_EMPTY to R.string.talk_reason_silence,
            VoiceRefusal.NO_SEGMENT to R.string.talk_reason_silence,
            VoiceRefusal.CLOUD_STT_FAILED to R.string.talk_reason_recognition,
            VoiceRefusal.MODEL_MISSING to R.string.talk_reason_setup,
            VoiceRefusal.ECHO to R.string.talk_reason_echo,
            VoiceRefusal.HARD_STOP to R.string.talk_reason_stopped,
            VoiceRefusal.DISPATCH_FAILED to R.string.talk_reason_car,
            "gate:speed_unknown" to R.string.talk_reason_speed,
            "gate:park_required" to R.string.talk_reason_park,
            "gate:ac_temp_unknown" to R.string.talk_reason_temperature,
            "gate:something_new" to R.string.talk_reason_car,
            "unsupported:sunroof" to R.string.talk_reason_car,
            "a_code_from_the_future" to R.string.talk_reason_internal,
            null to R.string.talk_reason_internal,
        )
        for ((refusal, id) in expected) {
            assertEquals("$refusal", JournalNote.Reason(id), journalNote(entry(refusal = refusal)))
        }
    }
}
