package com.bydmate.app.voice

import android.util.Log
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.voice.free.Lexicon

sealed interface ParseResult {
    /** One utterance can run several dispatchable commands (both seats, the windows "кроме"
     *  one, "A и B"). Single-command callers keep using [command]. */
    data class Command(val commands: List<String>) : ParseResult {
        constructor(command: String) : this(listOf(command))
        val command: String? get() = commands.singleOrNull()
    }
    /** [sign]: the signed number of degrees to add ("+2", "-3"). */
    data class RelativeTemp(val sign: Int) : ParseResult
    /** [payload]: "+1", "-3", "25" (a level), "50%" (a share of the scale), "mute" or "unmute". */
    data class Volume(val payload: String) : ParseResult
    /** PL/UK: one notch up or down ([delta]) from the level the car reports. */
    data class Step(val target: StepTarget, val delta: Int) : ParseResult
    /** A question answered from the car's readings; nothing is dispatched. */
    data class Ask(val question: VehicleQuestion) : ParseResult
    /** Yandex Music's personal mix, started like the agent's play_music with no query. */
    data object Music : ParseResult
    /** A transport key for the playing media: [key] is play, pause, toggle, next or prev. */
    data class Media(val key: String) : ParseResult
    /** PL/UK free text after a known prefix ([VoiceTailCommands]): a map search; [go] starts the route
     *  to its first hit where the navigator can ("jedź do ..."), "find on the map" only shows it. */
    data class NavigateSearch(val query: String, val go: Boolean) : ParseResult
    /** [app]: the music app named in the phrase, null for the one chosen in settings. */
    data class PlayMusic(val query: String, val app: String? = null) : ParseResult
    data class YouTube(val query: String) : ParseResult
    /** A route to the driver's Home or Work ([shortcut] "home" / "work"), as the agent routes «домой». */
    data class Navigate(val shortcut: String, val go: Boolean = true) : ParseResult
    /** The navigator chosen for routes, launched like the agent's launch_app for «навигатор». */
    data object OpenNavigator : ParseResult
    /** PL/UK: close that navigator. */
    data object CloseNavigator : ParseResult
    /** An ambiguous phrase ("lewa szyba"): the driver is asked which of [options] is meant; not a command.
     *  [approx]: it came from a near miss, not from an exact phrase. */
    data class Choice(val options: List<ChoiceOption>, val approx: Boolean = false) : ParseResult
    /** PL/UK: start the installed app the driver named ([name] is the spoken text, matched later against the launcher). */
    data class AppLaunch(val name: String) : ParseResult
    /** PL/UK: open the app store's search for [query]; nothing is installed by the assistant. */
    data class AppInstall(val query: String) : ParseResult
    /** A feature the car does not expose to this app ([id] in [VoiceUnsupported]): said so, nothing is sent. */
    data class Unsupported(val id: String) : ParseResult
    /** An app-level action ([com.bydmate.app.data.automation.AppActions.voice]) run through the dispatcher; no vehicle command. */
    data class AppAction(val action: ActionDef) : ParseResult
    /** PL/UK: take back the last thing done. */
    data object Undo : ParseResult
    /** PL/UK: the driver drops the question or the request. */
    data object Cancel : ParseResult
    /** PL/UK: the driver ends the conversation. */
    data object End : ParseResult
    /** PL/UK: a route to the saved place [name]. */
    data class Place(val name: String, val go: Boolean = true) : ParseResult
    data class SavePlace(val name: String) : ParseResult
    /** PL/UK: run the driver's automation [name]. */
    data class RunRule(val name: String) : ParseResult
    data class CloseApp(val name: String) : ParseResult
    /** Different things asked in one sentence, in the order said; plain vehicle commands in a row are one [Command]. */
    data class Sequence(val parts: List<ParseResult>) : ParseResult
    /** Open the screen listing what can be said. */
    data object Help : ParseResult
    /** PL/UK: words to the assistant itself ("dzięki", "słyszysz mnie?"): answered or let pass, nothing is done. */
    data class Courtesy(val kind: CourtesyKind) : ParseResult
    data object Unrecognized : ParseResult
}

/** What a [ParseResult.Courtesy] says: thanks, "all is well", "are you there?", "who are you?", "that was wrong", "say it again". */
enum class CourtesyKind(val id: String) { THANKS("thanks"), FINE("fine"), HELLO("hello"), WHO("who"), WRONG("wrong"), REPEAT("repeat") }

/** What a [ParseResult.Step] turns up or down. */
enum class StepTarget(val id: String) {
    FAN("fan"),
    SEAT_HEAT_DRIVER("seat_heat:主驾"),
    SEAT_HEAT_PASSENGER("seat_heat:副驾"),
    SEAT_VENT_DRIVER("seat_vent:主驾"),
    SEAT_VENT_PASSENGER("seat_vent:副驾"),
    WHEEL_HEAT("wheel_heat"),
}

/** One answer to a [ParseResult.Choice]: [labels] name it (the first is spoken in the question, any is
 *  accepted as the answer); [commands] run when it is chosen. */
data class ChoiceOption(val labels: List<String>, val commands: List<String>)

/**
 * Offline voice commands for languages with a built-in dictionary ([VoiceLangPack]). A phrase
 * runs only when it equals, word for word after normalization, a phrase of that pack's dictionary
 * ([VoiceDictionary]). Compounds joined by the pack's joiners run when every part is a dictionary
 * command of its own; anything else (including languages without an offline pack) is
 * [ParseResult.Unrecognized] and goes to the agent. Deterministic and pure.
 */
object NluParser {

    private const val TAG = "NluParser"

    // A corrupt resource must never surface as internal_error: a failed load is logged once
    // per pack (by lazy) and every phrase after it goes to the agent instead, same as one the
    // dictionary itself does not recognize.
    private val dictionaries: Map<VoiceLangPack, Lazy<VoiceDictionary?>> =
        VoiceLangPack.entries.associateWith { pack -> lazy { loadDictionary(pack) } }

    private fun loadDictionary(pack: VoiceLangPack): VoiceDictionary? {
        val start = System.currentTimeMillis()
        return runCatching { VoiceDictionary.load(pack) }
            .onSuccess {
                val ms = System.currentTimeMillis() - start
                Log.i(
                    TAG,
                    "dictionary loaded (${pack.language.code}): templates=${it.templateCount} keys=${it.keyCount} in $ms ms",
                )
            }
            .onFailure { Log.e(TAG, "dictionary failed to load (${pack.language.code})", it) }
            .getOrNull()
    }

    /** Load the dictionary ahead of the first command so it never waits on the parse, and log a
     *  self-test so a car log settles whether it loaded without waiting for a real command. */
    fun warmUp(language: VoiceLanguage = VoiceLanguage.RU) {
        val pack = VoiceLangPack.of(language)
        if (pack == null) {
            Log.i(TAG, "warm-up skipped: no offline dictionary for ${language.code}")
            return
        }
        val dict = dictionaries.getValue(pack).value
        if (dict == null) {
            Log.w(TAG, "self-test (${language.code}): dictionary unavailable")
            return
        }
        val result = parse(pack.selfTestPhrase, dict, pack)
        val summary = (result as? ParseResult.Command)?.commands?.joinToString(",") ?: result::class.simpleName
        Log.i(TAG, "self-test: ${pack.selfTestPhrase} -> $summary")
        if (language.localOnly) Lexicon.of(pack)
    }

    /** Only what the dictionary says word for word; what the driver says in own words is read by
     *  [com.bydmate.app.voice.free.LocalUnderstanding] (PL/UK). */
    fun parse(text: String, language: VoiceLanguage = VoiceLanguage.RU): ParseResult {
        val pack = VoiceLangPack.of(language) ?: return ParseResult.Unrecognized
        return parse(text, dictionaries.getValue(pack).value, pack)
    }

    /** The dictionary of [pack], null when it failed to load. */
    internal fun dictionary(pack: VoiceLangPack): VoiceDictionary? = dictionaries.getValue(pack).value

    /** [dict] is the loaded dictionary or null, exposed here so a failed load can be exercised
     *  without pointing [NluParser] at a broken resource. */
    internal fun parse(
        text: String,
        dict: VoiceDictionary?,
        pack: VoiceLangPack = VoiceLangPack.RU,
    ): ParseResult {
        if (dict == null) {
            // Logged per call on purpose: the load itself may have happened before a log
            // recording started, and this line is what tells a load failure from a miss.
            Log.w(TAG, "dictionary unavailable, phrase goes to the agent")
            return ParseResult.Unrecognized
        }
        val words = pack.words(text)
        if (words.isEmpty()) return ParseResult.Unrecognized
        val tokens = pack.tokens(text)
        val result = exact(words, dict, pack)
            ?: VoiceTailCommands.parse(tokens, pack, dict.vocabulary)
            ?: VoiceTailCommands.parseApp(tokens, pack, dict.vocabulary)
            ?: ParseResult.Unrecognized
        if (result is ParseResult.Unrecognized) Log.i(TAG, "no match: words=${words.joinToString(" ").take(80)}")
        return result
    }

    /** The dictionary phrase [words] are, or a compound of them. */
    internal fun exact(words: List<String>, dictionary: VoiceDictionary, pack: VoiceLangPack): ParseResult? =
        dictionary.match(words) ?: compound(words, dictionary, pack)

    /** Every part between the pack's compound joiners as its commands, or null when some part is
     *  not a command of its own (a step, the volume, a question and a verbless phrase never are). */
    private fun compound(words: List<String>, dictionary: VoiceDictionary, pack: VoiceLangPack): ParseResult? {
        val parts = pack.split(words)
        if (parts.size < 2) return null
        val commands = parts.map { part ->
            (dictionary.match(part, inCompound = true) as? ParseResult.Command)?.commands ?: return null
        }
        return ParseResult.Command(commands.flatten())
    }
}
