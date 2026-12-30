package eu.siacs.conversations.m3.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.ArchivingDefault
import eu.siacs.conversations.m3.model.ServerFeature
import eu.siacs.conversations.m3.model.ServerInfo
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors

/** Callbacks of the account server page. */
data class AccountServerCallbacks(
    val onBack: () -> Unit = {},
    val onChangePassword: (current: String, new: String, onResult: (Int?) -> Unit) -> Unit = { _, _, _ -> },
    val onFetchArchiving: ((ArchivingDefault?) -> Unit) -> Unit = {},
    val onSetArchiving: (ArchivingDefault) -> Unit = {},
    val onWipeDevices: () -> Unit = {},
    val onOpenBlocklist: () -> Unit = {},
)

/** Server-side account tools and the server capability table (EditAccountActivity in M3). */
@Composable
fun AccountServerRoute(accountUuid: String, controller: XmppController, onBack: () -> Unit, openBlocklist: () -> Unit) {
    val service by rememberService()
    val revision by rememberRevision()
    val info = remember(service, revision) { controller.serverInfo(accountUuid) } ?: return
    AccountServerScreen(
        info = info,
        callbacks =
            AccountServerCallbacks(
                onBack = onBack,
                onChangePassword = { current, new, onResult -> controller.changePassword(accountUuid, current, new, onResult) },
                onFetchArchiving = { onResult -> controller.archiving(accountUuid, onResult) },
                onSetArchiving = { controller.setArchiving(accountUuid, it) },
                onWipeDevices = { controller.wipeOtherDevices(accountUuid) },
                onOpenBlocklist = openBlocklist,
            ),
    )
}

@Composable
fun AccountServerScreen(info: ServerInfo, callbacks: AccountServerCallbacks) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var changingPassword by remember { mutableStateOf(false) }
    var archiving by remember { mutableStateOf<ArchivingDefault?>(null) }
    var fetchingArchiving by remember { mutableStateOf(false) }
    var confirmWipe by remember { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_account_server)) },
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
            if (!info.connected) {
                item(key = "offline") { Offline() }
                return@LazyColumn
            }
            val tools =
                buildList<Triple<ImageVector, Int, () -> Unit>> {
                    add(Triple(Icons.Rounded.Password, R.string.change_password_on_server, { changingPassword = true }))
                    add(
                        Triple(Icons.Rounded.Archive, R.string.server_side_mam_prefs, {
                            fetchingArchiving = true
                            callbacks.onFetchArchiving { current ->
                                fetchingArchiving = false
                                archiving = current
                            }
                        }),
                    )
                    add(Triple(Icons.Rounded.Block, R.string.show_block_list, callbacks.onOpenBlocklist))
                    if (info.canWipeDevices) add(Triple(Icons.Rounded.DevicesOther, R.string.clear_other_devices, { confirmWipe = true }))
                }
            item(key = "tools-label") { SectionLabel(stringResource(R.string.m3_account)) }
            itemsIndexed(tools, key = { _, t -> "tool-${t.second}" }) { index, (icon, label, onClick) ->
                val busy: (@Composable () -> Unit)? =
                    if (label == R.string.server_side_mam_prefs && fetchingArchiving) ({ LoadingIndicator(Modifier.size(24.dp)) }) else null
                SegmentedListItem(
                    onClick = onClick,
                    shapes = ListItemDefaults.segmentedShapes(index, tools.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(icon, null) },
                    trailingContent = busy,
                ) { Text(stringResource(label)) }
            }
            val facts =
                listOfNotNull(
                    info.sessionEstablished?.let { R.string.server_info_session_established to it },
                    info.loginMechanism?.takeIf { it.isNotEmpty() }?.let { R.string.server_info_login_mechanism to it },
                    info.stanzas?.let { R.string.server_info_stanzas_rx_tx to it },
                )
            item(key = "session-label") { SectionLabel(stringResource(R.string.m3_server_session)) }
            itemsIndexed(facts, key = { _, f -> "fact-${f.first}" }) { index, (label, value) ->
                SegmentedListItem(
                    onClick = {},
                    shapes = ListItemDefaults.segmentedShapes(index, facts.size),
                    colors = segmentedContainerColors(),
                    overlineContent = { Text(stringResource(label)) },
                ) { Text(value) }
            }
            item(key = "features-label") { SectionLabel(stringResource(R.string.m3_server_features)) }
            itemsIndexed(info.features, key = { _, f -> "feature-${f.label}" }) { index, feature ->
                FeatureRow(feature, index, info.features.size)
            }
        }
    }
    if (changingPassword) {
        ChangePasswordDialog(info.magicCreate, callbacks.onChangePassword) { changingPassword = false }
    }
    archiving?.let { current ->
        ArchivingDialog(current, onDismiss = { archiving = null }) {
            archiving = null
            callbacks.onSetArchiving(it)
        }
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            icon = { Icon(Icons.Rounded.DevicesOther, null) },
            title = { Text(stringResource(R.string.clear_other_devices)) },
            text = { Text(stringResource(R.string.clear_other_devices_desc)) },
            confirmButton = {
                Button(onClick = {
                    confirmWipe = false
                    callbacks.onWipeDevices()
                }) { Text(stringResource(R.string.accept)) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

@Composable
private fun Offline() {
    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.CloudOff, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
        Text(
            stringResource(R.string.m3_server_offline),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 20.dp, start = 24.dp, end = 24.dp),
        )
    }
}

@Composable
private fun FeatureRow(feature: ServerFeature, index: Int, count: Int) {
    val tint = if (feature.available) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val status =
        feature.value ?: stringResource(if (feature.available) R.string.server_info_available else R.string.server_info_unavailable)
    SegmentedListItem(
        onClick = {},
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = {
            Box(
                Modifier.size(32.dp).background(
                    if (feature.available) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialShapes.Cookie6Sided.toShape(),
                ),
                contentAlignment = Alignment.Center,
            ) { Icon(if (feature.available) Icons.Rounded.Check else Icons.Rounded.Close, null, Modifier.size(18.dp), tint = tint) }
        },
        trailingContent = { Text(status, style = MaterialTheme.typography.labelLarge, color = tint) },
    ) { Text(stringResource(feature.label)) }
}

@Composable
private fun ChangePasswordDialog(magicCreate: Boolean, onChange: (String, String, (Int?) -> Unit) -> Unit, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val errorText: (@Composable () -> Unit)? = error?.let { res -> { Text(stringResource(res)) } }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.Password, null) },
        title = { Text(stringResource(R.string.change_password_on_server)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!magicCreate) {
                    OutlinedTextField(
                        value = current,
                        onValueChange = { current = it },
                        label = { Text(stringResource(R.string.current_password)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = new,
                    onValueChange = { new = it },
                    label = { Text(stringResource(R.string.new_password)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = errorText,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    error = null
                    onChange(current, new) { result ->
                        busy = false
                        if (result == null) onDismiss() else error = result
                    }
                },
                enabled = !busy && new.isNotEmpty(),
            ) {
                if (busy) LoadingIndicator(Modifier.size(20.dp)) else Text(stringResource(R.string.m3_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

@Composable
private fun ArchivingDialog(current: ArchivingDefault, onDismiss: () -> Unit, onSave: (ArchivingDefault) -> Unit) {
    var choice by remember { mutableStateOf(current) }
    val options =
        listOf(
            ArchivingDefault.NEVER to R.string.never,
            ArchivingDefault.ROSTER to R.string.contacts,
            ArchivingDefault.ALWAYS to R.string.always,
        )
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Archive, null) },
        title = { Text(stringResource(R.string.server_side_mam_prefs)) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth()
                            .height(56.dp)
                            .selectable(selected = choice == value, onClick = { choice = value }, role = Role.RadioButton),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == value, onClick = null)
                        Text(stringResource(label), Modifier.padding(start = 16.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onSave(choice) }) { Text(stringResource(R.string.m3_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

/** Addresses this account blocks, with unblock and a FAB to block a new one (BlocklistActivity in M3). */
@Composable
fun BlocklistRoute(accountUuid: String, controller: XmppController, onBack: () -> Unit) {
    val service by rememberService()
    val revision by rememberRevision()
    val blocked = remember(service, revision) { controller.blocklist(accountUuid) }
    BlocklistScreen(
        blocked = blocked,
        onBack = onBack,
        onBlock = { controller.blockAddress(accountUuid, it) },
        onUnblock = { controller.unblockAddress(accountUuid, it) },
    )
}

@Composable
fun BlocklistScreen(blocked: List<String>, onBack: () -> Unit, onBlock: (String) -> Unit, onUnblock: (String) -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var adding by remember { mutableStateOf(false) }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_blocklist)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, stringResource(R.string.block)) }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (blocked.isEmpty()) {
                item(key = "empty") {
                    Column(Modifier.fillMaxWidth().padding(vertical = 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Rounded.Block, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                        Text(
                            stringResource(R.string.m3_blocklist_empty),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 20.dp),
                        )
                    }
                }
            }
            itemsIndexed(blocked, key = { _, address -> address }) { index, address ->
                SegmentedListItem(
                    onClick = {},
                    shapes = ListItemDefaults.segmentedShapes(index, blocked.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(Icons.Rounded.Block, null) },
                    trailingContent = { FilledTonalButton(onClick = { onUnblock(address) }) { Text(stringResource(R.string.unblock)) } },
                ) { Text(address, maxLines = 1) }
            }
        }
    }
    if (adding) {
        var address by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { adding = false },
            icon = { Icon(Icons.Rounded.Block, null) },
            title = { Text(stringResource(R.string.block)) },
            text = {
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(R.string.m3_blocklist_address)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    adding = false
                    onBlock(address)
                }, enabled = address.isNotBlank()) { Text(stringResource(R.string.block)) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}
