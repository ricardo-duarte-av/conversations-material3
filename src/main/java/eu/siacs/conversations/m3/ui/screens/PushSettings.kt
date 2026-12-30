package eu.siacs.conversations.m3.ui.screens

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.AppSettings
import eu.siacs.conversations.Conversations
import eu.siacs.conversations.R
import eu.siacs.conversations.entities.Account
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.receiver.UnifiedPushDistributor
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.xmpp.manager.PushNotificationManager

/** XEP-0357 state of one account, as shown on the push page. */
@Immutable
data class PushStatus(
    val account: String,
    val online: Boolean,
    val serverSupport: Boolean,
    val registered: Boolean,
    val appServer: String?,
    val error: String?,
)

private fun pushStatusOf(account: Account): PushStatus {
    val connection = account.xmppConnection
    val online = account.status == Account.State.ONLINE && connection != null
    val manager = if (online) connection?.getManager(PushNotificationManager::class.java) else null
    val registration = manager?.currentRegistration
    return PushStatus(
        account = account.jid.asBareJid().toString(),
        online = online,
        serverSupport = manager?.hasFeature() == true,
        registered = registration != null,
        appServer = registration?.address()?.toString(),
        error = manager?.lastError,
    )
}

/** Push settings: FCM through a (self-hosted) p2 app server, UnifiedPush distribution, and per-account state. */
internal fun LazyListScope.push(prefs: SharedPreferences, service: XmppConnectionService?, revision: Long) {
    item(key = "fcm-label") { SectionLabel(stringResource(R.string.m3_push_fcm)) }
    item(key = "fcm-enabled") {
        val context = LocalContext.current
        val enabled = rememberPref(prefs, AppSettings.GOOGLE_PUSH) { it.getBoolean(AppSettings.GOOGLE_PUSH, context.boolDefault(R.bool.google_push)) }
        val available = remember { Conversations.getInstance(context).isPlayServicesAvailable }
        SegmentedListItem(
            onClick = {
                prefs.edit().putBoolean(AppSettings.GOOGLE_PUSH, !enabled).apply()
                if (enabled) service?.disableAllFcmTokens() else service?.refreshAllFcmTokens()
            },
            enabled = available,
            shapes = ListItemDefaults.segmentedShapes(0, 3),
            colors = segmentedContainerColors(),
            supportingContent = {
                Text(stringResource(if (available) R.string.pref_google_push_summary else R.string.m3_push_no_play_services))
            },
            trailingContent = { Switch(checked = enabled && available, onCheckedChange = null) },
        ) { Text(stringResource(R.string.pref_google_push)) }
    }
    item(key = "fcm-server") {
        val context = LocalContext.current
        TextPrefRow(
            prefs = prefs,
            key = AppSettings.PUSH_APP_SERVER,
            current = AppSettings(context).pushAppServer,
            title = stringResource(R.string.m3_push_app_server),
            summary = stringResource(R.string.m3_push_app_server_summary),
            icon = { Icon(Icons.Rounded.Dns, null) },
            index = 1,
            count = 3,
            keyboard = KeyboardType.Uri,
            onChanged = { service?.refreshAllFcmTokens() },
        )
    }
    item(key = "fcm-sender") {
        val context = LocalContext.current
        TextPrefRow(
            prefs = prefs,
            key = AppSettings.PUSH_SENDER_ID,
            current = AppSettings(context).pushSenderId,
            title = stringResource(R.string.m3_push_sender_id),
            summary = stringResource(R.string.m3_push_sender_id_summary),
            icon = { Icon(Icons.Rounded.Key, null) },
            index = 2,
            count = 3,
            keyboard = KeyboardType.Number,
            onChanged = { service?.refreshAllFcmTokens() },
        )
    }

    item(key = "accounts-label") { SectionLabel(stringResource(R.string.m3_push_status)) }
    val statuses = service?.accounts?.filter { it.isEnabled }?.map(::pushStatusOf).orEmpty()
    if (statuses.isEmpty()) {
        item(key = "accounts-empty") {
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(0, 1),
                colors = segmentedContainerColors(),
                leadingContent = { Icon(Icons.Rounded.CloudOff, null) },
            ) { Text(stringResource(R.string.m3_push_no_accounts)) }
        }
    }
    itemsIndexed(statuses, key = { _, s -> "push-$revision-" + s.account }) { index, status ->
        val (icon, tint, line) =
            when {
                !status.online -> Triple(Icons.Rounded.Schedule, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.m3_push_offline))
                !status.serverSupport -> Triple(Icons.Rounded.CloudOff, MaterialTheme.colorScheme.error, stringResource(R.string.m3_push_unsupported))
                status.registered ->
                    Triple(Icons.Rounded.CheckCircle, MaterialTheme.colorScheme.primary, stringResource(R.string.m3_push_registered, status.appServer.orEmpty()))
                status.error != null -> Triple(Icons.Rounded.ErrorOutline, MaterialTheme.colorScheme.error, status.error)
                else -> Triple(Icons.Rounded.Schedule, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.m3_push_not_registered))
            }
        SegmentedListItem(
            shapes = ListItemDefaults.segmentedShapes(index, statuses.size),
            colors = segmentedContainerColors(),
            leadingContent = { Icon(icon, null, tint = tint) },
            supportingContent = { Text(line) },
        ) { Text(status.account) }
    }
    item(key = "refresh") {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.End) {
            Button(onClick = { service?.refreshAllFcmTokens() }, enabled = service != null, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Rounded.Refresh, null, Modifier.size(ButtonDefaults.IconSize))
                Spacer(Modifier.size(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.m3_push_register_again))
            }
        }
    }

    item(key = "up-label") { SectionLabel(stringResource(R.string.m3_push_unifiedpush)) }
    item(key = "up-account") {
        val accounts = service?.accounts?.map { it.jid.asBareJid().toString() }.orEmpty()
        ChoiceRowPublic(
            prefs = prefs,
            key = UnifiedPushDistributor.PREFERENCE_ACCOUNT,
            default = "none",
            title = stringResource(R.string.pref_up_push_account_title),
            choices = listOf("none" to stringResource(R.string.no_account_deactivated)) + accounts.map { it to it },
            index = 0,
            count = 2,
            onChanged = { service?.renewUnifiedPushEndpoints() },
        )
    }
    item(key = "up-server") {
        val context = LocalContext.current
        val default = context.getString(R.string.default_push_server)
        TextPrefRow(
            prefs = prefs,
            key = UnifiedPushDistributor.PREFERENCE_PUSH_SERVER,
            current = prefs.getString(UnifiedPushDistributor.PREFERENCE_PUSH_SERVER, null)?.takeIf { it.isNotBlank() } ?: default,
            title = stringResource(R.string.pref_up_push_server_title),
            summary = stringResource(R.string.m3_push_up_server_summary),
            icon = { Icon(Icons.Rounded.Dns, null) },
            index = 1,
            count = 2,
            keyboard = KeyboardType.Uri,
            onChanged = { service?.renewUnifiedPushEndpoints() },
        )
    }
}

@Composable
private fun TextPrefRow(
    prefs: SharedPreferences,
    key: String,
    current: String,
    title: String,
    summary: String,
    icon: @Composable () -> Unit,
    index: Int,
    count: Int,
    keyboard: KeyboardType,
    onChanged: () -> Unit,
) {
    var editing by remember { mutableStateOf(false) }
    val stored = rememberPref(prefs, key) { it.getString(key, null) }
    val shown = stored?.takeIf { it.isNotBlank() } ?: current
    SegmentedListItem(
        onClick = { editing = true },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = icon,
        supportingContent = { Text(shown) },
    ) { Text(title) }
    if (editing) {
        var value by remember { mutableStateOf(shown) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text(title) },
            text = {
                Column {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
                        shape = MaterialTheme.shapes.large,
                        supportingText = { Text(summary) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    editing = false
                    prefs.edit().putString(key, value.trim()).apply()
                    onChanged()
                }) { Text(stringResource(R.string.m3_save)) }
            },
            dismissButton = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        editing = false
                        prefs.edit().remove(key).apply()
                        onChanged()
                    }) { Text(stringResource(R.string.m3_push_reset)) }
                    TextButton(onClick = { editing = false }) { Text(stringResource(R.string.m3_cancel)) }
                }
            },
        )
    }
}

@Composable
private fun ChoiceRowPublic(
    prefs: SharedPreferences,
    key: String,
    default: String,
    title: String,
    choices: List<Pair<String, String>>,
    index: Int,
    count: Int,
    onChanged: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val current = rememberPref(prefs, key) { it.getString(key, default) ?: default }
    SegmentedListItem(
        onClick = { open = true },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        supportingContent = { Text(choices.firstOrNull { it.first == current }?.second ?: current) },
    ) { Text(title) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column {
                    choices.forEachIndexed { i, (value, label) ->
                        SegmentedListItem(
                            onClick = {
                                prefs.edit().putString(key, value).apply()
                                open = false
                                onChanged()
                            },
                            shapes = ListItemDefaults.segmentedShapes(i, choices.size),
                            colors = segmentedContainerColors(),
                            leadingContent = { androidx.compose.material3.RadioButton(selected = value == current, onClick = null) },
                        ) { Text(label) }
                        Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}
