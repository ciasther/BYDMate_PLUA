package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.RuGoldenCorpus
import com.bydmate.app.voice.VoiceLanguage
import org.junit.Assert.assertTrue

/** Reads `voice/sentence_rules/` and writes results down so that two sentences can be compared. */
internal object RuleData {
    private const val SHOWN = 40

    fun lines(name: String, language: VoiceLanguage): List<String> {
        val resource = "voice/sentence_rules/${name}_${language.code}.txt"
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(resource)) { "missing $resource" }
        return stream.bufferedReader(Charsets.UTF_8).readLines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
    }

    /** The rows by their first word. */
    fun rows(name: String, language: VoiceLanguage): Map<String, List<String>> =
        lines(name, language).groupBy({ it.substringBefore(' ') }, { it.substringAfter(' ') })

    /** What is done or offered, one by one and in order; a courtesy around it is not counted. */
    fun parts(u: Understanding): List<String> = when (u) {
        is Understanding.Run -> parts(u.result)
        is Understanding.Confirm -> parts(u.result)
        is Understanding.Which -> listOf(u.options.joinToString("|") { it.commands.joinToString("+") })
        is Understanding.HowMuch -> listOf("how much ${u.slot}")
        Understanding.None -> emptyList()
    }

    private fun parts(r: ParseResult): List<String> = when (r) {
        is ParseResult.Sequence -> r.parts.flatMap(::parts)
        is ParseResult.Command -> r.commands
        is ParseResult.Courtesy -> emptyList()
        else -> listOf(RuGoldenCorpus.render(r))
    }

    fun shown(u: Understanding): String = "${u::class.simpleName} ${parts(u)}"

    /** Fails with the sentences that went wrong; [all] guards against an empty set. */
    fun assertNone(name: String, all: Int, wrong: List<String>) {
        println("SENTENCE_RULES $name ${all - wrong.size}/$all")
        wrong.forEach { println("SENTENCE_RULES_WRONG $name $it") }
        assertTrue("$name: nothing was checked", all > 0)
        assertTrue("$name: ${wrong.size} of $all wrong\n" + wrong.take(SHOWN).joinToString("\n"), wrong.isEmpty())
    }
}
