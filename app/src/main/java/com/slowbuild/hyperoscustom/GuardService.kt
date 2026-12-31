package com.slowbuild.hyperoscustom

import android.Manifest
import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.content.Intent
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.*
import android.provider.Settings
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest

class GuardService : Service() {
    companion object {
        private const val CHANNEL_ID = "hyperos_custom_guard"
        private const val NOTIFICATION_ID = 426
        private const val ACTION_CHECK = "com.slowbuild.hyperoscustom.CHECK_NOW"
        private const val EXPECTS_FOREGROUND = "expects_foreground"
        private const val FALLBACK_INTERVAL_MS = 30L * 60 * 1000
        // Mostly for Autostart, which has no callback; whitelist changes arrive through WhitelistWatchJob.
        private const val SCREEN_ON_POLL_MS = 60_000L
        private const val SETTINGS_POLL_MS = 5_000L
        private const val SETTINGS_WATCH_MS = 120_000L
        private const val AUTOMATIC_WRITE_INTERVAL_MS = 30_000L
        private const val OBSERVER_RETRY_MS = 60_000L
        private const val OBSERVER_REFRESH_MS = 5 * 60_000L
        internal data class RuntimeState(val running: Boolean = false, val foreground: Boolean = false,
            val observerError: String? = null)
        private val mutableRuntime = MutableStateFlow(RuntimeState())
        internal val runtime = mutableRuntime.asStateFlow()
        private val mutableManualResult = MutableSharedFlow<InlineCheckFeedback>(extraBufferCapacity = 1)
        internal val manualResult = mutableManualResult.asSharedFlow()
        private val watchSettingsUntil = MutableStateFlow(0L)
        val isRunning get() = runtime.value.running
        val isForegroundRunning get() = runtime.value.foreground
        val observerError get() = runtime.value.observerError

        /** A bounded fast-poll window; leaving the screen off still cancels all Autostart polling. */
        internal fun watchAutostartSettings() {
            watchSettingsUntil.value = SystemClock.elapsedRealtime() + SETTINGS_WATCH_MS
        }

        /** All starts and manual repairs use the same service queue. Returns a start error, if any. */
        internal fun request(context: Context, manual: Boolean = false): String? = try {
            val foreground = Build.VERSION.SDK_INT >= 26 && SettingsGuard.isProtectionEnabled(context) &&
                SettingsGuard.usePersistentNotification(context) && !isForegroundRunning
            val intent = Intent(context, GuardService::class.java).putExtra(EXPECTS_FOREGROUND, foreground)
            if (manual) intent.action = ACTION_CHECK
            if (Build.VERSION.SDK_INT >= 26 && foreground) {
                ensureNotificationChannel(context)
                context.startForegroundService(intent)
            } else context.startService(intent)
            null
        } catch (e: RuntimeException) { SettingsGuard.recordServiceFailure(context, e) }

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
    private val requests = GuardCheckRequests()
    private val writeThrottle = GuardWriteThrottle(AUTOMATIC_WRITE_INTERVAL_MS)
    private var latestStartId = 0
    private var manualInFlight = false
    private var fallbackJob: Job? = null
    private var observerDebounce: Job? = null
    private var deferredRetry: Job? = null
    private var screenPollJob: Job? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var observer: ContentObserver? = null
    private var observedKeys: Set<String> = emptySet()
    private var lastObserverAttempt = 0L
    private var lastRepairFailure: String? = null
    private var notifiedState: Triple<String, String?, Boolean>? = null

    override fun onCreate() {
        super.onCreate()
        scope.launch { requests.consume(::checkProtection) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        latestStartId = startId
        val enabled = SettingsGuard.isProtectionEnabled(this)
        val manual = intent?.action == ACTION_CHECK
        try {
            val keepForeground = enabled && SettingsGuard.usePersistentNotification(this)
            // Fulfil a foreground start even if the user switched it off before this intent arrived.
            if (keepForeground || intent?.getBooleanExtra(EXPECTS_FOREGROUND, false) == true) applyExecutionMode(true)
            if (!keepForeground) applyExecutionMode(false)
            if (!enabled) {
                WhitelistWatchJob.cancel(this)
                mutableRuntime.value = RuntimeState()
                if (manual) requests.request(manual = true)
                else if (!manualInFlight && !requests.hasPendingManual) stopSelf(startId)
                return START_NOT_STICKY
            }
            // Every start (including the system-side whitelist trigger) also heals dropped registrations.
            registerObserver(refresh = true)
            registerScreenWatch()
            mutableRuntime.value = runtime.value.copy(running = true)
            if (fallbackJob == null) fallbackJob = scope.launch {
                runFallbackLoop(FALLBACK_INTERVAL_MS) {
                    requests.request()
                    registerObserver(refresh = true)
                    registerScreenWatch()
                }
            }
            requests.request(manual = manual)
            return START_STICKY
        } catch (e: RuntimeException) {
            val message = SettingsGuard.recordServiceFailure(this, e)
            if (manual) mutableManualResult.tryEmit(InlineCheckFeedback(message, CheckFeedbackKind.ERROR))
            mutableRuntime.value = RuntimeState()
            stopSelf(startId)
            return START_NOT_STICKY
        }
    }

    private fun startScreenPoll() {
        if (screenPollJob?.isActive == true) return
        screenPollJob = scope.launch {
            watchSettingsUntil.collectLatest { until ->
                while (isActive) {
                    delay(if (SystemClock.elapsedRealtime() < until) SETTINGS_POLL_MS else SCREEN_ON_POLL_MS)
                    if (getSystemService(PowerManager::class.java)?.isInteractive != true) continue
                    if (getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) continue
                    // A ROM can silently drop an observer. Every existing screen poll checks
                    // membership too; the repair path does not write a healthy list.
                    requests.request()
                }
            }
        }
    }

    /** Always registers again: a ROM can drop the receiver, and without it the screen poll never restarts. */
    private fun registerScreenWatch() {
        screenReceiver?.let { try { unregisterReceiver(it) } catch (_: RuntimeException) {} }
        screenReceiver = null
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_ON -> { registerObserver(refresh = true); requests.request(); startScreenPoll() }
                    Intent.ACTION_SCREEN_OFF -> { screenPollJob?.cancel(); screenPollJob = null }
                }
            }
        }
        registerReceiver(receiver, IntentFilter().apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF) })
        screenReceiver = receiver
        if (getSystemService(PowerManager::class.java)?.isInteractive == true) startScreenPoll()
    }

    private data class AutostartSnapshot(val providers: Set<String>, val statuses: Map<String, AutostartStatusReader.Status>)
    private fun readAutostart(): AutostartSnapshot {
        val config = SettingsGuard.config(this)
        val targets = linkedSetOf(packageName).apply { addAll(config.packages) }
        return AutostartSnapshot(config.pushProviders, targets.associateWith { AutostartStatusReader.check(this, it) })
    }

    private suspend fun checkProtection(request: GuardCheckRequests.Request) {
        manualInFlight = request.manual
        try {
            if (!SettingsGuard.isProtectionEnabled(this) && !request.manual) return
            if (request.repair && SettingsGuard.isProtectionEnabled(this)) registerObserver()
            val (repair, snapshot) = withContext(Dispatchers.IO) {
                val runningCheck = currentCoroutineContext()
                fun stillRequested() = runningCheck.isActive &&
                    (request.manual || SettingsGuard.isProtectionEnabled(this@GuardService))
                val repair = if (request.repair && stillRequested())
                    SettingsGuard.repair(this@GuardService, allowWrite = { key ->
                        writeThrottle.acquire(key, SystemClock.elapsedRealtime(), request.manual)
                    }, stillRequested = ::stillRequested) else null
                if (repair?.reconnectNeeded == true && stillRequested()) FcmReconnect.kick(this@GuardService)
                repair to if (SettingsGuard.isProtectionEnabled(this@GuardService)) readAutostart() else null
            }
            if (request.manual && repair != null) mutableManualResult.tryEmit(InlineCheckFeedback(
                repair.message, if (repair.success) CheckFeedbackKind.SUCCESS else CheckFeedbackKind.ERROR))
            if (!SettingsGuard.isProtectionEnabled(this) || snapshot == null) return
            if (repair != null) {
                lastRepairFailure = repair.message.takeUnless { repair.success }
                // A dropped registration cannot be observed through a public API. Renew the
                // subscription after suspected drift, with the same bounded registration rate.
                if (repair.driftObserved) registerObserver(refresh = true)
                // Back-to-back app updates make PowerKeeper drop entries again inside the write interval. Without
                // this single retry the list would stay broken until the next poll, 30 minutes with the screen off.
                if (repair.deferred && deferredRetry?.isActive != true) deferredRetry = scope.launch {
                    delay(AUTOMATIC_WRITE_INTERVAL_MS)
                    deferredRetry = null
                    requests.request()
                }
            }
            updateAutostart(snapshot)
        } catch (e: RuntimeException) {
            if (e is CancellationException) throw e
            val message = getString(R.string.ui_action_failed, e.javaClass.simpleName)
            val enabled = SettingsGuard.isProtectionEnabled(this)
            // A manual check must record its failure even when automatic monitoring is off.
            if (request.manual || enabled) try { SettingsGuard.recordCheckFailure(this, message) } catch (_: RuntimeException) {}
            if (request.manual) mutableManualResult.tryEmit(InlineCheckFeedback(message, CheckFeedbackKind.ERROR))
            if (enabled) {
                lastRepairFailure = message
                try { updateForegroundNotification(message, null) } catch (_: RuntimeException) {}
            }
        } finally {
            manualInFlight = false
            if (!SettingsGuard.isProtectionEnabled(this) && !requests.hasPendingManual) stopSelfResult(latestStartId)
        }
    }

    private fun updateAutostart(snapshot: AutostartSnapshot) {
        AutostartAlert.update(this, snapshot.statuses)
        val warning = snapshot.statuses.entries.firstOrNull { it.value.isOff }?.key
        val text = when {
            lastRepairFailure != null -> lastRepairFailure.orEmpty()
            observerError != null -> observerError.orEmpty()
            warning != null -> getString(R.string.autostart_warning, warning)
            snapshot.providers.isEmpty() -> getString(R.string.ui_no_push_provider)
            snapshot.statuses.any { (pkg, status) ->
                (pkg == packageName || pkg in snapshot.providers) && status == AutostartStatusReader.Status.UNKNOWN
            } -> getString(R.string.autostart_unverified)
            else -> getString(R.string.notification_active)
        }
        // The body and action must match the specific warning; generic health opens the dashboard.
        val target = warning?.takeIf { lastRepairFailure == null && observerError == null }
        updateForegroundNotification(text, target)
    }

    private fun updateForegroundNotification(text: String, target: String?) {
        if (!isForegroundRunning) return
        val next = Triple(text, target, canShowPersistentNotification(this))
        if (next != notifiedState) {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification(text, target))
            notifiedState = next
        }
    }

    private fun registerObserver(refresh: Boolean = false) {
        val keys = SettingsGuard.watchedKeys(this)
        val now = SystemClock.elapsedRealtime()
        if (keys == observedKeys) {
            val interval = if (observer == null || refresh) OBSERVER_RETRY_MS else OBSERVER_REFRESH_MS
            if (now - lastObserverAttempt < interval) return
        }
        lastObserverAttempt = now
        WhitelistWatchJob.schedule(this)
        observedKeys = keys
        observer?.let { try { contentResolver.unregisterContentObserver(it) } catch (_: RuntimeException) {} }
        val next = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                // Cancel only the debounce, never a repair already executing on the worker.
                observerDebounce?.cancel()
                observerDebounce = scope.launch { delay(400); requests.request() }
            }
        }
        try {
            keys.forEach { contentResolver.registerContentObserver(Settings.System.getUriFor(it), false, next) }
            observer = next; observedKeys = keys
            mutableRuntime.value = runtime.value.copy(observerError = null)
        } catch (_: RuntimeException) {
            try { contentResolver.unregisterContentObserver(next) } catch (_: RuntimeException) {}
            observer = null
            mutableRuntime.value = runtime.value.copy(observerError = getString(R.string.observer_failed))
        }
    }
    private fun applyExecutionMode(foreground: Boolean) {
        if (foreground && !isForegroundRunning) {
            ensureNotificationChannel(this)
            startForeground(NOTIFICATION_ID, buildNotification(getString(R.string.check_pending), null))
            mutableRuntime.value = runtime.value.copy(foreground = true)
            notifiedState = null
        } else if (!foreground && isForegroundRunning) {
            @Suppress("DEPRECATION") stopForeground(true)
            mutableRuntime.value = runtime.value.copy(foreground = false)
        }
    }

    private fun buildNotification(text: String, target: String?): Notification {
        val open = NotificationRouting.pending(this, target)
        @Suppress("DEPRECATION") val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
            else Notification.Builder(this).setPriority(Notification.PRIORITY_LOW)
        @Suppress("DEPRECATION")
        if (target != null) builder.addAction(android.R.drawable.ic_menu_preferences, getString(R.string.target_settings), open)
        return builder.setSmallIcon(R.drawable.ic_guard_notification).setContentTitle(getString(R.string.app_name))
            .setContentText(text).setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
            .setCategory(Notification.CATEGORY_SERVICE).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build()
    }
    override fun onDestroy() {
        mutableRuntime.value = RuntimeState()
        scope.cancel()
        if (!SettingsGuard.isProtectionEnabled(this)) AutostartAlert.clear(this)
        screenReceiver?.let { try { unregisterReceiver(it) } catch (_: RuntimeException) {} }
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
