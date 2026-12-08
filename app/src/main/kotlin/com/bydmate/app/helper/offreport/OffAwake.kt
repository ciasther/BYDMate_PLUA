package com.bydmate.app.helper.offreport

import android.os.SystemClock
import android.util.Log

private const val NO_CHANGE_LIGHTS = 1
private const val WAKE_REASON = "bydmate:offusb"
private const val WAKE_ARITY_MIN = 3
private const val WAKE_ARITY_MAX = 4

/** The system calls a session makes to keep the car awake after power-off; the daemon wires real ones. */
internal class OffAwakeHooks(
    val acquireWakeLock: () -> AutoCloseable?,
    val wakeUp: () -> Unit,
    val userActivity: () -> Unit,
)

private var unavailableLogged = false

/** PowerManager.wakeUp through IPowerManager by reflection; the signature differs between Android versions. */
internal fun offWakeUp() = callPower("wakeUp") { types ->
    var strings = 0
    types.map { t ->
        when (t) {
            Long::class.javaPrimitiveType -> SystemClock.uptimeMillis()
            String::class.java -> listOf(WAKE_REASON, OFF_SHELL_PACKAGE).getOrNull(strings++)
            else -> 0
        }
    }
}

/** PowerManager.userActivity with NO_CHANGE_LIGHTS (the last int); the leading int, when present, is the display. */
internal fun offUserActivity() = callPower("userActivity") { types ->
    val flagsAt = types.indexOfLast { it == Int::class.javaPrimitiveType }
    types.mapIndexed { i, t ->
        when {
            t == Long::class.javaPrimitiveType -> SystemClock.uptimeMillis()
            i == flagsAt -> NO_CHANGE_LIGHTS
            else -> 0
        }
    }
}

@Suppress("SpreadOperator") // reflection varargs
private fun callPower(name: String, args: (Array<Class<*>>) -> List<Any?>) {
    val pm = offPowerManager()
    val method = pm.javaClass.methods.firstOrNull {
        it.name == name && it.parameterTypes.size in WAKE_ARITY_MIN..WAKE_ARITY_MAX
    }
    if (method == null) {
        if (!unavailableLogged) Log.w(OFF_AWAKE_TAG, "offwifi: awake_unavailable")
        unavailableLogged = true
        return
    }
    method.invoke(pm, *args(method.parameterTypes).toTypedArray())
}
