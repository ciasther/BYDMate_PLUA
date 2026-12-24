package com.bydmate.app.cluster

/**
 * Cluster state that lives as long as the process: every test class of one JVM shares it, while each gets its own
 * application. A test that writes it clears it afterwards, a test that prints it clears it first.
 */
internal object ClusterProcessState {

    /** The next user opens the journal of its own application, not the one a previous test wrote to. */
    fun forgetJournal() {
        for (name in listOf("journal", "frame")) set(ClusterProjectionManager::class.java, name, ClusterProjectionManager, null)
        set(ClusterJournal::class.java, "instance", null, null)
    }

    /** The wheel key counters as on a cold start. */
    fun clearKeyCounters() {
        val counters = SteeringWheelKeyService.keyCounters
        for (name in listOf("received", "matched", "passed", "text", "otherCodes")) set(KeyCounters::class.java, name, counters, 0)
        val byCode = KeyCounters::class.java.getDeclaredField("byCode").apply { isAccessible = true }.get(counters)
        (byCode as MutableMap<*, *>).clear()
    }

    private fun set(owner: Class<*>, name: String, target: Any?, value: Any?) =
        owner.getDeclaredField(name).apply { isAccessible = true }.set(target, value)
}
