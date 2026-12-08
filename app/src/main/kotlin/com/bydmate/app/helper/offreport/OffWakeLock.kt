package com.bydmate.app.helper.offreport

import android.os.Binder
import android.os.IBinder
import android.util.Log

internal const val OFF_AWAKE_TAG = "OffWifi"
private const val PARTIAL_WAKE_LOCK = 1
internal const val OFF_SHELL_PACKAGE = "com.android.shell"

/**
 * Partial wakelock through IPowerManager by reflection (hidden API; the shell uid may hold it).
 * The method is found by name and filled by parameter type, as its arity differs between Android
 * versions. Null = unavailable (logged `wakelock_unavailable`); closing releases it.
 */
@Suppress("SpreadOperator") // reflection varargs
internal fun acquireOffWakeLock(tag: String): AutoCloseable? = runCatching {
    val pm = offPowerManager()
    val acquire = pm.javaClass.methods.firstOrNull {
        it.name == "acquireWakeLock" && it.parameterTypes.firstOrNull() == IBinder::class.java
    } ?: error("no acquireWakeLock")
    val release = pm.javaClass.getMethod("releaseWakeLock", IBinder::class.java, Int::class.javaPrimitiveType)
    val token = Binder()
    var ints = 0
    var strings = 0
    val args = acquire.parameterTypes.mapIndexed { i, type ->
        when {
            i == 0 -> token
            type == Int::class.javaPrimitiveType -> if (ints++ == 0) PARTIAL_WAKE_LOCK else 0
            type == String::class.java -> listOf(tag, OFF_SHELL_PACKAGE).getOrNull(strings++)
            else -> null
        }
    }
    acquire.invoke(pm, *args.toTypedArray())
    AutoCloseable { runCatching { release.invoke(pm, token, 0) } }
}.onFailure { Log.w(OFF_AWAKE_TAG, "offwifi: wakelock_unavailable: ${it.javaClass.simpleName}") }.getOrNull()

/** The IPowerManager proxy through hidden APIs; throws when the power service is missing. */
internal fun offPowerManager(): Any {
    val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
        .invoke(null, "power") as? IBinder ?: error("no power service")
    return Class.forName("android.os.IPowerManager\$Stub")
        .getMethod("asInterface", IBinder::class.java).invoke(null, binder) ?: error("no IPowerManager")
}
