package com.deadzone

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.deadzone.core.SignalKind
import com.deadzone.core.statusForDbm
import com.deadzone.measure.SignalProbe

/** Quick settings tile: shows the current Wi-Fi signal and opens the app when tapped. */
class SignalTile : TileService() {

    override fun onStartListening() {
        val tile = qsTile ?: return
        val dbm = SignalProbe(this).wifiDbm()
        tile.icon = Icon.createWithResource(this, android.R.drawable.ic_menu_info_details)
        tile.label = "Dead Zone"
        tile.subtitle = if (dbm == null) "No Wi-Fi" else "$dbm dBm, ${statusForDbm(dbm, SignalKind.WIFI).word}"
        tile.state = Tile.STATE_ACTIVE
        tile.updateTile()
    }

    @Suppress("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION") startActivityAndCollapse(intent)
        }
    }
}
