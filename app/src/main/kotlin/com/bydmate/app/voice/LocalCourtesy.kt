package com.bydmate.app.voice

import com.bydmate.app.voice.guess.Lessons
import com.bydmate.app.voice.run.LocalCourtesyTexts
import com.bydmate.app.voice.session.AnswerReader
import com.bydmate.app.voice.session.Asked
import com.bydmate.app.voice.session.QuestionAsker
import com.bydmate.app.voice.session.Said
import com.bydmate.app.voice.session.TurnHost

/** How a courtesy was met: in silence, with a reply, or with a request to say it another way. */
internal enum class CourtesyReply { SILENCE, REPLY, SAY_OTHERWISE }

/** Answers what is said to the assistant itself, Polish and Ukrainian, and goes on listening. Does nothing in the car,
 *  and leaves alone what "a bit more" goes on from and what an undo would take back. */
internal class LocalCourtesy(
    private val host: TurnHost,
    private val asker: QuestionAsker,
    private val work: LocalWork,
    private val lessons: Lessons,
) {
    /** [asked]: the open question the driver has just heard. */
    suspend fun answer(kind: CourtesyKind, said: Said, asked: Asked? = null): CourtesyReply {
        val lang = host.language
        return when (kind) {
            CourtesyKind.THANKS -> say(kind, LocalCourtesyTexts.welcome(lang), said)
            CourtesyKind.HELLO -> say(kind, LocalCourtesyTexts.listening(lang), said)
            CourtesyKind.WHO -> say(kind, LocalCourtesyTexts.whoAmI(lang), said)
            CourtesyKind.FINE -> letPass(kind, said)
            CourtesyKind.REPEAT -> repeat(kind, said, asked)
            CourtesyKind.WRONG -> when {
                work.canUndo || lessons.isKept -> {
                    asker.ask(PendingKind.Suggest(said.text, ParseResult.Undo, lang), said)
                    CourtesyReply.REPLY
                }
                isBareNo(said.text, lang) -> letPass(kind, said)
                else -> {
                    say(kind, LocalCourtesyTexts.sayOtherwise(lang), said)
                    CourtesyReply.SAY_OTHERWISE
                }
            }
        }
    }

    /** The open question, or one that has just run out and so is open again, else the last thing said, as it was; nothing is done again. */
    private suspend fun repeat(kind: CourtesyKind, said: Said, asked: Asked?): CourtesyReply {
        val question = asked ?: asker.expired()
        if (question != null) {
            record(kind, said, asker.repeat(question))
            return CourtesyReply.REPLY
        }
        val last = host.lastReply ?: return say(kind, LocalCourtesyTexts.listening(host.language), said)
        host.replyIn(last.language)
        host.show(VoiceUiState.AgentAnswer(last.overlay))
        record(kind, said, last.overlay)
        host.announce(last.overlay, last.spoken)
        return CourtesyReply.REPLY
    }

    private fun isBareNo(text: String, language: VoiceLanguage): Boolean =
        VoiceLangPack.of(language)?.words(text).orEmpty().all(AnswerReader::startsWithNo)

    private fun letPass(kind: CourtesyKind, said: Said): CourtesyReply {
        record(kind, said, answer = null)
        host.showWaiting()
        return CourtesyReply.SILENCE
    }

    private suspend fun say(kind: CourtesyKind, text: String, said: Said): CourtesyReply {
        host.show(VoiceUiState.Done(said.text, text, canUndo = false))
        record(kind, said, text)
        host.announce(text, text)
        return CourtesyReply.REPLY
    }

    private fun record(kind: CourtesyKind, said: Said, answer: String?) =
        host.record(said.entry("courtesy=${kind.id}", VoiceJournalEntry.Outcome.OK).copy(answer = answer), "Courtesy: ${kind.id}")
}
