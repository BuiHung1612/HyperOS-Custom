package com.slowbuild.hyperoscustom

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.DateFormat
import java.util.Date

@Composable internal fun SectionCard(tonal: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(
        containerColor = if (tonal) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp), content = content)
    }
}
@Composable internal fun GridTile(icon: ImageVector, title: String, summary: String, onClick: () -> Unit, tag: String,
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
@Composable internal fun PageTitle(title: String, subtitle: String) {
    Column {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable internal fun StatusPill(text: String, active: Boolean) {
    Surface(color = if (active) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(50)) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium,
            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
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
@Composable internal fun SectionLabel(text: String) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
@Composable internal fun ExpandableSection(title: String, tag: String, content: @Composable ColumnScope.() -> Unit) {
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
@Composable internal fun ProviderRow(p: GuardedApp, onOpen: (String) -> Unit) {
    ActionRow(p.name, p.packageName, { onOpen(p.packageName) }, "provider_${p.packageName}", trailing = {
        StatusPill(if (p.installed) statusText(p.autostart) else stringResource(R.string.ui_not_installed),
            p.installed && p.autostart == AutostartStatusReader.Status.ENABLED)
    })
}
@Composable internal fun MultiChoiceDialog(title: String, choices: List<Pair<String, String>>, initial: Set<String>,
    allowEmpty: Boolean, showSearch: Boolean, extra: (@Composable () -> Unit)? = null, onDismiss: () -> Unit, onSave: (Set<String>) -> Unit) {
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
        LazyColumn(Modifier.heightIn(max = maxList)) {
            items(filtered, key = { it.value.first }) { (index, choice) ->
                val (pkg, label) = choice
                val on = pkg in selectedPackages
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
