package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.StepTarget

/** How much, said behind the command: "ale nie całe", "ale nie za mocno", "ale cicho". Pure. */
internal object Manner {
    private val PARTLY = Regex(" ((ale|tylko|tylko że|але|тільки) )?(nie (całe|cały|całą|całkiem|całkowicie|do końca|na całość|w pełni|na maksa)|не (повністю|цілком|до кінця|на повну|зовсім|всі|усі))$")
    private val GENTLY = Regex(" ((ale|tylko|але|тільки) )?((nie|не) (za |zbyt |занадто |надто |дуже )?(mocno|bardzo|gorąco|silnie|сильно|дуже|гаряче)|(ale|але) (słabo|lekko|delikatnie|слабо|легко|легенько|трохи))$")
    private val LOUD = Regex(" ((ale|tylko|а|але|тільки) )?(głośno|голосно|гучно)$")
    private val QUIET = Regex(" ((ale|tylko|але|тільки) (cicho|ciszej|cichutko|тихо|тихіше|тихенько)|cicho|cichutko|тихо|тихенько)$")
    private val LOUDER = Regex(" (ale|але) (głośniej|голосніше|гучніше)$")

    /** The words with the amount in plain words, or without a needless one. */
    fun plain(tokens: List<String>, half: String, opens: (List<String>) -> Boolean, heats: (List<String>) -> Boolean): List<String> {
        val said = tokens.joinToString(" ")
        val partly = PARTLY.find(said)?.let { said.take(it.range.first).split(' ') }?.takeIf(opens)?.plus(half.split(' '))
        return partly ?: GENTLY.find(said)?.let { said.take(it.range.first).split(' ') }?.takeIf(heats) ?: tokens
    }

    /** "puść muzykę głośno", "włącz klimę, ale cicho": the command and how loud, when [judged] finds one of these two. */
    fun loud(tokens: List<String>, judged: (List<String>) -> Understanding): Understanding? {
        val said = tokens.joinToString(" ")
        val up = LOUD.find(said) ?: LOUDER.find(said)
        val cut = up ?: QUIET.find(said) ?: return null
        val core = (judged(said.take(cut.range.first).split(' ')) as? Understanding.Run)?.result
        val more = when {
            core == ParseResult.Music -> ParseResult.Volume(if (up != null) "+1" else "-1")
            core in AIR && up == null -> ParseResult.Step(StepTarget.FAN, -1)
            else -> return null
        }
        return Understanding.Run(Results.join(listOfNotNull(core, more)), Via.FREE)
    }

    /** "podgrzewanie na maksa": the same question what to heat, each at its highest. */
    fun most(tokens: List<String>, judged: (List<String>) -> Understanding): Understanding? {
        val said = MOST.matchEntire(tokens.joinToString(" ")) ?: return null
        val which = judged(listOf(if (said.groupValues[2].startsWith("п") || said.groupValues[2].startsWith("о")) "увімкни" else "włącz", said.groupValues[2])) as? Understanding.Which
        return which?.copy(options = which.options.map { o -> o.copy(commands = o.commands.map { TOP[it] ?: it }) })
    }

    private val MOST = Regex("(włącz |увімкни )?(podgrzewanie|grzanie|підігрів|обігрів) (na maksa|na maksimum|na maksymalne|na całego|na full|на максимум|на повну|на всю)")
    private val TOP = mapOf("主驾座椅加热1档" to "主驾座椅加热3档", "副驾座椅加热1档" to "副驾座椅加热3档", "方向盘加热" to "方向盘加热5档")

    private val AIR = listOf("自动空调", "打开空调通风").map { ParseResult.Command(listOf(it)) }
}
