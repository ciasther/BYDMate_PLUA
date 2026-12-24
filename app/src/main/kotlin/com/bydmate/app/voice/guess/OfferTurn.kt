package com.bydmate.app.voice.guess

import com.bydmate.app.voice.LocalDoer
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.PendingKind
import com.bydmate.app.voice.VoiceContext
import com.bydmate.app.voice.free.Via
import com.bydmate.app.voice.session.LocalReport
import com.bydmate.app.voice.session.QuestionAsker
import com.bydmate.app.voice.session.Reply
import com.bydmate.app.voice.session.Resolution
import com.bydmate.app.voice.session.Said
import com.bydmate.app.voice.session.TurnHost

/** What became of a phrase the rules did not understand. */
internal enum class Missed { NOT_UNDERSTOOD, OFFERED, ANSWERED }

/** A phrase nobody understood: the driver is offered what it may have meant, or told that it was not understood. */
internal class OfferTurn(
    private val host: TurnHost,
    private val maker: OfferMaker,
    private val asker: QuestionAsker,
    private val report: LocalReport,
    private val doer: LocalDoer,
    private val lessons: Lessons,
) {
    private val second = SecondVoice(maker)

    /** What to do about a new request understood as [res]: the same, or a question when the guesser strongly disagrees. */
    fun doubted(res: Resolution, said: Said): Resolution {
        if (res !is Resolution.Do || res.via != Via.FREE || said.touched) return res
        val both = second.objection(said.text, res.result, host.language) ?: return res
        return Resolution.Ask(PendingKind.Offers(said.text, both, host.language))
    }

    /** [aloud], [again]: see [LocalReport.notUnderstood]; [mayOffer]: the phrase before it was not answered with offers. */
    suspend fun missed(said: Said, aloud: Boolean, again: Boolean, mayOffer: Boolean): Missed {
        // A bare "yes" or "no" with no question open asks for nothing.
        val offers = if (mayOffer && VoiceContext.yesNo(said.text, host.language) == null) maker.offers(said.text, host.language) else emptyList()
        val best = offers.firstOrNull()?.takeIf { aloud || it.share >= SURE }
        if (best == null) {
            report.notUnderstood(said, aloud, again)
            return Missed.NOT_UNDERSTOOD
        }
        // An answer changes nothing in the car: a wrong one costs less than a question.
        if (best.result is ParseResult.Ask && best.share >= LIKELY && doer.perform(best.result, said, best.phrase)) return Missed.ANSWERED
        asker.ask(PendingKind.Offers(said.text, if (best.share >= SURE) listOf(best) else offers, host.language), said)
        return Missed.OFFERED
    }

    /** The driver chose what the phrase meant: it is done as if said, and remembered. */
    suspend fun chosen(reply: Reply.Offered, said: Said) {
        val offer = reply.offer
        try {
            lessons.learn(reply.of.heard, offer, host.language)
            doer.perform(offer.result, said, offer.phrase, confirmed = true)
        } finally {
            lessons.drop()
        }
    }

    private companion object {
        const val SURE = 0.8f
        const val LIKELY = 0.6f
    }
}
