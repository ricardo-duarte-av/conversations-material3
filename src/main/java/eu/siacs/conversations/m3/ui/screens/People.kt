package eu.siacs.conversations.m3.ui.screens

import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.Person
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Immutable
import androidx.compose.material3.FilledIconButton
import kotlinx.coroutines.launch
import eu.siacs.conversations.m3.ui.components.AppBottomSheet
import eu.siacs.conversations.m3.model.HatTag
import eu.siacs.conversations.m3.model.HatForm
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Surface
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.InputChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.AssistChip
import androidx.compose.material.icons.rounded.Add
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.Mappers
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.model.AccountItem
import eu.siacs.conversations.m3.model.ContactItem
import eu.siacs.conversations.m3.model.ContactProfile
import eu.siacs.conversations.m3.model.Presence
import eu.siacs.conversations.m3.theme.AvatarTheme
import eu.siacs.conversations.m3.theme.LocalThemePrefs
import eu.siacs.conversations.m3.ui.SharedKeys
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.HeroAvatar
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.EmptyState
import eu.siacs.conversations.m3.ui.components.PresenceDot
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.containerTransform
import eu.siacs.conversations.m3.ui.sharedItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class AddDialog { CONTACT, GROUP }

@Composable
fun NewChatRoute(controller: XmppController, onBack: () -> Unit, openChat: (String) -> Unit) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val data by
        produceState(Pair(emptyList<ContactItem>(), emptyList<AccountItem>()), service, revision) {
            val s = service ?: return@produceState
            value =
                withContext(Dispatchers.Default) {
                    try {
                        Pair(Mappers.contacts(s), s.accounts.filter { it.isEnabled }.map { Mappers.accountItem(context, it) })
                    } catch (_: RuntimeException) {
                        value
                    }
                }
        }
    NewChatScreen(
        contacts = data.first,
        accounts = data.second,
        onBack = onBack,
        onContact = { contact -> controller.startChat(contact.accountUuid, contact.address)?.let(openChat) },
        onAddContact = { account, address -> controller.addContact(account, address)?.let(openChat) },
        onJoinGroup = { account, address -> controller.joinChannel(account, address)?.let(openChat) },
    )
}

@Composable
fun NewChatScreen(
    contacts: List<ContactItem>,
    accounts: List<AccountItem>,
    onBack: () -> Unit,
    onContact: (ContactItem) -> Unit,
    onAddContact: (String, String) -> Unit,
    onJoinGroup: (String, String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var dialog by rememberSaveable { mutableStateOf<AddDialog?>(null) }
    val filtered =
        remember(contacts, query) {
            if (query.isBlank()) {
                contacts
            } else {
                contacts.filter { it.name.contains(query, true) || it.address.contains(query, true) }
            }
        }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.m3_new_chat), style = MaterialTheme.typography.titleLargeEmphasized) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "search") {
                TextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(stringResource(R.string.m3_search_contacts)) },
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
            item(key = "add-contact") {
                ActionRow(Icons.Rounded.PersonAdd, stringResource(R.string.m3_add_contact), 0, 2) { dialog = AddDialog.CONTACT }
            }
            item(key = "join-group") {
                ActionRow(Icons.Rounded.GroupAdd, stringResource(R.string.m3_join_group), 1, 2) { dialog = AddDialog.GROUP }
            }
            item(key = "contacts-label") { SectionLabel(stringResource(R.string.m3_contacts), Modifier.padding(top = 8.dp)) }
            if (filtered.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(R.string.m3_no_contacts),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            itemsIndexed(filtered, key = { _, c -> c.accountUuid + "/" + c.address }) { index, contact ->
                SegmentedListItem(
                    onClick = { onContact(contact) },
                    shapes = ListItemDefaults.segmentedShapes(index, filtered.size),
                    colors = segmentedContainerColors(),
                    leadingContent = {
                        Box {
                            Avatar(contact.avatar, contact.name, contact.avatarColor, size = 44.dp)
                            PresenceDot(contact.presence, Modifier.align(Alignment.BottomEnd), size = 12.dp)
                        }
                    },
                    supportingContent = { Text(contact.subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.animateItem(),
                ) {
                    Text(contact.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    val current = dialog
    if (current != null) {
        AddressDialog(
            group = current == AddDialog.GROUP,
            accounts = accounts,
            onDismiss = { dialog = null },
            onConfirm = { account, address ->
                dialog = null
                if (current == AddDialog.GROUP) onJoinGroup(account, address) else onAddContact(account, address)
            },
        )
    }
}

@Composable
private fun ActionRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, index: Int, count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = {
            Box(
                Modifier.size(44.dp).background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie6Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        },
    ) { Text(label, style = MaterialTheme.typography.titleMedium) }
}

@Composable
internal fun AddressDialog(
    group: Boolean,
    accounts: List<AccountItem>,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var address by rememberSaveable { mutableStateOf("") }
    var account by remember { mutableStateOf(accounts.firstOrNull()) }
    var expanded by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(if (group) Icons.Rounded.GroupAdd else Icons.Rounded.PersonAdd, null) },
        title = { Text(stringResource(if (group) R.string.m3_join_group else R.string.m3_add_contact)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (accounts.size > 1) {
                    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                        OutlinedTextField(
                            value = account?.jid.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(stringResource(R.string.m3_account)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
                        )
                        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            accounts.forEach { item ->
                                DropdownMenuItem(
                                    text = { Text(item.jid) },
                                    onClick = {
                                        account = item
                                        expanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim() },
                    label = { Text(stringResource(if (group) R.string.m3_group_address else R.string.m3_contact_address)) },
                    placeholder = { Text(if (group) "room@conference.example.org" else "friend@example.org") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = address.contains('@') || (group && address.contains('.')),
                onClick = { account?.let { onConfirm(it.uuid, address) } },
            ) { Text(stringResource(if (group) R.string.m3_join else R.string.m3_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) } },
    )
}

// ---- profile -------------------------------------------------------------------------------------

@Composable
fun ProfileRoute(
    accountUuid: String,
    address: String,
    controller: XmppController,
    onBack: () -> Unit,
    openChat: (String) -> Unit,
    openKeys: () -> Unit = {},
) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val profile by
        produceState<ContactProfile?>(null, service, revision) {
            val contact = controller.contact(accountUuid, address) ?: return@produceState
            val s = service ?: return@produceState
            value = withContext(Dispatchers.Default) { runCatching { Mappers.contactProfile(context, s, contact) }.getOrNull() ?: value }
        }
    val card by produceState<List<CardLine>?>(null, accountUuid, address) {
        value = controller.fetchProfile(accountUuid, address)?.let(::cardLines).orEmpty()
    }
    val current = profile ?: return
    AvatarTheme(LocalThemePrefs.current.avatarColors, current.avatar, current.avatarColor) {
    ProfileScreen(
        profile = current,
        card = card,
        onBack = onBack,
        onMessage = {
            val uuid = current.conversationUuid ?: controller.startChat(accountUuid, address)
            if (uuid != null) {
                if (current.conversationUuid != null) onBack() else openChat(uuid)
            }
        },
        onCall = { video ->
            val uuid = current.conversationUuid ?: controller.startChat(accountUuid, address)
            if (uuid != null) controller.call(uuid, video)
        },
        onManageKeys = openKeys,
        onBlock = { controller.toggleBlock(accountUuid, address) },
        onRemove = {
            controller.deleteContact(accountUuid, address)
            onBack()
        },
        onAdd = { controller.addContact(accountUuid, address) },
    )
    }
}

@Composable
fun ProfileScreen(
    profile: ContactProfile,
    onBack: () -> Unit,
    onMessage: () -> Unit,
    onCall: (Boolean) -> Unit,
    onManageKeys: () -> Unit,
    onBlock: () -> Unit,
    onRemove: () -> Unit,
    onAdd: () -> Unit,
    card: List<CardLine>? = emptyList(),
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier =
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                .containerTransform(SharedKeys.profileAvatar(profile.address), MaterialTheme.shapes.extraLarge),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(profile.address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            item(key = "hero") { ProfileHero(profile) }
            item(key = "actions") {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    HeroAction(Icons.AutoMirrored.Rounded.Chat, stringResource(R.string.m3_message), onMessage)
                    if (!profile.isGroup) {
                        HeroAction(Icons.Rounded.Call, stringResource(R.string.m3_voice_call)) { onCall(false) }
                        HeroAction(Icons.Rounded.Videocam, stringResource(R.string.m3_video_call)) { onCall(true) }
                    }
                }
            }
            if (!profile.isGroup && card != emptyList<CardLine>()) {
                item(key = "card-label") { SectionLabel(stringResource(R.string.m3_contact_card)) }
                if (card == null) {
                    item(key = "card-loading") {
                        Box(Modifier.fillMaxWidth().height(72.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    }
                } else {
                    itemsIndexed(card, key = { _, line -> "card-" + line.label }) { index, line ->
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index, card.size),
                            colors = segmentedContainerColors(),
                            leadingContent = { Icon(line.icon, null) },
                            supportingContent = { Text(line.value) },
                        ) { Text(stringResource(line.label)) }
                    }
                }
            }
            if (!profile.isGroup) {
                item(key = "keys-label") { SectionLabel(stringResource(R.string.m3_omemo_keys)) }
                if (profile.fingerprints.isEmpty()) {
                    item(key = "no-keys") {
                        Text(
                            stringResource(R.string.m3_no_keys),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
                itemsIndexed(profile.fingerprints, key = { _, f -> f.value }) { index, fingerprint ->
                    SegmentedListItem(
                        onClick = onManageKeys,
                        shapes = ListItemDefaults.segmentedShapes(index, profile.fingerprints.size),
                        colors = segmentedContainerColors(),
                        leadingContent = {
                            Icon(
                                if (fingerprint.verified) Icons.Rounded.Verified else Icons.Rounded.Shield,
                                null,
                                tint = if (fingerprint.trusted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        },
                        supportingContent = {
                            Text(
                                stringResource(
                                    when {
                                        fingerprint.verified -> R.string.m3_verified
                                        fingerprint.trusted -> R.string.m3_trusted
                                        else -> R.string.m3_untrusted
                                    },
                                ),
                            )
                        },
                    ) {
                        Text(fingerprint.value, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                    }
                }
                item(key = "manage") {
                    TextButton(onClick = onManageKeys, modifier = Modifier.padding(start = 8.dp)) {
                        Icon(Icons.Rounded.Key, null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.m3_manage_keys))
                    }
                }
                item(key = "danger-label") { SectionLabel(stringResource(R.string.m3_contacts)) }
                val rows =
                    buildList<Triple<androidx.compose.ui.graphics.vector.ImageVector, Int, () -> Unit>> {
                        if (!profile.inRoster) add(Triple(Icons.Rounded.PersonAdd, R.string.m3_add_contact, onAdd))
                        add(Triple(Icons.Rounded.Block, if (profile.blocked) R.string.m3_unblock else R.string.m3_block, onBlock))
                        if (profile.inRoster) add(Triple(Icons.Rounded.PersonRemove, R.string.m3_remove_contact, onRemove))
                    }
                itemsIndexed(rows, key = { _, r -> "row-" + r.second }) { index, (icon, label, action) ->
                    SegmentedListItem(
                        onClick = action,
                        shapes = ListItemDefaults.segmentedShapes(index, rows.size),
                        colors = segmentedContainerColors(),
                        leadingContent = {
                            Icon(icon, null, tint = if (label == R.string.m3_add_contact) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                        },
                    ) { Text(stringResource(label)) }
                }
            }
        }
    }
}

@Composable
private fun ProfileHero(profile: ContactProfile) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            HeroAvatar(
                profile.avatar,
                profile.name,
                profile.avatarColor,
                seed = profile.address,
                modifier = Modifier.sharedItem(SharedKeys.chatAvatar(profile.conversationUuid ?: profile.address)),
            )
            PresenceDot(profile.presence, Modifier.align(Alignment.BottomEnd).padding(8.dp), size = 24.dp)
        }
        Spacer(Modifier.height(16.dp))
        val status =
            profile.statusMessage
                ?: when (profile.presence) {
                    Presence.ONLINE -> stringResource(R.string.m3_status_online)
                    Presence.AWAY -> stringResource(R.string.m3_status_away)
                    Presence.BUSY -> stringResource(R.string.m3_status_busy)
                    Presence.OFFLINE -> stringResource(R.string.m3_status_offline)
                    Presence.NONE -> null
                }
        if (profile.subject != null) {
            Text(
                profile.subject,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
        } else if (status != null) {
            Text(status, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HeroAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalIconButton(
            onClick = onClick,
            shapes = IconButtonDefaults.shapes(),
            modifier = Modifier.size(IconButtonDefaults.largeContainerSize()),
        ) { Icon(icon, label, Modifier.size(IconButtonDefaults.largeIconSize)) }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}

// ---- group info ----------------------------------------------------------------------------------

@Composable
fun GroupInfoRoute(uuid: String, controller: XmppController, onBack: () -> Unit, navigate: (Route) -> Unit = {}) {
    val context = LocalContext.current
    val service by rememberService()
    val revision by rememberRevision()
    val profile by
        produceState<ContactProfile?>(null, service, revision) {
            val conversation = controller.conversation(uuid) ?: return@produceState
            value = withContext(Dispatchers.Default) { runCatching { Mappers.groupProfile(context, conversation) }.getOrNull() ?: value }
        }
    val current = profile ?: return
    AvatarTheme(LocalThemePrefs.current.avatarColors, current.avatar, current.avatarColor) {
        GroupInfoScreen(uuid, current, controller, onBack, navigate)
    }
}

@Composable
private fun GroupInfoScreen(uuid: String, current: ContactProfile, controller: XmppController, onBack: () -> Unit, navigate: (Route) -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var hatTarget by remember { mutableStateOf<ContactItem?>(null) }
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(current.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { Text(current.address, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { navigate(Route.GroupSettings(uuid)) }, shapes = IconButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Settings, stringResource(R.string.m3_group_settings))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "hero") { ProfileHero(current.copy(conversationUuid = uuid)) }
            item(key = "actions") {
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    HeroAction(Icons.Rounded.PermMedia, stringResource(R.string.m3_media)) { navigate(Route.MediaBrowser(uuid)) }
                    HeroAction(Icons.Rounded.Search, stringResource(R.string.m3_search_messages)) { navigate(Route.Search(uuid)) }
                    HeroAction(Icons.Rounded.Settings, stringResource(R.string.m3_group_settings)) { navigate(Route.GroupSettings(uuid)) }
                }
            }
            item(key = "members-label") { SectionLabel(stringResource(R.string.m3_members) + " · " + current.members.size) }
            if (current.members.isEmpty()) {
                item(key = "no-members") {
                    EmptyState(Icons.Rounded.Group, stringResource(R.string.m3_members), "", Modifier.height(240.dp))
                }
            }
            itemsIndexed(current.members, key = { i, m -> "m$i-" + m.address }) { index, member ->
                SegmentedListItem(
                    onClick = {
                        val real = member.realJid
                        when {
                            real == null -> Unit
                            current.canManageHats -> hatTarget = member
                            else -> navigate(Route.Profile(member.accountUuid, real))
                        }
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, current.members.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Avatar(null, member.name, member.avatarColor, size = 40.dp) },
                    supportingContent = {
                        Column {
                            Text(member.subtitle)
                            if (member.hats.isNotEmpty()) HatChips(member.hats, Modifier.padding(top = 6.dp))
                        }
                    },
                ) { Text(member.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
    hatTarget?.let { member -> HatSheet(uuid, member, controller, onDismiss = { hatTarget = null }) }
}

/** XEP-0317 hats as small tonal labels, tinted by the hue the group assigned. */
@Composable
private fun HatChips(hats: List<HatTag>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        hats.forEach { hat -> HatLabel(hat) }
    }
}

@Composable
private fun HatLabel(hat: HatTag, trailing: (@Composable () -> Unit)? = null) {
    val dark = isSystemInDarkTheme()
    val container =
        hat.hue?.let { Color.hsl(it.coerceIn(0f, 360f), 0.55f, if (dark) 0.30f else 0.88f) }
            ?: MaterialTheme.colorScheme.tertiaryContainer
    val content =
        hat.hue?.let { Color.hsl(it.coerceIn(0f, 360f), 0.6f, if (dark) 0.88f else 0.22f) }
            ?: MaterialTheme.colorScheme.onTertiaryContainer
    Surface(shape = MaterialTheme.shapes.small, color = container, contentColor = content) {
        Row(Modifier.padding(start = 8.dp, end = if (trailing == null) 8.dp else 2.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(hat.title, style = MaterialTheme.typography.labelMedium)
            trailing?.invoke()
        }
    }
}

/** Admin sheet: the member's hats (tap × to take one off) and the group's hats to add. */
@Composable
private fun HatSheet(uuid: String, member: ContactItem, controller: XmppController, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val memberJid = member.realJid ?: return
    var addForm by remember { mutableStateOf<HatForm?>(null) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(uuid) {
        addForm = controller.hatForm(uuid, add = true)
        loading = false
    }
    var newHat by remember { mutableStateOf("") }
    fun change(add: Boolean, hat: String, title: String? = null) {
        busy = true
        scope.launch {
            val form = if (add) addForm else controller.hatForm(uuid, add = false)
            val ok = form != null && controller.submitHat(uuid, form, memberJid, hat, title)
            busy = false
            if (ok) onDismiss()
        }
    }
    AppBottomSheet(onDismiss = onDismiss, title = member.name) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp)) {
            SectionLabel(stringResource(R.string.m3_hats))
            if (member.hats.isEmpty()) {
                Text(stringResource(R.string.m3_not_set), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    member.hats.forEach { hat ->
                        InputChip(
                            selected = true,
                            enabled = !busy,
                            onClick = { change(add = false, hat = hat.uri) },
                            label = { Text(hat.title) },
                            trailingIcon = { Icon(Icons.Rounded.Close, stringResource(R.string.m3_remove_hat), Modifier.size(InputChipDefaults.IconSize)) },
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            SectionLabel(stringResource(R.string.m3_add_hat))
            val form = addForm
            when {
                loading -> Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                form != null && form.titleField != null ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = newHat,
                            onValueChange = { newHat = it },
                            label = { Text(stringResource(R.string.m3_hat_title)) },
                            singleLine = true,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.weight(1f),
                        )
                        FilledIconButton(
                            onClick = { change(add = true, hat = hatUri(newHat), title = newHat.trim()) },
                            enabled = !busy && newHat.isNotBlank(),
                            shapes = IconButtonDefaults.shapes(),
                        ) { Icon(Icons.Rounded.Add, stringResource(R.string.m3_add_hat)) }
                    }
                form == null || form.options.isEmpty() ->
                    Text(stringResource(R.string.m3_hats_unsupported), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else ->
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val worn = member.hats.map { it.uri }.toSet()
                        form.options.filter { it.first !in worn }.forEach { (value, label) ->
                            AssistChip(
                                enabled = !busy,
                                onClick = { change(add = true, hat = value) },
                                label = { Text(label) },
                                leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(AssistChipDefaults.IconSize)) },
                            )
                        }
                    }
            }
        }
    }
}

/** A stable URI for a free-form hat title, as XEP-0317 identifies hats by URI. */
private fun hatUri(title: String): String =
    "urn:xmpp:hats:" + title.trim().lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

/** One filled field of a contact's vCard, as shown on their profile. */
@Immutable
data class CardLine(val label: Int, val value: String, val icon: ImageVector)

private fun cardLines(card: eu.siacs.conversations.entities.ProfileCard): List<CardLine> =
    listOfNotNull(
        card.fullName?.let { CardLine(R.string.m3_full_name, it, Icons.Rounded.Person) },
        listOfNotNull(card.title, card.organisation).takeIf { it.isNotEmpty() }?.let {
            CardLine(R.string.m3_organisation, it.joinToString(" · "), Icons.Rounded.Work)
        },
        card.email?.let { CardLine(R.string.m3_email, it, Icons.Rounded.Email) },
        card.phone?.let { CardLine(R.string.m3_phone, it, Icons.Rounded.Phone) },
        card.url?.let { CardLine(R.string.m3_website, it, Icons.Rounded.Language) },
        card.birthday?.let { CardLine(R.string.m3_birthday, it, Icons.Rounded.Cake) },
        card.note?.let { CardLine(R.string.m3_card_about, it, Icons.Rounded.Info) },
    )
