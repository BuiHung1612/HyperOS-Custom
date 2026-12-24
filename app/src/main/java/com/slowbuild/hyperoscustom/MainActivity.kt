package com.slowbuild.hyperoscustom

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : ComponentActivity() {
    private var guard by mutableStateOf(GuardUiState())
    private var themeMode by mutableStateOf("system")
    private var busy by mutableStateOf(false)
    private var checkingManually by mutableStateOf(false)
    private var manualCheckFeedback by mutableStateOf<InlineCheckFeedback?>(null)
    private var pendingQuickProtect = false
    private var pendingSettingsFeedback: String? = null
    private var scanning by mutableStateOf(false)
    private var scanFailure by mutableStateOf<String?>(null)
    private var scanningAll by mutableStateOf(false)
    private var allAppsFailure by mutableStateOf<String?>(null)
    private var scannedApps by mutableStateOf<List<ScannedApp>?>(null)
    private var allApps by mutableStateOf<List<ScannedApp>?>(null)
    private var feedbackText by mutableStateOf<String?>(null)
    private var feedbackId by mutableLongStateOf(0L)
    private var dashboardResetId by mutableLongStateOf(0L)
    private var message: String?
        get() = feedbackText
        set(value) {
            feedbackText = value
            if (value != null) feedbackId++
        }
    private var update by mutableStateOf<UpdateChecker.Release?>(null)
    private var checkingUpdate by mutableStateOf(false)
    private var updateProgress by mutableStateOf<Int?>(null)
    private val refreshMutex = Mutex()
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshRequests.trySend(Unit) }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runAction { ProtectedAppsBackup.export(this, uri) }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            manualCheckFeedback = null
            runAction(after = { if (SettingsGuard.isProtectionEnabled(this)) startProtectionService() }) {
                ProtectedAppsBackup.import(this, uri)
            }
        }
    }

    /** Theme changes recompose in place; recreating the Activity made the whole UI flash. */
    private fun applyBars() {
        val dark = when (themeMode) {
            "dark" -> true
            "light" -> false
            else -> resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val bars = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT) { dark }
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeMode = ThemeHelper.getMode(this)
        pendingQuickProtect = savedInstanceState?.getBoolean("pending_quick_protect") ?: false
        pendingSettingsFeedback = savedInstanceState?.getString("pending_settings_feedback")
        applyBars()
        setContent {
            HyperOsCustomTheme(themeMode) {
                GuardDashboard(guard, busy, scanning, scannedApps, message, messageId = feedbackId, dashboardResetId = dashboardResetId,
                    checkingManually = checkingManually, manualCheckFeedback = manualCheckFeedback,
                    onDismissMessage = { message = null },
                    onQuickProtect = ::quickProtect,
                    onToggleProtection = ::toggleProtection,
                    onToggleNotification = ::toggleNotification,
                    onToggleGameAllowlist = ::toggleGameAllowlist,
                    onPowerKeeperSettings = ::openProviderBatterySettings,
                    onDozeSettings = ::openBatteryOptimizationSettings,
                    onRepair = ::requestManualCheck,
                    onSelectProviders = { packages -> updateConfig { it.copy(pushProviders = packages) } },
                    onSelectProtected = { packages -> updateConfig { it.copy(protectedApps = packages) } },
                    onSaveConfig = ::saveConfig,
                    onPermission = ::openWriteSettings,
                    onTargetSettings = ::openAppSettings,
                    onSelfSettings = { openAppSettings(packageName) },
                    onSelfBattery = { openProviderBatterySettings(packageName, getString(R.string.app_name)) },
                    onNotificationSettings = ::openNotificationSettings,
                    onReconnect = { runAction { getString(if (FcmReconnect.kick(this@MainActivity))
                        R.string.wake_sent else R.string.reconnect_unverified) } },
                    onDiagnostics = ::openDiagnostics,
                    onScan = ::scan,
                    scanFailure = scanFailure,
                    allApps = allApps,
                    scanningAll = scanningAll,
                    allAppsFailure = allAppsFailure,
                    onScanAll = ::scanAll,
                    update = update,
                    checkingUpdate = checkingUpdate,
                    onCheckUpdate = { checkUpdate(manual = true) },
                    onOpenUpdate = ::openUpdate,
                    updateProgress = updateProgress,
                    onInstallUpdate = ::installUpdate,
                    onAppSettings = ::openAppSettings,
                    onExportProtected = { exportLauncher.launch("protected-apps.json") },
                    onImportProtected = { importLauncher.launch(arrayOf("*/*")) },
                    onAddProtected = { pkg -> updateConfig { it.copy(protectedApps = it.protectedApps + pkg) } },
                    onExportReport = ::shareReport,
                    onAppearance = { ThemeHelper.setMode(this, it); themeMode = it; applyBars() },
                )
            }
        }
        handleSettingsIntent(intent)
        if (System.currentTimeMillis() - SettingsGuard.prefs(this).getLong("last_update_check", 0L) > 24 * 3600_000L) checkUpdate(manual = false)
        SettingsGuard.prefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                refreshRequests.trySend(Unit)
                launch { GuardService.runtime.collect { refreshRequests.trySend(Unit) } }
                for (event in refreshRequests) refresh()
            }
        }
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("pending_quick_protect", pendingQuickProtect)
        pendingSettingsFeedback?.let { outState.putString("pending_settings_feedback", it) }
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        SettingsGuard.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onDestroy()
    }
    override fun onResume() {
        super.onResume()
        if (pendingQuickProtect) {
            pendingQuickProtect = false
            if (SettingsGuard.canWrite(this)) quickProtect()
            else manualCheckFeedback = InlineCheckFeedback(getString(R.string.permission_missing), CheckFeedbackKind.ERROR)
        } else if (SettingsGuard.isProtectionEnabled(this)) startProtectionService()
        pendingSettingsFeedback?.let { message = it; pendingSettingsFeedback = null }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleSettingsIntent(intent) }
    private fun handleSettingsIntent(intent: Intent) {
        if (NotificationRouting.consumeDashboard(intent)) {
            dashboardResetId++
            return
        }
        val target = NotificationRouting.consumeTarget(intent) ?: return
        if (NotificationRouting.allowed(target, packageName, SettingsGuard.getConfiguredRequiredItems(this)))
            openAppSettings(target)
        else message = getString(R.string.ui_settings_target_removed)
    }
    private fun openAppSettings(target: String) {
        if (!HyperOsSettings.openAppPermissionEditor(this, target))
            message = getString(R.string.ui_app_settings_unavailable, target)
    }
    private fun openProviderBatterySettings(target: String, label: String) {
        when (HyperOsSettings.openBatterySettings(this, target, label)) {
            HyperOsSettings.BatterySettingsResult.DIRECT -> Unit // Navigation is not policy verification.
            HyperOsSettings.BatterySettingsResult.APP_INFO ->
                pendingSettingsFeedback = getString(R.string.ui_battery_app_info_fallback)
            HyperOsSettings.BatterySettingsResult.UNAVAILABLE ->
                message = getString(R.string.ui_app_settings_unavailable, label)
        }
    }
    private fun openBatteryOptimizationSettings() {
        if (!HyperOsSettings.openDozeSettings(this))
            message = getString(R.string.ui_doze_settings_unavailable)
    }
    private suspend fun refresh() = refreshMutex.withLock {
        guard = withContext(Dispatchers.IO) { GuardStateLoader.load(this@MainActivity) }
        // PackageInstaller may finish while its confirmation UI covers the app. Never
        // consume or expire feedback while the user cannot see the top toast.
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            UpdateChecker.takeInstallFailure(this)?.let { message = it }
        }
    }
    private fun runAction(after: () -> Unit = {}, action: () -> String?) {
        if (busy) return
        lifecycleScope.launch {
            busy = true
            try {
                message = withContext(Dispatchers.IO) { action() }
                after()
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
            finally { busy = false }
        }
    }
    private fun quickProtect() {
        if (busy) return
        if (!SettingsGuard.canWrite(this)) {
            pendingQuickProtect = true; openWriteSettings(); return
        }
        SettingsGuard.setProtectionEnabled(this, true)
        requestManualCheck()
        if (SettingsGuard.usePersistentNotification(this) && !GuardService.canShowPersistentNotification(this))
            openNotificationSettings()
    }
    private fun toggleProtection(enabled: Boolean) {
        if (enabled && !SettingsGuard.canWrite(this)) {
            manualCheckFeedback = InlineCheckFeedback(getString(R.string.permission_missing), CheckFeedbackKind.ERROR)
            openWriteSettings(); return
        }
        SettingsGuard.setProtectionEnabled(this, enabled)
        if (enabled) startProtectionService() else {
            stopService(Intent(this, GuardService::class.java))
            AutostartAlert.clear(this)
        }
        lifecycleScope.launch { refresh() }
        if (enabled && SettingsGuard.usePersistentNotification(this) && !GuardService.canShowPersistentNotification(this))
            openNotificationSettings()
    }
    private fun toggleGameAllowlist(enabled: Boolean) {
        manualCheckFeedback = null
        runAction(after = { if (SettingsGuard.isProtectionEnabled(this)) startProtectionService() }) {
            getString(if (SettingsGuard.setGameAllowlistEnabled(this, enabled))
                R.string.saved else R.string.game_allowlist_unsupported)
        }
    }
    private fun toggleNotification(enabled: Boolean) {
        SettingsGuard.setPersistentNotification(this, enabled)
        if (SettingsGuard.isProtectionEnabled(this)) startProtectionService()
        if (enabled) {
            GuardService.ensureNotificationChannel(this)
            if (!GuardService.canShowPersistentNotification(this)) openNotificationSettings()
        }
        lifecycleScope.launch { refresh() }
    }
    private fun shareReport() {
        val device = DiagnosticReport.Device(BuildConfig.VERSION_NAME, Build.VERSION.RELEASE, Build.VERSION.SDK_INT,
            Build.MODEL, "${Build.DISPLAY} / ${Build.VERSION.INCREMENTAL}")
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.app_name)).putExtra(Intent.EXTRA_TEXT,
                DiagnosticReport.build(guard, device, getString(R.string.app_name)))
        try { startActivity(Intent.createChooser(send, getString(R.string.ui_export_report))) }
        catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    }
    private fun saveConfig(key: String, providers: String, apps: String) {
        updateConfig {
            GuardConfig(key, SettingsGuard.parseItems(providers), SettingsGuard.parseItems(apps))
        }
    }

    private fun updateConfig(transform: (GuardConfig) -> GuardConfig) {
        manualCheckFeedback = null
        runAction(after = { if (SettingsGuard.isProtectionEnabled(this)) startProtectionService() }) {
            getString(if (SettingsGuard.updateConfig(this, transform)) R.string.saved else R.string.invalid_package)
        }
    }

    private fun startProtectionService() {
        GuardService.request(this)?.let {
            // SettingsGuard recorded the failure; expose it inline on refresh, not a popup on resume.
            manualCheckFeedback = null
            refreshRequests.trySend(Unit)
        }
    }

    private fun requestManualCheck() {
        if (busy) return
        lifecycleScope.launch {
            busy = true
            checkingManually = true
            manualCheckFeedback = null
            try {
                // Subscribe before starting the service so a quick read-only check cannot outrun the UI.
                val result = async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeoutOrNull(30_000L) { GuardService.manualResult.first() }
                }
                val error = GuardService.request(this@MainActivity, manual = true)
                val feedback = if (error == null) result.await() ?: InlineCheckFeedback(
                    getString(R.string.ui_check_pending), CheckFeedbackKind.NEUTRAL) else {
                    result.cancel()
                    InlineCheckFeedback(error, CheckFeedbackKind.ERROR)
                }
                // Keep the outcome independently of the worker's running state.
                manualCheckFeedback = feedback
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (e: RuntimeException) { manualCheckFeedback = InlineCheckFeedback(
                getString(R.string.ui_action_failed, e.javaClass.simpleName), CheckFeedbackKind.ERROR) }
            finally { busy = false; checkingManually = false }
        }
    }

    private fun scan() {
        if (scanning) return
        lifecycleScope.launch {
            scanning = true
            scanFailure = null
            try {
                scannedApps = withContext(Dispatchers.IO) { FcmAppScanner.scan(this@MainActivity).map {
                    ScannedApp(it.packageName, it.label, AutostartStatusReader.check(this@MainActivity, it.packageName, it.uid))
                } }
            } catch (e: CancellationException) { throw e }
            catch (e: RuntimeException) {
                scanFailure = getString(R.string.ui_scan_failed)
                message = scanFailure
            } finally { scanning = false }
        }
    }
    private fun checkUpdate(manual: Boolean) {
        if (checkingUpdate) return
        lifecycleScope.launch {
            checkingUpdate = true
            val latest = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
            checkingUpdate = false
            if (latest == null) { if (manual) message = getString(R.string.ui_update_failed); return@launch }
            SettingsGuard.prefs(this@MainActivity).edit().putLong("last_update_check", System.currentTimeMillis()).apply()
            update = latest.takeIf { UpdateChecker.isNewer(it.version, BuildConfig.VERSION_NAME) }
            if (manual && update == null) message = getString(R.string.ui_update_uptodate)
        }
    }
    private fun installUpdate() {
        val release = update ?: return
        if (updateProgress != null) return
        lifecycleScope.launch {
            updateProgress = 0
            val result = withContext(Dispatchers.IO) { UpdateChecker.download(release, java.io.File(cacheDir, "update")) { updateProgress = it } }
            updateProgress = null
            when (result) {
                is UpdateChecker.Download.Ok -> try { withContext(Dispatchers.IO) { UpdateChecker.install(this@MainActivity, result.file) } }
                    catch (e: Exception) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
                is UpdateChecker.Download.Fail -> message = getString(when (result.reason) {
                    UpdateChecker.Failure.NO_APK -> R.string.ui_update_no_apk
                    UpdateChecker.Failure.NO_CHECKSUM -> R.string.ui_update_no_checksum
                    UpdateChecker.Failure.MISMATCH -> R.string.ui_update_mismatch
                    UpdateChecker.Failure.NETWORK -> R.string.ui_update_failed })
            }
        }
    }
    private fun openUpdate(url: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
        catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    }
    private fun scanAll() {
        if (allApps != null || scanningAll) return
        scanningAll = true
        allAppsFailure = null
        lifecycleScope.launch {
            try {
                allApps = withContext(Dispatchers.IO) { FcmAppScanner.scanAll(this@MainActivity).map {
                    ScannedApp(it.packageName, it.label, AutostartStatusReader.Status.UNKNOWN) } }
            } catch (e: CancellationException) { throw e }
            catch (_: RuntimeException) {
                allAppsFailure = getString(R.string.ui_scan_failed)
                message = allAppsFailure
            } finally { scanningAll = false }
        }
    }
    private fun openWriteSettings() {
        try { startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))) }
        catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    }
    private fun openNotificationSettings() {
        try {
            startActivity(if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        } catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    }
    private fun openDiagnostics() {
        val providers = SettingsGuard.config(this).pushProviders
        if (SettingsGuard.GMS !in providers) {
            message = getString(R.string.reconnect_unverified)
            providers.firstOrNull()?.let(::openAppSettings)
            return
        }
        val names = mutableSetOf("com.google.android.gms.gcm.GcmDiagnostics",
            "com.google.android.gms.gtalkservice.diagnostics.GTalkServiceDiagnostics")
        try { packageManager.getPackageInfo(SettingsGuard.GMS, PackageManager.GET_ACTIVITIES).activities
            ?.map { it.name }?.filter { it.contains("diagnostic", true) &&
                listOf("gcm", "fcm", "gtalk").any { word -> it.contains(word, true) } }?.let(names::addAll)
        } catch (_: PackageManager.NameNotFoundException) {}
        for (name in names) try {
            startActivity(Intent().setClassName(SettingsGuard.GMS, name)); return
        } catch (_: RuntimeException) {}
        message = getString(R.string.diagnostics_unavailable)
    }
}
