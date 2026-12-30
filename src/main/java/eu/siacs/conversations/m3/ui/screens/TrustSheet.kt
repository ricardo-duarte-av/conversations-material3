package eu.siacs.conversations.m3.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.model.DeviceKey
import eu.siacs.conversations.m3.model.TrustPrompt
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import kotlinx.coroutines.delay

private const val FETCH_POLL_MS = 1000L

/**
 * Asks which new OMEMO devices to trust before a message goes out. Every recipient without
 * a trusted device needs at least one switched on; [onDone] then retries the send.
 */
@Composable
fun TrustBeforeSendSheet(uuid: String, controller: XmppController, onDone: () -> Unit, onDismiss: () -> Unit) {
    var prompt by remember { mutableStateOf(controller.trustPrompt(uuid)) }
    // keys arrive in the background; refresh until nothing is pending
    LaunchedEffect(uuid) {
        while (prompt?.fetching != false) {
            delay(FETCH_POLL_MS)
            prompt = controller.trustPrompt(uuid)
        }
    }
    val current = prompt
    if (current == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    TrustSheet(
        prompt = current,
        onCommit = { decisions ->
            controller.commitTrust(uuid, decisions)
            onDone()
        },
        onDismiss = onDismiss,
    )
}

@Composable
fun TrustSheet(prompt: TrustPrompt, onCommit: (Map<String, Boolean>) -> Unit, onDismiss: () -> Unit) {
    val decisions = remember { mutableStateMapOf<String, Boolean>() }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val blocked =
        prompt.fetching ||
            prompt.targets.any { target -> !target.hasTrusted && target.keys.none { decisions[it.fingerprint] == true } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).background(MaterialTheme.colorScheme.tertiaryContainer, MaterialShapes.Cookie7Sided.toShape()),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Key, null, tint = MaterialTheme.colorScheme.onTertiaryContainer) }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(stringResource(R.string.m3_trust_title), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.m3_trust_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().heightIn(max = 480.dp).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                if (prompt.own.isNotEmpty()) {
                    item(key = "own-label") { SectionLabel(stringResource(R.string.m3_keys_other_devices)) }
                    keyRows("own", prompt.own, decisions)
                }
                prompt.targets.forEach { target ->
                    item(key = "label-${target.address}") { SectionLabel(target.address) }
                    if (target.keys.isEmpty() && !prompt.fetching && !target.hasTrusted) {
                        item(key = "none-${target.address}") { NoKeysRow() }
                    }
                    keyRows(target.address, target.keys, decisions)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (prompt.fetching) {
                    LoadingIndicator(Modifier.size(32.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.m3_trust_fetching),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.m3_cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        val all = (prompt.own + prompt.targets.flatMap { it.keys }).associate { it.fingerprint to (decisions[it.fingerprint] == true) }
                        onCommit(all)
                    },
                    enabled = !blocked,
                ) { Text(stringResource(R.string.m3_trust_done)) }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.keyRows(
    group: String,
    keys: List<DeviceKey>,
    decisions: MutableMap<String, Boolean>,
) {
    itemsIndexed(keys, key = { _, k -> "$group-${k.fingerprint}" }) { index, key ->
        val checked = decisions[key.fingerprint] == true
        SegmentedListItem(
            onClick = { decisions[key.fingerprint] = !checked },
            shapes = ListItemDefaults.segmentedShapes(index, keys.size),
            colors = segmentedContainerColors(),
            trailingContent = { Switch(checked = checked, onCheckedChange = { decisions[key.fingerprint] = it }) },
        ) { Text(key.pretty, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun NoKeysRow() {
    Row(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.errorContainer, MaterialTheme.shapes.large)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer)
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(R.string.m3_trust_no_keys),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}
