package eu.siacs.conversations.m3.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.DeviceKey
import eu.siacs.conversations.m3.model.KeyTrust
import eu.siacs.conversations.m3.model.KeysState
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.ui.activity.result.ScanQrCode
import kotlinx.coroutines.launch

/** Callbacks of the keys and trust screen, so previews and screenshot tests can render it without a service. */
data class KeysCallbacks(
    val onTrust: (DeviceKey, Boolean) -> Unit = { _, _ -> },
    val onPurge: (DeviceKey) -> Unit = {},
    val onScan: () -> Unit = {},
    val onOxCheck: () -> Unit = {},
    val onOxAccept: () -> Unit = {},
    val onBackup: () -> Unit = {},
    val onRestore: () -> Unit = {},
)

@Composable
fun KeysRoute(accountUuid: String, address: String, controller: XmppController, onBack: () -> Unit) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val scope = rememberCoroutineScope()
    val state by produceState<KeysState?>(null, service, revision) { value = controller.keys(accountUuid, address) }
    var busy by remember { mutableStateOf(false) }
    var backupCode by remember { mutableStateOf<String?>(null) }
    var restoring by remember { mutableStateOf(false) }
    val toast = { res: Int -> Toast.makeText(context, res, Toast.LENGTH_SHORT).show() }
    val scanner =
        rememberLauncherForActivityResult(ScanQrCode()) { code ->
            if (code != null) {
                toast(if (controller.verifyScanned(accountUuid, address, code)) R.string.verified_fingerprints else R.string.invalid_barcode)
            }
        }
    val camera =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) scanner.launch(null) else toast(R.string.qr_code_scanner_needs_access_to_camera)
        }
    val work = { block: suspend () -> Unit ->
        scope.launch {
            busy = true
            try {
                block()
            } finally {
                busy = false
            }
        }
    }
    val callbacks =
        KeysCallbacks(
            onTrust = { key, trusted -> controller.setKeyTrust(accountUuid, key.fingerprint, trusted) },
            onPurge = { key -> controller.purgeKey(accountUuid, key.fingerprint) },
            onScan = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                    scanner.launch(null)
                } else {
                    camera.launch(Manifest.permission.CAMERA)
                }
            },
            onOxCheck = {
                work {
                    if (controller.oxCheck(accountUuid, address) == null) toast(R.string.m3_ox_key_unchanged)
                }
            },
            onOxAccept = {
                work {
                    toast(if (controller.oxAcceptNewKey(accountUuid, address) != null) R.string.m3_ox_key_accepted else R.string.m3_ox_key_unavailable)
                }
            },
            onBackup = {
                work {
                    val code = controller.oxCreateBackup(accountUuid)
                    if (code == null) toast(R.string.m3_ox_backup_failed) else backupCode = code
                }
            },
            onRestore = { restoring = true },
        )
    KeysScreen(state, busy, callbacks, onBack)
    backupCode?.let { code -> BackupCodeDialog(code) { backupCode = null } }
    if (restoring) {
        RestoreDialog(
            onDismiss = { restoring = false },
            onRestore = { code ->
                restoring = false
                work {
                    val result = controller.oxRestoreBackup(accountUuid, code)
                    toast(if (result.isSuccess) R.string.m3_ox_restored else R.string.m3_ox_restore_failed)
                }
            },
        )
    }
}

@Composable
fun KeysScreen(state: KeysState?, busy: Boolean, callbacks: KeysCallbacks, onBack: () -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var sheetFor by remember { mutableStateOf<DeviceKey?>(null) }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_keys_title)) },
                subtitle = { state?.let { Text(it.address, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = { BackButton(onBack) },
                actions = { if (busy) LoadingIndicator(Modifier.size(32.dp).padding(end = 8.dp)) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            if (state != null && (state.devices.isNotEmpty() || state.self)) {
                ExtendedFloatingActionButton(
                    onClick = callbacks.onScan,
                    icon = { Icon(Icons.Rounded.QrCodeScanner, null) },
                    text = { Text(stringResource(R.string.m3_keys_scan)) },
                )
            }
        },
    ) { padding ->
        val current = state ?: return@Scaffold
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (current.oxChanged != null) {
                item(key = "ox-changed") { OxChangedCard(current.oxChanged, callbacks.onOxAccept) }
            }
            if (current.devices.any { it.active && it.trust == KeyTrust.UNDECIDED }) {
                item(key = "undecided") { UndecidedCard() }
            }
            item(key = "omemo-label") {
                SectionLabel(stringResource(if (current.omemo2) R.string.m3_keys_omemo_both else R.string.m3_keys_omemo))
            }
            if (current.ownOmemo != null) {
                item(key = "own-omemo") {
                    FingerprintRow(
                        title = stringResource(R.string.m3_keys_this_device),
                        fingerprint = current.ownOmemo,
                        index = 0,
                        count = 1,
                        icon = { KeyBadge(Icons.Rounded.Smartphone, MaterialShapes.Cookie9Sided, MaterialTheme.colorScheme.primaryContainer) },
                    )
                }
                if (current.devices.isNotEmpty()) {
                    item(key = "own-devices-label") { SectionLabel(stringResource(R.string.m3_keys_other_devices)) }
                }
            }
            if (current.devices.isEmpty() && !current.self) {
                item(key = "no-omemo") {
                    Text(
                        stringResource(R.string.m3_keys_no_omemo),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
            itemsIndexed(current.devices, key = { _, d -> d.fingerprint }) { index, device ->
                DeviceRow(device, index, current.devices.size, onTrust = { callbacks.onTrust(device, it) }, onMore = { sheetFor = device })
            }
            item(key = "ox-label") { SectionLabel(stringResource(R.string.m3_keys_ox)) }
            oxSection(current, callbacks)
        }
    }
    sheetFor?.let { device ->
        DeviceSheet(device, onDismiss = { sheetFor = null }, onPurge = {
            callbacks.onPurge(device)
            sheetFor = null
        })
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.oxSection(state: KeysState, callbacks: KeysCallbacks) {
    val rows =
        buildList<@Composable (Int, Int) -> Unit> {
            if (state.ox != null) {
                add { i, n ->
                    FingerprintRow(
                        title = stringResource(if (state.self) R.string.m3_keys_ox_own else R.string.m3_keys_ox_pinned),
                        fingerprint = state.ox,
                        index = i,
                        count = n,
                        icon = { KeyBadge(Icons.Rounded.Key, MaterialShapes.Clover4Leaf, MaterialTheme.colorScheme.tertiaryContainer) },
                    )
                }
            }
            if (state.self) {
                add { i, n -> KeyAction(Icons.Rounded.Backup, R.string.m3_ox_backup, R.string.m3_ox_backup_summary, i, n, callbacks.onBackup) }
                add { i, n -> KeyAction(Icons.Rounded.Restore, R.string.m3_ox_restore, R.string.m3_ox_restore_summary, i, n, callbacks.onRestore) }
            } else {
                add { i, n -> KeyAction(Icons.Rounded.Refresh, R.string.m3_ox_check, R.string.m3_ox_check_summary, i, n, callbacks.onOxCheck) }
            }
        }
    if (state.ox == null && !state.self) {
        item(key = "no-ox") {
            Text(
                stringResource(R.string.m3_keys_no_ox),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        }
    }
    rows.forEachIndexed { index, row -> item(key = "ox-$index") { row(index, rows.size) } }
}

@Composable
private fun KeyBadge(icon: androidx.compose.ui.graphics.vector.ImageVector, shape: androidx.graphics.shapes.RoundedPolygon, container: Color) {
    Box(Modifier.size(40.dp).background(container, shape.toShape()), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.contentColorFor(container))
    }
}

@Composable
private fun copyAction(fingerprint: String): () -> Unit {
    val context = LocalContext.current
    return {
        context.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("fingerprint", fingerprint.replace(" ", "")))
    }
}

@Composable
private fun FingerprintRow(title: String, fingerprint: String, index: Int, count: Int, icon: @Composable () -> Unit) {
    val copy = copyAction(fingerprint)
    SegmentedListItem(
        onClick = copy,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = icon,
        overlineContent = { Text(title) },
        trailingContent = { IconButton(onClick = copy) { Icon(Icons.Rounded.ContentCopy, stringResource(R.string.m3_copy)) } },
    ) { Text(fingerprint, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun DeviceRow(device: DeviceKey, index: Int, count: Int, onTrust: (Boolean) -> Unit, onMore: () -> Unit) {
    val (label, container) =
        when {
            !device.active -> R.string.m3_keys_inactive to MaterialTheme.colorScheme.surfaceContainerHighest
            device.trust == KeyTrust.VERIFIED -> R.string.m3_keys_verified to MaterialTheme.colorScheme.primaryContainer
            device.trust == KeyTrust.TRUSTED -> R.string.m3_keys_trusted to MaterialTheme.colorScheme.secondaryContainer
            device.trust == KeyTrust.UNDECIDED -> R.string.m3_keys_undecided to MaterialTheme.colorScheme.tertiaryContainer
            else -> R.string.m3_keys_untrusted to MaterialTheme.colorScheme.errorContainer
        }
    val icon =
        when (device.trust) {
            KeyTrust.VERIFIED -> Icons.Rounded.Verified
            KeyTrust.TRUSTED -> Icons.Rounded.VerifiedUser
            KeyTrust.UNDECIDED -> Icons.Rounded.Key
            KeyTrust.UNTRUSTED -> Icons.Rounded.GppBad
        }
    SegmentedListItem(
        onClick = onMore,
        onLongClick = onMore,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = { KeyBadge(icon, if (device.active) MaterialShapes.Cookie7Sided else MaterialShapes.Circle, container) },
        supportingContent = { Text(stringResource(label)) },
        trailingContent = {
            if (device.trust != KeyTrust.VERIFIED) {
                Switch(
                    checked = device.trust == KeyTrust.TRUSTED,
                    onCheckedChange = onTrust,
                    enabled = device.active,
                )
            }
        },
    ) {
        Text(
            device.pretty,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            color = if (device.active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun KeyAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: Int,
    summary: Int,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = { Icon(icon, null) },
        supportingContent = { Text(stringResource(summary)) },
    ) { Text(stringResource(title)) }
}

@Composable
private fun OxChangedCard(fingerprint: String, onAccept: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Warning, null)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.m3_ox_changed_title), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(R.string.m3_ox_changed_text), style = MaterialTheme.typography.bodyMedium)
            Text(fingerprint, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onAccept, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.m3_ox_trust_new)) }
        }
    }
}

@Composable
private fun UndecidedCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Key, null)
            Spacer(Modifier.width(16.dp))
            Text(stringResource(R.string.m3_keys_undecided_text), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DeviceSheet(device: DeviceKey, onDismiss: () -> Unit, onPurge: () -> Unit) {
    val copy = copyAction(device.pretty)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            Text(
                device.pretty,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            )
            SegmentedListItem(
                onClick = {
                    copy()
                    onDismiss()
                },
                shapes = ListItemDefaults.segmentedShapes(0, 2),
                colors = segmentedContainerColors(),
                leadingContent = { Icon(Icons.Rounded.ContentCopy, null) },
            ) { Text(stringResource(R.string.m3_copy)) }
            SegmentedListItem(
                onClick = onPurge,
                shapes = ListItemDefaults.segmentedShapes(1, 2),
                colors = segmentedContainerColors(),
                leadingContent = { Icon(Icons.Rounded.GppBad, null, tint = MaterialTheme.colorScheme.error) },
                supportingContent = { Text(stringResource(R.string.distrust_omemo_key_text)) },
            ) { Text(stringResource(R.string.distrust_omemo_key), color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun BackupCodeDialog(code: String, onDismiss: () -> Unit) {
    val copy = copyAction(code)
    AlertDialog(
        onDismissRequest = {},
        icon = { Icon(Icons.Rounded.Backup, null) },
        title = { Text(stringResource(R.string.m3_ox_backup_code_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.m3_ox_backup_code_text))
                Box(
                    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.large).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(code, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(onClick = copy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.m3_copy))
                }
            }
        },
        confirmButton = { Button(onClick = onDismiss) { Text(stringResource(R.string.m3_ox_backup_saved)) } },
    )
}

@Composable
private fun RestoreDialog(onDismiss: () -> Unit, onRestore: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    val valid = code.count { it.isLetterOrDigit() } == 24
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Restore, null) },
        title = { Text(stringResource(R.string.m3_ox_restore)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.m3_ox_restore_text))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text(stringResource(R.string.m3_ox_backup_code)) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { Button(onClick = { onRestore(code) }, enabled = valid) { Text(stringResource(R.string.m3_ox_restore_action)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}
