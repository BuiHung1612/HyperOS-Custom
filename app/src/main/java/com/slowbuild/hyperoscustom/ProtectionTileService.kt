package com.slowbuild.hyperoscustom

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlin.concurrent.thread

/** Quick Settings tile (API 24+): tap turns protection on (and runs Check & repair) or off. */
class ProtectionTileService : TileService() {
    override fun onStartListening() = render()
    private fun render() {
        val tile = qsTile ?: return
        tile.state = if (SettingsGuard.isProtectionEnabled(this)) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
    @Suppress("DEPRECATION")
    override fun onClick() {
        if (SettingsGuard.isProtectionEnabled(this)) {
            SettingsGuard.setProtectionEnabled(this, false)
            stopService(Intent(this, GuardService::class.java))
        } else if (!SettingsGuard.canWrite(this)) {
            // Needs the Modify system settings grant first: hand over to the app.
            startActivityAndCollapse(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } else {
            SettingsGuard.setProtectionEnabled(this, true)
            try {
                val service = Intent(this, GuardService::class.java)
                if (Build.VERSION.SDK_INT >= 26 && SettingsGuard.usePersistentNotification(this)) startForegroundService(service)
                else startService(service)
            } catch (_: RuntimeException) { /* the service records its own start failure on the next launch */ }
            thread { val r = SettingsGuard.repair(applicationContext); if (r.changed) FcmReconnect.kick(applicationContext) }
        }
        render()
    }
}
