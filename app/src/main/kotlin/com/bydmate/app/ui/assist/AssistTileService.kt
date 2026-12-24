package com.bydmate.app.ui.assist

import android.content.Intent
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.bydmate.app.R
import com.bydmate.app.util.appLocalizedContext

/** Quick settings tile "Assistant": the same press as the talk button, and the panel closes. */
class AssistTileService : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        tile.label = appLocalizedContext().getString(R.string.talk_tile_label)
        val talking = AssistEntry.of(this).voiceController().listening.value
        tile.state = if (talking) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }

    @Suppress("DEPRECATION") // the PendingIntent variant needs API 34, minSdk is 29
    override fun onClick() {
        startActivityAndCollapse(
            Intent(this, AssistActivity::class.java)
                .setAction(Intent.ACTION_VOICE_COMMAND)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
