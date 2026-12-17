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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MainActivity : ComponentActivity() {
    private var guard by mutableStateOf(GuardUiState())
    private var themeMode by mutableStateOf("system")
    private var busy by mutableStateOf(false)
    private var pendingQuickProtect = false
    private var scanning by mutableStateOf(false)
    private var scannedApps by mutableStateOf<List<ScannedApp>?>(null)
    private var allApps by mutableStateOf<List<ScannedApp>?>(null)
    private var message by mutableStateOf<String?>(null)
    private var update by mutableStateOf<UpdateChecker.Release?>(null)
    private var checkingUpdate by mutableStateOf(false)
    private var updateProgress by mutableStateOf<Int?>(null)
    private val refreshMutex = Mutex()
    private val refreshRequests = Channel<Unit>(Channel.CONFLATED)
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshRequests.trySend(Unit) }

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) runAction { exportProtected(uri) }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runAction(after = { if (SettingsGuard.isProtectionEnabled(this)) startProtectionService() }) { importProtected(uri) }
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
        applyBars()
        setContent {
            HyperOsCustomTheme(themeMode) {
                GuardDashboard(guard, busy, scanning, scannedApps, message,
                    onDismissMessage = { message = null },
                    onQuickProtect = ::quickProtect,
                    onToggleProtection = ::toggleProtection,
                    onToggleNotification = ::toggleNotification,
                    onRepair = { runAction(after = {
                        if (SettingsGuard.isProtectionEnabled(this)) startProtectionService()
                    }) {
                        val result = SettingsGuard.repair(this@MainActivity)
                        if (result.changed) FcmReconnect.kick(this@MainActivity)
                        result.message
                    } },
                    onSelectProviders = { saveConfig(guard.key, it.joinToString(",")) },
                    onSaveConfig = ::saveConfig,
                    onPermission = ::openWriteSettings,
                    onTargetSettings = { HyperOsSettings.openAppPermissionEditor(this, it) },
                    onSelfSettings = { HyperOsSettings.openAppPermissionEditor(this, packageName) },
                    onSelfBattery = { HyperOsSettings.openBatterySettings(this, packageName, getString(R.string.app_name)) },
                    onNotificationSettings = ::openNotificationSettings,
                    onReconnect = { runAction { getString(if (FcmReconnect.kick(this@MainActivity))
                        R.string.wake_sent else R.string.reconnect_unverified) } },
                    onDiagnostics = ::openDiagnostics,
                    onScan = ::scan,
                    allApps = allApps,
                    onScanAll = ::scanAll,
                    update = update,
                    checkingUpdate = checkingUpdate,
                    onCheckUpdate = { checkUpdate(manual = true) },
                    onOpenUpdate = ::openUpdate,
                    updateProgress = updateProgress,
                    onInstallUpdate = ::installUpdate,
                    onAppSettings = { HyperOsSettings.openAppPermissionEditor(this, it) },
                    onExportProtected = { exportLauncher.launch("protected-apps.json") },
                    onImportProtected = { importLauncher.launch(arrayOf("*/*")) },
                    onAddProtected = { saveConfig(guard.key, guard.required + "," + it) },
                    onExportReport = ::shareReport,
                    onAppearance = { ThemeHelper.setMode(this, it); themeMode = it; applyBars() },
                )
            }
        }
        handleSettingsIntent(intent)
        LastStop.unseenAbnormal(this)?.let { message = getString(R.string.ui_last_stop_notice, it) }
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
            if (SettingsGuard.canWrite(this)) quickProtect() else message = getString(R.string.permission_missing)
        } else if (SettingsGuard.isProtectionEnabled(this)) startProtectionService()
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleSettingsIntent(intent) }
    private fun handleSettingsIntent(intent: Intent) {
        val target = intent.getStringExtra("open_target_settings") ?: return
        intent.removeExtra("open_target_settings")
        if (target == packageName || target in SettingsGuard.getConfiguredRequiredItems(this))
            HyperOsSettings.openAppPermissionEditor(this, target)
    }
    private suspend fun refresh() = refreshMutex.withLock {
        guard = withContext(Dispatchers.IO) {
            val read = SettingsGuard.readState(this@MainActivity)
            val items = SettingsGuard.getConfiguredRequiredItems(this@MainActivity)
            val providers = items.map { pkg ->
                val app = try { packageManager.getApplicationInfo(pkg, 0) } catch (_: PackageManager.NameNotFoundException) { null }
                Provider(pkg, app?.let { packageManager.getApplicationLabel(it).toString() } ?: pkg, app?.enabled == true,
                    AutostartStatusReader.check(this@MainActivity, pkg), SettingsGuard.containsPackage(read.value, pkg))
            }
            fun worst() = listOf(AutostartStatusReader.Status.DISABLED, AutostartStatusReader.Status.PARTIAL,
                AutostartStatusReader.Status.UNKNOWN).firstOrNull { s -> providers.any { it.autostart == s } }
                ?: AutostartStatusReader.Status.ENABLED
            val prefs = SettingsGuard.prefs(this@MainActivity)
            GuardUiState(
                enabled = SettingsGuard.isProtectionEnabled(this@MainActivity),
                persistent = SettingsGuard.usePersistentNotification(this@MainActivity),
                canWrite = SettingsGuard.canWrite(this@MainActivity),
                running = GuardService.isRunning,
                foreground = GuardService.isForegroundRunning && GuardService.canShowPersistentNotification(this@MainActivity),
                required = items.joinToString(","), providers = providers,
                providerInstalled = providers.all { it.installed },
                key = SettingsGuard.getConfiguredKey(this@MainActivity), whitelist = read.value,
                requiredPresent = providers.all { it.present },
                selfWhitelisted = SettingsGuard.containsPackage(read.value, packageName),
                selfAutostart = AutostartStatusReader.check(this@MainActivity, packageName),
                targetAutostart = worst(),
                readError = read.error, observerError = GuardService.observerError,
                lastCheck = prefs.getLong(SettingsGuard.LAST_CHECK, 0),
                lastCheckSucceeded = prefs.getBoolean(SettingsGuard.LAST_CHECK_OK, false),
                lastErrorTime = prefs.getLong(SettingsGuard.LAST_ERROR_TIME, 0),
                lastSuccess = prefs.getLong(SettingsGuard.LAST_SUCCESS, 0),
                lastRepair = prefs.getLong(SettingsGuard.LAST_REPAIR, 0),
                lastError = prefs.getString(SettingsGuard.LAST_ERROR, null),
                lastStop = LastStop.describe(this@MainActivity),
                stopHistory = LastStop.history(this@MainActivity),
            )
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
        startProtectionService()
        runAction {
            val result = SettingsGuard.repair(this@MainActivity)
            if (result.changed) FcmReconnect.kick(this@MainActivity)
            result.message
        }
        if (SettingsGuard.usePersistentNotification(this) && !GuardService.canShowPersistentNotification(this))
            openNotificationSettings()
    }
    private fun toggleProtection(enabled: Boolean) {
        if (enabled && !SettingsGuard.canWrite(this)) {
            message = getString(R.string.permission_missing); openWriteSettings(); return
        }
        SettingsGuard.setProtectionEnabled(this, enabled)
        if (enabled) startProtectionService() else stopService(Intent(this, GuardService::class.java))
        lifecycleScope.launch { refresh() }
        if (enabled && SettingsGuard.usePersistentNotification(this) && !GuardService.canShowPersistentNotification(this))
            openNotificationSettings()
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
    private fun exportProtected(uri: Uri): String = try {
        val apps = SettingsGuard.getConfiguredRequiredItems(this).filter { it !in SettingsGuard.KNOWN_PROVIDERS }
        contentResolver.openOutputStream(uri)!!.use { it.write(ProtectedAppsJson.export(apps).toByteArray()) }
        getString(R.string.ui_export_done, apps.size)
    } catch (e: Exception) { getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    /** Merges the backup into the current list; never removes anything. */
    private fun importProtected(uri: Uri): String = try {
        val bytes = contentResolver.openInputStream(uri)!!.use { it.readNBytesCompat(ProtectedAppsJson.MAX_BYTES + 1) }
        val apps = if (bytes.size > ProtectedAppsJson.MAX_BYTES) null else ProtectedAppsJson.parse(String(bytes))
        if (apps == null) getString(R.string.ui_import_invalid) else {
            val items = SettingsGuard.getConfiguredRequiredItems(this)
            SettingsGuard.saveConfig(this, SettingsGuard.getConfiguredKey(this), (items + apps).joinToString(","))
            getString(R.string.ui_import_done, (apps.toSet() - items).size)
        }
    } catch (e: Exception) { getString(R.string.ui_action_failed, e.javaClass.simpleName) }
    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(8192)
        while (out.size() < max) { val n = read(buf, 0, minOf(buf.size, max - out.size())); if (n < 0) break; out.write(buf, 0, n) }
        return out.toByteArray()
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
    private fun saveConfig(key: String, required: String) {
        runAction(after = { if (SettingsGuard.isProtectionEnabled(this)) startProtectionService() }) {
            SettingsGuard.saveConfig(this, key, required); getString(R.string.saved)
        }
    }

    private fun startProtectionService() {
        try {
            val service = Intent(this, GuardService::class.java)
            if (SettingsGuard.usePersistentNotification(this) && Build.VERSION.SDK_INT >= 26 &&
                (!GuardService.isRunning || !GuardService.isForegroundRunning)) {
                GuardService.ensureNotificationChannel(this); startForegroundService(service)
            } else startService(service)
        } catch (e: RuntimeException) {
            val error = getString(R.string.service_start_failed, e.javaClass.simpleName)
            SettingsGuard.prefs(this).edit().putString(SettingsGuard.LAST_ERROR, error)
                .putLong(SettingsGuard.LAST_ERROR_TIME, System.currentTimeMillis())
                .putBoolean(SettingsGuard.LAST_CHECK_OK, false).apply()
            message = error
        }
    }
    private fun scan() {
        if (scanning) return
        lifecycleScope.launch {
            scanning = true
            try {
                scannedApps = withContext(Dispatchers.IO) { FcmAppScanner.scan(this@MainActivity).map {
                    ScannedApp(it.packageName, it.label, AutostartStatusReader.check(this@MainActivity, it.packageName, it.uid))
                } }
            } catch (e: CancellationException) { throw e }
            catch (e: RuntimeException) { message = getString(R.string.ui_action_failed, e.javaClass.simpleName) }
            finally { scanning = false }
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
        if (allApps != null) return
        lifecycleScope.launch {
            allApps = withContext(Dispatchers.IO) { FcmAppScanner.scanAll(this@MainActivity).map {
                ScannedApp(it.packageName, it.label, AutostartStatusReader.Status.UNKNOWN) } }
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
        if (SettingsGuard.GMS !in SettingsGuard.getConfiguredRequiredItems(this)) {
            message = getString(R.string.reconnect_unverified)
            HyperOsSettings.openAppPermissionEditor(this, SettingsGuard.getConfiguredRequiredItems(this).first())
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
