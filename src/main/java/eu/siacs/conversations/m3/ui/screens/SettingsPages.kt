package eu.siacs.conversations.m3.ui.screens

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RingVolume
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import eu.siacs.conversations.AppSettings
import eu.siacs.conversations.R
import eu.siacs.conversations.crypto.OmemoSetting
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.services.CallIntegration
import eu.siacs.conversations.services.NotificationService
import eu.siacs.conversations.services.XmppConnectionService
import eu.siacs.conversations.ui.activity.result.PickRingtone
import eu.siacs.conversations.ui.fragment.settings.ConnectionSettingsFragment
import eu.siacs.conversations.ui.util.SettingsUtils
import eu.siacs.conversations.utils.Resolver
import eu.siacs.conversations.utils.TimeFrameUtils
import eu.siacs.conversations.worker.ExportBackupWorker
import java.util.concurrent.TimeUnit

/*
 * Material 3 pages for every preference that used to live only in the legacy settings activity.
 * Side effects mirror the legacy preference fragments (reconnects, presence refreshes, workers).
 */

private const val KEY_ENTITY_TIME = AppSettings.ENTITY_TIME
private const val KEY_ACCEPT_INVITES = "accept_invites_from_strangers"
private const val KEY_NOTIFICATIONS_FROM_STRANGERS = "notifications_from_strangers"
private const val KEY_PICTURE_COMPRESSION = "picture_compression"
private const val KEY_RECURRING_BACKUP = "recurring_backup"
private const val WORK_ONE_OFF_BACKUP = "create_one_off_backup"

/** A switch whose row is disabled unless [enabledBy] (another boolean preference) is on. */
internal data class DependentSwitch(val pref: SwitchPref, val enabledBy: Pair<String, Int>? = null)

internal fun LazyListScope.dependentSwitches(
    prefs: SharedPreferences,
    items: List<DependentSwitch>,
    onChanged: (String) -> Unit = {},
) {
    itemsIndexed(items, key = { _, p -> p.pref.key }) { index, item ->
        val context = LocalContext.current
        val pref = item.pref
        val checked = rememberPref(prefs, pref.key) { it.getBoolean(pref.key, context.boolDefault(pref.default)) }
        val enabled =
            item.enabledBy?.let { (key, default) ->
                rememberPref(prefs, key) { it.getBoolean(key, context.boolDefault(default)) }
            } ?: true
        SegmentedListItem(
            onClick = {
                prefs.edit().putBoolean(pref.key, !checked).apply()
                onChanged(pref.key)
            },
            enabled = enabled,
            shapes = ListItemDefaults.segmentedShapes(index, items.size),
            colors = segmentedContainerColors(),
            supportingContent = { Text(stringResource(pref.summary)) },
            trailingContent = { Switch(checked = checked && enabled, onCheckedChange = null, enabled = enabled) },
        ) { Text(stringResource(pref.title)) }
    }
}

@Composable
internal fun ActionRow(
    title: String,
    summary: String?,
    icon: ImageVector,
    index: Int,
    count: Int,
    external: Boolean = false,
    onClick: () -> Unit,
) {
    val supporting: (@Composable () -> Unit)? = summary?.let { text -> { Text(text) } }
    val trailing: (@Composable () -> Unit)? = if (external) ({ Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) }) else null
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = { Icon(icon, null) },
        supportingContent = supporting,
        trailingContent = trailing,
    ) { Text(title) }
}

private fun gap(scope: LazyListScope, key: String) = scope.item(key = key) { Spacer(Modifier.height(12.dp)) }

private fun reconnectAccounts(service: XmppConnectionService?) {
    service ?: return
    service.accounts.filter { it.isEnabled }.forEach { service.reconnectAccountInBackground(it) }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

private fun toastRes(context: Context, res: Int) = toast(context, context.getString(res))

private fun toastDeleted(context: Context, count: Int) =
    toast(context, context.resources.getQuantityString(R.plurals.toast_delete_certificates, count, count))

private fun toastNoStorage(context: Context) =
    toast(context, context.getString(R.string.no_storage_permission, context.getString(R.string.app_name)))

private fun timeframe(context: Context, seconds: Int): String =
    if (seconds == 0) context.getString(R.string.never) else TimeFrameUtils.resolve(context, 1000L * seconds)

private fun timeframeChoices(context: Context, array: Int): List<Choice> =
    context.resources.getIntArray(array).map { Choice(it.toString(), timeframe(context, it)) }

private fun arrayChoices(context: Context, values: Int, labels: Int): List<Choice> =
    context.resources.getStringArray(values).zip(context.resources.getStringArray(labels)).map { Choice(it.first, it.second) }

// ---- notifications ----------------------------------------------------------------------------

internal fun LazyListScope.notifications(context: Context, prefs: SharedPreferences, service: XmppConnectionService?) {
    item(key = "n-messages-label") { SectionLabel(stringResource(R.string.m3_settings_messages)) }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        item(key = "n-channel") {
            ActionRow(
                stringResource(R.string.pref_message_notification_settings),
                stringResource(R.string.pref_more_notification_settings_summary),
                Icons.Rounded.MusicNote,
                0,
                1,
                external = true,
            ) {
                val intent =
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, "messages")
                try {
                    context.startActivity(intent)
                } catch (_: ActivityNotFoundException) {
                    toastRes(context, R.string.unsupported_operation)
                }
            }
        }
    } else {
        item(key = "n-tone") { NotificationToneRow(index = 0, count = 1) }
        gap(this, "n-legacy-gap")
        switchGroup(
            prefs,
            listOf(
                SwitchPref(
                    AppSettings.NOTIFICATION_HEADS_UP,
                    R.bool.headsup_notifications,
                    R.string.pref_headsup_notifications,
                    R.string.pref_headsup_notifications_summary,
                ),
                SwitchPref(AppSettings.NOTIFICATION_VIBRATE, R.bool.vibrate_on_notification, R.string.pref_vibrate, R.string.pref_vibrate_summary),
                SwitchPref(AppSettings.NOTIFICATION_LED, R.bool.led, R.string.pref_led, R.string.pref_led_summary),
            ),
        )
    }
    gap(this, "n-messages-gap")
    item(key = "n-grace") {
        ChoiceRow(
            prefs,
            AppSettings.GRACE_PERIOD_LENGTH,
            context.resources.getInteger(R.integer.grace_period).toString(),
            stringResource(R.string.pref_notification_grace_period),
            arrayChoices(context, R.array.grace_periods_values, R.array.grace_periods),
            0,
            1,
            summary = stringResource(R.string.pref_notification_grace_period_summary),
        )
    }
    gap(this, "n-grace-gap")
    switchGroup(
        prefs,
        listOf(
            SwitchPref(
                KEY_NOTIFICATIONS_FROM_STRANGERS,
                R.bool.notifications_from_strangers,
                R.string.pref_notifications_from_strangers,
                R.string.pref_notifications_from_strangers_summary,
            ),
        ),
    )

    item(key = "n-calls-label") { SectionLabel(stringResource(R.string.m3_settings_calls)) }
    val callIntegration = CallIntegration.selfManagedAvailable(context)
    val fullscreen =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    val callRows = 1 + (if (fullscreen) 1 else 0)
    item(key = "n-ringtone") { RingtoneRow(index = 0, count = callRows) }
    if (fullscreen) {
        item(key = "n-fullscreen") {
            ActionRow(
                stringResource(R.string.pref_fullscreen_notification),
                stringResource(R.string.pref_fullscreen_notification_summary),
                Icons.Rounded.Fullscreen,
                1,
                callRows,
                external = true,
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    val intent =
                        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        toastRes(context, R.string.unsupported_operation)
                    }
                }
            }
        }
    }
    if (callIntegration) {
        gap(this, "n-calls-gap")
        switchGroup(
            prefs,
            listOf(SwitchPref(AppSettings.CALL_INTEGRATION, R.bool.call_integration, R.string.pref_call_integration, R.string.pref_call_integration_summary)),
        )
    }
}

@Composable
private fun NotificationToneRow(index: Int, count: Int) {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(PickRingtone(RingtoneManager.TYPE_NOTIFICATION)) { result ->
            if (result != null) AppSettings(context).setNotificationTone(PickRingtone.noneToNull(result))
        }
    ActionRow(
        stringResource(R.string.pref_notification_sound),
        stringResource(R.string.pref_notification_sound_summary),
        Icons.Rounded.MusicNote,
        index,
        count,
    ) {
        try {
            launcher.launch(AppSettings(context).notificationTone)
        } catch (_: ActivityNotFoundException) {
            toastRes(context, R.string.no_application_found)
        }
    }
}

@Composable
private fun RingtoneRow(index: Int, count: Int) {
    val context = LocalContext.current
    val launcher =
        rememberLauncherForActivityResult(PickRingtone(RingtoneManager.TYPE_RINGTONE)) { result ->
            if (result != null) {
                val uri = PickRingtone.noneToNull(result)
                AppSettings(context).setRingtone(uri)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    NotificationService.recreateIncomingCallChannel(context, uri)
                }
            }
        }
    ActionRow(
        stringResource(R.string.pref_ringtone),
        stringResource(R.string.pref_call_ringtone_summary),
        Icons.Rounded.RingVolume,
        index,
        count,
    ) {
        val fromChannel: Uri? =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationService.getCurrentIncomingCallChannel(context)
                    .transform { channel -> PickRingtone.nullToNone(channel.sound) }
                    .orNull()
            } else {
                null
            }
        val current = fromChannel ?: AppSettings(context).ringtone
        try {
            launcher.launch(current)
        } catch (_: ActivityNotFoundException) {
            toastRes(context, R.string.no_application_found)
        }
    }
}

// ---- availability -----------------------------------------------------------------------------

internal fun LazyListScope.availability(prefs: SharedPreferences, service: XmppConnectionService?) {
    val manual = AppSettings.MANUALLY_CHANGE_PRESENCE to R.bool.manually_change_presence
    dependentSwitches(
        prefs,
        listOf(
            DependentSwitch(
                SwitchPref(
                    AppSettings.MANUALLY_CHANGE_PRESENCE,
                    R.bool.manually_change_presence,
                    R.string.pref_manually_change_presence,
                    R.string.pref_manually_change_presence_summary,
                ),
            ),
            DependentSwitch(
                SwitchPref(
                    AppSettings.AWAY_WHEN_SCREEN_IS_OFF,
                    R.bool.away_when_screen_off,
                    R.string.pref_away_when_screen_off,
                    R.string.pref_away_when_screen_off_summary,
                ),
                manual,
            ),
            DependentSwitch(
                SwitchPref(
                    AppSettings.DND_SYNC_SYSTEM,
                    R.bool.dnd_sync_system,
                    R.string.pref_sync_system_dnd,
                    R.string.pref_sync_system_dnd_summary,
                ),
                manual,
            ),
            DependentSwitch(
                SwitchPref(
                    AppSettings.DND_INCLUDE_SILENT_MODES,
                    R.bool.dnd_include_silent_modes,
                    R.string.pref_include_silent_modes,
                    R.string.pref_include_silent_modes_summary,
                ),
                AppSettings.DND_SYNC_SYSTEM to R.bool.dnd_sync_system,
            ),
        ),
    ) { key ->
        if (key == AppSettings.AWAY_WHEN_SCREEN_IS_OFF || key == AppSettings.MANUALLY_CHANGE_PRESENCE) {
            service?.toggleScreenEventReceiver()
        }
        service?.refreshAllPresences()
    }
}

// ---- privacy ----------------------------------------------------------------------------------

internal fun LazyListScope.privacy(prefs: SharedPreferences, service: XmppConnectionService?, activity: Activity?) {
    item(key = "p-presence-label") { SectionLabel(stringResource(R.string.pref_category_engagement_notifications)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(AppSettings.READ_RECEIPTS, R.bool.confirm_messages, R.string.pref_confirm_messages, R.string.pref_confirm_messages_summary),
            SwitchPref(AppSettings.SEND_CHAT_STATES, R.bool.chat_states, R.string.pref_chat_states, R.string.pref_chat_states_summary),
            SwitchPref(AppSettings.BROADCAST_LAST_ACTIVITY, R.bool.last_activity, R.string.pref_broadcast_last_activity, R.string.pref_broadcast_last_activity_summary),
            SwitchPref(KEY_ENTITY_TIME, R.bool.entity_time, R.string.pref_entity_time, R.string.pref_entity_time_summary),
        ),
    ) { key ->
        if (key == AppSettings.READ_RECEIPTS || key == AppSettings.BROADCAST_LAST_ACTIVITY) service?.refreshAllPresences()
    }
    item(key = "p-interaction-label") { SectionLabel(stringResource(R.string.pref_category_interaction)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(
                KEY_ACCEPT_INVITES,
                R.bool.accept_invites_from_strangers,
                R.string.pref_accept_invites_from_strangers,
                R.string.pref_accept_invites_from_strangers_summary,
            ),
            SwitchPref(AppSettings.USE_RELAYS, R.bool.use_relays, R.string.pref_use_relays, R.string.pref_use_relays_summary),
        ),
    )
    item(key = "p-app-label") { SectionLabel(stringResource(R.string.pref_category_application)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(AppSettings.ALLOW_SCREENSHOTS, R.bool.allow_screenshots, R.string.pref_allow_screenshots, R.string.pref_allow_screenshots_summary),
            SwitchPref(AppSettings.SEND_CRASH_REPORTS, R.bool.send_crash_reports, R.string.pref_send_crash_reports, R.string.pref_never_send_crash_summary),
        ),
    ) { key -> if (key == AppSettings.ALLOW_SCREENSHOTS && activity != null) SettingsUtils.applyScreenshotSetting(activity) }
}

// ---- security ---------------------------------------------------------------------------------

internal fun LazyListScope.security(context: Context, prefs: SharedPreferences, service: XmppConnectionService?) {
    item(key = "s-e2ee-label") { SectionLabel(stringResource(R.string.pref_category_e2ee)) }
    item(key = "s-omemo") {
        val current = rememberPref(prefs, AppSettings.OMEMO) { it.getString(AppSettings.OMEMO, context.getString(R.string.omemo_setting_default)) }
        ChoiceRow(
            prefs,
            AppSettings.OMEMO,
            context.getString(R.string.omemo_setting_default),
            stringResource(R.string.pref_omemo_setting),
            arrayChoices(context, R.array.omemo_setting_entry_values, R.array.omemo_setting_entries),
            0,
            1,
            summary =
                stringResource(
                    when (current) {
                        "always" -> R.string.pref_omemo_setting_summary_always
                        "default_off" -> R.string.pref_omemo_setting_summary_default_off
                        else -> R.string.pref_omemo_setting_summary_default_on
                    },
                ),
            onChanged = { OmemoSetting.load(context) },
        )
    }
    gap(this, "s-e2ee-gap")
    switchGroup(
        prefs,
        listOf(
            SwitchPref(
                AppSettings.BLIND_TRUST_BEFORE_VERIFICATION,
                R.bool.btbv,
                R.string.pref_blind_trust_before_verification,
                R.string.pref_blind_trust_before_verification_summary,
            ),
            SwitchPref(AppSettings.OMEMO2, R.bool.omemo2, R.string.m3_pref_omemo2, R.string.m3_pref_omemo2_summary),
        ),
        onChanged = { key ->
            if (key == AppSettings.OMEMO2) {
                // announce or withdraw our OMEMO 2 device on every connected account
                service?.accounts?.filter { it.isOnlineAndConnected }?.forEach { account ->
                    account.xmppConnection.getManager(eu.siacs.conversations.xmpp.manager.Omemo2Manager::class.java).publish()
                }
            }
        },
    )
    item(key = "s-server-label") { SectionLabel(stringResource(R.string.pref_category_server_connection)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(
                AppSettings.TRUST_SYSTEM_CA_STORE,
                R.bool.trust_system_ca_store,
                R.string.pref_title_trust_system_ca_store,
                R.string.pref_title_trust_system_ca_store_summary,
            ),
            SwitchPref(AppSettings.REQUIRE_TLS_V1_3, R.bool.require_tls_v1_3, R.string.strong_transport_security, R.string.require_tls_v1_3),
            SwitchPref(AppSettings.REQUIRE_CHANNEL_BINDING, R.bool.require_channel_binding, R.string.detect_mim, R.string.detect_mim_summary),
        ),
    ) { key ->
        if (key == AppSettings.TRUST_SYSTEM_CA_STORE) service?.updateMemorizingTrustManager()
        reconnectAccounts(service)
    }
    gap(this, "s-server-gap")
    item(key = "s-certs") { RemoveCertificatesRow(service) }
    item(key = "s-device-label") { SectionLabel(stringResource(R.string.pref_category_on_this_device)) }
    item(key = "s-deletion") {
        ChoiceRow(
            prefs,
            AppSettings.AUTOMATIC_MESSAGE_DELETION,
            context.resources.getInteger(R.integer.automatic_message_deletion).toString(),
            stringResource(R.string.pref_automatically_delete_messages),
            timeframeChoices(context, R.array.automatic_message_deletion_values),
            0,
            1,
            summary = stringResource(R.string.pref_automatically_delete_messages_description),
            onChanged = { service?.expireOldMessages(true) },
        )
    }
}

@Composable
private fun RemoveCertificatesRow(service: XmppConnectionService?) {
    val context = LocalContext.current
    var aliases by remember { mutableStateOf<List<String>?>(null) }
    ActionRow(
        stringResource(R.string.pref_remove_trusted_certificates_title),
        stringResource(R.string.pref_remove_trusted_certificates_summary),
        Icons.Rounded.VerifiedUser,
        0,
        1,
    ) {
        val list = service?.memorizingTrustManager?.certificates?.toList().orEmpty()
        if (list.isEmpty()) toastRes(context, R.string.toast_no_trusted_certs) else aliases = list
    }
    val shown = aliases ?: return
    val selected = remember(shown) { mutableStateListOf<String>() }
    AlertDialog(
        onDismissRequest = { aliases = null },
        title = { Text(stringResource(R.string.dialog_manage_certs_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                shown.forEachIndexed { index, alias ->
                    val checked = alias in selected
                    SegmentedListItem(
                        onClick = { if (checked) selected.remove(alias) else selected.add(alias) },
                        shapes = ListItemDefaults.segmentedShapes(index, shown.size),
                        colors = segmentedContainerColors(),
                        leadingContent = { Checkbox(checked = checked, onCheckedChange = null) },
                    ) { Text(alias) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = selected.isNotEmpty(),
                onClick = {
                    val mtm = service?.memorizingTrustManager
                    var removed = 0
                    selected.forEach { alias ->
                        try {
                            mtm?.deleteCertificate(alias)
                            removed++
                        } catch (e: java.security.KeyStoreException) {
                            toast(context, "Error: " + e.localizedMessage)
                        }
                    }
                    reconnectAccounts(service)
                    toastDeleted(context, removed)
                    aliases = null
                },
            ) { Text(stringResource(R.string.dialog_manage_certs_positivebutton)) }
        },
        dismissButton = { TextButton(onClick = { aliases = null }) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

// ---- connection -------------------------------------------------------------------------------

internal fun LazyListScope.connection(context: Context, prefs: SharedPreferences, service: XmppConnectionService?) {
    item(key = "c-stay") { StayConnectedRow(prefs, service) }
    item(key = "c-server-label") { SectionLabel(stringResource(R.string.pref_category_server_connection)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(
                AppSettings.SHOW_CONNECTION_OPTIONS,
                R.bool.show_connection_options,
                R.string.pref_show_connection_options,
                R.string.pref_show_connection_options_summary,
            ),
            SwitchPref(AppSettings.USE_TOR, R.bool.use_tor, R.string.pref_use_tor, R.string.pref_use_tor_summary),
        ),
    ) { key ->
        val settings = AppSettings(context)
        if (key == AppSettings.USE_TOR) {
            if (settings.isUseTor) toastRes(context, R.string.audio_video_disabled_tor)
            service?.reinitializeMuclumbusService()
        }
        reconnectAccounts(service)
        if (!settings.isUseTor && !settings.isExtendedConnectionOptions && service != null) {
            // same as the legacy page: without these options, custom hosts would be unreachable to edit
            service.accounts.forEach { account ->
                account.setHostname(null)
                account.port = Resolver.XMPP_PORT_STARTTLS
                service.databaseBackend.updateAccount(account)
            }
        }
    }
    if (!ConnectionSettingsFragment.hideChannelDiscovery()) {
        item(key = "c-groups-label") { SectionLabel(stringResource(R.string.group_chats_and_channels)) }
        item(key = "c-discovery") {
            ChoiceRow(
                prefs,
                AppSettings.CHANNEL_DISCOVERY_METHOD,
                context.getString(R.string.default_channel_discovery),
                stringResource(R.string.pref_channel_discovery),
                arrayChoices(context, R.array.channel_discover_values, R.array.channel_discovery_entries),
                0,
                1,
                summary = stringResource(R.string.pref_channel_discovery_summary),
            )
        }
    }
}

// ---- media ------------------------------------------------------------------------------------

internal fun LazyListScope.mediaExtras(context: Context, prefs: SharedPreferences) {
    gap(this, "m-extra-gap")
    item(key = "m-picture") {
        ChoiceRow(
            prefs,
            KEY_PICTURE_COMPRESSION,
            context.getString(R.string.picture_compression),
            stringResource(R.string.pref_picture_compression),
            arrayChoices(context, R.array.picture_compression_values, R.array.picture_compression_entries),
            0,
            1,
        )
    }
    gap(this, "m-storage-gap")
    switchGroup(
        prefs,
        listOf(SwitchPref(AppSettings.USE_SHARED_STORAGE, R.bool.use_shared_storage, R.string.pref_save_to_gallery, R.string.pref_save_to_gallery_summary)),
    )
}

// ---- backup -----------------------------------------------------------------------------------

internal fun LazyListScope.backup(context: Context, prefs: SharedPreferences, openRestore: () -> Unit) {
    item(key = "b-backup-label") { SectionLabel(stringResource(R.string.backup)) }
    item(key = "b-now") { BackupNowRow(index = 0, count = 2) }
    item(key = "b-recurring") {
        ChoiceRow(
            prefs,
            KEY_RECURRING_BACKUP,
            context.resources.getInteger(R.integer.automatic_message_deletion).toString(),
            stringResource(R.string.pref_backup_recurring),
            timeframeChoices(context, R.array.recurring_backup_values),
            1,
            2,
            onChanged = { value -> scheduleRecurringBackup(context, value.toLongOrNull()) },
        )
    }
    item(key = "b-storage-label") { SectionLabel(stringResource(R.string.pref_category_backup_storage)) }
    item(key = "b-location") { BackupLocationRow() }
    item(key = "b-restore-label") { SectionLabel(stringResource(R.string.restore)) }
    item(key = "b-restore") {
        ActionRow(
            stringResource(R.string.restore_backup),
            stringResource(R.string.pref_import_backup_summary),
            Icons.Rounded.Restore,
            0,
            1,
            onClick = openRestore,
        )
    }
}

@Composable
private fun BackupNowRow(index: Int, count: Int) {
    val context = LocalContext.current
    var started by remember { mutableStateOf(false) }
    val start = {
        val request =
            OneTimeWorkRequest.Builder(ExportBackupWorker::class.java)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_ONE_OFF_BACKUP, ExistingWorkPolicy.KEEP, request)
        started = true
    }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) start() else toastNoStorage(context)
        }
    ActionRow(
        stringResource(R.string.pref_create_backup),
        stringResource(R.string.pref_create_backup_one_off_summary),
        Icons.Rounded.Backup,
        index,
        count,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            start()
        }
    }
    if (started) {
        AlertDialog(
            onDismissRequest = { started = false },
            text = { Text(stringResource(R.string.backup_started_message)) },
            confirmButton = { TextButton(onClick = { started = false }) { Text(stringResource(R.string.ok)) } },
        )
    }
}

@Composable
private fun BackupLocationRow() {
    val context = LocalContext.current
    var path by remember { mutableStateOf(AppSettings(context).backupLocationAsPath) }
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                AppSettings(context).setBackupLocation(uri)
                path = AppSettings.asPath(uri)
            }
        }
    ActionRow(
        stringResource(R.string.pref_backup_location),
        stringResource(R.string.pref_create_backup_summary, path),
        Icons.Rounded.Folder,
        0,
        1,
    ) {
        try {
            picker.launch(null)
        } catch (_: ActivityNotFoundException) {
            toastRes(context, R.string.no_application_found)
        }
    }
}

private fun scheduleRecurringBackup(context: Context, seconds: Long?) {
    seconds ?: return
    val work = WorkManager.getInstance(context)
    if (seconds <= 0) {
        work.cancelUniqueWork(KEY_RECURRING_BACKUP)
        return
    }
    val constraints = Constraints.Builder().setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build()
    val request =
        PeriodicWorkRequest.Builder(ExportBackupWorker::class.java, seconds, TimeUnit.SECONDS)
            .setConstraints(constraints)
            .setInputData(androidx.work.Data.Builder().putBoolean("recurring_backup", true).build())
            .build()
    work.enqueueUniquePeriodicWork(KEY_RECURRING_BACKUP, ExistingPeriodicWorkPolicy.UPDATE, request)
}

/** "Stay connected" (the foreground service). Unset, it follows whether push is configured. */
@Composable
private fun StayConnectedRow(prefs: SharedPreferences, service: XmppConnectionService?) {
    val context = LocalContext.current
    val checked = rememberPref(prefs, AppSettings.KEEP_FOREGROUND_SERVICE) { AppSettings(context).isKeepForegroundService() }
    val push = remember(checked) { AppSettings(context).isPushConfigured() }
    SegmentedListItem(
        onClick = {
            prefs.edit().putBoolean(AppSettings.KEEP_FOREGROUND_SERVICE, !checked).apply()
            service?.toggleForegroundService()
        },
        shapes = ListItemDefaults.segmentedShapes(0, 1),
        colors = segmentedContainerColors(),
        leadingContent = { Icon(if (checked) Icons.Rounded.Cloud else Icons.Rounded.CloudQueue, null) },
        supportingContent = {
            Text(
                stringResource(
                    when {
                        checked -> R.string.m3_stay_connected_on
                        push -> R.string.m3_stay_connected_off_push
                        else -> R.string.m3_stay_connected_off_no_push
                    },
                ),
                color = if (!checked && !push) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified,
            )
        },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
    ) { Text(stringResource(R.string.m3_stay_connected)) }
}
