package eu.siacs.conversations.m3.ui.screens

import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.data.rememberRevision
import androidx.compose.material.icons.rounded.NotificationsActive
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import androidx.preference.PreferenceManager
import eu.siacs.conversations.AppSettings
import eu.siacs.conversations.BuildConfig
import eu.siacs.conversations.R
import eu.siacs.conversations.m3.MainActivity
import eu.siacs.conversations.m3.nav.Route
import eu.siacs.conversations.m3.nav.SettingsSection
import eu.siacs.conversations.m3.ui.SharedKeys
import eu.siacs.conversations.m3.ui.components.segmentedContainerColors
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.MorphingBlob
import eu.siacs.conversations.m3.ui.components.SectionLabel
import eu.siacs.conversations.m3.ui.containerTransform

private data class SettingsEntry(
    val key: String,
    val icon: ImageVector,
    val title: Int,
    val summary: Int,
    val shape: RoundedPolygon,
    val onClick: () -> Unit,
)

@Composable
private fun EntryIcon(icon: ImageVector, shape: RoundedPolygon, container: Color, content: Color) {
    Box(Modifier.size(44.dp).background(container, shape.toShape()), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = content)
    }
}

@Composable
fun SettingsRoute(onBack: () -> Unit, navigate: (Route) -> Unit) {
    val page = { section: SettingsSection -> { navigate(Route.SettingsPage(section)) } }
    val groups =
        listOf(
            listOf(
                SettingsEntry("accounts", Icons.Rounded.AccountCircle, R.string.m3_accounts, R.string.m3_accounts_summary, MaterialShapes.Circle) {
                    navigate(Route.Accounts)
                },
            ),
            listOf(
                SettingsEntry("appearance", Icons.Rounded.Palette, R.string.m3_appearance, R.string.m3_appearance_summary, MaterialShapes.Cookie9Sided) {
                    navigate(Route.SettingsPage(SettingsSection.APPEARANCE))
                },
                SettingsEntry("chats", Icons.Rounded.Forum, R.string.m3_chats_settings, R.string.m3_chats_settings_summary, MaterialShapes.Pill) {
                    navigate(Route.SettingsPage(SettingsSection.CHATS))
                },
                SettingsEntry("privacy", Icons.Rounded.Shield, R.string.m3_privacy, R.string.m3_privacy_summary, MaterialShapes.Gem) {
                    navigate(Route.SettingsPage(SettingsSection.PRIVACY))
                },
                SettingsEntry("media", Icons.Rounded.PermMedia, R.string.m3_media_settings, R.string.m3_media_settings_summary, MaterialShapes.Cookie4Sided) {
                    navigate(Route.SettingsPage(SettingsSection.MEDIA))
                },
            ),
            listOf(
                SettingsEntry("push", Icons.Rounded.NotificationsActive, R.string.m3_push, R.string.m3_push_summary, MaterialShapes.SoftBurst) {
                    navigate(Route.SettingsPage(SettingsSection.PUSH))
                },
                SettingsEntry(
                    "notifications",
                    Icons.Rounded.Notifications,
                    R.string.m3_notifications,
                    R.string.m3_notifications_summary,
                    MaterialShapes.Sunny,
                    page(SettingsSection.NOTIFICATIONS),
                ),
                SettingsEntry(
                    "availability",
                    Icons.Rounded.Bedtime,
                    R.string.m3_availability,
                    R.string.m3_availability_summary,
                    MaterialShapes.Arch,
                    page(SettingsSection.AVAILABILITY),
                ),
            ),
            listOf(
                SettingsEntry("security", Icons.Rounded.Lock, R.string.m3_security, R.string.m3_security_summary, MaterialShapes.Puffy, page(SettingsSection.SECURITY)),
                SettingsEntry(
                    "connection",
                    Icons.Rounded.Lan,
                    R.string.m3_connection,
                    R.string.m3_connection_summary,
                    MaterialShapes.Clover4Leaf,
                    page(SettingsSection.CONNECTION),
                ),
                SettingsEntry("backup", Icons.Rounded.Backup, R.string.m3_backup, R.string.m3_backup_summary, MaterialShapes.Slanted, page(SettingsSection.BACKUP)),
            ),
            listOf(
                SettingsEntry("about", Icons.Rounded.Info, R.string.m3_about, R.string.m3_about_summary, MaterialShapes.Flower) {
                    navigate(Route.About)
                },
            ),
        )
    SettingsScreen(groups, onBack)
}

@Composable
private fun SettingsScreen(groups: List<List<SettingsEntry>>, onBack: () -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val palette =
        listOf(
            MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer,
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer,
        )
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_settings)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            groups.forEachIndexed { groupIndex, group ->
                if (groupIndex > 0) item(key = "gap$groupIndex") { Spacer(Modifier.height(12.dp)) }
                itemsIndexed(group, key = { _, e -> e.key }) { index, entry ->
                    val (container, content) = palette[(groupIndex + index) % palette.size]
                    SegmentedListItem(
                        onClick = entry.onClick,
                        shapes = ListItemDefaults.segmentedShapes(index, group.size),
                        colors = segmentedContainerColors(),
                        modifier = Modifier.containerTransform(SharedKeys.settingsItem(entry.key), MaterialTheme.shapes.extraLarge),
                        leadingContent = { EntryIcon(entry.icon, entry.shape, container, content) },
                        supportingContent = { Text(stringResource(entry.summary)) },
                    ) { Text(stringResource(entry.title), style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

// ---- preference plumbing -------------------------------------------------------------------------

@Composable
private fun rememberPrefs(): SharedPreferences {
    val context = LocalContext.current
    return remember(context) { PreferenceManager.getDefaultSharedPreferences(context) }
}

@Composable
internal fun <T> rememberPref(prefs: SharedPreferences, key: String, read: (SharedPreferences) -> T): T {
    var value by remember(key) { mutableStateOf(read(prefs)) }
    DisposableEffect(prefs, key) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, changed -> if (changed == key) value = read(p) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return value
}

internal fun Context.boolDefault(res: Int) = resources.getBoolean(res)

internal data class SwitchPref(val key: String, val default: Int, val title: Int, val summary: Int)

internal fun LazyListScope.switchGroup(prefs: SharedPreferences, items: List<SwitchPref>, onChanged: (String) -> Unit = {}) {
    itemsIndexed(items, key = { _, p -> p.key }) { index, pref ->
        val context = LocalContext.current
        val checked = rememberPref(prefs, pref.key) { it.getBoolean(pref.key, context.boolDefault(pref.default)) }
        SegmentedListItem(
            onClick = {
                prefs.edit().putBoolean(pref.key, !checked).apply()
                onChanged(pref.key)
            },
            shapes = ListItemDefaults.segmentedShapes(index, items.size),
            colors = segmentedContainerColors(),
            supportingContent = { Text(stringResource(pref.summary)) },
            trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        ) { Text(stringResource(pref.title)) }
    }
}

internal data class Choice(val value: String, val label: String)

@Composable
internal fun ChoiceRow(
    prefs: SharedPreferences,
    key: String,
    default: String,
    title: String,
    choices: List<Choice>,
    index: Int,
    count: Int,
    summary: String? = null,
    onChanged: (String) -> Unit = {},
) {
    var open by remember { mutableStateOf(false) }
    val current = rememberPref(prefs, key) { it.getString(key, default) ?: default }
    SegmentedListItem(
        onClick = { open = true },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = segmentedContainerColors(),
        supportingContent = {
            val label = choices.firstOrNull { it.value == current }?.label ?: current
            Text(if (summary != null) "$label\n$summary" else label)
        },
    ) { Text(title) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    choices.forEachIndexed { i, choice ->
                        SegmentedListItem(
                            onClick = {
                                prefs.edit().putString(key, choice.value).apply()
                                open = false
                                onChanged(choice.value)
                            },
                            shapes = ListItemDefaults.segmentedShapes(i, choices.size),
                            colors = segmentedContainerColors(),
                            leadingContent = { RadioButton(selected = choice.value == current, onClick = null) },
                        ) { Text(choice.label) }
                        Spacer(Modifier.height(ListItemDefaults.SegmentedGap))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.m3_cancel)) } },
        )
    }
}

@Composable
fun SettingsPageRoute(section: SettingsSection, onBack: () -> Unit, navigate: (Route) -> Unit = {}) {
    val context = LocalContext.current
    val prefs = rememberPrefs()
    val service by rememberService()
    val revision by rememberRevision()
    val title =
        when (section) {
            SettingsSection.APPEARANCE -> R.string.m3_appearance
            SettingsSection.NOTIFICATIONS -> R.string.m3_notifications
            SettingsSection.PRIVACY -> R.string.m3_privacy
            SettingsSection.MEDIA -> R.string.m3_media_settings
            SettingsSection.CONNECTION -> R.string.m3_connection
            SettingsSection.CHATS -> R.string.m3_chats_settings
            SettingsSection.PUSH -> R.string.m3_push
            SettingsSection.AVAILABILITY -> R.string.m3_availability
            SettingsSection.SECURITY -> R.string.m3_security
            SettingsSection.BACKUP -> R.string.m3_backup
        }
    val key =
        when (section) {
            SettingsSection.APPEARANCE -> "appearance"
            SettingsSection.NOTIFICATIONS -> "notifications"
            SettingsSection.PRIVACY -> "privacy"
            SettingsSection.MEDIA -> "media"
            SettingsSection.CONNECTION -> "connection"
            SettingsSection.CHATS -> "chats"
            SettingsSection.PUSH -> "push"
            SettingsSection.AVAILABILITY -> "availability"
            SettingsSection.SECURITY -> "security"
            SettingsSection.BACKUP -> "backup"
        }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier =
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                .containerTransform(SharedKeys.settingsItem(key), MaterialTheme.shapes.extraLarge),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(title)) },
                navigationIcon = { BackButton(onBack) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            when (section) {
                SettingsSection.APPEARANCE -> appearance(context, prefs)
                SettingsSection.PRIVACY -> privacy(prefs, service, context as? android.app.Activity)
                SettingsSection.CHATS ->
                    switchGroup(
                        prefs,
                        listOf(
                            SwitchPref(
                                AppSettings.ALLOW_MESSAGE_CORRECTION,
                                R.bool.allow_message_correction,
                                R.string.pref_allow_message_correction,
                                R.string.pref_allow_message_correction_summary,
                            ),
                            SwitchPref(AppSettings.ENTER_IS_SEND, R.bool.enter_is_send, R.string.pref_enter_is_send, R.string.pref_enter_is_send_summary),
                            SwitchPref(AppSettings.DISPLAY_ENTER_KEY, R.bool.display_enter_key, R.string.pref_display_enter_key, R.string.pref_display_enter_key_summary),
                            SwitchPref(AppSettings.SCROLL_TO_BOTTOM, R.bool.scroll_to_bottom, R.string.pref_scroll_to_bottom, R.string.pref_scroll_to_bottom_summary),
                        ),
                    )
                SettingsSection.MEDIA -> {
                    media(context, prefs)
                    mediaExtras(context, prefs)
                }
                SettingsSection.PUSH -> push(prefs, service, revision)
                SettingsSection.NOTIFICATIONS -> notifications(context, prefs, service)
                SettingsSection.AVAILABILITY -> availability(prefs, service)
                SettingsSection.SECURITY -> security(context, prefs, service)
                SettingsSection.CONNECTION -> connection(context, prefs, service)
                SettingsSection.BACKUP -> backup(context, prefs) { navigate(Route.Restore) }
            }
        }
    }
}

private fun applyTheme(context: Context) {
    val settings = AppSettings(context)
    AppCompatDelegate.setDefaultNightMode(settings.desiredNightMode)
    (context as? MainActivity)?.refreshThemePrefs()
}

private fun LazyListScope.appearance(context: Context, prefs: SharedPreferences) {
    item(key = "preview") { ThemePreview() }
    item(key = "theme-label") { SectionLabel(stringResource(R.string.m3_theme)) }
    item(key = "theme") {
        val current = rememberPref(prefs, AppSettings.THEME) { it.getString(AppSettings.THEME, context.getString(R.string.theme)) }
        val options =
            listOf(
                Triple("light", R.string.m3_theme_light, Icons.Rounded.LightMode),
                Triple("dark", R.string.m3_theme_dark, Icons.Rounded.DarkMode),
                Triple("automatic", R.string.m3_theme_system, Icons.Rounded.PhoneAndroid),
            )
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            options.forEachIndexed { index, (value, label, icon) ->
                ToggleButton(
                    checked = current == value,
                    onCheckedChange = {
                        prefs.edit().putString(AppSettings.THEME, value).apply()
                        applyTheme(context)
                    },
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
    item(key = "look-label") { SectionLabel(stringResource(R.string.m3_appearance)) }
    val switches =
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(SwitchPref(AppSettings.DYNAMIC_COLORS, R.bool.dynamic_colors, R.string.m3_dynamic_color, R.string.m3_dynamic_color_summary))
            }
            add(
                SwitchPref(
                    AppSettings.COLORFUL_CHAT_BUBBLES,
                    R.bool.use_green_background,
                    R.string.m3_pref_colorful_bubbles,
                    R.string.m3_pref_colorful_bubbles_summary,
                ),
            )
            add(
                SwitchPref(
                    eu.siacs.conversations.m3.theme.AVATAR_COLORS_KEY,
                    R.bool.m3_avatar_colors,
                    R.string.m3_pref_avatar_colors,
                    R.string.m3_pref_avatar_colors_summary,
                ),
            )
            add(SwitchPref(AppSettings.SHOW_AVATARS_11, R.bool.show_avatars, R.string.m3_pref_show_avatars, R.string.m3_pref_show_avatars_summary))
            add(SwitchPref(AppSettings.LARGE_FONT, R.bool.large_font, R.string.pref_large_font, R.string.pref_large_font_summary))
        }
    switchGroup(prefs, switches) { key ->
        if (key == AppSettings.DYNAMIC_COLORS || key == eu.siacs.conversations.m3.theme.AVATAR_COLORS_KEY) applyTheme(context)
    }
}

@Composable
private fun ThemePreview() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            MorphingBlob(Modifier.size(72.dp))
            Spacer(Modifier.size(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(stringResource(R.string.m3_preview_incoming), Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.m3_preview_outgoing), Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                }
            }
        }
    }
}

private fun LazyListScope.media(context: Context, prefs: SharedPreferences) {
    item(key = "media") {
        val sizes = listOf(0L, 262_144L, 524_288L, 1_048_576L, 5_242_880L, 10_485_760L, 104_857_600L)
        val sizeChoices =
            sizes.map { size ->
                Choice(
                    size.toString(),
                    when (size) {
                        0L -> context.getString(R.string.m3_size_never)
                        else -> android.text.format.Formatter.formatShortFileSize(context, size)
                    },
                )
            }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            ChoiceRow(
                prefs,
                AppSettings.AUTO_ACCEPT_FILE_SIZE,
                context.resources.getInteger(R.integer.auto_accept_filesize).toString(),
                stringResource(R.string.m3_auto_download),
                sizeChoices,
                0,
                2,
            )
            val values = context.resources.getStringArray(R.array.video_compression_values)
            val labels = context.resources.getStringArray(R.array.video_compression_entries)
            ChoiceRow(
                prefs,
                AppSettings.VIDEO_COMPRESSION,
                context.getString(R.string.video_compression),
                stringResource(R.string.pref_video_compression),
                values.zip(labels).map { Choice(it.first, it.second) },
                1,
                2,
            )
        }
    }
    item(key = "media-gap") { Spacer(Modifier.height(12.dp)) }
    switchGroup(
        prefs,
        listOf(
            SwitchPref(AppSettings.AUTO_SEND_RECORDING, R.bool.auto_send_recording, R.string.pref_auto_send_recording, R.string.pref_auto_send_recording_summary),
        ),
    )
}

// ---- about ---------------------------------------------------------------------------------------

@Composable
fun AboutRoute(onBack: () -> Unit) {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val open = { url: String -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } }
    Scaffold(
        modifier =
            Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)
                .containerTransform(SharedKeys.settingsItem("about"), MaterialTheme.shapes.extraLarge),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.m3_about)) },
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
                Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(contentAlignment = Alignment.Center) {
                        MorphingBlob(Modifier.size(160.dp))
                        Icon(
                            painterResource(R.drawable.ic_launcher_monochrome),
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(140.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMediumEmphasized)
                    Text(
                        stringResource(R.string.m3_version, BuildConfig.VERSION_NAME + " (" + BuildConfig.GIT_SHA + ")"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.m3_about_body),
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            val links =
                listOf(
                    Triple(Icons.Rounded.Code, R.string.m3_source_code, "https://github.com/ricardo-duarte-av/conversations-material3"),
                    Triple(Icons.Rounded.AutoAwesome, R.string.m3_upstream, "https://codeberg.org/iNPUTmice/Conversations"),
                    Triple(Icons.Rounded.Gavel, R.string.m3_licenses, "https://www.gnu.org/licenses/gpl-3.0.html"),
                )
            itemsIndexed(links, key = { _, l -> l.third }) { index, (icon, label, url) ->
                SegmentedListItem(
                    onClick = { open(url) },
                    shapes = ListItemDefaults.segmentedShapes(index, links.size),
                    colors = segmentedContainerColors(),
                    leadingContent = { Icon(icon, null) },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                ) { Text(stringResource(label)) }
            }
        }
    }
}
