package com.slowbuild.hyperoscustom

import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.*

/** Quick Settings reflects the actual monitor, not only the user's desired setting. */
class ProtectionTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listening: Job? = null

    override fun onStartListening() {
        listening?.cancel()
        listening = scope.launch { GuardService.runtime.collect { render() } }
    }
    override fun onStopListening() { listening?.cancel(); listening = null }
    override fun onDestroy() { scope.cancel(); super.onDestroy() }

    private fun render() {
        val tile = qsTile ?: return
        val enabled = SettingsGuard.isProtectionEnabled(this)
        val running = enabled && GuardService.isRunning
        tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (enabled && !running) getString(R.string.ui_guard_retry) else null
        }
        tile.updateTile()
    }

    @Suppress("DEPRECATION")
    override fun onClick() {
        if (SettingsGuard.isProtectionEnabled(this) && GuardService.isRunning) {
            SettingsGuard.setProtectionEnabled(this, false)
            stopService(Intent(this, GuardService::class.java))
            AutostartAlert.clear(this)
        } else if (!SettingsGuard.canWrite(this)) {
            startActivityAndCollapse(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } else {
            SettingsGuard.setProtectionEnabled(this, true)
            GuardService.request(this)
        }
        render()
    }
}
