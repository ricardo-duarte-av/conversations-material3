package eu.siacs.conversations.m3.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.Mappers
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.ChatSummary
import eu.siacs.conversations.m3.model.ContactItem
import eu.siacs.conversations.m3.model.SharePayload
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Open chats and contacts a share can go to. */
data class ShareTargets(val chats: List<ChatSummary> = emptyList(), val contacts: List<ContactItem> = emptyList())

@Composable
fun ShareRoute(payload: SharePayload, controller: XmppController, onBack: () -> Unit, openChat: (String) -> Unit) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val targets by
        produceState(ShareTargets(), service, revision) {
            val s = service ?: return@produceState
            value =
                withContext(Dispatchers.Default) {
                    try {
                        ShareTargets(Mappers.chatList(context, s), Mappers.contacts(s).filter { !it.isGroup })
                    } catch (_: RuntimeException) {
                        value
                    }
                }
        }
    ShareScreen(
        payload = payload,
        targets = targets,
        onBack = onBack,
        onChat = { uuid ->
            controller.deliverShare(uuid, payload)
            openChat(uuid)
        },
        onContact = { contact ->
            controller.startChat(contact.accountUuid, contact.address)?.let { uuid ->
                controller.deliverShare(uuid, payload)
                openChat(uuid)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShareScreen(
    payload: SharePayload,
    targets: ShareTargets,
    onBack: () -> Unit,
    onChat: (String) -> Unit,
    onContact: (ContactItem) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val chats =
        remember(targets.chats, query) {
            if (query.isBlank()) targets.chats else targets.chats.filter { it.title.contains(query, true) }
        }
    val contacts =
        remember(targets.contacts, query) {
            if (query.isBlank()) {
                emptyList()
            } else {
                targets.contacts.filter { it.name.contains(query, true) || it.address.contains(query, true) }
            }
        }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.m3_share_with), style = MaterialTheme.typography.titleLargeEmphasized) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "payload") { SharePreview(payload, Modifier.padding(bottom = 12.dp)) }
            item(key = "search") {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.m3_search_chats)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, null) }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors =
                        TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                )
            }
            if (chats.isNotEmpty()) {
                item(key = "chats-label") { SectionLabel(stringResource(R.string.m3_chats)) }
            }
            itemsIndexed(chats, key = { _, c -> "chat/" + c.uuid }) { index, chat ->
                val label = chat.accountLabel
                val supporting: (@Composable () -> Unit)? =
                    if (label != null) {
                        { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    } else {
                        null
                    }
                SegmentedListItem(
                    onClick = { onChat(chat.uuid) },
                    shapes = ListItemDefaults.segmentedShapes(index, chats.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Avatar(chat.avatar, chat.title, chat.avatarColor, size = 44.dp, isGroup = chat.isGroup) },
                    supportingContent = supporting,
                    modifier = Modifier.animateItem(),
                ) {
                    Text(chat.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (contacts.isNotEmpty()) {
                item(key = "contacts-label") { SectionLabel(stringResource(R.string.m3_contacts), Modifier.padding(top = 8.dp)) }
            }
            itemsIndexed(contacts, key = { _, c -> "contact/" + c.accountUuid + "/" + c.address }) { index, contact ->
                SegmentedListItem(
                    onClick = { onContact(contact) },
                    shapes = ListItemDefaults.segmentedShapes(index, contacts.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Avatar(contact.avatar, contact.name, contact.avatarColor, size = 44.dp) },
                    supportingContent = { Text(contact.address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.animateItem(),
                ) {
                    Text(contact.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** What is being shared: the number of files, or the start of the text. */
@Composable
private fun SharePreview(payload: SharePayload, modifier: Modifier = Modifier) {
    val files = payload.uris.size
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary, MaterialShapes.Cookie6Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (files > 0) Icons.Rounded.AttachFile else Icons.AutoMirrored.Rounded.Notes,
                    null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            }
            Text(
                if (files > 0) pluralStringResource(R.plurals.m3_share_files, files, files) else payload.text.orEmpty(),
                style = if (files > 0) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

/** Asks before sending files another app shared into chat [title]. */
@Composable
internal fun ShareConfirmDialog(uris: List<Uri>, title: String, onSend: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val names =
        remember(uris) {
            uris.map { uri ->
                runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) cursor.getString(0) else null
                    }
                }.getOrNull() ?: uri.lastPathSegment.orEmpty()
            }
        }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.Send, null) },
        title = { Text(pluralStringResource(R.plurals.m3_share_send_title, uris.size, uris.size)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.m3_share_to, title), style = MaterialTheme.typography.bodyLarge)
                names.take(MAX_NAMES).forEach { name ->
                    Text(
                        name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (names.size > MAX_NAMES) {
                    Text(
                        pluralStringResource(R.plurals.m3_share_more, names.size - MAX_NAMES, names.size - MAX_NAMES),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = { Button(onClick = onSend) { Text(stringResource(R.string.m3_send)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

private const val MAX_NAMES = 4
