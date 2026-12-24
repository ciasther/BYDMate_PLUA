package com.bydmate.app.voice

import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.guess.Missed
import com.bydmate.app.voice.guess.OfferAnswers
import com.bydmate.app.voice.guess.OfferTurn
import com.bydmate.app.voice.session.AnswerReader
import com.bydmate.app.voice.session.Asked
import com.bydmate.app.voice.session.PhraseResolver
import com.bydmate.app.voice.session.QuestionAsker
import com.bydmate.app.voice.session.QuestionDesk
import com.bydmate.app.voice.session.Reply
import com.bydmate.app.voice.session.Resolution
import com.bydmate.app.voice.session.Said
import com.bydmate.app.voice.session.SessionStop
import com.bydmate.app.voice.session.TurnHost
import com.bydmate.app.voice.session.answerRoute

/** One turn of a Polish or Ukrainian conversation, from the recognized phrase or a touch to the reply. Never the cloud. */
internal class LocalTurn(
    private val host: TurnHost,
    private val resolver: PhraseResolver,
    private val desk: QuestionDesk,
    private val asker: QuestionAsker,
    private val offers: OfferTurn,
    val doer: LocalDoer,
) {
    private var heardAny = false
    private var misses = 0

    /** Courtesies in a row, no command between them: past [MAX_COURTESIES] it is talk in the car, not to the assistant. */
    private var courtesies = 0

    /** The driver was just asked aloud to say it again: the next phrase is the answer to that. */
    private var askedToRepeat = false

    /** The phrase before was answered with offers and none was taken: the next one gets no more of them. */
    private var offered = false

    /** The microphone was just turned on: what comes first is surely meant for the assistant. */
    fun sessionStarted() {
        heardAny = false
        courtesies = 0
        understood()
    }

    /** [offersOpen]: the driver was offered something and has taken none of it so far. */
    private fun understood(offersOpen: Boolean = false) {
        misses = 0
        askedToRepeat = offersOpen
        offered = offersOpen
    }

    /** [asked]: the question on the desk; [inTime]: it had been heard before this phrase was said. */
    suspend fun phrase(said: Said, asked: Asked?, inTime: Boolean, reply: Reply) {
        val addressed = said.touched || !heardAny
        heardAny = true
        when {
            asked == null -> carryOut(offers.doubted(resolve(said, doer.memory), said), said, addressed)
            !inTime -> beforeQuestion(said)
            // "Jeszcze raz" may pass for the number one; what passed for no answer is looked at in otherThanAnswer.
            reply != Reply.Other && resolver.resolve(said.text, host.language, doer.memory).isRepeat ->
                if (desk.take(asked)) courtesy(CourtesyKind.REPEAT, said, asked)
            else -> answer(asked, reply, said)
        }
    }

    /** A phrase recorded before the question was heard: a command still runs and ends the question, anything
     *  else leaves it waiting, also a phrase that would only raise a question of its own. */
    private suspend fun beforeQuestion(said: Said) {
        val res = offers.doubted(resolve(said, doer.memory), said)
        if (res.isUnclear || res is Resolution.Ask) {
            host.heard(said.decodeMs, res.route, VoiceRefusal.UNRECOGNIZED.takeUnless { res.isCourtesy })
            host.showWaiting()
            return
        }
        desk.clear()
        carryOut(res, said, addressed = true)
    }

    private suspend fun resolve(said: Said, memory: TurnMemory?): Resolution =
        resolver.resolve(said.text, host.language, memory).also {
            when {
                it.isRepeat -> Unit // surely meant for the assistant, and may be asked for many times
                it.isCourtesy -> courtesies++
                !it.isUnclear -> courtesies = 0
            }
        }

    /** Carries out the driver's [reply] to [asked], spoken or touched. Only the one that takes the
     *  question off the desk does anything. Speed gates read the car now, not when it was asked. */
    suspend fun answer(asked: Asked, reply: Reply, said: Said) {
        if (!desk.take(asked)) return
        understood(offersOpen = asked.kind is PendingKind.Offers && reply !is Reply.Offered)
        if (reply == Reply.Other) return otherThanAnswer(asked, said)
        if (reply != Reply.No) courtesies = 0
        host.heard(said.decodeMs, asked.kind.answerRoute())
        host.show(VoiceUiState.Thinking)
        val kind = asked.kind
        when {
            reply is Reply.Option -> doer.chosen(reply.option, said)
            reply is Reply.Offered -> offers.chosen(reply, said)
            reply == Reply.Yes && kind is PendingKind.Suggest -> doer.perform(kind.result, said, kind.phrase, confirmed = true)
            reply is Reply.Number && kind is PendingKind.Number -> doer.perform(ParseResult.Command(kind.slot.command(reply.value)), said)
            reply == Reply.OutOfRange -> asker.again(asked, outOfRange = true)
            else -> asker.decline(kind)
        }
    }

    /** No answer: a correction ("nie, pasażera") or a new command runs instead and the question is
     *  gone; "no" with something unclear is a no; the rest is asked again once. A courtesy leaves the question open, unless there were too many. */
    private suspend fun otherThanAnswer(asked: Asked, said: Said) {
        val suggested = (asked.kind as? PendingKind.Suggest)?.let { TurnMemory(it.result, it.phrase) }
        val res = resolve(said, suggested ?: doer.memory)
        val sameOffer = (asked.kind as? PendingKind.Offers)?.let { OfferAnswers.sameAs(res, it) }
        when {
            sameOffer != null -> {
                understood()
                host.heard(said.decodeMs, asked.kind.answerRoute())
                host.show(VoiceUiState.Thinking)
                offers.chosen(sameOffer, said)
            }
            res.isRepeat -> courtesy(CourtesyKind.REPEAT, said, asked)
            !res.isUnclear -> carryOut(res, said, addressed = true)
            AnswerReader.startsWithNo(said.text) -> asker.decline(asked.kind)
            res.isCourtesy && courtesies > MAX_COURTESIES -> carryOut(res, said, addressed = false)
            asked.repeated && res.isCourtesy -> {
                desk.keep(asked)
                host.showWaiting()
            }
            asked.repeated -> carryOut(Resolution.None(VoiceRefusal.UNRECOGNIZED), said, addressed = true)
            else -> asker.again(asked)
        }
    }

    private suspend fun carryOut(res: Resolution, said: Said, addressed: Boolean) {
        host.heard(said.decodeMs, res.route, (res as? Resolution.None)?.reason)
        if (res is Resolution.None) return missed(said, addressed)
        val courtesy = ((res as? Resolution.Do)?.result as? ParseResult.Courtesy)?.kind
        if (courtesy != null) return courtesy(courtesy, said)
        understood()
        host.show(VoiceUiState.Thinking)
        when (res) {
            is Resolution.Do -> if (!doer.perform(res.result, said)) missed(said, addressed = true)
            is Resolution.Ask -> doer.ask(res.kind, said)
            is Resolution.Auto -> doer.fire(res.match, said)
            is Resolution.Answer, is Resolution.None -> Unit // not in these languages; handled above
        }
    }

    /** One met in silence says nothing about whether the driver still talks to the assistant: the misses stay as they were. */
    private suspend fun courtesy(kind: CourtesyKind, said: Said, asked: Asked? = null) {
        if (kind == CourtesyKind.REPEAT) {
            // What the driver was to say next stays as it was.
            misses = 0
            doer.courtesy.answer(kind, said, asked)
            return
        }
        val before = misses
        understood()
        if (courtesies > MAX_COURTESIES) {
            misses = before
            offered = true   // no offers either: they would be spoken
            return missed(said, addressed = false)
        }
        host.show(VoiceUiState.Thinking)
        val reply = doer.courtesy.answer(kind, said)
        if (reply == CourtesyReply.SILENCE) misses = before
        askedToRepeat = reply == CourtesyReply.SAY_OTHERWISE
    }

    /** Talk and the radio go on after a command: they get no speech, and the second one in a row ends the
     *  conversation. The phrase the assistant asked for is answered aloud too, but once: then it is silent again. */
    private suspend fun missed(said: Said, addressed: Boolean) {
        val again = askedToRepeat
        val aloud = addressed || again
        askedToRepeat = aloud && !again
        misses = if (aloud) 0 else misses + 1
        when (offers.missed(said, aloud, again, mayOffer = !offered)) {
            Missed.NOT_UNDERSTOOD -> offered = false
            Missed.OFFERED -> understood(offersOpen = true)
            Missed.ANSWERED -> understood()
        }
        if (misses >= MAX_MISSES) host.end(SessionStop.SILENCE)
    }

    private companion object {
        const val MAX_MISSES = 2
        const val MAX_COURTESIES = 2
    }
}
