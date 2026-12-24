package com.bydmate.app.ui.navigation

import android.content.Context
import android.content.Intent
import com.bydmate.app.MainActivity

/** A route another part of the app asks [MainActivity] to open; only the listed routes are honoured. */
object ExternalRoute {
    const val EXTRA_ROUTE = "com.bydmate.app.extra.ROUTE"
    const val VOICE_HELP = "voice_help"
    const val ASSISTANT_SETUP = "assistant_setup"

    private val ALLOWED = setOf(VOICE_HELP, ASSISTANT_SETUP)

    fun intent(context: Context, route: String): Intent =
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_ROUTE, route)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun routeFrom(intent: Intent?): String? = intent?.getStringExtra(EXTRA_ROUTE)?.takeIf { it in ALLOWED }
}
