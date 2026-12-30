package eu.siacs.conversations.m3.ui.screens

import android.text.format.DateUtils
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.model.SearchHit
import eu.siacs.conversations.m3.ui.components.Avatar
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import kotlinx.coroutines.delay

private const val SEARCH_DEBOUNCE_MS = 300L
private const val MIN_QUERY = 2

@Composable
fun SearchRoute(
    conversationUuid: String?,
    controller: XmppController,
    onBack: () -> Unit,
    openMessage: (String, String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchHit>?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length < MIN_QUERY) {
            results = null
            loading = false
            return@LaunchedEffect
        }
        delay(SEARCH_DEBOUNCE_MS)
        loading = true
        results = controller.searchMessages(trimmed, conversationUuid)
        loading = false
    }
    val scopeTitle = conversationUuid?.let { controller.conversation(it)?.name?.toString() }
    SearchScreen(
        query = query,
        onQueryChange = { query = it },
        scopeTitle = scopeTitle,
        results = results,
        loading = loading,
        onBack = onBack,
        onOpen = { hit -> openMessage(hit.conversationUuid, hit.messageUuid) },
    )
}

@Composable
fun SearchScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    scopeTitle: String?,
    results: List<SearchHit>?,
    loading: Boolean,
    onBack: () -> Unit,
    onOpen: (SearchHit) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Scaffold(
        topBar = {
            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(onBack)
                TextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text(
                            if (scopeTitle != null) stringResource(R.string.m3_search_in, scopeTitle) else stringResource(R.string.m3_search_messages),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Rounded.Close, stringResource(R.string.m3_cancel)) }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {}),
                    shape = MaterialTheme.shapes.extraLarge,
                    colors =
                        TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).imePadding()) {
            when {
                loading && results == null -> LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                results == null -> SearchPlaceholder(Icons.Rounded.Search, stringResource(R.string.m3_search_hint))
                results.isEmpty() -> SearchPlaceholder(Icons.Rounded.SearchOff, stringResource(R.string.m3_search_nothing))
                else ->
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item(key = "count") {
                            Text(
                                androidx.compose.ui.res.pluralStringResource(R.plurals.m3_search_results, results.size, results.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp, bottom = 8.dp),
                            )
                        }
                        itemsIndexed(results, key = { _, hit -> hit.messageUuid }) { index, hit ->
                            SearchHitRow(hit, query, showTitle = scopeTitle == null, index = index, count = results.size) { onOpen(hit) }
                        }
                    }
            }
        }
    }
}

@Composable
private fun SearchPlaceholder(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(96.dp).background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Spacer(Modifier.height(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A search result: who, where, when, and the message with the query terms emphasized. */
@Composable
fun SearchHitRow(
    hit: SearchHit,
    query: String,
    showTitle: Boolean,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val time = DateUtils.getRelativeTimeSpanString(hit.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    val who = listOfNotNull(hit.title.takeIf { showTitle }, hit.sender).joinToString(" · ")
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        modifier = modifier,
        leadingContent = { Avatar(hit.avatar, hit.title, hit.avatarColor, size = 40.dp, isGroup = hit.isGroup) },
        overlineContent = { Text(if (who.isEmpty()) time else "$who · $time", maxLines = 1, overflow = TextOverflow.Ellipsis) },
    ) {
        Text(
            emphasize(hit.body, query, MaterialTheme.colorScheme.primary),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

private fun emphasize(body: String, query: String, color: Color): AnnotatedString {
    val terms = query.split(' ').map { it.trim('"', '*') }.filter { it.length >= MIN_QUERY }
    val lower = body.lowercase()
    val marks = BooleanArray(body.length)
    terms.forEach { term ->
        var from = lower.indexOf(term.lowercase())
        while (from >= 0) {
            for (i in from until minOf(body.length, from + term.length)) marks[i] = true
            from = lower.indexOf(term.lowercase(), from + term.length)
        }
    }
    return buildAnnotatedString {
        var i = 0
        while (i < body.length) {
            val marked = marks[i]
            var j = i
            while (j < body.length && marks[j] == marked) j++
            if (marked) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = color)) { append(body.substring(i, j)) }
            } else {
                append(body.substring(i, j))
            }
            i = j
        }
    }
}
