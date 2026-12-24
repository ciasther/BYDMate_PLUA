package com.bydmate.app.voice.run

import kotlinx.coroutines.CancellationException

/** A failed read is a missing one; a cancelled turn stays cancelled. */
internal suspend fun <T> readOrNull(read: suspend () -> T?): T? =
    runCatching { read() }.onFailure { if (it is CancellationException) throw it }.getOrNull()
