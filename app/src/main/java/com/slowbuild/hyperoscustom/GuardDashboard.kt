package com.slowbuild.hyperoscustom

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun GuardDashboard(
    state: GuardUiState,
    busy: Boolean = false,
    scanning: Boolean = false,
    apps: List<ScannedApp>? = null,
    message: String? = null,
    messageId: Long = 0,
    dashboardResetId: Long = 0,
    checkingManually: Boolean = false,
    manualCheckFeedback: InlineCheckFeedback? = null,
    onDismissMessage: () -> Unit = {},
    onToggleProtection: (Boolean) -> Unit = {},
    onToggleNotification: (Boolean) -> Unit = {},
    onToggleGameAllowlist: (Boolean) -> Unit = {},
    onPowerKeeperSettings: (String, String) -> Unit = { _, _ -> },
    onDozeSettings: () -> Unit = {},
    onRepair: () -> Unit = {},
    onQuickProtect: () -> Unit = {},
    onSelectProviders: (Set<String>) -> Unit = {},
    onSelectProtected: (Set<String>) -> Unit = {},
    onSaveConfig: (String, String, String) -> Unit = { _, _, _ -> },
    onPermission: () -> Unit = {},
    onTargetSettings: (String) -> Unit = {},
    onSelfSettings: () -> Unit = {},
    onSelfBattery: () -> Unit = {},
    onNotificationSettings: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onDiagnostics: () -> Unit = {},
    onScan: () -> Unit = {},
    scanFailure: String? = null,
    allApps: List<ScannedApp>? = null,
    scanningAll: Boolean = false,
    allAppsFailure: String? = null,
    onScanAll: () -> Unit = {},
    update: UpdateChecker.Release? = null,
    checkingUpdate: Boolean = false,
    onCheckUpdate: () -> Unit = {},
    onOpenUpdate: (String) -> Unit = {},
    updateProgress: Int? = null,
    onInstallUpdate: () -> Unit = {},
    onAppSettings: (String) -> Unit = {},
    onExportProtected: () -> Unit = {},
    onImportProtected: () -> Unit = {},
    onAddProtected: (String) -> Unit = {},
    onExportReport: () -> Unit = {},
    onAppearance: (String) -> Unit = {},
) {
    var advanced by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = advanced) { advanced = false }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(dashboardResetId) {
        if (dashboardResetId > 0) { advanced = false; dialog = null }
    }
    var manualCheck by remember { mutableStateOf(false) }
    LaunchedEffect(checkingUpdate) {
        if (!checkingUpdate && manualCheck) { manualCheck = false; if (update != null) dialog = "update" }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message, messageId) {
        if (message != null) {
            snackbar.showSnackbar(message, withDismissAction = true,
                duration = if (message.length > 90) SnackbarDuration.Long else SnackbarDuration.Short)
            onDismissMessage()
        }
    }
    val selfName = stringResource(R.string.app_name)
    Scaffold(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (advanced) {
                    IconButton(onClick = { advanced = false }, modifier = Modifier.testTag("back")) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ui_back))
                    }
                    Text(stringResource(R.string.ui_advanced_options), Modifier.weight(1f).padding(start = 4.dp),
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                } else {
                    val resources = LocalContext.current.resources
                    val monogram = remember(resources) {
                        android.graphics.BitmapFactory.decodeResource(resources, R.drawable.app_icon).asImageBitmap()
                    }
                    Image(monogram, null, Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.ui_notification_guard), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val isDark = LocalIsDark.current
                IconButton(onClick = { onAppearance(if (isDark) "light" else "dark") },
                    modifier = Modifier.testTag("theme_toggle")) {
                    Icon(if (isDark) SunIcon else MoonIcon,
                        stringResource(if (isDark) R.string.ui_switch_light else R.string.ui_switch_dark))
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
        key(advanced) {
            LazyColumn(Modifier.align(Alignment.TopCenter).fillMaxHeight().widthIn(max = 640.dp)
                    .fillMaxWidth().testTag("dashboard_scroll"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!advanced) {
                    item {
                        ProtectionOverview(
                            state, busy, checkingManually, manualCheckFeedback,
                            onQuickProtect = onQuickProtect,
                            onChooseProvider = { dialog = "provider" },
                        )
                    }
                    if (update != null) item {
                        Surface(onClick = { dialog = "update" }, Modifier.fillMaxWidth().testTag("update_banner"),
                            shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                            Row(Modifier.padding(start = 18.dp, end = 10.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (updateProgress != null) stringResource(R.string.ui_update_downloading, updateProgress) else stringResource(R.string.ui_update_available, update.version), Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        }
                    }
                    item {
                        SectionCard {
                            ActionRow(
                                stringResource(R.string.ui_push_services_title),
                                stringResource(R.string.ui_provider_manage),
                                { if (!busy) dialog = "provider" }, "select_provider",
                                enabled = !busy,
                            )
                            if (state.providers.isEmpty()) {
                                Text(stringResource(R.string.ui_no_push_provider),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 8.dp))
                            } else state.providers.forEach { provider ->
                                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                                ProviderHealthRow(provider, state.readError == null && state.whitelist != null, onTargetSettings)
                            }
                        }
                    }
                    item {
                        val extra = state.protectedApps
                        SectionCard {
                            ActionRow(
                                stringResource(R.string.ui_protected_apps),
                                if (extra.isEmpty()) stringResource(R.string.ui_tile_none)
                                    else stringResource(R.string.ui_apps_selected, extra.size),
                                { if (!busy) { if (apps == null) onScan(); dialog = "apps" } },
                                "select_apps", enabled = !busy,
                            )
                            if (extra.isNotEmpty()) {
                                Text(
                                    if (state.readError == null) stringResource(R.string.ui_apps_entries, extra.count { it.present }, extra.size)
                                        else stringResource(R.string.ui_entry_unknown),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (extra.any { !it.installed }) Text(
                                    stringResource(R.string.ui_apps_unavailable, extra.count { !it.installed }),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    val needsAutostart = state.autostartOff(selfName)
                        .filter { (pkg, _) -> state.providers.none { it.packageName == pkg } }
                    if (needsAutostart.isNotEmpty() ||
                        (state.enabled && state.selfAutostart == AutostartStatusReader.Status.UNKNOWN)) item {
                        SectionCard {
                            Text(stringResource(R.string.ui_attention_title),
                                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (state.enabled && state.selfAutostart == AutostartStatusReader.Status.UNKNOWN) {
                                ActionRow(stringResource(R.string.status_label_self_autostart),
                                    nextAutostart(state.selfAutostart, stringResource(R.string.app_name)),
                                    onSelfSettings, "self_autostart_check")
                            }
                            needsAutostart.forEach { (pkg, name) ->
                                ActionRow(name, stringResource(R.string.ui_open_autostart, name),
                                    { if (pkg == BuildConfig.APPLICATION_ID) onSelfSettings() else onTargetSettings(pkg) },
                                    "open_autostart_$pkg")
                            }
                        }
                    }
                    item {
                        SectionCard {
                            ActionRow(stringResource(R.string.ui_advanced_options),
                                stringResource(R.string.ui_advanced_options_summary),
                                { advanced = true }, "advanced_options")
                        }
                    }
                } else {
                    item { SectionLabel(stringResource(R.string.ui_monitoring_controls)) }
                    item {
                        SectionCard {
                            ToggleRow(stringResource(R.string.automatic_protection), stringResource(R.string.ui_automatic_summary),
                                state.enabled, busy, onToggleProtection, "protection_switch")
                            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ToggleRow(stringResource(R.string.persistent_notification), stringResource(R.string.ui_notification_summary),
                                state.persistent, busy, onToggleNotification, "notification_switch")
                            OutlinedButton(onClick = onRepair, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().testTag("manual_repair")) {
                                Text(stringResource(if (checkingManually) R.string.ui_checking else R.string.ui_check_repair))
                            }
                            CheckInlineStatus(state, checkingManually, manualCheckFeedback)
                        }
                    }
                    item { SectionLabel(stringResource(R.string.ui_permissions_title)) }
                    item {
                        ExpandableSection(stringResource(R.string.ui_setup), "setup",
                            summary = stringResource(if (state.canWrite) R.string.ui_modify_granted_summary else R.string.ui_modify_missing_summary)) {
                            ActionRow(stringResource(R.string.status_label_permission), stringResource(if (state.canWrite)
                                R.string.status_value_granted else R.string.status_value_not_granted), onPermission, "permission_settings")
                            ActionRow(stringResource(R.string.status_label_self_autostart), statusText(state.selfAutostart), onSelfSettings, "self_settings")
                            ActionRow(stringResource(R.string.status_label_self_whitelist), yesNo(state.selfWhitelisted), onSelfBattery, "self_battery")
                            ActionRow(stringResource(R.string.ui_notification_visibility), yesNo(state.foreground), onNotificationSettings, "notification_settings")
                        }
                    }
                    item {
                        ExpandableSection(stringResource(R.string.advanced_background_title), "background_layers",
                            summary = stringResource(R.string.ui_background_subtitle)) {
                            ToggleRow(stringResource(R.string.game_allowlist_title),
                                stringResource(R.string.game_allowlist_summary),
                                state.gameAllowlistEnabled, busy || (!state.gameAllowlistSupported && !state.gameAllowlistEnabled),
                                onToggleGameAllowlist, "game_allowlist_switch")
                            DetailRow(stringResource(R.string.game_allowlist_status),
                                stringResource(when {
                                    !state.gameAllowlistSupported -> R.string.game_allowlist_unsupported
                                    !state.gameAllowlistEnabled -> R.string.game_allowlist_off
                                    state.gameAllowlistPresent == true -> R.string.game_allowlist_present
                                    else -> R.string.game_allowlist_not_verified
                                }))
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Text(stringResource(R.string.powerkeeper_title), style = MaterialTheme.typography.labelLarge)
                            Text(stringResource(R.string.ui_powerkeeper_guidance), style = MaterialTheme.typography.bodySmall)
                            state.providers.filter { it.installed }.forEach { provider ->
                                ActionRow(provider.name, stringResource(R.string.ui_open_battery_guidance),
                                    { onPowerKeeperSettings(provider.packageName, provider.name) }, "battery_${provider.packageName}")
                            }
                            ActionRow(stringResource(R.string.play_store_title), stringResource(R.string.ui_open_battery_guidance),
                                { onPowerKeeperSettings("com.android.vending", "Google Play Store") }, "battery_play_store")
                            HorizontalDivider(Modifier.padding(vertical = 8.dp))
                            Text(stringResource(R.string.smartpower_title), style = MaterialTheme.typography.labelLarge)
                            Text(stringResource(R.string.smartpower_summary), style = MaterialTheme.typography.bodySmall)
                            state.providers.filter { it.installed }.forEach { provider ->
                                DetailRow(provider.name, stringResource(when (provider.dozeExempt) {
                                    true -> R.string.doze_exempt
                                    false -> R.string.doze_not_exempt
                                    null -> R.string.game_allowlist_not_verified
                                }))
                            }
                            ActionRow(stringResource(R.string.doze_settings_title), null, onDozeSettings, "doze_settings")
                        }
                    }
                    item {
                        ExpandableSection(stringResource(R.string.ui_diagnostics), "diagnostics",
                            summary = stringResource(R.string.ui_check_history_summary, formatTime(state.lastCheck))) {
                            DetailRow(stringResource(R.string.service_status), stringResource(if (state.running) R.string.service_running else R.string.service_not_running))
                            DetailRow(stringResource(R.string.status_label_required_item), yesNo(state.requiredPresent))
                            DetailRow(stringResource(R.string.ui_last_check), formatTime(state.lastCheck))
                            DetailRow(stringResource(R.string.ui_last_success), formatTime(state.lastSuccess))
                            DetailRow(stringResource(R.string.ui_last_repair), formatTime(state.lastRepair))
                            DetailRow(stringResource(R.string.ui_last_stop), state.lastStop ?: stringResource(R.string.ui_last_stop_none))
                            if (state.stopHistory.size > 1) DetailRow(stringResource(R.string.ui_stop_history), state.stopHistory.joinToString("\n"))
                            DetailRow(stringResource(R.string.ui_last_error), state.lastError ?: stringResource(R.string.no_error))
                            if (state.lastErrorTime > 0) DetailRow(stringResource(R.string.ui_error_time), formatTime(state.lastErrorTime))
                            state.readError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            state.observerError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                            HorizontalDivider(Modifier.padding(vertical = 12.dp))
                            Text(stringResource(R.string.current_value_title), style = MaterialTheme.typography.labelLarge)
                            SelectionContainer {
                                Text(state.whitelist ?: stringResource(R.string.missing_current), Modifier.padding(top = 8.dp),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item { SectionLabel(stringResource(R.string.actions_title)) }
                    item {
                        SectionCard {
                            ActionRow(stringResource(R.string.wake_fcm), stringResource(R.string.ui_best_effort), onReconnect, "reconnect")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ActionRow(stringResource(R.string.open_fcm_diag), null, onDiagnostics, "open_diagnostics")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ActionRow(stringResource(R.string.ui_export_report), stringResource(R.string.ui_export_report_summary), onExportReport, "export_report")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ActionRow(stringResource(R.string.ui_export_protected), stringResource(R.string.ui_backup_summary), onExportProtected, "export_protected")
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            ActionRow(stringResource(R.string.ui_import_protected), null, onImportProtected, "import_protected")
                        }
                    }
                    item {
                        SectionCard {
                            Text(stringResource(R.string.fcm_apps_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(R.string.fcm_apps_summary), Modifier.padding(top = 6.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = onScan, enabled = !scanning,
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp).testTag("scan_apps")) {
                                Text(stringResource(if (scanning) R.string.ui_scanning else R.string.scan_fcm_apps))
                            }
                            scanFailure?.let { Text(it, Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                            if (apps != null) {
                                val bad = apps.filter { it.status != AutostartStatusReader.Status.ENABLED }
                                Text(stringResource(R.string.ui_scan_count, apps.size) + " · " + stringResource(R.string.ui_scan_review, bad.size),
                                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                bad.take(5).forEach { app ->
                                    HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                    ActionRow(app.label, statusText(app.status), { onAppSettings(app.packageName) })
                                }
                                val protectedNow = (state.providers + state.protectedApps).map { it.packageName }.toSet()
                                val suggested = apps.filter { it.packageName !in protectedNow }
                                if (suggested.isNotEmpty()) {
                                    Text(stringResource(R.string.ui_fcm_candidates), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
                                    suggested.take(5).forEach { app ->
                                        ActionRow(app.label, app.packageName, { onAddProtected(app.packageName) }, "suggest_${app.packageName}",
                                            trailing = { Text(stringResource(R.string.ui_add), Modifier.padding(end = 4.dp),
                                                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary) })
                                    }
                                }
                                if (apps.size > bad.size.coerceAtMost(5)) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    ActionRow(stringResource(R.string.ui_view_all, apps.size), null, { dialog = "scan" }, "view_all_apps")
                                }
                            }
                        }
                    }
                    item { Text(stringResource(R.string.fcm_detection_note), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    item { SectionLabel(stringResource(R.string.ui_settings)) }
                    item {
                        SectionCard {
                            ActionRow(stringResource(R.string.ui_check_update), when {
                                checkingUpdate -> stringResource(R.string.ui_update_checking)
                                update != null -> stringResource(R.string.ui_update_available, update.version)
                                else -> stringResource(R.string.ui_update_version, BuildConfig.VERSION_NAME)
                            }, { if (update != null) dialog = "update" else if (!checkingUpdate) { manualCheck = true; onCheckUpdate() } }, "check_update")
                        }
                    }
                    item {
                        SectionCard {
                            ActionRow(stringResource(R.string.appearance_title), stringResource(R.string.ui_appearance_modes), { dialog = "appearance" }, "appearance")
                        }
                    }
                    item {
                        SectionCard {
                            ActionRow(stringResource(R.string.advanced_title), state.key, { dialog = "advanced" }, "advanced")
                            Text(stringResource(R.string.ui_advanced_summary), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    item {
                        Text("HyperOS Custom · ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelLarge)
                        Text("HUNGBUI / Slowbuild", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.ui_attribution), Modifier.padding(top = 12.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
            // Explicit operations only (e.g. Save/import/update). Check results use the inline card.
            // Avoid Material3's opposite-theme inverseSurface, which looked purple/white in dark mode.
            SnackbarHost(snackbar, Modifier.align(Alignment.TopCenter).widthIn(max = 640.dp).fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp).testTag("top_toast")) { data ->
                val shape = RoundedCornerShape(16.dp)
                Snackbar(data, modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape),
                    shape = shape, containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                    dismissActionContentColor = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    when (dialog) {
        "provider", "apps" -> {
            val isProvider = dialog == "provider"
            var showAll by rememberSaveable { mutableStateOf(false) }
            val source = if (showAll) allApps else apps
            val google = stringResource(R.string.ui_google_provider)
            val microg = stringResource(R.string.ui_microg_provider)
            val choices = if (isProvider) listOf(SettingsGuard.GMS to google, SettingsGuard.MICROG to microg) +
                state.providers.filter { it.packageName !in SettingsGuard.KNOWN_PROVIDERS }.map { it.packageName to it.name }
            else remember(state.protectedApps, state.providers, source) {
                val providers = state.providers.mapTo(hashSetOf()) { it.packageName }
                val labels = (state.protectedApps.map { it.packageName to it.name } +
                    source.orEmpty().map { it.packageName to it.label }).toMap()
                labels.filterKeys { it !in providers }.toList()
            }
            val initial = (if (isProvider) state.providers else state.protectedApps).mapTo(linkedSetOf()) { it.packageName }
            MultiChoiceDialog(stringResource(if (isProvider) R.string.select_provider else R.string.ui_choose_apps), choices,
                initial, allowEmpty = true, showSearch = !isProvider,
                loading = !isProvider && (if (showAll) scanningAll else scanning),
                loadingError = if (isProvider) null else if (showAll) allAppsFailure else scanFailure,
                onRetry = if (showAll) onScanAll else onScan,
                extra = if (isProvider) null else ({ Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val label = stringResource(R.string.ui_show_all_apps)
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(showAll, { showAll = it; if (it) onScanAll() }, Modifier.testTag("show_all_apps")
                        .semantics { contentDescription = label }) } }),
                onDismiss = { dialog = null }) {
                if (isProvider) onSelectProviders(it) else onSelectProtected(it)
                dialog = null
            }
        }
        "scan" -> {
            var q by rememberSaveable { mutableStateOf("") }
            val maxList = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text(stringResource(R.string.fcm_apps_title)) }, text = { Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().testTag("scan_search"), singleLine = true,
                    placeholder = { Text(stringResource(android.R.string.search_go)) })
                val filtered = apps.orEmpty().filter { q.isBlank() || it.label.contains(q, true) || it.packageName.contains(q, true) }
                if (filtered.isEmpty()) Text(stringResource(R.string.ui_no_matching_apps),
                    Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = maxList)) {
                    items(filtered, key = { it.packageName }) { app ->
                        ActionRow(app.label, statusText(app.status) + " · " + app.packageName, { dialog = null; onAppSettings(app.packageName) })
                    }
                }
            } }, confirmButton = {}, dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(android.R.string.cancel)) } })
        }
        "update" -> if (update != null) AlertDialog(onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.ui_update_available, update.version)) },
            text = { Text(stringResource(if (UpdateChecker.canInstallInApp) R.string.ui_update_summary else R.string.ui_update_summary_adb)) },
            confirmButton = { if (UpdateChecker.canInstallInApp) TextButton(onClick = { dialog = null; onInstallUpdate() }, enabled = updateProgress == null,
                modifier = Modifier.testTag("update_install")) { Text(stringResource(R.string.ui_update_install)) } },
            dismissButton = { TextButton(onClick = { dialog = null; onOpenUpdate(update.url) }) { Text(stringResource(R.string.ui_update_notes)) } })
        "appearance" -> ChoiceDialog(stringResource(R.string.appearance_title), listOf(
            stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
            onDismiss = { dialog = null }) { dialog = null; onAppearance(listOf("system", "light", "dark")[it]) }
        "advanced" -> AdvancedDialog(state, onDismiss = { dialog = null }) { key, providers, apps ->
            dialog = null
            onSaveConfig(key, providers, apps)
        }
    }
}

@Preview(widthDp = 360, heightDp = 800, showBackground = true)
@Composable private fun DashboardPreview() { HyperOsCustomTheme("light") { GuardDashboard(GuardUiState()) } }
