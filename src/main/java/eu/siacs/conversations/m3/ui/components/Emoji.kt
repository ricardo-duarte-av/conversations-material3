package eu.siacs.conversations.m3.ui.components

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.preference.PreferenceManager
import eu.siacs.conversations.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** One Unicode emoji with its group and the words a search matches. */
data class UnicodeEmoji(val emoji: String, val group: Int, val name: String, val terms: List<String>, val skins: List<String> = emptyList())

/** The bundled emoji list (emojibase, MIT), minus any the device font cannot draw. */
object EmojiCatalog {
    class Catalog(val groups: List<String>, val emoji: List<UnicodeEmoji>)

    private const val COMPONENTS_GROUP = "components"

    val catalog: Catalog by lazy(::load)

    private fun load(): Catalog {
        val text =
            EmojiCatalog::class.java.getResourceAsStream("/emoji.json")?.bufferedReader()?.use { it.readText() }
                ?: return Catalog(emptyList(), emptyList())
        val root = JSONObject(text)
        val groupsJson = root.getJSONArray("groups")
        val groups = List(groupsJson.length()) { groupsJson.getString(it) }
        val paint = Paint()
        val list = root.getJSONArray("emoji")
        val emoji =
            (0 until list.length()).mapNotNull { index ->
                val e = list.getJSONArray(index)
                val char = e.getString(0)
                val group = e.optInt(1)
                if (groups.getOrNull(group) == COMPONENTS_GROUP || !paint.hasGlyph(char)) return@mapNotNull null
                UnicodeEmoji(char, group, e.getString(2), e.strings(3) + e.strings(4), e.strings(5).filter(paint::hasGlyph))
            }
        return Catalog(groups, emoji)
    }

    private fun JSONArray.strings(index: Int): List<String> {
        val array = optJSONArray(index) ?: return emptyList()
        return List(array.length()) { array.getString(it) }
    }
}

/** The reactions the user picked most recently, newest first. */
object RecentReactions {
    private const val KEY = "m3_recent_reactions"
    private const val KEEP = 32
    val Defaults = listOf("👍", "❤️", "😂", "😮", "😢", "🙏")

    fun get(context: Context): List<String> {
        val stored =
            PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, null)
                ?.split('\n')
                ?.filter { it.isNotEmpty() }
                .orEmpty()
        return (stored + Defaults).distinct()
    }

    fun record(context: Context, emoji: String) {
        val updated = (listOf(emoji) + get(context).filter { it != emoji }).take(KEEP)
        PreferenceManager.getDefaultSharedPreferences(context).edit().putString(KEY, updated.joinToString("\n")).apply()
    }
}

private val GroupIcons = listOf("😀", "👋", "🧩", "🐻", "🍔", "✈️", "⚽", "💡", "🔣", "🏁")

/**
 * A full emoji picker in a bottom sheet: search, a tab per emoji group (plus recents) that jumps
 * the grid to that group, and a grid of every emoji.
 */
@Composable
fun EmojiPickerSheet(onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val catalog by produceState<EmojiCatalog.Catalog?>(null) { value = withContext(Dispatchers.Default) { EmojiCatalog.catalog } }
    val recents = remember { RecentReactions.get(context) }
    var query by remember { mutableStateOf("") }
    AppBottomSheet(onDismiss = onDismiss) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel)) }
                }
            },
            placeholder = { Text(stringResource(R.string.m3_search_emoji)) },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        )
        val current = catalog
        if (current == null) {
            Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) { ContainedLoadingIndicator() }
            return@AppBottomSheet
        }
        EmojiGrid(current, recents, query.trim().lowercase(), onPick)
    }
}

private sealed interface GridEntry {
    data class Header(val title: String, val section: Int) : GridEntry

    data class Item(val emoji: String, val section: Int, val skins: List<String> = emptyList()) : GridEntry
}

@Composable
private fun EmojiGrid(catalog: EmojiCatalog.Catalog, recents: List<String>, query: String, onPick: (String) -> Unit) {
    val recentTitle = stringResource(R.string.m3_recent)
    val sections =
        remember(catalog) {
            buildList {
                add(recentTitle to "🕘")
                catalog.groups.forEachIndexed { index, name ->
                    if (catalog.emoji.any { it.group == index }) {
                        add(name.replaceFirstChar { it.uppercase() } to (GroupIcons.getOrNull(index) ?: "•"))
                    }
                }
            }
        }
    val entries: List<GridEntry> =
        remember(catalog, query) {
            if (query.isNotEmpty()) {
                catalog.emoji
                    .filter { e -> e.name.contains(query) || e.terms.any { it.contains(query) } }
                    .map<UnicodeEmoji, GridEntry> { GridEntry.Item(it.emoji, 0, it.skins) }
            } else {
                buildList<GridEntry> {
                    add(GridEntry.Header(recentTitle, 0))
                    recents.forEach { add(GridEntry.Item(it, 0)) }
                    var section = 0
                    catalog.groups.forEachIndexed { index, name ->
                        val members = catalog.emoji.filter { it.group == index }
                        if (members.isNotEmpty()) {
                            section++
                            add(GridEntry.Header(name.replaceFirstChar { it.uppercase() }, section))
                            members.forEach { add(GridEntry.Item(it.emoji, section, it.skins)) }
                        }
                    }
                }
            }
        }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val selected by remember(entries) {
        derivedStateOf {
            when (val first = entries.getOrNull(gridState.firstVisibleItemIndex)) {
                is GridEntry.Header -> first.section
                is GridEntry.Item -> first.section
                null -> 0
            }
        }
    }
    if (query.isEmpty()) {
        PrimaryScrollableTabRow(selectedTabIndex = selected, edgePadding = 16.dp, modifier = Modifier.padding(top = 8.dp)) {
            sections.forEachIndexed { index, (title, icon) ->
                Tab(
                    selected = selected == index,
                    onClick = {
                        val target = entries.indexOfFirst { it is GridEntry.Header && it.section == index }
                        if (target >= 0) scope.launch { gridState.animateScrollToItem(target) }
                    },
                    text = { Text(icon, fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = title }) },
                )
            }
        }
    }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(48.dp),
        state = gridState,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxWidth().height(380.dp).padding(horizontal = 12.dp),
    ) {
        items(
            entries,
            span = { if (it is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
            contentType = { it::class },
        ) { entry ->
            when (entry) {
                is GridEntry.Header ->
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
                    )
                is GridEntry.Item -> EmojiCell(entry, onPick)
            }
        }
    }
}

/** One emoji in the grid; a long press offers its skin-tone variants, when it has any. */
@Composable
private fun EmojiCell(entry: GridEntry.Item, onPick: (String) -> Unit) {
    var skinsOpen by remember { mutableStateOf(false) }
    Box(
        Modifier.aspectRatio(1f)
            .clip(CircleShape)
            .combinedClickable(
                onClick = { onPick(entry.emoji) },
                onLongClick = if (entry.skins.isNotEmpty()) ({ skinsOpen = true }) else null,
                onLongClickLabel = if (entry.skins.isNotEmpty()) stringResource(R.string.m3_skin_tones) else null,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(entry.emoji, fontSize = 28.sp)
        if (entry.skins.isNotEmpty()) {
            // A small corner mark tells there are variants behind a long press.
            Box(
                Modifier.align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(5.dp)
                    .background(MaterialTheme.colorScheme.outline, CircleShape),
            )
        }
        DropdownMenu(
            expanded = skinsOpen,
            onDismissRequest = { skinsOpen = false },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                (listOf(entry.emoji) + entry.skins).forEach { variant ->
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).clickable {
                            skinsOpen = false
                            onPick(variant)
                        },
                        contentAlignment = Alignment.Center,
                    ) { Text(variant, fontSize = 28.sp) }
                }
            }
        }
    }
}
