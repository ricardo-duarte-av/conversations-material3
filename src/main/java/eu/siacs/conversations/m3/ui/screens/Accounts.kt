package eu.siacs.conversations.m3.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.Mappers
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.AccountItem
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.ui.SharedKeys
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.containerTransform
import eu.siacs.conversations.m3.ui.sharedItem

@Composable
private fun rememberAccounts(): List<AccountItem> {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val accounts by
        produceState(emptyList<AccountItem>(), service, revision) {
            val s = service ?: return@produceState
            value = runCatching { s.accounts.map { Mappers.accountItem(context, it) } }.getOrDefault(value)
        }
    return accounts
}

@Composable
fun AccountsRoute(controller: XmppController, onBack: () -> Unit, navigate: (Route) -> Unit) {
    AccountsScreen(
        accounts = rememberAccounts(),
        onBack = onBack,
        onOpen = { navigate(Route.AccountDetail(it)) },
        onAdd = { navigate(Route.Login(register = false)) },
        onToggle = { uuid, enabled -> controller.setAccountEnabled(uuid, enabled) },
    )
}

@Composable
fun AccountsScreen(
    accounts: List<AccountItem>,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onToggle: (String, Boolean) -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_accounts)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Rounded.Add, null) },
                text = { Text(stringResource(R.string.m3_add_account)) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(accounts, key = { _, a -> a.uuid }) { index, account ->
                SegmentedListItem(
                    onClick = { onOpen(account.uuid) },
                    shapes = ListItemDefaults.segmentedShapes(index, accounts.size),
                    colors = segmentedContainerColors(),
                    modifier = Modifier.containerTransform(SharedKeys.accountCard(account.uuid), MaterialTheme.shapes.extraLarge),
                    leadingContent = {
                        Avatar(
                            account.avatar,
                            account.displayName,
                            account.avatarColor,
                            size = 52.dp,
                            modifier = Modifier.sharedItem("account-avatar-" + account.uuid),
                        )
                    },
                    supportingContent = {
                        Text(
                            account.statusLabel,
                            color = if (account.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    trailingContent = {
                        Switch(checked = account.enabled, onCheckedChange = { onToggle(account.uuid, it) })
                    },
                ) {
                    Text(account.jid, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun AccountDetailRoute(uuid: String, controller: XmppController, onBack: () -> Unit) {
    val account = rememberAccounts().firstOrNull { it.uuid == uuid } ?: return
    var confirmDelete by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier =
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                .containerTransform(SharedKeys.accountCard(uuid), MaterialTheme.shapes.extraLarge),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(account.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(account.jid, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hero") {
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.size(164.dp).background(
                                if (account.error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialShapes.Cookie12Sided.toShape(),
                            ),
                        )
                        Avatar(
                            account.avatar,
                            account.displayName,
                            account.avatarColor,
                            size = 128.dp,
                            modifier = Modifier.sharedItem("account-avatar-" + account.uuid),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        account.statusLabel,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = if (account.error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    )
                }
            }
            item(key = "label") { SectionLabel(stringResource(R.string.m3_account)) }
            item(key = "enabled") {
                SegmentedListItem(
                    checked = account.enabled,
                    onCheckedChange = { controller.setAccountEnabled(uuid, it) },
                    shapes = ListItemDefaults.segmentedShapes(0, 3),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(Icons.Rounded.PowerSettingsNew, null) },
                    trailingContent = { Switch(checked = account.enabled, onCheckedChange = null) },
                ) { Text(stringResource(R.string.m3_enabled)) }
            }
            item(key = "reconnect") {
                SegmentedListItem(
                    onClick = {
                        controller.setAccountEnabled(uuid, false)
                        controller.setAccountEnabled(uuid, true)
                    },
                    shapes = ListItemDefaults.segmentedShapes(1, 3),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(Icons.Rounded.Refresh, null) },
                ) { Text(stringResource(R.string.m3_reconnect)) }
            }
            item(key = "edit") {
                SegmentedListItem(
                    onClick = { controller.editAccountAdvanced(uuid) },
                    shapes = ListItemDefaults.segmentedShapes(2, 3),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(Icons.Rounded.Edit, null) },
                    supportingContent = { Text(stringResource(R.string.m3_advanced_settings_summary)) },
                ) { Text(stringResource(R.string.m3_edit_account)) }
            }
            item(key = "danger") {
                Spacer(Modifier.height(16.dp))
                SegmentedListItem(
                    onClick = { confirmDelete = true },
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    leadingContent = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer) },
                ) { Text(stringResource(R.string.m3_delete_account), color = MaterialTheme.colorScheme.onErrorContainer) }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            icon = { Icon(Icons.Rounded.Delete, null) },
            title = { Text(stringResource(R.string.m3_delete_account)) },
            text = { Text(stringResource(R.string.m3_delete_account_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    controller.deleteAccount(uuid)
                    onBack()
                }) { Text(stringResource(R.string.m3_delete_account)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

