package com.bydmate.app.voice.session

import android.content.Context
import com.bydmate.app.R
import com.bydmate.app.agent.AgentTools
import com.bydmate.app.data.automation.ActionDispatcher
import com.bydmate.app.data.automation.AutomationEngine
import com.bydmate.app.data.automation.RouteNavigatorChoice
import com.bydmate.app.data.automation.RouteNavigatorUris
import com.bydmate.app.data.automation.VoiceFireResult
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.util.appLocalizedContext
import com.bydmate.app.voice.NumberSlot
import com.bydmate.app.voice.ParseResult
import com.bydmate.app.voice.VoiceAutomationMatch
import com.bydmate.app.voice.VoiceCommandLabels
import com.bydmate.app.voice.VoiceEarcon
import com.bydmate.app.voice.VoiceGate
import com.bydmate.app.voice.VoiceJournalEntry
import com.bydmate.app.voice.VoiceLanguage
import com.bydmate.app.voice.VoiceOnlineActions
import com.bydmate.app.voice.VoiceOverlayText
import com.bydmate.app.voice.VoiceRefusal
import com.bydmate.app.voice.VoiceRefusalText
import com.bydmate.app.voice.VoiceUiState
import org.json.JSONObject

/** The car, the dispatcher and the navigator as the commands of the languages with a cloud agent use them. */
internal class CommandTools(
    val context: Context,
    val gate: VoiceGate,
    val dispatcher: ActionDispatcher,
    val engine: AutomationEngine,
    val agentTools: () -> AgentTools,
    val online: VoiceOnlineActions,
) {
    val navigator = NavigatorApp(context, agentTools)
}

/** The app chosen for routes. */
internal class NavigatorApp(private val context: Context, private val agentTools: () -> AgentTools) {
    /** The first of its packages that has a launcher entry here (the check app_launch itself makes), or null when none has. */
    fun installed(): String? = agentTools().chosenNavigatorPackages().firstOrNull(::isInstalled)

    /** PL/UK: the app their routes really go to (Yandex when the chosen one is gone), or null when neither is installed. */
    fun forLocalRoutes(): String? {
        val stored = context.getSharedPreferences(RouteNavigatorUris.PREFS_NAME, Context.MODE_PRIVATE)
            .getString(RouteNavigatorUris.KEY_ROUTE_NAVIGATOR, null)
        val navigator = RouteNavigatorChoice.effective(stored, localOnly = true, ::isInstalled)
        return RouteNavigatorUris.launchPackages(navigator).firstOrNull(::isInstalled)
    }

    /** PL/UK: every map app installed here, the one of [forLocalRoutes] first. */
    fun allInstalled(): List<String> =
        (listOfNotNull(forLocalRoutes()) + RouteNavigatorChoice.KNOWN_PACKAGES.filter(::isInstalled)).distinct()

    private fun isInstalled(pkg: String): Boolean = context.packageManager.getLaunchIntentForPackage(pkg) != null
}

/** Carries out the built-in commands of every language but Polish and Ukrainian, and reports each. */
internal class CommandRunner(
    private val host: TurnHost,
    private val tools: CommandTools,
    private val earcon: VoiceEarcon,
    private val noteAction: (String) -> Unit,
) {
    private val context = tools.context
    private val gate = tools.gate
    private val actionDispatcher = tools.dispatcher

    /** False when [result] is nothing these languages can do here: it goes to the agent. */
    suspend fun run(result: ParseResult, said: Said): Boolean {
        when (result) {
            is ParseResult.Command -> execute(result.commands, said)
            is ParseResult.RelativeTemp -> dispatchRelativeTemp(result.sign, said)
            // Not speed-gated (not a window op): the dispatcher's AudioManager applies it.
            is ParseResult.Volume -> dispatchMedia(ActionDef(command = "media_volume", displayName = said.text, kind = "media_volume",
                payload = result.payload), "media_volume=${result.payload}", said)
            is ParseResult.Navigate -> dispatchHomeWork(result.shortcut, result.go, said)
            ParseResult.OpenNavigator -> dispatchOpenNavigator(said)
            else -> return dispatchOnline(result, said)
        }
        return true
    }

    private suspend fun execute(commands: List<String>, said: Said) {
        val label = VoiceCommandLabels.of(commands)
        val snapshot = gate.vehicleSnapshot()
        val cmdLog = commands.joinToString("+")
        // Fail CLOSED on unknown speed for window- and sunroof-open commands (both speed-gated
        // predicates after the T12 split): ActionDispatcher.safetyBlockReason() returns null
        // (no block) when data == null, so without this guard a voice "открой окна"/"открой люк"
        // at unknown speed would dispatch unchecked. Sunshade needs no speed and is not held.
        // Automations keep the fail-soft data==null semantics untouched.
        if (snapshot == null && commands.any {
                ActionDispatcher.isWindowOpenCommand(it) || ActionDispatcher.isSunroofOpenCommand(it)
            }) {
            earcon.fail()
            val reason = ActionDispatcher.BlockReason.SpeedUnknown.toText(context)
            host.show(VoiceUiState.Blocked(reason))
            host.record(said.entry(label, VoiceJournalEntry.Outcome.BLOCKED)
                .copy(reason = reason, refusal = VoiceRefusal.gate("speed_unknown")), "NLU blocked (speed unknown): cmd=$cmdLog transcript=\"${said.text}\"")
            host.announce(VoiceOverlayText.refused(host.language, said.text, reason), "Не получилось")
            return
        }
        // The live snapshot is passed through so ActionDispatcher's safety gates
        // (>80 km/h window-open block, frunk standstill block) apply to voice
        // commands exactly as they do to automations (voice-agent spec invariant).
        // DispatchResult.reason holds the error string (not .message — real field name is `reason`).
        // Plural seats resolve to several commands: dispatch in order, stop at the first
        // failure so the announce never claims success for a half-done utterance (#98).
        var failReason: String? = null
        for (command in commands) {
            val result = actionDispatcher.dispatch(
                ActionDef(command = command, displayName = command, kind = "param"),
                data = snapshot
            )
            if (!result.success) {
                failReason = result.reason ?: VoiceRefusalText.noReason(host.language)
                break
            }
        }
        if (failReason == null) {
            earcon.ok()
            host.show(VoiceUiState.Done(said.text))
            host.record(said.entry(label, VoiceJournalEntry.Outcome.OK),
                "NLU dispatched: cmd=$cmdLog transcript=\"${said.text}\"")
            host.announce(VoiceOverlayText.done(host.language, said.text), "Готово", done = true)
            // Fire-and-forget: the note must never make the voice announce path wait on the
            // agent's mutex, which may be held by a concurrent ask().
            noteAction(said.text)
        } else {
            earcon.fail()
            host.show(VoiceUiState.Blocked(failReason))
            host.record(said.entry(label, VoiceJournalEntry.Outcome.BLOCKED)
                .copy(reason = failReason, refusal = VoiceRefusal.DISPATCH_FAILED), "NLU blocked: cmd=$cmdLog transcript=\"${said.text}\" reason=$failReason")
            host.announce(VoiceOverlayText.refused(host.language, said.text, failReason), "Не получилось")
        }
    }

    /** Relative temperature: read the live AC setpoint, step +-1, clamp 16..33,
     *  then dispatch as an absolute set. Fail-soft if the setpoint is unknown. */
    private suspend fun dispatchRelativeTemp(sign: Int, said: Said) {
        val acTemp = gate.vehicleSnapshot()?.acTemp?.takeIf { it in NumberSlot.TEMP.range }
        if (acTemp == null) {
            earcon.fail()
            val lang = host.language
            val reason = VoiceOverlayText.tempUnknown(lang)
            host.show(VoiceUiState.Blocked(reason))
            host.record(said.entry("ac_temp_step=$sign", VoiceJournalEntry.Outcome.BLOCKED)
                .copy(
                    reason = reason,
                    refusal = VoiceRefusal.gate("ac_temp_unknown"),
                ), "NLU blocked (acTemp unknown): transcript=\"${said.text}\"")
            host.announce(VoiceOverlayText.refused(lang, said.text, reason), "Не получилось")
            return
        }
        val target = (acTemp + sign).coerceIn(16, 33)
        execute(listOf("设置温度$target"), said)
    }

    /** Transport keys and music ([VoiceOnlineActions]). A music start closes the session after the reply
     *  like the agent's play_music, or the orb would duck the music. */
    private suspend fun dispatchOnline(result: ParseResult, said: Said): Boolean {
        val plan = tools.online.plan(result, host.language) as? VoiceOnlineActions.Plan.Run ?: return false
        if (dispatchMedia(plan.action, plan.label, said) && plan.closeSession) host.endAfterReply(SessionStop.PLAY_MUSIC)
        return true
    }

    /** «поехали домой / на работу»: the agent's own Home/Work route ([AgentTools.routeHomeWork]),
     *  the BYDMate Place «Дом» / «Работа» first, then the navigator's saved point, route started. */
    private suspend fun dispatchHomeWork(shortcut: String, go: Boolean, said: Said) {
        val route = tools.agentTools().routeHomeWork(shortcut, go)
        val name = route.placeName
        val lang = host.language
        val failure = route.error?.let { error ->
            Failure(error, when {
                tools.navigator.installed() == null -> VoiceOverlayText.noNavigator(lang)
                route.viaPlace -> VoiceOverlayText.routeFailed(lang)
                route.addressMissing -> VoiceOverlayText.addressNotFound(
                    lang, VoiceOverlayText.homeWorkPlaceName(lang, shortcut) ?: name,
                )
                // The action named its own reason (no accessibility, split restore): say that one.
                else -> null
            })
        }
        val via = if (route.viaPlace) "place" else "navigator"
        report("navigate=$shortcut", "cmd=navigate shortcut=$shortcut go=$go via=$via", failure, said)
    }

    /** «открой навигатор»: the app chosen for routes, launched like the agent's launch_app does for
     *  «навигатор»: the first of its packages installed here, the Yandex Navigator last. */
    private suspend fun dispatchOpenNavigator(said: Said) {
        val pkg = tools.navigator.installed()
        if (pkg == null) {
            report("app_launch=navigator", "cmd=app_launch package=none",
                Failure("no navigator package installed", VoiceOverlayText.noNavigator(host.language)), said)
            return
        }
        dispatchMedia(ActionDef(command = "", displayName = SessionLabels.navigator(host.language), kind = "app_launch",
            payload = JSONObject().put("packageName", pkg).toString()), "app_launch=$pkg", said)
    }

    /** Runs a dictionary media [action] (never speed-gated) and reports it like any command;
     *  [label] is its journal command. True when it ran. */
    private suspend fun dispatchMedia(action: ActionDef, label: String, said: Said): Boolean {
        val result = actionDispatcher.dispatch(action, data = gate.vehicleSnapshot())
        report(label, "cmd=${action.kind} payload=${action.payload}",
            if (result.success) null else Failure(result.reason ?: VoiceRefusalText.noReason(host.language)), said)
        return result.success
    }

    /** Why a dictionary action did not run: [reason] is journaled and logged; [plain], when set,
     *  is shown and said instead of [reason] and «Не получилось». */
    private class Failure(val reason: String, val plain: String? = null)

    /** Reports a dictionary action like any command; [label] is its journal command, [what]
     *  names it in the log line, [failure] is null when it ran. */
    private suspend fun report(label: String, what: String, failure: Failure?, said: Said) {
        val lang = host.language
        if (failure == null) {
            earcon.ok()
            host.show(VoiceUiState.Done(said.text))
            host.record(said.entry(label, VoiceJournalEntry.Outcome.OK),
                "NLU dispatched: $what transcript=\"${said.text}\"")
            host.announce(VoiceOverlayText.done(lang, said.text), "Готово", done = true)
            noteAction(said.text)
        } else {
            val shown = failure.plain ?: failure.reason
            earcon.fail()
            host.show(VoiceUiState.Blocked(shown))
            host.record(said.entry(label, VoiceJournalEntry.Outcome.BLOCKED)
                .copy(reason = failure.reason, refusal = VoiceRefusal.DISPATCH_FAILED),
                "NLU blocked: $what transcript=\"${said.text}\" reason=${failure.reason}")
            val spoken = failure.plain?.takeIf { lang == VoiceLanguage.RU } ?: "Не получилось"
            host.announce(VoiceOverlayText.refused(lang, said.text, shown), spoken)
        }
    }

    /** A dictionary question answered from the car's readings: said and shown like any other
     *  outcome, journaled as a built-in command with the answer, so a log tells it from the agent. */
    suspend fun answer(res: Resolution.Answer, said: Said) {
        val label = "ask:${res.question.id}"
        earcon.ok()
        host.show(VoiceUiState.Done(said.text))
        host.record(said.entry(label, VoiceJournalEntry.Outcome.OK).copy(answer = res.text),
            "NLU answered: cmd=${label} answer=\"${res.text}\" transcript=\"${said.text}\"")
        host.announce(res.text, res.text, done = true)
    }

    suspend fun fireAutomation(match: VoiceAutomationMatch, said: Said) {
        val lang = host.language
        val ruleId = match.ruleId
        fun entry(outcome: VoiceJournalEntry.Outcome, reason: String? = null, refusal: String? = null) =
            said.entry(VoiceJournalEntry.Route.AUTOMATION, outcome).copy(reason = reason, command = match.ruleName, refusal = refusal)
        when (tools.engine.fireVoiceRule(ruleId, gate.vehicleSnapshot())) {
            VoiceFireResult.Fired -> {
                // Fired means the rule's actions were handed off to the engine's own
                // scope, not that they already finished (they may still contain a delay);
                // say "Выполняю", not "Выполнено".
                earcon.ok(); host.show(VoiceUiState.Done(said.text))
                host.record(entry(VoiceJournalEntry.Outcome.OK),
                    "NLU automation fired: ruleId=$ruleId transcript=\"${said.text}\"")
                host.announce(VoiceOverlayText.running(lang, said.text), "Выполняю", done = true)
                noteAction(said.text)
            }
            VoiceFireResult.Confirming -> {
                earcon.ok(); host.show(VoiceUiState.Done(said.text))
                host.record(entry(VoiceJournalEntry.Outcome.OK),
                    "NLU automation confirming: ruleId=$ruleId transcript=\"${said.text}\"")
                host.announce(VoiceOverlayText.done(lang, said.text), "Готово", done = true)
                noteAction(said.text)
            }
            VoiceFireResult.ParkRequired -> {
                // Same app-locale resolution as BlockReason.toText — the application
                // context follows the head unit's system locale, not the app language (#162).
                val reason = context.appLocalizedContext().getString(R.string.voice_block_park_required)
                earcon.fail(); host.show(VoiceUiState.Blocked(reason))
                host.record(entry(VoiceJournalEntry.Outcome.BLOCKED, reason, VoiceRefusal.gate("park_required")),
                    "NLU automation blocked (park required): ruleId=$ruleId transcript=\"${said.text}\"")
                host.announce(VoiceOverlayText.refused(lang, said.text, reason), "Не получилось")
            }
            VoiceFireResult.SpeedUnknown -> {
                val reason = ActionDispatcher.BlockReason.SpeedUnknown.toText(context)
                earcon.fail(); host.show(VoiceUiState.Blocked(reason))
                host.record(entry(VoiceJournalEntry.Outcome.BLOCKED, reason, VoiceRefusal.gate("speed_unknown")),
                    "NLU automation blocked (speed unknown): ruleId=$ruleId transcript=\"${said.text}\"")
                host.announce(VoiceOverlayText.refused(lang, said.text, reason), "Не получилось")
            }
            VoiceFireResult.NotFound -> {
                earcon.fail(); host.show(VoiceUiState.NotUnderstood(said.text))
                host.record(entry(VoiceJournalEntry.Outcome.NOT_UNDERSTOOD, refusal = VoiceRefusal.RULE_NOT_FOUND),
                    "NLU automation rule not found: ruleId=$ruleId transcript=\"${said.text}\"")
                if (said.text.isNotBlank()) {
                    host.announce(VoiceOverlayText.notUnderstood(lang, said.text), "Не понял")
                }
            }
        }
    }
}
