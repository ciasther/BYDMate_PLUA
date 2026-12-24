package com.bydmate.app.voice.free

import com.bydmate.app.voice.ParseResult

/** "tylna szyba" is heated by the button of the mirrors, whatever a phrase about "szyba" means. Pure. */
internal object Rear {
    const val ON = "后视镜加热"
    const val OFF = "关闭后视镜加热"
    val GLASS = setOf("obj.glass", "obj.window", "obj.windows")
    private val BUTTONS = mapOf("吹前挡" to ON, "除霜" to ON, "关闭吹前挡" to OFF)

    fun named(u: Understanding, lexemes: List<Lexeme>): Understanding = when {
        !meant(lexemes) -> u
        u is Understanding.Run -> Understanding.Run(named(u.result), u.via)
        u is Understanding.Confirm -> Understanding.Confirm(named(u.result), u.via)
        else -> u
    }

    fun named(result: ParseResult, lexemes: List<Lexeme>): ParseResult = if (meant(lexemes)) named(result) else result

    private fun meant(lexemes: List<Lexeme>): Boolean = lexemes.any { "at.rear" in it } && lexemes.none { "at.front" in it }

    private fun named(result: ParseResult): ParseResult =
        if (result !is ParseResult.Command || result.commands.none { it in BUTTONS }) result
        else ParseResult.Command(result.commands.map { BUTTONS[it] ?: it }.distinct())
}
