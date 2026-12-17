package com.slowbuild.hyperoscustom

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.materialIcon
import androidx.compose.material.icons.materialPath
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

private val KNOWN_PROVIDERS = SettingsGuard.KNOWN_PROVIDERS

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HyperOsCustomTheme(mode: String = "system", content: @Composable () -> Unit) {
    val dark = when (mode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    // Pure black / pure white, neutral greys only: no brand tint.
    val colors = if (dark) darkColorScheme(primary = Color.White, onPrimary = Color.Black,
        primaryContainer = Color(0xFF1F1F1F), onPrimaryContainer = Color.White,
        background = Color.Black, surface = Color(0xFF0E0E0E), surfaceVariant = Color(0xFF1A1A1A),
        onSurface = Color(0xFFF2F2F2), onSurfaceVariant = Color(0xFF9A9A9A), outlineVariant = Color(0xFF262626),
        surfaceContainerHigh = Color(0xFF161616), surfaceContainerHighest = Color(0xFF1F1F1F), surfaceContainer = Color(0xFF0E0E0E),
        outline = Color(0xFF4D4D4D))
        else lightColorScheme(primary = Color(0xFF111111), onPrimary = Color.White,
            primaryContainer = Color(0xFFEDEDED), onPrimaryContainer = Color(0xFF111111),
            background = Color.White, surface = Color(0xFFF6F6F6), surfaceVariant = Color(0xFFEDEDED),
            onSurface = Color(0xFF111111), onSurfaceVariant = Color(0xFF6B6B6B), outlineVariant = Color(0xFFE2E2E2),
            surfaceContainerHigh = Color.White, surfaceContainerHighest = Color(0xFFEDEDED), surfaceContainer = Color(0xFFF6F6F6),
            outline = Color(0xFF9A9A9A))
    MaterialTheme(colorScheme = colors, shapes = Shapes(medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(24.dp))) {
        // no pressed ripple: it gets clipped inside padded buttons
        CompositionLocalProvider(LocalRippleConfiguration provides null, LocalIsDark provides dark, content = content)
    }
}

internal val LocalIsDark = staticCompositionLocalOf { false }

private fun themeIcon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black)).build()
private val MoonIcon = themeIcon("Moon", "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9 9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36 -0.98,1.37 -2.58,2.26 -4.4,2.26 -2.98,0 -5.4,-2.42 -5.4,-5.4 0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3z")
private val SunIcon = themeIcon("Sun", "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5 5,-2.24 5,-5 -2.24,-5 -5,-5zM2,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM20,13h2c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1h-2c-0.55,0 -1,0.45 -1,1s0.45,1 1,1zM11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1zM5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58zM18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0 -0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0 0.39,-0.39 0.39,-1.03 0,-1.41l-1.06,-1.06zM19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06zM7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41 -0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0l1.06,-1.06z")

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun GuardDashboard(
    state: GuardUiState,
    busy: Boolean = false,
    scanning: Boolean = false,
    apps: List<ScannedApp>? = null,
    message: String? = null,
    onDismissMessage: () -> Unit = {},
    onToggleProtection: (Boolean) -> Unit = {},
    onToggleNotification: (Boolean) -> Unit = {},
    onRepair: () -> Unit = {},
    onQuickProtect: () -> Unit = {},
    onSelectProviders: (Set<String>) -> Unit = {},
    onSaveConfig: (String, String) -> Unit = { _, _ -> },
    onPermission: () -> Unit = {},
    onTargetSettings: (String) -> Unit = {},
    onSelfSettings: () -> Unit = {},
    onSelfBattery: () -> Unit = {},
    onNotificationSettings: () -> Unit = {},
    onReconnect: () -> Unit = {},
    onDiagnostics: () -> Unit = {},
    onScan: () -> Unit = {},
    allApps: List<ScannedApp>? = null,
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
    var manualCheck by remember { mutableStateOf(false) }
    LaunchedEffect(checkingUpdate) {
        if (!checkingUpdate && manualCheck) { manualCheck = false; if (update != null) dialog = "update" }
    }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        if (message != null) { snackbar.showSnackbar(message, withDismissAction = true); onDismissMessage() }
    }
    Scaffold(
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (advanced) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 5.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { advanced = false }, modifier = Modifier.testTag("back")) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.ui_back))
                }
            } else Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 22.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val resources = LocalContext.current.resources
                val monogram = remember(resources) {
                    android.graphics.BitmapFactory.decodeResource(resources, R.drawable.app_icon).asImageBitmap()
                }
                Image(monogram, null, Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)))
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("SLOWBUILD", fontSize = 10.sp, letterSpacing = 2.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val isDark = LocalIsDark.current
                IconButton(onClick = { onAppearance(if (isDark) "light" else "dark") }, modifier = Modifier.testTag("theme_toggle")) {
                    Icon(if (isDark) SunIcon else MoonIcon, stringResource(R.string.appearance_title))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        key(advanced) {
            LazyColumn(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).testTag("dashboard_scroll"),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!advanced) {
                    item {
                        SectionCard(tonal = true) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Notifications, null, tint = MaterialTheme.colorScheme.primary)
                                Text(stringResource(R.string.ui_notification_guard), Modifier.weight(1f).padding(start = 10.dp),
                                    style = MaterialTheme.typography.labelLarge)
                                StatusPill(stringResource(if (state.running) R.string.service_running else R.string.ui_off), state.running)
                            }
                            val title = when {
                                state.monitoringVerified -> R.string.status_protected
                                !state.canWrite -> R.string.ui_finish_setup
                                !state.enabled -> R.string.ui_paused
                                else -> R.string.status_attention
                            }
                            Text(stringResource(title), Modifier.padding(top = 18.dp).testTag("guard_headline"),
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(if (state.monitoringVerified) R.string.ui_verified_summary
                                else if (!state.enabled && state.canWrite) R.string.ui_idle_summary else R.string.ui_attention_summary),
                                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!state.monitoringVerified) {
                                val blocker = state.providers.firstOrNull { it.installed && it.autostart != AutostartStatusReader.Status.ENABLED }
                                val next = when {
                                    !state.canWrite -> stringResource(R.string.ui_next_permission)
                                    !state.enabled -> stringResource(R.string.ui_next_enable)
                                    state.selfAutostart != AutostartStatusReader.Status.ENABLED -> stringResource(R.string.ui_next_autostart, stringResource(R.string.app_name))
                                    blocker != null -> stringResource(R.string.ui_next_autostart, blocker.name)
                                    else -> null
                                }
                                val fix: () -> Unit = {
                                    if (!state.canWrite || !state.enabled) onQuickProtect()
                                    else if (state.selfAutostart != AutostartStatusReader.Status.ENABLED) onSelfSettings()
                                    else blocker?.let { onTargetSettings(it.packageName) }
                                }
                                if (next != null) Surface(onClick = fix, Modifier.padding(top = 12.dp).fillMaxWidth().testTag("next_step"),
                                    shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = .12f)) {
                                    Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(next, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.primary)
                                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                            state.autostartOff(stringResource(R.string.app_name)).forEach { (pkg, name) ->
                                OutlinedButton(onClick = { if (pkg == BuildConfig.APPLICATION_ID) onSelfSettings() else onTargetSettings(pkg) },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("open_autostart_$pkg")) {
                                    Text(stringResource(R.string.ui_open_autostart, name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Button(onClick = onQuickProtect, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).heightIn(min = 52.dp).testTag("quick_protect")) {
                                Icon(Icons.Outlined.Refresh, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp))
                                Text(stringResource(if (busy) R.string.ui_checking
                                    else if (!state.enabled) R.string.ui_enable_protection else R.string.ui_check_repair))
                            }
                        }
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
                        val known = state.providers.filter { it.packageName in KNOWN_PROVIDERS }
                        val extra = state.providers.filter { it.packageName !in KNOWN_PROVIDERS }
                        val pushOk = known.isNotEmpty() && known.all { it.installed && it.autostart == AutostartStatusReader.Status.ENABLED }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GridTile(Icons.Outlined.Notifications, stringResource(R.string.ui_monitored_app).lowercase().replaceFirstChar { it.uppercase() },
                                    known.joinToString(" + ") { it.name }.ifEmpty { stringResource(R.string.ui_tile_none) },
                                    { if (!busy) dialog = "provider" }, "select_provider", Modifier.weight(1f).fillMaxHeight()) {
                                    StatusPill(stringResource(if (pushOk) R.string.autostart_enabled else R.string.status_attention), pushOk)
                                }
                                GridTile(Icons.Outlined.Lock, stringResource(R.string.ui_protected_apps), stringResource(R.string.ui_tile_apps_summary),
                                    { if (!busy) { if (apps == null) onScan(); dialog = "apps" } }, "select_apps", Modifier.weight(1f).fillMaxHeight()) {
                                    StatusPill(if (extra.isEmpty()) stringResource(R.string.ui_tile_none)
                                        else LocalContext.current.resources.getQuantityString(R.plurals.ui_tile_apps, extra.size, extra.size), extra.isNotEmpty())
                                }
                            }
                            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                GridTile(Icons.Outlined.Settings, stringResource(R.string.ui_advanced_options),
                                    stringResource(R.string.ui_advanced_options_summary), { advanced = true }, "advanced_options", Modifier.fillMaxWidth().fillMaxHeight())
                            }
                        }
                    }
                } else {
                    item { PageTitle(stringResource(R.string.ui_advanced_options), stringResource(R.string.ui_manual_summary)) }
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
                            ToggleRow(stringResource(R.string.automatic_protection), stringResource(R.string.ui_automatic_summary),
                                state.enabled, busy, onToggleProtection, "protection_switch")
                            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            ToggleRow(stringResource(R.string.persistent_notification), stringResource(R.string.ui_notification_summary),
                                state.persistent, busy, onToggleNotification, "notification_switch")
                            OutlinedButton(onClick = onRepair, enabled = !busy,
                                modifier = Modifier.fillMaxWidth().testTag("manual_repair")) {
                                Text(stringResource(R.string.ui_check_repair))
                            }
                        }
                    }
                    item {
                        ExpandableSection(stringResource(R.string.ui_setup), "setup") {
                            ActionRow(stringResource(R.string.status_label_permission), stringResource(if (state.canWrite)
                                R.string.status_value_granted else R.string.status_value_not_granted), onPermission, "permission_settings")
                            ActionRow(stringResource(R.string.status_label_self_autostart), statusText(state.selfAutostart), onSelfSettings, "self_settings")
                            ActionRow(stringResource(R.string.status_label_self_whitelist), yesNo(state.selfWhitelisted), onSelfBattery, "self_battery")
                            ActionRow(stringResource(R.string.ui_notification_visibility), yesNo(state.foreground), onNotificationSettings, "notification_settings")
                        }
                    }
                    item {
                        ExpandableSection(stringResource(R.string.ui_diagnostics), "diagnostics") {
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
                    item { Text(stringResource(R.string.actions_title), style = MaterialTheme.typography.titleMedium) }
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
                            if (apps != null) {
                                val bad = apps.filter { it.status != AutostartStatusReader.Status.ENABLED }
                                Text(stringResource(R.string.ui_scan_count, apps.size) + " · " + stringResource(R.string.ui_scan_attention, bad.size),
                                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                bad.take(5).forEach { app ->
                                    HorizontalDivider(Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                                    ActionRow(app.label, statusText(app.status), { onAppSettings(app.packageName) })
                                }
                                val protectedNow = state.providers.map { it.packageName }.toSet()
                                val suggested = apps.filter { it.packageName !in protectedNow }
                                if (suggested.isNotEmpty()) {
                                    Text(stringResource(R.string.ui_suggested_title), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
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
                    item { Text(stringResource(R.string.ui_settings), style = MaterialTheme.typography.titleMedium) }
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
    }
    when (dialog) {
        "provider", "apps" -> {
            val current = state.providers.map { it.packageName }
            val isProvider = dialog == "provider"
            var showAll by rememberSaveable { mutableStateOf(false) }
            val source = if (showAll) allApps ?: apps else apps
            val keep = current.filter { (it in KNOWN_PROVIDERS) != isProvider }.toSet()
            val choices = if (isProvider) listOf(SettingsGuard.GMS to stringResource(R.string.ui_google_provider),
                SettingsGuard.MICROG to stringResource(R.string.ui_microg_provider))
            else (current.filter { it !in KNOWN_PROVIDERS } + source.orEmpty().map { it.packageName }).distinct().map { p ->
                p to (source?.firstOrNull { it.packageName == p }?.label ?: state.providers.firstOrNull { it.packageName == p }?.name ?: p) }
            MultiChoiceDialog(stringResource(if (isProvider) R.string.select_provider else R.string.ui_choose_apps), choices,
                current.filter { (it in KNOWN_PROVIDERS) == isProvider }.toSet(), keep.isNotEmpty(), showSearch = !isProvider,
                extra = if (isProvider) null else ({ Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ui_show_all_apps), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(showAll, { showAll = it; if (it) onScanAll() }, Modifier.testTag("show_all_apps")) } }),
                onDismiss = { dialog = null }) { onSelectProviders(keep + it); dialog = null }
        }
        "scan" -> {
            var q by rememberSaveable { mutableStateOf("") }
            val maxList = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
            AlertDialog(onDismissRequest = { dialog = null }, title = { Text(stringResource(R.string.fcm_apps_title)) }, text = { Column {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().testTag("scan_search"), singleLine = true,
                    placeholder = { Text(stringResource(android.R.string.search_go)) })
                LazyColumn(Modifier.heightIn(max = maxList)) {
                    items(apps.orEmpty().filter { q.isBlank() || it.label.contains(q, true) || it.packageName.contains(q, true) }, key = { it.packageName }) { app ->
                        ActionRow(app.label, statusText(app.status) + " · " + app.packageName, { dialog = null; onAppSettings(app.packageName) })
                    }
                }
            } }, confirmButton = {}, dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(android.R.string.cancel)) } })
        }
        "update" -> if (update != null) AlertDialog(onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.ui_update_available, update.version)) },
            text = { Text(stringResource(R.string.ui_update_summary)) },
            confirmButton = { TextButton(onClick = { dialog = null; onInstallUpdate() }, enabled = updateProgress == null,
                modifier = Modifier.testTag("update_install")) { Text(stringResource(R.string.ui_update_install)) } },
            dismissButton = { TextButton(onClick = { dialog = null; onOpenUpdate(update.url) }) { Text(stringResource(R.string.ui_update_notes)) } })
        "appearance" -> ChoiceDialog(stringResource(R.string.appearance_title), listOf(
            stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark)),
            onDismiss = { dialog = null }) { dialog = null; onAppearance(listOf("system", "light", "dark")[it]) }
        "advanced" -> AdvancedDialog(state, onDismiss = { dialog = null }) { key, item -> dialog = null; onSaveConfig(key, item) }
    }
}

@Composable private fun SectionCard(tonal: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(
        containerColor = if (tonal) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp), content = content)
    }
}
@Composable private fun GridTile(icon: ImageVector, title: String, summary: String, onClick: () -> Unit, tag: String,
    modifier: Modifier = Modifier, footer: (@Composable () -> Unit)? = null) {
    Card(onClick, modifier.testTag(tag), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxSize().padding(18.dp)) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Text(title, Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(summary, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (footer != null) { Spacer(Modifier.weight(1f)); Box(Modifier.padding(top = 10.dp)) { footer() } }
        }
    }
}
@Composable private fun PageTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun StatusPill(text: String, active: Boolean) {
    Surface(color = if (active) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(50)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun ToggleRow(title: String, subtitle: String, checked: Boolean, busy: Boolean,
    onToggle: (Boolean) -> Unit, tag: String) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onToggle, enabled = !busy, modifier = Modifier.testTag(tag).semantics {
            contentDescription = title
        })
    }
}
@Composable private fun ActionRow(title: String, value: String?, action: () -> Unit, tag: String = title,
    trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = 56.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 10.dp, horizontal = 2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            if (value != null) Text(value, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing?.invoke()
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable private fun ExpandableSection(title: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionCard {
        Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 48.dp).testTag(tag),
            verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Icon(if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                stringResource(if (expanded) R.string.ui_collapse else R.string.ui_expand))
        }
        AnimatedVisibility(expanded) { Column(content = content) }
    }
}
@Composable private fun DetailRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
@Composable private fun ChoiceDialog(title: String, choices: List<String>, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.heightIn(max = maxList).verticalScroll(rememberScrollState())) {
            choices.forEachIndexed { index, choice ->
                TextButton(onClick = { onSelect(index) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("choice_$index")) { Text(choice, Modifier.fillMaxWidth()) }
            }
        }
    }, confirmButton = {}, dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
@Composable private fun ProviderRow(p: Provider, onOpen: (String) -> Unit) {
    ActionRow(p.name, p.packageName, { onOpen(p.packageName) }, "provider_${p.packageName}", trailing = {
        StatusPill(if (p.installed) statusText(p.autostart) else stringResource(R.string.ui_not_installed),
            p.installed && p.autostart == AutostartStatusReader.Status.ENABLED)
    })
}
@Composable private fun MultiChoiceDialog(title: String, choices: List<Pair<String, String>>, initial: Set<String>,
    allowEmpty: Boolean, showSearch: Boolean, extra: (@Composable () -> Unit)? = null, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial.toList()) }
    var query by rememberSaveable { mutableStateOf("") }
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Column {
        if (showSearch) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("choice_search"), singleLine = true,
            placeholder = { Text(stringResource(android.R.string.search_go)) })
        extra?.invoke()
        Column(Modifier.heightIn(max = maxList).verticalScroll(rememberScrollState())) {
            choices.forEachIndexed { index, (pkg, label) ->
                if (query.isNotBlank() && !label.contains(query, true) && !pkg.contains(query, true)) return@forEachIndexed
                val on = pkg in selected
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { selected = if (on) selected - pkg else selected + pkg }
                    .testTag("choice_$index"), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, null)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (label != pkg) Text(pkg, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    } }, confirmButton = { TextButton(onClick = { onSave(selected.toSet()) }, enabled = allowEmpty || selected.isNotEmpty(),
        modifier = Modifier.testTag("choice_save")) { Text(stringResource(R.string.ui_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
@Composable private fun AdvancedDialog(state: GuardUiState, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var key by rememberSaveable { mutableStateOf(state.key) }
    var item by rememberSaveable { mutableStateOf(state.required) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.advanced_title)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(key, { key = it }, label = { Text(stringResource(R.string.label_key)) }, singleLine = true)
            OutlinedTextField(item, { item = it }, label = { Text(stringResource(R.string.label_item)) }, singleLine = true)
            Text(stringResource(R.string.ui_advanced_summary), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { onSave(key, item) }) { Text(stringResource(R.string.save_configuration)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
@Composable private fun statusText(status: AutostartStatusReader.Status) = stringResource(when (status) {
    AutostartStatusReader.Status.ENABLED -> R.string.autostart_enabled
    AutostartStatusReader.Status.PARTIAL -> R.string.autostart_partial
    AutostartStatusReader.Status.DISABLED -> R.string.autostart_disabled
    AutostartStatusReader.Status.UNKNOWN -> R.string.ui_unverified
})
@Composable private fun yesNo(value: Boolean) = stringResource(if (value) R.string.status_value_yes else R.string.status_value_no)
@Composable private fun formatTime(value: Long) = if (value == 0L) stringResource(R.string.never)
    else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(value))

@Preview(widthDp = 360, heightDp = 800, showBackground = true)
@Composable private fun DashboardPreview() { HyperOsCustomTheme("light") { GuardDashboard(GuardUiState()) } }
