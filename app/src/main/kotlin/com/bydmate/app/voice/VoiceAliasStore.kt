package com.bydmate.app.voice

import com.bydmate.app.data.repository.SettingsRepository
import com.bydmate.app.voice.free.LocalUnderstanding
import com.bydmate.app.voice.free.TurnMemory
import com.bydmate.app.voice.free.Understanding
import com.bydmate.app.voice.free.Via
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Why an alias cannot be saved; the UI maps each to its own message. */
enum class AliasError {
    LANGUAGE_UNSUPPORTED,
    HEARD_EMPTY,
    HEARD_TOO_LONG,
    HEARD_IS_COMMAND,
    HEARD_IS_AUTOMATION,
    HEARD_NEGATED,
    HEARD_IS_ANSWER,
    TARGET_UNKNOWN,
    DUPLICATE,
    LIMIT,
}

private object AliasRules {
    fun packOf(language: VoiceLanguage): VoiceLangPack? = VoiceLangPack.of(language)?.takeIf { language.localOnly }

    private val understanding = LocalUnderstanding()
    private val ANY_STEP = TurnMemory(ParseResult.RelativeTemp(1), "")

    /** Said word for word as the assistant knows it; what it only makes out freely an alias may take over. */
    fun isKnownPhrase(text: String, pack: VoiceLangPack): Boolean =
        when (val meaning = understanding.understand(text, pack.language)) {
            is Understanding.Run -> meaning.via == Via.EXACT
            is Understanding.Which -> meaning.via == Via.EXACT
            is Understanding.HowMuch -> true
            else -> false
        }

    /** Means something only after another turn: "tak", "jeszcze". */
    fun isAnswer(text: String, pack: VoiceLangPack): Boolean {
        if (VoiceContext.yesNo(text, pack.language) != null) return true
        val meaning = understanding.understand(text, pack.language, ANY_STEP)
        return meaning is Understanding.Run && meaning.via == Via.CONTEXT
    }

    fun targetError(target: String, pack: VoiceLangPack): AliasError? {
        val meaning = understanding.understand(target, pack.language)
        return if (meaning is Understanding.Run && meaning.via != Via.NEAR) null else AliasError.TARGET_UNKNOWN
    }
}

private object AliasJson {
    fun encode(aliases: List<VoiceAliasStore.Alias>): String = JSONArray().apply {
        aliases.forEach {
            put(JSONObject().put("heard", it.heard).put("target", it.target).put("lang", it.language.code))
        }
    }.toString()

    /** At most [VoiceAliasStore.MAX_ALIASES] well-formed entries; a foreign backup cannot bring more or longer ones. */
    fun decode(json: String?): List<VoiceAliasStore.Alias> = runCatching {
        val array = JSONArray(json.orEmpty().ifBlank { "[]" })
        (0 until array.length()).asSequence().mapNotNull { entry(array.optJSONObject(it)) }
            .take(VoiceAliasStore.MAX_ALIASES).toList()
    }.getOrDefault(emptyList())

    private fun entry(o: JSONObject?): VoiceAliasStore.Alias? {
        if (o == null) return null
        val language = VoiceLanguage.entries.firstOrNull { it.code == o.optString("lang") && it.localOnly } ?: return null
        val heard = o.optString("heard")
        val target = o.optString("target")
        if (heard.isBlank() || target.isBlank()) return null
        val words = VoiceLangPack.of(language)?.words(heard) ?: return null
        return if (words.size > VoiceAliasStore.MAX_HEARD_WORDS) null else VoiceAliasStore.Alias(heard, target, language)
    }
}

/**
 * Phrases the driver taught the assistant: what the recognizer heard, and the phrase it meant. Only an
 * utterance that equals [Alias.heard] word for word is replaced by its target, and the target then takes
 * the usual way, every safety gate included. PL/UK only; stored as one JSON setting (part of the settings backup).
 */
@Singleton
class VoiceAliasStore @Inject constructor(
    private val settings: SettingsRepository,
    private val automations: VoiceAutomationResolver,
) {
    data class Alias(val heard: String, val target: String, val language: VoiceLanguage)

    private val lock = Mutex()

    fun observe(): Flow<List<Alias>> = settings.observeString(KEY).map { AliasJson.decode(it) }

    suspend fun list(): List<Alias> = AliasJson.decode(settings.getString(KEY, ""))

    /** Null when ([heard] -> [target]) can be saved now. */
    suspend fun validate(heard: String, target: String, language: VoiceLanguage): AliasError? =
        verdict(heard, target, language, list())

    /** Saves the alias; the error when it is refused. */
    suspend fun add(heard: String, target: String, language: VoiceLanguage): AliasError? = lock.withLock {
        val current = list()
        verdict(heard, target, language, current)
            ?: run {
                save(current + Alias(heard.trim(), target.trim(), language))
                null
            }
    }

    suspend fun remove(alias: Alias) = lock.withLock { save(list().filterNot { it == alias }) }

    /** The target [text] is taught to mean, or null: no alias equals the whole utterance, or its target no longer parses. */
    suspend fun substitute(text: String, language: VoiceLanguage): String? {
        val pack = AliasRules.packOf(language) ?: return null
        val spoken = pack.words(text)
        if (spoken.isEmpty() || AliasRules.isKnownPhrase(text, pack)) return null
        val alias = list().firstOrNull {
            it.language == language && pack.words(it.heard) == spoken && heardError(it.heard, spoken, pack) == null
        } ?: return null
        return alias.target.takeIf { AliasRules.targetError(it, pack) == null }
    }

    private suspend fun verdict(heard: String, target: String, language: VoiceLanguage, current: List<Alias>): AliasError? {
        val pack = AliasRules.packOf(language) ?: return AliasError.LANGUAGE_UNSUPPORTED
        val words = pack.words(heard)
        return heardError(heard, words, pack) ?: AliasRules.targetError(target, pack) ?: when {
            current.any { it.language == language && pack.words(it.heard) == words } -> AliasError.DUPLICATE
            current.size >= MAX_ALIASES -> AliasError.LIMIT
            else -> null
        }
    }

    private suspend fun heardError(heard: String, words: List<String>, pack: VoiceLangPack): AliasError? = when {
        words.isEmpty() -> AliasError.HEARD_EMPTY
        words.size > MAX_HEARD_WORDS -> AliasError.HEARD_TOO_LONG
        words.any { it in pack.negations } -> AliasError.HEARD_NEGATED
        AliasRules.isAnswer(heard, pack) -> AliasError.HEARD_IS_ANSWER
        AliasRules.isKnownPhrase(heard, pack) -> AliasError.HEARD_IS_COMMAND
        automations.match(heard) != null -> AliasError.HEARD_IS_AUTOMATION
        else -> null
    }

    private suspend fun save(aliases: List<Alias>) = settings.setString(KEY, AliasJson.encode(aliases))

    companion object {
        const val KEY = "voice_aliases"
        const val MAX_ALIASES = 100
        const val MAX_HEARD_WORDS = 20
    }
}
