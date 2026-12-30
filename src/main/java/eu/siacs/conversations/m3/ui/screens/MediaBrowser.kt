package eu.siacs.conversations.m3.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.model.MediaEntry
import eu.siacs.conversations.m3.model.MediaKind
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import java.io.File

@Composable
fun MediaBrowserRoute(
    conversationUuid: String,
    controller: XmppController,
    onBack: () -> Unit,
    openFile: (MediaEntry) -> Unit,
) {
    val revision by rememberRevision()
    val entries by produceState<List<MediaEntry>?>(null, conversationUuid, revision) {
        value = controller.mediaOf(conversationUuid)
    }
    val title = controller.conversation(conversationUuid)?.name?.toString()
    MediaBrowserScreen(
        title = title,
        entries = entries,
        onBack = onBack,
        onOpen = { entry -> if (entry.kind == MediaKind.VISUAL) openFile(entry) else controller.openFile(entry) },
    )
}

@Composable
fun MediaBrowserScreen(title: String?, entries: List<MediaEntry>?, onBack: () -> Unit, onOpen: (MediaEntry) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(MediaKind.VISUAL) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_media)) },
                subtitle = { if (title != null) Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        val shown = entries?.filter { it.kind == kind }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (kind == MediaKind.VISUAL) 104.dp else 320.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(if (kind == MediaKind.VISUAL) 4.dp else ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "kinds", span = { GridItemSpan(maxLineSpan) }) { KindSelector(kind) { kind = it } }
            when {
                shown == null ->
                    item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                    }
                shown.isEmpty() -> item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { EmptyMedia() }
                kind == MediaKind.VISUAL ->
                    itemsIndexed(shown, key = { _, e -> e.path }) { _, entry -> Thumbnail(entry) { onOpen(entry) } }
                else ->
                    itemsIndexed(shown, key = { _, e -> e.path }) { index, entry -> FileRow(entry, index, shown.size) { onOpen(entry) } }
            }
        }
    }
}

@Composable
private fun KindSelector(selected: MediaKind, onSelect: (MediaKind) -> Unit) {
    val options =
        listOf(
            Triple(MediaKind.VISUAL, R.string.m3_media_photos, Icons.Rounded.Image),
            Triple(MediaKind.AUDIO, R.string.m3_media_audio, Icons.Rounded.Audiotrack),
            Triple(MediaKind.DOCUMENT, R.string.m3_media_files, Icons.Rounded.Description),
        )
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, (value, label, icon) ->
            ToggleButton(
                checked = selected == value,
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
}

@Composable
private fun Thumbnail(entry: MediaEntry, onClick: () -> Unit) {
    Box(
        Modifier.aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = File(entry.path),
            contentDescription = entry.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (entry.video) {
            Surface(shape = MaterialShapes.Circle.toShape(), color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)) {
                Icon(Icons.Rounded.PlayArrow, null, Modifier.padding(8.dp).size(24.dp))
            }
        }
    }
}

@Composable
private fun FileRow(entry: MediaEntry, index: Int, count: Int, onClick: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val size = remember(entry.path) { android.text.format.Formatter.formatShortFileSize(context, File(entry.path).length()) }
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        leadingContent = {
            Box(
                Modifier.size(40.dp).background(MaterialTheme.colorScheme.tertiaryContainer, MaterialShapes.Cookie6Sided.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (entry.kind == MediaKind.AUDIO) Icons.Rounded.Audiotrack else Icons.Rounded.Description,
                    null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        },
        supportingContent = {
            Text(listOfNotNull(entry.mime, size).joinToString(" · "))
        },
    ) { Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun EmptyMedia() {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PermMedia, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.m3_media_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
