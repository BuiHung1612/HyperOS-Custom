package com.slowbuild.hyperoscustom

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.*
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class GuardService : Service() {
    companion object {
        private const val CHANNEL_ID = "hyperos_custom_guard"
        private const val NOTIFICATION_ID = 426
        private const val FALLBACK_INTERVAL_MS = 30L * 60 * 1000
        internal data class RuntimeState(val running: Boolean = false, val foreground: Boolean = false,
            val observerError: String? = null)
        private val mutableRuntime = MutableStateFlow(RuntimeState())
        internal val runtime = mutableRuntime.asStateFlow()
        val isRunning get() = runtime.value.running
        val isForegroundRunning get() = runtime.value.foreground
        val observerError get() = runtime.value.observerError

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
                context.getString(R.string.notification_channel_name), NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.notification_channel_description)
                setShowBadge(false); enableVibration(false); enableLights(false); setSound(null, null)
            })
        }
        fun canShowPersistentNotification(context: Context): Boolean {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
            if (Build.VERSION.SDK_INT >= 24 && !manager.areNotificationsEnabled()) return false
            if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) return false
            return Build.VERSION.SDK_INT < 26 || manager.getNotificationChannel(CHANNEL_ID)?.importance
                ?.let { it != NotificationManager.IMPORTANCE_NONE } == true
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val checkMutex = Mutex()
    private var fallbackJob: Job? = null
    private var requestedCheck: Job? = null
    private var observer: ContentObserver? = null
    private var observedKey: String? = null
    private var notificationText: String? = null
    private var warningPackage: String? = null
    private var notifiedState: Triple<String?, String?, Boolean>? = null

    override fun onCreate() { super.onCreate(); mutableRuntime.value = RuntimeState(running = true) }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!SettingsGuard.isProtectionEnabled(this)) { stopSelf(); return START_NOT_STICKY }
        applyExecutionMode()
        registerObserver()
        requestCheck(0)
        if (fallbackJob == null) fallbackJob = scope.launch {
            runFallbackLoop(FALLBACK_INTERVAL_MS) { registerObserver(); checkProtection() }
        }
        return START_STICKY
    }
    private fun requestCheck(delayMs: Long) {
        requestedCheck?.cancel()
        requestedCheck = scope.launch { delay(delayMs); checkProtection() }
    }
    private suspend fun checkProtection() = checkMutex.withLock {
        val result = withContext(Dispatchers.IO) {
            val repair = SettingsGuard.repair(this@GuardService)
            if (repair.changed) FcmReconnect.kick(this@GuardService)
            val targets = SettingsGuard.getConfiguredRequiredItems(this@GuardService).associateWith {
                AutostartStatusReader.check(this@GuardService, it) }
            Triple(repair, targets, AutostartStatusReader.check(this@GuardService, packageName))
        }
        val (repair, targets, selfStatus) = result
        fun off(status: AutostartStatusReader.Status) = status == AutostartStatusReader.Status.DISABLED ||
            status == AutostartStatusReader.Status.PARTIAL
        AutostartAlert.update(this, (targets + (packageName to selfStatus)).filterValues(::off).keys)
        warningPackage = when { off(selfStatus) -> packageName; else -> targets.entries.firstOrNull { off(it.value) }?.key }
        notificationText = when {
            !repair.success -> repair.message
            observerError != null -> observerError
            warningPackage != null -> getString(R.string.autostart_warning, warningPackage)
            selfStatus == AutostartStatusReader.Status.UNKNOWN || targets.values.any { it == AutostartStatusReader.Status.UNKNOWN } ->
                getString(R.string.autostart_unverified)
            else -> getString(R.string.notification_active)
        }
        val nextNotification = Triple(notificationText, warningPackage, canShowPersistentNotification(this))
        if (isForegroundRunning && nextNotification != notifiedState) {
            notifiedState = nextNotification
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .notify(NOTIFICATION_ID, buildNotification(notificationText.orEmpty()))
        }
    }
    private fun registerObserver() {
        val key = SettingsGuard.getConfiguredKey(this)
        if (observer != null && key == observedKey) return
        observer?.let { try { contentResolver.unregisterContentObserver(it) } catch (_: RuntimeException) {} }
        val next = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) { requestCheck(400) }
        }
        try {
            contentResolver.registerContentObserver(Settings.System.getUriFor(key), false, next)
            observer = next; observedKey = key
            mutableRuntime.value = runtime.value.copy(observerError = null)
        } catch (_: RuntimeException) {
            observer = null; observedKey = null
            mutableRuntime.value = runtime.value.copy(observerError = getString(R.string.observer_failed))
        }
    }
    private fun applyExecutionMode() {
        if (SettingsGuard.usePersistentNotification(this) && !isForegroundRunning) {
            ensureNotificationChannel(this)
            startForeground(NOTIFICATION_ID, buildNotification(notificationText ?: getString(R.string.check_pending)))
            mutableRuntime.value = runtime.value.copy(foreground = true)
            notifiedState = null
        } else if (!SettingsGuard.usePersistentNotification(this) && isForegroundRunning) {
            @Suppress("DEPRECATION") stopForeground(true)
            mutableRuntime.value = runtime.value.copy(foreground = false)
        }
    }
    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val settingsIntent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open_target_settings",
            warningPackage ?: SettingsGuard.getConfiguredRequiredItems(this).first())
        val settings = PendingIntent.getActivity(this, 1, settingsIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        @Suppress("DEPRECATION") val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
            else Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        @Suppress("DEPRECATION")
        return builder.setSmallIcon(R.drawable.ic_guard_notification).setContentTitle(getString(R.string.app_name))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
            .addAction(android.R.drawable.ic_menu_preferences, getString(R.string.target_settings), settings)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build()
    }
    override fun onDestroy() {
        mutableRuntime.value = RuntimeState()
        scope.cancel()
        observer?.let { try { contentResolver.unregisterContentObserver(it) } catch (_: RuntimeException) {} }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}

/** Runs [tick] every [intervalMs] until cancelled; a failing tick is skipped so one error cannot end the loop. */
internal suspend fun runFallbackLoop(intervalMs: Long, tick: suspend () -> Unit) {
    while (true) {
        delay(intervalMs)
        try { tick() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
}
