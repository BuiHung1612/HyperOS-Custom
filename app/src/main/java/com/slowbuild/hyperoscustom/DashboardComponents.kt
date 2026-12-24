package com.slowbuild.hyperoscustom

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@Composable internal fun SectionCard(tonal: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(
        containerColor = if (tonal) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp), content = content)
    }
}

/** Only verified success uses green; neutral, unverified and actionable states have distinct copy. */
internal enum class BadgeTone { NEUTRAL, SUCCESS, WARNING, ERROR }
@Composable private fun badgeColors(tone: BadgeTone): Pair<Color, Color> {
    val dark = LocalIsDark.current
    val colors = MaterialTheme.colorScheme
    return when (tone) {
        BadgeTone.NEUTRAL -> colors.surfaceVariant to colors.onSurfaceVariant
        BadgeTone.SUCCESS -> if (dark) Color(0xFF173925) to Color(0xFFA0E7B9)
            else Color(0xFFDAF2E2) to Color(0xFF155B34)
        BadgeTone.WARNING -> if (dark) Color(0xFF3A2A13) to Color(0xFFFFD286)
            else Color(0xFFFFECCB) to Color(0xFF754100)
        BadgeTone.ERROR -> colors.errorContainer to colors.onErrorContainer
    }
}
@Composable internal fun StateBadge(text: String, tone: BadgeTone = BadgeTone.NEUTRAL) {
    val (container, content) = badgeColors(tone)
    Surface(color = container, contentColor = content, shape = RoundedCornerShape(12.dp)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

internal enum class PrimaryProtectionAction { CHOOSE_PROVIDER, SETUP, ENABLE, CHECK }
internal fun primaryProtectionAction(state: GuardUiState): PrimaryProtectionAction = when {
    state.providers.isEmpty() || state.providers.any { !it.installed } -> PrimaryProtectionAction.CHOOSE_PROVIDER
    !state.canWrite -> PrimaryProtectionAction.SETUP
    !state.enabled -> PrimaryProtectionAction.ENABLE
    else -> PrimaryProtectionAction.CHECK
}

/** Each signal reports its own observation rather than treating a running service as delivered push. */
@Composable internal fun ProtectionOverview(
    state: GuardUiState, busy: Boolean, checkingManually: Boolean, manualCheckFeedback: InlineCheckFeedback?,
    onQuickProtect: () -> Unit, onChooseProvider: () -> Unit,
) {
    val primaryAction = primaryProtectionAction(state)
    val hasProvider = state.providers.isNotEmpty() && state.providers.all { it.installed }
    val title = when {
        state.monitoringVerified -> R.string.status_protected
        !hasProvider || !state.canWrite -> R.string.ui_finish_setup
        !state.enabled -> R.string.ui_paused
        else -> R.string.status_attention
    }
    val status = when {
        state.monitoringVerified -> R.string.ui_checks_passed to BadgeTone.SUCCESS
        state.running -> R.string.service_running to BadgeTone.NEUTRAL
        state.enabled -> R.string.service_not_running to BadgeTone.WARNING
        else -> R.string.ui_off to BadgeTone.NEUTRAL
    }
    val actionTitle = if (busy) R.string.ui_checking else when (primaryAction) {
        PrimaryProtectionAction.CHOOSE_PROVIDER -> R.string.select_provider
        PrimaryProtectionAction.SETUP -> R.string.ui_finish_setup_action
        PrimaryProtectionAction.ENABLE -> R.string.ui_enable_protection
        PrimaryProtectionAction.CHECK -> R.string.ui_check_repair
    }
    SectionCard(tonal = true) {
        StateBadge(stringResource(status.first), status.second)
        Text(stringResource(title), Modifier.padding(top = 10.dp).testTag("guard_headline"),
            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text(stringResource(when {
            state.monitoringVerified -> R.string.ui_verified_summary
            !hasProvider -> R.string.ui_provider_needed
            !state.canWrite -> R.string.ui_setup_permission_explained
            !state.enabled -> R.string.ui_idle_summary
            else -> R.string.ui_attention_summary
        }), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = if (primaryAction == PrimaryProtectionAction.CHOOSE_PROVIDER) onChooseProvider else onQuickProtect,
            enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)
                .heightIn(min = 52.dp).testTag("quick_protect")) {
            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary)
            else Icon(if (primaryAction == PrimaryProtectionAction.CHOOSE_PROVIDER) Icons.Outlined.Settings
                else Icons.Outlined.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(actionTitle), style = MaterialTheme.typography.labelLarge)
        }
        CheckInlineStatus(state, checkingManually, manualCheckFeedback)
        HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 6.dp))
        StateLine(stringResource(R.string.service_status), stringResource(
            if (state.running) R.string.service_running else R.string.service_not_running),
            if (state.running || !state.enabled) BadgeTone.NEUTRAL else BadgeTone.WARNING)
        StateLine(stringResource(R.string.status_label_permission),
            stringResource(if (state.canWrite) R.string.status_value_granted else R.string.status_value_not_granted),
            if (state.canWrite) BadgeTone.SUCCESS else BadgeTone.WARNING)
        val known = state.readError == null && state.whitelist != null && state.providers.isNotEmpty()
        val allPresent = state.requiredPresent && state.selfWhitelisted
        StateLine(stringResource(R.string.ui_whitelist_title), stringResource(when {
            !known -> R.string.ui_entry_unknown
            allPresent -> R.string.ui_entries_present
            else -> R.string.ui_entries_missing
        }), when { !known -> BadgeTone.NEUTRAL; allPresent -> BadgeTone.SUCCESS; else -> BadgeTone.WARNING })
        if (state.lastCheck > 0 && currentCheckFeedback(state, manualCheckFeedback)?.kind != CheckFeedbackKind.SUCCESS)
            Text(stringResource(R.string.ui_check_history_summary, formatTime(state.lastCheck)),
            Modifier.padding(top = 5.dp), style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
/** Persistent, contextual feedback below the relevant action instead of a transient overlay. */
@Composable internal fun CheckInlineStatus(
    state: GuardUiState, checking: Boolean, manualFeedback: InlineCheckFeedback?,
) {
    val result = if (checking) InlineCheckFeedback(stringResource(R.string.ui_checking), CheckFeedbackKind.NEUTRAL)
        else currentCheckFeedback(state, manualFeedback)
    val current = result ?: when {
        state.enabled && !state.running && state.lastStop != null -> InlineCheckFeedback(
            stringResource(R.string.ui_last_stop_notice, state.lastStop), CheckFeedbackKind.ERROR)
        state.enabled && state.lastCheckSucceeded && (!state.requiredPresent || !state.selfWhitelisted ||
            (state.gameAllowlistEnabled && state.gameAllowlistPresent != true)) ->
            InlineCheckFeedback(stringResource(R.string.ui_check_entries_changed), CheckFeedbackKind.ERROR)
        else -> null
    } ?: return
    if (current.kind != CheckFeedbackKind.ERROR) {
        // A healthy manual result is a quiet timestamp, not a second "success" card.
        val successful = current.kind == CheckFeedbackKind.SUCCESS
        val text = if (successful) stringResource(R.string.ui_manual_check_success,
            formatTime(state.lastCheck.takeIf { it > 0 } ?: current.at)) else current.message
        Text(text, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("inline_check_feedback"),
            style = MaterialTheme.typography.labelSmall,
            color = if (successful) badgeColors(BadgeTone.SUCCESS).second else MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        val (container, content) = badgeColors(BadgeTone.ERROR)
        Surface(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("inline_check_feedback"),
            shape = RoundedCornerShape(12.dp), color = container, contentColor = content) {
            Text(current.message, Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                style = MaterialTheme.typography.bodySmall, color = content)
        }
    }
}

@Composable internal fun StateLine(label: String, value: String, tone: BadgeTone) {
    // Weighted columns wrap at narrow/large-text widths, without pushing status off-screen.
    val (_, statusColor) = badgeColors(tone)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
        Text(label, Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.weight(1.1f), style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium, textAlign = TextAlign.End,
            color = if (tone == BadgeTone.NEUTRAL) MaterialTheme.colorScheme.onSurface else statusColor)
    }
}
@Composable internal fun ProviderHealthRow(provider: GuardedApp, readable: Boolean, onOpen: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("provider_${provider.packageName}")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(provider.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(provider.packageName, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (provider.installed) {
                val description = stringResource(R.string.ui_open_autostart, provider.name)
                TextButton(onClick = { onOpen(provider.packageName) },
                    modifier = Modifier.testTag("open_autostart_${provider.packageName}")
                        .semantics { contentDescription = description }) {
                    Text(stringResource(R.string.ui_app_info))
                }
            }
        }
        if (!provider.installed) {
            StateBadge(stringResource(R.string.ui_not_installed), BadgeTone.WARNING)
        } else {
            StateLine(stringResource(R.string.ui_whitelist_title), stringResource(when {
                !readable -> R.string.ui_entry_unknown
                provider.present -> R.string.ui_entries_present
                else -> R.string.ui_entries_missing
            }), when { !readable -> BadgeTone.NEUTRAL; provider.present -> BadgeTone.SUCCESS; else -> BadgeTone.WARNING })
            val autostartTone = when {
                provider.autostart == AutostartStatusReader.Status.ENABLED -> BadgeTone.SUCCESS
                provider.autostart.isOff -> BadgeTone.WARNING
                else -> BadgeTone.NEUTRAL
            }
            StateLine(stringResource(R.string.ui_autostart_title), statusText(provider.autostart), autostartTone)
        }
    }
}
@Composable internal fun ToggleRow(title: String, subtitle: String, checked: Boolean, busy: Boolean,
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
@Composable internal fun ActionRow(title: String, value: String?, action: () -> Unit, tag: String = title,
    enabled: Boolean = true, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button, onClick = action)
        .heightIn(min = 56.dp).testTag(tag),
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
@Composable internal fun SectionLabel(text: String) {
    Text(text, Modifier.padding(start = 3.dp, top = 4.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable internal fun ExpandableSection(title: String, tag: String, summary: String? = null, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    SectionCard {
        val expansion = stringResource(if (expanded) R.string.ui_collapse else R.string.ui_expand)
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }
            .heightIn(min = 48.dp).testTag(tag).semantics { stateDescription = expansion },
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                summary?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Icon(if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null)
        }
        AnimatedVisibility(expanded) { Column(content = content) }
    }
}
@Composable internal fun DetailRow(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}
@Composable internal fun ChoiceDialog(title: String, choices: List<String>, onDismiss: () -> Unit, onSelect: (Int) -> Unit) {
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
@Composable internal fun MultiChoiceDialog(title: String, choices: List<Pair<String, String>>, initial: Set<String>,
    allowEmpty: Boolean, showSearch: Boolean, loading: Boolean = false, loadingError: String? = null,
    onRetry: () -> Unit = {}, extra: (@Composable () -> Unit)? = null, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
    var selected by rememberSaveable { mutableStateOf(initial.toList()) }
    var query by rememberSaveable { mutableStateOf("") }
    val selectedPackages = remember(selected) { selected.toHashSet() }
    val filtered = remember(choices, query) {
        choices.withIndex().filter { (_, choice) ->
            query.isBlank() || choice.first.contains(query, true) || choice.second.contains(query, true)
        }
    }
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = { Column {
        if (showSearch) OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("choice_search"), singleLine = true,
            placeholder = { Text(stringResource(android.R.string.search_go)) })
        extra?.invoke()
        Text(stringResource(R.string.ui_selected_count, selected.size),
            Modifier.padding(top = 10.dp, bottom = 4.dp).testTag("choice_count"),
            style = MaterialTheme.typography.labelMedium)
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
            Text(stringResource(R.string.ui_scanning), style = MaterialTheme.typography.bodySmall)
        } else if (loadingError != null) {
            Text(loadingError, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error)
            TextButton(onClick = onRetry, modifier = Modifier.testTag("choice_retry")) {
                Text(stringResource(R.string.ui_try_again))
            }
        } else if (filtered.isEmpty()) {
            Text(stringResource(if (query.isBlank()) R.string.ui_no_apps_listed else R.string.ui_no_matching_apps),
                Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = maxList)) {
            items(filtered, key = { it.value.first }) { (index, choice) ->
                val (pkg, label) = choice
                val on = pkg in selectedPackages
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                    .toggleable(value = on, role = Role.Checkbox, onValueChange = {
                        selected = if (it) selected + pkg else selected - pkg
                    }).testTag("choice_$index"), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(on, null)
                    Column(Modifier.weight(1f).padding(start = 8.dp, top = 8.dp, bottom = 8.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        if (label != pkg) Text(pkg, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    } }, confirmButton = { TextButton(onClick = { onSave(selected.toSet()) }, enabled = allowEmpty || selected.isNotEmpty(),
        modifier = Modifier.testTag("choice_save")) { Text(stringResource(R.string.ui_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
@Composable internal fun AdvancedDialog(state: GuardUiState, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var key by rememberSaveable { mutableStateOf(state.key) }
    var providers by rememberSaveable { mutableStateOf(state.providers.joinToString(",") { it.packageName }) }
    var apps by rememberSaveable { mutableStateOf(state.protectedApps.joinToString(",") { it.packageName }) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.advanced_title)) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(key, { key = it }, label = { Text(stringResource(R.string.label_key)) }, singleLine = true)
            OutlinedTextField(providers, { providers = it }, label = { Text(stringResource(R.string.ui_push_provider_packages)) }, singleLine = true)
            OutlinedTextField(apps, { apps = it }, label = { Text(stringResource(R.string.ui_protected_app_packages)) }, singleLine = true)
            Text(stringResource(R.string.ui_advanced_summary), style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = { TextButton(onClick = { onSave(key, providers, apps) }) { Text(stringResource(R.string.save_configuration)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) } })
}
@Composable internal fun statusText(status: AutostartStatusReader.Status) = stringResource(when (status) {
    AutostartStatusReader.Status.ENABLED -> R.string.autostart_enabled
    AutostartStatusReader.Status.PARTIAL -> R.string.autostart_partial
    AutostartStatusReader.Status.DISABLED -> R.string.autostart_disabled
    AutostartStatusReader.Status.UNKNOWN -> R.string.ui_unverified
})
@Composable internal fun nextAutostart(status: AutostartStatusReader.Status, name: String) =
    stringResource(if (status.isOff) R.string.ui_next_autostart else R.string.ui_next_check_autostart, name)
@Composable internal fun yesNo(value: Boolean) = stringResource(if (value) R.string.status_value_yes else R.string.status_value_no)
@Composable internal fun formatTime(value: Long) = if (value == 0L) stringResource(R.string.never)
    else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(value))
