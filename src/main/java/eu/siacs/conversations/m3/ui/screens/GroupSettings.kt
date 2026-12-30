package eu.siacs.conversations.m3.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.GroupSettings
import eu.siacs.conversations.m3.model.NotifyLevel
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors

/** Callbacks of the group settings page. */
data class GroupSettingsCallbacks(
    val onBack: () -> Unit = {},
    val onSaveInfo: (name: String?, subject: String?) -> Unit = { _, _ -> },
    val onOptions: (List<Boolean>) -> Unit = {},
    val onNotify: (NotifyLevel) -> Unit = {},
    val onDestroy: () -> Unit = {},
)

/** Room settings (ConferenceDetailsActivity in M3): name, topic, notifications, room options, destroy. */
@Composable
fun GroupSettingsRoute(uuid: String, controller: XmppController, onBack: () -> Unit, onDestroyed: () -> Unit) {
    val service by rememberService()
    val revision by rememberRevision()
    val settings = remember(service, revision) { controller.groupSettings(uuid) } ?: return
    GroupSettingsScreen(
        settings = settings,
        callbacks =
            GroupSettingsCallbacks(
                onBack = onBack,
                onSaveInfo = { name, subject -> controller.setGroupInfo(uuid, name, subject) },
                onOptions = { controller.setGroupOptions(uuid, it) },
                onNotify = { controller.setNotifyLevel(uuid, it) },
                onDestroy = { controller.destroyGroup(uuid, onDestroyed) },
            ),
    )
}

@Composable
fun GroupSettingsScreen(settings: GroupSettings, callbacks: GroupSettingsCallbacks) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var editing by remember { mutableStateOf(false) }
    var confirmDestroy by remember { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_group_settings)) },
                subtitle = { Text(settings.name.ifEmpty { stringResource(if (settings.privateGroup) R.string.m3_group else R.string.m3_channel) }, maxLines = 1) },
                navigationIcon = { BackButton(callbacks.onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "about-label") { SectionLabel(stringResource(R.string.m3_group_about)) }
            item(key = "name") {
                InfoRow(stringResource(R.string.group_chat_name), settings.name, 0, 2, settings.canEditName || settings.canEditSubject) { editing = true }
            }
            item(key = "subject") {
                InfoRow(stringResource(R.string.topic), settings.subject, 1, 2, settings.canEditName || settings.canEditSubject) { editing = true }
            }
            item(key = "notify-label") { SectionLabel(stringResource(R.string.pref_notification_settings)) }
            item(key = "notify") { NotifyButtons(settings.notify, callbacks.onNotify) }
            if (settings.options.isNotEmpty()) {
                item(key = "options-label") {
                    SectionLabel(stringResource(if (settings.privateGroup) R.string.conference_options else R.string.channel_options))
                }
                itemsIndexed(settings.options, key = { i, _ -> "option-$i" }) { index, option ->
                    val toggle = { checked: Boolean ->
                        callbacks.onOptions(settings.options.mapIndexed { i, o -> if (i == index) checked else o.enabled })
                    }
                    SegmentedListItem(
                        onClick = { toggle(!option.enabled) },
                        enabled = settings.owner,
                        shapes = ListItemDefaults.segmentedShapes(index, settings.options.size),
                        colors = segmentedContainerColors(),
                        trailingContent = { Switch(checked = option.enabled, onCheckedChange = toggle, enabled = settings.owner) },
                    ) { Text(option.label) }
                }
                if (!settings.owner) {
                    item(key = "options-owner") {
                        Text(
                            stringResource(R.string.m3_group_owner_only),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            if (settings.owner) {
                item(key = "danger-label") { SectionLabel(stringResource(R.string.m3_group_danger)) }
                item(key = "destroy") {
                    SegmentedListItem(
                        onClick = { confirmDestroy = true },
                        shapes = ListItemDefaults.segmentedShapes(0, 1),
                        colors = ListItemDefaults.segmentedColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            leadingContentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                        leadingContent = { Icon(Icons.Rounded.DeleteForever, null) },
                    ) { Text(stringResource(if (settings.privateGroup) R.string.destroy_room else R.string.destroy_channel)) }
                }
            }
        }
    }
    if (editing) {
        EditInfoDialog(settings, onDismiss = { editing = false }) { name, subject ->
            editing = false
            callbacks.onSaveInfo(name, subject)
        }
    }
    if (confirmDestroy) {
        AlertDialog(
            onDismissRequest = { confirmDestroy = false },
            icon = { Icon(Icons.Rounded.DeleteForever, null) },
            title = { Text(stringResource(if (settings.privateGroup) R.string.destroy_room else R.string.destroy_channel)) },
            text = { Text(stringResource(if (settings.privateGroup) R.string.destroy_room_dialog else R.string.destroy_channel_dialog)) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDestroy = false
                        callbacks.onDestroy()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                ) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDestroy = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

@Composable
private fun InfoRow(title: String, value: String, index: Int, count: Int, editable: Boolean, onEdit: () -> Unit) {
    val trailing: (@Composable () -> Unit)? = if (editable) ({ Icon(Icons.Rounded.Edit, stringResource(R.string.edit_name_and_topic)) }) else null
    SegmentedListItem(
        onClick = { if (editable) onEdit() },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        overlineContent = { Text(title) },
        trailingContent = trailing,
    ) { Text(value.ifEmpty { stringResource(R.string.m3_not_set) }) }
}

@Composable
private fun NotifyButtons(level: NotifyLevel, onSelect: (NotifyLevel) -> Unit) {
    val options =
        listOf(
            Triple(NotifyLevel.ALL, R.string.m3_notify_all, Icons.Rounded.Notifications),
            Triple(NotifyLevel.MENTIONS, R.string.m3_notify_mentions, Icons.Rounded.AlternateEmail),
            Triple(NotifyLevel.NEVER, R.string.m3_notify_never, Icons.Rounded.NotificationsOff),
        )
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            options.forEachIndexed { index, (value, label, icon) ->
                ToggleButton(
                    checked = level == value,
                    onCheckedChange = { onSelect(value) },
                    shapes =
                        when (index) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                    icon = { Icon(icon, null) },
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(label), maxLines = 1) }
            }
        }
        Text(
            stringResource(
                when (level) {
                    NotifyLevel.ALL -> R.string.notify_on_all_messages
                    NotifyLevel.MENTIONS -> R.string.notify_only_when_highlighted
                    NotifyLevel.NEVER -> R.string.notify_never
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun EditInfoDialog(settings: GroupSettings, onDismiss: () -> Unit, onSave: (String?, String?) -> Unit) {
    var name by remember { mutableStateOf(settings.name) }
    var subject by remember { mutableStateOf(settings.subject) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, null) },
        title = { Text(stringResource(R.string.edit_name_and_topic)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (settings.canEditName) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.group_chat_name)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = subject,
                    onValueChange = { subject = it },
                    label = { Text(stringResource(R.string.topic)) },
                    enabled = settings.canEditSubject,
                    minLines = 2,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(name.trim().takeIf { settings.canEditName }, subject.trim().takeIf { settings.canEditSubject })
            }) { Text(stringResource(R.string.m3_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}
