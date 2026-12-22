package com.example.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.foldable.FoldableUiState
import com.example.model.AppReleaseNote
import com.example.model.AppVersionInfo
import com.example.model.MarginMode
import com.example.model.ReaderFontFamily
import com.example.model.ReaderSettings
import com.example.model.ReadingThemeMode
import com.example.ui.components.RefreshFoldersButton
import com.example.ui.theme.AppIcons
import com.example.ui.theme.NewsreaderFontFamily
import com.example.ui.theme.readerPaletteFor
import com.example.ui.viewmodel.SyncFeedback
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun SettingsScreen(
    isSignedIn: Boolean,
    userEmail: String?,
    settings: ReaderSettings,
    syncFeedback: SyncFeedback,
    pendingSyncCount: Int,
    offlineBytes: Long,
    foldableState: FoldableUiState,
    onUpdateSettings: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onSyncNow: () -> Unit,
    onSignInWithGoogle: () -> Unit,
    onClearComicCache: () -> Unit,
    onPreviewCoverScreen: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    selectedFolderCount: Int = 0,
    onManageFoldersClick: () -> Unit = {},
    isRefreshingFolders: Boolean = false,
    onRefreshFoldersClick: () -> Unit = {},
    installedDictionaryCount: Int = 0,
    onManageDictionariesClick: () -> Unit = {}
) {
    val storageMb = String.format(Locale.ROOT, "%.1f MB", offlineBytes / (1024.0 * 1024.0))
    var showVersionHistory by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings",
                        fontFamily = NewsreaderFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Themes, typography, storage & sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                RefreshFoldersButton(
                    isRefreshing = isRefreshingFolders,
                    onClick = onRefreshFoldersClick,
                    testTag = "settings_refresh_button"
                )
            }
        }

        // Cloud Sync Card (optional when in offline mode)
        item {
            if (!isSignedIn) {
                SettingsCard(title = "Cloud Sync (Optional)") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Offline Mode · Stored on this device",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Your books, comics, bookcase, and progress are saved locally with no account required. Sign in with Google anytime to sync across devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onSignInWithGoogle,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("settings_google_sign_in_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.CloudSync,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sign_in_google) + " to sync",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            } else {
                SettingsCard(title = "Cloud Sync & Account") {
                    Text(
                        text = userEmail ?: "Signed in with Google",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = syncFeedback.message
                            ?: if (pendingSyncCount > 0) "$pendingSyncCount changes queued offline"
                            else "Reading progress, bookcase, and bookmarks sync automatically across your devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!syncFeedback.cloudError.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = syncFeedback.cloudError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !syncFeedback.isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_sync_button")
                        ) {
                            Icon(AppIcons.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (syncFeedback.isSyncing) "Syncing…" else "Sync now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.testTag("sign_out_button")
                        ) {
                            Icon(AppIcons.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.sign_out))
                        }
                    }
                }
            }
        }

        // Reader Theme & Typography Card
        item {
            SettingsCard(title = "Appearance") {
                Text(
                    text = "Color theme",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ReadingThemeMode.entries.forEach { mode ->
                        ThemeSwatchChip(
                            mode = mode,
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            modifier = Modifier.testTag("theme_chip_${mode.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Font",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderFontFamily.entries.forEach { family ->
                        FilterChip(
                            selected = settings.fontFamily == family,
                            onClick = { onUpdateSettings { it.copy(fontFamily = family) } },
                            label = { Text(family.label, maxLines = 1) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Text size: ${settings.fontSizeSp}",
                    style = MaterialTheme.typography.labelLarge
                )
                Slider(
                    value = settings.fontSizeSp.toFloat(),
                    onValueChange = { v -> onUpdateSettings { it.copy(fontSizeSp = v.toInt()) } },
                    valueRange = 13f..30f,
                    steps = 16
                )
                Text(
                    text = "Page margins",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarginMode.entries.forEach { margin ->
                        FilterChip(
                            selected = settings.marginMode == margin,
                            onClick = { onUpdateSettings { it.copy(marginMode = margin) } },
                            label = { Text(margin.label, maxLines = 1) }
                        )
                    }
                }
            }
        }

        // Foldable Cover Display Card
        item {
            SettingsCard(title = "Cover Display") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AppIcons.DevicesFold,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Show cover while reading",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = foldableState.coverScreenStatusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.autoCoverDisplay,
                        onCheckedChange = { checked ->
                            onUpdateSettings { it.copy(autoCoverDisplay = checked) }
                        },
                        modifier = Modifier.testTag("auto_cover_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onPreviewCoverScreen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_cover_button")
                ) {
                    Text(stringResource(R.string.cover_display_preview))
                }
            }
        }

        // Comics & PDF Defaults Card
        item {
            SettingsCard(title = "Comics & PDF") {
                ToggleRow(
                    label = "Read comics right-to-left",
                    checked = settings.comicRtl,
                    onToggle = { c -> onUpdateSettings { it.copy(comicRtl = c) } }
                )
                ToggleRow(
                    label = "Two-page spread on wide screens",
                    checked = settings.comicTwoPageSpread,
                    onToggle = { c -> onUpdateSettings { it.copy(comicTwoPageSpread = c) } }
                )
                ToggleRow(
                    label = "Dark mode for PDFs",
                    checked = settings.pdfNightInvert,
                    onToggle = { c -> onUpdateSettings { it.copy(pdfNightInvert = c) } }
                )
            }
        }

        // Dictionary (Offline StarDict + Free Online Fallback)
        item {
            SettingsCard(title = stringResource(R.string.settings_dictionary_title)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = AppIcons.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "StarDict & Free Dictionary",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = if (installedDictionaryCount > 0) {
                                "$installedDictionaryCount offline StarDict ${if (installedDictionaryCount == 1) "dictionary" else "dictionaries"} installed · Free online fallback enabled."
                            } else {
                                "Long-press any word while reading for instant definitions, noun/verb labels, and offline StarDict support."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onManageDictionariesClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_manage_dictionaries_button")
                ) {
                    Icon(AppIcons.MenuBook, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (installedDictionaryCount > 0) {
                            "Manage dictionaries ($installedDictionaryCount)"
                        } else {
                            "Manage dictionaries"
                        }
                    )
                }
            }
        }

        // Offline Storage Manager
        item {
            SettingsCard(title = "Offline Storage") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = AppIcons.Storage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$storageMb stored on device",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Imported books, comics, and documents stay stored locally for offline reading.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onManageFoldersClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_manage_folders_button")
                ) {
                    Icon(AppIcons.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (selectedFolderCount > 0) {
                            "${stringResource(R.string.manage_folders)} ($selectedFolderCount)"
                        } else {
                            stringResource(R.string.manage_folders)
                        }
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onClearComicCache,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(AppIcons.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear temporary comic cache")
                }
            }
        }

        // Supported File Formats
        item {
            SettingsCard(title = stringResource(R.string.settings_supported_formats_title)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_supported_formats_card"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_supported_formats_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SupportedFormatGroup(
                        label = "E-Books",
                        formats = listOf("EPUB", "KEPUB", "MOBI", "PRC", "AZW", "AZW3", "KF8", "PDB", "FB2", "FBZ", "FB2.ZIP")
                    )
                    SupportedFormatGroup(
                        label = "Comics",
                        formats = listOf("CBZ", "CBT", "ZIP", "TAR", "Comic EPUB")
                    )
                    SupportedFormatGroup(
                        label = "Documents & Web",
                        formats = listOf("PDF", "DOCX", "ODT", "TXT", "MD", "HTML", "RTF")
                    )
                    SupportedFormatGroup(
                        label = "Dictionaries",
                        formats = listOf("StarDict (.ifo, .idx, .dict, .dict.dz)")
                    )
                }
            }
        }

        // App Version & Changelog
        item {
            SettingsCard(title = stringResource(R.string.settings_app_version_title)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_version_card")
                ) {
                    Icon(
                        imageVector = AppIcons.MenuBook,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_version_format,
                                AppVersionInfo.versionName,
                                AppVersionInfo.versionCode
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("settings_version_text")
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { showVersionHistory = true },
                    modifier = Modifier.testTag("settings_version_history_toggle")
                ) {
                    Text(text = stringResource(R.string.settings_version_history_show))
                }
            }
        }
    }

    if (showVersionHistory) {
        VersionHistoryDialog(onDismiss = { showVersionHistory = false })
    }
}

@Composable
private fun VersionHistoryDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = stringResource(R.string.settings_version_history_title),
                    fontFamily = NewsreaderFontFamily,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(
                        R.string.settings_version_format,
                        AppVersionInfo.versionName,
                        AppVersionInfo.versionCode
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .testTag("settings_version_history_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = AppVersionInfo.releaseHistory,
                    key = { _, release -> release.version }
                ) { index, release ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }
                    ReleaseNoteRow(release = release, isCurrent = index == 0)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("settings_version_history_close")
            ) {
                Text(stringResource(R.string.settings_close))
            }
        },
        modifier = Modifier.testTag("settings_version_history_dialog")
    )
}

@Composable
private fun ReleaseNoteRow(
    release: AppReleaseNote,
    isCurrent: Boolean = false
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "v${release.version}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = release.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            if (isCurrent) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Current",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Text(
            text = release.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SupportedFormatGroup(
    label: String,
    formats: List<String>
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            formats.forEach { fmt ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Text(
                        text = fmt,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
internal fun ThemeSwatchChip(
    mode: ReadingThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = readerPaletteFor(mode)
    FilterChip(
        selected = selected,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(palette.pageBackground)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else palette.divider,
                        shape = CircleShape
                    )
            )
        },
        label = { Text(mode.label, maxLines = 1) },
        modifier = modifier
    )
}
